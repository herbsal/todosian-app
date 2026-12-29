package com.isotjs.todosian.data.settings

import com.isotjs.todosian.notifications.FocusTimer
import com.isotjs.todosian.utils.PostponeCount
import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import com.isotjs.todosian.utils.DailyQuestion
import com.isotjs.todosian.utils.DecisionTasks
import com.isotjs.todosian.utils.ai.AiPlanPart
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import java.time.DayOfWeek

interface AppSettingsRepository {
    val settings: Flow<AppSettings>

    /**
     * The settings as they are now, read at once. Screens start with these instead of the defaults,
     * so the first frame already uses the user's choices (tag symbols, daily focus mode).
     */
    val current: AppSettings get() = AppSettings()

    fun setThemeMode(themeMode: ThemeMode)
    fun setDynamicColorEnabled(enabled: Boolean)

    fun setShowDailyFocus(enabled: Boolean)
    fun setDailyFocusRange(range: DailyFocusRange)
    fun setCategorySort(sort: CategorySort)
    fun setTodoGrouping(grouping: TodoGrouping)
    fun setTodoSort(sort: TodoSort)
    fun setNewTodoFilePosition(position: NewTodoFilePosition)

    fun setEnableTasksPluginSupport(enabled: Boolean)

    fun setTasksPluginUseEmojisInUi(enabled: Boolean)

    fun setCreatedMarker(marker: String)

    fun setStartMarker(marker: String)

    fun setScheduledMarker(marker: String)

    fun setDueMarker(marker: String)

    fun setDoneMarker(marker: String)

    fun setRecurrenceMarker(marker: String)

    fun setEnableSubtasks(enabled: Boolean)


    fun setReminderTime(hour: Int, minute: Int)

    fun setReminderRepeat(repeat: ReminderRepeat)

    fun setFolderWatchMode(mode: FolderWatchMode)

    fun setDeepCheckMode(mode: DeepCheckMode) {}


    fun setHideEmptyNotes(enabled: Boolean) {}
    fun setHideDoneLists(enabled: Boolean) {}

    fun setDeletedNoteReminders(mode: DeletedNoteReminders) {}
    fun setUnblockedAlerts(mode: UnblockedAlerts) {}

    fun setTaskIdMode(mode: TaskIdMode) {}

    fun setConflictMode(mode: ConflictMode) {}

    fun setProfileRemindersEnabled(enabled: Boolean)

    fun setNewTaskAlertsEnabled(enabled: Boolean) {}

    fun setTimedRemindersEnabled(enabled: Boolean) {}

    fun setUntimedRemindersEnabled(enabled: Boolean) {}

    fun setUntimedReminderTime(hour: Int, minute: Int) {}

    fun setDailyOverviewEnabled(enabled: Boolean) {}

    /** How keyword tags appear in task rows (encoded [com.isotjs.todosian.utils.TagDisplaySettings]). */
    fun setTagDisplay(encoded: String) {}

    /** Favorites and order of the filter bar (encoded [com.isotjs.todosian.utils.FilterBarSettings]). */
    fun setFilterBar(encoded: String) {}

    fun setTagRecognition(enabled: Boolean) {}

    fun setTagRecognitionRemoveWords(enabled: Boolean) {}

    fun setAiCleanupEnabled(enabled: Boolean) {}

    fun setAiCleanupHintShown() {}

    fun setAiModel(model: String) {}

    fun setHomeLayout(layout: HomeLayout) {}
    fun setStartTab(tab: StartTab) {}

    fun setHomeTasksPerList(count: Int) {}

    fun setShowDecisions(enabled: Boolean) {}

    fun setDecisionOverdueDays(days: Int) {}

    fun setSomedayMonths(months: Int) {}

    fun setDailyQuestionEnabled(enabled: Boolean) {}

    fun setDailyQuestionTime(hour: Int, minute: Int) {}

    fun setDailyQuestionCount(count: Int) {}

    fun setWeekReviewEnabled(enabled: Boolean) {}

    fun setWeekReviewDay(day: DayOfWeek) {}

