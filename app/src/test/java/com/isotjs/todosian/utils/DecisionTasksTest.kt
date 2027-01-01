package com.isotjs.todosian.utils

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime

class DecisionTasksTest {
    // A Wednesday.
    private val now = LocalDateTime.of(2026, 12, 23, 15, 20)
    private val today = now.toLocalDate()

    private fun reason(line: String, overdueDays: Int = 7) =
        DecisionTasks.reasonFor(MarkdownParser.parse(listOf(line)).single(), today, overdueDays)

    private fun decide(line: String, decision: TaskDecision): String? =
        DecisionTasks.apply(listOf(line), MarkdownParser.parse(listOf(line)).single(), decision, now, tasksPlugin = true)?.joinToString("\n")

    private val saturday = TaskDecision.MoveTo(LocalDate.of(2026, 12, 26))

    @Test
    fun overdueTasksCountAfterTheChosenDays() {
        assertNull(reason("- [ ] Task 📅 2026-12-16"))
        assertEquals(DecisionReason.OVERDUE, reason("- [ ] Task 📅 2026-12-15"))
        assertEquals(DecisionReason.OVERDUE, reason("- [ ] Task ⏰ 2026-12-15 08:00"))
        assertEquals(DecisionReason.OVERDUE, reason("- [ ] Task ⏳ 2026-12-15"))
        assertNull(reason("- [ ] Task 📅 2026-12-15", overdueDays = 14))
        assertNull(reason("- [x] Task 📅 2026-12-01"))
    }

    @Test
    fun undatedTasksCountAfterThreeDays() {
        assertEquals(DecisionReason.UNDATED, reason("- [ ] Task"))
        assertEquals(DecisionReason.UNDATED, reason("- [ ] Task ➕ 2026-12-20"))
        assertNull(reason("- [ ] Task ➕ 2026-12-21"))
        assertNull(reason("- [ ] Task 🛫 2027-01-05"))
        assertNull(reason("  - [ ] Subtask"))
    }

    @Test
    fun somedayTasksStayAwayUntilTheirDay() {
        assertNull(reason("- [ ] Task #someday"))
        assertNull(reason("- [ ] Task #someday ⏳ 2027-03-23"))
        assertEquals(DecisionReason.SOMEDAY_BACK, reason("- [ ] Task #someday ⏳ 2026-12-23"))
        // Another tag that only starts the same way.
        assertEquals(DecisionReason.UNDATED, reason("- [ ] Task #someday-list"))
    }

    @Test
    fun oldestDatedFirstThenUndated() {
        val todos = MarkdownParser.parse(
            listOf("- [ ] a", "- [ ] b ➕ 2026-12-01", "- [ ] c 📅 2026-12-10", "- [ ] d ⏳ 2026-11-01"),
        )
        assertEquals(listOf("d", "c", "b", "a"), DecisionTasks.sorted(todos) { it }.map { it.text })
    }

    @Test
    fun thisWeekIsSaturdayAndSundayOnTheWeekend() {
        assertEquals(LocalDate.of(2026, 12, 26), DecisionTasks.thisWeek(today))
        assertEquals(LocalDate.of(2026, 12, 26), DecisionTasks.thisWeek(LocalDate.of(2026, 12, 25)))
        assertEquals(LocalDate.of(2026, 12, 27), DecisionTasks.thisWeek(LocalDate.of(2026, 12, 26)))
        assertEquals(LocalDate.of(2026, 12, 27), DecisionTasks.thisWeek(LocalDate.of(2026, 12, 27)))
    }

    @Test
    fun movingSetsScheduledOrMovesTheTasksOwnDate() {
        assertEquals("- [ ] Task #home ➕ 2026-12-01 ⏳ 2026-12-26", decide("- [ ] Task #home ➕ 2026-12-01", saturday))
        assertEquals("- [ ] Task 📅 2026-12-26 🔺", decide("- [ ] Task 📅 2026-12-01 🔺", saturday))
        assertEquals("- [ ] Task ⏳ 2026-12-26", decide("- [ ] Task ⏳ 2026-12-01", saturday))
        assertEquals("- [ ] Task ⏳ 2026-12-26", decide("- [ ] Task #someday ⏳ 2026-12-23", saturday))
    }

    @Test
    fun reminderMovesAlongAndKeepsItsTime() {
        assertEquals("- [ ] Task ⏰ 2026-12-26 08:00", decide("- [ ] Task ⏰ 2026-12-01 08:00", saturday))
        // One day ahead stays one day ahead.
        assertEquals("- [ ] Task ⏰ 2026-12-25 18:00 📅 2026-12-26", decide("- [ ] Task ⏰ 2026-11-30 18:00 📅 2026-12-01", saturday))
        assertEquals("- [ ] Task ⏰ 2026-12-23 18:00", decide("- [ ] Task ⏰ 2026-12-01 18:00", TaskDecision.MoveTo(today)))
        // 08:00 has passed today.
        assertEquals("- [ ] Task ⏰ 2026-12-23 16:00", decide("- [ ] Task ⏰ 2026-12-01 08:00", TaskDecision.MoveTo(today)))
    }

    @Test
    fun somedayReplacesTheDates() {
        assertEquals(
            "- [ ] Task #home #someday ➕ 2026-11-01 ⏳ 2027-03-23",
            decide("- [ ] Task #home ⏰ 2026-12-01 08:00 ➕ 2026-11-01 📅 2026-12-01", TaskDecision.Someday.inMonths(3, today)),
        )
        assertEquals("- [ ] Task #someday", decide("- [ ] Task", TaskDecision.Someday.inMonths(0, today)))
        assertEquals("- [ ] Task #someday ⏳ 2027-01-23", decide("- [ ] Task #someday ⏳ 2026-12-23", TaskDecision.Someday.inMonths(1, today)))
        assertEquals("- [ ] Task #someday ^abc", decide("- [ ] Task ^abc", TaskDecision.Someday.inMonths(0, today)))
    }

    @Test
    fun somedayComesBackAfterWeeksOrMonths() {
        val twoWeeks = TaskDecision.Someday(SomedayUnit.WEEKS.after(today, 2))
        assertEquals("- [ ] Task #someday ⏳ 2027-01-06", decide("- [ ] Task", twoWeeks))
        assertEquals(LocalDate.of(2027, 2, 28), SomedayUnit.MONTHS.after(LocalDate.of(2027, 1, 31), 1))
        assertEquals(TaskDecision.Someday(null), TaskDecision.Someday.inMonths(0, today))
    }

    @Test
    fun onlyTheTaskThatWasShownIsChanged() {
        val shown = MarkdownParser.parse(listOf("- [ ] Task")).single()
        val lines = listOf("# List", "", "- [ ] Task 📅 2027-01-01", "- [ ] Task", "Text")
        assertEquals(
            listOf("# List", "", "- [ ] Task 📅 2027-01-01", "Text"),
            DecisionTasks.apply(lines, shown, TaskDecision.Delete, now, tasksPlugin = true),
        )
        assertNull(DecisionTasks.apply(listOf("- [ ] Task 📅 2027-01-01"), shown, saturday, now, tasksPlugin = true))
        assertNull(DecisionTasks.apply(listOf("- [x] Task"), shown, saturday, now, tasksPlugin = true))
    }
}
