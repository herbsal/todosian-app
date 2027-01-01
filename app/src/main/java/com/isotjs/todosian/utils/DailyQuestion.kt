package com.isotjs.todosian.utils

import com.isotjs.todosian.data.model.Todo
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.temporal.TemporalAdjusters

/** The answers a question of the day can offer; a notification has room for three. */
enum class QuestionAnswer { TODAY, TOMORROW, THIS_WEEK, NEXT_WEEK, SOMEDAY, SKIP }

/**
 * The question of the day: a few tasks that need a decision (see [DecisionTasks]) are asked about in
 * a notification, one after the other.
 */
object DailyQuestion {
    const val DEFAULT_COUNT = 3
    const val MAX_COUNT = 5

    /** A task that was asked about and not decided on rests this long. */
    const val REST_DAYS = 7L

    /** From then on "today" is no longer offered. */
    private val AFTERNOON: LocalTime = LocalTime.of(15, 0)

    /** Tells a task apart in all notes; its dates do not count, so a moved task still rests. */
    fun keyOf(note: String, text: String): String = NewTasks.keyOf("$note\n$text")

    fun answersFor(todo: Todo, today: LocalDate, time: LocalTime): List<QuestionAnswer> {
        val soon = if (time < AFTERNOON) QuestionAnswer.TODAY else QuestionAnswer.TOMORROW
        val soonDay = if (soon == QuestionAnswer.TODAY) today else today.plusDays(1)
        // On a Friday evening "this week" would be tomorrow once more.
        val week = if (DecisionTasks.thisWeek(today) > soonDay) QuestionAnswer.THIS_WEEK else QuestionAnswer.NEXT_WEEK
        // "Someday" would end the repetition of a repeating task.
        val later = when {
            todo.recurrence.isNullOrBlank() -> QuestionAnswer.SOMEDAY
            SkipRepetition.target(todo, today) != null -> QuestionAnswer.SKIP
            else -> null
        }
        return listOfNotNull(soon, week, later)
    }

    /** What [answer] means on the day it is given, which may be a day after the question. */
    fun decisionFor(answer: QuestionAnswer, today: LocalDate, somedayMonths: Int): TaskDecision = when (answer) {
        QuestionAnswer.TODAY -> TaskDecision.MoveTo(today)
        QuestionAnswer.TOMORROW -> TaskDecision.MoveTo(today.plusDays(1))
        QuestionAnswer.THIS_WEEK -> TaskDecision.MoveTo(DecisionTasks.thisWeek(today))
        QuestionAnswer.NEXT_WEEK -> TaskDecision.MoveTo(nextWeek(today))
        QuestionAnswer.SOMEDAY -> TaskDecision.Someday.inMonths(somedayMonths, today)
        QuestionAnswer.SKIP -> TaskDecision.Act(TaskAction.Skip)
    }

    /** The Saturday of next week. */
    private fun nextWeek(today: LocalDate): LocalDate =
        today.with(TemporalAdjusters.next(DayOfWeek.MONDAY)).with(TemporalAdjusters.next(DayOfWeek.SATURDAY))

    /** The [items] that may be asked about on [today]; [asked] holds the day each task was last asked about. */
    fun <T> open(items: List<T>, keyOf: (T) -> String, asked: Map<String, LocalDate>, today: LocalDate): List<T> =
        items.distinctBy(keyOf).filter { item -> asked[keyOf(item)]?.let { it <= today.minusDays(REST_DAYS) } ?: true }

    /** [asked] without the tasks that have rested. */
    fun stillResting(asked: Map<String, LocalDate>, today: LocalDate): Map<String, LocalDate> =
        asked.filterValues { it > today.minusDays(REST_DAYS) }
}
