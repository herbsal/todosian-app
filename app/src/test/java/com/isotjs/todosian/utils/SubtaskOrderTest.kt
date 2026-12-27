package com.isotjs.todosian.utils

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SubtaskOrderTest {
    private val lines = listOf(
        "- [ ] Party",
        "  - [ ] Invite",
        "    - [ ] Write list",
        "    a note",
        "  - [x] Date",
        "  - [ ] Drinks",
        "",
        "  - [ ] Grill",
        "- [ ] Next",
    )

    private fun tree(lines: List<String>) = TaskTree(MarkdownParser.parse(lines))

    private fun steps(lines: List<String>) = tree(lines).let { tree -> tree.openSubtasksOf(tree.todos.first()) }
        .map { SubtaskStep.of(it.lineIndex.toLong(), it.text, it.toMeta(), TagDefinitions.EMPTY, it) }

    private fun new(text: String, id: Long = 100) = SubtaskStep.of(id, text, MarkdownParser.TasksMeta(), TagDefinitions.EMPTY)

    private fun order(steps: List<SubtaskStep>, lines: List<String> = this.lines) = SubtaskOrder(steps, tree(lines), 0)

    private fun write(lines: List<String>, steps: List<SubtaskStep>) =
        SubtaskPlan.write(lines, MarkdownParser.parse(lines).first(), SubtaskEdit(steps = steps), false, TaskMarkers.Default)

    private fun words(steps: List<SubtaskStep>) = steps.map { it.words }

    @Test
    fun aStepTakesItsSubtasksAlong() {
        val steps = steps(lines)
        assertEquals(listOf("Drinks"), words(order(steps).passedBy(1, down = true)))
        assertEquals(listOf("Invite", "Write list"), words(order(steps).passedBy(5, down = false)))
        val moved = order(steps).move(1, down = true)
        assertEquals(listOf("Drinks", "Invite", "Write list", "Grill"), words(moved))
        assertEquals(steps, order(moved).move(1, down = false))
        assertTrue(order(steps).passedBy(2, down = true).isEmpty())
        assertTrue(order(steps).passedBy(7, down = true).isEmpty())
    }

    @Test
    fun notesMoveAlongAndFinishedOnesStay() {
        val moved = order(steps(lines)).move(1, down = true)
        assertEquals(
            listOf(lines[0], lines[5], lines[4], lines[1], lines[2], lines[3], lines[6], lines[7], lines[8]),
            write(lines, moved),
        )
    }

    @Test
    fun aNewStepGoesAfterTheOneItWasAddedAt() {
        val steps = order(steps(lines)).insertAfter(2, new("Cards"))
        assertEquals(listOf("Invite", "Write list", "Cards", "Drinks", "Grill"), words(steps))
        assertEquals(
            listOf("- [ ] Party", "  - [ ] Invite", "    - [ ] Write list", "    a note", "  - [x] Date", "  - [ ] Cards", "", "  - [ ] Drinks", "  - [ ] Grill", "- [ ] Next"),
            write(lines, steps),
        )
    }

    @Test
    fun stepsOfDifferentDepthStaySideBySide() {
        val mixed = listOf("- [ ] Party", "\t- [ ] A", "\t\t- [ ] A1", "  - [ ] B")
        val moved = order(steps(mixed), mixed).move(1, down = true)
        assertEquals(listOf("- [ ] Party", "\t- [ ] B", "\t- [ ] A", "\t\t- [ ] A1"), write(mixed, moved))
    }

    @Test
    fun aNewOrderMadeInTheNoteMeanwhileStays() {
        val swapped = listOf("- [ ] Party", "  - [ ] B", "  - [ ] A")
        val shown = steps(listOf("- [ ] Party", "  - [ ] A", "  - [ ] B"))
        assertEquals(swapped, write(swapped, shown))
        assertEquals(listOf("- [ ] Party", "  - [ ] B", "  - [ ] A", "  - [ ] C"), write(swapped, shown + new("C")))
    }

    @Test
    fun newStepsAreIndentedLikeTheOthersAndLeaveNotesWithTheirTask() {
        val tabs = listOf("- [ ] Party", "\t- [ ] A", "\t\ta note", "- [ ] Next")
        assertEquals(listOf("- [ ] Party", "\t- [ ] A", "\t\ta note", "\t- [ ] B", "- [ ] Next"), write(tabs, steps(tabs) + new("B")))
    }

    @Test
    fun findsWhatIsEditedTogether() {
        val tree = tree(lines)
        fun family(line: Int) = tree.openFamilyOf(tree.at(line)!!)?.text
        assertEquals(listOf("Party", "Party", "Party", null, null), listOf(0, 1, 2, 4, 8).map(::family))
        val done = tree(listOf("- [x] Party", "  - [ ] Drinks", "    - [ ] Ice"))
        assertEquals("Drinks", done.openFamilyOf(done.at(2)!!)?.text)
        assertNull(done.openFamilyOf(done.at(0)!!))
    }
}
