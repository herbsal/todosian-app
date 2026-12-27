package com.isotjs.todosian.utils.ai

import com.isotjs.todosian.utils.TagDefinitionParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AiTagsPromptTest {
    private val definitions = TagDefinitionParser.parse(
        listOf(
            "## ⏱ Effort", "- 5 min: #5min, #quick", "- 2 hours: #2h",
            "## 🔋 Energy", "- Low: #energy/low", "- High: #energy/high",
            "## 👤 Person", "- Tim: #person/tim", "- Eva: #person/eva",
        ),
    )

    private fun tags(answer: String, vararg texts: String): List<List<String>> {
        val list = texts.toList()
        return AiTagsPrompt.tagsOf(answer, list, AiTagsPrompt.groupsFor(list, definitions), definitions).map { tags -> tags.map { it.tag } }
    }

    @Test
    fun readsTheTagsOfEachTask() {
        assertEquals(
            listOf(listOf("#2h", "#energy/high"), emptyList(), listOf("#5min")),
            tags("1: #2h, #energy/high\n2: -\n3. #QUICK", "Sort papers", "Call", "Water plants"),
        )
    }

    @Test
    fun dropsInventedTagsAndASecondOneOfAGroup() {
        assertEquals(listOf(listOf("#5min")), tags("1: #5min #2h #paperwork", "Sort papers"))
    }

    @Test
    fun readsOneTaskWithoutNumberAndTagsWithoutSign() {
        assertEquals(listOf(listOf("#5min", "#energy/low")), tags("5min energy/low", "Water plants"))
    }

    @Test
    fun keepsWhatTheTaskHasItself() {
        assertEquals(listOf(listOf("#energy/low")), tags("1: #2h #energy/low", "Water plants #5min"))
        val groups = AiTagsPrompt.groupsFor(listOf("Water plants #5min"), definitions)
        assertEquals(listOf("Energy"), groups.map { it.name })
    }

    @Test
    fun offersPeopleOnlyWhenTheyAreNamed() {
        assertEquals(listOf(emptyList<String>()), tags("1: #person/tim", "Water plants"))
        assertEquals(listOf(listOf("#person/tim"), emptyList()), tags("1: #person/tim #person/eva\n2: #person/tim", "Pick up Tim", "Buy a timer"))
    }

    @Test
    fun namesOnlyTagsThatCanBePicked() {
        val texts = listOf("Pick up Tim #5min")
        val prompt = AiTagsPrompt.build(texts, AiTagsPrompt.groupsFor(texts, definitions), definitions)
        assertTrue("#person/tim = Tim" in prompt)
        assertTrue(prompt.trimEnd().endsWith("1: Pick up Tim\nAntwort:"))
        assertFalse("#person/eva" in prompt || "#5min" in prompt)
    }
}
