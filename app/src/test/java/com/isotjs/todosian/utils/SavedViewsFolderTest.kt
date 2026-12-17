package com.isotjs.todosian.utils

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SavedViewsFolderTest {
    private val definitions = TagDefinitionParser.parse(
        listOf(
            "## Aufwand",
            "- 5 Minuten: #5min",
            "- 15 Minuten: #15min",
        ),
    )
    private val vault = "content://vault/a"

    private fun views(vararg lines: String) = SavedViews.parse(listOf("# Views") + lines, definitions, vault)

    @Test
    fun folderOnlyViewMatchesEveryTaskBelowTheFolderOfItsVault() {
        val view = views("- Kleinkram: Ordner \"ToDos/Schnelle Notizen\"").single()
        assertEquals("Kleinkram", view.name)
        assertEquals(listOf("ToDos/Schnelle Notizen"), view.folders)
        assertTrue(view.matches("Batterien kaufen", vault, "ToDos/Schnelle Notizen/2026/2026_12 schnelle Notizen"))
        assertTrue(view.matches("Batterien kaufen", vault, "todos/schnelle notizen/2025/2025_01 schnelle Notizen"))
        assertFalse(view.matches("Batterien kaufen", vault, "ToDos/Inbox"))
        assertFalse(view.matches("Batterien kaufen", vault, "ToDos/Schnelle NotizenX/2026_12"))
        assertFalse(view.matches("Batterien kaufen", "content://vault/b", "ToDos/Schnelle Notizen/2026/2026_12 schnelle Notizen"))
        assertFalse(view.matches("Batterien kaufen", vault, null))
    }

    @Test
    fun folderAndTagsMustBothApply() {
        val view = views("- Kurz: folder: \"Notes\", #5min | #15min").single()
        assertEquals(listOf("Notes"), view.folders)
        assertEquals(2, view.alternatives.size)
        assertTrue(view.matches("a #15min", vault, "Notes/List"))
        assertFalse(view.matches("a #2h", vault, "Notes/List"))
        assertFalse(view.matches("a #5min", vault, "Other/List"))
    }

    @Test
    fun tagViewsStillMatchEveryList() {
        val view = views("- Kleinkram: #5min | #15min").single()
        assertTrue(view.folders.isEmpty())
        assertTrue(view.matches("a #5min", "content://other", "Any/List"))
        assertFalse(view.matches("a", vault, "Any/List"))
    }

    @Test
    fun folderLinesAreNoProblemsInTheViewsNote() {
        val note = TagDefinitionParser.parseNote(listOf("- Kleinkram: Ordner „ToDos/Schnelle Notizen“"), folderTokens = true)
        assertTrue(note.problems.isEmpty())
        assertEquals("Kleinkram", note.groups.single().terms.single().term.label)
        // Without folder support (the tags note) such a line has no tag.
        assertEquals(1, TagDefinitionParser.parseNote(listOf("- Kleinkram: Ordner \"X\"")).problems.size)
    }

    @Test
    fun writesAndReadsBackAViewWithFolderAndTags() {
        val line = SavedViews.line("Kurz: neu", listOf(listOf("#5min"), listOf("#15min")), listOf("/Notes/Quick/"), "Ordner")
        assertEquals("- Kurz neu: Ordner \"Notes/Quick\", #5min | #15min", line)
        assertEquals(listOf("Notes/Quick"), SavedViews.foldersOf(line))
        assertEquals(listOf(listOf("#5min"), listOf("#15min")), SavedViews.alternativesOf(line))
        assertEquals("- Nur Ordner: folder \"A/B\"", SavedViews.line("Nur Ordner", emptyList(), listOf("A/B")))
    }
}
