package com.isotjs.todosian.ui.settings

import com.isotjs.todosian.utils.TagGroup
import com.isotjs.todosian.utils.TagDisplaySettings
import com.isotjs.todosian.utils.TagDisplayMode
import com.isotjs.todosian.utils.TagDisplay
import androidx.compose.material.icons.automirrored.filled.CallSplit
import androidx.compose.material.icons.automirrored.filled.Label
import androidx.compose.material3.FilterChip
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Checkbox
import com.isotjs.todosian.utils.PersonScope
import com.isotjs.todosian.utils.TagTerm
import androidx.compose.material.icons.filled.FilterList
import com.isotjs.todosian.utils.FilterBarSettings
import com.isotjs.todosian.utils.TagDefinitionParser
import com.isotjs.todosian.utils.TagDefinitions
import android.content.Intent
import android.net.Uri
import com.isotjs.todosian.data.Vault
import com.isotjs.todosian.data.VaultSettings
import com.isotjs.todosian.ui.components.VaultDot
import com.isotjs.todosian.ui.components.rememberVaults
import androidx.compose.runtime.collectAsState
import android.provider.Settings
import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.text.format.DateFormat
import androidx.activity.compose.BackHandler
import androidx.annotation.ArrayRes
import androidx.annotation.StringRes
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.ColorLens
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.FormatListNumbered
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.AccountTree
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.EmojiEmotions
import androidx.compose.material.icons.filled.EventBusy
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.FiberNew
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.Sell
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.QuestionMark
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.FilterListOff
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.EventAvailable
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Today
import com.isotjs.todosian.notifications.FocusTimer
import com.isotjs.todosian.utils.PostponeCount
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.VerticalAlignTop
import androidx.compose.material.icons.filled.ViewDay
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemColors
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SheetValue
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.isotjs.todosian.ui.components.AiSettingsPanel
import androidx.lifecycle.viewmodel.compose.viewModel
import com.isotjs.todosian.BuildConfig
import com.isotjs.todosian.R
import com.isotjs.todosian.data.FileRepository
import com.isotjs.todosian.data.PreferencesManager
import com.isotjs.todosian.data.model.Category
import com.isotjs.todosian.data.settings.AppSettings
import com.isotjs.todosian.data.settings.AppSettingsRepository
import com.isotjs.todosian.data.settings.CategorySort
import com.isotjs.todosian.data.settings.HomeLayout
import com.isotjs.todosian.data.settings.StartTab
import com.isotjs.todosian.data.settings.DeletedNoteReminders
import com.isotjs.todosian.data.settings.TaskIdMode
import com.isotjs.todosian.data.settings.ConflictMode
import androidx.compose.material.icons.automirrored.filled.CallMerge
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Fingerprint
import com.isotjs.todosian.data.settings.FolderWatchMode
import com.isotjs.todosian.data.settings.ReminderRepeat
import com.isotjs.todosian.sync.FolderWatchScheduler
import com.isotjs.todosian.notifications.DueReminderNotifier
import com.isotjs.todosian.notifications.TaskReminderScheduler
import com.isotjs.todosian.ui.components.DailyFocusRangeDialog
import com.isotjs.todosian.ui.components.NumberWheelDialog
import com.isotjs.todosian.ui.home.monthsUnit
import com.isotjs.todosian.ui.home.somedayLabel
import com.isotjs.todosian.utils.DailyQuestion
import com.isotjs.todosian.utils.DecisionTasks
import com.isotjs.todosian.utils.ListRuleKind
import com.isotjs.todosian.ui.components.ReminderHealthDialog
import com.isotjs.todosian.ui.components.rememberReminderIssues
import com.isotjs.todosian.ui.components.dailyFocusRangeLabel
import com.isotjs.todosian.data.settings.NewTodoFilePosition
import com.isotjs.todosian.data.settings.ThemeMode
import com.isotjs.todosian.data.settings.TodoGrouping
import com.isotjs.todosian.data.settings.TodoSort
import com.isotjs.todosian.ui.components.ChangelogBottomSheet
import com.isotjs.todosian.ui.components.TodosianSectionHeader
import com.isotjs.todosian.ui.components.SettingTitle
import com.isotjs.todosian.ui.components.SubtaskTemplatesDialog
import com.isotjs.todosian.utils.TaskMarkers
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.format.TextStyle
import com.isotjs.todosian.data.settings.UnblockedAlerts
import androidx.compose.material.icons.outlined.LockOpen

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    fileRepository: FileRepository,
    appSettingsRepository: AppSettingsRepository,
    preferencesManager: PreferencesManager,
    onBack: () -> Unit,
    onRequireOnboarding: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val viewModel: SettingsViewModel = viewModel(
        factory = SettingsViewModelFactory(fileRepository),
    )

    var showChangelogSheet by remember { mutableStateOf(false) }

    val settings by appSettingsRepository.settings.collectAsStateWithLifecycle(
        initialValue = remember { appSettingsRepository.current },
    )
    val storageState by viewModel.storageState.collectAsStateWithLifecycle()

    val context = LocalContext.current
    val resources = LocalResources.current
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (!granted) {
            scope.launch {
                snackbarHostState.showSnackbar(
                    message = resources.getString(R.string.settings_notification_permission_denied),
                )
            }
        }
    }

    LaunchedEffect(viewModel) {
        viewModel.events.collectLatest { event ->
            when (event) {
                is SettingsViewModel.Event.ShowMessage ->
                    snackbarHostState.showSnackbar(resources.getString(event.messageResId))

                SettingsViewModel.Event.RequireOnboarding -> onRequireOnboarding()
            }
        }
    }

    val extraFolderLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree(),
    ) { uri ->
        if (uri != null) viewModel.addExtraFolder(uri)
    }
    var vaultDetailsTarget by remember { mutableStateOf<Uri?>(null) }

    var showThemeDialog by remember { mutableStateOf(false) }
    var showSortDialog by remember { mutableStateOf(false) }
    var showHomeLayoutDialog by remember { mutableStateOf(false) }
    var showStartTabDialog by remember { mutableStateOf(false) }
    var showHomeCountDialog by remember { mutableStateOf(false) }
    var showGroupingDialog by remember { mutableStateOf(false) }
    var showTodoSortDialog by remember { mutableStateOf(false) }
    var showNewTodoFilePositionDialog by remember { mutableStateOf(false) }
    var captureTargetVault by remember { mutableStateOf<Uri?>(null) }
    var showResetDialog by remember { mutableStateOf(false) }
    var showDailyFocusRangeDialog by remember { mutableStateOf(false) }
    var showTasksPluginOffDialog by remember { mutableStateOf(false) }
    var showDecisionDaysDialog by remember { mutableStateOf(false) }
    var showQuestionTimeDialog by remember { mutableStateOf(false) }
    var showQuestionCountDialog by remember { mutableStateOf(false) }
    var showPostponeDialog by remember { mutableStateOf(false) }
    var showFocusTimerDialog by remember { mutableStateOf(false) }
    var showReviewTimeDialog by remember { mutableStateOf(false) }
    var showEveningTimeDialog by remember { mutableStateOf(false) }
    var showReviewDayDialog by remember { mutableStateOf(false) }
    var showSomedayDialog by remember { mutableStateOf(false) }
    var showUntimedTimeDialog by remember { mutableStateOf(false) }
    var showReminderTimeDialog by remember { mutableStateOf(false) }
    var showReminderRepeatDialog by remember { mutableStateOf(false) }
    var showFolderWatchDialog by remember { mutableStateOf(false) }
    var showIndexDialog by remember { mutableStateOf(false) }
    var showDeletedNoteDialog by remember { mutableStateOf(false) }
    var showUnblockedDialog by remember { mutableStateOf(false) }
    var showTaskIdDialog by remember { mutableStateOf(false) }
    var showConflictModeDialog by remember { mutableStateOf(false) }
    var showMergedConflictsDialog by remember { mutableStateOf(false) }
    var showUndoHistory by remember { mutableStateOf(false) }
    var showReminderProfilesDialog by remember { mutableStateOf(false) }
    var showKeywordEditor by remember { mutableStateOf(false) }
    var showSubtaskTemplates by remember { mutableStateOf(false) }
    var showTagDisplayDialog by remember { mutableStateOf(false) }
    var showFilterBarDialog by remember { mutableStateOf(false) }
    var hasAllFilesAccess by remember { mutableStateOf(FolderWatchScheduler.hasAllFilesAccess()) }
    LifecycleResumeEffect(settings.folderWatchMode) {
        // Coming back from the "All files access" screen: start or stop instant watching.
        hasAllFilesAccess = FolderWatchScheduler.hasAllFilesAccess()
        FolderWatchScheduler.apply(context, settings.folderWatchMode)
        onPauseOrDispose { }
    }
    var showMarkersSheet by remember { mutableStateOf(false) }

    fun weekdayLabel(day: DayOfWeek) = day.getDisplayName(TextStyle.FULL_STANDALONE, resources.configuration.locales[0])
    fun timeLabel(hour: Int, minute: Int) = LocalTime.of(hour, minute).format(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT))

    if (showThemeDialog) {
        SingleChoiceDialog(
            title = stringResource(R.string.settings_theme_mode),
            options = listOf(
                ChoiceOption(ThemeMode.SYSTEM, stringResource(R.string.settings_theme_system)),
                ChoiceOption(ThemeMode.LIGHT, stringResource(R.string.settings_theme_light)),
                ChoiceOption(ThemeMode.DARK, stringResource(R.string.settings_theme_dark)),
            ),
            selected = settings.themeMode,
            onSelected = { appSettingsRepository.setThemeMode(it) },
            onDismiss = { showThemeDialog = false },
        )
    }

    if (showStartTabDialog) {
        SingleChoiceDialog(
            title = stringResource(R.string.settings_start_tab),
            options = buildList {
                add(ChoiceOption(StartTab.LISTS, stringResource(R.string.home_tab_lists)))
                add(ChoiceOption(StartTab.CALENDAR, stringResource(R.string.home_tab_calendar)))
                if (settings.showDailyFocus) add(ChoiceOption(StartTab.FOCUS, stringResource(R.string.home_daily_focus_title)))
            },
            selected = settings.startTab,
            onSelected = { appSettingsRepository.setStartTab(it) },
            onDismiss = { showStartTabDialog = false },
        )
    }

    if (showHomeLayoutDialog) {
        SingleChoiceDialog(
            title = stringResource(R.string.settings_home_layout),
            options = listOf(
                ChoiceOption(HomeLayout.TASKS, stringResource(R.string.settings_home_layout_tasks)),
                ChoiceOption(HomeLayout.TILES, stringResource(R.string.settings_home_layout_tiles)),
            ),
            selected = settings.homeLayout,
            onSelected = { appSettingsRepository.setHomeLayout(it) },
            onDismiss = { showHomeLayoutDialog = false },
        )
    }

    if (showHomeCountDialog) {
        SingleChoiceDialog(
            title = stringResource(R.string.settings_home_tasks_per_list),
            options = listOf(3, 5, 10, 20).map { ChoiceOption(it, it.toString()) },
            selected = settings.homeTasksPerList,
            onSelected = { appSettingsRepository.setHomeTasksPerList(it) },
            onDismiss = { showHomeCountDialog = false },
        )
    }

    if (showSortDialog) {
        SingleChoiceDialog(
            title = stringResource(R.string.settings_category_sort),
            options = listOf(
                ChoiceOption(CategorySort.A_Z, stringResource(R.string.settings_sort_az)),
                ChoiceOption(CategorySort.MOST_REMAINING, stringResource(R.string.settings_sort_remaining)),
            ),
            selected = settings.categorySort,
            onSelected = { appSettingsRepository.setCategorySort(it) },
            onDismiss = { showSortDialog = false },
        )
    }

    if (showGroupingDialog) {
        SingleChoiceDialog(
            title = stringResource(R.string.settings_todo_grouping),
            options = listOf(
                ChoiceOption(TodoGrouping.GROUPED, stringResource(R.string.settings_grouping_grouped)),
                ChoiceOption(TodoGrouping.FILE_ORDER, stringResource(R.string.settings_grouping_file_order)),
            ),
            selected = settings.todoGrouping,
            onSelected = { appSettingsRepository.setTodoGrouping(it) },
            onDismiss = { showGroupingDialog = false },
        )
    }

    if (showTodoSortDialog) {
        SingleChoiceDialog(
            title = stringResource(R.string.settings_todo_sort),
            options = listOf(
                ChoiceOption(TodoSort.FILE_ORDER, stringResource(R.string.settings_todo_sort_file_order)),
                ChoiceOption(TodoSort.PRIORITY_HIGH_TO_LOW, stringResource(R.string.settings_todo_sort_priority_desc)),
                ChoiceOption(
                    TodoSort.CREATED_DATE_NEWEST_FIRST,
                    stringResource(R.string.settings_todo_sort_created_newest)
                ),
                ChoiceOption(
                    TodoSort.DUE_DATE_EARLIEST_FIRST,
                    stringResource(R.string.settings_todo_sort_due_earliest)
                ),
                ChoiceOption(
                    TodoSort.REMINDER_EARLIEST_FIRST,
                    stringResource(R.string.settings_todo_sort_reminder_earliest)
                ),
                ChoiceOption(TodoSort.TITLE_A_Z, stringResource(R.string.settings_todo_sort_title)),
            ),
            selected = settings.todoSort,
            onSelected = { appSettingsRepository.setTodoSort(it) },
            onDismiss = { showTodoSortDialog = false },
        )
    }

    if (showReminderRepeatDialog) {
        SingleChoiceDialog(
            title = stringResource(R.string.settings_reminder_repeat),
            options = ReminderRepeat.entries.map { ChoiceOption(it, reminderRepeatLabel(it)) },
            selected = settings.reminderRepeat,
            onSelected = { appSettingsRepository.setReminderRepeat(it) },
            onDismiss = { showReminderRepeatDialog = false },
        )
    }

    if (showFolderWatchDialog) {
        SingleChoiceDialog(
            title = stringResource(R.string.settings_folder_watch),
            options = FolderWatchMode.entries.map { ChoiceOption(it, folderWatchLabel(it)) },
            selected = settings.folderWatchMode,
            onSelected = { mode ->
                appSettingsRepository.setFolderWatchMode(mode)
                if (mode == FolderWatchMode.INSTANT && !FolderWatchScheduler.hasAllFilesAccess()) {
                    scope.launch {
                        snackbarHostState.showSnackbar(resources.getString(R.string.settings_folder_watch_instant_hint))
                    }
                    val intent = Intent(
                        Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                        Uri.fromParts("package", context.packageName, null),
                    )
                    runCatching { context.startActivity(intent) }
                        .onFailure {
                            runCatching {
                                context.startActivity(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION))
                            }
                        }
                }
            },
            onDismiss = { showFolderWatchDialog = false },
        )
    }

    if (showIndexDialog) {
        IndexDialog(
            deepCheckMode = settings.deepCheckMode,
            onDeepCheckModeChange = { appSettingsRepository.setDeepCheckMode(it) },
            onDismiss = { showIndexDialog = false },
        )
    }

    vaultDetailsTarget?.let { folder ->
        VaultDetailsDialog(
            folder = folder,
            fileRepository = fileRepository,
            vaultCount = 1 + storageState.extraFolders.size,
            hasPermission = if (folder == storageState.folderUri) {
                storageState.hasPersistedPermission
            } else {
                storageState.extraFolders.firstOrNull { it.uri == folder }?.hasPersistedPermission ?: false
            },
            onSetDefault = { viewModel.setDefaultVault(it) },
            onRemove = { viewModel.removeVault(it) },
            onDismiss = {
                vaultDetailsTarget = null
                viewModel.refreshStorageStatus()
            },
        )
    }


    if (showConflictModeDialog) {
        SingleChoiceDialog(
            title = stringResource(R.string.settings_conflicts),
            options = ConflictMode.entries.map { ChoiceOption(it, conflictModeLabel(it)) },
            selected = settings.conflictMode,
            onSelected = { appSettingsRepository.setConflictMode(it) },
            onDismiss = { showConflictModeDialog = false },
        )
    }

    if (showUndoHistory) {
        UndoHistoryDialog(fileRepository = fileRepository, onDismiss = { showUndoHistory = false })
    }

    if (showMergedConflictsDialog) {
        MergedConflictsDialog(fileRepository = fileRepository, onDismiss = { showMergedConflictsDialog = false })
    }

    if (showTaskIdDialog) {
        SingleChoiceDialog(
            title = stringResource(R.string.settings_task_ids),
            options = TaskIdMode.entries.map { ChoiceOption(it, taskIdModeLabel(it)) },
            selected = settings.taskIdMode,
            onSelected = { appSettingsRepository.setTaskIdMode(it) },
            onDismiss = { showTaskIdDialog = false },
        )
    }

    if (showDeletedNoteDialog) {
        SingleChoiceDialog(
            title = stringResource(R.string.settings_deleted_note),
            options = DeletedNoteReminders.entries.map { ChoiceOption(it, deletedNoteRemindersLabel(it)) },
            selected = settings.deletedNoteReminders,
            onSelected = { appSettingsRepository.setDeletedNoteReminders(it) },
            onDismiss = { showDeletedNoteDialog = false },
        )
    }

    if (showUnblockedDialog) {
        SingleChoiceDialog(
            title = stringResource(R.string.settings_unblocked),
            options = UnblockedAlerts.entries.map { ChoiceOption(it, unblockedAlertsLabel(it)) },
            selected = settings.unblockedAlerts,
            onSelected = { appSettingsRepository.setUnblockedAlerts(it) },
            onDismiss = { showUnblockedDialog = false },
        )
    }

    if (showReminderProfilesDialog) {
        ReminderProfilesDialog(
            enabled = settings.profileRemindersEnabled,
            onEnabledChange = { appSettingsRepository.setProfileRemindersEnabled(it) },
            fileRepository = fileRepository,
            preferencesManager = preferencesManager,
            onDismiss = { showReminderProfilesDialog = false },
        )
    }

    if (showTagDisplayDialog) {
        TagDisplayDialog(
            fileRepository = fileRepository,
            current = TagDisplaySettings.decode(settings.tagDisplay),
            onChange = { appSettingsRepository.setTagDisplay(it.encode()) },
            onDismiss = { showTagDisplayDialog = false },
        )
    }

    if (showFilterBarDialog) {
        FilterBarDialog(
            fileRepository = fileRepository,
            current = FilterBarSettings.decode(settings.filterBar),
            onChange = { appSettingsRepository.setFilterBar(it.encode()) },
            onDismiss = { showFilterBarDialog = false },
        )
    }

    if (showSubtaskTemplates) {
        SubtaskTemplatesDialog(fileRepository = fileRepository, onDismiss = { showSubtaskTemplates = false })
    }

    if (showKeywordEditor) {
        KeywordEditorDialog(
            fileRepository = fileRepository,
            onDismiss = { showKeywordEditor = false },
        )
    }

    if (showNewTodoFilePositionDialog) {
        SingleChoiceDialog(
            title = stringResource(R.string.settings_new_todo_file_position),
            options = listOf(
                ChoiceOption(NewTodoFilePosition.TOP, stringResource(R.string.settings_new_todo_file_position_top)),
                ChoiceOption(
                    NewTodoFilePosition.BOTTOM,
                    stringResource(R.string.settings_new_todo_file_position_bottom)
                ),
            ),
            selected = settings.newTodoFilePosition,
            onSelected = { appSettingsRepository.setNewTodoFilePosition(it) },
            onDismiss = { showNewTodoFilePositionDialog = false },
        )
    }

    captureTargetVault?.let { folder ->
        CaptureTargetDialog(folder = folder, fileRepository = fileRepository, onDismiss = { captureTargetVault = null })
    }

    if (showTasksPluginOffDialog) {
        AlertDialog(
            onDismissRequest = { showTasksPluginOffDialog = false },
            title = { Text(text = stringResource(R.string.settings_tasks_plugin_off_title)) },
            text = {
                Text(
                    text = stringResource(R.string.settings_tasks_plugin_off_text),
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                )
            },
            confirmButton = {
                TextButton(onClick = { showTasksPluginOffDialog = false }) {
                    Text(text = stringResource(R.string.settings_tasks_plugin_off_keep))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        appSettingsRepository.setEnableTasksPluginSupport(false)
                        showTasksPluginOffDialog = false
                    },
                ) { Text(text = stringResource(R.string.settings_tasks_plugin_off_confirm)) }
            },
        )
    }

    if (showQuestionTimeDialog) {
        ReminderTimeDialog(
            title = stringResource(R.string.question_title),
            hour = settings.dailyQuestionHour,
            minute = settings.dailyQuestionMinute,
            onConfirm = { hour, minute -> appSettingsRepository.setDailyQuestionTime(hour, minute) },
            onDismiss = { showQuestionTimeDialog = false },
        )
    }

    if (showEveningTimeDialog) {
        ReminderTimeDialog(
            title = stringResource(R.string.evening_message_title),
            hour = settings.eveningHour,
            minute = settings.eveningMinute,
            onConfirm = { hour, minute -> appSettingsRepository.setEveningTime(hour, minute) },
            onDismiss = { showEveningTimeDialog = false },
        )
    }

    if (showReviewTimeDialog) {
        ReminderTimeDialog(
            title = stringResource(R.string.week_review_title),
            hour = settings.weekReviewHour,
            minute = settings.weekReviewMinute,
            onConfirm = { hour, minute -> appSettingsRepository.setWeekReviewTime(hour, minute) },
            onDismiss = { showReviewTimeDialog = false },
        )
    }

    if (showReviewDayDialog) {
        SingleChoiceDialog(
            title = stringResource(R.string.settings_week_review_day),
            options = DayOfWeek.entries.map { ChoiceOption(it, weekdayLabel(it)) },
            selected = settings.weekReviewDay,
            onSelected = { appSettingsRepository.setWeekReviewDay(it) },
            onDismiss = { showReviewDayDialog = false },
        )
    }

    if (showQuestionCountDialog) {
        NumberWheelDialog(
            title = stringResource(R.string.settings_question_count),
            text = stringResource(R.string.settings_question_count_text),
            initial = settings.dailyQuestionCount,
            range = 1..DailyQuestion.MAX_COUNT,
            unit = { pluralStringResource(R.plurals.settings_question_count_unit, it) },
            onConfirm = { appSettingsRepository.setDailyQuestionCount(it) },
            onDismiss = { showQuestionCountDialog = false },
        )
    }

    if (showPostponeDialog) {
        NumberWheelDialog(
            title = stringResource(R.string.postpone_title),
            text = stringResource(R.string.settings_postpone_text),
            initial = settings.postponeThreshold,
            range = PostponeCount.THRESHOLDS,
            unit = { pluralStringResource(R.plurals.settings_postpone_unit, it) },
            onConfirm = { appSettingsRepository.setPostponeThreshold(it) },
            onDismiss = { showPostponeDialog = false },
        )
    }

    if (showFocusTimerDialog) {
        NumberWheelDialog(
            title = stringResource(R.string.settings_focus_timer),
            text = stringResource(R.string.settings_focus_timer_text),
            initial = settings.focusTimerMinutes,
            range = FocusTimer.MINUTES,
            unit = { pluralStringResource(R.plurals.settings_focus_timer_unit, it) },
            onConfirm = { appSettingsRepository.setFocusTimerMinutes(it) },
            onDismiss = { showFocusTimerDialog = false },
        )
    }

    if (showDecisionDaysDialog) {
        NumberWheelDialog(
            title = stringResource(R.string.settings_decision_days),
            text = stringResource(R.string.settings_decision_days_text),
            initial = settings.decisionOverdueDays,
            range = 1..DecisionTasks.MAX_OVERDUE_DAYS,
            unit = { pluralStringResource(R.plurals.settings_decision_days_unit, it) },
            onConfirm = { appSettingsRepository.setDecisionOverdueDays(it) },
            onDismiss = { showDecisionDaysDialog = false },
        )
    }

    if (showSomedayDialog) {
        NumberWheelDialog(
            title = stringResource(R.string.decision_someday_dialog_title),
            text = stringResource(R.string.settings_someday_text),
            initial = settings.somedayMonths,
            range = 0..DecisionTasks.MAX_SOMEDAY_MONTHS,
            unit = { monthsUnit(it) },
            firstLabel = stringResource(R.string.decision_never),
            onConfirm = { appSettingsRepository.setSomedayMonths(it) },
            onDismiss = { showSomedayDialog = false },
        )
    }

    if (showDailyFocusRangeDialog) {
        DailyFocusRangeDialog(
            initial = settings.dailyFocusRange,
            onConfirm = { appSettingsRepository.setDailyFocusRange(it) },
            onDismiss = { showDailyFocusRangeDialog = false },
        )
    }


    if (showResetDialog) {
        AlertDialog(
            onDismissRequest = { showResetDialog = false },
            title = { Text(text = stringResource(R.string.settings_reset_folder_title)) },
            text = { Text(text = stringResource(R.string.settings_reset_folder_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showResetDialog = false
                        viewModel.resetFolder()
                    },
                ) {
                    Text(text = stringResource(R.string.settings_reset_folder_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { showResetDialog = false }) {
                    Text(text = stringResource(R.string.action_cancel))
                }
            },
        )
    }

    if (showReminderTimeDialog) {
        ReminderTimeDialog(
            title = stringResource(R.string.settings_reminder_time),
            hour = settings.reminderTimeHour,
            minute = settings.reminderTimeMinute,
            onConfirm = { hour, minute -> appSettingsRepository.setReminderTime(hour, minute) },
            onDismiss = { showReminderTimeDialog = false },
        )
    }

    if (showUntimedTimeDialog) {
        ReminderTimeDialog(
            title = stringResource(R.string.settings_untimed_reminders),
            hour = settings.untimedReminderHour,
            minute = settings.untimedReminderMinute,
            onConfirm = { hour, minute -> appSettingsRepository.setUntimedReminderTime(hour, minute) },
            onDismiss = { showUntimedTimeDialog = false },
        )
    }

    if (showMarkersSheet) {
        TaskMarkersSheet(
            settings = settings,
            appSettingsRepository = appSettingsRepository,
            onDismiss = { showMarkersSheet = false },
        )
    }

    // Main page with the sections; each section opens as its own page, "back" returns to the main page.
    var section by rememberSaveable { mutableStateOf<SettingsSection?>(null) }
    BackHandler(enabled = section != null) { section = section?.parent }

    val listTree = when (section) {
        SettingsSection.REMINDER_EXCEPTIONS -> rememberAlertExceptionsState(ListRuleKind.ALERTS, fileRepository)
        SettingsSection.DECISION_LISTS -> rememberAlertExceptionsState(ListRuleKind.DECISIONS, fileRepository)
        else -> null
    }

    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            LargeTopAppBar(
                title = { Text(text = stringResource(section?.title ?: R.string.settings_title)) },
                navigationIcon = {
                    IconButton(onClick = { if (section != null) section = section?.parent else onBack() }) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.cd_navigate_back),
                        )
                    }
                },
                scrollBehavior = scrollBehavior,
            )
        },
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentAlignment = Alignment.TopCenter,
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 840.dp)
                    .padding(horizontal = 16.dp),
                contentPadding = PaddingValues(top = 4.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                when (section) {
                    null -> {
                        item {
                            SettingsGroup(title = null) {
                                SettingsNavRow(
                                    icon = Icons.Filled.Folder,
                                    title = stringResource(SettingsSection.VAULT.title),
                                    subtitle = stringResource(SettingsSection.VAULT.summary),
                                    onClick = { section = SettingsSection.VAULT },
                                )

                                SettingsDivider()

                                SettingsNavRow(
                                    icon = Icons.Filled.Sync,
                                    title = stringResource(SettingsSection.SYNC.title),
                                    subtitle = stringResource(SettingsSection.SYNC.summary),
                                    onClick = { section = SettingsSection.SYNC },
                                )

                                SettingsDivider()

                                SettingsNavRow(
                                    icon = Icons.Filled.Extension,
                                    title = stringResource(SettingsSection.OBSIDIAN.title),
                                    subtitle = stringResource(SettingsSection.OBSIDIAN.summary),
                                    onClick = { section = SettingsSection.OBSIDIAN },
                                )
                            }
                        }
                        item {
                            SettingsGroup(title = null, modifier = Modifier.padding(top = 12.dp)) {
                                SettingsNavRow(
                                    icon = Icons.Filled.ColorLens,
                                    title = stringResource(SettingsSection.VIEW.title),
                                    subtitle = stringResource(SettingsSection.VIEW.summary),
                                    onClick = { section = SettingsSection.VIEW },
                                )

                                SettingsDivider()

                                SettingsNavRow(
                                    icon = Icons.Filled.Star,
                                    title = stringResource(SettingsSection.FOCUS.title),
                                    subtitle = stringResource(SettingsSection.FOCUS.summary),
                                    onClick = { section = SettingsSection.FOCUS },
                                )

                                if (settings.enableTasksPluginSupport) {
                                    SettingsDivider()

                                    SettingsNavRow(
                                        icon = Icons.Filled.Flag,
                                        title = stringResource(SettingsSection.KEEP_GOING.title),
                                        subtitle = stringResource(SettingsSection.KEEP_GOING.summary),
                                        onClick = { section = SettingsSection.KEEP_GOING },
                                    )
                                }

                                SettingsDivider()

                                SettingsNavRow(
                                    icon = Icons.Filled.Sell,
                                    title = stringResource(SettingsSection.TAGS.title),
                                    subtitle = stringResource(SettingsSection.TAGS.summary),
                                    onClick = { section = SettingsSection.TAGS },
                                )

                                SettingsDivider()

                                SettingsNavRow(
                                    icon = Icons.Filled.People,
                                    title = stringResource(SettingsSection.PEOPLE.title),
                                    subtitle = stringResource(SettingsSection.PEOPLE.summary),
                                    onClick = { section = SettingsSection.PEOPLE },
                                )
                            }
                        }
                        item {
                            SettingsGroup(title = null, modifier = Modifier.padding(top = 12.dp)) {
                                SettingsNavRow(
                                    icon = Icons.Filled.Edit,
                                    title = stringResource(SettingsSection.CAPTURE.title),
                                    subtitle = stringResource(SettingsSection.CAPTURE.summary),
                                    onClick = { section = SettingsSection.CAPTURE },
                                )

                                SettingsDivider()

                                SettingsNavRow(
                                    icon = Icons.Filled.NotificationsActive,
                                    title = stringResource(SettingsSection.REMINDERS.title),
                                    subtitle = stringResource(SettingsSection.REMINDERS.summary),
                                    onClick = { section = SettingsSection.REMINDERS },
                                )

                                SettingsDivider()

                                SettingsNavRow(
                                    icon = Icons.Filled.AutoAwesome,
                                    title = stringResource(SettingsSection.AI.title),
                                    subtitle = stringResource(SettingsSection.AI.summary),
                                    onClick = { section = SettingsSection.AI },
                                )
                            }
                        }
                        item {
                            SettingsGroup(title = stringResource(R.string.settings_about)) {
                                SettingsNavRow(
                                    icon = Icons.Filled.AutoAwesome,
                                    title = stringResource(R.string.settings_whats_new),
                                    subtitle = stringResource(R.string.settings_whats_new_subtitle),
                                    onClick = {
                                        showChangelogSheet = true
                                        preferencesManager.saveLastSeenVersionCode(BuildConfig.VERSION_CODE)
                                    },
                                )

                                SettingsDivider()

                                SettingsInfoRow(
                                    icon = Icons.Filled.Info,
                                    title = stringResource(R.string.settings_version),
                                    subtitle = "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})" +
                                        BuildConfig.BUILD_COMMIT.takeIf { it.isNotEmpty() }?.let { " · $it" }.orEmpty(),
                                )

                                SettingsDivider()

                                SettingsInfoRow(
                                    icon = Icons.Filled.Info,
                                    title = stringResource(R.string.settings_android_sdk),
                                    subtitle = Build.VERSION.SDK_INT.toString(),
                                )
                            }
                        }
                    }
                    SettingsSection.VAULT -> {
                        item {
                            SettingsGroup(title = stringResource(R.string.vaults)) {
                                val vaultSettings = VaultSettings.get(context)
                                val vaultVersion by vaultSettings.version.collectAsState()
                                val vaults = remember(storageState, vaultVersion) { vaultSettings.vaults() }
                                vaults.forEach { vault ->
                                    val hasPermission = if (vault.isDefault) {
                                        storageState.hasPersistedPermission
                                    } else {
                                        storageState.extraFolders.firstOrNull { it.uri == vault.uri }?.hasPersistedPermission ?: true
                                    }
                                    VaultRow(
                                        vault = vault,
                                        subtitle = if (hasPermission) {
                                            stringResource(R.string.vault_row_subtitle, vault.folderName, vaultContentSummary(vault.uri))
                                        } else {
                                            stringResource(R.string.settings_status_permission_lost)
                                        },
                                        onClick = { vaultDetailsTarget = vault.uri },
                                    )
                                    SettingsDivider()
                                }

                                SettingsNavRow(
                                    icon = Icons.Filled.CreateNewFolder,
                                    title = stringResource(R.string.vault_add),
                                    subtitle = stringResource(R.string.vault_add_subtitle),
                                    enabled = storageState.folderUri != null,
                                    onClick = { extraFolderLauncher.launch(null) },
                                )
                            }
                        }
                        item {
                            SettingsGroup(title = stringResource(R.string.settings_storage)) {
                                val mdCount = storageState.markdownFileCount
                                val statusText = when {
                                    storageState.folderUri == null -> stringResource(R.string.settings_status_not_set)
                                    storageState.isChecking -> stringResource(R.string.settings_status_checking)
                                    !storageState.hasPersistedPermission -> stringResource(R.string.settings_status_permission_lost)
                                    mdCount == null -> stringResource(R.string.settings_status_unknown)
                                    mdCount == 0 -> stringResource(R.string.settings_status_empty)
                                    else -> pluralStringResource(R.plurals.settings_status_ok, mdCount, mdCount)
                                }

                                SettingsNavRow(
                                    icon = Icons.Filled.Refresh,
                                    title = stringResource(R.string.settings_recheck_access),
                                    subtitle = statusText,
                                    showChevron = false,
                                    onClick = { viewModel.refreshStorageStatus() },
                                )

                                SettingsDivider()

                                SettingsNavRow(
                                    icon = Icons.Filled.RestartAlt,
                                    title = stringResource(R.string.settings_reset_folder),
                                    subtitle = stringResource(R.string.settings_reset_folder_body),
                                    contentColor = MaterialTheme.colorScheme.error,
                                    enabled = storageState.folderUri != null,
                                    showChevron = false,
                                    onClick = { showResetDialog = true },
                                )
                            }
                        }
                    }
                    SettingsSection.SYNC -> {
                        item {
                            SettingsGroup(title = null) {
                                FolderWatchRow(settings.folderWatchMode, hasAllFilesAccess) { showFolderWatchDialog = true }

                                SettingsDivider()

                                SettingsNavRow(
                                    icon = Icons.AutoMirrored.Filled.CallMerge,
                                    title = stringResource(R.string.settings_conflicts),
                                    info = R.array.info_conflicts,
                                    subtitle = conflictModeLabel(settings.conflictMode),
                                    onClick = { showConflictModeDialog = true },
                                )

                                SettingsDivider()

                                SettingsNavRow(
                                    icon = Icons.Filled.Restore,
                                    title = stringResource(R.string.settings_merged_conflicts),
                                    subtitle = stringResource(R.string.settings_merged_conflicts_hint),
                                    onClick = { showMergedConflictsDialog = true },
                                )

                                SettingsDivider()

                                SettingsNavRow(
                                    icon = Icons.AutoMirrored.Filled.Undo,
                                    title = stringResource(R.string.undo_history_title),
                                    subtitle = stringResource(R.string.undo_history_summary),
                                    onClick = { showUndoHistory = true },
                                )

                                SettingsDivider()

                                SettingsNavRow(
                                    icon = Icons.Filled.Storage,
                                    title = stringResource(R.string.settings_index),
                                    info = R.array.info_index,
                                    subtitle = stringResource(R.string.settings_index_deep_check) + ": " +
                                        deepCheckModeLabel(settings.deepCheckMode),
                                    onClick = { showIndexDialog = true },
                                )
                            }
                        }
                    }
                    SettingsSection.OBSIDIAN -> {
                        item {
                            SettingsGroup(title = null) {
                                SettingsSwitchRow(
                                    icon = Icons.Filled.Extension,
                                    title = stringResource(R.string.settings_enable_tasks_plugin_support),
                                    info = R.array.info_tasks_plugin,
                                    subtitle = stringResource(R.string.settings_enable_tasks_plugin_support_subtitle),
                                    checked = settings.enableTasksPluginSupport,
                                    onCheckedChange = { enabled ->
                                        if (!enabled) {
                                            // Much depends on it, so say what goes first.
                                            showTasksPluginOffDialog = true
                                            return@SettingsSwitchRow
                                        }
                                        appSettingsRepository.setEnableTasksPluginSupport(true)
                                        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return@SettingsSwitchRow

                                        val granted = ContextCompat.checkSelfPermission(
                                            context,
                                            Manifest.permission.POST_NOTIFICATIONS,
                                        ) == PackageManager.PERMISSION_GRANTED
                                        if (!granted) {
                                            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                        }
                                    },
                                )

                                AnimatedVisibility(
                                    visible = settings.enableTasksPluginSupport,
                                    enter = fadeIn(tween(180)) + expandVertically(tween(220)),
                                    exit = fadeOut(tween(140)) + shrinkVertically(tween(200)),
                                ) {
                                    Column {
                                        SettingsDivider()
                                        SettingsSwitchRow(
                                            icon = Icons.Filled.EmojiEmotions,
                                            title = stringResource(R.string.settings_tasks_plugin_ui_emojis),
                                            subtitle = stringResource(R.string.settings_tasks_plugin_ui_emojis_subtitle),
                                            checked = settings.tasksPluginUseEmojisInUi,
                                            onCheckedChange = { appSettingsRepository.setTasksPluginUseEmojisInUi(it) },
                                        )

                                        SettingsDivider()

                                        SettingsNavRow(
                                            icon = Icons.Filled.Edit,
                                            title = stringResource(R.string.settings_markers_title),
                                            subtitle = stringResource(R.string.settings_markers_subtitle),
                                            onClick = { showMarkersSheet = true },
                                        )
                                    }
                                }

                                SettingsDivider()

                                SettingsNavRow(
                                    icon = Icons.Filled.Fingerprint,
                                    title = stringResource(R.string.settings_task_ids),
                                    info = R.array.info_task_ids,
                                    subtitle = taskIdModeLabel(settings.taskIdMode),
                                    onClick = { showTaskIdDialog = true },
                                )
                            }
                        }
                    }
                    SettingsSection.VIEW -> {
                        item {
                            SettingsGroup(title = stringResource(R.string.settings_appearance)) {
                                SettingsNavRow(
                                    icon = Icons.Filled.ColorLens,
                                    title = stringResource(R.string.settings_theme_mode),
                                    subtitle = themeModeLabel(settings.themeMode),
                                    onClick = { showThemeDialog = true },
                                )

                                SettingsDivider()

                                val dynamicEnabled = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
                                SettingsSwitchRow(
                                    icon = Icons.Filled.ViewDay,
                                    title = stringResource(R.string.settings_dynamic_color),
                                    subtitle = if (dynamicEnabled) {
                                        stringResource(R.string.settings_dynamic_color_subtitle)
                                    } else {
                                        stringResource(R.string.settings_dynamic_color_unavailable)
                                    },
                                    checked = settings.dynamicColorEnabled,
                                    enabled = dynamicEnabled,
                                    onCheckedChange = { appSettingsRepository.setDynamicColorEnabled(it) },
                                )
                            }
                        }
                        item {
                            SettingsGroup(title = stringResource(R.string.settings_section_home)) {
                                SettingsNavRow(
                                    icon = Icons.Filled.Home,
                                    title = stringResource(R.string.settings_start_tab),
                                    subtitle = stringResource(
                                        when (settings.startTab) {
                                            StartTab.FOCUS -> if (settings.showDailyFocus) R.string.home_daily_focus_title else R.string.home_tab_lists
                                            StartTab.CALENDAR -> R.string.home_tab_calendar
                                            StartTab.LISTS -> R.string.home_tab_lists
                                        },
                                    ),
                                    onClick = { showStartTabDialog = true },
                                )

                                SettingsDivider()

                                SettingsNavRow(
                                    icon = Icons.Filled.Dashboard,
                                    title = stringResource(R.string.settings_home_layout),
                                    subtitle = stringResource(
                                        if (settings.homeLayout == HomeLayout.TASKS) R.string.settings_home_layout_tasks
                                        else R.string.settings_home_layout_tiles,
                                    ),
                                    onClick = { showHomeLayoutDialog = true },
                                )

                                if (settings.homeLayout == HomeLayout.TASKS) {
                                    SettingsDivider()
                                    SettingsNavRow(
                                        icon = Icons.Filled.FormatListNumbered,
                                        title = stringResource(R.string.settings_home_tasks_per_list),
                                        subtitle = settings.homeTasksPerList.toString(),
                                        onClick = { showHomeCountDialog = true },
                                    )
                                }

                                SettingsDivider()

                                SettingsNavRow(
                                    icon = Icons.AutoMirrored.Filled.Sort,
                                    title = stringResource(R.string.settings_category_sort),
                                    subtitle = categorySortLabel(settings.categorySort),
                                    onClick = { showSortDialog = true },
                                )

                                SettingsDivider()

                                SettingsSwitchRow(
                                    icon = Icons.Filled.FilterListOff,
                                    title = stringResource(R.string.settings_hide_empty_notes),
                                    subtitle = stringResource(R.string.settings_hide_empty_notes_subtitle),
                                    checked = settings.hideEmptyNotes,
                                    onCheckedChange = { appSettingsRepository.setHideEmptyNotes(it) },
                                )
                            }
                        }
                        item {
                            SettingsGroup(title = stringResource(R.string.settings_section_tasks)) {
                                SettingsNavRow(
                                    icon = Icons.AutoMirrored.Filled.Sort,
                                    title = stringResource(R.string.settings_todo_sort),
                                    subtitle = todoSortLabel(settings.todoSort, settings.todoSortGroup),
                                    onClick = { showTodoSortDialog = true },
                                )

                                SettingsDivider()

                                SettingsNavRow(
                                    icon = Icons.AutoMirrored.Filled.Sort,
                                    title = stringResource(R.string.settings_todo_grouping),
                                    subtitle = todoGroupingLabel(settings.todoGrouping),
                                    onClick = { showGroupingDialog = true },
                                )
                            }
                        }
                    }
                    SettingsSection.FOCUS -> {
                        item {
                            SettingsGroup(title = stringResource(R.string.home_daily_focus_title)) {
                                SettingsSwitchRow(
                                    icon = Icons.Filled.Star,
                                    title = stringResource(R.string.settings_show_daily_focus),
                                    subtitle = stringResource(R.string.settings_show_daily_focus_subtitle),
                                    checked = settings.showDailyFocus,
                                    onCheckedChange = { appSettingsRepository.setShowDailyFocus(it) },
                                )

                                AnimatedVisibility(
                                    visible = settings.showDailyFocus,
                                    enter = fadeIn(tween(180)) + expandVertically(tween(220)),
                                    exit = fadeOut(tween(140)) + shrinkVertically(tween(200)),
                                ) {
                                    Column {
                                        SettingsDivider()
                                        SettingsNavRow(
                                            icon = Icons.Filled.Today,
                                            title = stringResource(R.string.settings_daily_focus_mode),
                                            subtitle = dailyFocusRangeLabel(LocalResources.current, settings.dailyFocusRange),
                                            onClick = { showDailyFocusRangeDialog = true },
                                        )
                                    }
                                }
                            }
                        }
                        if (settings.enableTasksPluginSupport) {
                            item {
                                SettingsGroup(title = stringResource(R.string.home_tab_decide)) {
                                    SettingsSwitchRow(
                                        icon = Icons.Filled.QuestionMark,
                                        title = stringResource(R.string.settings_show_decisions),
                                        info = R.array.info_decisions,
                                        subtitle = stringResource(R.string.settings_show_decisions_subtitle),
                                        checked = settings.showDecisions,
                                        onCheckedChange = { appSettingsRepository.setShowDecisions(it) },
                                    )

                                    if (settings.showDecisions) {
                                        SettingsDivider()
                                        SettingsNavRow(
                                            icon = Icons.Filled.EventBusy,
                                            title = stringResource(R.string.settings_decision_days),
                                            subtitle = pluralStringResource(
                                                R.plurals.settings_decision_days_value,
                                                settings.decisionOverdueDays,
                                                settings.decisionOverdueDays,
                                            ),
                                            onClick = { showDecisionDaysDialog = true },
                                        )

                                        SettingsDivider()

                                        SettingsNavRow(
                                            icon = Icons.Filled.Schedule,
                                            title = stringResource(R.string.decision_someday_dialog_title),
                                            subtitle = somedayLabel(settings.somedayMonths),
                                            onClick = { showSomedayDialog = true },
                                        )

                                        SettingsDivider()

                                        val listsOff = alertExceptionCount(ListRuleKind.DECISIONS)
                                        SettingsNavRow(
                                            icon = Icons.Filled.FormatListNumbered,
                                            title = stringResource(R.string.settings_decision_lists),
                                            subtitle = if (listsOff == 0) {
                                                stringResource(R.string.settings_decision_lists_all)
                                            } else {
                                                pluralStringResource(R.plurals.alert_exceptions_count, listsOff, listsOff)
                                            },
                                            onClick = { section = SettingsSection.DECISION_LISTS },
                                        )
                                    }
                                }
                            }
                        }
                    }
                    SettingsSection.KEEP_GOING -> {
                        item {
                            SettingsGroup(title = null) {
                                SettingsSwitchRow(
                                    icon = Icons.Filled.NotificationsActive,
                                    title = stringResource(R.string.settings_evening_message),
                                    info = R.array.info_evening_message,
                                    subtitle = if (settings.eveningMessage) {
                                        stringResource(R.string.settings_evening_message_on, timeLabel(settings.eveningHour, settings.eveningMinute))
                                    } else {
                                        stringResource(R.string.settings_evening_message_off)
                                    },
                                    checked = settings.eveningMessage,
                                    onCheckedChange = { appSettingsRepository.setEveningMessage(it) },
                                    onClick = if (settings.eveningMessage) ({ showEveningTimeDialog = true }) else null,
                                )
                            }
                        }
                        item {
                            SettingsGroup(title = null, modifier = Modifier.padding(top = 12.dp)) {
                                SettingsSwitchRow(
                                    icon = Icons.Filled.QuestionMark,
                                    title = stringResource(R.string.question_title),
                                    info = R.array.info_daily_question,
                                    subtitle = if (settings.eveningMessage) stringResource(R.string.settings_in_evening_message) else {
                                        stringResource(
                                            R.string.settings_question_subtitle,
                                            timeLabel(settings.dailyQuestionHour, settings.dailyQuestionMinute),
                                        )
                                    },
                                    checked = settings.dailyQuestionEnabled,
                                    onCheckedChange = { appSettingsRepository.setDailyQuestionEnabled(it) },
                                    onClick = if (settings.eveningMessage) null else ({ showQuestionTimeDialog = true }),
                                )

                                if (settings.dailyQuestionEnabled) {
                                    SettingsDivider()

                                    SettingsNavRow(
                                        icon = Icons.Filled.FormatListNumbered,
                                        title = stringResource(R.string.settings_question_count),
                                        subtitle = pluralStringResource(
                                            R.plurals.settings_question_count_value,
                                            settings.dailyQuestionCount,
                                            settings.dailyQuestionCount,
                                        ),
                                        onClick = { showQuestionCountDialog = true },
                                    )
                                }
                            }
                        }
                        item {
                            SettingsGroup(title = null, modifier = Modifier.padding(top = 12.dp)) {
                                SettingsSwitchRow(
                                    icon = Icons.Filled.History,
                                    title = stringResource(R.string.week_review_title),
                                    info = R.array.info_week_review,
                                    subtitle = if (settings.eveningMessage) stringResource(R.string.settings_in_evening_message) else {
                                        stringResource(
                                            R.string.settings_week_review_subtitle,
                                            weekdayLabel(settings.weekReviewDay),
                                            timeLabel(settings.weekReviewHour, settings.weekReviewMinute),
                                        )
                                    },
                                    checked = settings.weekReviewEnabled,
                                    onCheckedChange = { appSettingsRepository.setWeekReviewEnabled(it) },
                                    onClick = if (settings.eveningMessage) null else ({ showReviewTimeDialog = true }),
                                )

                                if (settings.weekReviewEnabled) {
                                    SettingsDivider()

                                    SettingsNavRow(
                                        icon = Icons.Filled.Today,
                                        title = stringResource(R.string.settings_week_review_day),
                                        subtitle = weekdayLabel(settings.weekReviewDay),
                                        onClick = { showReviewDayDialog = true },
                                    )
                                }
                            }
                        }
                        item {
                            SettingsGroup(title = null, modifier = Modifier.padding(top = 12.dp)) {
                                SettingsSwitchRow(
                                    icon = Icons.Filled.EventBusy,
                                    title = stringResource(R.string.postpone_title),
                                    info = R.array.info_postpone,
                                    subtitle = pluralStringResource(
                                        R.plurals.settings_postpone_subtitle,
                                        settings.postponeThreshold,
                                        settings.postponeThreshold,
                                    ),
                                    checked = settings.postponeQuestionEnabled,
                                    onCheckedChange = { appSettingsRepository.setPostponeQuestionEnabled(it) },
                                    onClick = { showPostponeDialog = true },
                                )

                                if (settings.postponeQuestionEnabled) {
                                    SettingsDivider()

                                    SettingsNavRow(
                                        icon = Icons.Filled.Timer,
                                        title = stringResource(R.string.settings_focus_timer),
                                        info = R.array.info_focus_timer,
                                        subtitle = pluralStringResource(
                                            R.plurals.settings_focus_timer_value,
                                            settings.focusTimerMinutes,
                                            settings.focusTimerMinutes,
                                        ),
                                        onClick = { showFocusTimerDialog = true },
                                    )
                                }
                            }
                        }
                        item {
                            SettingsGroup(title = null, modifier = Modifier.padding(top = 12.dp)) {
                                SettingsSwitchRow(
                                    icon = Icons.Filled.EventAvailable,
                                    title = stringResource(R.string.settings_last_done),
                                    info = R.array.info_last_done,
                                    subtitle = stringResource(R.string.settings_last_done_subtitle),
                                    checked = settings.lastDoneShown,
                                    onCheckedChange = { appSettingsRepository.setLastDoneShown(it) },
                                )

                                SettingsDivider()

                                SettingsSwitchRow(
                                    icon = Icons.Filled.Repeat,
                                    title = stringResource(R.string.settings_suggest_interval),
                                    info = R.array.info_suggest_interval,
                                    subtitle = stringResource(R.string.settings_suggest_interval_subtitle),
                                    checked = settings.suggestInterval,
                                    onCheckedChange = { appSettingsRepository.setSuggestInterval(it) },
                                )
                            }
                        }
                    }
                    SettingsSection.TAGS -> {
                        item {
                            SettingsGroup(title = null) {
                                SettingsNavRow(
                                    icon = Icons.Filled.Sell,
                                    title = stringResource(R.string.settings_keyword_editor),
                                    subtitle = stringResource(R.string.settings_keyword_editor_subtitle),
                                    onClick = { showKeywordEditor = true },
                                )

                                SettingsDivider()

                                SettingsNavRow(
                                    icon = Icons.AutoMirrored.Filled.Label,
                                    title = stringResource(R.string.settings_tag_display),
                                    subtitle = stringResource(R.string.settings_tag_display_subtitle),
                                    onClick = { showTagDisplayDialog = true },
                                )

                                SettingsDivider()

                                SettingsNavRow(
                                    icon = Icons.Filled.FilterList,
                                    title = stringResource(R.string.settings_filter_bar),
                                    subtitle = stringResource(R.string.settings_filter_bar_subtitle),
                                    onClick = { showFilterBarDialog = true },
                                )
                            }
                        }
                    }
                    SettingsSection.PEOPLE -> {
                        item {
                            PeopleSection(
                                fileRepository = fileRepository,
                                preferencesManager = preferencesManager,
                                onEditPeople = { showKeywordEditor = true },
                                editorOpen = showKeywordEditor,
                            )
                        }
                    }
                    SettingsSection.CAPTURE -> {
                        item {
                            SettingsGroup(title = stringResource(R.string.capture_target_title), info = R.array.info_capture_target) {
                                rememberVaults().forEachIndexed { index, vault ->
                                    if (index > 0) SettingsDivider()
                                    VaultRow(
                                        vault = vault,
                                        subtitle = captureTargetSummary(vault.uri),
                                        onClick = { captureTargetVault = vault.uri },
                                    )
                                }
                            }
                        }
                        item {
                            SettingsGroup(title = null, modifier = Modifier.padding(top = 12.dp)) {
                                SettingsNavRow(
                                    icon = Icons.Filled.VerticalAlignTop,
                                    title = stringResource(R.string.settings_new_todo_file_position),
                                    subtitle = newTodoFilePositionLabel(settings.newTodoFilePosition),
                                    onClick = { showNewTodoFilePositionDialog = true },
                                )
                            }
                        }
                        item {
                            SettingsGroup(title = null, modifier = Modifier.padding(top = 12.dp)) {
                                SettingsSwitchRow(
                                    icon = Icons.Filled.AutoAwesome,
                                    title = stringResource(R.string.settings_tag_recognition),
                                    subtitle = stringResource(R.string.settings_tag_recognition_subtitle),
                                    checked = settings.tagRecognition,
                                    onCheckedChange = { appSettingsRepository.setTagRecognition(it) },
                                )

                                SettingsDivider()

                                SettingsSwitchRow(
                                    icon = Icons.Filled.ContentCut,
                                    title = stringResource(R.string.settings_tag_recognition_remove),
                                    subtitle = stringResource(R.string.settings_tag_recognition_remove_subtitle),
                                    checked = settings.tagRecognitionRemoveWords,
                                    onCheckedChange = { appSettingsRepository.setTagRecognitionRemoveWords(it) },
                                    enabled = settings.tagRecognition,
                                )
                            }
                        }
                        item {
                            SettingsGroup(title = null, modifier = Modifier.padding(top = 12.dp)) {
                                SettingsSwitchRow(
                                    icon = Icons.Filled.AccountTree,
                                    title = stringResource(R.string.settings_enable_subtasks),
                                    subtitle = stringResource(R.string.settings_enable_subtasks_subtitle),
                                    checked = settings.enableSubtasks,
                                    onCheckedChange = { appSettingsRepository.setEnableSubtasks(it) },
                                )

                                SettingsDivider()

                                SettingsNavRow(
                                    icon = Icons.AutoMirrored.Filled.CallSplit,
                                    title = stringResource(R.string.subtask_templates_title),
                                    subtitle = stringResource(R.string.subtask_templates_subtitle),
                                    onClick = { showSubtaskTemplates = true },
                                )
                            }
                        }
                    }
                    SettingsSection.REMINDERS -> {
                        item {
                            SettingsGroup(title = stringResource(R.string.settings_alerts_about)) {
                                SettingsSwitchRow(
                                    icon = Icons.Filled.FiberNew,
                                    title = stringResource(R.string.settings_new_task_alerts),
                                    info = R.array.info_new_tasks,
                                    subtitle = stringResource(R.string.settings_new_task_alerts_subtitle),
                                    checked = settings.newTaskAlertsEnabled,
                                    onCheckedChange = { appSettingsRepository.setNewTaskAlertsEnabled(it) },
                                )

                                SettingsDivider()

                                SettingsSwitchRow(
                                    icon = Icons.Filled.NotificationsActive,
                                    title = stringResource(R.string.settings_timed_reminders),
                                    subtitle = stringResource(R.string.settings_timed_reminders_subtitle),
                                    checked = settings.timedRemindersEnabled,
                                    onCheckedChange = { appSettingsRepository.setTimedRemindersEnabled(it) },
                                )

                                if (settings.enableTasksPluginSupport) {
                                    SettingsDivider()
                                    SettingsSwitchRow(
                                        icon = Icons.Filled.Today,
                                        title = stringResource(R.string.settings_untimed_reminders),
                                        info = R.array.info_untimed,
                                        subtitle = stringResource(
                                            R.string.settings_untimed_reminders_subtitle,
                                            timeLabel(settings.untimedReminderHour, settings.untimedReminderMinute),
                                        ),
                                        checked = settings.untimedRemindersEnabled && settings.timedRemindersEnabled,
                                        enabled = settings.timedRemindersEnabled,
                                        onCheckedChange = { appSettingsRepository.setUntimedRemindersEnabled(it) },
                                        onClick = { showUntimedTimeDialog = true },
                                    )

                                    SettingsDivider()

                                    SettingsSwitchRow(
                                        icon = Icons.Filled.Schedule,
                                        title = stringResource(R.string.settings_daily_overview),
                                        info = R.array.info_daily_overview,
                                        subtitle = if (settings.eveningMessage) stringResource(R.string.settings_in_evening_message) else {
                                            stringResource(
                                                R.string.settings_daily_overview_subtitle,
                                                timeLabel(settings.reminderTimeHour, settings.reminderTimeMinute),
                                            )
                                        },
                                        checked = settings.dailyOverviewEnabled,
                                        onCheckedChange = {
                                            appSettingsRepository.setDailyOverviewEnabled(it)
                                            if (!it) DueReminderNotifier.cancel(context)
                                        },
                                        onClick = if (settings.eveningMessage) null else ({ showReminderTimeDialog = true }),
                                    )
                                }
                            }
                        }
                        item {
                            val reminderIssues = rememberReminderIssues()
                            var showReminderHealth by remember { mutableStateOf(false) }
                            if (showReminderHealth) ReminderHealthDialog(issues = reminderIssues, onDismiss = { showReminderHealth = false })
                            val exceptions = alertExceptionCount(ListRuleKind.ALERTS)
                            SettingsGroup(title = null, modifier = Modifier.padding(top = 12.dp)) {
                                SettingsNavRow(
                                    icon = Icons.Filled.NotificationsOff,
                                    title = stringResource(R.string.settings_alert_exceptions),
                                    subtitle = if (exceptions == 0) {
                                        stringResource(R.string.settings_alert_exceptions_none)
                                    } else {
                                        pluralStringResource(R.plurals.alert_exceptions_count, exceptions, exceptions)
                                    },
                                    onClick = { section = SettingsSection.REMINDER_EXCEPTIONS },
                                )

                                SettingsDivider()

                                SettingsNavRow(
                                    icon = Icons.Filled.CheckCircle,
                                    title = stringResource(R.string.reminder_health_title),
                                    subtitle = stringResource(
                                        if (reminderIssues.isEmpty()) R.string.reminder_health_ok else R.string.reminder_health_problem,
                                    ),
                                    contentColor = if (reminderIssues.isEmpty()) null else MaterialTheme.colorScheme.error,
                                    onClick = { showReminderHealth = true },
                                )

                                SettingsDivider()

                                SettingsNavRow(
                                    icon = Icons.Filled.Tune,
                                    title = stringResource(SettingsSection.REMINDER_ADVANCED.title),
                                    subtitle = stringResource(SettingsSection.REMINDER_ADVANCED.summary),
                                    onClick = { section = SettingsSection.REMINDER_ADVANCED },
                                )
                            }
                        }
                    }
                    SettingsSection.REMINDER_EXCEPTIONS, SettingsSection.DECISION_LISTS -> listTree?.let { alertExceptionItems(it) }
                    SettingsSection.REMINDER_ADVANCED -> {
                        item {
                            SettingsGroup(title = null) {
                                SettingsNavRow(
                                    icon = Icons.Filled.Schedule,
                                    title = stringResource(R.string.settings_reminder_repeat),
                                    info = R.array.info_repeat,
                                    subtitle = stringResource(
                                        R.string.settings_reminder_repeat_subtitle,
                                        reminderRepeatLabel(settings.reminderRepeat),
                                    ),
                                    onClick = { showReminderRepeatDialog = true },
                                )

                                SettingsDivider()

                                SettingsNavRow(
                                    icon = Icons.Filled.NotificationsActive,
                                    title = stringResource(R.string.settings_reminder_profiles),
                                    info = R.array.info_profiles,
                                    subtitle = stringResource(R.string.settings_reminder_people_profiles_subtitle),
                                    onClick = { showReminderProfilesDialog = true },
                                )

                                SettingsDivider()

                                SettingsNavRow(
                                    icon = Icons.Filled.DeleteSweep,
                                    title = stringResource(R.string.settings_deleted_note),
                                    subtitle = deletedNoteRemindersLabel(settings.deletedNoteReminders),
                                    onClick = { showDeletedNoteDialog = true },
                                )

                                SettingsDivider()

                                SettingsNavRow(
                                    icon = Icons.Outlined.LockOpen,
                                    title = stringResource(R.string.settings_unblocked),
                                    subtitle = unblockedAlertsLabel(settings.unblockedAlerts),
                                    onClick = { showUnblockedDialog = true },
                                )
                            }
                        }
                    }
                    SettingsSection.AI -> {
                        item {
                            AiSettingsGroup(settings = settings, appSettingsRepository = appSettingsRepository)
                        }
                    }
                }
            }
        }

        if (showChangelogSheet) {
            ChangelogBottomSheet(
                onDismissRequest = { showChangelogSheet = false },
            )
        }
    }
}

