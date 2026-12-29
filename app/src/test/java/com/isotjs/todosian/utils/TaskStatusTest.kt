package com.isotjs.todosian.utils

import com.isotjs.todosian.data.conflict.ConflictMerge
import com.isotjs.todosian.data.settings.TaskIdMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** The parts of Obsidian Tasks besides open and done: `[/]`, `[-]`, ❌ and ⛔. */
class TaskStatusTest {
    private val today = LocalDate.of(2026, 3, 10)

    private fun parse(line: String) = MarkdownParser.parse(listOf(line)).single()

    private fun toggle(vararg lines: String, index: Int = 0, plugin: Boolean = true) =
        TaskCompletion.toggle(lines.toList(), index, plugin, today = today)!!

    private fun cancel(vararg lines: String, withSubtasks: Boolean = false, plugin: Boolean = true) =
        TaskCompletion.cancel(lines.toList(), 0, plugin, withSubtasks, today)

    @Test
    fun readsEveryStatus() {
        val started = parse("- [/] Paint the fence 📅 2026-03-12")
        assertFalse(started.isDone)
        assertTrue(started.isInProgress)
        val cancelled = parse("- [-] Paint the fence ❌ 2026-03-09 📅 2026-03-12")
        assertTrue(cancelled.isDone && cancelled.isCancelled)
        assertEquals("2026-03-09", cancelled.cancelledDate)
        assertEquals("2026-03-12", cancelled.dueDate)
        assertTrue(parse("- [X] Paint the fence").isDone)
        assertTrue(MarkdownParser.parse(listOf("- [?] Not known")).isEmpty())
    }

    @Test
    fun dependenciesNoLongerHideTheOtherFields() {
        val todo = parse("- [ ] Paint the fence 📅 2026-03-12 🆔 fence ⛔ sand1,buy-paint")
        assertEquals("Paint the fence", todo.text)
        assertEquals("2026-03-12", todo.dueDate)
        assertEquals("fence", todo.taskId)
        assertEquals(listOf("sand1", "buy-paint"), todo.dependsOn)
        assertEquals(listOf("a", "b"), parse("- [ ] X ⛔️ a , b 🔼").dependsOn)
        // Without an id behind it, it is only a sign.
        assertEquals("No entry ⛔", parse("- [ ] No entry ⛔").text)
    }

    @Test
    fun anEditKeepsWhatItDoesNotKnow() {
        val line = "- [/] Paint 📅 2026-03-12 🆔 fence ⛔ sand1"
        val meta = parse(line).toMeta()
        fun edit(meta: MarkdownParser.TasksMeta?, plugin: Boolean = true) =
            MarkdownParser.editTodo(listOf(line), 0, "Paint it", meta, plugin).single()
        assertEquals("- [/] Paint it 📅 2026-03-12 🆔 fence ⛔ sand1", edit(meta))
        assertEquals("- [/] Paint it 📅 2026-03-12 🆔 fence ⛔ sand1", edit(MarkdownParser.TasksMeta(dueDate = "2026-03-12")))
        assertEquals("- [/] Paint it 📅 2026-03-12 🆔 fence", edit(meta.copy(dependsOn = emptyList())))
        assertEquals("- [/] Paint it 🆔 fence ⛔ sand1", edit(null, plugin = false))
        assertEquals(
            "- [/] Paint it 📅 2026-03-12 🆔 fence ⛔ sand1",
            MarkdownParser.tryEditTodoText(listOf(line), 0, "Paint it")!!.single(),
        )
    }

    @Test
    fun ticksOffStartedTasksAndReopensCancelledOnes() {
        assertEquals(listOf("- [x] Paint ✅ 2026-03-10"), toggle("- [/] Paint"))
        assertEquals(listOf("- [ ] Paint 📅 2026-03-12"), toggle("- [-] Paint 📅 2026-03-12 ❌ 2026-03-09"))
        assertEquals(listOf("- [ ] Paint"), toggle("- [-] Paint ❌ 2026-03-09", plugin = false))
    }

