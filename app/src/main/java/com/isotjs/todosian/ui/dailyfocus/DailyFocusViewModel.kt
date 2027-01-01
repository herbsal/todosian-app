package com.isotjs.todosian.ui.dailyfocus

import com.isotjs.todosian.utils.Dependencies
import com.isotjs.todosian.utils.LinkedTask
import com.isotjs.todosian.utils.toMeta
import com.isotjs.todosian.utils.TaskTree
import com.isotjs.todosian.utils.TaskAction
import com.isotjs.todosian.utils.TaskCompletion
import com.isotjs.todosian.utils.SubtaskEdit
import com.isotjs.todosian.ui.components.TaskEdit
import com.isotjs.todosian.utils.SubtaskPlan
import com.isotjs.todosian.utils.DateChecks
import com.isotjs.todosian.utils.CompletionOptions
import com.isotjs.todosian.utils.DailyFocusFilter
import android.net.Uri
import androidx.core.net.toUri
import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.isotjs.todosian.data.undo.UndoKind
import com.isotjs.todosian.data.undo.recordUndo
import com.isotjs.todosian.R
import com.isotjs.todosian.data.FileRepository
import com.isotjs.todosian.data.model.Todo
import com.isotjs.todosian.data.model.priorityRank
import com.isotjs.todosian.data.settings.AppSettingsRepository
import com.isotjs.todosian.data.settings.DailyFocusRange
import com.isotjs.todosian.utils.MarkdownParser
import com.isotjs.todosian.utils.TaskMarkers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

data class DailyFocusTask(
    val todo: Todo,
    val categoryUri: Uri,
    val categoryName: String,
    /** The vault the list belongs to; null when unknown. */
    val vault: Uri? = null,
    /** The list's path inside its vault, shown next to the vault's dot. */
    val listName: String = categoryName,
    /** All tasks of the list, for subtasks and their tasks. */
    val tree: TaskTree? = null,
    /** The due task that waits for this one. */
    val holdsUp: Todo? = null,
)

data class DailyFocusUiState(
    val isLoading: Boolean = true,
    val tasks: List<DailyFocusTask> = emptyList(),

    internal val lineCache: Map<String, List<String>> = emptyMap(),
    internal val categoryNames: Map<String, String> = emptyMap(),
    internal val categoryVaults: Map<String, Pair<Uri?, String>> = emptyMap(),
)