@Composable
internal fun SettingsGroup(
    title: String?,
    modifier: Modifier = Modifier,
    @ArrayRes info: Int? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        if (title != null) {
            TodosianSectionHeader(text = title, info = info)
        }
        Card(
            shape = MaterialTheme.shapes.extraLarge,
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(content = content)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReminderTimeDialog(title: String, hour: Int, minute: Int, onConfirm: (Int, Int) -> Unit, onDismiss: () -> Unit) {
    val state = rememberTimePickerState(
        initialHour = hour,
        initialMinute = minute,
        is24Hour = DateFormat.is24HourFormat(LocalContext.current),
    )
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = title) },
        text = { TimePicker(state = state) },
        confirmButton = {
            TextButton(
                onClick = {
                    onConfirm(state.hour, state.minute)
                    onDismiss()
                },
            ) { Text(text = stringResource(R.string.action_ok)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(text = stringResource(R.string.action_cancel)) }
        },
    )
}

@Composable
private fun FolderWatchRow(mode: FolderWatchMode, hasAllFilesAccess: Boolean, onClick: () -> Unit) {
    SettingsNavRow(
        icon = Icons.Filled.Sync,
        title = stringResource(R.string.settings_folder_watch),
        info = R.array.info_folder_watch,
        subtitle = stringResource(
            R.string.settings_folder_watch_subtitle,
            if (mode == FolderWatchMode.INSTANT && !hasAllFilesAccess) {
                stringResource(R.string.settings_folder_watch_no_access)
            } else {
                folderWatchLabel(mode)
            },
        ),
        onClick = onClick,
    )
}

