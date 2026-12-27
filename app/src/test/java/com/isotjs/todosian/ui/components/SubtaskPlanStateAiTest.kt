package com.isotjs.todosian.ui.components

import com.isotjs.todosian.data.settings.AppSettings
import com.isotjs.todosian.utils.MarkdownParser
import com.isotjs.todosian.utils.PassOn
import com.isotjs.todosian.utils.TagDefinitionParser
import com.isotjs.todosian.utils.TaskTree
import com.isotjs.todosian.utils.ai.AiPlan
import com.isotjs.todosian.utils.ai.AiStepIdea
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SubtaskPlanStateAiTest {
    private val definitions = TagDefinitionParser.parse(
        listOf("## ⏱ Effort", "- 5 min: #5min", "- 2 hours: #2h", "## 📍 Place", "- Home: #home", "- Shop: #shop"),
    )

    private fun tag(name: String): PassOn {
        val group = definitions.groups.first { group -> group.terms.any { it.primaryTag == name } }
        return PassOn(name, group, group.terms.first { it.primaryTag == name })
    }

    private fun state(): SubtaskPlanState {
        val todos = MarkdownParser.parse(listOf("- [ ] Shelf", "    - [ ] Measure the wall"))
        return SubtaskPlanState(AppSettings()).also { it.load(todos.first(), TaskTree(todos), definitions) }
    }

    private fun plan(state: SubtaskPlanState) = AiPlan(
        askedText = "Shelf",
        clearerText = "Put up the shelf",
        steps = listOf(AiStepIdea("Buy screws", listOf(tag("#shop"), tag("#5min"))), AiStepIdea("Drill holes")),
        parentTags = listOf(tag("#home")),
        stepTags = mapOf(state.steps.first().id to listOf(tag("#5min"))),
    )

    @Test
    fun takesAllAndGoesBack() {
        val state = state()
        state.aiPlan = plan(state)
        state.takeFromAi(state.openAiPlan()!!)

        assertEquals("Put up the shelf #home", state.parentText)
        assertEquals(listOf("Measure the wall #5min", "Buy screws #shop #5min", "Drill holes #home"), state.steps.map { it.text })
        assertTrue(state.openAiPlan()!!.isEmpty)
        assertEquals("Put up the shelf #home", state.edit().parentText)

        state.undoAi()
        assertEquals("Shelf", state.parentText)
        assertEquals(listOf("Measure the wall"), state.steps.map { it.text })
        assertEquals(5, state.openAiPlan()!!.count)

        state.redoAi()
        assertEquals("Put up the shelf #home", state.parentText)
        assertEquals(3, state.steps.size)
    }

    @Test
    fun takesOneByOne() {
        val state = state()
        val plan = plan(state)
        state.aiPlan = plan
        state.takeFromAi(AiPlan("Shelf", parentTags = plan.parentTags))
        assertEquals("Shelf #home", state.parentText)
        state.takeFromAi(AiPlan("Shelf", clearerText = plan.clearerText))
        assertEquals("Put up the shelf #home", state.parentText)
        assertEquals(3, state.openAiPlan()!!.count)

        state.undoAi()
        assertEquals("Shelf #home", state.parentText)
        assertEquals("Put up the shelf", state.openAiPlan()!!.clearerText)
    }

    @Test
    fun forgetsIdeasForAnotherTask() {
        val state = state()
        state.aiPlan = plan(state)
        state.setParent("Paint the fence", null, definitions)
        assertNull(state.openAiPlan())
    }
}
