package com.isotjs.todosian.ui.widget

import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import com.isotjs.todosian.data.model.Todo
import com.isotjs.todosian.data.settings.DailyFocusMode
import com.isotjs.todosian.data.settings.DailyFocusRange
import com.isotjs.todosian.utils.DailyFocusFilter
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/**
 * What a daily focus widget shows. Open tasks due today, overdue ones and completed ones are chosen
 * separately; all three go by the day a task is due, not by the day it was completed.
 */
internal data class WidgetFocus(
    val today: Boolean = true,
    /** Open tasks at most this many days overdue; [OFF] for none, [NO_LIMIT] for all. */
    val overdueDays: Int = OFF,
    /** Completed tasks due today or at most this many days before; [OFF] for none, [NO_LIMIT] for all. */
    val doneDays: Int = 0,
) {
    val showsAnything: Boolean get() = today || overdueDays != OFF || doneDays != OFF

    /** The part for open tasks as a range of the daily focus; null when only completed ones are shown. */
    val openRange: DailyFocusRange?
        get() = when {
            overdueDays == OFF -> DailyFocusRange(DailyFocusMode.TODAY).takeIf { today }
            else -> DailyFocusRange(
                mode = if (today) DailyFocusMode.TODAY_AND_OVERDUE else DailyFocusMode.OVERDUE,
                maxOverdueDays = overdueDays.takeIf { it != NO_LIMIT },
            )
        }

    fun matches(todo: Todo, today: LocalDate): Boolean {
        val day = DailyFocusFilter.dayOf(todo)?.let(LocalDate::parse) ?: return false
        val daysAgo = ChronoUnit.DAYS.between(day, today)
        return when {
            daysAgo < 0 -> false
            // Given up is not something achieved.
            todo.isCancelled -> false
            todo.isDone -> daysAgo <= doneDays
            daysAgo == 0L -> this.today
            else -> daysAgo <= overdueDays
        }
    }

    fun writeTo(prefs: MutablePreferences) {
        removeFrom(prefs)
        prefs[KEY_FOCUS_TODAY] = today
        prefs[KEY_FOCUS_OVERDUE_DAYS] = overdueDays
        prefs[KEY_FOCUS_DONE_DAYS] = doneDays
    }

    companion object {
        const val OFF = -1
        const val NO_LIMIT = Int.MAX_VALUE

        fun of(range: DailyFocusRange, doneDays: Int): WidgetFocus = WidgetFocus(
            today = range.mode != DailyFocusMode.OVERDUE,
            overdueDays = when (range.mode) {
                DailyFocusMode.TODAY -> OFF
                DailyFocusMode.TODAY_AND_OVERDUE -> range.maxOverdueDays ?: NO_LIMIT
                DailyFocusMode.OVERDUE -> NO_LIMIT
            },
            doneDays = doneDays,
        )

        fun from(prefs: Preferences): WidgetFocus? {
            val today = prefs[KEY_FOCUS_TODAY] ?: return fromSingleRange(prefs)
            return WidgetFocus(today, prefs[KEY_FOCUS_OVERDUE_DAYS] ?: OFF, prefs[KEY_FOCUS_DONE_DAYS] ?: OFF)
        }

        /** Widgets set up before the three parts were separate: completed tasks shared the range. */
        private fun fromSingleRange(prefs: Preferences): WidgetFocus? {
            val range = DailyFocusRange.fromStored(prefs[KEY_SELECTED_FOCUS_MODE], prefs[KEY_SELECTED_FOCUS_OVERDUE_DAYS])
                ?: return null
            val focus = of(range, doneDays = OFF)
            val showCompleted = prefs[KEY_SHOW_COMPLETED] ?: true
            return if (showCompleted) focus.copy(doneDays = focus.overdueDays.coerceAtLeast(0)) else focus
        }

        fun removeFrom(prefs: MutablePreferences) {
            prefs.remove(KEY_SELECTED_FOCUS_MODE)
            prefs.remove(KEY_SELECTED_FOCUS_OVERDUE_DAYS)
            prefs.remove(KEY_FOCUS_TODAY)
            prefs.remove(KEY_FOCUS_OVERDUE_DAYS)
            prefs.remove(KEY_FOCUS_DONE_DAYS)
        }
    }
}