/** A row with a switch; with [onClick] a tap next to the switch opens more about it. */
@Composable
internal fun SettingsSwitchRow(
    icon: ImageVector,
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    subtitle: String? = null,
    @ArrayRes info: Int? = null,
    enabled: Boolean = true,
    onClick: (() -> Unit)? = null,
) {
    ListItem(
        headlineContent = { SettingTitle(title = title, info = info) },
        supportingContent = if (subtitle != null) {
            { Text(text = subtitle) }
        } else {
            null
        },
        leadingContent = { Icon(imageVector = icon, contentDescription = null) },
        trailingContent = {
            Switch(
                checked = checked,
                onCheckedChange = onCheckedChange,
                enabled = enabled,
            )
        },
        colors = transparentListItemColors(),
        modifier = if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier,
    )
}

@Composable
internal fun SettingsNavRow(
    icon: ImageVector,
    title: String,
    onClick: () -> Unit,
    subtitle: String? = null,
    @ArrayRes info: Int? = null,
    enabled: Boolean = true,
    contentColor: Color? = null,
    showChevron: Boolean = true,
) {
    ListItem(
        headlineContent = { SettingTitle(title = title, info = info, color = contentColor ?: Color.Unspecified) },
        supportingContent = if (subtitle != null) {
            { Text(text = subtitle) }
        } else {
            null
        },
        leadingContent = {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = contentColor ?: MaterialTheme.colorScheme.onSurfaceVariant,
            )
        },
        trailingContent = if (showChevron) {
            {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            null
        },
        colors = transparentListItemColors(),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
    )
}

