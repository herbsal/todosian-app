package com.isotjs.todosian.ui.components

import com.isotjs.todosian.utils.TagDefinitionParser
import com.isotjs.todosian.utils.ai.AiTextGuard
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime

/** What the AI cleanup gets of a task: no words that become a list, a date or a tag. */
class ProtectedWordsTest {
    private val definitions = TagDefinitionParser.parse(
        listOf("# Tags", "## ⏱ Aufwand", "- 5 Min: #5min", "- 30 Min: #30min", "## 🔋 Energie", "- Niedrig: #energie/niedrig"),
    )
    private val recognize = { text: String, now: LocalDateTime ->
        TaskInputRecognizer.recognize(text, definitions, listOf("Einkauf"), recognizeTagsAndLists = true, ignoreDate = false, now = now)
    }

    private fun mask(text: String) = AiTextGuard.mask(text, extra = protectedWords(text, recognize))

    private fun wordsForAi(text: String) = mask(text).let { it.textWithout(it.allTokens) }

    @Test
    fun `tag, list and date words stay away from the AI`() {
        assertEquals("ähm Regal aufbauen", wordsForAi("ähm Regal aufbauen 5 Minuten wenig Energie"))
        assertEquals("ähm Milch und äh Brot", wordsForAi("ähm auf die Einkaufsliste Milch und äh Brot"))
        assertEquals("also ähm Regal aufbauen", wordsForAi("also morgen um 17 Uhr ähm Regal aufbauen 5 Minuten"))
        assertEquals(listOf("bis Freitag"), mask("also bis Freitag Formular abgeben").tokens)
    }

    @Test
    fun `the date is the same after the cleanup`() {
        val text = "ähm morgen 17 Uhr halt Regal aufbauen"
        val masked = mask(text)
        val cleaned = AiTextGuard.restore("Regal aufbauen", masked, masked.allTokens)
        assertEquals("Regal aufbauen morgen 17 Uhr", cleaned)
        assertTrue(keepsRecognized(text, cleaned!!, recognize))
    }

    @Test
    fun `two dates stay in the text`() {
        assertEquals("Dienstag, nein Mittwoch Reifen wechseln", wordsForAi("Dienstag, nein Mittwoch Reifen wechseln"))
    }

    @Test
    fun `a tag phrase inside a longer number is not cut`() {
        assertEquals("Fenster putzen 15 Minuten nein", wordsForAi("Fenster putzen 15 Minuten nein 5 Minuten"))
    }
}
