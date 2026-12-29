package com.isotjs.todosian.utils

import com.isotjs.todosian.data.model.Todo
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.abs
import kotlin.math.roundToInt

/** When a repeating task was done before, read from its finished lines (✅) in the same list. */
object RoutineHistory {
    /** Times listed in the edit sheet. */
    const val SHOWN_TIMES = 5

    private const val MIN_TIMES = 4

    /** Gaps looked at for a suggestion, so an old habit does not count forever. */
    private const val RECENT_GAPS = 8
    private const val TOLERANCE = 0.25
    private const val WEEK = 7.0
    private const val MONTH = 30.44
    private const val YEAR = 365.25

    /** The days each text was done on, the latest first. */
    fun daysByText(todos: List<Todo>): Map<String, List<LocalDate>> =
        todos.filter { it.isDone && !it.isCancelled && !it.recurrence.isNullOrBlank() }
            .groupBy({ it.text }, { TodoDates.parseDate(it.completionDate) })
            .mapValues { (_, days) -> days.filterNotNull().distinct().sortedDescending() }
            .filterValues { it.isNotEmpty() }

    /** The days the open repeating task [todo] was done on, the latest first. */
    fun daysOf(todo: Todo, tree: TaskTree): List<LocalDate> =
        if (todo.isDone || todo.recurrence.isNullOrBlank()) emptyList() else tree.doneDays[todo.text].orEmpty()

    /**
     * A rule that fits how often the task is really done, given the [days] it was done on, the latest
     * first. Null when [recurrence] fits well enough, or when it names several days of the week.
     */
    fun suggest(recurrence: String?, days: List<LocalDate>): RecurrenceRule? {
        if (days.size < MIN_TIMES) return null
        val rule = RecurrenceRule.parse(recurrence) ?: return null
        val planned = daysBetween(rule) ?: return null
        // The one in the middle: a single long break says nothing about the usual rhythm.
        val gaps = days.zipWithNext { later, earlier -> ChronoUnit.DAYS.between(earlier, later) }.take(RECENT_GAPS).sorted()
        val real = (gaps[(gaps.size - 1) / 2] + gaps[gaps.size / 2]) / 2.0
        if (abs(real - planned) <= planned * TOLERANCE) return null
        val suggested = ruleFor(real).copy(whenDone = rule.whenDone)
        return suggested.takeIf { it.frequency != rule.frequency || it.interval != rule.interval }
    }

    private fun daysBetween(rule: RecurrenceRule): Double? = when (rule.frequency) {
        RecurrenceFrequency.DAILY -> rule.interval.toDouble()
        RecurrenceFrequency.WEEKDAYS -> null
        RecurrenceFrequency.WEEKLY -> (rule.interval * WEEK).takeIf { rule.weekdays.size <= 1 }
        RecurrenceFrequency.MONTHLY -> rule.interval * MONTH
        RecurrenceFrequency.YEARLY -> rule.interval * YEAR
    }

    /** The plainest rule for about [days]: "every 10 days", "every 6 weeks", "every 3 months". */
    private fun ruleFor(days: Double): RecurrenceRule {
        fun rule(frequency: RecurrenceFrequency, unit: Double) = RecurrenceRule(frequency, (days / unit).roundToInt().coerceAtLeast(1))
        return when {
            days.roundToInt() == WEEK.toInt() -> rule(RecurrenceFrequency.WEEKLY, WEEK)
            days < 2 * WEEK - 1 -> rule(RecurrenceFrequency.DAILY, 1.0)
            days < 2 * MONTH - WEEK / 2 -> rule(RecurrenceFrequency.WEEKLY, WEEK)
            days < 2 * YEAR - MONTH -> rule(RecurrenceFrequency.MONTHLY, MONTH)
            else -> rule(RecurrenceFrequency.YEARLY, YEAR)
        }
    }
}