@Composable
private fun SettingsInfoRow(icon: ImageVector, title: String, subtitle: String) {
    ListItem(
        headlineContent = { Text(text = title) },
        supportingContent = { Text(text = subtitle) },
        leadingContent = { Icon(imageVector = icon, contentDescription = null) },
        colors = transparentListItemColors(),
    )
}

@Composable
internal fun SettingsDivider() {
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
}

@Composable
private fun SettingsTextFieldRow(
    label: String,
    value: String,
    placeholder: String,
    onValueChange: (String) -> Unit,
    supporting: String? = null,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        singleLine = true,
        label = { Text(text = label) },
        placeholder = { Text(text = placeholder) },
        supportingText = if (supporting != null) {
            { Text(text = supporting) }
        } else {
            null
        },
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TaskMarkersSheet(
    settings: AppSettings,
    appSettingsRepository: AppSettingsRepository,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberBottomSheetState(
        initialValue = SheetValue.Hidden,
        enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
    )
    val scope = rememberCoroutineScope()

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.75f)
                .windowInsetsPadding(WindowInsets.ime)
                .verticalScroll(rememberScrollState())
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = stringResource(R.string.settings_markers_title),
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
            Text(
                text = stringResource(R.string.settings_markers_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp),
            )
            Spacer(modifier = Modifier.height(4.dp))

            SettingsTextFieldRow(
                label = stringResource(R.string.settings_marker_created),
                value = settings.createdMarker.orEmpty(),
                placeholder = stringResource(R.string.settings_marker_example_created),
                supporting = stringResource(R.string.settings_marker_default_hint, TaskMarkers.Default.created),
                onValueChange = { appSettingsRepository.setCreatedMarker(it) },
            )
            SettingsTextFieldRow(
                label = stringResource(R.string.settings_marker_start),
                value = settings.startMarker.orEmpty(),
                placeholder = stringResource(R.string.settings_marker_example_start),
                supporting = stringResource(R.string.settings_marker_default_hint, TaskMarkers.Default.start),
                onValueChange = { appSettingsRepository.setStartMarker(it) },
            )
            SettingsTextFieldRow(
                label = stringResource(R.string.settings_marker_scheduled),
                value = settings.scheduledMarker.orEmpty(),
                placeholder = stringResource(R.string.settings_marker_example_scheduled),
                supporting = stringResource(R.string.settings_marker_default_hint, TaskMarkers.Default.scheduled),
                onValueChange = { appSettingsRepository.setScheduledMarker(it) },
            )
            SettingsTextFieldRow(
                label = stringResource(R.string.settings_marker_due),
                value = settings.dueMarker.orEmpty(),
                placeholder = stringResource(R.string.settings_marker_example_due),
                supporting = stringResource(R.string.settings_marker_default_hint, TaskMarkers.Default.due),
                onValueChange = { appSettingsRepository.setDueMarker(it) },
            )
            SettingsTextFieldRow(
                label = stringResource(R.string.settings_marker_done),
                value = settings.doneMarker.orEmpty(),
                placeholder = stringResource(R.string.settings_marker_example_done),
                supporting = stringResource(R.string.settings_marker_default_hint, TaskMarkers.Default.done),
                onValueChange = { appSettingsRepository.setDoneMarker(it) },
            )
            SettingsTextFieldRow(
                label = stringResource(R.string.settings_marker_recurrence),
                value = settings.recurrenceMarker.orEmpty(),
                placeholder = stringResource(R.string.settings_marker_example_recurrence),
                supporting = stringResource(R.string.settings_marker_default_hint, TaskMarkers.Default.recurrence),
                onValueChange = { appSettingsRepository.setRecurrenceMarker(it) },
            )

            Spacer(modifier = Modifier.height(8.dp))
            Button(
                onClick = {
                    scope.launch {
                        sheetState.hide()
                        onDismiss()
                    }
                },
                modifier = Modifier
                    .align(Alignment.End)
                    .padding(horizontal = 16.dp),
            ) {
                Text(text = stringResource(R.string.action_ok))
            }
        }
    }
}

