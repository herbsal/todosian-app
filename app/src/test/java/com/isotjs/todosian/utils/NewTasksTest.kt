package com.isotjs.todosian.utils

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NewTasksTest {
    private val milk = SeenTask("Milch kaufen", "- [ ] Milch kaufen")
    private val dentist = SeenTask("Zahnarzt anrufen #michael", "- [ ] Zahnarzt anrufen #michael 📅 2026-11-21")

    @Test
    fun firstLookFindsNothing() {
        assertTrue(NewTasks.detect(null, listOf(milk, dentist), emptySet()).isEmpty())
    }

    @Test
    fun addedTaskIsNew() {
        val previous = setOf(milk.key)
        assertEquals(listOf(dentist), NewTasks.detect(previous, listOf(milk, dentist), emptySet()))
    }

    @Test
    fun ownLinesAreNotNew() {
        val previous = setOf(milk.key)
        val own = setOf(NewTasks.lineKey(dentist.line))
        assertTrue(NewTasks.detect(previous, listOf(milk, dentist), own).isEmpty())
    }

    @Test
    fun changedDateOrCaseIsNotNew() {
        val previous = setOf(dentist.key)
        val moved = SeenTask("zahnarzt anrufen #michael ", "- [ ] zahnarzt anrufen #michael 📅 2026-11-25")
        assertTrue(NewTasks.detect(previous, listOf(moved), emptySet()).isEmpty())
    }

    private fun look(
        vararg notes: SeenNote,
        seen: Map<String, Set<String>> = emptyMap(),
        unread: Set<String> = emptySet(),
        known: Boolean = true,
    ) = NewTasks.look(notes.toList(), seen, unread, known, emptySet())

    @Test
    fun firstLookAtAVaultOnlyRemembers() {
        val look = look(SeenNote("a", listOf(milk)), SeenNote("b", null), known = false)
        assertTrue(look.fresh.isEmpty())
        assertEquals(mapOf("a" to setOf(milk.key)), look.seen)
        assertEquals(setOf("b"), look.unread)
    }

    @Test
    fun tasksOfANewNoteAreNew() {
        val look = look(SeenNote("a", listOf(milk)), SeenNote("b", listOf(dentist)), seen = mapOf("a" to setOf(milk.key)))
        assertEquals(mapOf("b" to listOf(dentist)), look.fresh)
    }

    @Test
    fun noteReadLateIsNotNew() {
        val look = look(SeenNote("b", listOf(dentist)), unread = setOf("b"))
        assertTrue(look.fresh.isEmpty())
        assertTrue(look.unread.isEmpty())
    }

    @Test
    fun taskMovedToAnotherNoteIsNotNew() {
        val seen = mapOf("a" to setOf(milk.key, dentist.key), "b" to emptySet())
        val look = look(SeenNote("a", listOf(milk)), SeenNote("b", listOf(dentist)), seen = seen)
        assertTrue(look.fresh.isEmpty())
    }

    @Test
    fun unreadableNoteKeepsWhatWasSeen() {
        val look = look(SeenNote("a", null), seen = mapOf("a" to setOf(milk.key)))
        assertTrue(look.seen.isEmpty())
        assertTrue(look.unread.isEmpty())
    }
}
