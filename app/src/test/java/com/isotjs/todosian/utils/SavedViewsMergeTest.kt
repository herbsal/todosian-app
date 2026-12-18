package com.isotjs.todosian.utils

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SavedViewsMergeTest {
    private val definitions = TagDefinitionParser.parse(listOf("## Aufwand", "- 5 Minuten: #5min", "- 15 Minuten: #15min"))
    private val family = "content://vault/family"
    private val private = "content://vault/private"

    private fun views(folder: String, vararg lines: String) = SavedViews.parse(listOf("# Views") + lines, definitions, folder)

    @Test
    fun sameNamedViewsOfAllVaultsBecomeOne() {
        val all = views(family, "- Kleinkram: #5min", "- Kinder: #wer/kind") +
            views(private, "- kleinkram: Ordner \"ToDos/Schnelle Notizen\"")
        val shown = SavedViews.forVault(all, shownVault = null)
        assertEquals(listOf("Kleinkram", "Kinder"), shown.map { it.name })
        val merged = shown.first()
        assertTrue(merged.matches("Batterien #5min", family, "Inbox"))
        assertTrue(merged.matches("Batterien", private, "ToDos/Schnelle Notizen/2026/2026_12"))
        assertFalse(merged.matches("Batterien", private, "ToDos/Inbox"))
    }

    @Test
    fun oneVaultShowsOnlyItsOwnViews() {
        val all = views(family, "- Kleinkram: #5min") + views(private, "- Kleinkram: #15min", "- Privat: #15min")
        val shown = SavedViews.forVault(all, shownVault = private)
        assertEquals(listOf("Kleinkram", "Privat"), shown.map { it.name })
        assertFalse(shown.first().matches("a #5min", family, "Inbox"))
    }
}