/** A vault in the settings list: its color, name (with "Default" for the default one) and folder. */
@Composable
private fun VaultRow(vault: Vault, subtitle: String, onClick: () -> Unit) {
    ListItem(
        headlineContent = {
            Text(
                text = if (vault.isDefault) stringResource(R.string.vault_row_default, vault.name) else vault.name,
            )
        },
        supportingContent = { Text(text = subtitle, maxLines = 2, overflow = TextOverflow.Ellipsis) },
        leadingContent = { VaultDot(vault.colorIndex, size = 14.dp, modifier = Modifier.padding(horizontal = 5.dp)) },
        trailingContent = {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        },
        colors = transparentListItemColors(),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick),
    )
}

@Composable
private fun transparentListItemColors(): ListItemColors =
    ListItemDefaults.colors(containerColor = Color.Transparent)

private data class ChoiceOption<T>(
    val value: T,
    val label: String,
)

@Composable
private fun <T> SingleChoiceDialog(
    title: String,
    options: List<ChoiceOption<T>>,
    selected: T,
    onSelected: (T) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = title) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                options.forEach { option ->
                    val isSelected = option.value == selected
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .selectable(
                                selected = isSelected,
                                role = Role.RadioButton,
                                onClick = {
                                    onSelected(option.value)
                                    onDismiss()
                                },
                            )
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(
                            selected = isSelected,
                            onClick = null,
                        )
                        Text(
                            text = option.label,
                            style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier.padding(start = 8.dp),
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(text = stringResource(R.string.action_cancel))
            }
        },
    )
}