    fun setWeekReviewTime(hour: Int, minute: Int) {}

    fun setEveningMessage(enabled: Boolean) {}

    fun setEveningTime(hour: Int, minute: Int) {}

    fun setPostponeQuestionEnabled(enabled: Boolean) {}

    fun setPostponeThreshold(times: Int) {}

    fun setFocusTimerMinutes(minutes: Int) {}

    fun setLastDoneShown(shown: Boolean) {}

    fun setSuggestInterval(enabled: Boolean) {}

    fun setSubtaskTagChoices(choices: Set<String>) {}
    fun setAiPlanParts(parts: Set<AiPlanPart>) {}

    fun setHomeCollapsed(uris: Set<String>) {}

    /** Keyword group (by name) for [TodoSort.TAG_GROUP]. */
    fun setTodoSortGroup(group: String) {}
}

class SharedPrefsAppSettingsRepository(
    context: Context,
) : AppSettingsRepository {
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    override val settings: Flow<AppSettings> = callbackFlow {
        fun sendCurrent() {
            trySend(readSettings()).isSuccess
        }

        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
            sendCurrent()
        }

        prefs.registerOnSharedPreferenceChangeListener(listener)
        sendCurrent()

        awaitClose {
            prefs.unregisterOnSharedPreferenceChangeListener(listener)
        }
    }.distinctUntilChanged()

    override val current: AppSettings get() = readSettings()

    override fun setThemeMode(themeMode: ThemeMode) {
        prefs.edit { putString(KEY_THEME_MODE, themeMode.name) }
    }

    override fun setDynamicColorEnabled(enabled: Boolean) {
        prefs.edit { putBoolean(KEY_DYNAMIC_COLOR, enabled) }
    }

    override fun setShowDailyFocus(enabled: Boolean) {
        prefs.edit { putBoolean(KEY_SHOW_DAILY_FOCUS, enabled) }
    }

    override fun setDailyFocusRange(range: DailyFocusRange) {
        prefs.edit {
            putString(KEY_DAILY_FOCUS_MODE, range.mode.name)
            putInt(KEY_DAILY_FOCUS_OVERDUE_DAYS, range.storedOverdueDays)
        }
    }

    override fun setCategorySort(sort: CategorySort) {
        prefs.edit { putString(KEY_CATEGORY_SORT, sort.name) }
    }

    override fun setTodoGrouping(grouping: TodoGrouping) {
        prefs.edit { putString(KEY_TODO_GROUPING, grouping.name) }
    }

    override fun setTodoSort(sort: TodoSort) {
        prefs.edit { putString(KEY_TODO_SORT, sort.name) }
    }

    override fun setNewTodoFilePosition(position: NewTodoFilePosition) {
        prefs.edit { putString(KEY_NEW_TODO_FILE_POSITION, position.name) }
    }

    override fun setEnableTasksPluginSupport(enabled: Boolean) {
        prefs.edit { putBoolean(KEY_TASKS_PLUGIN, enabled) }
    }

    override fun setTasksPluginUseEmojisInUi(enabled: Boolean) {
        prefs.edit { putBoolean(KEY_TASKS_PLUGIN_UI_EMOJIS, enabled) }
    }

    override fun setCreatedMarker(marker: String) {
        prefs.edit { putString(KEY_CREATED_MARKER, marker.trim()) }
    }

    override fun setStartMarker(marker: String) {
        prefs.edit { putString(KEY_START_MARKER, marker.trim()) }
    }

    override fun setScheduledMarker(marker: String) {
        prefs.edit { putString(KEY_SCHEDULED_MARKER, marker.trim()) }
    }

    override fun setDueMarker(marker: String) {
        prefs.edit { putString(KEY_DUE_MARKER, marker.trim()) }
    }

    override fun setDoneMarker(marker: String) {
        prefs.edit { putString(KEY_DONE_MARKER, marker.trim()) }
    }

    override fun setRecurrenceMarker(marker: String) {
        prefs.edit { putString(KEY_RECURRENCE_MARKER, marker.trim()) }
    }

    override fun setEnableSubtasks(enabled: Boolean) {
        prefs.edit { putBoolean(KEY_SUBTASKS, enabled) }
    }

    override fun setReminderTime(hour: Int, minute: Int) {
        prefs.edit {
            putInt(KEY_REMINDER_TIME_HOUR, hour)
            putInt(KEY_REMINDER_TIME_MINUTE, minute)
        }
    }

    override fun setReminderRepeat(repeat: ReminderRepeat) {
        prefs.edit { putString(KEY_REMINDER_REPEAT, repeat.name) }
    }

    override fun setFolderWatchMode(mode: FolderWatchMode) {
        prefs.edit { putString(KEY_FOLDER_WATCH_MODE, mode.name) }
    }

    override fun setDeepCheckMode(mode: DeepCheckMode) {
        prefs.edit { putString(KEY_DEEP_CHECK_MODE, mode.name) }
    }

    override fun setHideEmptyNotes(enabled: Boolean) {
        prefs.edit { putBoolean(KEY_HIDE_EMPTY_NOTES, enabled) }
    }

    override fun setHideDoneLists(enabled: Boolean) {
        prefs.edit { putBoolean(KEY_HIDE_DONE_LISTS, enabled) }
    }

    override fun setDeletedNoteReminders(mode: DeletedNoteReminders) {
        prefs.edit { putString(KEY_DELETED_NOTE_REMINDERS, mode.name) }
    }

    override fun setUnblockedAlerts(mode: UnblockedAlerts) {
        prefs.edit { putString(KEY_UNBLOCKED_ALERTS, mode.name) }
    }

    override fun setConflictMode(mode: ConflictMode) {
        prefs.edit { putString(KEY_CONFLICT_MODE, mode.name) }
    }

    override fun setTaskIdMode(mode: TaskIdMode) {
        prefs.edit { putString(KEY_TASK_ID_MODE, mode.name) }
    }

    override fun setProfileRemindersEnabled(enabled: Boolean) {
        prefs.edit { putBoolean(KEY_PROFILE_REMINDERS, enabled) }
    }

    override fun setNewTaskAlertsEnabled(enabled: Boolean) {
        prefs.edit { putBoolean(KEY_NEW_TASK_ALERTS, enabled) }
    }

    override fun setTimedRemindersEnabled(enabled: Boolean) {
        prefs.edit { putBoolean(KEY_TIMED_REMINDERS, enabled) }
    }

    override fun setUntimedRemindersEnabled(enabled: Boolean) {
        prefs.edit { putBoolean(KEY_UNTIMED_REMINDERS, enabled) }
    }

    override fun setUntimedReminderTime(hour: Int, minute: Int) {
        prefs.edit {
            putInt(KEY_UNTIMED_REMINDER_HOUR, hour)
            putInt(KEY_UNTIMED_REMINDER_MINUTE, minute)
        }
    }

    override fun setDailyOverviewEnabled(enabled: Boolean) {
        prefs.edit { putBoolean(KEY_DAILY_OVERVIEW, enabled) }
    }

    override fun setTagDisplay(encoded: String) {
        prefs.edit { putString(KEY_TAG_DISPLAY, encoded) }
    }

    override fun setFilterBar(encoded: String) {
        prefs.edit { putString(KEY_FILTER_BAR, encoded) }
    }

    override fun setTagRecognition(enabled: Boolean) {
        prefs.edit { putBoolean(KEY_TAG_RECOGNITION, enabled) }
    }

    override fun setTagRecognitionRemoveWords(enabled: Boolean) {
        prefs.edit { putBoolean(KEY_TAG_RECOGNITION_REMOVE, enabled) }
    }

    override fun setAiCleanupEnabled(enabled: Boolean) {
        prefs.edit { putBoolean(KEY_AI_CLEANUP, enabled) }
    }

    override fun setAiCleanupHintShown() {
        prefs.edit { putBoolean(KEY_AI_CLEANUP_HINT, true) }
    }

    override fun setAiModel(model: String) {
        prefs.edit { putString(KEY_AI_MODEL, model) }
    }

    override fun setHomeLayout(layout: HomeLayout) {
        prefs.edit { putString(KEY_HOME_LAYOUT, layout.name) }
    }

    override fun setStartTab(tab: StartTab) {
        prefs.edit { putString(KEY_START_TAB, tab.name) }
    }

    override fun setHomeTasksPerList(count: Int) {
        prefs.edit { putInt(KEY_HOME_TASKS_PER_LIST, count) }
    }

    override fun setShowDecisions(enabled: Boolean) {
        prefs.edit { putBoolean(KEY_SHOW_DECISIONS, enabled) }
    }

    override fun setDecisionOverdueDays(days: Int) {
        prefs.edit { putInt(KEY_DECISION_OVERDUE_DAYS, days) }
    }

    override fun setDailyQuestionEnabled(enabled: Boolean) {
        prefs.edit { putBoolean(KEY_DAILY_QUESTION, enabled) }
    }

    override fun setDailyQuestionTime(hour: Int, minute: Int) {
        prefs.edit {
            putInt(KEY_DAILY_QUESTION_HOUR, hour)
            putInt(KEY_DAILY_QUESTION_MINUTE, minute)
        }
    }

    override fun setDailyQuestionCount(count: Int) {
        prefs.edit { putInt(KEY_DAILY_QUESTION_COUNT, count) }
    }

    override fun setWeekReviewEnabled(enabled: Boolean) {
        prefs.edit { putBoolean(KEY_WEEK_REVIEW, enabled) }
    }

    override fun setWeekReviewDay(day: DayOfWeek) {
        prefs.edit { putInt(KEY_WEEK_REVIEW_DAY, day.value) }
    }

    override fun setWeekReviewTime(hour: Int, minute: Int) {
        prefs.edit {
            putInt(KEY_WEEK_REVIEW_HOUR, hour)
            putInt(KEY_WEEK_REVIEW_MINUTE, minute)
        }
    }

    override fun setEveningMessage(enabled: Boolean) {
        prefs.edit { putBoolean(KEY_EVENING_MESSAGE, enabled) }
    }

    override fun setPostponeQuestionEnabled(enabled: Boolean) {
        prefs.edit { putBoolean(KEY_POSTPONE_QUESTION, enabled) }
    }

    override fun setPostponeThreshold(times: Int) {
        prefs.edit { putInt(KEY_POSTPONE_THRESHOLD, times) }
    }

    override fun setLastDoneShown(shown: Boolean) {
        prefs.edit { putBoolean(KEY_LAST_DONE, shown) }
    }

    override fun setSuggestInterval(enabled: Boolean) {
        prefs.edit { putBoolean(KEY_SUGGEST_INTERVAL, enabled) }
    }

    override fun setFocusTimerMinutes(minutes: Int) {
        prefs.edit { putInt(KEY_FOCUS_TIMER_MINUTES, minutes) }
    }

    override fun setEveningTime(hour: Int, minute: Int) {
        prefs.edit {
            putInt(KEY_EVENING_HOUR, hour)
            putInt(KEY_EVENING_MINUTE, minute)
        }
    }

    override fun setSomedayMonths(months: Int) {
        prefs.edit { putInt(KEY_SOMEDAY_MONTHS, months) }
    }

    override fun setSubtaskTagChoices(choices: Set<String>) {
        prefs.edit { putStringSet(KEY_SUBTASK_TAG_CHOICES, choices) }
    }

    override fun setAiPlanParts(parts: Set<AiPlanPart>) {
        prefs.edit { putStringSet(KEY_AI_PLAN_PARTS, parts.mapTo(HashSet()) { it.name }) }
    }

    override fun setHomeCollapsed(uris: Set<String>) {
        prefs.edit { putStringSet(KEY_HOME_COLLAPSED, uris) }
    }

    override fun setTodoSortGroup(group: String) {
        prefs.edit { putString(KEY_TODO_SORT_GROUP, group) }
    }

    private fun readSettings(): AppSettings {
        val themeMode = prefs.getString(KEY_THEME_MODE, null)?.let { raw ->
            runCatching { ThemeMode.valueOf(raw) }.getOrNull()
        } ?: ThemeMode.SYSTEM

        val categorySort = prefs.getString(KEY_CATEGORY_SORT, null)?.let { raw ->
            runCatching { CategorySort.valueOf(raw) }.getOrNull()
        } ?: CategorySort.A_Z

        val todoGrouping = prefs.getString(KEY_TODO_GROUPING, null)?.let { raw ->
            runCatching { TodoGrouping.valueOf(raw) }.getOrNull()
        } ?: TodoGrouping.GROUPED

        val todoSort = prefs.getString(KEY_TODO_SORT, null)?.let { raw ->
            runCatching { TodoSort.valueOf(raw) }.getOrNull()
        } ?: TodoSort.FILE_ORDER

        val newTodoFilePosition = prefs.getString(KEY_NEW_TODO_FILE_POSITION, null)?.let { raw ->
            runCatching { NewTodoFilePosition.valueOf(raw) }.getOrNull()
        } ?: NewTodoFilePosition.BOTTOM

        return AppSettings(
            themeMode = themeMode,
            dynamicColorEnabled = prefs.getBoolean(KEY_DYNAMIC_COLOR, true),
            showDailyFocus = prefs.getBoolean(KEY_SHOW_DAILY_FOCUS, true),
            dailyFocusRange = DailyFocusRange.fromStored(
                mode = prefs.getString(KEY_DAILY_FOCUS_MODE, null),
                overdueDays = prefs.getInt(KEY_DAILY_FOCUS_OVERDUE_DAYS, DailyFocusRange.NO_LIMIT),
            ) ?: DailyFocusRange(),
            categorySort = categorySort,
            todoGrouping = todoGrouping,
            todoSort = todoSort,
            todoSortGroup = prefs.getString(KEY_TODO_SORT_GROUP, null).orEmpty(),
            newTodoFilePosition = newTodoFilePosition,
            enableTasksPluginSupport = prefs.getBoolean(KEY_TASKS_PLUGIN, true),
            tasksPluginUseEmojisInUi = prefs.getBoolean(KEY_TASKS_PLUGIN_UI_EMOJIS, false),
            createdMarker = prefs.getString(KEY_CREATED_MARKER, null)?.takeIf { it.isNotBlank() },
            startMarker = prefs.getString(KEY_START_MARKER, null)?.takeIf { it.isNotBlank() },
            scheduledMarker = prefs.getString(KEY_SCHEDULED_MARKER, null)?.takeIf { it.isNotBlank() },
            dueMarker = prefs.getString(KEY_DUE_MARKER, null)?.takeIf { it.isNotBlank() },
            doneMarker = prefs.getString(KEY_DONE_MARKER, null)?.takeIf { it.isNotBlank() },
            recurrenceMarker = prefs.getString(KEY_RECURRENCE_MARKER, null)?.takeIf { it.isNotBlank() },
            enableSubtasks = prefs.getBoolean(KEY_SUBTASKS, false),
            reminderTimeHour = prefs.getInt(KEY_REMINDER_TIME_HOUR, 19),
            reminderTimeMinute = prefs.getInt(KEY_REMINDER_TIME_MINUTE, 0),
            reminderRepeat = prefs.getString(KEY_REMINDER_REPEAT, null)?.let { raw ->
                runCatching { ReminderRepeat.valueOf(raw) }.getOrNull()
            } ?: ReminderRepeat.OFF,
            folderWatchMode = prefs.getString(KEY_FOLDER_WATCH_MODE, null)?.let { raw ->
                runCatching { FolderWatchMode.valueOf(raw) }.getOrNull()
            } ?: FolderWatchMode.PERIODIC,
            deepCheckMode = prefs.getString(KEY_DEEP_CHECK_MODE, null)?.let { raw ->
                runCatching { DeepCheckMode.valueOf(raw) }.getOrNull()
            } ?: DeepCheckMode.DAILY_CHARGING,
            hideEmptyNotes = prefs.getBoolean(KEY_HIDE_EMPTY_NOTES, true),
            hideDoneLists = prefs.getBoolean(KEY_HIDE_DONE_LISTS, false),
            deletedNoteReminders = prefs.getString(KEY_DELETED_NOTE_REMINDERS, null)?.let { raw ->
                runCatching { DeletedNoteReminders.valueOf(raw) }.getOrNull()
            } ?: DeletedNoteReminders.CANCEL_SILENTLY,
            unblockedAlerts = prefs.getString(KEY_UNBLOCKED_ALERTS, null)?.let { raw ->
                runCatching { UnblockedAlerts.valueOf(raw) }.getOrNull()
            } ?: UnblockedAlerts.ALWAYS,
            taskIdMode = readTaskIdMode(prefs),
            conflictMode = prefs.getString(KEY_CONFLICT_MODE, null)?.let { raw ->
                runCatching { ConflictMode.valueOf(raw) }.getOrNull()
            } ?: ConflictMode.SUGGEST,
            profileRemindersEnabled = prefs.getBoolean(KEY_PROFILE_REMINDERS, true),
            newTaskAlertsEnabled = prefs.getBoolean(KEY_NEW_TASK_ALERTS, true),
            timedRemindersEnabled = prefs.getBoolean(KEY_TIMED_REMINDERS, true),
            untimedRemindersEnabled = prefs.getBoolean(KEY_UNTIMED_REMINDERS, true),
            untimedReminderHour = prefs.getInt(KEY_UNTIMED_REMINDER_HOUR, 7),
            untimedReminderMinute = prefs.getInt(KEY_UNTIMED_REMINDER_MINUTE, 0),
            dailyOverviewEnabled = prefs.getBoolean(KEY_DAILY_OVERVIEW, true),
            tagDisplay = prefs.getString(KEY_TAG_DISPLAY, null).orEmpty(),
            filterBar = prefs.getString(KEY_FILTER_BAR, null).orEmpty(),
            tagRecognition = prefs.getBoolean(KEY_TAG_RECOGNITION, true),
            tagRecognitionRemoveWords = prefs.getBoolean(KEY_TAG_RECOGNITION_REMOVE, true),
            aiCleanupEnabled = prefs.getBoolean(KEY_AI_CLEANUP, true),
            aiCleanupHintShown = prefs.getBoolean(KEY_AI_CLEANUP_HINT, false),
            aiModel = prefs.getString(KEY_AI_MODEL, null).orEmpty(),
            startTab = prefs.getString(KEY_START_TAB, null)
                ?.let { raw -> runCatching { StartTab.valueOf(raw) }.getOrNull() } ?: StartTab.LISTS,
            homeLayout = prefs.getString(KEY_HOME_LAYOUT, null)
                ?.let { raw -> runCatching { HomeLayout.valueOf(raw) }.getOrNull() } ?: HomeLayout.TASKS,
            homeTasksPerList = prefs.getInt(KEY_HOME_TASKS_PER_LIST, 3),
            showDecisions = prefs.getBoolean(KEY_SHOW_DECISIONS, true),
            decisionOverdueDays = prefs.getInt(KEY_DECISION_OVERDUE_DAYS, DecisionTasks.DEFAULT_OVERDUE_DAYS),
            somedayMonths = prefs.getInt(KEY_SOMEDAY_MONTHS, DecisionTasks.DEFAULT_SOMEDAY_MONTHS),
            dailyQuestionEnabled = prefs.getBoolean(KEY_DAILY_QUESTION, true),
            dailyQuestionHour = prefs.getInt(KEY_DAILY_QUESTION_HOUR, 20),
            dailyQuestionMinute = prefs.getInt(KEY_DAILY_QUESTION_MINUTE, 0),
            dailyQuestionCount = prefs.getInt(KEY_DAILY_QUESTION_COUNT, DailyQuestion.DEFAULT_COUNT),
            weekReviewEnabled = prefs.getBoolean(KEY_WEEK_REVIEW, true),
            weekReviewDay = DayOfWeek.of(prefs.getInt(KEY_WEEK_REVIEW_DAY, DayOfWeek.SUNDAY.value).coerceIn(1, 7)),
            weekReviewHour = prefs.getInt(KEY_WEEK_REVIEW_HOUR, 18),
            weekReviewMinute = prefs.getInt(KEY_WEEK_REVIEW_MINUTE, 0),
            eveningMessage = prefs.getBoolean(KEY_EVENING_MESSAGE, false),
            postponeQuestionEnabled = prefs.getBoolean(KEY_POSTPONE_QUESTION, true),
            postponeThreshold = prefs.getInt(KEY_POSTPONE_THRESHOLD, PostponeCount.DEFAULT_THRESHOLD),
            focusTimerMinutes = prefs.getInt(KEY_FOCUS_TIMER_MINUTES, FocusTimer.DEFAULT_MINUTES),
            lastDoneShown = prefs.getBoolean(KEY_LAST_DONE, true),
            suggestInterval = prefs.getBoolean(KEY_SUGGEST_INTERVAL, true),
            eveningHour = prefs.getInt(KEY_EVENING_HOUR, 19),
            eveningMinute = prefs.getInt(KEY_EVENING_MINUTE, 0),
            aiPlanParts = prefs.getStringSet(KEY_AI_PLAN_PARTS, null)
                ?.let { names -> AiPlanPart.entries.filterTo(LinkedHashSet()) { it.name in names } } ?: AiPlanPart.entries.toSet(),
            subtaskTagChoices = prefs.getStringSet(KEY_SUBTASK_TAG_CHOICES, emptySet()).orEmpty().toSet(),
            homeCollapsed = prefs.getStringSet(KEY_HOME_COLLAPSED, emptySet()).orEmpty().toSet(),
        )
    }

    companion object {
        private const val PREFS_NAME = "todosian_settings"

        private const val KEY_THEME_MODE = "theme_mode"
        private const val KEY_DYNAMIC_COLOR = "dynamic_color"
        private const val KEY_SHOW_DAILY_FOCUS = "show_daily_focus"
        private const val KEY_DAILY_FOCUS_MODE = "daily_focus_mode"
        private const val KEY_DAILY_FOCUS_OVERDUE_DAYS = "daily_focus_overdue_days"
        private const val KEY_CATEGORY_SORT = "category_sort"
        private const val KEY_TODO_GROUPING = "todo_grouping"
        private const val KEY_TODO_SORT = "todo_sort"
        private const val KEY_NEW_TODO_FILE_POSITION = "new_todo_file_position"

        private const val KEY_TASKS_PLUGIN = "tasks_plugin_support"

        private const val KEY_TASKS_PLUGIN_UI_EMOJIS = "tasks_plugin_ui_emojis"

        private const val KEY_CREATED_MARKER = "created_marker"
        private const val KEY_START_MARKER = "start_marker"
        private const val KEY_SCHEDULED_MARKER = "scheduled_marker"
        private const val KEY_DUE_MARKER = "due_marker"
        private const val KEY_DONE_MARKER = "done_marker"
        private const val KEY_RECURRENCE_MARKER = "recurrence_marker"

        private const val KEY_SUBTASKS = "enable_subtasks"

        private const val KEY_REMINDER_TIME_HOUR = "reminder_time_hour"
        private const val KEY_REMINDER_TIME_MINUTE = "reminder_time_minute"
        private const val KEY_REMINDER_REPEAT = "reminder_repeat"
        private const val KEY_FOLDER_WATCH_MODE = "folder_watch_mode"
        private const val KEY_DEEP_CHECK_MODE = "deep_check_mode"
        private const val KEY_HIDE_EMPTY_NOTES = "hide_empty_notes"
        private const val KEY_HIDE_DONE_LISTS = "hide_done_lists"
        private const val KEY_DELETED_NOTE_REMINDERS = "deleted_note_reminders"
        private const val KEY_UNBLOCKED_ALERTS = "unblocked_alerts"
        private const val KEY_TASK_ID_MODE = "task_id_mode"
        private const val KEY_CONFLICT_MODE = "conflict_mode"

        private fun readTaskIdMode(prefs: SharedPreferences): TaskIdMode =
            prefs.getString(KEY_TASK_ID_MODE, null)?.let { raw ->
                runCatching { TaskIdMode.valueOf(raw) }.getOrNull()
            } ?: TaskIdMode.REMINDERS

        /** The id setting for the write path, which has no settings flow at hand. */
        fun taskIdMode(context: Context): TaskIdMode =
            readTaskIdMode(context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE))

        private const val KEY_PROFILE_REMINDERS = "profile_reminders_enabled"
        private const val KEY_NEW_TASK_ALERTS = "new_task_alerts_enabled"
        private const val KEY_TIMED_REMINDERS = "timed_reminders_enabled"
        private const val KEY_UNTIMED_REMINDERS = "untimed_reminders_enabled"
        private const val KEY_UNTIMED_REMINDER_HOUR = "untimed_reminder_hour"
        private const val KEY_UNTIMED_REMINDER_MINUTE = "untimed_reminder_minute"
        private const val KEY_DAILY_OVERVIEW = "daily_overview_enabled"
        private const val KEY_TAG_DISPLAY = "tag_display"
        private const val KEY_FILTER_BAR = "filter_bar"
        private const val KEY_TAG_RECOGNITION = "tag_recognition"
        private const val KEY_TAG_RECOGNITION_REMOVE = "tag_recognition_remove_words"
        private const val KEY_AI_CLEANUP = "ai_cleanup"
        private const val KEY_AI_CLEANUP_HINT = "ai_cleanup_hint_shown"
        private const val KEY_AI_MODEL = "ai_model"
        private const val KEY_HOME_LAYOUT = "home_layout"
        private const val KEY_START_TAB = "start_tab"
        private const val KEY_HOME_TASKS_PER_LIST = "home_tasks_per_list"
        private const val KEY_SHOW_DECISIONS = "show_decisions"
        private const val KEY_DECISION_OVERDUE_DAYS = "decision_overdue_days"
        private const val KEY_DAILY_QUESTION = "daily_question_enabled"
        private const val KEY_DAILY_QUESTION_HOUR = "daily_question_hour"
        private const val KEY_DAILY_QUESTION_MINUTE = "daily_question_minute"
        private const val KEY_DAILY_QUESTION_COUNT = "daily_question_count"
        private const val KEY_WEEK_REVIEW = "week_review_enabled"
        private const val KEY_WEEK_REVIEW_DAY = "week_review_day"
        private const val KEY_WEEK_REVIEW_HOUR = "week_review_hour"
        private const val KEY_WEEK_REVIEW_MINUTE = "week_review_minute"
        private const val KEY_EVENING_MESSAGE = "evening_message"
        private const val KEY_POSTPONE_QUESTION = "postpone_question_enabled"
        private const val KEY_POSTPONE_THRESHOLD = "postpone_threshold"
        private const val KEY_FOCUS_TIMER_MINUTES = "focus_timer_minutes"
        private const val KEY_LAST_DONE = "last_done_shown"
        private const val KEY_SUGGEST_INTERVAL = "suggest_interval"
        private const val KEY_EVENING_HOUR = "evening_hour"
        private const val KEY_EVENING_MINUTE = "evening_minute"
        private const val KEY_SOMEDAY_MONTHS = "someday_months"
        private const val KEY_AI_PLAN_PARTS = "ai_plan_parts"
        private const val KEY_SUBTASK_TAG_CHOICES = "subtask_tag_choices"
        private const val KEY_HOME_COLLAPSED = "home_collapsed"
        private const val KEY_TODO_SORT_GROUP = "todo_sort_group"
    }
}

/** `/Archiv/ 2024/` becomes `Archiv/ 2024`: no slashes at the ends, `\` read as `/`. */
fun normalizeFolderPath(path: String): String =
    path.replace('\\', '/').trim().trim('/').trim()

/** Whether the note [relPath] (relative to its note folder) lies in one of [excluded]. */
fun isInExcludedFolder(relPath: String, excluded: Collection<String>): Boolean =
    excluded.any { folder -> folder.isNotEmpty() && relPath.startsWith("$folder/", ignoreCase = true) }
