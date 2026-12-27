package com.isotjs.todosian.notifications

import com.isotjs.todosian.data.settings.ReminderRepeat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

class DayReminderPlannerTest {
    private val day = LocalDate.of(2026, 12, 28)
    private val seven = LocalTime.of(7, 0)

    private fun candidate(
        date: LocalDate? = day,
        time: LocalTime = seven,
        own: Boolean = false,
        fromProfile: List<ReminderCandidate> = emptyList(),
    ) = DayReminderPlanner.candidate("file", "Water plants", 2, null, date, time, own, fromProfile)

    private fun plan(
        now: LocalDateTime,
        notified: Map<String, LocalDateTime> = emptyMap(),
        planned: Set<String> = emptySet(),
        repeat: ReminderRepeat = ReminderRepeat.OFF,
        time: LocalTime = seven,
    ) = TaskReminderPlanner.plan(listOf(candidate(time = time)!!), now, notified, repeat, planned)

    private val key = TaskReminderPlanner.keyOf(candidate()!!)

    @Test
    fun remindsOnTheDayAtTheChosenTime() {
        assertEquals(day.atTime(7, 0), plan(day.minusDays(1).atTime(20, 0)).single().triggerAt)
    }

    @Test
    fun noDateOrOwnReminderGivesNone() {
        assertNull(candidate(date = null))
        assertNull(candidate(own = true))
    }

    @Test
    fun profileReminderOnTheSameDayWins() {
        fun profile(at: LocalDateTime) = listOf(ReminderCandidate("file", "Water plants", at, 2, fromProfile = true))
        assertNull(candidate(fromProfile = profile(day.atTime(9, 0))))
        assertEquals(day.atTime(seven), candidate(fromProfile = profile(day.minusDays(1).atTime(18, 0)))?.reminder)
    }

    @Test
    fun taskAddedLaterThatDayDoesNotRingAtOnce() {
        assertTrue(plan(day.atTime(12, 0)).isEmpty())
    }

    @Test
    fun plannedReminderMissedWhileOffStillComes() {
        val now = day.atTime(9, 0)
        assertEquals(now, plan(now, planned = setOf(key)).single().triggerAt)
    }

    @Test
    fun anotherTimeDoesNotRemindTwiceThatDay() {
        val shown = mapOf(key to day.atTime(7, 0))
        assertTrue(plan(day.atTime(7, 30), notified = shown, planned = setOf(key), time = LocalTime.of(8, 0)).isEmpty())
    }

    @Test
    fun remindAgainDoesNotApply() {
        val shown = mapOf(key to day.atTime(7, 0))
        assertTrue(plan(day.atTime(7, 30), notified = shown, repeat = ReminderRepeat.HOURLY).isEmpty())
    }

    private fun at(line: Int, text: String, date: LocalDate = day) =
        DayReminderPlanner.candidate("file", text, line, null, date, seven, hasOwnReminder = false)!!

    @Test
    fun taskAndItsSubtasksOfTheDayRemindOnce() {
        val ancestors = mapOf(1 to listOf(0), 2 to listOf(1, 0), 3 to listOf(0))
        val merged = DayReminderPlanner.merge(
            listOf(at(0, "Party"), at(1, "Invite"), at(2, "Write cards"), at(3, "Clean up", day.plusDays(1))),
        ) { ancestors[it].orEmpty() }
        assertEquals(listOf("Party", "Clean up"), merged.map { it.text })
        assertEquals(listOf("Invite", "Write cards"), merged.first().steps)
        assertTrue(merged.last().steps.isEmpty())
    }

    @Test
    fun aSubtaskWithATimeKeepsItsOwnReminder() {
        val timed = ReminderCandidate("file", "Invite", day.atTime(7, 0), 1)
        val candidates = listOf(at(0, "Party"), timed)
        assertEquals(candidates, DayReminderPlanner.merge(candidates) { if (it == 1) listOf(0) else emptyList() })
    }
}
