package com.isotjs.todosian.data.settings

import com.isotjs.todosian.notifications.FocusTimer
import com.isotjs.todosian.utils.PostponeCount
import com.isotjs.todosian.utils.DailyQuestion
import com.isotjs.todosian.utils.DecisionTasks
import com.isotjs.todosian.utils.TaskMarkers
import com.isotjs.todosian.utils.ai.AiPlanPart
import java.time.DayOfWeek

data class AppSettings(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val dynamicColorEnabled: Boolean = true,
    val showDailyFocus: Boolean = true,
    val dailyFocusRange: DailyFocusRange = DailyFocusRange(),
    val categorySort: CategorySort = CategorySort.A_Z,
    val todoGrouping: TodoGrouping = TodoGrouping.GROUPED,
    val todoSort: TodoSort = TodoSort.FILE_ORDER,
    /** Keyword group (by name) used when [todoSort] is [TodoSort.TAG_GROUP]. */
    val todoSortGroup: String = "",
    val newTodoFilePosition: NewTodoFilePosition = NewTodoFilePosition.BOTTOM,
    val enableTasksPluginSupport: Boolean = true,
    val tasksPluginUseEmojisInUi: Boolean = false,
    val createdMarker: String? = null,
    val startMarker: String? = null,
    val scheduledMarker: String? = null,
    val dueMarker: String? = null,
    val doneMarker: String? = null,
    val recurrenceMarker: String? = null,
    val enableSubtasks: Boolean = false,
    val reminderTimeHour: Int = 19,
    val reminderTimeMinute: Int = 0,
    val reminderRepeat: ReminderRepeat = ReminderRepeat.OFF,
    val folderWatchMode: FolderWatchMode = FolderWatchMode.PERIODIC,
    /** How often every note is read again to find anything the note index missed. */
    val deepCheckMode: DeepCheckMode = DeepCheckMode.DAILY_CHARGING,
    /** Home screen: leave out notes without tasks. */
    val hideEmptyNotes: Boolean = true,
    /** Home screen lists tab: leave out lists whose tasks are all done (a chip above the lists). */
    val hideDoneLists: Boolean = false,
    /** What happens to the reminders of a note that was deleted outside the app. */
    val deletedNoteReminders: DeletedNoteReminders = DeletedNoteReminders.CANCEL_SILENTLY,
    val unblockedAlerts: UnblockedAlerts = UnblockedAlerts.ALWAYS,
    /** Syncthing conflict copies: show the merge first, or merge clear cases right away. */
    val conflictMode: ConflictMode = ConflictMode.SUGGEST,
    /** Which tasks get a stable `🆔` when the app writes their line anyway. */
    val taskIdMode: TaskIdMode = TaskIdMode.REMINDERS,
    /** Tell about tasks that others add to the notes. */
    val newTaskAlertsEnabled: Boolean = true,
    /** Main switch for reminders at a time, from ⏰ in a line and from reminder profiles. */
    val timedRemindersEnabled: Boolean = true,
    /** Remind about a task with a date but no time, on that day at [untimedReminderHour]. */
    val untimedRemindersEnabled: Boolean = true,
    val untimedReminderHour: Int = 7,
    val untimedReminderMinute: Int = 0,
    /** The daily message about tasks that are due soon. */
    val dailyOverviewEnabled: Boolean = true,
    /** Switch for reminders from reminder profiles, on top of [timedRemindersEnabled]. */
    val profileRemindersEnabled: Boolean = true,
    /** Encoded [com.isotjs.todosian.utils.TagDisplaySettings]; empty = defaults. */
    val tagDisplay: String = "",
    /** Encoded [com.isotjs.todosian.utils.FilterBarSettings]; empty = defaults. */
    val filterBar: String = "",
    /** Find tags of the tag note in the words of a new task (✨ next to the text field). */
    val tagRecognition: Boolean = true,
    /** Take recognized words out of the title; people's names always stay. */
    val tagRecognitionRemoveWords: Boolean = true,
    /** Show the AI cleanup button (Gemini Nano on the device) next to task text fields. */
    val aiCleanupEnabled: Boolean = true,
    /** The one-time note about the AI cleanup was confirmed. */
    val aiCleanupHintShown: Boolean = false,
    /** Gemini Nano variant for the AI cleanup: "" = whichever is on the device, else FULL or FAST. */
    val aiModel: String = "",
    /** Home screen: the tab "Needs a decision" for undated and long overdue tasks. */
    val showDecisions: Boolean = true,
    /** A task overdue for more than this many days needs a decision. */
    val decisionOverdueDays: Int = DecisionTasks.DEFAULT_OVERDUE_DAYS,
    /** Months until a task put off to "someday" comes back; 0 = never. */
    val somedayMonths: Int = DecisionTasks.DEFAULT_SOMEDAY_MONTHS,
    /** Ask about a few tasks that need a decision, once a day in a notification. */
    val dailyQuestionEnabled: Boolean = true,
    val dailyQuestionHour: Int = 20,
    val dailyQuestionMinute: Int = 0,
    /** At most this many questions a day. */
    val dailyQuestionCount: Int = DailyQuestion.DEFAULT_COUNT,
    /** Look back and ahead once a week, in a notification that opens the review. */
    val weekReviewEnabled: Boolean = true,
    val weekReviewDay: DayOfWeek = DayOfWeek.SUNDAY,
    val weekReviewHour: Int = 18,
    val weekReviewMinute: Int = 0,
    /** Question of the day, daily overview and weekly review come together, at the time below. */
    val eveningMessage: Boolean = false,
    /** Ask what is in the way once a task was put off [postponeThreshold] times. */
    val postponeQuestionEnabled: Boolean = true,
    val postponeThreshold: Int = PostponeCount.DEFAULT_THRESHOLD,
    val focusTimerMinutes: Int = FocusTimer.DEFAULT_MINUTES,
    /** Repeating tasks show when they were last done. */
    val lastDoneShown: Boolean = true,
    /** The edit sheet suggests another repetition when the real rhythm differs. */
    val suggestInterval: Boolean = true,
    val eveningHour: Int = 19,
    val eveningMinute: Int = 0,
    /** Which tags of a task go to its subtasks, see [com.isotjs.todosian.utils.SubtaskPlan.decodeChoices]. */
    val subtaskTagChoices: Set<String> = emptySet(),
    /** What the AI is asked for when a task is split. */
    val aiPlanParts: Set<AiPlanPart> = AiPlanPart.entries.toSet(),
    /** Tab of the home screen shown when the app opens. */
    val startTab: StartTab = StartTab.LISTS,
    /** Home screen: open tasks per list, or the list tiles. */
    val homeLayout: HomeLayout = HomeLayout.TASKS,
    /** How many open tasks each list shows on the home screen. */
    val homeTasksPerList: Int = 3,
    /** Lists folded on the home screen (note URIs). */
    val homeCollapsed: Set<String> = emptySet(),
) {
    /** Resolves the configured markers, falling back to the emoji default when a field is blank. */
    fun toTaskMarkers(): TaskMarkers = TaskMarkers(
        created = createdMarker?.takeIf { it.isNotBlank() } ?: TaskMarkers.Default.created,
        start = startMarker?.takeIf { it.isNotBlank() } ?: TaskMarkers.Default.start,
        scheduled = scheduledMarker?.takeIf { it.isNotBlank() } ?: TaskMarkers.Default.scheduled,
        due = dueMarker?.takeIf { it.isNotBlank() } ?: TaskMarkers.Default.due,
        done = doneMarker?.takeIf { it.isNotBlank() } ?: TaskMarkers.Default.done,
        recurrence = recurrenceMarker?.takeIf { it.isNotBlank() } ?: TaskMarkers.Default.recurrence,
    )
}

