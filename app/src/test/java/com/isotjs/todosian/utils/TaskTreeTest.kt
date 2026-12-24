package com.isotjs.todosian.utils

import com.isotjs.todosian.data.settings.TodoSort
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TaskTreeTest {
    private fun tree(vararg lines: String) = TaskTree(MarkdownParser.parse(lines.toList()))

    private fun TaskTree.parentText(text: String) = parentOf(todos.first { it.text == text })?.text

    @Test
    fun findsParentsAcrossNotesAndBlankLinesButNotAcrossOtherItems() {
        val tree = tree(
            "- [ ] Trip", "  Some note", "", "\t- [ ] Tickets", "\t\t- [x] Compare",
            "- Shopping", "    - [ ] Milk",
            "- [ ] Garden", "# Next", "  - [ ] Loose",
            "- [ ] Cake", "  - Dough", "    - [ ] Flour",
        )
        assertEquals("Trip", tree.parentText("Tickets"))
        assertEquals("Tickets", tree.parentText("Compare"))
        assertNull(tree.parentText("Milk"))
        assertNull(tree.parentText("Loose"))
        assertEquals("Cake", tree.parentText("Flour"))
        assertEquals(listOf("Tickets", "Compare"), tree.subtasksOf(tree.roots.first()).map { it.text })
    }

    @Test
    fun repeatingSubtasksDoNotCountAsProgress() {
        val tree = tree(
            "- [ ] House", "  - [ ] Water 📅 2026-01-03 🔁 every day", "  - [x] Water 📅 2026-01-02 🔁 every day ✅ 2026-01-02",
            "  - [x] Water 📅 2026-01-01 🔁 every day ✅ 2026-01-01", "  - [x] Key", "  - [ ] Mail",
        )
        assertEquals(SubtaskProgress(done = 1, total = 2, open = 2), tree.progressOf(tree.roots.single()))
        assertEquals(setOf(3), tree.olderRepetitions)
        assertFalse(tree.progressOf(tree.roots.single()).isComplete)
    }

    @Test
    fun aBlockStaysActiveUntilEverythingIsDone() {
        val tree = tree("- [ ] Tires", "- [x] Party", "  - [ ] Invite", "  - [x] Room", "- [ ] Dentist", "- [x] Glass", "- [x] Move", "  - [x] Boxes")
        val sections = ListBlocks.sections(tree, TodoSorting.sortBlocks(tree, TodoSort.FILE_ORDER)) { true }
        assertEquals(listOf("Tires", "Party", "Invite", "Room", "Dentist"), sections.active.map { it.todo.text })
        assertEquals(listOf("Glass", "Move", "Boxes"), sections.completed.map { it.todo.text })
        assertEquals(3, sections.openCount)
        assertEquals(listOf(1, 3, 3, 3, 1), sections.active.map { it.cardSize })
        assertEquals(listOf(0, 1, 1), sections.active.subList(1, 4).map { it.place.depth })
        assertTrue(sections.active[1].place.hasRowsBelow)
        assertFalse(sections.active[2].place.isLast)
        assertTrue(sections.active[3].place.isLast)
    }

    @Test
    fun aFilterKeepsTheTaskAMatchingSubtaskBelongsTo() {
        val tree = tree("- [ ] Party", "  - [ ] Invite #5min", "  - [ ] Cake", "- [ ] Tires")
        val rows = ListBlocks.sections(tree, TodoSorting.sortBlocks(tree, TodoSort.FILE_ORDER)) { "#5min" in it.text }
        assertEquals(listOf("Party" to true, "Invite #5min" to false), rows.active.map { it.todo.text to it.isContext })
        assertEquals(1, rows.openCount)
    }

    @Test
    fun rowsNestBelowTheNearestTaskShown() {
        val tree = tree("- [ ] A", "  - [ ] B", "    - [ ] C", "  - [ ] D", "- [ ] E", "  - [ ] F")
        fun arrange(vararg texts: String) = TaskRows.arrange(
            texts.map { text -> tree.todos.first { it.text == text } }, { it.lineIndex }, { todo -> tree.ancestorsOf(todo).map { it.lineIndex } },
        )
        val rows = arrange("D", "F", "C", "A")
        assertEquals(listOf("F", "A", "D", "C"), rows.map { it.item.text })
        assertEquals(listOf(true, false, false, true), rows.map { it.needsParentName })
        val all = arrange("A", "B", "C", "D")
        assertEquals(listOf(true), all[2].place.lines)
        assertEquals(2, all[2].place.depth)
    }
}
