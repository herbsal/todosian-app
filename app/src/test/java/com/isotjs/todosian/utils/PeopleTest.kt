package com.isotjs.todosian.utils

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PeopleTest {
    private val note = listOf(
        "# Tags",
        "## 👤 Wer",
        "- Kim: #wer/kim",
        "- Robin: #wer/robin, #robin",
        "- Mika: #wer/mika",
        "## Aufwand",
        "- 5 Min: #5min",
    )
    private val plain = TagDefinitionParser.parse(note)
    private val kim = Me("Kim", listOf("#wer/kim"))
    private val definitions = People.withMe(plain, kim, recognize = true)

    private fun recognized(text: String, known: TagDefinitions = definitions) =
        TagRecognition.apply(text, TagRecognition.find(text, known), removeWords = true)

    @Test
    fun whoMeSetsMyTag() {
        assertEquals("Müll rausbringen #wer/kim", recognized("Müll rausbringen wer ich"))
        assertEquals("Müll #wer/kim rausbringen", recognized("Müll wer ich rausbringen"))
        assertEquals("Müll #wer/robin", recognized("Müll wer Robin"))
    }

    @Test
    fun meAloneStaysText() {
        assertEquals("Das mache ich", recognized("Das mache ich"))
        assertEquals("Müll wer ich", recognized("Müll wer ich", plain))
        assertEquals("Müll wer ich", recognized("Müll wer ich", People.withMe(plain, kim, recognize = false)))
    }

    @Test
    fun iAmFoundByAnyTagOrByName() {
        assertEquals("Robin", Me("Someone", listOf("#robin")).termIn(plain)?.label)
        assertEquals("#wer/mika", Me("mika", listOf("#person/mika")).termIn(plain)?.primaryTag)
        assertNull(Me("Toni", listOf("#wer/toni")).termIn(plain))
        assertNull(People.withMe(plain, Me("Toni", listOf("#wer/toni")), recognize = true).me)
        assertEquals(kim, Me.decode(kim.encode()))
        assertNull(Me.decode(null))
    }

    @Test
    fun tasksWithoutTheirPeople() {
        assertEquals("Milch kaufen #5min", People.without("Milch  #wer/kim kaufen #robin #5min", definitions))
        assertEquals("Milch kaufen", People.without("Milch kaufen", definitions))
    }

    private val lines = listOf("- [ ] Milch kaufen 📅 2027-01-05", "- [ ] Müll #wer/robin ^müll1", "- [x] Fertig", "Text")

    private fun taken(text: String, mode: ClaimMode, from: List<String> = lines) = People.claimIn(from, text, definitions, mode)

    @Test
    fun freeTaskIsTaken() {
        val outcome = taken("Milch kaufen", ClaimMode.ASK) as ClaimOutcome.Taken
        assertEquals("- [ ] Milch kaufen #wer/kim 📅 2027-01-05", outcome.lines[0])
        assertEquals(lines.drop(1), outcome.lines.drop(1))
        assertEquals(lines, People.unclaim(outcome.lines, outcome.before, outcome.after))
    }

    @Test
    fun othersAreAskedAbout() {
        val text = MarkdownParser.parse(lines)[1].text
        assertEquals(listOf("Robin"), (taken(text, ClaimMode.ASK) as ClaimOutcome.Ask).others.map { it.label })
        val replaced = (taken(text, ClaimMode.REPLACE) as ClaimOutcome.Taken).lines[1]
        assertTrue(replaced, "#wer/kim" in replaced && "#wer/robin" !in replaced)
        val joined = (taken(text, ClaimMode.JOIN) as ClaimOutcome.Taken).lines[1]
        assertTrue(joined, "#wer/kim" in joined && "#wer/robin" in joined)
    }

    @Test
    fun someoneElseWasQuicker() {
        val now = listOf("- [ ] Milch kaufen #wer/mika 📅 2027-01-05")
        assertEquals(listOf("Mika"), (taken("Milch kaufen", ClaimMode.ASK, now) as ClaimOutcome.Ask).others.map { it.label })
    }

    @Test
    fun mineOrGoneWritesNothing() {
        assertEquals(ClaimOutcome.Mine, taken("Milch", ClaimMode.ASK, listOf("- [ ] Milch #wer/kim")))
        assertEquals(ClaimOutcome.Mine, taken("Milch", ClaimMode.JOIN, listOf("- [ ] Milch #wer/kim #wer/robin")))
        assertEquals(ClaimOutcome.Gone, taken("Milch", ClaimMode.ASK, listOf("- [x] Milch")))
        assertEquals(ClaimOutcome.Gone, People.claimIn(lines, "Milch kaufen", plain, ClaimMode.ASK))
        assertNull(People.unclaim(listOf("- [ ] Anders"), "Milch", "Milch #wer/kim"))
    }

    @Test
    fun newPersonFollowsTheOthers() {
        val (lines, term) = People.add(note, "Jörg Test", "Wer")!!
        assertEquals("#wer/joerg-test", term.primaryTag)
        assertEquals("- Jörg Test: #wer/joerg-test", lines[5])
        assertEquals(4, TagDefinitionParser.parse(lines).people.size)
        assertNull(People.add(note, "kim", "Wer"))
        assertNull(People.add(note, "42", "Wer"))
    }

    @Test
    fun firstPersonStartsAGroup() {
        val (lines, term) = People.add(listOf("# Tags"), "Kim", "Wer")!!
        assertEquals("#person/kim", term.primaryTag)
        assertEquals(listOf("Kim"), TagDefinitionParser.parse(lines).people.map { it.label })
    }

    @Test
    fun othersTakingATaskIsToldOnce() {
        fun seen(line: String): SeenTask = MarkdownParser.parse(listOf(line)).single().let { todo ->
            val people = People.assigned(todo.text, definitions)
            SeenTask(todo.text, line, People.without(todo.text, definitions), people.map { it.primaryTag }.toSet(), definitions.me in people)
        }
        val free = seen("- [ ] Milch kaufen")
        val robins = seen("- [ ] Milch kaufen #wer/robin")
        val mine = seen("- [ ] Milch kaufen #wer/kim")
        // The person makes no other task of it, but being asked myself is news.
        assertTrue(NewTasks.detect(free.keys, listOf(robins), emptySet()).isEmpty())
        assertEquals(listOf(mine), NewTasks.detect(free.keys, listOf(mine), emptySet()))
        assertTrue(NewTasks.detect(mine.keys, listOf(free), emptySet()).isEmpty())

        val told = ToldTask(free.key, 5, emptySet())
        assertEquals(told, ToldTask.decode(told.encode()))
        assertEquals(setOf("#wer/robin"), NewTasks.takenByOthers(listOf(told), listOf(robins), "#wer/kim", emptySet()).single().by)
        assertTrue(NewTasks.takenByOthers(listOf(told), listOf(mine), "#wer/kim", emptySet()).isEmpty())
        assertTrue(NewTasks.takenByOthers(listOf(told), listOf(robins), "#wer/kim", setOf(NewTasks.lineKey(robins.line))).isEmpty())
    }
}
