package com.isotjs.todosian.ui.home

import com.isotjs.todosian.utils.TaskCompletion
import com.isotjs.todosian.utils.CompletionOptions
import android.net.Uri
import android.os.SystemClock
import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.isotjs.todosian.data.undo.UndoKind
import com.isotjs.todosian.data.undo.recordUndo
import com.isotjs.todosian.R
import com.isotjs.todosian.data.FileRepository
import com.isotjs.todosian.data.model.Category
import com.isotjs.todosian.data.model.Todo
import com.isotjs.todosian.data.settings.AppSettings
import com.isotjs.todosian.data.settings.AppSettingsRepository
import com.isotjs.todosian.data.settings.DailyFocusRange
import com.isotjs.todosian.ui.components.awaitMinimumPullRefreshDuration
import com.isotjs.todosian.utils.AlertLevel
import com.isotjs.todosian.utils.AlertRules
import com.isotjs.todosian.utils.DailyFocusFilter
import com.isotjs.todosian.utils.DecisionReason
import com.isotjs.todosian.utils.DecisionTasks
import com.isotjs.todosian.utils.TaskDecision
import com.isotjs.todosian.utils.MarkdownParser
import com.isotjs.todosian.utils.SubtaskEdit
import com.isotjs.todosian.utils.SubtaskPlan
import com.isotjs.todosian.ui.components.TaskEdit
import com.isotjs.todosian.utils.TaskMarkers
import com.isotjs.todosian.utils.edited
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.LocalDate
import java.time.LocalDateTime
import com.isotjs.todosian.data.model.dependencies
import com.isotjs.todosian.data.model.linked

data class HomeUiState(
    val isLoading: Boolean = false,
    val isRefreshing: Boolean = false,
    val categories: List<Category> = emptyList(),
    /** Lists created in this session; they stay visible even while they hold no tasks. */
    val createdHere: Set<Uri> = emptySet(),
    /** Tasks decided on whose note is still being written, see [decisionKey]; they are not asked about again. */
    val deciding: Set<String> = emptySet(),
) {
    /** Open tasks in the daily focus on [today] (yyyy-MM-dd), for the badge on its tab. */
    fun remainingFor(range: DailyFocusRange, tasksPlugin: Boolean, today: String = LocalDate.now().toString()): Int {
        val focus = categories.dependencies(tasksPlugin).focus { DailyFocusFilter.matches(it.todo, range, today) }
        return categories.sumOf { category -> category.openTodos.count { category.linked(it) in focus } }
    }
}

/** A task in the "Needs a decision" tab. */
data class DecisionItem(val category: Category, val todo: Todo, val reason: DecisionReason) {
    val key: String get() = decisionKey(category.uri, todo)

    /** Whether the task still needs a decision once it reads [text] and [meta]. */
    fun waitsAs(text: String, meta: MarkdownParser.TasksMeta, settings: AppSettings, today: LocalDate = LocalDate.now()): Boolean =
        DecisionTasks.reasonFor(
            todo = todo.edited(text, meta),
            today = today,
            overdueDays = settings.decisionOverdueDays,
            parentOpen = category.tree.parentOf(todo)?.isDone == false,
            stepPlanned = DecisionTasks.hasPlannedStep(todo, category.tree),
        ) != null
}

/** Tells the task apart while its line may move: its list, text and dates. */
fun decisionKey(categoryUri: Uri, todo: Todo): String =
    listOf(categoryUri, todo.text, todo.createdDate, todo.dueDate, todo.reminder, todo.scheduledDate).joinToString("\n")

/**
 * The tasks of [categories] that need a decision, in the order they are asked about. [rulesOf]
 * gives the lists and folders of a vault that are not asked about.
 */
fun decisionItems(
    categories: List<Category>,
    settings: AppSettings,
    rulesOf: (Uri) -> AlertRules,
    today: LocalDate = LocalDate.now(),
): List<DecisionItem> {
    val rules = categories.mapNotNull { it.vault }.distinct().associateWith(rulesOf)
    val links = categories.dependencies(settings.enableTasksPluginSupport)
    val items = categories.filter { it.vault?.let(rules::get)?.levelOf(it.pathInVault) != AlertLevel.NONE }.flatMap { category ->
        category.openTodos.mapNotNull { todo ->
            // Nothing to decide yet on a task that waits for another one.
            if (links.isWaiting(category.linked(todo))) null else DecisionTasks.reasonFor(
                todo = todo,
                today = today,
                overdueDays = settings.decisionOverdueDays,
                parentOpen = category.tree.parentOf(todo)?.isDone == false,
                stepPlanned = DecisionTasks.hasPlannedStep(todo, category.tree),
            )?.let { DecisionItem(category, todo, it) }
        }
    }
    return DecisionTasks.sorted(items) { it.todo }
}

