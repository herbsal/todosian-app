package com.isotjs.todosian.utils

import com.isotjs.todosian.data.model.Todo
import java.time.LocalDate

/** The past seven days and the next seven, as the weekly review shows them. */
data class WeekReview<T>(
    /** Finished in the past seven days, the latest first. */
    val done: List<T>,
    /** Open, and their day has passed in the past week; older ones wait for a decision. */
    val leftOver: List<T>,
    /** Open tasks of the next seven days, by day. */
    val ahead: Map<LocalDate, List<T>>,
) {
    val aheadCount: Int get() = ahead.values.sumOf { it.size }

    val isEmpty: Boolean get() = done.isEmpty() && leftOver.isEmpty() && ahead.isEmpty()

    companion object {
        private const val DAYS = 7L

        /** [parentOf] gives the task a subtask belongs to: finished together, they count as one. */
        fun <T> of(items: List<T>, today: LocalDate, todoOf: (T) -> Todo, parentOf: (T) -> Todo?): WeekReview<T> {
            fun doneOn(todo: Todo): LocalDate? = TodoDates.parseDate(todo.completionDate)
                ?.takeIf { todo.isDone && !todo.isCancelled && it > today.minusDays(DAYS) && it <= today }

            val done = items
                .mapNotNull { item -> doneOn(todoOf(item))?.let { it to item } }
                .filter { (_, item) -> parentOf(item)?.let(::doneOn) == null }
                .sortedByDescending { it.first }
                .map { it.second }
            val open = items.filterNot { todoOf(it).isDone }
                .mapNotNull { item -> CalendarAgenda.dateOf(todoOf(item))?.let { it to item } }
                .sortedBy { it.first }
            return WeekReview(
                done = done,
                leftOver = open.filter { (day, _) -> day < today && day >= today.minusDays(DAYS) }.map { it.second },
                ahead = open.filter { (day, _) -> day > today && day <= today.plusDays(DAYS) }.groupBy({ it.first }, { it.second }),
            )
        }
    }
}
