package com.isotjs.todosian.utils

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

class DateWordsTest {
    // A Monday.
    private val now = LocalDateTime.of(2026, 11, 23, 12, 0)

    private fun hold(text: String) = DateWords.hold(text, now)

    @Test
    fun `date words leave the text and still say the same date`() {
        val held = hold("Regal morgen um 17 Uhr aufbauen")!!
        assertEquals(HeldDate("Regal aufbauen", listOf("morgen", "um 17 Uhr")), held)
        val match = NaturalDates.find(DateWords.join(held.words, held.date), now)
        // What is saved: the title without the date words.
        assertEquals(DateMatch("Regal aufbauen", LocalDate.of(2026, 11, 24), LocalTime.of(17, 0)), match)
    }

    @Test
    fun `unclear dates stay in the text`() {
        assertNull(hold("Regal aufbauen"))
        assertNull(hold("Dienstag, nein Mittwoch Reifen wechseln"))
        assertNull(hold("ab Freitag Blumen gießen"))
        assertNull(hold("Formular bis Freitag abgeben"))
    }

    @Test
    fun `a date typed later replaces the held one`() {
        val held = listOf("morgen", "17 Uhr")
        assertEquals(held, DateWords.keep("Regal aufbauen", "Regal aufbauen und Bohrer laden", held, now))
        assertEquals(listOf("17 Uhr"), DateWords.keep("Regal aufbauen", "Regal aufbauen Freitag", held, now))
        assertEquals(listOf("morgen"), DateWords.keep("Regal aufbauen", "Regal aufbauen 18 Uhr", held, now))
        assertEquals(emptyList<String>(), DateWords.keep("Regal aufbauen", "Regal aufbauen Freitag 18 Uhr", held, now))
    }

    @Test
    fun `held words are found again in the whole text`() {
        val held = listOf("morgen", "17 Uhr")
        assertEquals(15..27, DateWords.rangeIn("Regal aufbauen morgen 17 Uhr 5 Minuten", held))
        assertNull(DateWords.rangeIn("Regal aufbauen", held))
    }

    @Test
    fun `a picked date replaces the words and is read the same`() {
        assertEquals(HeldDate("Blumen gießen", listOf("ab Freitag")), DateWords.take("ab Freitag Blumen gießen", now))
        val day = LocalDate.of(2026, 12, 28)
        listOf(LocalTime.of(8, 5), null).forEach { time ->
            assertEquals(DateMatch("Regal aufbauen", day, time), NaturalDates.find(DateWords.join("Regal aufbauen", DateWords.of(day, time)), now))
        }
    }

    @Test
    fun `a picked date stays while typing when a second date was in the text all along`() {
        val picked = listOf("2026-12-28", "08:05")
        assertEquals(picked, DateWords.keep("nein Mittwoch Reifen", "nein Mittwoch Reifen wechseln", picked, now))
    }
}
