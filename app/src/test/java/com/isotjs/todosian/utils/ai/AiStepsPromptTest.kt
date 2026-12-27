package com.isotjs.todosian.utils.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AiStepsPromptTest {

    @Test
    fun readsListLinesOnly() {
        val answer = "Hier sind die Schritte:\n- Regal ausmessen\n2. Bretter kaufen.\n* **Regal** aufbauen\nViel Erfolg!"
        assertEquals(
            listOf("Regal ausmessen", "Bretter kaufen", "Regal aufbauen"),
            AiStepsPrompt.stepsOf(answer, "Regal bauen", emptyList()),
        )
    }

    @Test
    fun readsPlainLinesWhenNoneIsMarked() {
        assertEquals(listOf("Farbe kaufen", "Wand streichen"), AiStepsPrompt.stepsOf("Farbe kaufen\nWand streichen", "Zimmer", emptyList()))
    }

    @Test
    fun leavesOutWhatIsThereAndTheTaskItself() {
        val answer = "- Farbe kaufen\n- Wand streichen\n- Zimmer renovieren\n- wand streichen!"
        assertEquals(listOf("Wand streichen"), AiStepsPrompt.stepsOf(answer, "Zimmer renovieren", listOf("farbe kaufen")))
    }

    @Test
    fun addsNoTagsDatesOrLinks() {
        val answer = "- Farbe kaufen #einkauf 📅 2026-01-01\n- [[Notiz]] lesen https://example.com/a"
        val steps = AiStepsPrompt.stepsOf(answer, "Zimmer", emptyList())
        assertEquals("Farbe kaufen einkauf 2026-01-01", steps[0])
        assertEquals("Notiz lesen", steps[1])
    }

    @Test
    fun keepsStepsShortAndFew() {
        assertTrue(AiStepsPrompt.stepsOf("- " + "lang ".repeat(30), "Zimmer", emptyList()).isEmpty())
        assertEquals(AiStepsPrompt.MAX_STEPS, AiStepsPrompt.stepsOf((1..12).joinToString("\n") { "- Schritt $it" }, "Zimmer", emptyList()).size)
        assertTrue(AiStepsPrompt.stepsOf("", "Zimmer", emptyList()).isEmpty())
    }

    @Test
    fun namesExistingStepsOnlyWhenThereAreSome() {
        assertFalse("Schon vorhanden" in AiStepsPrompt.build("Regal bauen", emptyList()))
        assertTrue("Schon vorhanden: Holz kaufen; Regal ausmessen" in AiStepsPrompt.build("Regal bauen", listOf("Holz kaufen", "Regal ausmessen")))
    }
}
