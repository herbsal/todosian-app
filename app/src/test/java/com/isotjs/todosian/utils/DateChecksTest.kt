package com.isotjs.todosian.utils

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

class DateChecksTest {
    private val today = LocalDate.of(2026, 3, 10)

    private fun rowHint(vararg lines: String): DateHint? {
        val tree = TaskTree(MarkdownParser.parse(lines.toList()))
        return DateChecks.rowHint(tree.todos.last(), tree, today)
    }

    @Test
    fun subtasksAfterTheirTaskAreHinted() {
        assertEquals(DateHint.AFTER_PARENT, rowHint("- [ ] Trip 📅 2026-03-20", "  - [ ] Bag 📅 2026-03-21"))
        assertNull(rowHint("- [ ] Trip 📅 2026-03-20", "  - [ ] Bag 📅 2026-03-20"))
        assertNull(rowHint("- [x] Trip 📅 2026-03-20", "  - [ ] Bag 📅 2026-03-21"))
        assertNull(rowHint("- [ ] Trip", "  - [ ] Bag 📅 2026-03-21"))
        assertNull(rowHint("- [ ] Trip 📅 2026-03-20", "  - [ ] Water 📅 2026-03-21 🔁 every day"))
        assertEquals(DateHint.AFTER_NEXT_PARENT, rowHint("- [ ] Clean 📅 2026-03-12 🔁 every week", "  - [ ] Bath 📅 2026-03-22"))
        assertEquals(DateHint.AFTER_PARENT, rowHint("- [ ] Clean 📅 2026-03-12 🔁 every week", "  - [ ] Bath 📅 2026-03-19"))
    }

    @Test
    fun missedRepetitionsAreHintedAndMovedOn() {
        assertEquals(DateHint.MISSED_REPETITION, rowHint("- [ ] Clean 📅 2026-02-17 🔁 every week"))
        assertNull(rowHint("- [ ] Clean 📅 2026-03-04 🔁 every week"))
        assertNull(rowHint("- [ ] Clean 📅 2026-02-17 🔁 every week when done"))
        val meta = MarkdownParser.TasksMeta(dueDate = "2026-02-18", createdDate = "2026-01-01", recurrence = "every week")
        assertEquals(meta.copy(dueDate = "2026-03-11"), DateChecks.missedTo(meta, today))
    }

    @Test
    fun aTasksOwnDatesHaveToFit() {
        val meta = MarkdownParser.TasksMeta(dueDate = "2026-03-12", startDate = "2026-03-13", reminder = "2026-03-13 08:00")
        assertEquals(listOf(DateHint.START_AFTER_DUE, DateHint.REMINDER_AFTER_DUE), DateChecks.hints(meta, null, today))
        assertEquals(emptyList<DateHint>(), DateChecks.hints(meta.copy(startDate = null, reminder = "2026-03-12 08:00"), null, today))
    }

    @Test
    fun relatedTasksMoveOnlyWhenChosen() {
        val lines = listOf("- [ ] Trip 📅 2026-03-20", "  - [ ] Bag 📅 2026-03-18 ⏰ 2026-03-17 08:00", "  - [x] Map 📅 2026-03-18", "  - [ ] Water 📅 2026-03-18 🔁 every day")
        val old = MarkdownParser.TasksMeta(dueDate = "2026-03-20")
        val new = old.copy(dueDate = "2026-03-23")
        assertEquals(lines, DateChecks.applyMoves(lines, 0, old, new, RelatedMoves(), TaskMarkers.Default))
        val moved = DateChecks.applyMoves(lines, 0, old, new, RelatedMoves(shiftSubtasks = true), TaskMarkers.Default)
        assertEquals("  - [ ] Bag ⏰ 2026-03-20 08:00 📅 2026-03-21", moved[1])
        assertEquals(lines.drop(2), moved.drop(2))
        val parent = DateChecks.applyMoves(
            lines, 1, MarkdownParser.TasksMeta(dueDate = "2026-03-18"), MarkdownParser.TasksMeta(dueDate = "2026-03-25"),
            RelatedMoves(moveParent = true), TaskMarkers.Default,
        )
        assertEquals("- [ ] Trip 📅 2026-03-25", parent[0])
    }
}