class DailyFocusViewModel(
    private val fileRepository: FileRepository,
    val range: DailyFocusRange,
    val enableTasksPluginSupport: Boolean,
    private val appSettingsRepository: AppSettingsRepository,
    /** For a saved view: every open task, not only the ones due. */
    private val showAllOpen: Boolean = false,
) : ViewModel() {

    private val _uiState = MutableStateFlow(DailyFocusUiState(isLoading = true))
    val uiState: StateFlow<DailyFocusUiState> = _uiState.asStateFlow()

    private val _events = MutableSharedFlow<Event>()
    val events = _events.asSharedFlow()

    private val inFlightWrites = AtomicInteger(0)
    private val pendingRefreshFromObserver = AtomicBoolean(false)

    init {
        observeExternalChanges()
        refreshFromDisk(showLoading = true)
    }

    private fun observeExternalChanges() {
        if (fileRepository.getFolderUri() == null) return
        @OptIn(FlowPreview::class)
        viewModelScope.launch {
            fileRepository.observeAllMarkdownFilesChanges()
                .debounce(350)
                .catch { /* best-effort */ }
                .collectLatest {
                    if (inFlightWrites.get() > 0) {
                        pendingRefreshFromObserver.set(true)
                        return@collectLatest
                    }
                    refreshFromDisk(showLoading = false)
                }
        }
    }

    fun refreshFromDisk(showLoading: Boolean = true) {
        viewModelScope.launch {
            val markers = currentMarkers()
            if (showLoading) {
                _uiState.value = _uiState.value.copy(isLoading = true)
            }

            val today = LocalDate.now().toString()
            val categoriesResult = fileRepository.getCategories(markers)
            if (categoriesResult.isFailure) {
                _uiState.value = DailyFocusUiState(isLoading = false)
                return@launch
            }

            val categories = categoriesResult.getOrThrow()
            val trees = mutableMapOf<String, TaskTree>()
            val lineCache = mutableMapOf<String, List<String>>()
            val categoryNames = mutableMapOf<String, String>()
            val categoryVaults = mutableMapOf<String, Pair<Uri?, String>>()

            for (category in categories) {
                val linesResult = fileRepository.readLines(category.uri)
                if (linesResult.isFailure) continue

                val lines = linesResult.getOrThrow()
                val uriKey = category.uri.toString()
                lineCache[uriKey] = lines
                categoryNames[uriKey] = category.displayName
                categoryVaults[uriKey] = category.vault to category.pathInVault

                trees[uriKey] = TaskTree(MarkdownParser.parse(lines, markers))
            }

            _uiState.value = DailyFocusUiState(
                isLoading = false,
                tasks = sortTasks(focusTasks(trees, categoryNames, categoryVaults, today)),
                lineCache = lineCache,
                categoryNames = categoryNames,
                categoryVaults = categoryVaults,
            )
        }
    }

    fun toggleTodo(task: DailyFocusTask, options: CompletionOptions = CompletionOptions()) {
        editTaskLine(task, (if (task.todo.isDone) UndoKind.UNCHECK else UndoKind.CHECK) to task.todo.text) { lines, index, markers ->
            TaskCompletion.toggle(
                lines = lines,
                lineIndex = index,
                enableTasksPlugin = enableTasksPluginSupport,
                options = options,
                markers = markers,
            )
        }
    }

    /** Writes [task] as it was edited; [onWritten] gets the lines of its note once it is in there. */
    internal fun editTodo(task: DailyFocusTask, edit: TaskEdit, onWritten: (List<String>) -> Unit = {}) {
        editTaskLine(task, UndoKind.EDIT to edit.text, onWritten) { current, index, markers ->
            val change = edit.tagChange
            val lines = if (change == null) current else SubtaskPlan.applyTagChange(current, index, change, markers)
            if (enableTasksPluginSupport) {
                MarkdownParser.editTodo(
                    lines = DateChecks.applyMoves(lines, index, task.todo.toMeta(), edit.meta, edit.moves, markers),
                    lineIndex = index,
                    newText = edit.text,
                    meta = edit.meta,
                    enableTasksPlugin = true,
                    markers = markers,
                )
            } else {
                MarkdownParser.tryEditTodoText(lines, index, edit.text, markers)
            }
        }
    }

    /** Writes the subtasks of [task] from the overview, all in one go. */
    fun editSubtasks(task: DailyFocusTask, edit: SubtaskEdit, onWritten: (List<String>) -> Unit = {}) {
        editTaskLine(task, UndoKind.EDIT to (edit.parentText ?: task.todo.text), onWritten) { lines, _, markers ->
            SubtaskPlan.write(lines, task.todo, edit, enableTasksPluginSupport, markers)
        }
    }

    fun act(task: DailyFocusTask, action: TaskAction) {
        editTaskLine(task, action.undoKind to task.todo.text) { lines, index, markers ->
            action.apply(lines, index, enableTasksPluginSupport, markers)
        }
    }

    fun linesOf(task: DailyFocusTask): List<String> = currentLinesFor(task)

    fun deleteTodo(task: DailyFocusTask) {
        editTaskLine(task, UndoKind.DELETE to task.todo.text) { lines, index, _ ->
            MarkdownParser.tryDeleteTodoWithSubtasks(lines, index)
        }
    }

    /**
     * Applies an edit of the line [task] was parsed from, first to the cached lines for an instant
     * UI update, then to the file as it is right before writing. The line is looked up again in the
     * fresh content, so a newer version written by another app is never overwritten.
     */
    private fun editTaskLine(
        task: DailyFocusTask,
        undo: Pair<UndoKind, String>,
        onWritten: (List<String>) -> Unit = {},
        edit: (lines: List<String>, lineIndex: Int, markers: TaskMarkers) -> List<String>?,
    ) {
        viewModelScope.launch {
            val markers = currentMarkers()
            val previousLines = currentLinesFor(task)
            val expectedLine = previousLines.getOrNull(task.todo.lineIndex)

            fun editOf(lines: List<String>): List<String>? {
                if (expectedLine == null) return null
                val index = MarkdownParser.locateTodoLine(lines, task.todo.lineIndex, expectedLine) ?: return null
                return edit(lines, index, markers)
            }

            val optimisticLines = editOf(previousLines)
            if (optimisticLines == null) {
                _events.emit(Event.ShowMessage(R.string.error_read_failed))
                refreshFromDisk(showLoading = false)
                return@launch
            }
            if (optimisticLines == previousLines) {
                onWritten(previousLines)
                return@launch
            }

            applyLines(task.categoryUri, optimisticLines, markers)

            inFlightWrites.incrementAndGet()
            try {
                val result = recordUndo(undo.first, undo.second) {
                    fileRepository.updateLines(task.categoryUri) { freshLines -> editOf(freshLines) }
                }
                result.onSuccess { writtenLines ->
                    if (writtenLines != null) onWritten(writtenLines)
                    when {
                        writtenLines == null -> {
                            _events.emit(Event.ShowMessage(R.string.error_todo_changed_externally))
                            pendingRefreshFromObserver.set(true)
                        }
                        // Show what is on disk now, unless a later edit is still being saved.
                        inFlightWrites.get() == 1 -> applyLines(task.categoryUri, writtenLines, markers)
                        else -> pendingRefreshFromObserver.set(true)
                    }
                }.onFailure {
                    if (currentLinesFor(task) == optimisticLines) {
                        applyLines(task.categoryUri, previousLines, markers)
                    }
                    _events.emit(Event.ShowMessage(R.string.error_write_failed))
                }
            } finally {
                onWriteFinishedMaybeRefresh()
            }
        }
    }

    sealed interface Event {
        data class ShowMessage(@param:StringRes val messageResId: Int) : Event
    }

    private fun currentLinesFor(task: DailyFocusTask): List<String> =
        _uiState.value.lineCache[task.categoryUri.toString()] ?: emptyList()

    private suspend fun currentMarkers(): TaskMarkers =
        appSettingsRepository.settings.first().toTaskMarkers()

    // Replicates the logic from refreshFromDisk but only for a single file, used for optimistic updates after mutations.
    private fun applyLines(categoryUri: Uri, newLines: List<String>, markers: TaskMarkers) {
        val today = LocalDate.now().toString()
        val current = _uiState.value
        val uriKey = categoryUri.toString()

        // Rebuild the cache with the updated file's lines.
        val newCache = current.lineCache.toMutableMap()
        newCache[uriKey] = newLines

        val trees = newCache.mapValues { (_, lines) -> TaskTree(MarkdownParser.parse(lines, markers)) }

        _uiState.value = current.copy(
            tasks = sortTasks(focusTasks(trees, current.categoryNames, current.categoryVaults, today)),
            lineCache = newCache,
        )
    }

    /** The tasks to show of the lists [trees], by the lists' URIs. A saved view shows waiting ones too. */
    private fun focusTasks(
        trees: Map<String, TaskTree>,
        names: Map<String, String>,
        vaults: Map<String, Pair<Uri?, String>>,
        today: String,
    ): List<DailyFocusTask> {
        fun linked(uri: String, todo: Todo) = LinkedTask(vaults[uri]?.first?.toString().orEmpty(), uri, todo)
        val links = if (showAllOpen || !enableTasksPluginSupport) Dependencies.NONE else {
            Dependencies(trees.flatMap { (uri, tree) -> tree.todos.map { linked(uri, it) } })
        }
        val focus = links.focus { showAllOpen || DailyFocusFilter.matches(it.todo, range, today) }
        val tasks = mutableListOf<DailyFocusTask>()
        for ((uriString, tree) in trees) {
            val uri = uriString.toUri()
            val categoryName = names[uriString] ?: continue
            val (vault, listName) = vaults[uriString] ?: (null to categoryName)

            tree.todos
                .filter { !it.isDone && linked(uriString, it) in focus }
                .forEach { todo ->
                    tasks.add(
                        DailyFocusTask(
                            todo = todo,
                            categoryUri = uri,
                            categoryName = categoryName,
                            vault = vault,
                            listName = listName,
                            tree = tree,
                            holdsUp = focus.waiterOf(linked(uriString, todo).key),
                        ),
                    )
                }
        }
        return tasks
    }

    private fun onWriteFinishedMaybeRefresh() {
        val remaining = inFlightWrites.decrementAndGet().coerceAtLeast(0)
        if (remaining == 0 && pendingRefreshFromObserver.getAndSet(false)) {
            refreshFromDisk(showLoading = false)
        }
    }
}

// Sort: day (due, else ⏰, else scheduled) earliest -> highest priority -> category name -> line index.
private fun sortTasks(tasks: List<DailyFocusTask>): List<DailyFocusTask> {
    return tasks.sortedWith(
        compareBy<DailyFocusTask> { DailyFocusFilter.dayOf(it.todo) == null }
            .thenBy { DailyFocusFilter.dayOf(it.todo) ?: "" }
            .thenByDescending { it.todo.priority.priorityRank() }
            .thenBy { it.categoryName.lowercase() }
            .thenBy { it.todo.lineIndex },
    )
}
