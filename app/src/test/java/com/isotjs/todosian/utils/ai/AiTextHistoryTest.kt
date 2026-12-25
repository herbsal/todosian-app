package com.isotjs.todosian.utils.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class AiTextHistoryTest {
    private val original = "ähm morgen halt Regal aufbauen 5 Minuten"
    private val cleaned = "Regal aufbauen morgen #5min"

    @Test
    fun `undo brings back the text before the cleanup with its tag and date words`() {
        val (text, history) = AiTextHistory<String>().cleaned(original).undo(cleaned)!!
        assertEquals(original, text)
        assertFalse(history.canUndo)
        assertEquals(cleaned, history.redo)
    }

    @Test
    fun `words typed after the cleanup come back with redo`() {
        val edited = "$cleaned und Bohrer laden"
        val (text, history) = AiTextHistory<String>().cleaned(original).undo(edited)!!
        val (again, after) = history.redo(text)!!
        assertEquals(edited, again)
        assertEquals(original, after.undo(again)!!.first)
    }

    @Test
    fun `several cleanups are undone one by one`() {
        val history = AiTextHistory<String>().cleaned("a").cleaned("b")
        val (first, rest) = history.undo("c")!!
        assertEquals("b", first)
        assertEquals("a", rest.undo(first)!!.first)
    }

    @Test
    fun `nothing to undo before a cleanup`() {
        assertNull(AiTextHistory<String>().undo("x"))
        assertNull(AiTextHistory<String>().redo("x"))
    }
}
