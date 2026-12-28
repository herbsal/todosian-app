package com.isotjs.todosian.utils

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class CaptureTargetTest {
    private val december = LocalDate.of(2026, 12, 28)
    private val january = LocalDate.of(2027, 1, 1)

    @Test
    fun monthlyNotesLieInAFolderPerYear() {
        val target = CaptureTarget.Monthly("Lists/Short notes")
        assertEquals("Lists/Short notes/2026/2026_12", target.pathOn(december))
        assertEquals("Lists/Short notes/2027/2027_01", target.pathOn(january))
        assertEquals("2026/2026_12 quick", CaptureTarget.Monthly("", "quick").pathOn(december))
    }

    @Test
    fun storedPatternsAreRecognized() {
        assertEquals(CaptureTarget.Inbox, CaptureTarget.of(" "))
        assertEquals(CaptureTarget.Fixed("Lists/Small things"), CaptureTarget.of("Lists/Small things.md"))
        assertEquals(CaptureTarget.Monthly("A/B", "short notes"), CaptureTarget.of("A/B/{JJJJ}/{JJJJ_MM} short notes"))
        assertEquals(CaptureTarget.Monthly("A", "short"), CaptureTarget.of("A/{YYYY}/{YYYY}_{MM} short"))
        assertEquals(CaptureTarget.Monthly(""), CaptureTarget.of("{YYYY}/{YYYY_MM}"))
        assertEquals(CaptureTarget.Custom("A/{YY}-{MM}"), CaptureTarget.of("A/{YY}-{MM}"))
    }

    @Test
    fun targetsSurviveStoring() {
        listOf(CaptureTarget.Monthly("A/B", "x y"), CaptureTarget.Monthly("", ""), CaptureTarget.Custom("A/{MM}")).forEach {
            assertEquals(it, CaptureTarget.of(it.pattern.orEmpty()))
        }
        assertNull(CaptureTarget.Inbox.pathOn(december))
        assertEquals("A [old] #1", CaptureTarget.Fixed("A [old] #1").pathOn(december))
    }

    @Test
    fun namesOfExistingMonthlyNotesAreFound() {
        val paths = listOf(
            "Notes/2026/2026_10",
            "notes/2026/2026_12 short notes",
            "Notes/2025/2026_12 wrong year",
            "Notes/2026/2026_13 no month",
            "Other/2027/2027_01 else",
        )
        assertEquals("short notes", CaptureTarget.existingSuffix("Notes", paths))
        assertEquals("", CaptureTarget.existingSuffix("Notes", paths.take(1)))
        assertNull(CaptureTarget.existingSuffix("", paths))
        assertNull(CaptureTarget.existingSuffix("Empty", paths))
    }

    @Test
    fun additionsAndFoldersThatBreakThePathAreRejected() {
        assertTrue(CaptureTarget.isValidSuffix(""))
        assertTrue(CaptureTarget.isValidSuffix("kurze Notizen"))
        listOf("a/b", "a\\b", "{MM}", "a:b", "what?").forEach { assertFalse(it, CaptureTarget.isValidSuffix(it)) }
        assertTrue(CaptureTarget.isValidFolder(""))
        assertTrue(CaptureTarget.isValidFolder("A/B c"))
        listOf("A #1", "{A}", "A/../B").forEach { assertFalse(it, CaptureTarget.isValidFolder(it)) }
    }
}
