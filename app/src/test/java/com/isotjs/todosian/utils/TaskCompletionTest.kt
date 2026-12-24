package com.isotjs.todosian.utils

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

class TaskCompletionTest {
    private val today = LocalDate.of(2026, 3, 10)
    private val all = CompletionOptions(openSubtasks = OpenSubtasks.COMPLETE)

    private fun toggle(lines: List<String>, index: Int = 0, options: CompletionOptions = CompletionOptions()) =
        TaskCompletion.toggle(lines, index, true, options, today)!!

    private fun question(lines: List<String>): CompletionQuestion? {
        val tree = TaskTree(MarkdownParser.parse(lines))
        return TaskCompletion.question(tree.at(0)!!, tree, true, today)
    }

    @Test
    fun openSubtasksStayOrAreFinishedWithTheTask() {
        val lines = listOf("- [ ] Party", "  - [ ] Invite", "  Note", "  - [x] Room", "- [ ] Tires")
        assertEquals(listOf("- [x] Party ✅ 2026-03-10") + lines.drop(1), toggle(lines))
        assertEquals(
            listOf("- [x] Party ✅ 2026-03-10", "  - [x] Invite ✅ 2026-03-10", "  Note", "  - [x] Room", "- [ ] Tires"),
            toggle(lines, options = all),
        )
        assertEquals(1, question(lines)!!.openSubtasks.size)
        assertNull(question(listOf("- [ ] Party", "  - [x] Room")))
    }

    @Test
    fun finishingEverythingEndsARepeatingSubtask() {
        val lines = listOf("- [ ] Holiday", "  - [ ] Water 📅 2026-03-10 🔁 every day")
        assertEquals(
            listOf("- [x] Holiday ✅ 2026-03-10", "  - [x] Water 📅 2026-03-10 🔁 every day ✅ 2026-03-10"),
            toggle(lines, options = all),
        )
        assertEquals(lines[1], toggle(lines)[1])
    }

    private val cleaning = listOf(
        "# Home",
        "- [ ] Clean 📅 2026-03-10 🔁 every week",
        "  About the task",
        "  - [x] Bath 📅 2026-03-09 ✅ 2026-03-09",
        "  - [ ] Kitchen 📅 2026-03-11 🆔 abc",
        "    A note",
        "- [ ] Other",
    )

    @Test
    fun theNextDateGetsAllSubtasksAgain() {
        assertEquals(
            listOf(
                "# Home",
                "- [ ] Clean 📅 2026-03-17 🔁 every week",
                "  - [ ] Bath 📅 2026-03-16",
                "  - [ ] Kitchen 📅 2026-03-18 🆔 abc",
                "    A note",
                "- [x] Clean 📅 2026-03-10 🔁 every week ✅ 2026-03-10",
                "  About the task",
                "  - [x] Bath 📅 2026-03-09 ✅ 2026-03-09",
                "- [ ] Other",
            ),
            toggle(cleaning, 1),
        )
        val finished = toggle(cleaning, 1, all)
        assertEquals("  - [ ] Kitchen 📅 2026-03-18", finished[3])
        assertEquals("  - [x] Kitchen 📅 2026-03-11 🆔 abc ✅ 2026-03-10", finished[7])
        assertEquals("    A note", finished[8])
    }

    @Test
    fun untickingTakesTheNextBlockBack() {
        assertEquals(cleaning.sorted(), toggle(toggle(cleaning, 1), 5).sorted())
        val changed = toggle(cleaning, 1).toMutableList().apply { this[2] = "  - [ ] Bath 📅 2026-03-20" }
        // Changed since: the new block stays, only the task is open again.
        assertEquals(changed.size, toggle(changed, 5).size)
        assertEquals("- [ ] Clean 📅 2026-03-10 🔁 every week", toggle(changed, 5)[5])
    }

    @Test
    fun aRepeatingSubtaskMovesOverWithItsOwnDate() {
        val lines = listOf(
            "- [ ] Clean 📅 2026-03-10 🔁 every week",
            "  - [ ] Bins 📅 2026-03-11 🔁 every day",
            "  - [x] Bins 📅 2026-03-10 🔁 every day ✅ 2026-03-10",
        )
        val result = toggle(lines)
        assertEquals(
            listOf("- [ ] Clean 📅 2026-03-17 🔁 every week", lines[1], "- [x] Clean 📅 2026-03-10 🔁 every week ✅ 2026-03-10", lines[2]),
            result,
        )
        assertEquals(lines.sorted(), toggle(result, 2).sorted())
        assertEquals("  - [ ] Bins 📅 2026-03-12 🔁 every day", toggle(lines, options = all)[1])
    }

    @Test
    fun aPastNextDateCanStartFromToday() {
        val lines = listOf("- [ ] Clean 📅 2026-02-17 🔁 every week", "  - [x] Bath 📅 2026-02-09")
        val question = question(lines)!!
        assertEquals(LocalDate.of(2026, 2, 24) to LocalDate.of(2026, 3, 10), question.pastNext)
        assertEquals(1, question.overdueSubtasks(nextFromToday = false))
        assertEquals(1, question.overdueSubtasks(nextFromToday = true))
        assertEquals("- [ ] Clean 📅 2026-02-24 🔁 every week", toggle(lines)[0])
        val options = CompletionOptions(nextFromToday = true, overdueSubtasksToday = true)
        assertEquals(
            listOf("- [ ] Clean 📅 2026-03-10 🔁 every week", "  - [ ] Bath 📅 2026-03-10"),
            toggle(lines, options = options).take(2),
        )
        val single = lines.take(1)
        assertNotNull(question(single))
        val done = toggle(single, options = options)
        assertEquals("- [ ] Clean 📅 2026-03-10 🔁 every week", done[0])
        assertEquals(single, toggle(done, 1))
        assertNull(question(listOf("- [ ] Clean 📅 2026-03-09 🔁 every week")))
        assertNull(question(listOf("- [ ] Clean 📅 2026-02-01 🔁 every week when done")))
    }

    @Test
    fun movingASubtaskTakesItsFinishedStepsAlong() {
        val lines = listOf("- [ ] Clean 🔁 every week", "\t- [ ] Bath", "\t\t- [x] Sink", "\t- [x] Hall", "\t\t- [ ] Lamp ^lamp")
        assertEquals(
            listOf(
                "- [ ] Clean 📅 2026-03-17 🔁 every week", "\t- [ ] Bath", "\t\t- [ ] Sink", "\t- [ ] Hall", "\t\t- [ ] Lamp ^lamp",
                "- [x] Clean 🔁 every week ✅ 2026-03-10", "\t- [x] Hall",
            ),
            toggle(lines),
        )
    }

    @Test
    fun offersTheTaskOnceItsLastSubtaskIsDone() {
        val before = listOf("- [ ] Trip", "  - [x] Dates", "  - [ ] Passports", "  - [ ] Water 🔁 every day")
        val after = toggle(before, 2)
        assertEquals("Trip", TaskCompletion.parentToOffer(before, after, TaskMarkers.Default)?.text)
        assertNull(TaskCompletion.parentToOffer(after, toggle(after, 3), TaskMarkers.Default))
        assertNull(TaskCompletion.parentToOffer(before, toggle(before, 0, all), TaskMarkers.Default))
    }
}