@Composable
private fun themeModeLabel(mode: ThemeMode): String {
    return when (mode) {
        ThemeMode.SYSTEM -> stringResource(R.string.settings_theme_system)
        ThemeMode.LIGHT -> stringResource(R.string.settings_theme_light)
        ThemeMode.DARK -> stringResource(R.string.settings_theme_dark)
    }
}

@Composable
private fun categorySortLabel(sort: CategorySort): String {
    return when (sort) {
        CategorySort.A_Z -> stringResource(R.string.settings_sort_az)
        CategorySort.MOST_REMAINING -> stringResource(R.string.settings_sort_remaining)
    }
}

@Composable
private fun todoGroupingLabel(grouping: TodoGrouping): String {
    return when (grouping) {
        TodoGrouping.GROUPED -> stringResource(R.string.settings_grouping_grouped)
        TodoGrouping.FILE_ORDER -> stringResource(R.string.settings_grouping_file_order)
    }
}

@Composable
private fun todoSortLabel(sort: TodoSort, group: String): String {
    return when (sort) {
        TodoSort.FILE_ORDER -> stringResource(R.string.settings_todo_sort_file_order)
        TodoSort.PRIORITY_HIGH_TO_LOW -> stringResource(R.string.settings_todo_sort_priority_desc)
        TodoSort.CREATED_DATE_NEWEST_FIRST -> stringResource(R.string.settings_todo_sort_created_newest)
        TodoSort.DUE_DATE_EARLIEST_FIRST -> stringResource(R.string.settings_todo_sort_due_earliest)
        TodoSort.REMINDER_EARLIEST_FIRST -> stringResource(R.string.settings_todo_sort_reminder_earliest)
        TodoSort.TITLE_A_Z -> stringResource(R.string.settings_todo_sort_title)
        TodoSort.TAG_GROUP -> stringResource(R.string.settings_todo_sort_group, group)
    }
}

