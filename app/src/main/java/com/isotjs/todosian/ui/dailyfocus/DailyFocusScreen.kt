package com.isotjs.todosian.ui.dailyfocus

import com.isotjs.todosian.utils.Dependencies
import com.isotjs.todosian.utils.LinkedTask
import com.isotjs.todosian.utils.RelatedMoves
import com.isotjs.todosian.ui.components.LocalDependencies
import com.isotjs.todosian.ui.components.LocalTaskSelection
import com.isotjs.todosian.ui.components.RowNote
import com.isotjs.todosian.ui.components.SelectionBar
import com.isotjs.todosian.ui.components.SelectionSource
import com.isotjs.todosian.ui.components.TaskEndActions
import com.isotjs.todosian.ui.components.TaskPlaceInVault
import com.isotjs.todosian.ui.components.TaskSelection
import com.isotjs.todosian.ui.components.holdsUpText
import com.isotjs.todosian.ui.components.rememberUnfoldedTasks
import com.isotjs.todosian.ui.components.rememberTaskCompleter
import com.isotjs.todosian.utils.TagDisplaySettings
import android.net.Uri
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.outlined.Spa
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScaffoldDefaults
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.isotjs.todosian.R
import com.isotjs.todosian.ui.components.UndoSnackbarEffect
import com.isotjs.todosian.ui.components.rememberTagDefinitions
import com.isotjs.todosian.ui.components.TaskEditFields
import com.isotjs.todosian.ui.components.TaskItem
import com.isotjs.todosian.ui.components.LocalVaultColors
import com.isotjs.todosian.data.VaultSettings
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.platform.LocalContext
import com.isotjs.todosian.ui.components.TaskSectionHeader
import com.isotjs.todosian.ui.components.TodoSortMenu
import com.isotjs.todosian.ui.components.sortGroupNames
import com.isotjs.todosian.ui.components.groupedTaskRows
import com.isotjs.todosian.utils.TodoSorting
import com.isotjs.todosian.data.FileRepository
import com.isotjs.todosian.data.settings.AppSettingsRepository
import com.isotjs.todosian.data.settings.DailyFocusRange
import com.isotjs.todosian.ui.components.FilterEmptyText
import com.isotjs.todosian.ui.components.OpenSubtaskPlan
import com.isotjs.todosian.ui.components.SubtaskOverviewDialog
import com.isotjs.todosian.ui.components.SubtaskTagChangeDialog
import com.isotjs.todosian.ui.components.SubtasksButton
import com.isotjs.todosian.ui.components.TaskFilterBar
import com.isotjs.todosian.ui.components.rememberFilterBar
import com.isotjs.todosian.ui.components.rememberSavedViews
import com.isotjs.todosian.ui.components.rememberVaults
import com.isotjs.todosian.utils.FilterSelection
import com.isotjs.todosian.utils.FilterTask
import com.isotjs.todosian.sync.FolderChangeCheck
import com.isotjs.todosian.utils.SavedViews
import com.isotjs.todosian.utils.TagDefinitions
import com.isotjs.todosian.ui.components.TodoSheetMode
import com.isotjs.todosian.ui.components.TodosianDimens
import com.isotjs.todosian.ui.components.TodosianEmptyState
import com.isotjs.todosian.ui.components.TodosianLoadingIndicator
import com.isotjs.todosian.ui.preview.NotePreviewRequest
import com.isotjs.todosian.ui.preview.NotePreviewSheet
import com.isotjs.todosian.ui.preview.ShowInNoteButton
import com.isotjs.todosian.utils.MarkdownParser
import com.isotjs.todosian.utils.ParentTagChange
import com.isotjs.todosian.utils.SubtaskPlan
import com.isotjs.todosian.utils.TagDisplay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import com.isotjs.todosian.utils.toMeta

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun DailyFocusScreen(
    fileRepository: FileRepository,
    appSettingsRepository: AppSettingsRepository,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewFolder: String? = null,
    viewName: String? = null,
    /** Shown as a tab of the home screen: no own top bar, refreshed whenever the tab opens. */
    embedded: Boolean = false,
    /** The encoded [FilterSelection], kept by the caller; without [onFilterChange] the screen keeps its own. */
    filter: String = "",
    onFilterChange: ((String) -> Unit)? = null,
    /** The selected tasks; a caller that passes its own also shows the [SelectionBar]. */
    taskSelection: TaskSelection = remember { TaskSelection() },
    onOpenList: (Uri) -> Unit = {},
    /** Opens the weekly review; null where it is not offered. */
    onOpenWeekReview: (() -> Unit)? = null,
) {
    val isView = viewName != null
    val configVersion by FolderChangeCheck.configVersion.collectAsState()
    // The view as last read first, so its tasks show at once instead of an empty list.
    val savedView by produceState(
        viewName?.let { name -> fileRepository.cachedSavedViews()?.firstOrNull { it.folder == viewFolder && it.name == name } },
        viewFolder,
        viewName,
        configVersion,
    ) {
        val read = viewName?.let { name -> fileRepository.getSavedViews().firstOrNull { it.folder == viewFolder && it.name == name } }
        if (read != value) value = read
    }
    // Collect settings once to seed the ViewModel factory
    val settings by appSettingsRepository.settings.collectAsStateWithLifecycle(
        initialValue = remember { appSettingsRepository.current },
    )

    val viewModel: DailyFocusViewModel = viewModel(
        key = "daily_focus_${settings.dailyFocusRange.mode.name}_${settings.dailyFocusRange.storedOverdueDays}_${settings.enableTasksPluginSupport}_$isView",
        factory = DailyFocusViewModelFactory(
            fileRepository = fileRepository,
            range = settings.dailyFocusRange,
            enableTasksPluginSupport = settings.enableTasksPluginSupport,
            appSettingsRepository = appSettingsRepository,
            showAllOpen = isView,
        ),
    )
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    // The tasks stay in memory between visits of the tab or a list opened from here; show what changed meanwhile.
    LaunchedEffect(viewModel) { viewModel.refreshFromDisk(showLoading = false) }

    val resources = LocalResources.current
    val snackbarHostState = remember { SnackbarHostState() }
    UndoSnackbarEffect(snackbarHostState, fileRepository) { viewModel.refreshFromDisk(showLoading = false) }
    LaunchedEffect(viewModel) {
        viewModel.events.collectLatest { event ->
            when (event) {
                is DailyFocusViewModel.Event.ShowMessage -> {
                    snackbarHostState.showSnackbar(resources.getString(event.messageResId))
                }
            }
        }
    }

    val scope = rememberCoroutineScope()
    val todoSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var sheetMode by remember { mutableStateOf<TodoSheetMode?>(null) }
    var sheetText by remember { mutableStateOf("") }
    var sheetMeta by remember { mutableStateOf(MarkdownParser.TasksMeta()) }
    var sheetTask by remember { mutableStateOf<DailyFocusTask?>(null) }
    var sheetMoves by remember { mutableStateOf(RelatedMoves()) }
    val completer = rememberTaskCompleter()
    val unfolded = rememberUnfoldedTasks()
    val sheetTagDefinitions = rememberTagDefinitions(fileRepository, sheetTask?.categoryUri)
    // A task shown in its note; while it is being edited, above the sheet, so the draft stays.
    var preview by remember { mutableStateOf<NotePreviewRequest?>(null) }
    var deleteTodoTarget by remember { mutableStateOf<DailyFocusTask?>(null) }
    var ownFilter by rememberSaveable { mutableStateOf("") }
    val encodedFilter = if (onFilterChange != null) filter else ownFilter
    val selection = remember(encodedFilter) { FilterSelection.decode(encodedFilter) }
    val categoryUris = remember(uiState.tasks) { uiState.tasks.map { it.categoryUri }.distinct() }
    // Keyword notes of the folders the tasks come from, so the chips use their labels and synonyms.
    val tagDefinitionsByCategory = rememberTagDefinitions(fileRepository, categoryUris)
    // A saved view shows only its keywords; until it is loaded, nothing.
    // Only the vault chosen at the top of the app; all of them when none is chosen.
    val selectedVault by VaultSettings.get(LocalContext.current).selected.collectAsState()
    val vaultTasks = remember(uiState.tasks, selectedVault) {
        uiState.tasks.filter { selectedVault == null || it.vault == null || it.vault == selectedVault }
    }
    val viewTasks = remember(vaultTasks, isView, savedView) {
        val view = savedView
        when {
            !isView -> vaultTasks
            view == null -> emptyList()
            else -> vaultTasks.filter { view.matches(it.todo.text, it.vault?.toString(), it.listName) }
        }
    }
    val tagDisplay = remember(settings.tagDisplay) { TagDisplaySettings.decode(settings.tagDisplay) }
    val vaults = rememberVaults()
    val shownVault = selectedVault?.takeIf { selected -> vaults.any { it.uri == selected } }?.toString()
    val (allViews, reloadViews) = rememberSavedViews(fileRepository, uiState.tasks)
    // A screen that shows one view already is not filtered by another one.
    val shownViews = remember(allViews, shownVault, isView) { if (isView) emptyList() else SavedViews.forVault(allViews, shownVault) }
    val filterTasks = remember(viewTasks, tagDefinitionsByCategory) {
        viewTasks.map { FilterTask(it.todo.text, tagDefinitionsByCategory[it.categoryUri] ?: TagDefinitions.EMPTY, it.vault?.toString(), it.listName) }
    }
    val filterBar = rememberFilterBar(filterTasks, tagDefinitionsByCategory.values, shownViews, settings.filterBar, selection)

    fun dismissSheet() {
        sheetMode = null
        sheetText = ""
        sheetMeta = MarkdownParser.TasksMeta()
        sheetTask = null
        sheetMoves = RelatedMoves()
    }

    val sheetOpened = remember(sheetMode) { sheetText to sheetMeta }
    val sheetChanged = sheetMode != null && (sheetText to sheetMeta) != sheetOpened

    var subtaskPlan by remember { mutableStateOf<OpenSubtaskPlan?>(null) }
    var askTagChange by remember { mutableStateOf<ParentTagChange?>(null) }

    fun closeSheet() {
        scope.launch {
            todoSheetState.hide()
            dismissSheet()
        }
    }

    fun saveEdit(task: DailyFocusTask, tagChange: ParentTagChange?) {
        viewModel.editTodo(
            task = task,
            newText = sheetText,
            meta = if (settings.enableTasksPluginSupport) sheetMeta else null,
            moves = sheetMoves,
            tagChange = tagChange,
        )
        closeSheet()
    }

    val editedTask = sheetTask
    val editedTree = editedTask?.tree
    if (editedTask != null) {
        subtaskPlan?.let { plan ->
            LaunchedEffect(sheetTagDefinitions) { plan.state.applyDefinitions(sheetTagDefinitions) }
            SubtaskOverviewDialog(
                state = plan.state,
                settings = settings,
                appSettingsRepository = appSettingsRepository,
                fileRepository = fileRepository,
                noteUri = editedTask.categoryUri,
                title = if (plan.isEdit) R.string.category_edit_todo_title else R.string.subtask_plan_title,
                initialStep = plan.openStep,
                onShowNote = { preview = NotePreviewRequest(editedTask.categoryUri, it) },
                onAction = if (sheetMode != null) null else {
                    { todo, action ->
                        subtaskPlan = null
                        dismissSheet()
                        viewModel.act(editedTask.copy(todo = todo), action)
                    }
                },
                onDismiss = {
                    subtaskPlan = null
                    if (sheetMode == null) dismissSheet()
                },
                onDone = {
                    if (plan.isChanged) {
                        viewModel.editSubtasks(editedTask.copy(todo = plan.task), plan.edit(settings.enableTasksPluginSupport))
                    }
                    subtaskPlan = null
                    if (sheetMode == null) dismissSheet() else closeSheet()
                },
            )
        }
        val change = askTagChange
        if (change != null && editedTree != null) {
            SubtaskTagChangeDialog(
                title = TagDisplay.split(sheetText, sheetTagDefinitions, TagDisplaySettings()).title,
                change = change,
                affected = SubtaskPlan.affected(editedTree, editedTask.todo, change),
                onAnswer = { follow ->
                    askTagChange = null
                    saveEdit(editedTask, change.takeIf { follow })
                },
                onDismiss = { askTagChange = null },
            )
        }
    }

    if (sheetMode != null) {
        ModalBottomSheet(
            onDismissRequest = { dismissSheet() },
            sheetState = todoSheetState,
        ) {
            val scrollState = rememberScrollState()

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .windowInsetsPadding(WindowInsets.ime)
                    .padding(bottom = 16.dp)
                    .verticalScroll(scrollState),
            ) {
                TaskEditFields(
                    text = sheetText,
                    onTextChange = { sheetText = it },
                    meta = sheetMeta,
                    onMetaChange = { sheetMeta = it },
                    moves = sheetMoves,
                    onMovesChange = { sheetMoves = it },
                    todo = sheetTask?.todo,
                    tree = sheetTask?.tree,
                    definitions = sheetTagDefinitions,
                    settings = settings,
                    appSettingsRepository = appSettingsRepository,
                    place = remember(sheetTask?.categoryUri) { sheetTask?.let { TaskPlaceInVault(fileRepository, it.categoryUri) } },
                    buttonsBefore = {
                        sheetTask?.let { task ->
                            ShowInNoteButton(onClick = { preview = NotePreviewRequest(task.categoryUri, task.todo) })
                        }
                    },
                    buttonsAfter = {
                        if (editedTask != null && editedTree != null && !editedTask.todo.isDone) {
                            SubtasksButton(
                                count = editedTree.openSubtasksOf(editedTask.todo).size,
                                enabled = sheetText.isNotBlank(),
                                onClick = {
                                    subtaskPlan = OpenSubtaskPlan.forDraft(
                                        settings,
                                        editedTask.todo,
                                        editedTree,
                                        sheetTagDefinitions,
                                        viewModel.linesOf(editedTask),
                                        sheetText,
                                        sheetMeta,
                                        sheetMoves,
                                    )
                                },
                            )
                        }
                    },
                )

                editedTask?.let { task ->
                    TaskEndActions(
                        todo = task.todo,
                        tree = task.tree,
                        enableTasksPlugin = settings.enableTasksPluginSupport,
                        enabled = !sheetChanged,
                        onAction = { action ->
                            viewModel.act(task, action)
                            closeSheet()
                        },
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
                Spacer(modifier = Modifier.height(16.dp))
                Row(
                    horizontalArrangement = Arrangement.End,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    TextButton(
                        onClick = { closeSheet() },
                    ) {
                        Text(text = stringResource(R.string.action_cancel))
                    }
                    TextButton(
                        onClick = {
                            val task = sheetTask
                            // Its subtasks may be meant to follow, e.g. to another person.
                            val change = if (task == null || editedTree == null) null else {
                                SubtaskPlan.tagChange(
                                    task.todo.text,
                                    sheetText,
                                    sheetTagDefinitions,
                                    SubtaskPlan.decodeChoices(settings.subtaskTagChoices),
                                )?.takeIf { SubtaskPlan.affected(editedTree, task.todo, it).isNotEmpty() }
                            }
                            when {
                                change != null -> askTagChange = change
                                task != null -> saveEdit(task, null)
                                else -> closeSheet()
                            }
                        },
                        enabled = sheetText.trim().isNotEmpty(),
                    ) {
                        Text(text = stringResource(R.string.action_save))
                    }
                }
            }
        }
    }

    preview?.let { request ->
        NotePreviewSheet(
            noteUri = request.noteUri,
            todo = request.todo,
            markers = settings.toTaskMarkers(),
            onDismiss = { preview = null },
            // Not over an unsaved draft: it is about the note as it is now.
            onPlaced = if (sheetChanged || subtaskPlan?.isChanged == true) null else {
                {
                    subtaskPlan = null
                    dismissSheet()
                    viewModel.refreshFromDisk(showLoading = false)
                }
            },
            onObsidianMissing = {
                scope.launch { snackbarHostState.showSnackbar(resources.getString(R.string.preview_obsidian_missing)) }
            },
        )
    }

    if (deleteTodoTarget != null) {
        AlertDialog(
            onDismissRequest = { deleteTodoTarget = null },
            title = { Text(text = stringResource(R.string.category_delete_todo_title)) },
            text = { Text(text = stringResource(R.string.category_delete_todo_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        val target = deleteTodoTarget
                        if (target != null) viewModel.deleteTodo(target)
                        deleteTodoTarget = null
                    },
                ) {
                    Text(text = stringResource(R.string.category_delete_todo_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteTodoTarget = null }) {
                    Text(text = stringResource(R.string.action_cancel))
                }
            },
        )
    }

    SideEffect { taskSelection.onChanged = { viewModel.refreshFromDisk(showLoading = false) } }
    val homeLinks = LocalDependencies.current
    val links = if (embedded) homeLinks else remember(uiState.tasks, settings.enableTasksPluginSupport) {
        if (!settings.enableTasksPluginSupport) Dependencies.NONE else {
            Dependencies(
                uiState.tasks.distinctBy { it.categoryUri }.flatMap { task ->
                    task.tree?.todos.orEmpty().map { LinkedTask(task.vault?.toString().orEmpty(), task.categoryUri.toString(), it) }
                },
            )
        }
    }
    CompositionLocalProvider(LocalTaskSelection provides taskSelection, LocalDependencies provides links) {
    Scaffold(
        contentWindowInsets = if (embedded) WindowInsets(0, 0, 0, 0) else ScaffoldDefaults.contentWindowInsets,
        topBar = {
            if (!embedded) TopAppBar(
                title = { Text(text = viewName ?: stringResource(R.string.daily_focus_screen_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.cd_navigate_back),
                        )
                    }
                },
                actions = {
                    TodoSortMenu(
                        sort = settings.todoSort,
                        sortGroup = settings.todoSortGroup,
                        groupNames = sortGroupNames(tagDefinitionsByCategory.values),
                        onSelect = { sort, group ->
                            if (group != null) appSettingsRepository.setTodoSortGroup(group)
                            appSettingsRepository.setTodoSort(sort)
                        },
                    )
                },
            )
        },
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        bottomBar = {
            if (!embedded && taskSelection.active) SelectionBar(taskSelection, settings, fileRepository, snackbarHostState, scope)
        },
        modifier = modifier.fillMaxSize(),
    ) { padding ->
        if (uiState.isLoading) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentAlignment = Alignment.Center,
            ) {
                TodosianLoadingIndicator()
            }
            return@Scaffold
        }

        if (vaultTasks.isEmpty()) {
            TodosianEmptyState(
                icon = Icons.Outlined.Spa,
                title = stringResource(R.string.daily_focus_empty_title),
                subtitle = stringResource(R.string.daily_focus_empty_subtitle),
                actionLabel = stringResource(R.string.week_review_title).takeIf { onOpenWeekReview != null },
                onAction = onOpenWeekReview,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(horizontal = TodosianDimens.ScreenHorizontalPadding),
            )
            return@Scaffold
        }

        // Grouped by list like the lists tab, each list in the order of the sort button.
        val grouped = remember(viewTasks, filterBar.filter, settings.todoSort, settings.todoSortGroup, tagDefinitionsByCategory) {
            viewTasks.filter { filterBar.filter.matches(it.todo.text, it.vault?.toString(), it.listName) }
                .groupBy { it.categoryName }
                .mapValues { (_, tasks) ->
                    TodoSorting.sortAcrossLists(
                        tasks,
                        settings.todoSort,
                        settings.todoSortGroup,
                        { it.todo },
                        { tagDefinitionsByCategory[it.categoryUri] ?: TagDefinitions.EMPTY },
                    )
                }
        }
        SelectionSource(taskSelection, remember(grouped) { grouped.values.flatten().map { it.item() } })
        fun openEditor(task: DailyFocusTask) {
            // With others above or below it, all of them are edited together.
            val definitions = tagDefinitionsByCategory[task.categoryUri] ?: TagDefinitions.EMPTY
            task.tree?.let { OpenSubtaskPlan.forEdit(settings, task.todo, it, definitions) }?.let {
                sheetTask = task
                subtaskPlan = it
                return
            }
            sheetMode = TodoSheetMode.Edit(task.todo)
            sheetText = task.todo.text
            sheetMeta = task.todo.toMeta()
            sheetTask = task
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = TodosianDimens.ScreenHorizontalPadding),
        ) {
            TaskFilterBar(
                model = filterBar,
                tasks = filterTasks,
                selection = selection,
                onSelectionChange = { next -> next.encode().let { if (onFilterChange != null) onFilterChange(it) else ownFilter = it } },
                fileRepository = fileRepository,
                views = shownViews,
                shownVault = shownVault,
                onViewSaved = reloadViews,
                canSaveView = !isView,
                actions = onOpenWeekReview?.let { open ->
                    {
                        IconButton(onClick = open) {
                            Icon(
                                imageVector = Icons.Filled.DateRange,
                                contentDescription = stringResource(R.string.week_review_title),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                },
            )
            LazyColumn(modifier = Modifier.weight(1f).fillMaxWidth()) {
                if (grouped.isEmpty()) {
                    item(key = "tag_filter_empty") { FilterEmptyText() }
                }
                grouped.forEach { (categoryName, tasksInGroup) ->
                    val first = tasksInGroup.first()
                    item(key = "header_$categoryName") {
                        TaskSectionHeader(
                            text = first.listName,
                            color = MaterialTheme.colorScheme.primary,
                            vaultColor = first.vault?.let { LocalVaultColors.current[it] },
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(
                                    onClickLabel = stringResource(R.string.decision_open_list),
                                    enabled = !taskSelection.active,
                                ) { onOpenList(first.categoryUri) },
                        )
                    }
                    val byItem = tasksInGroup.associateBy { it.item() }
                    // An unfolded subtask is not one of the tasks in focus itself.
                    fun taskOf(item: TaskItem) = byItem[item] ?: first.copy(todo = item.todo, tree = item.tree)
                    groupedTaskRows(
                        section = "focus",
                        items = byItem.keys.toList(),
                        showListName = false,
                        settings = settings,
                        tagDefinitionsOf = { tagDefinitionsByCategory[it] ?: TagDefinitions.EMPTY },
                        tagDisplay = tagDisplay,
                        onToggle = { item ->
                            completer.toggle(item.todo, item.tree, settings.enableTasksPluginSupport) { viewModel.toggleTodo(taskOf(item), it) }
                        },
                        onEdit = { item -> openEditor(taskOf(item)) },
                        onDelete = { item -> deleteTodoTarget = taskOf(item) },
                        onShowNote = { item -> preview = NotePreviewRequest(item.listUri, item.todo) },
                        unfolded = unfolded,
                        noteOf = { item -> byItem[item]?.holdsUp?.let { RowNote(holdsUpText(resources, it), urgent = true) } },
                    )
                }
                item { Spacer(modifier = Modifier.height(24.dp)) }
            }
        }
    }
    }
}

private fun DailyFocusTask.item() = TaskItem(todo, categoryUri, listName, vault, listName, tree)

private class DailyFocusViewModelFactory(
    private val fileRepository: FileRepository,
    private val range: DailyFocusRange,
    private val enableTasksPluginSupport: Boolean,
    private val appSettingsRepository: AppSettingsRepository,
    private val showAllOpen: Boolean = false,
) : ViewModelProvider.Factory {
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(DailyFocusViewModel::class.java)) {
            @Suppress("UNCHECKED_CAST")
            return DailyFocusViewModel(
                fileRepository = fileRepository,
                range = range,
                enableTasksPluginSupport = enableTasksPluginSupport,
                appSettingsRepository = appSettingsRepository,
                showAllOpen = showAllOpen,
            ) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class")
    }
}
