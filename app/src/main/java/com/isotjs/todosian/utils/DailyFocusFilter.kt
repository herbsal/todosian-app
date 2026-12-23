package com.isotjs.todosian.utils

import com.isotjs.todosian.data.model.Todo
import com.isotjs.todosian.data.settings.DailyFocusMode
import com.isotjs.todosian.data.settings.DailyFocusRange
import java.time.LocalDate

/** Which tasks the daily focus shows; shared by the daily focus screen, its badge and the widget. */
internal object DailyFocusFilter {
    /**
     * The day a task counts for, as in the calendar: its due date, else the day of its ⏰, else its
     * scheduled date; null when it has none of them.
     */
    fun dayOf(todo: Todo): String? = CalendarAgenda.dateOf(todo)?.toString()

    /** [today] as ISO date (yyyy-MM-dd), compared with the task's day as text. */
    fun matches(todo: Todo, range: DailyFocusRange, today: String): Boolean {
        val due = dayOf(todo) ?: return false
        return when (range.mode) {
            DailyFocusMode.TODAY -> due == today
            DailyFocusMode.TODAY_AND_OVERDUE -> due <= today && (
                range.maxOverdueDays == null || due == today ||
                    due >= LocalDate.parse(today).minusDays(range.maxOverdueDays.toLong()).toString()
                )
            DailyFocusMode.OVERDUE -> due < today
        }
    }
}
