package com.isotjs.todosian.utils

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TagChipsTest {
    private val definitions = TagDefinitionParser.parse(
        listOf("# Tags", "## ⏱ Aufwand", "- 5 Min: #5min, #kurz", "- 30 Min: #30min", "## Wer", "- Michael: #person/michael", "- Lena: #person/lena"),
    )
    private val effort = definitions.groups[0]
    private val people = definitions.groups[1]

    private fun swap(text: String, group: TagGroup, old: Int, new: Int, replaced: Map<String, String> = emptyMap(), phrase: String? = null) =
        TagChips.swap(text, group, group.terms[old], group.terms[new], definitions, replaced, emptySet(), phrase)

    @Test
    fun `another value takes the place of a set tag`() {
        val edit = swap("Regal aufbauen #5min", effort, 0, 1, mapOf("#5min" to "5 Minuten"))
        assertEquals("Regal aufbauen #30min", edit.text)
        assertEquals(mapOf("#30min" to "5 Minuten"), edit.replaced)
        assertEquals("Regal aufbauen #30min", swap("Regal aufbauen #kurz", effort, 0, 1).text)
    }

    @Test
    fun `the first words come back after a swap and set no tag again`() {
        val swapped = swap("Regal aufbauen #5min", effort, 0, 1, mapOf("#5min" to "5 Minuten"))
        val removed = TagChips.remove(swapped.text, effort.terms[1], definitions, swapped.replaced, swapped.ignored)
        assertEquals("Regal aufbauen 5 Minuten", removed.text)
        assertTrue(removed.ignored.containsAll(listOf("#5min", "#30min")))
    }

    @Test
    fun `words not yet a tag are swapped too`() {
        val edit = swap("Regal 5 Minuten aufbauen", effort, 0, 1, phrase = "5 Minuten")
        assertEquals("Regal aufbauen #30min", edit.text)
        assertEquals(emptySet<String>(), edit.ignored)
    }

    @Test
    fun `words kept in the text do not set the old tag again`() {
        val edit = swap("Regal 5 Minuten aufbauen #5min", effort, 0, 1)
        assertEquals("Regal 5 Minuten aufbauen #30min", edit.text)
        assertEquals(setOf("#5min"), edit.ignored)
    }

    @Test
    fun `only the tapped person changes`() {
        val three = TagGroup(people.name, people.terms + TagTerm("Jonas", listOf("#person/jonas")), people.icon)
        val edit = TagChips.swap("Kino #person/michael #person/lena", three, three.terms[0], three.terms[2], definitions, emptyMap(), emptySet())
        assertEquals("Kino #person/lena #person/jonas", edit.text)
    }
}
