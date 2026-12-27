package com.isotjs.todosian.utils

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SubtaskTemplatesTest {
    private val note = listOf(
        "# Templates", "", "Free text", "- not a step", "",
        "## Fest: Party, Feier", "Notes on parties", "- Gäste einladen #5min", "- [ ] Getränke bestellen", "",
        "## Reise", "1. Koffer packen",
    )
    private val party = SubtaskTemplate("Fest", listOf("Party", "Feier"), listOf("Gäste einladen #5min", "Getränke bestellen"))
    private val trip = SubtaskTemplate("Reise", emptyList(), listOf("Koffer packen"))

    private fun tree(vararg lines: String) = TaskTree(MarkdownParser.parse(lines.toList()))

    private fun suggest(title: String, vararg history: TaskTree, existing: List<String> = emptyList()) =
        SubtaskSuggestions.find(title, SubtaskSources(history.toList(), listOf(party, trip)), existing)

    @Test
    fun readsHeadingsWithWordsAndSteps() {
        assertEquals(listOf(party, trip), SubtaskTemplates.parse(note))
    }

    @Test
    fun changesATemplateAndKeepsFreeText() {
        val changed = SubtaskTemplates.put(note, party, SubtaskTemplate("Fest", listOf("Party"), listOf("Grill ausleihen")))!!
        assertEquals(note.take(5) + listOf("## Fest: Party", "Notes on parties", "- Grill ausleihen") + note.drop(9), changed)
        assertNull(SubtaskTemplates.put(note, trip.copy(name = "Other"), trip))
    }

    @Test
    fun addsAndRemovesTemplates() {
        val added = SubtaskTemplates.put(note, null, SubtaskTemplate("Umzug: groß", emptyList(), listOf("Kartons besorgen")))!!
        assertEquals(note + listOf("", "## Umzug groß", "- Kartons besorgen"), added)
        assertEquals(listOf(party), SubtaskTemplates.parse(SubtaskTemplates.remove(note, trip)!!))
        val empty = listOf("# T", "## Neu")
        assertEquals(listOf("# T", "## Neu", "- A"), SubtaskTemplates.put(empty, SubtaskTemplate("Neu"), SubtaskTemplate("Neu", steps = listOf("A"))))
    }

    @Test
    fun templatesMatchWordsCompoundsAndEndings() {
        assertEquals(listOf("Fest"), suggest("Gartenfest planen").map { it.source })
        assertEquals(listOf("Reise"), suggest("Reisen im Sommer").map { it.source })
        assertTrue(suggest("Festplatte sichern").isEmpty())
        assertTrue(suggest("planen").isEmpty())
    }

    @Test
    fun finishedSimilarTasksComeFirstWithoutTheirTags() {
        val done = tree("- [x] Gartenfest planen #person/tim ✅ 2026-06-01", "  - [x] Tische aufbauen #person/tim ^abc", "  - [x] Gäste einladen")
        val open = tree("- [ ] Gartenfest planen", "  - [ ] Offen A", "  - [ ] Offen B")
        val found = suggest("Gartenfest vorbereiten", done, open)
        assertEquals(SubtaskSuggestion("Gartenfest planen", false, listOf("Tische aufbauen", "Gäste einladen")), found[0])
        assertEquals(listOf("Getränke bestellen"), found[1].steps)
        assertTrue(suggest("Fahrrad reparieren", done).isEmpty())
    }

    @Test
    fun stepsAlreadyThereAreNotOffered() {
        assertEquals(listOf("Getränke bestellen"), suggest("Party", existing = listOf("gäste einladen #person/eva")).single().steps)
        assertTrue(suggest("Party", existing = listOf("Gäste einladen", "Getränke bestellen")).isEmpty())
    }
}
