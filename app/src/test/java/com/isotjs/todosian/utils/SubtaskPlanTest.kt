package com.isotjs.todosian.utils

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class SubtaskPlanTest {
    private val definitions = TagDefinitionParser.parse(
        listOf(
            "## ⏱ Effort", "- 5 min: #5min", "- 2 hours: #2h",
            "## 👤 Person", "- Tim: #person/tim", "- Eva: #person/eva",
            "## Area", "- Garden: #garden, #yard",
        ),
    )
    private val markers = TaskMarkers.Default

    private fun step(text: String, id: Long = 1) = SubtaskStep.of(id, text, MarkdownParser.TasksMeta(createdDate = "2027-01-01"), definitions)

    private fun passable(text: String, due: String? = null) = SubtaskPlan.passable(text, due, definitions)

    private fun existing(lines: List<String>, line: Int) =
        MarkdownParser.parse(lines).first { it.lineIndex == line }.let { SubtaskStep.of(line.toLong(), it.text, it.toMeta(), definitions, it) }

    private fun write(lines: List<String>, edit: SubtaskEdit, plugin: Boolean = true) =
        SubtaskPlan.write(lines, MarkdownParser.parse(lines).first(), edit, plugin, markers)

    @Test
    fun allTagsButEffortAndTheDateGoToSubtasksAtFirst() {
        val items = passable("Party #person/tim #garden #2h #other #someday", "2027-01-09")
        assertEquals(listOf("#person/tim", "#garden", "#2h", "#other", ""), items.map { it.tag })
        assertEquals(listOf(true, true, false, true, false), items.map { SubtaskPlan.isOnAtFirst(it, emptyMap()) })
        assertTrue(SubtaskPlan.isOnAtFirst(items[2], mapOf("effort" to true)))
        assertFalse(SubtaskPlan.isOnAtFirst(items[0], mapOf("person" to false)))
    }

    @Test
    fun aSubtaskKeepsItsOwnPersonAndDate() {
        val items = passable("Party #person/tim #garden", "2027-01-09")
        val given = items.fold(step("Borrow grill #person/eva")) { acc, item -> SubtaskPlan.give(acc, item, items) }
        assertEquals("Borrow grill #person/eva #garden", given.text)
        assertEquals("2027-01-09", given.meta.dueDate)
        val dated = step("Call").let { it.copy(meta = it.meta.copy(scheduledDate = "2027-01-02")) }
        assertNull(SubtaskPlan.give(dated, items.last(), items).meta.dueDate)
    }

    @Test
    fun allPersonsOfTheTaskAreGiven() {
        val items = passable("Party #person/tim #person/eva")
        val given = items.fold(step("Invite")) { acc, item -> SubtaskPlan.give(acc, item, items) }
        assertEquals("Invite #person/tim #person/eva", given.text)
    }

    @Test
    fun takingBackRemovesSynonymsAndOnlyTheSameDate() {
        val items = passable("Party #garden", "2027-01-09")
        assertEquals("Invite", SubtaskPlan.take(step("Invite #yard"), items[0], definitions).text)
        val own = step("Invite").let { it.copy(meta = it.meta.copy(dueDate = "2027-01-05")) }
        assertEquals("2027-01-05", SubtaskPlan.take(own, items[1], definitions).meta.dueDate)
    }

    @Test
    fun aBlockIdStaysAtTheEnd() {
        val items = passable("Party #garden")
        val step = step("Invite ^abc")
        assertEquals("Invite #garden ^abc", SubtaskPlan.give(step, items[0], items).text)
        assertEquals("Invite ^abc", SubtaskPlan.take(SubtaskPlan.give(step, items[0], items), items[0], definitions).text)
    }

    @Test
    fun aTagOfAGroupWithOneValueReplacesTheOther() {
        val effort = definitions.groups.first { it.name == "Effort" }
        assertEquals("Invite #5min ^abc", SubtaskPlan.set(step("Invite #2h ^abc"), effort, effort.terms.first(), definitions).text)
    }

    @Test
    fun newDefinitionsDoNotMakeAStepLookChanged() {
        val lines = listOf("- [ ] Party", "  - [ ] Invite #garden soon #new")
        val more = TagDefinitionParser.parse(listOf("- New: #new"))
        val step = existing(lines, 1)
        assertFalse(step.splitBy(more).isChanged)
        val changed = step.copy(words = "Ask").splitBy(more)
        assertTrue(changed.isChanged)
        assertEquals("Ask #garden", changed.text)
    }

    @Test
    fun choicesSurviveTheSetting() {
        val choices = mapOf("person" to false, "#a|b" to true)
        assertEquals(choices, SubtaskPlan.decodeChoices(SubtaskPlan.encodeChoices(choices)))
    }

    @Test
    fun theTaskAboveMovesAlong() {
        val lines = listOf("- [ ] Year 📅 2027-01-05", "  - [ ] Party 📅 2027-01-05")
        val party = MarkdownParser.parse(lines)[1]
        val edit = SubtaskEdit("Party", party.toMeta().copy(dueDate = "2027-01-09"), listOf(step("Invite")), moveParent = true)
        assertEquals(
            listOf("- [ ] Year 📅 2027-01-09", "  - [ ] Party 📅 2027-01-09", "    - [ ] Invite ➕ 2027-01-01"),
            SubtaskPlan.write(lines, party, edit, true, markers),
        )
    }

    @Test
    fun writesNewStepsBelowTheOldOnes() {
        val lines = listOf("- [ ] Party #garden", "  - [ ] Old", "- [ ] Next")
        val result = write(lines, SubtaskEdit(steps = listOf(existing(lines, 1), step("Invite #garden"), step("  "), step("Drinks"))))
        assertEquals(
            listOf("- [ ] Party #garden", "  - [ ] Old", "  - [ ] Invite #garden ➕ 2027-01-01", "  - [ ] Drinks ➕ 2027-01-01", "- [ ] Next"),
            result,
        )
    }

    @Test
    fun changesAndRemovesOnlyWhatWasTouched() {
        val lines = listOf("- [ ] Party 📅 2027-01-09", "  - [ ] A #garden 🆔 x1", "    - [ ] A1", "  note", "  - [ ] B   spaced 📅 2027-01-05", "  - [x] C")
        val b = existing(lines, 4)
        val edit = SubtaskEdit(
            parentText = "Big party",
            steps = listOf(b, existing(lines, 1).copy(words = "A new")),
        )
        assertFalse(b.isChanged)
        assertEquals(
            listOf("- [ ] Big party 📅 2027-01-09", "  - [ ] A new #garden 🆔 x1", "    - [ ] A1", "  note", "  - [ ] B   spaced 📅 2027-01-05", "  - [x] C"),
            write(lines, edit),
        )
        val removed = MarkdownParser.parse(lines)[1]
        assertEquals(listOf(lines[0], lines[3], lines[4], lines[5]), write(lines, SubtaskEdit(removed = listOf(removed))))
    }

    @Test
    fun blankWordsLeaveAnExistingSubtaskAlone() {
        val lines = listOf("- [ ] Party", "  - [ ] A")
        assertEquals(lines, write(lines, SubtaskEdit(steps = listOf(existing(lines, 1).copy(words = " ")))))
    }

    @Test
    fun writesNothingWhenTheNoteChanged() {
        val lines = listOf("- [ ] Party", "  - [ ] A")
        val edit = SubtaskEdit(steps = listOf(existing(lines, 1).copy(words = "B")))
        assertNull(SubtaskPlan.write(listOf("- [ ] Party", "  - [ ] Z"), MarkdownParser.parse(lines)[0], edit, true, markers))
        assertNull(SubtaskPlan.write(listOf("- [ ] Other"), MarkdownParser.parse(lines)[0], SubtaskEdit(), true, markers))
        // Moved lines are found again.
        assertEquals(listOf("text", "- [ ] Party", "  - [ ] B"), SubtaskPlan.write(listOf("text") + lines, MarkdownParser.parse(lines)[0], edit, true, markers))
    }

    @Test
    fun equalSubtasksAreChangedOneByOne() {
        val lines = listOf("- [ ] Party", "  - [ ] A", "  - [ ] A")
        val edit = SubtaskEdit(steps = listOf(existing(lines, 1).copy(words = "B"), existing(lines, 2).copy(words = "C")))
        assertEquals(listOf("- [ ] Party", "  - [ ] B", "  - [ ] C"), write(lines, edit))
    }

    @Test
    fun withoutTasksSupportFieldsStayAsWritten() {
        val lines = listOf("- [ ] Party", "  - [ ] A 📅 2027-01-05")
        val edit = SubtaskEdit(steps = listOf(existing(lines, 1).copy(words = "B"), step("New")))
        assertEquals(listOf("- [ ] Party", "  - [ ] B 📅 2027-01-05", "  - [ ] New"), write(lines, edit, plugin = false))
    }

    @Test
    fun theFirstStepIsPlannedUnlessOneHasADay() {
        val day = LocalDate.of(2027, 1, 2)
        val steps = listOf(step("A"), step("B"))
        assertEquals(listOf("2027-01-02", null), SubtaskPlan.planFirst(steps, day).map { it.meta.scheduledDate })
        val dated = listOf(steps[0], steps[1].copy(meta = MarkdownParser.TasksMeta(dueDate = "2027-01-05")))
        assertEquals(dated, SubtaskPlan.planFirst(dated, day))
        assertEquals(steps, SubtaskPlan.planFirst(steps, null))
    }

    @Test
    fun subtasksFollowAnotherPersonButKeepTheirOwn() {
        val change = SubtaskPlan.tagChange("Party #person/tim #2h", "Party #person/eva #5min", definitions, emptyMap())!!
        val lines = listOf("- [ ] Party #person/eva #5min", "  - [ ] A #person/tim 📅 2027-01-05", "  - [ ] B", "  - [x] C #person/tim")
        assertEquals(
            listOf(lines[0], "  - [ ] A #person/eva 📅 2027-01-05", "  - [ ] B #person/eva", lines[3]),
            SubtaskPlan.applyTagChange(lines, 0, change, markers),
        )
        assertNull(SubtaskPlan.tagChange("Party #2h", "Big party #5min", definitions, emptyMap()))
        val added = SubtaskPlan.tagChange("Party", "Party #person/tim", definitions, emptyMap())!!
        assertEquals("A #person/eva", SubtaskPlan.follow(step("A #person/eva"), added).text)
    }

    @Test
    fun stepsFollowTheTaskEditedWhileSplitting() {
        val lines = listOf("- [ ] Party #person/tim 📅 2027-01-09", "  - [ ] A #person/tim 📅 2027-01-05", "  - [ ] B 📅 2027-01-05 🔁 every week", "  - [ ] C")
        val old = MarkdownParser.parse(lines).first()
        val steps = listOf(existing(lines, 1), existing(lines, 2), existing(lines, 3), step("New", 9))
        val change = SubtaskPlan.tagChange(old.text, "Party #person/eva", definitions, emptyMap())!!
        val new = old.toMeta().copy(dueDate = "2027-01-11")
        assertEquals(listOf(1L, 2L, 3L), SubtaskPlan.affected(steps, change).map { it.id })

        val moved = SubtaskPlan.afterParentEdit(steps, old.toMeta(), new, shift = true, change = change)
        assertEquals(listOf("A #person/eva", "B #person/eva", "C #person/eva", "New"), moved.map { it.text })
        assertEquals(listOf("2027-01-07", "2027-01-05", null, null), moved.map { it.meta.dueDate })
        assertEquals(steps, SubtaskPlan.afterParentEdit(steps, old.toMeta(), new, shift = false, change = null))
    }

    @Test
    fun editsATaskWithItsSubtasksInOneGo() {
        val lines = listOf("# List", "- [ ] Party #person/tim 📅 2027-01-09", "  - [ ] A #person/tim 📅 2027-01-05")
        val task = MarkdownParser.parse(lines).first()
        val change = SubtaskPlan.tagChange(task.text, "Big party #person/eva", definitions, emptyMap())
        val meta = task.toMeta().copy(dueDate = "2027-01-10")
        assertEquals(
            listOf("# List", "- [ ] Big party #person/eva 📅 2027-01-10", "  - [ ] A #person/eva 📅 2027-01-06"),
            SubtaskPlan.editTask(lines, task, "Big party #person/eva", meta, RelatedMoves(shiftSubtasks = true), change, markers),
        )
        // Changed elsewhere meanwhile: never overwritten.
        assertNull(SubtaskPlan.editTask(listOf("# List", "- [ ] Other"), task, "X", meta, RelatedMoves(), null, markers))
    }

    @Test
    fun aTaskWithAPlannedStepNeedsNoDecision() {
        val today = LocalDate.of(2026, 12, 23)
        fun planned(vararg lines: String): Boolean {
            val tree = TaskTree(MarkdownParser.parse(lines.toList()))
            return DecisionTasks.hasPlannedStep(tree.todos.first(), tree)
        }
        assertTrue(planned("- [ ] Party", "  - [ ] A ⏳ 2026-12-24"))
        assertFalse(planned("- [ ] Party", "  - [x] A ⏳ 2026-12-24", "  - [ ] B"))
        val task = MarkdownParser.parse(listOf("- [ ] Party")).single()
        assertNull(DecisionTasks.reasonFor(task, today, 7, stepPlanned = true))
        assertEquals(DecisionReason.UNDATED, DecisionTasks.reasonFor(task, today, 7))
    }

    @Test
    fun findsSubtasksInTheWords() {
        assertEquals(
            SpokenSubtasks("Gartenfest planen", listOf("Gäste einladen", "Getränke bestellen", "Grill ausleihen")),
            SubtaskWords.find("Gartenfest planen: Gäste einladen, Getränke bestellen und Grill ausleihen"),
        )
        assertEquals(listOf("Invite", "Order drinks"), SubtaskWords.find("Party: invite and order drinks.")?.steps)
        assertEquals(listOf("A b", "C d", "E"), SubtaskWords.find("Party: a b, c d, and e")?.steps)
        assertNull(SubtaskWords.find("Morgen 17:00 anrufen, dann einkaufen"))
        assertNull(SubtaskWords.find("Lesen: https://example.org/a,b"))
        assertNull(SubtaskWords.find("Wichtig: anrufen"))
        assertNull(SubtaskWords.find("Brot, Milch und Käse"))
    }

    @Test
    fun pastedListsBecomeOneSubtaskPerLine() {
        assertEquals(listOf("A", "B", "C", "D"), SubtaskWords.lines("- [ ] A\n* B\n\n2. C\nD"))
    }
}