@Composable
private fun newTodoFilePositionLabel(position: NewTodoFilePosition): String {
    return when (position) {
        NewTodoFilePosition.TOP -> stringResource(R.string.settings_new_todo_file_position_top)
        NewTodoFilePosition.BOTTOM -> stringResource(R.string.settings_new_todo_file_position_bottom)
    }
}

private class SettingsViewModelFactory(
    private val fileRepository: FileRepository,
) : ViewModelProvider.Factory {
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(SettingsViewModel::class.java)) {
            @Suppress("UNCHECKED_CAST")
            return SettingsViewModel(fileRepository) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class")
    }
}

@Composable
private fun reminderRepeatLabel(repeat: ReminderRepeat): String = when (repeat) {
    ReminderRepeat.OFF -> stringResource(R.string.settings_reminder_repeat_off)
    ReminderRepeat.HOURLY -> stringResource(R.string.settings_reminder_repeat_hourly)
    ReminderRepeat.DAILY -> stringResource(R.string.settings_reminder_repeat_daily)
}

@Composable
private fun folderWatchLabel(mode: FolderWatchMode): String = when (mode) {
    FolderWatchMode.PERIODIC -> stringResource(R.string.settings_folder_watch_periodic)
    FolderWatchMode.INSTANT -> stringResource(R.string.settings_folder_watch_instant)
}

/**
 * Per device: how the tags of each keyword group appear in task rows (symbol badge, text or
 * hidden), and tags that are not in a keyword note.
 */
@Composable
private fun TagDisplayDialog(
    fileRepository: FileRepository,
    current: TagDisplaySettings,
    onChange: (TagDisplaySettings) -> Unit,
    onDismiss: () -> Unit,
) {
    val groups by produceState<List<TagGroup>?>(initialValue = null) {
        value = (listOfNotNull(fileRepository.getFolderUri()) + fileRepository.getExtraFolderUris()).distinct()
            .flatMap { uri -> TagDefinitionParser.parse(fileRepository.readTagNote(uri)).groups }
            .distinctBy { TagDisplaySettings.keyOf(it) }
    }
    var settings by remember { mutableStateOf(current) }
    fun update(next: TagDisplaySettings) {
        settings = next
        onChange(next)
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = stringResource(R.string.settings_tag_display)) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                Text(
                    text = stringResource(R.string.settings_tag_display_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                val loaded = groups
                if (loaded == null) {
                    CircularProgressIndicator(modifier = Modifier.padding(top = 16.dp).size(24.dp))
                }
                loaded.orEmpty().forEach { group ->
                    TagDisplayModeRow(
                        title = "${TagDisplay.iconFor(group)} ${group.name ?: stringResource(R.string.settings_tag_display_ungrouped)}",
                        mode = settings.modeFor(group),
                        onModeChange = { update(settings.withGroup(group, it)) },
                    )
                    val offered = settings.offers(group)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .toggleable(value = offered, role = Role.Switch) { update(settings.withOffered(group, it)) },
                    ) {
                        Text(
                            text = stringResource(R.string.settings_tag_display_offered),
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f),
                        )
                        Switch(checked = offered, onCheckedChange = null)
                    }
                }
                TagDisplayModeRow(
                    title = stringResource(R.string.settings_tag_display_other),
                    mode = settings.otherTags,
                    onModeChange = { update(settings.copy(otherTags = it)) },
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(text = stringResource(R.string.action_ok)) }
        },
    )
}

