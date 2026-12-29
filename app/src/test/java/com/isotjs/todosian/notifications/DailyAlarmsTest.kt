package com.isotjs.todosian.notifications

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.DayOfWeek
import java.time.ZoneId
import java.time.ZonedDateTime

class DailyAlarmsTest {
    // A Sunday.
    private val now = ZonedDateTime.of(2026, 12, 27, 18, 0, 0, 0, ZoneId.of("Europe/Berlin"))

    private fun next(hour: Int, minute: Int, day: DayOfWeek? = null) =
        DailyAlarms.nextTrigger(hour, minute, day, now).toLocalDateTime().toString()

    @Test
    fun dailyAlarmsRingTodayOrTomorrow() {
        assertEquals("2026-12-27T18:01", next(18, 1))
        assertEquals("2026-12-28T18:00", next(18, 0))
    }

    @Test
    fun weeklyAlarmsRingOnTheirDay() {
        assertEquals("2026-12-27T20:00", next(20, 0, DayOfWeek.SUNDAY))
        assertEquals("2027-01-03T18:00", next(18, 0, DayOfWeek.SUNDAY))
        assertEquals("2027-01-01T09:00", next(9, 0, DayOfWeek.FRIDAY))
    }
}
