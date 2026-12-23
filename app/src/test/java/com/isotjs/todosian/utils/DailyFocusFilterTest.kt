package com.isotjs.todosian.utils

import com.isotjs.todosian.data.model.Todo
import com.isotjs.todosian.data.settings.DailyFocusMode
import com.isotjs.todosian.data.settings.DailyFocusRange
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DailyFocusFilterTest {
    private fun todo(due: String?) = Todo(id = "", text = "x", isDone = false, lineIndex = 0, dueDate = due)

    private fun pick(range: DailyFocusRange, today: String, vararg due: String?) =
        due.map { todo(it) }.filter { DailyFocusFilter.matches(it, range, today) }.map { it.dueDate }

    @Test
    fun modesPickTheirDueDates() {
        val today = "2026-11-21"
        fun pick(mode: DailyFocusMode) = pick(DailyFocusRange(mode), today, "2026-11-20", today, "2026-11-22", null)
        assertEquals(listOf(today), pick(DailyFocusMode.TODAY))
        assertEquals(listOf("2026-11-20"), pick(DailyFocusMode.OVERDUE))
        assertEquals(listOf("2026-11-20", today), pick(DailyFocusMode.TODAY_AND_OVERDUE))
    }

    @Test
    fun tasksWithoutDueDateCountByReminderThenScheduledDate() {
        val today = "2026-11-21"
        fun matches(todo: Todo) = DailyFocusFilter.matches(todo, DailyFocusRange(DailyFocusMode.TODAY), today)
        assertEquals(true, matches(todo(null).copy(reminder = "2026-11-21 08:00")))
        assertEquals(true, matches(todo(null).copy(scheduledDate = today)))
        assertEquals(false, matches(todo(null).copy(reminder = "2026-11-22 08:00", scheduledDate = today)))
        // The due date decides when there is one, as in the calendar.
        assertEquals(false, matches(todo("2026-11-25").copy(reminder = "2026-11-21 08:00")))
    }

    @Test
    fun limitedOverdueStopsAfterTheChosenDays() {
        // Across the turn of the year; day 3 still counts, day 4 does not.
        val picked = pick(
            DailyFocusRange(DailyFocusMode.TODAY_AND_OVERDUE, maxOverdueDays = 3),
            "2027-01-02",
            "2026-12-29", "2026-12-30", "2027-01-01", "2027-01-02", "2027-01-03", null,
        )
        assertEquals(listOf("2026-12-30", "2027-01-01", "2027-01-02"), picked)
    }

    @Test
    fun storedRangeKeepsOldChoicesAndRejectsUnknownOnes() {
        assertEquals(
            DailyFocusRange(DailyFocusMode.TODAY_AND_OVERDUE, maxOverdueDays = null),
            DailyFocusRange.fromStored("TODAY_AND_OVERDUE", null),
        )
        listOf(DailyFocusRange(DailyFocusMode.TODAY_AND_OVERDUE), DailyFocusRange(DailyFocusMode.TODAY_AND_OVERDUE, 7)).forEach {
            assertEquals(it, DailyFocusRange.fromStored(it.mode.name, it.storedOverdueDays))
        }
        assertNull(DailyFocusRange.fromStored(null, 5))
        assertNull(DailyFocusRange.fromStored("SOMETHING", 5))
    }
}