@Composable
private fun TagDisplayModeRow(title: String, mode: TagDisplayMode, onModeChange: (TagDisplayMode) -> Unit) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleSmall,
        modifier = Modifier.padding(top = 16.dp, bottom = 4.dp),
    )
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(
            TagDisplayMode.CHIP to R.string.settings_tag_display_chip,
            TagDisplayMode.TEXT to R.string.settings_tag_display_text,
            TagDisplayMode.HIDDEN to R.string.settings_tag_display_hidden,
        ).forEach { (option, label) ->
            FilterChip(
                selected = mode == option,
                onClick = { onModeChange(option) },
                label = { Text(text = stringResource(label)) },
            )
        }
    }
}

private data class FolderProfiles(val uri: Uri, val name: String, val profiles: List<String>)

/**
 * Main switch for profile reminders, and the profile per folder. The choice is stored on this
 * device only, so people who share a folder can each pick their own profile.
 */
@Composable
private fun ReminderProfilesDialog(
    enabled: Boolean,
    onEnabledChange: (Boolean) -> Unit,
    fileRepository: FileRepository,
    preferencesManager: PreferencesManager,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val folders by produceState<List<FolderProfiles>?>(initialValue = null) {
        value = (listOfNotNull(fileRepository.getFolderUri()) + fileRepository.getExtraFolderUris()).distinct().map { uri ->
            FolderProfiles(
                uri = uri,
                name = fileRepository.getFolderDisplayName(uri).getOrNull() ?: uri.toString(),
                profiles = fileRepository.getReminderProfileNames(uri),
            )
        }
    }
    var selection by remember { mutableStateOf<Map<Uri, String?>>(emptyMap()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = stringResource(R.string.settings_reminder_profiles)) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(text = stringResource(R.string.settings_reminder_profiles_enabled))
                        Text(
                            text = stringResource(R.string.settings_reminder_profiles_enabled_subtitle),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(checked = enabled, onCheckedChange = onEnabledChange)
                }
                val loaded = folders
                if (loaded == null) {
                    CircularProgressIndicator(modifier = Modifier.padding(top = 16.dp).size(24.dp))
                }
                loaded.orEmpty().forEach { folder ->
                    Text(
                        text = folder.name,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(top = 16.dp, bottom = 4.dp),
                    )
                    if (folder.profiles.isEmpty()) {
                        Text(
                            text = stringResource(R.string.settings_reminder_profiles_empty),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        return@forEach
                    }
                    val current = if (folder.uri in selection) selection[folder.uri] else preferencesManager.getReminderProfile(folder.uri)
                    (listOf<String?>(null) + folder.profiles).forEach { option ->
                        val isSelected = option.equals(current, ignoreCase = true) || (option == null && current == null)
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .selectable(
                                    selected = isSelected,
                                    enabled = enabled,
                                    role = Role.RadioButton,
                                    onClick = {
                                        preferencesManager.saveReminderProfile(folder.uri, option)
                                        selection = selection + (folder.uri to option)
                                        TaskReminderScheduler.requestSync(context)
                                    },
                                ),
                        ) {
                            RadioButton(selected = isSelected, onClick = null, enabled = enabled)
                            Text(
                                text = option ?: stringResource(R.string.settings_reminder_profiles_none),
                                modifier = Modifier.padding(start = 8.dp),
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(text = stringResource(R.string.action_ok)) }
        },
    )
}

@Composable
internal fun personScopeSummary(scope: PersonScope?, definitions: TagDefinitions): String {
    if (scope == null) return stringResource(R.string.settings_person_scope_all)
    val labels = definitions.groups.firstOrNull { it.name.equals(scope.group, ignoreCase = true) }?.terms
        ?.filter { it.primaryTag.lowercase() in scope.persons }?.map { it.label }.orEmpty()
    val parts = labels + if (scope.includeUnassigned) listOf(stringResource(R.string.settings_person_scope_unassigned)) else emptyList()
    return parts.joinToString(", ").ifEmpty { stringResource(R.string.settings_person_scope_nobody) }
}

/**
 * Picks the keyword group that names people and the people whose tasks remind on this device,
 * e.g. only my own, my own and unassigned ones, or any choice.
 */
@Composable
internal fun PersonScopeDialog(
    definitions: TagDefinitions,
    me: TagTerm?,
    initial: PersonScope?,
    onDismiss: () -> Unit,
    onSave: (PersonScope?) -> Unit,
) {
    val groups = definitions.groups.filter { it.name != null && it.terms.isNotEmpty() }
    var groupName by remember { mutableStateOf(initial?.group?.takeIf { name -> groups.any { it.name.equals(name, ignoreCase = true) } }) }
    var persons by remember { mutableStateOf(initial?.persons.orEmpty()) }
    var includeUnassigned by remember { mutableStateOf(initial?.includeUnassigned ?: true) }
    val group = groups.firstOrNull { it.name.equals(groupName, ignoreCase = true) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = stringResource(R.string.settings_person_scope)) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                Text(
                    text = stringResource(R.string.settings_person_scope_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (groups.isEmpty()) {
                    Text(
                        text = stringResource(R.string.settings_person_scope_no_groups),
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(top = 12.dp),
                    )
                }
                val myGroup = me?.let { mine -> groups.firstOrNull { mine in it.terms } }
                if (me != null && myGroup != null) {
                    TextButton(onClick = { onSave(PersonScope(myGroup.name.orEmpty(), setOf(me.primaryTag.lowercase()), true)) }) {
                        Text(text = stringResource(R.string.settings_person_scope_mine))
                    }
                }
                Text(
                    text = stringResource(R.string.settings_person_scope_group),
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.padding(top = 12.dp),
                )
                (listOf<String?>(null) + groups.map { it.name }).forEach { option ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .selectable(
                                selected = groupName.equals(option, ignoreCase = true) || (option == null && group == null),
                                role = Role.RadioButton,
                                onClick = {
                                    groupName = option
                                    // A new group starts with everyone, so nothing goes silent by surprise.
                                    persons = groups.firstOrNull { it.name == option }?.terms?.map { it.primaryTag.lowercase() }?.toSet().orEmpty()
                                },
                            ),
                    ) {
                        RadioButton(selected = groupName.equals(option, ignoreCase = true) || (option == null && group == null), onClick = null)
                        Text(
                            text = option ?: stringResource(R.string.settings_person_scope_all),
                            modifier = Modifier.padding(start = 8.dp, top = 10.dp, bottom = 10.dp),
                        )
                    }
                }
                if (group != null) {
                    Text(
                        text = stringResource(R.string.settings_person_scope_people),
                        style = MaterialTheme.typography.titleSmall,
                        modifier = Modifier.padding(top = 12.dp),
                    )
                    group.terms.forEach { term ->
                        val key = term.primaryTag.lowercase()
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .toggleable(
                                    value = key in persons,
                                    role = Role.Checkbox,
                                    onValueChange = { checked -> persons = if (checked) persons + key else persons - key },
                                ),
                        ) {
                            Checkbox(checked = key in persons, onCheckedChange = null)
                            Text(text = term.label, modifier = Modifier.padding(start = 8.dp))
                        }
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .toggleable(
                                value = includeUnassigned,
                                role = Role.Checkbox,
                                onValueChange = { includeUnassigned = it },
                            ),
                    ) {
                        Checkbox(checked = includeUnassigned, onCheckedChange = null)
                        Text(text = stringResource(R.string.settings_person_scope_unassigned), modifier = Modifier.padding(start = 8.dp))
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val chosen = group?.name
                onSave(chosen?.let { PersonScope(it, persons, includeUnassigned) })
            }) { Text(text = stringResource(R.string.action_ok)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(text = stringResource(R.string.action_cancel)) }
        },
    )
}

/** Pages of the settings, each opened from a row on the main page. */
private enum class SettingsSection(@StringRes val title: Int, @StringRes val summary: Int) {
    VAULT(R.string.settings_section_vault, R.string.settings_section_vault_summary),
    VIEW(R.string.settings_section_view, R.string.settings_section_view_summary),
    FOCUS(R.string.settings_section_focus, R.string.settings_section_focus_summary),
    DECISION_LISTS(R.string.settings_decision_lists, R.string.settings_decision_lists_all),
    KEEP_GOING(R.string.settings_section_keep_going, R.string.settings_section_keep_going_summary),
    CAPTURE(R.string.settings_section_capture, R.string.settings_section_capture_summary),
    REMINDERS(R.string.settings_section_reminders, R.string.settings_section_reminders_summary),
    REMINDER_EXCEPTIONS(R.string.settings_alert_exceptions, R.string.settings_alert_exceptions_none),
    REMINDER_ADVANCED(R.string.settings_reminder_advanced, R.string.settings_reminder_advanced_summary),
    PEOPLE(R.string.settings_section_people, R.string.settings_section_people_summary),
    TAGS(R.string.settings_section_tags, R.string.settings_section_tags_summary),
    AI(R.string.settings_section_ai, R.string.settings_section_ai_summary),
    SYNC(R.string.settings_section_sync, R.string.settings_section_sync_summary),
    OBSIDIAN(R.string.settings_section_obsidian, R.string.settings_section_obsidian_summary),
    ;

    /** The page "back" leads to; null is the main page. */
    val parent: SettingsSection?
        get() = when (this) {
            REMINDER_EXCEPTIONS, REMINDER_ADVANCED -> REMINDERS
            DECISION_LISTS -> FOCUS
            else -> null
        }
}

/** Gemini Nano on this device: what is there, what can be loaded, the variant and the switch. */
@Composable
private fun AiSettingsGroup(settings: AppSettings, appSettingsRepository: AppSettingsRepository) {
    SettingsGroup(title = null) {
        AiSettingsPanel(settings = settings, appSettingsRepository = appSettingsRepository)
    }
}

@Composable
private fun unblockedAlertsLabel(mode: UnblockedAlerts): String = stringResource(
    when (mode) {
        UnblockedAlerts.ALWAYS -> R.string.settings_unblocked_always
        UnblockedAlerts.EXTERNAL -> R.string.settings_unblocked_external
    },
)
