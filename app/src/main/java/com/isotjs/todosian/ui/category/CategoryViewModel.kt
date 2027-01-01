package com.isotjs.todosian.ui.category

import com.isotjs.todosian.utils.toMeta
import com.isotjs.todosian.utils.TaskAction
import com.isotjs.todosian.utils.TaskCompletion
import com.isotjs.todosian.utils.SubtaskEdit
import com.isotjs.todosian.ui.components.TaskEdit
import com.isotjs.todosian.utils.SubtaskPlan
import com.isotjs.todosian.utils.DateChecks
import com.isotjs.todosian.utils.CompletionOptions
import android.net.Uri
import android.os.SystemClock
import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.isotjs.todosian.R
import com.isotjs.todosian.data.FileRepository
import com.isotjs.todosian.data.model.Category
import com.isotjs.todosian.data.model.Todo
import com.isotjs.todosian.data.settings.AppSettingsRepository
import com.isotjs.todosian.ui.components.awaitMinimumPullRefreshDuration
import com.isotjs.todosian.sync.FolderChangeCheck
import com.isotjs.todosian.utils.MarkdownParser
import com.isotjs.todosian.utils.TaskMarkers
import kotlinx.coroutines.flow.MutableSharedFlow
import com.isotjs.todosian.utils.TagDefinitions
import com.isotjs.todosian.data.undo.UndoKind
import com.isotjs.todosian.data.undo.recordUndo
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

data class CategoryUiState(
    val isLoading: Boolean = false,
    val isRefreshing: Boolean = false,
    val title: String = "",
    val activeTodos: List<Todo> = emptyList(),
    val completedTodos: List<Todo> = emptyList(),
    val lines: List<String> = emptyList(),
    val moveTargets: List<MoveTarget>? = null,
    val isLoadingMoveTargets: Boolean = false,
    /** The list the task is moved out of, where choosing the target list starts. */
    val moveFrom: Category? = null,
    val tagDefinitions: TagDefinitions = TagDefinitions.EMPTY,
)

data class MoveTarget(
    val title: String,
    val uri: Uri,
    /** The list itself, for choosing it folder by folder. */
    val category: Category,
)

