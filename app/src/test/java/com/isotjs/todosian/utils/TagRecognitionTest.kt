package com.isotjs.todosian.utils

import org.junit.Assert.assertEquals
import org.junit.Test

class TagRecognitionTest {
    private val definitions = TagDefinitionParser.parse(
        listOf(
            "# Tags",
            "## ⏱ Aufwand",
            "- 5 Min: #5min, #kurz",
            "- 30 Min: #30min",
            "- 2 Std: #2h",
            "## 🔋 Energie",
            "- Niedrig: #energie/niedrig",
            "- Hoch: #energie/hoch",
            "## Person",
            "- Michael: #person/michael",
            "- Sam: #person/sam",
        ),
    )

    private fun labels(text: String) = TagRecognition.find(text, definitions).map { it.term.label }

    @Test
    fun findsPeopleEffortAndEnergy() {
        assertEquals(listOf("Michael", "5 Min", "Niedrig"), labels("Person Michael Müll rausbringen 5 Minuten wenig Energie"))
        assertEquals(listOf("2 Std", "Hoch"), labels("Garage aufräumen 2 Std. Energie hoch"))
        assertEquals(listOf("30 Min"), labels("Steuer halbe Stunde"))
        assertEquals(listOf("Michael", "Sam"), labels("Person Michael und person Sam Kino"))
        assertEquals(listOf("Michael"), labels("person michael anrufen"))
    }

    @Test
    fun leavesAloneWhatIsNoTag() {
        assertEquals(emptyList<String>(), labels("Tisch niedrig stellen"))
        assertEquals(emptyList<String>(), labels("in 2 Stunden Wäsche"))
        assertEquals(emptyList<String>(), labels("Person Michaela anrufen"))
        // A name alone is part of the sentence.
        assertEquals(emptyList<String>(), labels("Michael anrufen"))
        assertEquals(listOf("5 Min"), labels("Michael 5 Minuten"))
        // Already tagged.
        assertEquals(emptyList<String>(), labels("Müll #5min"))
    }

    @Test
    fun onlyOnePerExclusiveGroup() {
        assertEquals(listOf("5 Min"), labels("5 Minuten oder 2 Stunden"))
    }

    @Test
    fun applyRemovesWordsAndPutsTheTagInPlaceOfNames() {
        val text = "Person Michael Müll rausbringen 5 Minuten, wenig Energie"
        val hits = TagRecognition.find(text, definitions)
        assertEquals("#person/michael Müll rausbringen #5min #energie/niedrig", TagRecognition.apply(text, hits, removeWords = true))
        assertEquals(
            "Person Michael Müll rausbringen 5 Minuten, wenig Energie #person/michael #5min #energie/niedrig",
            TagRecognition.apply(text, hits, removeWords = false),
        )
    }

    private fun settle(text: String, cursor: Int = text.length, removeWords: Boolean = true) =
        TagRecognition.settle(text, cursor, definitions, removeWords = removeWords)

    @Test
    fun settleReplacesFinishedWordsOnly() {
        // Still typing "5 Minuten": nothing yet.
        assertEquals(null, settle("Werkzeugkasten 5 Minuten"))
        val done = settle("Werkzeugkasten 5 Minuten ")!!
        assertEquals("Werkzeugkasten #5min ", done.text)
        assertEquals(done.text.length, done.cursor)
        assertEquals(mapOf("#5min" to "5 Minuten"), done.replaced)
        // Dictated in one go: words at the very end wait for the next character.
        assertEquals("Müll #5min, wenig Energie", settle("Müll 5 Minuten, wenig Energie")!!.text)
        assertEquals("Müll #5min, #energie/niedrig ", settle("Müll 5 Minuten, wenig Energie ")!!.text)
    }

