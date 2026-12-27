package com.isotjs.todosian.utils

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HiddenNotesTest {

    private val paths = listOf("Inbox", "Archive/Old", "Archive/2024/March", "Home/Packing", "Home/Cleaning", "Garden/Shed/Tools")

    private fun parse(vararg lines: String) = HiddenNotes.parse(lines.toList(), paths)

    @Test
    fun `folders end with a slash, lists are links`() {
        assertEquals(setOf("Archive/", "Home/Packing"), parse("# Hidden", "", "Some text", "- Archive/", "* [[Home/Packing]]"))
    }

    @Test
    fun `links are read however Obsidian writes them`() {
        listOf(
            "- [[Packing]]",
            "- [[Home/Packing|for trips]]",
            "- [[Home/Packing#Clothes]]",
            "- [[../Home/Packing]]",
            "- [Packing](Home/Packing.md)",
            "- [Packing](../Home/Packing.md)",
            "- Home/Packing.md",
            "- home/packing",
            "- [ ] [[Packing]]",
        ).forEach { assertEquals(it, setOf("Home/Packing"), parse(it)) }
    }

    @Test
    fun `encoded links are decoded`() {
        assertEquals(setOf("Home/To do + more"), HiddenNotes.parse(listOf("- [x](Home/To%20do%20+%20more.md)"), listOf("Home/To do + more")))
    }

    @Test
    fun `a name without slash can be a folder`() {
        assertEquals(setOf("Archive/"), parse("- archive"))
    }

    @Test
    fun `umlauts match in both Unicode forms`() {
        val decomposed = "Ku\u0308che/Liste"
        assertEquals(setOf("Ku\u0308che/"), HiddenNotes.parse(listOf("- K\u00fcche/"), listOf(decomposed)))
    }

    @Test
    fun `a short link takes the note nearest to the top`() {
        assertEquals(setOf("A/List"), HiddenNotes.parse(listOf("- [[List]]"), listOf("B/C/List", "A/List")))
        assertEquals(setOf("List"), HiddenNotes.parse(listOf("- [[List]]"), listOf("A/List", "List")))
    }

    @Test
    fun `nothing hides the whole vault, code and prose are left alone`() {
        assertEquals(emptySet<String>(), parse("- /", "- ./", "Archive/", "```", "- Archive/", "```"))
    }

    @Test
    fun `what is gone keeps its entry`() {
        assertEquals(setOf("Gone/", "Lost"), parse("- Gone/", "- [[Lost]]"))
    }

    @Test
    fun `adding keeps all other lines and follows the list`() {
        val lines = listOf("# Hidden", "", "* Archive/", "", "Text below")
        assertEquals(
            listOf("# Hidden", "", "* Archive/", "* [[Home/Packing]]", "", "Text below"),
            HiddenNotes.add(lines, "Home/Packing", paths),
        )
        assertEquals(lines, HiddenNotes.add(lines, "Archive/", paths))
        assertEquals(listOf("# Hidden", "", "- Archive/"), HiddenNotes.add(listOf("# Hidden"), "Archive/", paths))
    }

    @Test
    fun `a name that breaks links is written plain and read again`() {
        val odd = "Home/List #1"
        val lines = HiddenNotes.add(listOf("# Hidden"), odd, listOf(odd))
        assertEquals("- Home/List #1.md", lines.last())
        assertEquals(setOf(odd), HiddenNotes.parse(lines, listOf(odd)))
    }

    @Test
    fun `removing takes out every way the entry is written`() {
        val lines = listOf("# Hidden", "- Archive/", "- [[Packing]]", "Text", "- [p](Home/Packing.md)")
        assertEquals(listOf("# Hidden", "- Archive/", "Text"), HiddenNotes.remove(lines, "Home/Packing", paths))
    }

    @Test
    fun `the tree opens level by level`() {
        val closed = HiddenTree.rows(paths, HiddenRules(), emptySet())
        assertEquals(listOf("Archive/", "Garden/", "Home/", "Inbox"), closed.map { it.key })

        val open = HiddenTree.rows(paths, HiddenRules(), setOf("Archive/"))
        assertEquals(listOf("Archive/", "Archive/2024/", "Archive/Old", "Garden/", "Home/", "Inbox"), open.map { it.key })
        assertEquals(listOf(0, 1, 1, 0, 0, 0), open.map { it.depth })
    }

    @Test
    fun `a hidden folder hides everything below`() {
        val rules = HiddenRules(everyone = setOf("Archive/"), here = setOf("Home/Packing"))
        val rows = HiddenTree.rows(paths, rules, setOf("Archive/", "Archive/2024/", "Home/")).associateBy { it.key }

        assertEquals(HiddenLevel.EVERYONE, rows.getValue("Archive/").level)
        assertEquals("Archive/", rows.getValue("Archive/2024/March").hiddenBy)
        assertTrue(rows.getValue("Archive/2024/March").isHidden)
        assertEquals(HiddenLevel.HERE, rows.getValue("Home/Packing").level)
        assertNull(rows.getValue("Home/Packing").hiddenBy)
        assertEquals(1, rows.getValue("Home/").hiddenBelow)
        assertFalse(rows.getValue("Home/").isHidden)
    }

    @Test
    fun `counts add up in folders, missing entries stay`() {
        val counts = mapOf("Home/Packing" to OpenCount(12, 1), "Home/Cleaning" to OpenCount(3))
        val rows = HiddenTree.rows(paths, HiddenRules(everyone = setOf("Gone/")), emptySet(), counts).associateBy { it.key }

        assertEquals(OpenCount(15, 1), rows.getValue("Home/").count)
        assertTrue(rows.getValue("Gone/").missing)
    }

    @Test
    fun `what is hidden is open at first and the search looks everywhere`() {
        assertEquals(setOf("Archive/2024/", "Archive/"), HiddenTree.initiallyExpanded(HiddenRules(here = setOf("Archive/2024/March"))))
        assertEquals(listOf("Garden/Shed/Tools"), HiddenTree.rows(paths, HiddenRules(), emptySet(), query = "tool").map { it.key })
    }
}
