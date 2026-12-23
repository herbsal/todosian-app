package com.isotjs.todosian.utils

import com.isotjs.todosian.data.model.Todo
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters

/** What the user decides about a task in the "Needs a decision" tab. */
sealed interface TaskDecision {
    /** Plans the task for [day]. */
    data class MoveTo(val day: LocalDate) : TaskDecision

    /** Puts the task off; it comes back after [months], or never with 0. */
    data class Someday(val months: Int) : TaskDecision
    data object Done : TaskDecision
    data object Delete : TaskDecision
}

/** Why a task needs a decision. */
enum class DecisionReason { OVERDUE, SOMEDAY_BACK, UNDATED }

/** Which tasks would be forgotten without a decision, and what each decision writes. */
object DecisionTasks {
    const val SOMEDAY_TAG = "#someday"
    const val DEFAULT_OVERDUE_DAYS = 7
    const val MAX_OVERDUE_DAYS = 30
    const val DEFAULT_SOMEDAY_MONTHS = 3
    const val MAX_SOMEDAY_MONTHS = 24

    /** Tasks asked about in one go. */
    const val ROUND_SIZE = 10

    /** A new task without a date gets this long before it is asked about. */
    private const val UNDATED_GRACE_DAYS = 3L

    private val somedayRegex = Regex("""(^|\s)$SOMEDAY_TAG(?=\s|$)""", RegexOption.IGNORE_CASE)
    private val blockIdRegex = Regex("""\s\^[A-Za-z0-9-]+\s*$""")

    fun isSomeday(todo: Todo): Boolean = somedayRegex.containsMatchIn(todo.text)

    /** Null when the open task [todo] needs no decision on [today]. */
    fun reasonFor(todo: Todo, today: LocalDate, overdueDays: Int): DecisionReason? {
        if (todo.isDone) return null
        val day = CalendarAgenda.dateOf(todo)
        // Put off: nothing to decide until the day it comes back.
        if (isSomeday(todo)) return if (day != null && day <= today) DecisionReason.SOMEDAY_BACK else null
        if (day != null) return if (day < today.minusDays(overdueDays.toLong())) DecisionReason.OVERDUE else null
        // A subtask without a date goes with its parent.
        if (todo.indentLevel > 0) return null
        if (TodoDates.parseDate(todo.startDate)?.isAfter(today) == true) return null
        val created = TodoDates.parseDate(todo.createdDate) ?: return DecisionReason.UNDATED
        return if (created <= today.minusDays(UNDATED_GRACE_DAYS)) DecisionReason.UNDATED else null
    }

    /** Dated tasks first, the oldest on top; then the undated ones, those of unknown age last. */
    fun <T> sorted(items: List<T>, todoOf: (T) -> Todo): List<T> = items.sortedWith(
        compareBy<T> { CalendarAgenda.dateOf(todoOf(it)) == null }
            .thenBy { CalendarAgenda.dateOf(todoOf(it)) ?: TodoDates.parseDate(todoOf(it).createdDate) ?: LocalDate.MAX },
    )

    /** "This week": Saturday; on the weekend itself Sunday. */
    fun thisWeek(today: LocalDate): LocalDate =
        if (today.dayOfWeek == DayOfWeek.SATURDAY) today.plusDays(1) else today.with(
            TemporalAdjusters.nextOrSame(if (today.dayOfWeek == DayOfWeek.SUNDAY) DayOfWeek.SUNDAY else DayOfWeek.SATURDAY),
        )

    /**
     * The lines after [decision] on the open task [expected], or null when that task is no longer
     * there as it was shown.
     */
    fun apply(
        lines: List<String>,
        expected: Todo,
        decision: TaskDecision,
        now: LocalDateTime,
        tasksPlugin: Boolean,
        markers: TaskMarkers = TaskMarkers.Default,
    ): List<String>? {
        val todo = MarkdownParser.parse(lines, markers)
            .filter { it.copy(id = expected.id, lineIndex = expected.lineIndex, taskId = expected.taskId) == expected }
            .minByOrNull { kotlin.math.abs(it.lineIndex - expected.lineIndex) } ?: return null
        return when (decision) {
            TaskDecision.Done -> MarkdownParser.tryToggleLine(lines, todo.lineIndex, tasksPlugin, now.toLocalDate(), markers)
            TaskDecision.Delete -> MarkdownParser.tryDeleteTodoWithSubtasks(lines, todo.lineIndex)
            is TaskDecision.MoveTo -> write(lines, todo, withoutSomeday(todo.text), movedTo(todo, decision.day, now), markers)
            is TaskDecision.Someday -> {
                val back = decision.months.takeIf { it > 0 }?.let { now.toLocalDate().plusMonths(it.toLong()).toString() }
                val meta = metaOf(todo).copy(dueDate = null, reminder = null, startDate = null, scheduledDate = back)
                write(lines, todo, withSomeday(todo.text), meta, markers)
            }
        }
    }

    private fun write(lines: List<String>, todo: Todo, text: String, meta: MarkdownParser.TasksMeta, markers: TaskMarkers) =
        MarkdownParser.editTodo(lines, todo.lineIndex, text, meta, enableTasksPlugin = true, markers = markers)

    /**
     * The date that makes the task's day moves to [day]: 📅, else ⏰, else ⏳. A ⏰ next to a 📅 or ⏳
     * keeps its time and its distance, within today and [day].
     */
    private fun movedTo(todo: Todo, day: LocalDate, now: LocalDateTime): MarkdownParser.TasksMeta {
        val meta = metaOf(todo)
        val oldDay = CalendarAgenda.dateOf(todo) ?: return meta.copy(scheduledDate = day.toString())
        val today = now.toLocalDate()
        val reminder = TodoDates.parseReminder(todo.reminder)?.let { old ->
            val distance = ChronoUnit.DAYS.between(oldDay, old.toLocalDate())
            val moved = day.plusDays(distance).coerceAtLeast(today).coerceAtMost(maxOf(day, today)).atTime(old.toLocalTime())
            // A time that has passed today would ring at once: the next full hour, unless the task
            // repeats, as the next one would inherit that hour.
            val nextHour = now.truncatedTo(ChronoUnit.HOURS).plusHours(1)
            if (moved <= now && todo.recurrence.isNullOrBlank() && nextHour.toLocalDate() == today) nextHour else moved
        }
        return meta.copy(
            dueDate = if (todo.dueDate != null) day.toString() else null,
            reminder = reminder?.let(MarkdownParser::formatReminder) ?: todo.reminder,
            scheduledDate = if (todo.dueDate == null && todo.scheduledDate != null) day.toString() else todo.scheduledDate,
        )
    }

    private fun metaOf(todo: Todo) = MarkdownParser.TasksMeta(
        dueDate = todo.dueDate,
        startDate = todo.startDate,
        scheduledDate = todo.scheduledDate,
        completionDate = todo.completionDate,
        createdDate = todo.createdDate,
        priority = todo.priority,
        recurrence = todo.recurrence,
        onCompletion = todo.onCompletion,
        reminder = todo.reminder,
    )

    private fun withoutSomeday(text: String): String =
        somedayRegex.replace(text, "").trim().ifEmpty { text }

    private fun withSomeday(text: String): String {
        if (somedayRegex.containsMatchIn(text)) return text
        // An Obsidian block id only works at the end of the text.
        val blockId = blockIdRegex.find(text) ?: return "${text.trimEnd()} $SOMEDAY_TAG"
        return text.substring(0, blockId.range.first).trimEnd() + " $SOMEDAY_TAG" + blockId.value.trimEnd()
    }
}
