package com.isotjs.todosian.ui.components

import com.isotjs.todosian.data.settings.AppSettings
import com.isotjs.todosian.utils.MarkdownParser
import com.isotjs.todosian.utils.TagDefinitions
import com.isotjs.todosian.utils.TaskTree
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OpenSubtaskPlanTest {
    private val lines = listOf(
        "- [ ] Shelf 📅 2027-01-05",
        "  - [ ] Measure",
        "  - [ ] Drill 📅 2027-01-08",
        "- [ ] Alone",
    )

    private fun open(line: Int): OpenSubtaskPlan? {
        val tree = TaskTree(MarkdownParser.parse(lines))
        return OpenSubtaskPlan.forEdit(AppSettings(), tree.at(line)!!, tree, TagDefinitions.EMPTY)
    }

    private fun words(plan: OpenSubtaskPlan) = plan.state.steps.map { it.words }

    @Test
    fun opensAtTheTappedStep() {
        val plan = open(2)!!
        assertEquals("Shelf", plan.task.text)
        assertEquals("Drill", plan.state.wordsOf(plan.openStep!!))
        assertFalse(plan.isChanged)
        assertNull(open(0)!!.openStep)
        assertNull(open(3))
    }

    @Test
    fun movesStepsAndAddsThemInBetween() {
        val plan = open(1)!!
        val state = plan.state
        val added = state.addStepAfter(plan.openStep!!)
        assertEquals(listOf("Measure", "", "Drill"), words(plan))
        state.setWords(added, "Mark")
        state.move(added, down = false)
        assertEquals(listOf("Mark", "Measure", "Drill"), words(plan))
        assertFalse(state.canMove(added, down = false))

        state.addStepAfter(added)
        state.dropEmpty()
        assertEquals(3, state.steps.size)
    }

    @Test
    fun anotherOrderIsAChange() {
        val plan = open(1)!!
        plan.state.move(plan.openStep!!, down = true)
        assertTrue(plan.isChanged)
        plan.state.move(plan.openStep!!, down = false)
        assertFalse(plan.isChanged)
    }

    @Test
    fun theTaskMovesToTheDayOfAStep() {
        val plan = open(2)!!
        plan.state.moveAboveOf(plan.state.steps.last())
        assertEquals("2027-01-08", plan.edit(tasksPlugin = true).parentMeta?.dueDate)
    }
}