class HomeViewModel(
    private val fileRepository: FileRepository,
    private val appSettingsRepository: AppSettingsRepository,
) : ViewModel() {
    private val _uiState = MutableStateFlow(HomeUiState(isLoading = true))
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    private val _events = MutableSharedFlow<Event>()
    val events = _events.asSharedFlow()

    init {
        refresh()
    }

    fun refresh(showLoading: Boolean = true, showRefreshing: Boolean = false) {
        if (showRefreshing && _uiState.value.isRefreshing) return
        viewModelScope.launch {
            val startedAt = SystemClock.elapsedRealtime()
            if (showRefreshing) {
                _uiState.value = _uiState.value.copy(isRefreshing = true)
            }
            try {
                val folderUri = fileRepository.getFolderUri()
                if (folderUri == null) {
                    _events.emit(Event.RequireOnboarding)
                    _uiState.value = HomeUiState(isLoading = false)
                    return@launch
                }

                val shouldShowLoading =
                    !showRefreshing && (showLoading || _uiState.value.categories.isEmpty())
                if (shouldShowLoading) {
                    _uiState.value = _uiState.value.copy(isLoading = true)
                }
                val markers = appSettingsRepository.settings.first().toTaskMarkers()
                if (_uiState.value.categories.isEmpty()) {
                    // What the note index knows shows right away; the look at the folders follows.
                    val indexed = fileRepository.getIndexedCategories(markers)
                    if (indexed.isNotEmpty()) _uiState.value = _uiState.value.copy(isLoading = false, categories = indexed)
                }
                val result = fileRepository.getCategories(markers, fresh = showRefreshing)
                if (result.isFailure) {
                    fileRepository.clearFolderUri()
                    _events.emit(Event.ShowMessage(R.string.error_folder_invalid))
                    _events.emit(Event.RequireOnboarding)
                    _uiState.value = HomeUiState(isLoading = false)
                    return@launch
                }

                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    categories = result.getOrThrow(),
                )
                // Pulled down: tags, views and reminder profiles are looked at too.
                if (showRefreshing) launch { fileRepository.checkConfigNotes() }
            } finally {
                if (showRefreshing) {
                    awaitMinimumPullRefreshDuration(startedAt)
                    _uiState.value = _uiState.value.copy(isRefreshing = false)
                }
            }
        }
    }

    /** Ticks a task off (or on) right from the home screen; recurring tasks get their next instance. */
    fun toggleTodo(categoryUri: Uri, todo: Todo, options: CompletionOptions = CompletionOptions()) {
        viewModelScope.launch {
            val settings = appSettingsRepository.settings.first()
            val markers = settings.toTaskMarkers()
            val result = recordUndo(if (todo.isDone) UndoKind.UNCHECK else UndoKind.CHECK, todo.text) {
                fileRepository.updateLines(categoryUri) { lines ->
                    val index = if (todo.isDone) {
                        todo.lineIndex.takeIf { MarkdownParser.parse(lines, markers).any { it.lineIndex == todo.lineIndex && it.text == todo.text } }
                    } else {
                        MarkdownParser.locateOpenTodo(lines, todo.text, todo.lineIndex, markers)
                    } ?: return@updateLines null
                    TaskCompletion.toggle(lines, index, settings.enableTasksPluginSupport, options, markers = markers)
                }
            }
            when {
                result.isFailure -> _events.emit(Event.ShowMessage(R.string.error_write_failed))
                result.getOrNull() == null -> _events.emit(Event.ShowMessage(R.string.error_todo_changed_externally))
            }
            refresh(showLoading = false)
        }
    }

    // One decision after the other, so each finds the note as the one before left it.
    private val decisionMutex = Mutex()

    /** Writes what was decided about a task; the next one shows right away. */
    fun decide(categoryUri: Uri, todo: Todo, decision: TaskDecision) {
        val kind = when (decision) {
            is TaskDecision.Done -> UndoKind.CHECK
            TaskDecision.Delete -> UndoKind.DELETE
            is TaskDecision.Act -> decision.action.undoKind
            is TaskDecision.MoveTo, is TaskDecision.Someday -> UndoKind.EDIT
        }
        writeDecision(categoryUri, todo, kind) { lines, tasksPlugin, markers ->
            DecisionTasks.apply(lines, todo, decision, LocalDateTime.now(), tasksPlugin, markers)
        }
    }

    /** Writes the subtasks a task was split into instead of deciding on it as a whole. */
    fun split(categoryUri: Uri, todo: Todo, edit: SubtaskEdit) = writeSubtasks(categoryUri, todo, edit, hide = true)

    /** Writes [todo] as it was edited together with its subtasks. */
    fun editSubtasks(categoryUri: Uri, todo: Todo, edit: SubtaskEdit) = writeSubtasks(categoryUri, todo, edit, hide = false)

    private fun writeSubtasks(categoryUri: Uri, todo: Todo, edit: SubtaskEdit, hide: Boolean) {
        writeDecision(categoryUri, todo, UndoKind.EDIT, hide) { lines, tasksPlugin, markers ->
            SubtaskPlan.write(lines, todo, edit, tasksPlugin, markers)
        }
    }

    /**
     * Writes [todo] as it was edited; it stays to be decided on unless it has a day now. [onWritten]
     * gets the lines of the note once it is in there.
     */
    internal fun edit(categoryUri: Uri, todo: Todo, edit: TaskEdit, onWritten: (List<String>) -> Unit = {}) {
        writeDecision(categoryUri, todo, UndoKind.EDIT, hide = false, onWritten = onWritten) { lines, tasksPlugin, markers ->
            SubtaskPlan.editTask(lines, todo, edit.text, edit.meta.takeIf { tasksPlugin }, edit.moves, edit.tagChange, markers)
        }
    }

    private fun writeDecision(
        categoryUri: Uri,
        todo: Todo,
        kind: UndoKind,
        /** The next task shows right away, before this one is written. */
        hide: Boolean = true,
        onWritten: (List<String>) -> Unit = {},
        edit: (lines: List<String>, tasksPlugin: Boolean, markers: TaskMarkers) -> List<String>?,
    ) {
        val key = decisionKey(categoryUri, todo)
        if (key in _uiState.value.deciding) return
        if (hide) _uiState.update { it.copy(deciding = it.deciding + key) }
        viewModelScope.launch {
            try {
                decisionMutex.withLock {
                    val settings = appSettingsRepository.settings.first()
                    val markers = settings.toTaskMarkers()
                    val result = recordUndo(kind, todo.text) {
                        fileRepository.updateLines(categoryUri) { lines -> edit(lines, settings.enableTasksPluginSupport, markers) }
                    }
                    result.getOrNull()?.let(onWritten)
                    // Not awaited: the message would hold up the next decision.
                    when {
                        result.isFailure -> launch { _events.emit(Event.ShowMessage(R.string.error_write_failed)) }
                        result.getOrNull() == null -> launch { _events.emit(Event.ShowMessage(R.string.error_todo_changed_externally)) }
                    }
                    fileRepository.getCategories(markers).onSuccess { categories ->
                        _uiState.update { it.copy(categories = categories) }
                    }
                }
            } finally {
                _uiState.update { it.copy(deciding = it.deciding - key) }
            }
        }
    }

    /** Creates the list in [vault]; without one, `Name/List` picks a vault by name, else the default vault. */
    fun createCategory(name: String, vault: Uri? = null) {
        viewModelScope.launch {
            if (fileRepository.getFolderUri() == null) {
                _events.emit(Event.RequireOnboarding)
                return@launch
            }

            val created = if (vault != null) fileRepository.createCategory(vault, name) else fileRepository.createCategoryByName(name)
            if (created.isFailure) {
                _events.emit(Event.ShowMessage(R.string.error_write_failed))
                return@launch
            }
            _uiState.value = _uiState.value.copy(createdHere = _uiState.value.createdHere + created.getOrThrow())
            refresh()
        }
    }

    fun renameCategory(categoryUri: Uri, newName: String) {
        viewModelScope.launch {
            val result = fileRepository.renameCategory(categoryUri, newName)
            if (result.isFailure) {
                _events.emit(Event.ShowMessage(R.string.error_write_failed))
                return@launch
            }
            refresh()
        }
    }

    fun deleteCategory(categoryUri: Uri) {
        viewModelScope.launch {
            val result = fileRepository.deleteCategory(categoryUri)
            if (result.isFailure) {
                _events.emit(Event.ShowMessage(R.string.error_write_failed))
                return@launch
            }
            refresh()
        }
    }

    sealed interface Event {
        data class ShowMessage(@param:StringRes val messageResId: Int) : Event
        data object RequireOnboarding : Event
    }
}
