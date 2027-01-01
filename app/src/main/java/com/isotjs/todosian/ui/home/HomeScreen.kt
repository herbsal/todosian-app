package com.isotjs.todosian.ui.home

import com.isotjs.todosian.data.model.Todo
import com.isotjs.todosian.ui.components.CutLinkCards
import com.isotjs.todosian.ui.components.LocalDependencies
import com.isotjs.todosian.ui.components.LocalTaskSelection
import com.isotjs.todosian.ui.components.SelectionBar
import com.isotjs.todosian.ui.components.TaskPlaceInVault
import com.isotjs.todosian.ui.components.TaskSelection
import com.isotjs.todosian.ui.components.rememberTaskCompleter
import android.net.Uri
import androidx.core.net.toUri

import androidx.compose.foundation.lazy.items
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.QuestionMark
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Icon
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
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.collectAsState
import com.isotjs.todosian.data.VaultSettings
import com.isotjs.todosian.ui.components.LocalVaultColors
import com.isotjs.todosian.ui.components.VaultDot
import com.isotjs.todosian.ui.components.VaultPickerChip
import com.isotjs.todosian.ui.components.VaultSwitcher
import com.isotjs.todosian.ui.components.rememberVaults
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.Lifecycle
import com.isotjs.todosian.BuildConfig
import com.isotjs.todosian.AddTaskRequest
import com.isotjs.todosian.EditTaskRequest
import com.isotjs.todosian.R
import com.isotjs.todosian.ui.components.TaskFilterBar
import com.isotjs.todosian.ui.components.rememberFilterBar
import com.isotjs.todosian.ui.components.rememberSavedViews
import com.isotjs.todosian.utils.CutLinks
import com.isotjs.todosian.utils.FilterSelection
import com.isotjs.todosian.utils.SavedViews
import java.time.LocalDate
import com.isotjs.todosian.utils.QuickListPattern
import com.isotjs.todosian.ui.components.AddTaskSheet
import com.isotjs.todosian.ui.components.UndoSnackbarEffect
import com.isotjs.todosian.ui.components.ReminderHealthDialog
import com.isotjs.todosian.ui.components.ReminderWarningCard
import com.isotjs.todosian.ui.components.rememberReminderIssues
import com.isotjs.todosian.notifications.TaskReminderScheduler
import com.isotjs.todosian.ui.components.rememberTagDefinitions
import com.isotjs.todosian.ui.settings.WhoAreYouHint
import com.isotjs.todosian.ui.components.TodoSortMenu
import com.isotjs.todosian.ui.components.sortGroupNames
import com.isotjs.todosian.data.VaultSync
import com.isotjs.todosian.ui.preview.NotePreviewRequest
import com.isotjs.todosian.ui.preview.NotePreviewSheet
import com.isotjs.todosian.utils.ObsidianLinks
import com.isotjs.todosian.utils.SubtaskEdit
import com.isotjs.todosian.utils.SubtaskPlan
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import com.isotjs.todosian.ui.dailyfocus.DailyFocusScreen
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.runtime.saveable.rememberSaveable
import com.isotjs.todosian.data.settings.HomeLayout
import com.isotjs.todosian.data.settings.StartTab
import com.isotjs.todosian.utils.TagDefinitions
import com.isotjs.todosian.utils.TagDisplaySettings
import com.isotjs.todosian.data.FileRepository
import com.isotjs.todosian.data.PreferencesManager
import com.isotjs.todosian.data.settings.AppSettings
import com.isotjs.todosian.data.settings.AppSettingsRepository
import com.isotjs.todosian.data.settings.CategorySort
import com.isotjs.todosian.data.model.Category
import com.isotjs.todosian.ui.components.ChangelogBottomSheet
import com.isotjs.todosian.ui.components.OpenSubtaskPlan
import com.isotjs.todosian.ui.components.SubtaskOverviewDialog
import com.isotjs.todosian.ui.components.SubtaskPlanState
import com.isotjs.todosian.ui.components.PlaceTaskDialog
import com.isotjs.todosian.ui.components.PlacedTask
import com.isotjs.todosian.ui.components.TaskEditSheet
import com.isotjs.todosian.ui.components.TodosianDimens
import com.isotjs.todosian.ui.components.TodosianEmptyState
import com.isotjs.todosian.ui.components.TodosianLoadingIndicator
import com.isotjs.todosian.ui.components.TodosianLinearProgress
import com.isotjs.todosian.ui.components.TodosianPullToRefreshBox
import com.isotjs.todosian.ui.components.todosianFabShape
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.mapNotNull
import androidx.compose.runtime.key
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.withTimeoutOrNull
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarResult
import com.isotjs.todosian.data.NoteConflict
import com.isotjs.todosian.data.conflict.ConflictResolver
import com.isotjs.todosian.data.conflict.MergeOutcome
import com.isotjs.todosian.data.settings.ConflictMode
import kotlinx.coroutines.launch
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.annotation.StringRes
import com.isotjs.todosian.utils.DecisionTasks
import com.isotjs.todosian.utils.ListRuleKind
import com.isotjs.todosian.utils.TaskDecision
import com.isotjs.todosian.utils.edited
import com.isotjs.todosian.utils.toMeta
import com.isotjs.todosian.data.model.dependencies
import com.isotjs.todosian.data.model.linked
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun HomeScreen(
    fileRepository: FileRepository,
    appSettingsRepository: AppSettingsRepository,
    preferencesManager: PreferencesManager,
    onOpenCategory: (android.net.Uri) -> Unit,
    /** Opens a list with the encoded [FilterSelection] of the tab it is opened from. */
    onOpenFilteredCategory: (android.net.Uri, String) -> Unit,
    onOpenSettings: () -> Unit,
    /** Opens the settings where the list can be hidden. */
    onHideCategory: (Category) -> Unit,
    refreshSignal: Long,
    onRequireOnboarding: () -> Unit,
    modifier: Modifier = Modifier,
    quickAddRequest: AddTaskRequest? = null,
    /** A task to show first in the tab "Needs a decision". */
    decideRequest: EditTaskRequest? = null,
    onDecideRequestTaken: () -> Unit = {},
    /** Asks for the tab "Needs a decision". */
    showDecisions: Boolean = false,
    onDecisionsShown: () -> Unit = {},
    onOpenWeekReview: () -> Unit = {},
) {
    val viewModel: HomeViewModel = viewModel(
        factory = HomeViewModelFactory(fileRepository, appSettingsRepository),
    )
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val syncProgress by VaultSync.progress.collectAsStateWithLifecycle()
    val conflicts by VaultSync.conflicts.collectAsStateWithLifecycle()
    // Saved views from the views notes; read again whenever the home data refreshes.
    val (savedViews, reloadViews) = rememberSavedViews(fileRepository, uiState to refreshSignal)

    var showChangelogSheet by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        val folderUri = preferencesManager.getFolderUri()
        val lastSeenVersion = preferencesManager.getLastSeenVersionCode()
        if (folderUri != null && lastSeenVersion < BuildConfig.VERSION_CODE) {
            showChangelogSheet = true
            preferencesManager.saveLastSeenVersionCode(BuildConfig.VERSION_CODE)
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(lifecycleOwner, viewModel) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            // Re-scan on every resume so tasks checked in the widget, edits made in Obsidian,
            // or sync changes that happened while the app was away are picked up.
            viewModel.refresh(showLoading = false)
        }
    }

    val resources = LocalResources.current
    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(viewModel) {
        viewModel.events.collectLatest { event ->
            when (event) {
                is HomeViewModel.Event.ShowMessage -> {
                    snackbarHostState.showSnackbar(resources.getString(event.messageResId))
                }
                HomeViewModel.Event.RequireOnboarding -> onRequireOnboarding()
            }
        }
    }

    val settings by appSettingsRepository.settings.collectAsStateWithLifecycle(
        initialValue = remember { appSettingsRepository.current },
    )

    LaunchedEffect(refreshSignal) {
        if (refreshSignal > 0L) viewModel.refresh()
    }

    // Opens with the tab chosen in the settings; afterwards the tab the user picked.
    var tab by rememberSaveable {
        mutableStateOf(
            when (settings.startTab) {
                StartTab.LISTS -> HomeTab.LISTS
                StartTab.CALENDAR -> HomeTab.CALENDAR
                StartTab.FOCUS -> HomeTab.FOCUS
            },
        )
    }
    // Each tab keeps its own filter while the user moves between them (encoded FilterSelection).
    var focusFilter by rememberSaveable { mutableStateOf("") }
    var listsFilter by rememberSaveable { mutableStateOf("") }
    var calendarFilter by rememberSaveable { mutableStateOf("") }
    // Decisions are written as dates, so the tab needs the support for them.
    val decisionsShown = settings.showDecisions && settings.enableTasksPluginSupport
    val shownTab = when {
        tab == HomeTab.FOCUS && !settings.showDailyFocus -> HomeTab.LISTS
        tab == HomeTab.DECIDE && !decisionsShown -> HomeTab.LISTS
        else -> tab
    }
    // "Undo" after an action; on the daily focus tab that tab shows it itself.
    if (shownTab != HomeTab.FOCUS) {
        UndoSnackbarEffect(snackbarHostState, fileRepository) { viewModel.refresh(showLoading = false) }
    }
    val tagDisplay = remember(settings.tagDisplay) { TagDisplaySettings.decode(settings.tagDisplay) }
    // Tags per list (from the Tags note of its folder), for the symbols in the task rows.
    // The vault chosen at the top: lists, calendar, daily focus and search show only its notes.
    val vaults = rememberVaults()
    val vaultSettings = VaultSettings.get(androidx.compose.ui.platform.LocalContext.current)
    val selectedVault by vaultSettings.selected.collectAsState()
    val shownVault = selectedVault?.takeIf { selected -> vaults.any { it.uri == selected } }
    // Another vault has other tasks: a new round.
    /** The task of the "Decide" tab that is being split into subtasks. */
    var splitItem by remember { mutableStateOf<Pair<DecisionItem, SubtaskPlanState>?>(null) }
    /** The task of the "Decide" tab that is being edited. */
    var editItem by remember { mutableStateOf<DecisionItem?>(null) }
    var editChanged by remember { mutableStateOf(false) }
    var placeTask by remember { mutableStateOf<PlacedTask?>(null) }
    /** The same with the tasks above and below it. */
    var editFamily by remember { mutableStateOf<Pair<DecisionItem, OpenSubtaskPlan>?>(null) }
    var decisionRound by rememberSaveable(shownVault?.toString()) { mutableStateOf(DecisionRound()) }
    // The task of a tapped question of the day (list and text): asked about first.
    var firstDecision by rememberSaveable { mutableStateOf<Pair<String, String>?>(null) }
    LaunchedEffect(decideRequest) {
        val request = decideRequest ?: return@LaunchedEffect
        firstDecision = request.categoryUri to request.text
        decisionRound = DecisionRound()
        tab = HomeTab.DECIDE
        onDecideRequestTaken()
    }
    LaunchedEffect(showDecisions) {
        if (showDecisions) {
            tab = HomeTab.DECIDE
            onDecisionsShown()
        }
    }
    LaunchedEffect(firstDecision) {
        val list = firstDecision?.first ?: return@LaunchedEffect
        // The question may come from a vault that is not shown.
        val vault = snapshotFlow { uiState.categories }.mapNotNull { all -> all.firstOrNull { it.uri.toString() == list } }.first().vault
        val shown = vaultSettings.selectedVault()
        if (vault != null && shown != null && vault != shown) vaultSettings.select(null)
    }
    // The chips show the views of the shown vault; with all vaults, views of the same name are one chip.
    val shownViews = remember(savedViews, shownVault) { SavedViews.forVault(savedViews, shownVault?.toString()) }
    val visibleCategories = remember(uiState.categories, shownVault) {
        uiState.categories.filter { shownVault == null || it.vault == null || it.vault == shownVault }
    }
    val rulesVersion by vaultSettings.rulesVersion.collectAsState()
    val tasksToDecide = remember(visibleCategories, settings, uiState.deciding, decisionsShown, rulesVersion, firstDecision) {
        if (!decisionsShown) {
            emptyList()
        } else {
            decisionItems(visibleCategories, settings, rulesOf = { vaultSettings.listRules(ListRuleKind.DECISIONS, it) })
                .filter { it.key !in uiState.deciding }
                .sortedByDescending { firstDecision == it.category.uri.toString() to it.todo.text }
        }
    }
    // The list overview leaves out past quick-capture lists (e.g. last month's) once all their tasks are done.
    val vaultSettingsVersion by vaultSettings.version.collectAsState()
    // Lists hidden or shown again elsewhere (settings, Todosian/Hidden.md) go or come right away.
    val firstVersion = remember { vaultSettingsVersion }
    LaunchedEffect(vaultSettingsVersion) {
        if (vaultSettingsVersion != firstVersion) viewModel.refresh(showLoading = false)
    }
    val overviewCategories = remember(visibleCategories, vaultSettingsVersion) {
        val today = LocalDate.now()
        val patterns = visibleCategories.mapNotNull { it.vault }.distinct().associateWith { vaultSettings.captureTarget(it).pattern }
        visibleCategories.filterNot { category ->
            QuickListPattern.isFinishedPastList(patterns[category.vault], category.pathInVault, category.openTodos.isNotEmpty(), today)
        }
    }
    val listUris = remember(uiState.categories) { uiState.categories.map { it.uri } }
    val tagDefinitionsByList = rememberTagDefinitions(fileRepository, listUris)

    var showNewCategorySheet by remember { mutableStateOf(false) }
    var showQuickAdd by remember { mutableStateOf(false) }
    var quickAddText by remember { mutableStateOf("") }
    // The list of a widget that shows a single list: chosen at first.
    var quickAddList by remember { mutableStateOf<Uri?>(null) }
    // A widget tap or shared text asks for ⚡ quick capture; each request opens it once.
    var handledQuickAdd by rememberSaveable { mutableStateOf(0L) }
    LaunchedEffect(quickAddRequest?.tick) {
        val request = quickAddRequest ?: return@LaunchedEffect
        if (request.tick > handledQuickAdd) {
            handledQuickAdd = request.tick
            quickAddText = request.text.orEmpty()
            quickAddList = request.categoryUri?.toUri()
            showQuickAdd = true
        }
    }
    var showSearch by remember { mutableStateOf(false) }
    var preview by remember { mutableStateOf<NotePreviewRequest?>(null) }
    var conflictToMerge by remember { mutableStateOf<NoteConflict?>(null) }
    val localContext = androidx.compose.ui.platform.LocalContext.current
    var newCategoryName by remember { mutableStateOf("") }

    var renameTarget by remember { mutableStateOf<Category?>(null) }
    var renameValue by remember { mutableStateOf("") }
    var deleteTarget by remember { mutableStateOf<Category?>(null) }

    // Reminders are planned but Android would not show them: say so instead of staying silent.
    val reminderIssues = rememberReminderIssues()
    var showReminderHealth by remember { mutableStateOf(false) }
    var reminderWarningHidden by rememberSaveable { mutableStateOf(false) }
    val remindersNeeded = remember(uiState, reminderIssues) {
        reminderIssues.isNotEmpty() &&
            (TaskReminderScheduler.hasPlanned(localContext) || TaskReminderScheduler.missedCount(localContext) > 0)
    }
    if (showReminderHealth) ReminderHealthDialog(issues = reminderIssues, onDismiss = { showReminderHealth = false })

    val scope = rememberCoroutineScope()
    if (showQuickAdd) {
        AddTaskSheet(
            quickCapture = true,
            vault = shownVault.takeIf { quickAddList == null },
            initialListUri = quickAddList,
            categories = uiState.categories,
            settings = settings,
            fileRepository = fileRepository,
            appSettingsRepository = appSettingsRepository,
            initialText = quickAddText,
            onDismiss = {
                showQuickAdd = false
                quickAddText = ""
                quickAddList = null
            },
            onSaved = { listName ->
                showQuickAdd = false
                quickAddText = ""
                quickAddList = null
                viewModel.refresh(showLoading = false)
                scope.launch { snackbarHostState.showSnackbar(resources.getString(R.string.quick_add_saved, listName)) }
            },
            onFailed = {
                scope.launch { snackbarHostState.showSnackbar(resources.getString(R.string.quick_add_failed)) }
            },
        )
    }
    val newCategorySheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val renameCategorySheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    if (showNewCategorySheet) {
        var newListVault by remember { mutableStateOf(shownVault ?: vaults.firstOrNull { it.isDefault }?.uri) }
        ModalBottomSheet(
            onDismissRequest = {
                showNewCategorySheet = false
                newCategoryName = ""
            },
            sheetState = newCategorySheetState,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .windowInsetsPadding(WindowInsets.ime)
                    .padding(bottom = 16.dp),
            ) {
                Text(
                    text = stringResource(R.string.home_new_category_title),
                    style = MaterialTheme.typography.titleLarge,
                )
                Spacer(modifier = Modifier.height(12.dp))
                OutlinedTextField(
                    value = newCategoryName,
                    onValueChange = { newCategoryName = it },
                    singleLine = true,
                    label = { Text(text = stringResource(R.string.home_new_category_hint)) },
                    modifier = Modifier.fillMaxWidth(),
                )
                if (vaults.size > 1) {
                    Spacer(modifier = Modifier.height(8.dp))
                    VaultPickerChip(vaults = vaults, selected = newListVault, onSelect = { newListVault = it })
                }
                Spacer(modifier = Modifier.height(16.dp))
                Row(
                    horizontalArrangement = Arrangement.End,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    TextButton(
                        onClick = {
                            scope.launch {
                                newCategorySheetState.hide()
                                showNewCategorySheet = false
                                newCategoryName = ""
                            }
                        },
                    ) {
                        Text(text = stringResource(R.string.action_cancel))
                    }
                    TextButton(
                        onClick = {
                            viewModel.createCategory(newCategoryName, newListVault.takeIf { vaults.size > 1 })
                            scope.launch {
                                newCategorySheetState.hide()
                                showNewCategorySheet = false
                                newCategoryName = ""
                            }
                        },
                        enabled = newCategoryName.trim().isNotEmpty(),
                    ) {
                        Text(text = stringResource(R.string.action_save))
                    }
                }
            }
        }
    }

    if (renameTarget != null) {
        val validation = remember(renameValue) { validateCategoryNameForRename(renameValue) }
        val errorText = validation.errorMessageResId?.let { stringResource(it) }
        ModalBottomSheet(
            onDismissRequest = {
                renameTarget = null
                renameValue = ""
            },
            sheetState = renameCategorySheetState,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .windowInsetsPadding(WindowInsets.ime)
                    .padding(bottom = 16.dp),
            ) {
                Text(
                    text = stringResource(R.string.home_rename_category_title),
                    style = MaterialTheme.typography.titleLarge,
                )
                Spacer(modifier = Modifier.height(12.dp))
                OutlinedTextField(
                    value = renameValue,
                    onValueChange = { renameValue = it },
                    singleLine = true,
                    label = { Text(text = stringResource(R.string.home_rename_category_hint)) },
                    isError = errorText != null,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (errorText != null) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = errorText,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.labelSmall,
                    )
                }
                Spacer(modifier = Modifier.height(16.dp))
                Row(
                    horizontalArrangement = Arrangement.End,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    TextButton(
                        onClick = {
                            scope.launch {
                                renameCategorySheetState.hide()
                                renameTarget = null
                                renameValue = ""
                            }
                        },
                    ) {
                        Text(text = stringResource(R.string.action_cancel))
                    }
                    TextButton(
                        onClick = {
                            val target = renameTarget
                            val normalized = validation.normalizedFileName
                            if (target != null && normalized != null) {
                                viewModel.renameCategory(target.uri, normalized)
                            }
                            scope.launch {
                                renameCategorySheetState.hide()
                                renameTarget = null
                                renameValue = ""
                            }
                        },
                        enabled = validation.normalizedFileName != null,
                    ) {
                        Text(text = stringResource(R.string.action_save))
                    }
                }
            }
        }
    }

    if (deleteTarget != null) {
        val freed = remember(deleteTarget, uiState.categories, settings.enableTasksPluginSupport) {
            val note = deleteTarget?.uri?.toString()
            if (note == null || !settings.enableTasksPluginSupport) emptyList() else {
                CutLinks.whenDeleting(note, uiState.categories.flatMap { list -> list.todos.map { list.linked(it) } })
            }
        }
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text(text = stringResource(R.string.home_delete_category_title)) },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = stringResource(R.string.home_delete_category_body),
                        textAlign = TextAlign.Start,
                    )
                    if (freed.isNotEmpty()) {
                        Text(text = stringResource(R.string.link_delete_list))
                        CutLinkCards(freed)
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val target = deleteTarget
                        if (target != null) viewModel.deleteCategory(target.uri)
                        deleteTarget = null
                    },
                ) {
                    Text(text = stringResource(R.string.home_delete_category_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) {
                    Text(text = stringResource(R.string.action_cancel))
                }
            },
        )
    }

    if (showSearch) {
        SearchSheet(
            categories = visibleCategories,
            tasksPlugin = settings.enableTasksPluginSupport,
            onOpenCategory = { uri ->
                showSearch = false
                onOpenCategory(uri)
            },
            onPreview = { uri, todo -> preview = NotePreviewRequest(uri, todo) },
            onSearchInObsidian = { query ->
                val folder = shownVault ?: fileRepository.getFolderUri()
                if (folder != null) {
                    val vault = ObsidianLinks.vaultName(localContext, folder)
                    if (!ObsidianLinks.launch(localContext, ObsidianLinks.searchUri(vault, query))) {
                        scope.launch { snackbarHostState.showSnackbar(resources.getString(R.string.preview_obsidian_missing)) }
                    }
                }
            },
            onDismiss = { showSearch = false },
        )
    }

    preview?.let { request ->
        NotePreviewSheet(
            noteUri = request.noteUri,
            todo = request.todo,
            markers = settings.toTaskMarkers(),
            onDismiss = { preview = null },
            // Not over an unsaved draft: it is about the note as it is now.
            onPlaced = if (editFamily?.second?.isChanged == true || (editItem != null && editChanged)) null else {
                {
                    editFamily = null
                    editItem = null
                    viewModel.refresh(showLoading = false)
                }
            },
            onObsidianMissing = {
                scope.launch { snackbarHostState.showSnackbar(resources.getString(R.string.preview_obsidian_missing)) }
            },
        )
    }

    val conflictResolver = remember { ConflictResolver(localContext.applicationContext, fileRepository) }
    // Ten seconds "Undo" after a merge; it puts back note and copy from the backup.
    fun offerUndo(text: String, backupId: String) {
        scope.launch {
            val answer = withTimeoutOrNull(UNDO_MS) {
                snackbarHostState.showSnackbar(
                    message = text,
                    actionLabel = resources.getString(R.string.conflict_undo),
                    duration = SnackbarDuration.Indefinite,
                )
            }
            if (answer == SnackbarResult.ActionPerformed) {
                val restored = conflictResolver.restore(backupId)
                viewModel.refresh(showLoading = false)
                snackbarHostState.showSnackbar(
                    resources.getString(if (restored) R.string.conflict_undone else R.string.settings_merged_restore_failed),
                )
            }
        }
    }

    conflictToMerge?.let { conflict ->
        ConflictSheet(
            conflict = conflict,
            resolver = conflictResolver,
            markers = settings.toTaskMarkers(),
            onDismiss = { conflictToMerge = null },
            onMerged = { backupId ->
                conflictToMerge = null
                viewModel.refresh(showLoading = false)
                offerUndo(resources.getString(R.string.conflict_merged, conflict.relPath.substringAfterLast('/')), backupId)
            },
            onOpenInObsidian = {
                val folder = Uri.parse(conflict.folder)
                val vault = ObsidianLinks.vaultName(localContext, folder)
                if (!ObsidianLinks.launch(localContext, ObsidianLinks.openNoteUri(vault, conflict.relPath))) {
                    scope.launch { snackbarHostState.showSnackbar(resources.getString(R.string.preview_obsidian_missing)) }
                }
            },
        )
    }

    // "Merge clear cases automatically": only with a known base and nothing to ask, once per copy.
    val autoTried = remember { mutableSetOf<String>() }
    LaunchedEffect(conflicts, settings.conflictMode) {
        if (settings.conflictMode != ConflictMode.AUTO) return@LaunchedEffect
        val markers = settings.toTaskMarkers()
        for (conflict in conflicts.distinctBy { it.folder to it.relPath }) {
            if (!autoTried.add(conflict.folder + "/" + conflict.copyPath)) continue
            val prepared = conflictResolver.prepare(conflict, markers) ?: continue
            if (!prepared.result.isClean) continue
            val outcome = conflictResolver.apply(prepared, emptyMap(), markers)
            if (outcome is MergeOutcome.Done) {
                viewModel.refresh(showLoading = false)
                offerUndo(resources.getString(R.string.conflict_merged_auto, conflict.relPath.substringAfterLast('/')), outcome.backupId)
            }
        }
    }

    if (showChangelogSheet) {
        ChangelogBottomSheet(
            onDismissRequest = {
                showChangelogSheet = false
            },
        )
    }

    val taskSelection = remember { TaskSelection() }
    LaunchedEffect(shownVault) { taskSelection.stop() }
    val links = remember(uiState.categories, settings.enableTasksPluginSupport) { uiState.categories.dependencies(settings.enableTasksPluginSupport) }
    CompositionLocalProvider(LocalTaskSelection provides taskSelection, LocalDependencies provides links) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(text = stringResource(R.string.home_title)) },
                actions = {
                    VaultSwitcher(
                        vaults = vaults,
                        selected = shownVault,
                        openCounts = remember(uiState.categories) {
                            uiState.categories.groupBy { it.vault }.mapValues { (_, lists) -> lists.sumOf { it.todoCount - it.doneCount } }
                        },
                        onSelect = vaultSettings::select,
                        onManage = onOpenSettings,
                    )
                    // Shown only while changed notes are read for more than half a second.
                    if (!(syncProgress?.firstBuild == true && uiState.categories.isEmpty())) SyncIndicator(syncProgress)
                    // One order for the tasks of all tabs and lists, also inside a list.
                    TodoSortMenu(
                        sort = settings.todoSort,
                        sortGroup = settings.todoSortGroup,
                        groupNames = sortGroupNames(tagDefinitionsByList.values),
                        onSelect = { sort, group ->
                            if (group != null) appSettingsRepository.setTodoSortGroup(group)
                            appSettingsRepository.setTodoSort(sort)
                        },
                        hideDoneLists = settings.hideDoneLists.takeIf { shownTab == HomeTab.LISTS },
                        onHideDoneListsChange = appSettingsRepository::setHideDoneLists,
                    )
                    IconButton(onClick = { showSearch = true }) {
                        Icon(imageVector = Icons.Filled.Search, contentDescription = stringResource(R.string.cd_search))
                    }
                    IconButton(onClick = onOpenSettings) {
                        Icon(
                            imageVector = Icons.Filled.Settings,
                            contentDescription = stringResource(R.string.cd_open_settings),
                        )
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        bottomBar = {
            if (taskSelection.active) {
                SelectionBar(taskSelection, settings, fileRepository, snackbarHostState, scope)
            } else NavigationBar {
                // Daily focus on the left, as its own tab; hidden when switched off in the settings.
                if (settings.showDailyFocus) {
                    val remaining = uiState.copy(categories = visibleCategories).remainingFor(settings.dailyFocusRange, settings.enableTasksPluginSupport)
                    NavigationBarItem(
                        selected = shownTab == HomeTab.FOCUS,
                        onClick = { tab = HomeTab.FOCUS },
                        icon = {
                            BadgedBox(badge = { if (remaining > 0) Badge { Text(text = remaining.toString()) } }) {
                                Icon(Icons.Filled.Star, contentDescription = null)
                            }
                        },
                        label = { Text(text = stringResource(R.string.home_daily_focus_title)) },
                    )
                }
                if (decisionsShown) {
                    NavigationBarItem(
                        selected = shownTab == HomeTab.DECIDE,
                        onClick = { tab = HomeTab.DECIDE },
                        icon = {
                            BadgedBox(badge = { if (tasksToDecide.isNotEmpty()) Badge { Text(text = tasksToDecide.size.toString()) } }) {
                                Icon(Icons.Filled.QuestionMark, contentDescription = null)
                            }
                        },
                        label = { Text(text = stringResource(R.string.home_tab_decide)) },
                    )
                }
                NavigationBarItem(
                    selected = shownTab == HomeTab.LISTS,
                    onClick = { tab = HomeTab.LISTS },
                    icon = { Icon(Icons.AutoMirrored.Filled.List, contentDescription = null) },
                    label = { Text(text = stringResource(R.string.home_tab_lists)) },
                )
                NavigationBarItem(
                    selected = shownTab == HomeTab.CALENDAR,
                    onClick = { tab = HomeTab.CALENDAR },
                    icon = { Icon(Icons.Filled.CalendarMonth, contentDescription = null) },
                    label = { Text(text = stringResource(R.string.home_tab_calendar)) },
                )
            }
        },
        floatingActionButton = {
          if (!taskSelection.active) Row(verticalAlignment = Alignment.CenterVertically) {
            // ⚡ Quick capture, next to "new list": the list comes from the words, else the Inbox.
            SmallFloatingActionButton(
                onClick = { showQuickAdd = true },
                elevation = FloatingActionButtonDefaults.elevation(
                    defaultElevation = 0.dp,
                    pressedElevation = 0.dp,
                    focusedElevation = 0.dp,
                    hoveredElevation = 0.dp,
                ),
            ) {
                Icon(
                    imageVector = Icons.Filled.Bolt,
                    contentDescription = stringResource(R.string.cd_quick_add),
                )
            }
            if (shownTab == HomeTab.LISTS) {
            Spacer(modifier = Modifier.width(12.dp))
            FloatingActionButton(
                onClick = { showNewCategorySheet = true },
                shape = todosianFabShape(),
                // The cookie shape is concave; Skia's spot-shadow tessellation for concave
                // outlines is pathologically slow and freezes the RenderThread during
                // navigation animations. Keep depth via tonal colors instead of a shadow.
                elevation = FloatingActionButtonDefaults.elevation(
                    defaultElevation = 0.dp,
                    pressedElevation = 0.dp,
                    focusedElevation = 0.dp,
                    hoveredElevation = 0.dp,
                ),
            ) {
                Icon(
                    imageVector = Icons.Filled.Add,
                    contentDescription = stringResource(R.string.cd_add_category),
                )
            }
            }
          }
        },
        modifier = modifier.fillMaxSize(),
    ) { scaffoldPadding ->
      Column(modifier = Modifier.fillMaxSize().padding(scaffoldPadding)) {
        if (remindersNeeded && !reminderWarningHidden) {
            ReminderWarningCard(
                onClick = { showReminderHealth = true },
                onDismiss = { reminderWarningHidden = true },
                modifier = Modifier
                    .padding(horizontal = TodosianDimens.ScreenHorizontalPadding)
                    .padding(bottom = 12.dp),
            )
        }
        WhoAreYouHint(
            fileRepository = fileRepository,
            modifier = Modifier
                .padding(horizontal = TodosianDimens.ScreenHorizontalPadding)
                .padding(bottom = 12.dp),
        )
        // The daily focus tab reads its tasks itself.
        if (shownTab != HomeTab.FOCUS) SideEffect { taskSelection.onChanged = { viewModel.refresh(showLoading = false) } }
        if (shownTab == HomeTab.FOCUS) {
            DailyFocusScreen(
                fileRepository = fileRepository,
                appSettingsRepository = appSettingsRepository,
                onBack = {},
                embedded = true,
                filter = focusFilter,
                taskSelection = taskSelection,
                onFilterChange = { focusFilter = it },
                onOpenList = onOpenCategory,
                onOpenWeekReview = onOpenWeekReview.takeIf { settings.enableTasksPluginSupport },
                modifier = Modifier.weight(1f),
            )
            return@Column
        }
        if (shownTab == HomeTab.DECIDE && !uiState.isLoading) {
            splitItem?.let { (item, plan) ->
                val definitions = tagDefinitionsByList[item.category.uri]
                LaunchedEffect(definitions) { definitions?.let(plan::applyDefinitions) }
                SubtaskOverviewDialog(
                    state = plan,
                    settings = settings,
                    appSettingsRepository = appSettingsRepository,
                    fileRepository = fileRepository,
                    noteUri = item.category.uri,
                    askFirstDay = true,
                    focusNewStep = true,
                    onDismiss = { splitItem = null },
                    onDone = { firstDay ->
                        splitItem = null
                        if (plan.isChanged || firstDay != null) {
                            val edit = plan.edit(firstDay)
                            val stepPlanned = SubtaskPlan.hasPlannedStep(edit.steps)
                            // The task as edited in the overview, too.
                            val text = edit.parentText ?: item.todo.text
                            val meta = edit.parentMeta ?: item.todo.toMeta()
                            val planned = stepPlanned || !item.waitsAs(text, meta, settings)
                            // Without a day the task still waits, so it comes again in the next round.
                            decisionRound = if (planned) {
                                decisionRound.copy(decided = decisionRound.decided + 1)
                            } else {
                                decisionRound.copy(skipped = decisionRound.skipped + decisionKey(item.category.uri, item.todo.edited(text, meta)))
                            }
                            // Under way now: no longer "someday", nor waiting for the day it was to come back.
                            val awake = if (!stepPlanned || !DecisionTasks.isSomeday(item.todo.edited(text, meta))) edit else {
                                edit.copy(
                                    parentText = DecisionTasks.withoutSomeday(text),
                                    parentMeta = meta.copy(scheduledDate = meta.scheduledDate.takeIf { it != item.todo.scheduledDate }),
                                )
                            }
                            viewModel.split(item.category.uri, item.todo, awake)
                        }
                    },
                )
            }
            editFamily?.let { (item, plan) ->
                val definitions = tagDefinitionsByList[item.category.uri]
                LaunchedEffect(definitions) { definitions?.let(plan.state::applyDefinitions) }
                SubtaskOverviewDialog(
                    state = plan.state,
                    settings = settings,
                    appSettingsRepository = appSettingsRepository,
                    fileRepository = fileRepository,
                    noteUri = item.category.uri,
                    title = R.string.category_edit_todo_title,
                    initialStep = plan.openStep,
                    onShowNote = { preview = NotePreviewRequest(item.category.uri, it) },
                    onAction = { todo, action ->
                        editFamily = null
                        if (todo.lineIndex == item.todo.lineIndex) decisionRound = decisionRound.copy(decided = decisionRound.decided + 1)
                        viewModel.decide(item.category.uri, todo, TaskDecision.Act(action))
                    },
                    onDismiss = { editFamily = null },
                    onDone = {
                        editFamily = null
                        if (plan.isChanged) {
                            val edit = plan.edit(settings.enableTasksPluginSupport)
                            if (!item.waitsAfter(plan, edit, settings)) decisionRound = decisionRound.copy(decided = decisionRound.decided + 1)
                            viewModel.editSubtasks(item.category.uri, plan.task, edit)
                        }
                    },
                )
            }
            editItem?.let { item ->
                TaskEditSheet(
                    todo = item.todo,
                    tree = item.category.tree,
                    definitions = tagDefinitionsByList[item.category.uri] ?: TagDefinitions.EMPTY,
                    settings = settings,
                    appSettingsRepository = appSettingsRepository,
                    affected = { SubtaskPlan.affected(item.category.tree, item.todo, it) },
                    onDismiss = { editItem = null },
                    onSave = { edit ->
                        editItem = null
                        if (!item.waitsAs(edit.text, edit.meta, settings)) decisionRound = decisionRound.copy(decided = decisionRound.decided + 1)
                        viewModel.edit(item.category.uri, item.todo, edit) { written ->
                            edit.placed(item.category.uri, item.todo, written, settings.toTaskMarkers())?.let { placeTask = it }
                        }
                    },
                    onAction = { action ->
                        editItem = null
                        decisionRound = decisionRound.copy(decided = decisionRound.decided + 1)
                        viewModel.decide(item.category.uri, item.todo, TaskDecision.Act(action))
                    },
                    place = remember(item) { TaskPlaceInVault(fileRepository, item.category.uri) },
                    listName = item.category.pathInVault.substringAfterLast('/'),
                    onShowNote = { preview = NotePreviewRequest(item.category.uri, item.todo) },
                    onChanged = { editChanged = it },
                )
            }
            placeTask?.let { task ->
                PlaceTaskDialog(
                    task = task,
                    onDismiss = { placeTask = null },
                    onPlaced = {
                        placeTask = null
                        viewModel.refresh(showLoading = false)
                    },
                )
            }
            // A tapped question is shown on its card, also when the tab was left as a list.
            key(firstDecision) {
                DecisionTab(
                    items = tasksToDecide,
                    selection = taskSelection,
                    round = decisionRound,
                    onRoundChange = { decisionRound = it },
                    settings = settings,
                    tagDefinitionsOf = { tagDefinitionsByList[it.uri] },
                    tagDisplay = tagDisplay,
                    onDecide = { item, decision -> viewModel.decide(item.category.uri, item.todo, decision) },
                    onSplit = { item ->
                        val definitions = tagDefinitionsByList[item.category.uri] ?: TagDefinitions.EMPTY
                        splitItem = item to SubtaskPlanState(settings).apply { load(item.todo, item.category.tree, definitions) }
                    },
                    onEdit = { item ->
                        val definitions = tagDefinitionsByList[item.category.uri] ?: TagDefinitions.EMPTY
                        val family = OpenSubtaskPlan.forEdit(settings, item.todo, item.category.tree, definitions)
                        if (family == null) editItem = item else editFamily = item to family
                    },
                    onOpenList = { onOpenCategory(it.uri) },
                    onShowNote = { preview = NotePreviewRequest(it.category.uri, it.todo) },
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = TodosianDimens.ScreenHorizontalPadding),
                )
            }
            return@Column
        }
        val completer = rememberTaskCompleter()
        val toggleTodo: (Category, Todo) -> Unit = { category, todo ->
            completer.toggle(todo, category.tree, settings.enableTasksPluginSupport) { viewModel.toggleTodo(category.uri, todo, it) }
        }
        val categories = remember(overviewCategories, settings.categorySort, vaults) {
            val sorted = when (settings.categorySort) {
                CategorySort.A_Z -> overviewCategories.sortedBy { it.pathInVault.lowercase() }
                CategorySort.MOST_REMAINING -> overviewCategories.sortedByDescending { it.todoCount - it.doneCount }
            }
            // With all vaults shown, the lists of one vault stay together, in the vaults' order.
            val order = vaults.withIndex().associate { (index, vault) -> vault.uri to index }
            sorted.sortedBy { order[it.vault] ?: 0 }
        }

        // Notes without tasks are left out of the lists (switchable); a list made here stays.
        val listedCategories = remember(categories, settings.hideEmptyNotes, settings.hideDoneLists, uiState.createdHere) {
            categories.filter { category ->
                category.uri in uiState.createdHere || (
                    (!settings.hideEmptyNotes || category.todoCount > 0) &&
                        // All tasks done: left out with the "hide done lists" chip.
                        !(settings.hideDoneLists && category.todoCount > 0 && category.doneCount == category.todoCount)
                    )
            }
        }

        val contentState = remember(uiState.isLoading, categories.isEmpty()) {
            when {
                uiState.isLoading -> HomeContentState.LOADING
                categories.isEmpty() -> HomeContentState.EMPTY
                else -> HomeContentState.DATA
            }
        }

        TodosianPullToRefreshBox(
            isRefreshing = uiState.isRefreshing,
            onRefresh = { viewModel.refresh(showLoading = false, showRefreshing = true) },
            enabled = !uiState.isLoading,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = TodosianDimens.ScreenHorizontalPadding),
        ) {
            AnimatedContent(
                targetState = contentState,
                transitionSpec = {
                    fadeIn(animationSpec = tween(220)) togetherWith
                        fadeOut(animationSpec = tween(160))
                },
                label = "home-content",
                modifier = Modifier.fillMaxSize(),
            ) { state ->
                when (state) {
                    HomeContentState.LOADING -> {
                        val firstBuild = syncProgress?.takeIf { it.firstBuild }
                        if (firstBuild != null) {
                            FirstBuildProgress(progress = firstBuild, modifier = Modifier.fillMaxSize())
                        } else {
                            Box(
                                modifier = Modifier.fillMaxSize(),
                                contentAlignment = Alignment.Center,
                            ) {
                                TodosianLoadingIndicator()
                            }
                        }
                    }

                    HomeContentState.EMPTY -> {
                        Column(modifier = Modifier.fillMaxSize()) {
                            BoxWithConstraints(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth(),
                            ) {
                                val viewportHeight = maxHeight
                                LazyColumn(modifier = Modifier.fillMaxSize()) {
                                    item {
                                        EmptyHomeState(
                                            onCreateCategory = { showNewCategorySheet = true },
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(viewportHeight),
                                        )
                                    }
                                }
                            }
                        }
                    }

                    HomeContentState.DATA -> if (shownTab == HomeTab.CALENDAR) {
                        CalendarTab(
                            fileRepository = fileRepository,
                            views = shownViews,
                            shownVault = shownVault?.toString(),
                            selection = remember(calendarFilter) { FilterSelection.decode(calendarFilter) },
                            onSelectionChange = { calendarFilter = it.encode() },
                            onViewSaved = reloadViews,
                            categories = categories,
                            settings = settings,
                            tagDefinitions = tagDefinitionsByList,
                            tagDisplay = tagDisplay,
                            onOpenCategory = { onOpenFilteredCategory(it, calendarFilter) },
                            onToggleTodo = toggleTodo,
                            onShowNote = { preview = NotePreviewRequest(it.listUri, it.todo) },
                        )
                    } else {
                        val selection = remember(listsFilter) { FilterSelection.decode(listsFilter) }
                        val filterTasks = remember(listedCategories, tagDefinitionsByList) {
                            listFilterTasks(listedCategories, tagDefinitionsByList)
                        }
                        val filterBar = rememberFilterBar(filterTasks, tagDefinitionsByList.values, shownViews, settings.filterBar, selection)
                        Column(modifier = Modifier.fillMaxSize()) {
                            TaskFilterBar(
                                model = filterBar,
                                tasks = filterTasks,
                                selection = selection,
                                onSelectionChange = { listsFilter = it.encode() },
                                fileRepository = fileRepository,
                                views = shownViews,
                                shownVault = shownVault?.toString(),
                                onViewSaved = reloadViews,
                                canSelect = settings.homeLayout == HomeLayout.TASKS || filterBar.filter.isActive,
                            )
                            Spacer(modifier = Modifier.height(12.dp))

                            // Syncthing conflicts: the copy's tasks are not shown, so say it here.
                            // Several copies of one note are merged one after the other, the oldest first.
                            conflicts.distinctBy { it.folder to it.relPath }.forEach { conflict ->
                                ConflictCard(conflict = conflict, onClick = { conflictToMerge = conflict })
                                Spacer(modifier = Modifier.height(12.dp))
                            }

                            // Tiles cannot show a filter, so a filter shows the lists with their tasks.
                            if (settings.homeLayout == HomeLayout.TASKS || filterBar.filter.isActive) {
                                HomeTaskSections(
                                    filter = filterBar.filter.takeIf { it.isActive },
                                    categories = listedCategories,
                                    settings = settings,
                                    tagDefinitions = tagDefinitionsByList,
                                    tagDisplay = tagDisplay,
                                    onToggleCollapse = { category ->
                                        val key = category.uri.toString()
                                        val collapsed = settings.homeCollapsed
                                        appSettingsRepository.setHomeCollapsed(if (key in collapsed) collapsed - key else collapsed + key)
                                    },
                                    onOpenCategory = { onOpenFilteredCategory(it, listsFilter) },
                                    onHideCategory = onHideCategory,
                                    onToggleTodo = toggleTodo,
                                    onShowNote = { preview = NotePreviewRequest(it.listUri, it.todo) },
                                    header = {},
                                )
                            } else LazyVerticalGrid(
                                columns = GridCells.Fixed(2),
                                contentPadding = PaddingValues(bottom = 96.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier.fillMaxSize(),
                            ) {
                                items(
                                    items = listedCategories,
                                    key = { it.uri.toString() },
                                ) { category ->
                                    CategoryCard(
                                        category = category,
                                        onClick = { onOpenCategory(category.uri) },
                                        onRename = {
                                            renameTarget = category
                                            // Notes in subfolders show their path; rename only the file itself.
                                            renameValue = category.displayName.substringAfterLast('/')
                                        },
                                        onHide = { onHideCategory(category) },
                                        onDelete = {
                                            deleteTarget = category
                                        },
                                        modifier = Modifier.animateItem(
                                            fadeInSpec = tween(durationMillis = 180),
                                            placementSpec = spring(
                                                stiffness = Spring.StiffnessMediumLow,
                                            ),
                                            fadeOutSpec = tween(durationMillis = 160),
                                        ),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
      }
    }
    }
}

private enum class HomeTab { FOCUS, DECIDE, LISTS, CALENDAR }

private enum class HomeContentState {
    LOADING,
    EMPTY,
    DATA,
}

private data class RenameCategoryValidation(
    val normalizedFileName: String?,
    @param:StringRes val errorMessageResId: Int?,
)

private fun validateCategoryNameForRename(input: String): RenameCategoryValidation {
    val trimmed = input.trim()
    if (trimmed.isEmpty()) {
        return RenameCategoryValidation(
            normalizedFileName = null,
            errorMessageResId = R.string.home_rename_category_error_empty,
        )
    }

    if (trimmed.contains("sync-conflict", ignoreCase = true)) {
        return RenameCategoryValidation(
            normalizedFileName = null,
            errorMessageResId = R.string.home_rename_category_error_sync_conflict,
        )
    }

    val invalidChars = charArrayOf('/', '\\', ':', '*', '?', '"', '<', '>', '|')
    if (trimmed.any { it in invalidChars }) {
        return RenameCategoryValidation(
            normalizedFileName = null,
            errorMessageResId = R.string.home_rename_category_error_invalid_chars,
        )
    }

    val base = trimmed.removeSuffix(".md").removeSuffix(".MD").removeSuffix(".Md").removeSuffix(".mD").trim()
    if (base.isEmpty()) {
        return RenameCategoryValidation(
            normalizedFileName = null,
            errorMessageResId = R.string.home_rename_category_error_empty,
        )
    }

    val normalized = "$base.md"
    return RenameCategoryValidation(
        normalizedFileName = normalized,
        errorMessageResId = null,
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CategoryCard(
    category: Category,
    onClick: () -> Unit,
    onRename: () -> Unit,
    onHide: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val progress = if (category.todoCount == 0) 0f else category.doneCount.toFloat() / category.todoCount.toFloat()
    var menuExpanded by remember(category.uri) { mutableStateOf(false) }
    val shape = MaterialTheme.shapes.extraLarge
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
        shape = shape,
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .combinedClickable(
                onLongClickLabel = stringResource(R.string.home_category_action_hide),
                onLongClick = onHide,
                onClick = onClick,
            ),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
        ) {
            Box(modifier = Modifier.fillMaxWidth()) {
                IconButton(
                    onClick = { menuExpanded = true },
                    modifier = Modifier.align(Alignment.TopEnd),
                ) {
                    Icon(
                        imageVector = Icons.Filled.MoreVert,
                        contentDescription = stringResource(R.string.cd_overflow_menu),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false },
                ) {
                    DropdownMenuItem(
                        text = { Text(text = stringResource(R.string.home_category_action_rename)) },
                        onClick = {
                            menuExpanded = false
                            onRename()
                        },
                    )
                    DropdownMenuItem(
                        text = { Text(text = stringResource(R.string.home_category_action_hide)) },
                        onClick = {
                            menuExpanded = false
                            onHide()
                        },
                    )
                    DropdownMenuItem(
                        text = { Text(text = stringResource(R.string.home_category_action_delete)) },
                        onClick = {
                            menuExpanded = false
                            onDelete()
                        },
                    )
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                category.vault?.let { LocalVaultColors.current[it] }?.let { color ->
                    VaultDot(color, size = 10.dp, modifier = Modifier.padding(end = 8.dp))
                }
                Text(
                    text = category.pathInVault,
                    style = MaterialTheme.typography.titleLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "${category.doneCount}/${category.todoCount}",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(12.dp))
            TodosianLinearProgress(
                progress = progress,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun EmptyHomeState(
    onCreateCategory: () -> Unit,
    modifier: Modifier = Modifier,
) {
    TodosianEmptyState(
        icon = Icons.Outlined.CreateNewFolder,
        title = stringResource(R.string.home_empty_title),
        subtitle = stringResource(R.string.home_empty_subtitle),
        actionLabel = stringResource(R.string.home_create_category),
        onAction = onCreateCategory,
        modifier = modifier,
    )
}

internal class HomeViewModelFactory(
    private val fileRepository: FileRepository,
    private val appSettingsRepository: AppSettingsRepository,
) : ViewModelProvider.Factory {
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(HomeViewModel::class.java)) {
            @Suppress("UNCHECKED_CAST")
            return HomeViewModel(fileRepository, appSettingsRepository) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class")
    }
}

private const val UNDO_MS = 10_000L

/** Whether the task still needs a decision after it was edited in [plan] together with others. */
private fun DecisionItem.waitsAfter(plan: OpenSubtaskPlan, edit: SubtaskEdit, settings: AppSettings): Boolean {
    if (plan.task.lineIndex == todo.lineIndex) {
        return !SubtaskPlan.hasPlannedStep(edit.steps) && waitsAs(edit.parentText ?: todo.text, edit.parentMeta ?: todo.toMeta(), settings)
    }
    val step = edit.steps.firstOrNull { it.existing?.lineIndex == todo.lineIndex } ?: return false
    return waitsAs(step.text, step.meta, settings)
}