class CategoryViewModel(
    private val fileRepository: FileRepository,
    private val categoryUri: Uri,
    private val appSettingsRepository: AppSettingsRepository,
) : ViewModel() {

    // Tags last read come along at once, so the first rows already show their symbols.
    private val _uiState = MutableStateFlow(
        CategoryUiState(
            isLoading = true,
            tagDefinitions = runCatching { fileRepository.cachedTagDefinitions(categoryUri) }.getOrNull() ?: TagDefinitions.EMPTY,
        ),
    )
    val uiState: StateFlow<CategoryUiState> = _uiState.asStateFlow()

    private val _events = MutableSharedFlow<Event>()
    val events = _events.asSharedFlow()

    private val inFlightWrites = AtomicInteger(0)
    private val pendingRefreshFromObserver = AtomicBoolean(false)

    init {
        observeExternalChanges()
        viewModelScope.launch {
            // Another app changed the tags note while the list is open.
            FolderChangeCheck.configVersion.drop(1).collectLatest { refreshTags() }
        }
        refreshFromDisk(showLoading = true)
    }

    private fun observeExternalChanges() {        @OptIn(FlowPreview::class)
        viewModelScope.launch {
            fileRepository.observeDocumentChanges(categoryUri)
                .debounce(250)
                .catch {
                    // TODO: Pull to refresh.
                }
                .collectLatest {
                    if (inFlightWrites.get() > 0) {
                        pendingRefreshFromObserver.set(true)
                        return@collectLatest
                    }
                    refreshFromDisk(showLoading = false)
                }
        }
    }

    fun refreshFromDisk(showLoading: Boolean = false, pullRefresh: Boolean = false) {
        if (pullRefresh && _uiState.value.isRefreshing) return
        viewModelScope.launch {
            // The keyword note may have changed too (edited in Obsidian or synced).
            refreshTags()
            if (pullRefresh) fileRepository.checkConfigNotes()
        }
        viewModelScope.launch {
            val startedAt = SystemClock.elapsedRealtime()
            if (pullRefresh) {
                _uiState.value = _uiState.value.copy(isRefreshing = true)
            }
            try {
                val markers = currentMarkers()
                if (showLoading) {
                    _uiState.value = _uiState.value.copy(isLoading = true)
                }

                val nameResult = fileRepository.getDisplayName(categoryUri)
                val title = nameResult.getOrNull()?.removeSuffix(".md").orEmpty()

                val linesResult = fileRepository.readLines(categoryUri)
                if (linesResult.isFailure) {
                    _events.emit(Event.ShowMessage(R.string.error_read_failed))
                    _uiState.value = _uiState.value.copy(isLoading = false, title = title)
                    return@launch
                }

                val lines = linesResult.getOrThrow()
                if (!showLoading && lines == _uiState.value.lines) return@launch

                val todos = MarkdownParser.parse(lines, markers)
                val (completed, active) = todos.partition { it.isDone }

                _uiState.value = CategoryUiState(
                    isLoading = false,
                    isRefreshing = _uiState.value.isRefreshing,
                    title = title,
                    activeTodos = active.sortedBy { it.lineIndex },
                    completedTodos = completed.sortedBy { it.lineIndex },
                    lines = lines,
                    moveTargets = _uiState.value.moveTargets,
                    moveFrom = _uiState.value.moveFrom,
                    // Read on their own above; a fresh state must not drop them.
                    tagDefinitions = _uiState.value.tagDefinitions,
                )
            } finally {
                if (pullRefresh) {
                    awaitMinimumPullRefreshDuration(startedAt)
                    _uiState.value = _uiState.value.copy(isRefreshing = false)
                }
            }
        }
    }

    private suspend fun refreshTags() {
        val tags = fileRepository.getTagDefinitions(categoryUri)
        if (tags != _uiState.value.tagDefinitions) _uiState.update { it.copy(tagDefinitions = tags) }
    }

    fun loadMoveTargets() {
        val state = _uiState.value
        if (state.moveTargets != null || state.isLoadingMoveTargets) return

        _uiState.value = state.copy(isLoadingMoveTargets = true)
        viewModelScope.launch {
            val all = fileRepository.getCategories().getOrElse { emptyList() }
            val targets = all
                .filterNot { it.uri == categoryUri }
                .map { MoveTarget(title = it.displayName, uri = it.uri, category = it) }
                .sortedBy { it.title.lowercase() }

            _uiState.value = _uiState.value.copy(
                moveTargets = targets,
                moveFrom = all.firstOrNull { it.uri == categoryUri },
                isLoadingMoveTargets = false,
            )
        }
    }

    fun toggleTodo(todo: Todo, enableTasksPluginSupport: Boolean, options: CompletionOptions = CompletionOptions()) {
        editTodoLine(todo, undo = (if (todo.isDone) UndoKind.UNCHECK else UndoKind.CHECK) to todo.text) { lines, index, markers ->
            TaskCompletion.toggle(
                lines = lines,
                lineIndex = index,
                enableTasksPlugin = enableTasksPluginSupport,
                options = options,
                markers = markers,
            )
        }
    }

    /** Writes the subtasks of [parent] from the overview, all in one go. */
    fun editSubtasks(parent: Todo, edit: SubtaskEdit, enableTasksPluginSupport: Boolean, onWritten: (List<String>) -> Unit = {}) {
        editLines(undo = UndoKind.EDIT to (edit.parentText ?: parent.text), onWritten = onWritten) { lines, markers ->
            SubtaskPlan.write(lines, parent, edit, enableTasksPluginSupport, markers)
        }
    }

    /** Writes [todo] as it was edited; [onWritten] gets the lines of the note once it is in there. */
    internal fun editTodo(todo: Todo, edit: TaskEdit, enableTasksPluginSupport: Boolean, onWritten: (List<String>) -> Unit = {}) {
        editTodoLine(todo, undo = UndoKind.EDIT to edit.text, onWritten = onWritten) { current, index, markers ->
            val change = edit.tagChange
            val lines = if (change == null) current else SubtaskPlan.applyTagChange(current, index, change, markers)
            if (enableTasksPluginSupport) {
                MarkdownParser.editTodo(
                    lines = DateChecks.applyMoves(lines, index, todo.toMeta(), edit.meta, edit.moves, markers),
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

    fun act(todo: Todo, action: TaskAction, enableTasksPluginSupport: Boolean) {
        editTodoLine(todo, undo = action.undoKind to todo.text) { lines, index, markers ->
            action.apply(lines, index, enableTasksPluginSupport, markers)
        }
    }

    fun deleteTodo(todo: Todo) {
        editTodoLine(todo, undo = UndoKind.DELETE to todo.text) { lines, index, _ ->
            MarkdownParser.tryDeleteTodoWithSubtasks(lines, index)
        }
    }

    /**
     * Applies an edit of the line [todo] was parsed from. The edit runs twice: on the lines shown
     * (for an instant UI update) and on the file as it is right before writing, where the line is
     * looked up again so a newer version written by another app is never overwritten.
     */
    private fun editTodoLine(
        todo: Todo,
        undo: Pair<UndoKind, String>? = null,
        onWritten: (List<String>) -> Unit = {},
        edit: (lines: List<String>, lineIndex: Int, markers: TaskMarkers) -> List<String>?,
    ) {
        val expectedLine = _uiState.value.lines.getOrNull(todo.lineIndex)
        editLines(undo, onWritten) { lines, markers ->
            if (expectedLine == null) return@editLines null
            val index = MarkdownParser.locateTodoLine(lines, todo.lineIndex, expectedLine)
                ?: return@editLines null
            edit(lines, index, markers)
        }
    }

    /** [edit] returns null when it cannot be applied to the given lines; [undo] records it for "undo". */
    private fun editLines(
        undo: Pair<UndoKind, String>? = null,
        onWritten: (List<String>) -> Unit = {},
        edit: (lines: List<String>, markers: TaskMarkers) -> List<String>?,
    ) {
        viewModelScope.launch {
            val markers = currentMarkers()
            val previousLines = _uiState.value.lines
            val optimisticLines = edit(previousLines, markers)
            if (optimisticLines == null) {
                _events.emit(Event.ShowMessage(R.string.error_read_failed))
                refreshFromDisk(showLoading = false)
                return@launch
            }
            if (optimisticLines == previousLines) {
                onWritten(previousLines)
                return@launch
            }

            applyLines(optimisticLines, markers)

            inFlightWrites.incrementAndGet()
            try {
                val write = suspend { fileRepository.updateLines(categoryUri) { freshLines -> edit(freshLines, markers) } }
                val result = if (undo != null) recordUndo(undo.first, undo.second) { write() } else write()
                result.onSuccess { writtenLines ->
                    if (writtenLines != null) onWritten(writtenLines)
                    when {
                        writtenLines == null -> {
                            _events.emit(Event.ShowMessage(R.string.error_todo_changed_externally))
                            pendingRefreshFromObserver.set(true)
                        }
                        // Show what is on disk now, unless a later edit is still being saved.
                        inFlightWrites.get() == 1 -> applyLines(writtenLines, markers)
                        else -> pendingRefreshFromObserver.set(true)
                    }
                }.onFailure {
                    if (_uiState.value.lines == optimisticLines) {
                        applyLines(previousLines, markers)
                    }
                    _events.emit(Event.ShowMessage(R.string.error_write_failed))
                }
            } finally {
                onWriteFinishedMaybeRefresh()
            }
        }
    }

    private fun onWriteFinishedMaybeRefresh() {
        val remaining = inFlightWrites.decrementAndGet().coerceAtLeast(0)
        if (remaining == 0 && pendingRefreshFromObserver.getAndSet(false)) {
            refreshFromDisk(showLoading = false)
        }
    }

    private fun applyLines(lines: List<String>, markers: TaskMarkers) {
        val todos = MarkdownParser.parse(lines, markers)
        val (completed, active) = todos.partition { it.isDone }
        _uiState.value = _uiState.value.copy(
            activeTodos = active.sortedBy { it.lineIndex },
            completedTodos = completed.sortedBy { it.lineIndex },
            lines = lines,
            moveTargets = _uiState.value.moveTargets,
        )
    }

    private suspend fun currentMarkers(): TaskMarkers =
        appSettingsRepository.settings.first().toTaskMarkers()

    sealed interface Event {
        data class ShowMessage(@param:StringRes val messageResId: Int) : Event
    }
}
