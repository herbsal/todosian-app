package com.isotjs.todosian.utils

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class RoutineHistoryTest {
    private val last = LocalDate.of(2026, 3, 9)

    /** Done days, the latest first, with [gaps] days between them. */
    private fun days(vararg gaps: Long): List<LocalDate> = gaps.runningFold(last) { day, gap -> day.minusDays(gap) }

    private fun suggest(rule: String, vararg gaps: Long) = RoutineHistory.suggest(rule, days(*gaps))?.text

    @Test
    fun readsTheDaysFromFinishedLinesOfTheSameTask() {
        val tree = TaskTree(
            MarkdownParser.parse(
                listOf(
                    "- [ ] Clean filter 🔁 every month 📅 2026-04-01",
                    "- [x] Clean filter 🔁 every month 📅 2026-01-01 ✅ 2026-01-03",
                    "- [x] Clean filter 🔁 every month 📅 2026-02-01 ✅ 2026-02-05",
                    "- [-] Clean filter 🔁 every month 📅 2026-03-01 ❌ 2026-03-01",
                    "- [x] Mow lawn 🔁 every month ✅ 2026-02-20",
                    "- [ ] Paint fence 📅 2026-04-01",
                ),
            ),
        )
        assertEquals(listOf("2026-02-05", "2026-01-03"), RoutineHistory.daysOf(tree.todos[0], tree).map { it.toString() })
        assertTrue(RoutineHistory.daysOf(tree.todos[1], tree).isEmpty())
        assertTrue(RoutineHistory.daysOf(tree.todos[5], tree).isEmpty())
    }

    @Test
    fun suggestsTheRealRhythm() {
        assertEquals("every 6 weeks when done", suggest("every month when done", 42, 40, 44))
        assertEquals("every 10 days", suggest("every week on Monday", 10, 9, 11))
        assertEquals("every week", suggest("every day", 7, 7, 7))
        assertEquals("every 3 months", suggest("every month on the 1st", 90, 92, 91))
    }

    @Test
    fun oneLongBreakDoesNotCount() {
        assertNull(suggest("every week", 7, 60, 7, 8))
    }

    @Test
    fun staysQuietWithoutAClearDifference() {
        assertNull(suggest("every week", 8, 8, 7))
        assertNull(suggest("every week", 14, 14))
        assertNull(suggest("every week on Monday, Friday", 14, 14, 14))
        assertNull(suggest("every weekday", 14, 14, 14))
        assertNull(RoutineHistory.suggest(null, days(14, 14, 14)))
    }
}