    @Test
    fun theNextDateIsOpenAndWaitsForNothing() {
        val next = "- [ ] Paint 📅 2026-03-17 🔁 every week"
        assertEquals(next, toggle("- [/] Paint 📅 2026-03-10 🔁 every week 🆔 a ⛔ b").first())
        assertEquals(
            listOf(next, "  - [ ] Sand 📅 2026-03-17"),
            toggle("- [/] Paint 📅 2026-03-10 🔁 every week", "  - [x] Sand 📅 2026-03-10 ⛔ b ✅ 2026-03-10").take(2),
        )
    }

    @Test
    fun cancelledStepsDoNotComeBack() {
        val lines = arrayOf("- [ ] Paint 📅 2026-03-10 🔁 every week", "  - [-] Sand ❌ 2026-03-01", "  - [x] Buy paint ✅ 2026-03-09")
        assertEquals(
            listOf(
                "- [ ] Paint 📅 2026-03-17 🔁 every week",
                "  - [ ] Buy paint",
                "- [x] Paint 📅 2026-03-10 🔁 every week ✅ 2026-03-10",
                "  - [-] Sand ❌ 2026-03-01",
                "  - [x] Buy paint ✅ 2026-03-09",
            ),
            toggle(*lines),
        )
        val tree = TaskTree(MarkdownParser.parse(lines.toList()))
        assertEquals(SubtaskProgress(done = 1, total = 1, open = 0), tree.progressOf(tree.at(0)!!))
        // Ticked off by mistake: all of it goes back.
        assertEquals(lines.toList(), toggle(*toggle(*lines).toTypedArray(), index = 2))
    }

    @Test
    fun givingUpWritesNoNextDate() {
        assertEquals(listOf("- [-] Paint 📅 2026-03-10 🔁 every week ❌ 2026-03-10"), cancel("- [ ] Paint 📅 2026-03-10 🔁 every week"))
        assertEquals(listOf("- [-] Paint"), cancel("- [ ] Paint", plugin = false))
        assertNull(cancel("- [x] Paint"))
        val lines = arrayOf("- [ ] Paint", "  - [ ] Sand", "    A note", "  - [x] Buy paint", "- [ ] Mow")
        assertEquals(listOf("- [-] Paint ❌ 2026-03-10") + lines.drop(1), cancel(*lines))
        assertEquals(
            listOf("- [-] Paint ❌ 2026-03-10", "  - [-] Sand ❌ 2026-03-10", "    A note", "  - [x] Buy paint", "- [ ] Mow"),
            cancel(*lines, withSubtasks = true),
        )
    }

    @Test
    fun reopeningACancelledTaskLeavesTheLineAboveIt() {
        // The same words as a next date would have, but giving up never adds one.
        val lines = arrayOf("- [ ] Paint 📅 2026-03-17 🔁 every week", "- [-] Paint 📅 2026-03-10 🔁 every week ❌ 2026-03-10")
        assertEquals(listOf(lines[0], "- [ ] Paint 📅 2026-03-10 🔁 every week"), toggle(*lines, index = 1))
    }

    @Test
    fun startedTasksGetAnIdAndConflictsMergeDependencies() {
        val assigned = TaskIds.assign(listOf("- [ ] Paint"), listOf("- [/] Paint", "- [-] Mow"), TaskIdMode.ALL) { "abc123" }
        assertEquals(listOf("- [/] Paint 🆔 abc123", "- [-] Mow"), assigned)
        val hash = { line: String -> line.hashCode().toLong() }
        assertEquals(
            "- [-] Paint 📅 2026-03-12 ❌ 2026-03-10 ⛔ b",
            ConflictMerge.mergeFields(
                hash("- [ ] Paint 📅 2026-03-12 ⛔ a"),
                "- [-] Paint 📅 2026-03-12 ❌ 2026-03-10 ⛔ a",
                "- [ ] Paint 📅 2026-03-12 ⛔ b",
                TaskMarkers.Default,
                hash,
            ),
        )
    }
}
