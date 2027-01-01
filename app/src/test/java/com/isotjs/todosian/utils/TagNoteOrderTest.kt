package com.isotjs.todosian.utils

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TagNoteOrderTest {
    private val lines = listOf(
        "# Tags",
        "Free text",
        "",
        "## Effort",
        "- 5 min: #5min",
        "- 2 h: #2h",
        "",
        "## Energy",
        "A remark",
        "- Low: #low",
    )
    private val note = TagDefinitionParser.parseNote(lines)

    private fun group(name: String) = note.groups.first { it.name == name }

    @Test
    fun aGroupMovesWithItsTextAndTheGapsStay() {
        val expected = listOf(
            "# Tags",
            "Free text",
            "",
            "## Energy",
            "A remark",
            "- Low: #low",
            "",
            "## Effort",
            "- 5 min: #5min",
            "- 2 h: #2h",
        )
        assertEquals(expected, TagNoteEdits.moveGroup(lines, note, group("Effort"), down = true))
        assertEquals(expected, TagNoteEdits.moveGroup(lines, note, group("Energy"), down = false))
    }

    @Test
    fun theFirstAndLastGroupStayInsideTheNote() {
        assertNull(TagNoteEdits.moveGroup(lines, note, group("Effort"), down = false))
        assertNull(TagNoteEdits.moveGroup(lines, note, group("Energy"), down = true))
    }

    @Test
    fun aTermChangesPlacesInItsGroup() {
        val effort = group("Effort")
        val moved = TagNoteEdits.moveTerm(lines, note, effort, effort.terms[1], down = false)!!
        assertEquals(listOf("- 2 h: #2h", "- 5 min: #5min"), moved.subList(4, 6))
        assertEquals(lines.size, moved.size)
        assertNull(TagNoteEdits.moveTerm(lines, note, effort, effort.terms[1], down = true))
    }

    @Test
    fun nothingMovesInANoteThatChanged() {
        val changed = lines + "- High: #high"
        assertNull(TagNoteEdits.moveGroup(changed, note, group("Effort"), down = true))
        assertNull(TagNoteEdits.moveTerm(changed, note, group("Effort"), group("Effort").terms[0], down = true))
    }
}