    @Test
    fun settlePutsTheTagInPlaceOfNamesAndKeepsTheCursor() {
        val done = settle("Person Michael anrufen", cursor = 15)!!
        assertEquals("#person/michael anrufen", done.text)
        assertEquals("#person/michael ".length, done.cursor)
        assertEquals("Person Michael #person/michael anrufen", settle("Person Michael anrufen", cursor = 15, removeWords = false)!!.text)
        assertEquals(null, settle("Michael anrufen", cursor = 8))
        // Cursor before the words: it stays where it is.
        val early = settle("Müll 5 Minuten jetzt", cursor = 2)!!
        assertEquals("Müll #5min jetzt", early.text)
        assertEquals(2, early.cursor)
        // Cursor on the words: they may still change.
        assertEquals(null, settle("Müll 5 Minuten jetzt", cursor = 9))
    }

    @Test
    fun settleWithoutRemovingWordsAddsTheTag() {
        assertEquals("Müll 5 Minuten #5min ", settle("Müll 5 Minuten ", removeWords = false)!!.text)
    }

    @Test
    fun settleNewWordsWinInExclusiveGroups() {
        assertEquals("Garage #2h ", settle("Garage #5min 2 Stunden ")!!.text)
    }

    @Test
    fun settleAllTakesTheLastWordsToo() {
        val all = TagRecognition.settle("Müll Person Michael #5min Energie niedrig", 37, definitions, finishedOnly = false)!!
        assertEquals("Müll #person/michael #5min #energie/niedrig", all.text)
    }

    @Test
    fun settleSkipsIgnoredTags() {
        assertEquals(null, TagRecognition.settle("Müll 5 Minuten ", 15, definitions, ignoredTags = setOf("#5min")))
    }

    @Test
    fun unsettleBringsTheWordsBack() {
        assertEquals("Werkzeugkasten 5 Minuten ", TagRecognition.unsettle("Werkzeugkasten #5min ", "#5min", "5 Minuten"))
        assertEquals("Michael anrufen", TagRecognition.unsettle("Michael #person/michael anrufen", "#person/michael", "Michael"))
        assertEquals("Person Michael anrufen", TagRecognition.unsettle("#person/michael anrufen", "#person/michael", "Person Michael"))
        assertEquals("Müll", TagRecognition.unsettle("Müll #5min", "#5min", null))
    }

    @Test
    fun whoPhraseBecomesTheTag() {
        val who = TagDefinitionParser.parse(listOf("## 👤 Wer", "- Michael: #wer/michael", "- Lena: #wer/lena"))
        val text = "wer Michael Milch kaufen"
        val hits = TagRecognition.find(text, who)
        assertEquals(listOf("Michael"), hits.map { it.term.label })
        assertEquals("#wer/michael Milch kaufen", TagRecognition.apply(text, hits, removeWords = true))
        assertEquals(emptyList<TagHit>(), TagRecognition.find("Michael Milch kaufen", who))
        assertEquals("#wer/lena Müll", TagRecognition.settle("Wer Lena Müll", 13, who)!!.text)
    }

    @Test
    fun noDefinitionsNoHits() {
        assertEquals(emptyList<TagHit>(), TagRecognition.find("Person Michael 5 Minuten", TagDefinitions.EMPTY))
    }

    @Test
    fun ownWordsSetTheTag() {
        val own = TagDefinitionParser.parse(
            listOf("## ⏱ Aufwand", "- 30 Min: #30min \"dreißig Minuten\", \"kurz mal\"", "## 👤 Person", "- Michael: #person/michael \"Papa\""),
        )
        val text = "Papa Rasen mähen dreißig Minuten"
        val hits = TagRecognition.find(text, own)
        assertEquals(listOf("Michael", "30 Min"), hits.map { it.term.label })
        assertEquals("#person/michael Rasen mähen #30min", TagRecognition.apply(text, hits, removeWords = true))
        assertEquals(listOf("30 Min"), TagRecognition.find("Kurz mal aufräumen", own).map { it.term.label })
    }
}
