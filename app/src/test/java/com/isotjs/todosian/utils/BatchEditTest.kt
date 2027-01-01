package com.isotjs.todosian.utils

import com.isotjs.todosian.data.model.Todo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime

class BatchEditTest {
    private val now = LocalDateTime.of(2026, 3, 10, 9, 0)
    private val note = listOf(
        "# Garage",
        "- [ ] Sweep 📅 2026-03-01",
        "\t- [ ] Find the broom",
        "- [ ] Water 📅 2026-03-03 🔁 every week",
        "- [x] Paint",
        "- [ ] Sort screws #low ^abc",
    )

    private fun select(vararg texts: String, from: List<String> = note): List<Todo> =
        MarkdownParser.parse(from).filter { todo -> texts.any { todo.text.startsWith(it) } }

    private fun apply(change: BatchChange, selected: List<Todo>, lines: List<String> = note) =
        BatchEdit.apply(lines, selected, change, now, tasksPlugin = true)

    @Test
    fun oneDayForAllOpenOnes() {
        val result = apply(BatchChange.Decide(TaskDecision.MoveTo(LocalDate.of(2026, 3, 14))), select("Sweep", "Paint", "Sort"))
        assertEquals(2, result.done)
        assertEquals("- [ ] Sweep 📅 2026-03-14", result.lines!![1])
        assertEquals(note[4], result.lines!![4])
        assertEquals(1, result.lines!![5].split("2026-03-14").size - 1)
    }

    @Test
    fun linesAddedByOneDoNotShiftTheOthers() {
        val done = TaskDecision.Done(CompletionOptions(nextFromToday = true, overdueSubtasksToday = true))
        val result = apply(BatchChange.Decide(done), select("Sweep", "Find", "Water", "Sort"))
        assertEquals(4, result.done)
        val todos = MarkdownParser.parse(result.lines!!)
        assertEquals(listOf("Water"), todos.filter { !it.isDone }.map { it.text })
        assertEquals("2026-03-10", todos.single { !it.isDone }.dueDate)
        assertEquals(6, todos.size)
    }

    @Test
    fun deletesParentAndSubtaskOnce() {
        val result = apply(BatchChange.Decide(TaskDecision.Delete), select("Sweep", "Find", "Paint"))
        assertEquals(3, result.done)
        assertEquals(listOf(note[0], note[3], note[5]), result.lines)
    }

    @Test
    fun leavesOutWhatWasChangedAndFindsWhatMoved() {
        val selected = select("Sweep", "Sort")
        val now = listOf("- [ ] New one", "- [ ] Sweep the floor 📅 2026-03-01") + note.drop(3)
        val result = apply(BatchChange.Decide(TaskDecision.Delete), selected, now)
        assertEquals(1, result.done)
        assertEquals(now.dropLast(1), result.lines)
    }

    @Test
    fun equalTasksAreTakenOneByOne() {
        val lines = listOf("- [ ] Call", "- [ ] Call", "- [ ] Call")
        val result = apply(BatchChange.Decide(TaskDecision.Delete), MarkdownParser.parse(lines).take(2), lines)
        assertEquals(2, result.done)
        assertEquals(listOf("- [ ] Call"), result.lines)
    }

    @Test
    fun tagsReplaceOthersOfTheirGroupAndKeepTheBlockId() {
        val low = TagTerm("Low", listOf("#low"))
        val high = TagTerm("High", listOf("#high"))
        val group = TagGroup("Energy", listOf(low, high))
        val result = apply(BatchChange.Tags(listOf(group to high), emptyList()), select("Paint", "Sort"))
        assertEquals("- [x] Paint #high", result.lines!![4])
        assertEquals("- [ ] Sort screws #high ^abc", result.lines!![5])
        val back = apply(BatchChange.Tags(emptyList(), listOf(low)), select("Paint", "Sort"))
        assertEquals("- [ ] Sort screws ^abc", back.lines!![5])
        assertEquals(note[4], back.lines!![4])
    }

    @Test
    fun nothingToDoWritesNothing() {
        assertNull(apply(BatchChange.Decide(TaskDecision.Delete), emptyList()).lines)
        assertNull(apply(BatchChange.Decide(TaskDecision.Act(TaskAction.Skip)), select("Sort")).lines)
    }

    @Test
    fun movesTasksWithWhatIsBelowThem() {
        val taken = BatchEdit.take(note, select("Sweep", "Find", "Paint"))
        assertEquals(3, taken.done)
        assertEquals(listOf(note[0], note[3], note[5]), taken.rest)
        assertEquals(listOf("- [ ] Old", note[1], note[2], note[4]), BatchEdit.put(listOf("- [ ] Old"), taken.blocks))
        val target = listOf("# Garden", "- [ ] Old", "", "Some text")
        assertEquals(listOf("# Garden", note[1], note[2], note[4], "- [ ] Old", "", "Some text"), BatchEdit.put(target, taken.blocks, gap = 1))
        assertEquals(listOf("# Garden", "- [ ] Old", note[1], note[2], note[4], "", "Some text"), BatchEdit.put(target, taken.blocks, gap = 2))
        assertEquals(listOf("Text", note[1], note[2], note[4], "", "More"), BatchEdit.put(listOf("Text", "", "More"), taken.blocks, gap = 1))
        assertEquals(listOf(listOf("- [ ] Find the broom")), BatchEdit.take(note, select("Find")).blocks)
    }

    @Test
    fun daysAhead() {
        assertEquals(LocalDate.of(2026, 3, 14), BatchEdit.weekend(LocalDate.of(2026, 3, 10)))
        assertEquals(LocalDate.of(2026, 3, 21), BatchEdit.weekend(LocalDate.of(2026, 3, 14)))
        assertEquals(LocalDate.of(2026, 3, 16), BatchEdit.nextWeek(LocalDate.of(2026, 3, 10)))
    }
}