enum class DailyFocusMode {
    TODAY,
    TODAY_AND_OVERDUE,
    OVERDUE,
}

/** Which due dates the daily focus covers; the app and each widget have their own. */
data class DailyFocusRange(
    val mode: DailyFocusMode = DailyFocusMode.TODAY,
    /** For [DailyFocusMode.TODAY_AND_OVERDUE]: at most this many days overdue; null = no limit. */
    val maxOverdueDays: Int? = null,
) {
    /** [maxOverdueDays] as a number for the preferences; [NO_LIMIT] for none. */
    val storedOverdueDays: Int get() = maxOverdueDays ?: NO_LIMIT

    companion object {
        const val HIGHEST_OVERDUE_LIMIT = 30
        const val NO_LIMIT = 0

        /** The range as stored by name and number; null when [mode] is missing or unknown. */
        fun fromStored(mode: String?, overdueDays: Int?): DailyFocusRange? {
            val known = DailyFocusMode.entries.firstOrNull { it.name == mode } ?: return null
            return DailyFocusRange(known, overdueDays?.takeIf { it > NO_LIMIT }?.coerceAtMost(HIGHEST_OVERDUE_LIMIT))
        }
    }
}

enum class ThemeMode {
    SYSTEM,
    LIGHT,
    DARK,
}

/** Tab the home screen opens with; [FOCUS] falls back to [LISTS] while the daily focus is off. */
enum class StartTab {
    LISTS,
    CALENDAR,
    FOCUS,
}

enum class HomeLayout {
    TASKS,
    TILES,
}

enum class CategorySort {
    A_Z,
    MOST_REMAINING,
}

enum class TodoGrouping {
    GROUPED,
    FILE_ORDER,
}

enum class TodoSort {
    FILE_ORDER,
    PRIORITY_HIGH_TO_LOW,
    CREATED_DATE_NEWEST_FIRST,
    DUE_DATE_EARLIEST_FIRST,
    REMINDER_EARLIEST_FIRST,
    TITLE_A_Z,

    /** By the order of the keywords of one keyword group, see [AppSettings.todoSortGroup]. */
    TAG_GROUP,
}

enum class NewTodoFilePosition {
    TOP,
    BOTTOM,
}

/** How often a ⏰ reminder is shown again while its todo stays open. */
/** How the app notices notes that other apps (Obsidian, Syncthing) changed while it is closed. */
enum class FolderWatchMode {
    /** WorkManager check every 15 minutes through the folder permission. */
    PERIODIC,

    /** Foreground service with file observers; needs "All files access". */
    INSTANT,
}

enum class ConflictMode {
    SUGGEST,

    /** Merge and delete the copy without asking when nothing contradicts. */
    AUTO,
}

enum class TaskIdMode {
    NEVER,

    /** Only open tasks with a ⏰ reminder. */
    REMINDERS,
    ALL,
}

enum class UnblockedAlerts {
    ALWAYS,

    /** Not when a task was finished on this device; the app then only says so at the bottom. */
    EXTERNAL,
}

enum class DeletedNoteReminders {
    CANCEL_SILENTLY,

    /** Cancel them and say so in a notification. */
    NOTIFY,
}

enum class DeepCheckMode {
    OFF,

    /** Once a day while the phone charges and is not in use. */
    DAILY_CHARGING,

    WEEKLY,
}

enum class ReminderRepeat {
    OFF,
    HOURLY,
    DAILY,
}
