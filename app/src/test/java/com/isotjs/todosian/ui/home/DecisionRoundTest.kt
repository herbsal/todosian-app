package com.isotjs.todosian.ui.home

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DecisionRoundTest {
    private fun tasks(count: Int) = (1..count).map { "task $it" }.toSet()

    private fun place(round: DecisionRound, waiting: Set<String>) = round.position(waiting) to round.size(waiting)

    @Test
    fun aRoundHasTenTasksHoweverManyWait() {
        assertEquals(1 to 10, place(DecisionRound(), tasks(110)))
        assertEquals(1 to 3, place(DecisionRound(), tasks(3)))
    }

    @Test
    fun decidedAndSkippedTasksMoveTheRoundOn() {
        // Two decided tasks no longer wait; the skipped one still does.
        val round = DecisionRound(decided = 2, skipped = setOf("task 1"))
        assertEquals(4 to 10, place(round, tasks(108)))
        assertEquals(4 to 5, place(round, tasks(3)))
    }

    @Test
    fun skippedTasksThatNoLongerWaitDoNotCount() {
        val round = DecisionRound(skipped = setOf("done elsewhere", "task 1"))
        assertEquals(2 to 4, place(round, tasks(4)))
    }

    @Test
    fun aRoundEndsAfterTenOrWhenNothingIsLeft() {
        assertFalse(DecisionRound(decided = 9).isOver(tasks(5)))
        assertTrue(DecisionRound(decided = 10).isOver(tasks(5)))
        assertTrue(DecisionRound(skipped = tasks(3)).isOver(tasks(3)))
        assertTrue(DecisionRound().isOver(emptySet()))
    }
}
