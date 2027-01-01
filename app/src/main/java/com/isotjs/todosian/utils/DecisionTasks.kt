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

    /** Puts the task off; it comes back on [back], or never with null. */
    data class Someday(val back: LocalDate?) : TaskDecision {
        companion object {
            /** Comes back [months] after [today], or never with 0. */
            fun inMonths(months: Int, today: LocalDate) =
                Someday(if (months > 0) SomedayUnit.MONTHS.after(today, months) else null)
        }
    }
    data class Done(val options: CompletionOptions = CompletionOptions()) : TaskDecision
    data object Delete : TaskDecision

    /** Not needed any more, or left out once. */
    data class Act(val action: TaskAction) : TaskDecision
}

/** What the time until a "someday" task comes back is counted in. */
enum class SomedayUnit {
    WEEKS,
    MONTHS,
    ;

    fun after(today: LocalDate, count: Int): LocalDate = when (this) {
        WEEKS -> today.plusWeeks(count.toLong())
        MONTHS -> today.plusMonths(count.toLong())
    }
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

    /**
     * Null when the open task [todo] needs no decision on [today]. [parentOpen]: it is a subtask of an
     * open task. [stepPlanned]: one of its open subtasks has a day, so the task is under way; that
     * subtask is asked about itself once it is overdue.
     */
    fun reasonFor(
        todo: Todo,
        today: LocalDate,
        overdueDays: Int,
        parentOpen: Boolean = todo.indentLevel > 0,
        stepPlanned: Boolean = false,
    ): DecisionReason? {
        if (todo.isDone || stepPlanned) return null
        val day = CalendarAgenda.dateOf(todo)
        // Put off: nothing to decide until the day it comes back.
        if (isSomeday(todo)) return if (day != null && day <= today) DecisionReason.SOMEDAY_BACK else null
        if (day != null) return if (day < today.minusDays(overdueDays.toLong())) DecisionReason.OVERDUE else null
        // A subtask without a date goes with its parent, as long as that one is open.
        if (parentOpen) return null
        if (TodoDates.parseDate(todo.startDate)?.isAfter(today) == true) return null
        val created = TodoDates.parseDate(todo.createdDate) ?: return DecisionReason.UNDATED
        return if (created <= today.minusDays(UNDATED_GRACE_DAYS)) DecisionReason.UNDATED else null
    }

    /** An open subtask of [todo] at any depth has a day and is not put off. */
    fun hasPlannedStep(todo: Todo, tree: TaskTree): Boolean =
        tree.openSubtasksOf(todo).any { CalendarAgenda.dateOf(it) != null && !isSomeday(it) }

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
        val todo = SubtaskPlan.find(MarkdownParser.parse(lines, markers), expected) ?: return null
        return applyTo(lines, todo, decision, now, tasksPlugin, markers)
    }

    /** The lines after [decision] on [todo], which stands in them as it was read. */
    fun applyTo(
        lines: List<String>,
        todo: Todo,
        decision: TaskDecision,
        now: LocalDateTime,
        tasksPlugin: Boolean,
        markers: TaskMarkers = TaskMarkers.Default,
    ): List<String>? = when (decision) {
        is TaskDecision.Done -> TaskCompletion.toggle(lines, todo.lineIndex, tasksPlugin, decision.options, now.toLocalDate(), markers)
        is TaskDecision.Act -> decision.action.apply(lines, todo.lineIndex, tasksPlugin, markers, now.toLocalDate())
        TaskDecision.Delete -> MarkdownParser.tryDeleteTodoWithSubtasks(lines, todo.lineIndex)
        is TaskDecision.MoveTo -> write(lines, todo, withoutSomeday(todo.text), movedTo(todo, decision.day, now), markers)
        is TaskDecision.Someday -> {
            val meta = todo.toMeta().copy(dueDate = null, reminder = null, startDate = null, scheduledDate = decision.back?.toString())
            write(lines, todo, withSomeday(todo.text), meta, markers)
        }
    }

    private fun write(lines: List<String>, todo: Todo, text: String, meta: MarkdownParser.TasksMeta, markers: TaskMarkers) =
        MarkdownParser.editTodo(lines, todo.lineIndex, text, meta, enableTasksPlugin = true, markers = markers)

    /**
     * The date that makes the task's day moves to [day]: 📅, else ⏰, else ⏳. A ⏰ next to a 📅 or ⏳
     * keeps its time and its distance, within today and [day].
     */
    private fun movedTo(todo: Todo, day: LocalDate, now: LocalDateTime): MarkdownParser.TasksMeta {
        val meta = todo.toMeta()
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

    /** [text] without "someday", as when the task is planned after all. */
    fun withoutSomeday(text: String): String =
        somedayRegex.replace(text, "").trim().ifEmpty { text }

    private fun withSomeday(text: String): String {
        if (somedayRegex.containsMatchIn(text)) return text
        // An Obsidian block id only works at the end of the text.
        val blockId = blockIdRegex.find(text) ?: return "${text.trimEnd()} $SOMEDAY_TAG"
        return text.substring(0, blockId.range.first).trimEnd() + " $SOMEDAY_TAG" + blockId.value.trimEnd()
    }
}
