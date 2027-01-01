package com.isotjs.todosian.utils

import org.junit.Assert.assertEquals
import org.junit.Test

class TagTextWordsTest {
    private val definitions = TagDefinitionParser.parse(
        listOf("## Effort", "- 5 min: #5min", "- 2 h: #2h", "## Who", "- Kim: #person/kim"),
    )

    private fun change(text: String, to: String): String {
        val split = TagText.split(text, 0, definitions)
        return TagText.withWords(text, split.words, to, split.tags, definitions)
    }

    @Test
    fun tagsKeepTheirPlace() {
        assertEquals("Call #5min garage about tyres", change("Call #5min about tyres", "Call garage about tyres"))
        assertEquals("Call #5min about the tyres #person/kim", change("Call #5min about tyres #person/kim", "Call about the tyres"))
        assertEquals("#5min Please call", change("#5min Call", "Please call"))
        assertEquals("Call #5min garage ^id1", change("Call #5min ^id1", "Call garage ^id1"))
    }

    @Test
    fun unchangedWordsKeepTheTextAsItIs() {
        assertEquals("Call  #5min  now", change("Call  #5min  now", TagText.split("Call  #5min  now", 0, definitions).words))
    }

    @Test
    fun goingBackGivesTheOldTextAgain() {
        val text = "Call #5min about tyres"
        val edited = change(text, "Call us about tyres")
        assertEquals(text, change(edited, "Call about tyres"))
    }

    @Test
    fun tagsGoToTheEndWhereTheirPlaceIsGone() {
        assertEquals("bar #5min", change("Foo #5min bar", "bar"))
        assertEquals("Neu #5min", change("#5min", "Neu"))
        assertEquals("#5min", change("Foo #5min", "").trim())
    }

    @Test
    fun aTagTypedInTheWordsIsNotDoubled() {
        val typed = TagText.withWords("Call #5mi #person/kim", "Call #5mi", "Call #5min", listOf("#person/kim"), definitions)
        val next = TagText.withWords(typed, "Call #5min", "Call #5min ", listOf("#person/kim"), definitions)
        assertEquals("Call #5min #person/kim", next)
    }

    @Test
    fun otherTagsStayInTheWords() {
        assertEquals("Call #garden today #5min", change("Call #garden #5min", "Call #garden today"))
    }
}
