package com.isotjs.todosian.utils

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class QuickListPatternTest {
    private val december = LocalDate.of(2026, 12, 17)
    private val january = LocalDate.of(2027, 1, 3)

    @Test
    fun resolvesYearAndMonthWithSeparatorsInsideBraces() {
        val pattern = "ToDos/Schnelle Notizen/{JJJJ}/{JJJJ_MM} schnelle Notizen"
        assertEquals("ToDos/Schnelle Notizen/2026/2026_12 schnelle Notizen", QuickListPattern.resolve(pattern, december))
        assertEquals("ToDos/Schnelle Notizen/2027/2027_01 schnelle Notizen", QuickListPattern.resolve(pattern, january))
    }

    @Test
    fun acceptsEnglishPlaceholdersAndShortYear() {
        assertEquals("Notes/26-12", QuickListPattern.resolve("Notes/{YY}-{MM}", december))
        assertEquals("Notes/2026/12", QuickListPattern.resolve("Notes/{YYYY}/{MM}", december))
    }

    @Test
    fun normalizesSlashesAndSuffix() {
        assertEquals("A/B 2026", QuickListPattern.resolve(" /A/B {YYYY}.md/ ", december))
        assertEquals("Kleinkram", QuickListPattern.resolve("Kleinkram.md", december))
    }

    @Test
    fun rejectsInvalidPatterns() {
        assertNull(QuickListPattern.resolve("", december))
        assertNull(QuickListPattern.resolve("Notes/{Monat}", december))
        assertNull(QuickListPattern.resolve("Notes/{MM", december))
        assertNull(QuickListPattern.resolve("../Notes/{MM}", december))
        assertNull(QuickListPattern.resolve("Notes//{MM}", december))
        assertNull(QuickListPattern.resolve("Notes/a:b {MM}", december))
        assertFalse(QuickListPattern.isValid("Notes/{YYYYx}"))
    }

    @Test
    fun matcherFindsListsOfAnyMonth() {
        val pattern = "ToDos/Schnelle Notizen/{JJJJ}/{JJJJ_MM} schnelle Notizen"
        assertTrue(QuickListPattern.matches(pattern, "ToDos/Schnelle Notizen/2025/2025_03 schnelle Notizen"))
        assertTrue(QuickListPattern.matches(pattern, "todos/schnelle notizen/2026/2026_12 Schnelle Notizen"))
        assertFalse(QuickListPattern.matches(pattern, "ToDos/Schnelle Notizen/Schnelle Notizen Beschreibung"))
        assertFalse(QuickListPattern.matches(pattern, "ToDos/Inbox"))
        assertFalse(QuickListPattern.matches("Notes (old)/{MM}", "Notes old/12"))
        assertTrue(QuickListPattern.matches("Notes (old)/{MM}", "Notes (old)/12"))
    }

    @Test
    fun finishedPastListsAreOnlyThoseOfEarlierMonthsWithoutOpenTasks() {
        val pattern = "Notes/{YYYY}/{YYYY_MM} quick"
        assertTrue(QuickListPattern.isFinishedPastList(pattern, "Notes/2026/2026_11 quick", hasOpenTasks = false, today = december))
        assertFalse(QuickListPattern.isFinishedPastList(pattern, "Notes/2026/2026_11 quick", hasOpenTasks = true, today = december))
        assertFalse(QuickListPattern.isFinishedPastList(pattern, "Notes/2026/2026_12 quick", hasOpenTasks = false, today = december))
        assertFalse(QuickListPattern.isFinishedPastList(pattern, "Notes/Inbox", hasOpenTasks = false, today = december))
        assertFalse(QuickListPattern.isFinishedPastList(null, "Notes/2026/2026_11 quick", hasOpenTasks = false, today = december))
    }
}
