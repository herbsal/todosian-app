package com.isotjs.todosian.ui.category

import com.isotjs.todosian.utils.LinkedTask
import com.isotjs.todosian.utils.TaskTree
import com.isotjs.todosian.utils.RelatedMoves
import com.isotjs.todosian.utils.ListRow
import com.isotjs.todosian.utils.ListBlocks
import com.isotjs.todosian.utils.DateChecks
import com.isotjs.todosian.ui.components.AskWhenSheetIsUp
import com.isotjs.todosian.ui.components.LocalTaskSelection
import com.isotjs.todosian.ui.components.SelectionBar
import com.isotjs.todosian.ui.components.SelectionSource
import com.isotjs.todosian.ui.components.TaskEndActions
import com.isotjs.todosian.ui.components.TaskItem
import com.isotjs.todosian.ui.components.TaskPlaceInVault
import com.isotjs.todosian.ui.components.TaskSelection
import com.isotjs.todosian.ui.components.WaitForEditor
import com.isotjs.todosian.ui.components.linkNote
import com.isotjs.todosian.ui.components.RoutineHistoryCard
import com.isotjs.todosian.ui.components.lastDoneOf
import com.isotjs.todosian.ui.components.rememberDependencies
import com.isotjs.todosian.ui.components.subtaskBadge
import com.isotjs.todosian.ui.components.rememberTaskCompleter
import com.isotjs.todosian.ui.components.DateCheckHints
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.LazyListScope
import com.isotjs.todosian.utils.TagDisplaySettings
import android.net.Uri
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import com.isotjs.todosian.ui.components.rememberVaults
import com.isotjs.todosian.ui.components.ListBrowser
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SegmentedButton
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Article
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.outlined.Checklist
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusEvent
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.isotjs.todosian.R
import com.isotjs.todosian.ui.components.UndoSnackbarEffect
import com.isotjs.todosian.ui.preview.NotePreviewSheet
import com.isotjs.todosian.ui.preview.ShowInNoteButton
import com.isotjs.todosian.data.FileRepository
import com.isotjs.todosian.data.model.Todo
import com.isotjs.todosian.data.settings.AppSettingsRepository
import com.isotjs.todosian.data.settings.TodoGrouping
import com.isotjs.todosian.data.VaultSync
import com.isotjs.todosian.ui.components.FilterEmptyText
import com.isotjs.todosian.ui.components.TaskFilterBar
import com.isotjs.todosian.ui.components.rememberFilterBar
import com.isotjs.todosian.ui.components.rememberSavedViews
import com.isotjs.todosian.utils.FilterSelection
import com.isotjs.todosian.utils.FilterTask
import com.isotjs.todosian.utils.SavedViews
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.isotjs.todosian.ui.components.TagQuickPicker
import com.isotjs.todosian.ui.components.AiCleanupButton
import com.isotjs.todosian.ui.components.AiCleanupNotice
import com.isotjs.todosian.ui.components.AiCleanupState
import com.isotjs.todosian.ui.components.FieldWithEdgeButtons
import com.isotjs.todosian.ui.components.aiCleanupShown
import com.isotjs.todosian.ui.components.fieldValueFor
import com.isotjs.todosian.ui.components.clearFocusOnTap
import com.isotjs.todosian.ui.components.KeyboardFirstBackHandler
import com.isotjs.todosian.ui.components.AddTaskSheet
import com.isotjs.todosian.ui.components.AiTagIdeas
import com.isotjs.todosian.ui.components.AiTagIdeasState
import com.isotjs.todosian.ui.components.OpenSubtaskPlan
import com.isotjs.todosian.ui.components.PlaceTaskDialog
import com.isotjs.todosian.ui.components.PlacedTask
import com.isotjs.todosian.ui.components.SubtaskOverviewDialog
import com.isotjs.todosian.ui.components.SubtaskTagChangeDialog
import com.isotjs.todosian.ui.components.SubtasksButton
import com.isotjs.todosian.data.model.Category
import androidx.compose.runtime.produceState
import com.isotjs.todosian.ui.components.oneLineValue
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.runtime.SideEffect
import androidx.compose.material3.SheetValue
import com.isotjs.todosian.ui.components.TaskTextField
import com.isotjs.todosian.ui.components.TasksMetaEditor
import com.isotjs.todosian.ui.components.TodoRow
import com.isotjs.todosian.ui.components.TodoSortMenu
import com.isotjs.todosian.ui.components.groupedRowShape
import com.isotjs.todosian.utils.TodoSorting
import com.isotjs.todosian.ui.components.TodoSheetMode
import com.isotjs.todosian.ui.components.TodosianDimens
import com.isotjs.todosian.ui.components.TodosianEmptyState
import com.isotjs.todosian.ui.components.TodosianLoadingIndicator
import com.isotjs.todosian.ui.components.TodosianPullToRefreshBox
import com.isotjs.todosian.ui.components.TodosianSectionHeader
import com.isotjs.todosian.ui.components.todosianFabShape
import com.isotjs.todosian.utils.MarkdownParser
import com.isotjs.todosian.utils.ParentTagChange
import com.isotjs.todosian.utils.SubtaskPlan
import com.isotjs.todosian.utils.TagDisplay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import java.time.LocalDate
import com.isotjs.todosian.utils.toMeta

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun CategoryScreen(
    fileRepository: FileRepository,
    appSettingsRepository: AppSettingsRepository,
    categoryUri: Uri,
    onBack: () -> Unit,
    /** Opens the settings where this list can be hidden. */
    onHide: () -> Unit,
    modifier: Modifier = Modifier,
    autoOpenAddTodo: Boolean = false,
    initialAddText: String = "",
    /** The text of a task to open for editing at once (tapped in the widget), with its line as a hint. */
    editTodoText: String? = null,
    editTodoLine: Int = -1,
    /** The encoded [FilterSelection] of the tab the list was opened from. */
    initialFilter: String = "",
) {
    val viewModel: CategoryViewModel = viewModel(
        factory = CategoryViewModelFactory(
            fileRepository = fileRepository,
            categoryUri = categoryUri,
            appSettingsRepository = appSettingsRepository,
        ),
    )
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    // The note may have changed while the app was away (widget toggle, Obsidian edit, sync);
    // re-read the file whenever the screen becomes visible again.
    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(lifecycleOwner, viewModel) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            viewModel.refreshFromDisk(showLoading = false)
        }
    }

    val settings by appSettingsRepository.settings.collectAsStateWithLifecycle(
        initialValue = remember { appSettingsRepository.current },
    )

    val tagDisplay = remember(settings.tagDisplay) { TagDisplaySettings.decode(settings.tagDisplay) }

    val resources = LocalResources.current
    val snackbarHostState = remember { SnackbarHostState() }
    UndoSnackbarEffect(snackbarHostState, fileRepository) { viewModel.refreshFromDisk(showLoading = false) }
    LaunchedEffect(viewModel) {
        viewModel.events.collectLatest { event ->
            when (event) {
                is CategoryViewModel.Event.ShowMessage -> {
                    snackbarHostState.showSnackbar(resources.getString(event.messageResId))
                }
            }
        }
    }

    val scope = rememberCoroutineScope()
    // A draft with changes is not dropped by a swipe, a tap beside the sheet or Back: first ask.
    var askDiscardDraft by remember { mutableStateOf(false) }
    var discardRequested by remember { mutableStateOf(false) }
    var draftChanged by remember { mutableStateOf(false) }
    var closingSheet by remember { mutableStateOf(false) }
    val todoSheetState = rememberModalBottomSheetState(
        skipPartiallyExpanded = true,
        confirmValueChange = { value ->
            if (value == SheetValue.Hidden && draftChanged && !closingSheet) {
                // Only noted here: the question comes once the sheet is back up (see AskWhenSheetIsUp).
                if (!askDiscardDraft) discardRequested = true
                false
            } else {
                true
            }
        },
    )
    val moveSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var sheetMode by remember { mutableStateOf<TodoSheetMode.Edit?>(null) }
    var sheetText by remember { mutableStateOf("") }
    var sheetMeta by remember { mutableStateOf(MarkdownParser.TasksMeta()) }
    var sheetMoves by remember { mutableStateOf(RelatedMoves()) }
    val completer = rememberTaskCompleter()
    var deleteTodoTarget by remember { mutableStateOf<Todo?>(null) }
    var deleteTodoHasSubtasks by remember { mutableStateOf(false) }
    var moveTodoTarget by remember { mutableStateOf<Todo?>(null) }
    var showCopyOption by remember { mutableStateOf(false) }
    var placeTask by remember { mutableStateOf<PlacedTask?>(null) }
    val sheetTree = remember(uiState.activeTodos, uiState.completedTodos) { TaskTree(uiState.activeTodos + uiState.completedTodos) }
    var subtaskPlan by remember { mutableStateOf<OpenSubtaskPlan?>(null) }
    fun openEdit(todo: Todo) {
        // With others above or below it, all of them are edited together.
        OpenSubtaskPlan.forEdit(settings, todo, sheetTree, uiState.tagDefinitions)?.let {
            subtaskPlan = it
            return
        }
        sheetMode = TodoSheetMode.Edit(todo)
        sheetText = todo.text
        sheetMeta = todo.toMeta()
    }
    // A task tapped in the widget opens for editing once the list is read: found by its line and text.
    var openedFromWidget by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(uiState.activeTodos, uiState.completedTodos, editTodoText) {
        val wanted = editTodoText ?: return@LaunchedEffect
        if (openedFromWidget) return@LaunchedEffect
        val todos = uiState.activeTodos + uiState.completedTodos
        val todo = todos.firstOrNull { it.lineIndex == editTodoLine && it.text == wanted }
            ?: todos.firstOrNull { it.text == wanted }
            ?: return@LaunchedEffect
        openedFromWidget = true
        openEdit(todo)
    }
    // What the sheet held when it opened, to tell whether the draft has changed since.
    val sheetOpened = remember(sheetMode) { sheetText to sheetMeta }
    val changed = sheetMode != null && (sheetText to sheetMeta) != sheetOpened
    SideEffect { draftChanged = changed }
    val closeSheet: () -> Unit = {
        closingSheet = false
        sheetMode = null
        sheetText = ""
        sheetMeta = MarkdownParser.TasksMeta()
        sheetMoves = RelatedMoves()
    }
    AskWhenSheetIsUp(todoSheetState, discardRequested) {
        discardRequested = false
        askDiscardDraft = true
    }
    if (askDiscardDraft) {
        AlertDialog(
            onDismissRequest = { askDiscardDraft = false },
            title = { Text(text = stringResource(R.string.category_discard_draft_title)) },
            text = { Text(text = stringResource(R.string.category_discard_draft_message)) },
            confirmButton = {
                TextButton(onClick = {
                    askDiscardDraft = false
                    scope.launch {
                        closingSheet = true
                        todoSheetState.hide()
                        closeSheet()
                    }
                }) { Text(text = stringResource(R.string.category_discard_draft_discard)) }
            },
            dismissButton = {
                TextButton(onClick = { askDiscardDraft = false }) {
                    Text(text = stringResource(R.string.category_discard_draft_keep))
                }
            },
        )
    }

    // New tasks: the same "Add task" sheet as everywhere, with this list chosen and changeable.
    var addTaskText by remember { mutableStateOf<String?>(null) }
    // A task shown in its note; while it is being edited, above the sheet, so the draft stays.
    var previewTodo by remember { mutableStateOf<Todo?>(null) }
    var autoOpenedAddTodo by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (autoOpenAddTodo && !autoOpenedAddTodo) {
            autoOpenedAddTodo = true
            addTaskText = initialAddText
        }
    }
    // Read ahead while the sheet is closed, so it opens with the right vault and list right away.
    val addTaskLists by produceState(emptyList<Category>(), addTaskText != null, uiState.isLoading) {
        val needed = if (addTaskText != null) value.isEmpty() else !uiState.isLoading
        if (needed) {
            value = fileRepository.getIndexedCategories(settings.toTaskMarkers()).ifEmpty {
                fileRepository.getCategories(settings.toTaskMarkers()).getOrNull().orEmpty()
            }
        }
    }
    addTaskText?.let { initialText ->
        AddTaskSheet(
            categories = addTaskLists,
            settings = settings,
            fileRepository = fileRepository,
            appSettingsRepository = appSettingsRepository,
            initialListUri = categoryUri,
            initialListName = uiState.title.ifBlank { null },
            initialText = initialText,
            onDismiss = { addTaskText = null },
            onSaved = { listName ->
                addTaskText = null
                viewModel.refreshFromDisk(showLoading = false)
                if (listName != uiState.title.substringAfterLast('/')) {
                    scope.launch { snackbarHostState.showSnackbar(resources.getString(R.string.quick_add_saved, listName)) }
                }
            },
            onFailed = {
                scope.launch { snackbarHostState.showSnackbar(resources.getString(R.string.quick_add_failed)) }
            },
        )
    }

    subtaskPlan?.let { plan ->
        LaunchedEffect(uiState.tagDefinitions) { plan.state.applyDefinitions(uiState.tagDefinitions) }
        SubtaskOverviewDialog(
            state = plan.state,
            settings = settings,
            appSettingsRepository = appSettingsRepository,
            fileRepository = fileRepository,
            noteUri = categoryUri,
            focusNewStep = plan.addStep,
            title = if (plan.isEdit) R.string.category_edit_todo_title else R.string.subtask_plan_title,
            initialStep = plan.openStep,
            onShowNote = { previewTodo = it },
            onAction = if (sheetMode != null) null else {
                { todo, action ->
                    subtaskPlan = null
                    viewModel.act(todo, action, settings.enableTasksPluginSupport)
                }
            },
            onDismiss = { subtaskPlan = null },
            onDone = {
                if (plan.isChanged) {
                    viewModel.editSubtasks(plan.task, plan.edit(settings.enableTasksPluginSupport), settings.enableTasksPluginSupport)
                }
                subtaskPlan = null
                if (sheetMode != null) {
                    scope.launch {
                        closingSheet = true
                        todoSheetState.hide()
                        closeSheet()
                    }
                }
            },
        )
    }

    fun saveEdit(todo: Todo, tagChange: ParentTagChange?) {
        viewModel.editTodo(
            todo = todo,
            newText = sheetText,
            meta = if (settings.enableTasksPluginSupport) sheetMeta else null,
            enableTasksPluginSupport = settings.enableTasksPluginSupport,
            moves = sheetMoves,
            tagChange = tagChange,
        )
        scope.launch {
            closingSheet = true
            todoSheetState.hide()
            closeSheet()
        }
    }
    var askTagChange by remember { mutableStateOf<ParentTagChange?>(null) }
    askTagChange?.let { change ->
        val todo = sheetMode?.todo ?: return@let
        SubtaskTagChangeDialog(
            title = TagDisplay.split(sheetText, uiState.tagDefinitions, TagDisplaySettings()).title,
            change = change,
            affected = SubtaskPlan.affected(sheetTree, todo, change),
            onAnswer = { follow ->
                askTagChange = null
                saveEdit(todo, change.takeIf { follow })
            },
            onDismiss = { askTagChange = null },
        )
    }

    sheetMode?.let { mode ->
        ModalBottomSheet(
            onDismissRequest = closeSheet,
            sheetState = todoSheetState,
        ) {
            KeyboardFirstBackHandler()
            val scrollState = rememberScrollState()
            var sheetField by remember(mode) { mutableStateOf(TextFieldValue()) }
            val aiCleanup = remember(mode) { AiCleanupState<String>() }
            val aiTags = remember(mode) { AiTagIdeasState() }
            val aiShown = aiCleanupShown(settings)
            val todoTextBringIntoView = remember { BringIntoViewRequester() }
            val recurrenceBringIntoView = remember { BringIntoViewRequester() }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .windowInsetsPadding(WindowInsets.ime)
                    .padding(bottom = 16.dp)
                    .verticalScroll(scrollState)
                    .clearFocusOnTap(),
            ) {
                FieldWithEdgeButtons(
                    title = { Text(text = stringResource(R.string.category_edit_todo_title), style = MaterialTheme.typography.titleLarge) },
                    buttons = {
                        ShowInNoteButton(onClick = { previewTodo = mode.todo })
                        if (aiShown) {
                            AiCleanupButton(
                                state = aiCleanup,
                                settings = settings,
                                appSettingsRepository = appSettingsRepository,
                                currentText = { sheetText },
                                snapshot = { sheetText },
                                onCleaned = { cleaned ->
                                    sheetField = TextFieldValue(cleaned, TextRange(cleaned.length))
                                    sheetText = cleaned
                                },
                                markers = settings.toTaskMarkers(),
                                onAnswered = { aiTags.ask(sheetText, uiState.tagDefinitions) },
                            )
                        }
                        if (!mode.todo.isDone) {
                            SubtasksButton(
                                count = sheetTree.openSubtasksOf(mode.todo).size,
                                enabled = sheetText.isNotBlank(),
                                onClick = {
                                    subtaskPlan = OpenSubtaskPlan.forDraft(
                                        settings, mode.todo, sheetTree, uiState.tagDefinitions, uiState.lines, sheetText, sheetMeta, sheetMoves,
                                    )
                                },
                            )
                        }
                    },
                ) {
                OutlinedTextField(
                    value = fieldValueFor(sheetField, sheetText),
                    onValueChange = { typed ->
                        val value = oneLineValue(typed)
                        sheetField = value
                        sheetText = value.text
                    },
                    maxLines = TaskTextField.MAX_LINES,
                    keyboardOptions = TaskTextField.keyboardOptions,
                    label = { Text(text = stringResource(R.string.category_edit_todo_hint)) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .bringIntoViewRequester(todoTextBringIntoView)
                        .onFocusEvent { focusState ->
                            if (focusState.isFocused) {
                                scope.launch { todoTextBringIntoView.bringIntoView() }
                            }
                        },
                )
                }
                AiCleanupNotice(
                    state = aiCleanup,
                    currentText = sheetText,
                    snapshot = sheetText,
                    onRestore = { restored ->
                        sheetField = TextFieldValue(restored, TextRange(restored.length))
                        sheetText = restored
                    },
                )
                AiTagIdeas(aiTags, sheetText, uiState.tagDefinitions) { tagged ->
                    aiCleanup.taken(sheetText)
                    sheetText = tagged
                }
                if (!uiState.tagDefinitions.isEmpty) {
                    Spacer(modifier = Modifier.height(8.dp))
                    TagQuickPicker(
                        definitions = uiState.tagDefinitions,
                        text = sheetText,
                        onTextChange = { sheetText = it },
                    )
                }

                if (settings.enableTasksPluginSupport) {
                    Spacer(modifier = Modifier.height(12.dp))
                    TasksMetaEditor(
                        mode = mode,
                        meta = sheetMeta,
                        onMetaChange = { sheetMeta = it },
                        useEmojisInUi = settings.tasksPluginUseEmojisInUi,
                        modifier = Modifier
                            .bringIntoViewRequester(recurrenceBringIntoView)
                            .onFocusEvent { focusState ->
                                if (focusState.isFocused) {
                                    scope.launch { recurrenceBringIntoView.bringIntoView() }
                                }
                            },
                    )
                    if (!mode.todo.isDone) {
                        WaitForEditor(
                            place = remember(categoryUri) { TaskPlaceInVault(fileRepository, categoryUri) },
                            todo = mode.todo,
                            meta = sheetMeta,
                            onMetaChange = { sheetMeta = it },
                            settings = settings,
                        )
                    }
                    RoutineHistoryCard(todo = mode.todo, tree = sheetTree, meta = sheetMeta, onMetaChange = { sheetMeta = it }, settings = settings)
                    DateCheckHints(
                        meta = sheetMeta,
                        onMetaChange = { sheetMeta = it },
                        todo = mode.todo,
                        tree = sheetTree,
                        parent = sheetTree.parentOf(mode.todo),
                        moves = sheetMoves,
                        onMovesChange = { sheetMoves = it },
                    )
                }
                TaskEndActions(
                    todo = mode.todo,
                    tree = sheetTree,
                    enableTasksPlugin = settings.enableTasksPluginSupport,
                    enabled = !changed,
                    onAction = { action ->
                        viewModel.act(mode.todo, action, settings.enableTasksPluginSupport)
                        scope.launch {
                            closingSheet = true
                            todoSheetState.hide()
                            closeSheet()
                        }
                    },
                    modifier = Modifier.padding(top = 8.dp),
                )
                Spacer(modifier = Modifier.height(16.dp))
                Row(
                    horizontalArrangement = Arrangement.End,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    TextButton(
                        onClick = {
                            scope.launch {
                                closingSheet = true
                                todoSheetState.hide()
                                closeSheet()
                            }
                        },
                    ) {
                        Text(text = stringResource(R.string.action_cancel))
                    }
                    TextButton(
                        onClick = {
                            // Its subtasks may be meant to follow, e.g. to another person.
                            val change = SubtaskPlan.tagChange(
                                mode.todo.text,
                                sheetText,
                                uiState.tagDefinitions,
                                SubtaskPlan.decodeChoices(settings.subtaskTagChoices),
                            )?.takeIf { SubtaskPlan.affected(sheetTree, mode.todo, it).isNotEmpty() }
                            if (change != null) askTagChange = change else saveEdit(mode.todo, null)
                        },
                        enabled = sheetText.trim().isNotEmpty(),
                    ) {
                        Text(text = stringResource(R.string.action_save))
                    }
                }
            }
        }
    }

    if (deleteTodoTarget != null) {
        val deleteBodyRes = if (deleteTodoHasSubtasks) {
            R.string.category_delete_todo_body_with_subtasks
        } else {
            R.string.category_delete_todo_body
        }
        AlertDialog(
            onDismissRequest = { deleteTodoTarget = null },
            title = { Text(text = stringResource(R.string.category_delete_todo_title)) },
            text = { Text(text = stringResource(deleteBodyRes)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        val target = deleteTodoTarget
                        if (target != null) {
                            viewModel.deleteTodo(target)
                        }
                        deleteTodoTarget = null
                        deleteTodoHasSubtasks = false
                    },
                ) {
                    Text(text = stringResource(R.string.category_delete_todo_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    deleteTodoTarget = null
                    deleteTodoHasSubtasks = false
                }) {
                    Text(text = stringResource(R.string.action_cancel))
                }
            },
        )
    }

    if (moveTodoTarget != null) {
        LaunchedEffect(moveTodoTarget) {
            viewModel.loadMoveTargets()
        }
        ModalBottomSheet(
            onDismissRequest = {
                moveTodoTarget = null
                showCopyOption = false
            },
            sheetState = moveSheetState,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 16.dp),
            ) {
                Text(
                    text = stringResource(R.string.category_move_title),
                    style = MaterialTheme.typography.titleLarge,
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = stringResource(R.string.category_move_body),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(16.dp))

                val targets = uiState.moveTargets
                when {
                    targets == null -> {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 24.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            TodosianLoadingIndicator()
                        }
                    }

                    targets.isEmpty() -> {
                        Text(
                            text = stringResource(R.string.category_move_empty),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    else -> {
                        // Move or copy, then the target list, chosen folder by folder.
                        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                            listOf(false to R.string.category_move_mode_move, true to R.string.category_move_mode_copy)
                                .forEachIndexed { index, (copy, label) ->
                                    SegmentedButton(
                                        selected = showCopyOption == copy,
                                        onClick = { showCopyOption = copy },
                                        shape = SegmentedButtonDefaults.itemShape(index = index, count = 2),
                                    ) { Text(text = stringResource(label)) }
                                }
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        ListBrowser(
                            vaults = rememberVaults(),
                            lists = targets.map { it.category },
                            startFrom = uiState.moveFrom,
                            onChoose = { list ->
                                val line = moveTodoTarget?.lineIndex
                                val text = line?.let(uiState.lines::getOrNull)
                                if (text != null) {
                                    placeTask = PlacedTask(categoryUri, list.uri, line, text, showCopyOption, list.displayName)
                                }
                            },
                            modifier = Modifier.heightIn(max = 440.dp),
                        )
                    }
                }
            }
        }
    }

    // Above the choice of the list, which "Back" returns to.
    placeTask?.let { task ->
        PlaceTaskDialog(
            task = task,
            onDismiss = { placeTask = null },
            onPlaced = {
                placeTask = null
                moveTodoTarget = null
                showCopyOption = false
                viewModel.refreshFromDisk(showLoading = false)
                if (task.copy) scope.launch { snackbarHostState.showSnackbar(resources.getString(R.string.category_copy_success)) }
            },
        )
    }

    var showPreview by remember { mutableStateOf(false) }
    if (showPreview || previewTodo != null) {
        NotePreviewSheet(
            noteUri = categoryUri,
            todo = previewTodo,
            markers = settings.toTaskMarkers(),
            onDismiss = {
                showPreview = false
                previewTodo = null
            },
            // Not over an unsaved draft: it is about the note as it is now.
            onPlaced = if (changed || subtaskPlan?.isChanged == true) null else {
                {
                    closeSheet()
                    subtaskPlan = null
                    viewModel.refreshFromDisk(showLoading = false)
                }
            },
            onObsidianMissing = {
                scope.launch { snackbarHostState.showSnackbar(resources.getString(R.string.preview_obsidian_missing)) }
            },
        )
    }

    val taskSelection = remember { TaskSelection() }
    SideEffect { taskSelection.onChanged = { viewModel.refreshFromDisk(showLoading = false) } }
    CompositionLocalProvider(LocalTaskSelection provides taskSelection) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = uiState.title,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.cd_navigate_back),
                        )
                    }
                },
                actions = {
                    // The whole note, rendered, with a way into Obsidian.
                    IconButton(onClick = { showPreview = true }) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Article,
                            contentDescription = stringResource(R.string.preview_show_note),
                        )
                    }
                    TodoSortMenu(
                        sort = settings.todoSort,
                        sortGroup = settings.todoSortGroup,
                        groupNames = uiState.tagDefinitions.groups.mapNotNull { group -> group.name.takeIf { group.terms.isNotEmpty() } },
                        onSelect = { sort, group ->
                            if (group != null) appSettingsRepository.setTodoSortGroup(group)
                            appSettingsRepository.setTodoSort(sort)
                        },
                    )
                    ListMenu(onHide = onHide)
                },
            )
        },
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        bottomBar = {
            if (taskSelection.active) SelectionBar(taskSelection, settings, fileRepository, snackbarHostState, scope)
        },
        floatingActionButton = {
            if (!taskSelection.active) FloatingActionButton(
                onClick = { addTaskText = "" },
                shape = todosianFabShape(),
                // See HomeScreen: concave shadow tessellation freezes the RenderThread.
                elevation = FloatingActionButtonDefaults.elevation(
                    defaultElevation = 0.dp,
                    pressedElevation = 0.dp,
                    focusedElevation = 0.dp,
                    hoveredElevation = 0.dp,
                ),
            ) {
                Icon(
                    imageVector = Icons.Filled.Add,
                    contentDescription = stringResource(R.string.cd_add_todo),
                )
            }
        },
        modifier = modifier.fillMaxSize(),
    ) { padding ->
        val anyTodos = uiState.activeTodos.isNotEmpty() || uiState.completedTodos.isNotEmpty()
        var filter by rememberSaveable { mutableStateOf(initialFilter) }
        val selection = remember(filter) { FilterSelection.decode(filter) }
        // Where the list lies, for views limited to a folder.
        val context = LocalContext.current
        val noteInfo by produceState<Pair<Uri, String>?>(null, categoryUri) {
            value = withContext(Dispatchers.IO) { runCatching { VaultSync.get(context).noteInfo(categoryUri) }.getOrNull() }
        }
        val listVault = noteInfo?.first?.toString()
        val listPath = noteInfo?.second
        val (allViews, reloadViews) = rememberSavedViews(fileRepository, categoryUri)
        // The views of the list's vault, and the one chosen in the tab before if another vault defines it.
        val shownViews = remember(allViews, listVault, selection.viewKey) {
            val own = SavedViews.forVault(allViews, listVault)
            val chosen = SavedViews.forVault(allViews, shownVault = null).filter { FilterSelection.viewKeyOf(it) == selection.viewKey }
            own + chosen.filter { view -> own.none { FilterSelection.viewKeyOf(it) == selection.viewKey } }
        }
        val filterTasks = remember(uiState.activeTodos, uiState.completedTodos, uiState.tagDefinitions, listVault, listPath) {
            (uiState.activeTodos + uiState.completedTodos).map { FilterTask(it.text, uiState.tagDefinitions, listVault, listPath) }
        }
        val listDefinitions = remember(uiState.tagDefinitions) { listOf(uiState.tagDefinitions) }
        val filterBar = rememberFilterBar(filterTasks, listDefinitions, shownViews, settings.filterBar, selection)
        val tree = remember(uiState.activeTodos, uiState.completedTodos) { TaskTree(uiState.activeTodos + uiState.completedTodos) }
        val links = rememberDependencies(fileRepository, settings, categoryUri, listVault, tree)
        TodosianPullToRefreshBox(
            isRefreshing = uiState.isRefreshing,
            onRefresh = { viewModel.refreshFromDisk(pullRefresh = true) },
            enabled = !uiState.isLoading,
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = TodosianDimens.ScreenHorizontalPadding),
        ) {
            if (uiState.isLoading) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    TodosianLoadingIndicator()
                }
            } else if (!anyTodos) {
                LazyColumn(modifier = Modifier.fillMaxSize()) {
                    item {
                        TodosianEmptyState(
                            icon = Icons.Outlined.Checklist,
                            title = stringResource(R.string.category_empty_title),
                            subtitle = stringResource(R.string.category_empty_subtitle),
                            modifier = Modifier.fillParentMaxSize(),
                        )
                    }
                }
            } else {
                val blocks = remember(tree, settings.todoSort, settings.todoSortGroup, uiState.tagDefinitions) {
                    TodoSorting.sortBlocks(tree, settings.todoSort, settings.todoSortGroup, uiState.tagDefinitions)
                }
                // A task and its subtasks stay one block, active until everything in it is done.
                val matches: (Todo) -> Boolean = { filterBar.filter.matches(it.text, listVault, listPath) }
                val sections = remember(tree, blocks, filterBar.filter, listVault, listPath) { ListBlocks.sections(tree, blocks, matches) }
                val allRows = remember(tree, blocks, filterBar.filter, listVault, listPath) { ListBlocks.rows(tree, blocks, matches) }

                val itemOf: (Todo) -> TaskItem = { TaskItem(it, categoryUri, uiState.title, tree = tree) }
                SelectionSource(taskSelection, remember(allRows, tree) { allRows.filterNot { it.isContext }.map { itemOf(it.todo) } })

                fun LazyListScope.taskRows(rows: List<ListRow>) {
                    items(items = rows, key = { it.todo.id }) { row ->
                        val todo = row.todo
                        val task = LinkedTask(listVault.orEmpty(), categoryUri.toString(), todo)
                        val blockers = remember(links, task) { links.blockersOf(task.vault, todo) }
                        TodoRow(
                            todo = todo,
                            enableTasksPluginSupport = settings.enableTasksPluginSupport,
                            useEmojisInUi = settings.tasksPluginUseEmojisInUi,
                            showSubtaskButton = settings.enableSubtasks,
                            tagDefinitions = uiState.tagDefinitions,
                            tagDisplay = tagDisplay,
                            shape = groupedRowShape(row.indexInCard, row.cardSize),
                            showDivider = row.indexInCard > 0,
                            place = row.place,
                            badge = subtaskBadge(todo, tree),
                            note = linkNote(blockers, links.waitersOf(task.key).size),
                            lastDone = lastDoneOf(todo, tree, settings),
                            hint = if (settings.enableTasksPluginSupport) DateChecks.rowHint(todo, tree, LocalDate.now()) else null,
                            dimmed = row.isContext || blockers.isNotEmpty(),
                            selected = if (taskSelection.active) itemOf(todo) in taskSelection else null,
                            onSelect = { taskSelection.toggle(itemOf(todo)) },
                            onToggle = {
                                completer.toggle(todo, tree, settings.enableTasksPluginSupport) {
                                    viewModel.toggleTodo(todo, settings.enableTasksPluginSupport, it)
                                }
                            },
                            onEdit = { openEdit(todo) },
                            onShowNote = { previewTodo = todo },
                            onAddSubtask = {
                                subtaskPlan = OpenSubtaskPlan.forTask(settings, todo, sheetTree, uiState.tagDefinitions)
                            },
                            onRequestDelete = {
                                deleteTodoTarget = todo
                                deleteTodoHasSubtasks = MarkdownParser.hasSubtasks(uiState.lines, todo.lineIndex)
                            },
                            onRequestMove = { moveTodoTarget = todo },
                            modifier = Modifier
                                .animateItem(
                                    fadeInSpec = tween(durationMillis = 180),
                                    placementSpec = spring(
                                        stiffness = Spring.StiffnessMediumLow,
                                    ),
                                    fadeOutSpec = tween(durationMillis = 160),
                                )
                                // Space between the cards.
                                .padding(bottom = if (row.indexInCard == row.cardSize - 1) 8.dp else 0.dp),
                        )
                    }
                }

                Column(modifier = Modifier.fillMaxSize()) {
                    TaskFilterBar(
                        model = filterBar,
                        tasks = filterTasks,
                        selection = selection,
                        onSelectionChange = { filter = it.encode() },
                        fileRepository = fileRepository,
                        views = shownViews,
                        shownVault = listVault,
                        onViewSaved = reloadViews,
                    )
                    LazyColumn(modifier = Modifier.weight(1f).fillMaxWidth()) {
                        if (filterBar.filter.isActive && allRows.isEmpty()) {
                            item(key = "tag_filter_empty") { FilterEmptyText() }
                        }
                        if (settings.todoGrouping == TodoGrouping.FILE_ORDER) {
                            taskRows(allRows)
                        } else {
                            if (sections.active.isNotEmpty()) {
                                item { TodosianSectionHeader(text = stringResource(R.string.category_section_count, stringResource(R.string.category_active), sections.openCount)) }
                                taskRows(sections.active)
                            }
                            if (sections.completed.isNotEmpty()) {
                                item { TodosianSectionHeader(text = stringResource(R.string.category_section_count, stringResource(R.string.category_completed), sections.completedCount)) }
                                taskRows(sections.completed)
                            }
                        }

                        item { Spacer(modifier = Modifier.height(96.dp)) }
                    }
                }
            }
        }
    }
    }
}

private class CategoryViewModelFactory(
    private val fileRepository: FileRepository,
    private val categoryUri: Uri,
    private val appSettingsRepository: AppSettingsRepository,
) : ViewModelProvider.Factory {
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(CategoryViewModel::class.java)) {
            @Suppress("UNCHECKED_CAST")
            return CategoryViewModel(fileRepository, categoryUri, appSettingsRepository) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class")
    }
}

@Composable
private fun ListMenu(onHide: () -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { expanded = true }) {
            Icon(imageVector = Icons.Filled.MoreVert, contentDescription = stringResource(R.string.cd_overflow_menu))
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            DropdownMenuItem(
                text = { Text(text = stringResource(R.string.home_category_action_hide)) },
                onClick = {
                    expanded = false
                    onHide()
                },
            )
        }
    }
}
