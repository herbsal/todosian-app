package com.isotjs.todosian.ui.components

import com.isotjs.todosian.ui.components.PlaceTaskState.Companion.TASK
import com.isotjs.todosian.utils.TagDefinitions
import com.isotjs.todosian.utils.TaskMarkers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaceTaskStateTest {
    private val lines = listOf(
        "---",
        "title: x",
        "---",
        "# Before",
        "- [ ] Invite",
        "- [x] Drinks 📅 2027-01-01",
        "# On the day",
        "- [ ] Grill",
    )

    private fun state(ownLine: Int?) = PlaceTaskState(lines, ownLine, TagDefinitions.EMPTY, TaskMarkers.Default)

    @Test
    fun a_task_from_another_note_starts_at_the_end() {
        val state = state(null)

        assertEquals(listOf(1L, 2L, 3L, 4L, 5L, TASK), state.order)
        assertFalse(state.canMove(down = true))
    }

    @Test
    fun a_tap_puts_the_task_below_the_line() {
        val state = state(7)
        state.placeBelow(1)

        assertEquals(listOf(1L, TASK, 2L, 3L, 4L), state.order)
    }

    @Test
    fun the_start_is_below_the_properties() {
        val state = state(7)
        state.placeFirst()

        assertEquals(TASK, state.order.first())
        assertFalse(state.canMove(down = false))
        assertEquals("---", state.places.moved(state.gap)[2])
    }

    @Test
    fun dragging_passes_one_row_at_a_time() {
        val state = state(7)

        assertEquals(listOf(4L), state.passedBy(TASK, down = false))
        state.move(TASK, down = false)
        assertEquals(listOf(1L, 2L, 3L, TASK, 4L), state.order)
        assertEquals(listOf(4L), state.passedBy(TASK, down = true))
    }

    @Test
    fun rows_show_titles_without_fields() {
        val task = state(null).rows.getValue(3).tasks.single()

        assertEquals("Drinks", task.title)
        assertTrue(task.isDone)
        assertEquals("On the day", state(null).rows.getValue(4).text)
    }
}
