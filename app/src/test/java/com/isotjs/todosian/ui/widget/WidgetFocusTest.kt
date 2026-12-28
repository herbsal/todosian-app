package com.isotjs.todosian.ui.widget

import androidx.datastore.preferences.core.mutablePreferencesOf
import com.isotjs.todosian.data.model.Todo
import com.isotjs.todosian.data.settings.DailyFocusMode
import com.isotjs.todosian.data.settings.DailyFocusRange
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WidgetFocusTest {

    private val today = LocalDate.parse("2026-11-21")

    /** The days ago, of -1 (tomorrow) to 5, whose tasks the focus shows. */
    private fun WidgetFocus.daysShown(isDone: Boolean): List<Int> = (-1..5).filter { ago ->
        val due = today.minusDays(ago.toLong()).toString()
        matches(Todo(id = "", text = "Task", isDone = isDone, lineIndex = 0, dueDate = due), today)
    }

    @Test
    fun `open, overdue and completed tasks have their own periods`() {
        val focus = WidgetFocus(today = true, overdueDays = 3, doneDays = 1)
        assertEquals(listOf(0, 1, 2, 3), focus.daysShown(isDone = false))
        assertEquals(listOf(0, 1), focus.daysShown(isDone = true))
    }

    @Test
    fun `each part can be off`() {
        val onlyOverdue = WidgetFocus(today = false, overdueDays = 2, doneDays = WidgetFocus.OFF)
        assertEquals(listOf(1, 2), onlyOverdue.daysShown(isDone = false))
        assertEquals(emptyList<Int>(), onlyOverdue.daysShown(isDone = true))

        val onlyDone = WidgetFocus(today = false, overdueDays = WidgetFocus.OFF, doneDays = 0)
        assertEquals(emptyList<Int>(), onlyDone.daysShown(isDone = false))
        assertEquals(listOf(0), onlyDone.daysShown(isDone = true))
        assertNull(onlyDone.openRange)
        assertTrue(onlyDone.showsAnything)
        assertFalse(onlyDone.copy(doneDays = WidgetFocus.OFF).showsAnything)
    }

    @Test
    fun `no limit shows all earlier days but nothing upcoming or undated`() {
        val focus = WidgetFocus(overdueDays = WidgetFocus.NO_LIMIT, doneDays = WidgetFocus.NO_LIMIT)
        assertEquals((0..5).toList(), focus.daysShown(isDone = false))
        assertEquals((0..5).toList(), focus.daysShown(isDone = true))
        assertFalse(focus.matches(Todo(id = "", text = "Task", isDone = true, lineIndex = 0), today))
    }

    @Test
    fun `a range of the app converts there and back`() {
        listOf(
            DailyFocusRange(DailyFocusMode.TODAY),
            DailyFocusRange(DailyFocusMode.TODAY_AND_OVERDUE, 3),
            DailyFocusRange(DailyFocusMode.TODAY_AND_OVERDUE),
            DailyFocusRange(DailyFocusMode.OVERDUE),
        ).forEach { assertEquals(it, WidgetFocus.of(it, doneDays = 0).openRange) }
    }

    @Test
    fun `a widget set up earlier keeps showing the same tasks`() {
        val prefs = mutablePreferencesOf()
        prefs[KEY_SELECTED_FOCUS_MODE] = "TODAY_AND_OVERDUE"
        prefs[KEY_SELECTED_FOCUS_OVERDUE_DAYS] = 3
        assertEquals(WidgetFocus(today = true, overdueDays = 3, doneDays = 3), WidgetFocus.from(prefs))

        prefs[KEY_SHOW_COMPLETED] = false
        assertEquals(WidgetFocus(today = true, overdueDays = 3, doneDays = WidgetFocus.OFF), WidgetFocus.from(prefs))

        prefs[KEY_SHOW_COMPLETED] = true
        prefs[KEY_SELECTED_FOCUS_MODE] = "TODAY"
        prefs[KEY_SELECTED_FOCUS_OVERDUE_DAYS] = 0
        assertEquals(WidgetFocus(today = true, overdueDays = WidgetFocus.OFF, doneDays = 0), WidgetFocus.from(prefs))
    }

    @Test
    fun `saving anew frees the focus from the switch for lists`() {
        val prefs = mutablePreferencesOf()
        prefs[KEY_SELECTED_FOCUS_MODE] = "TODAY"
        WidgetSelection.from(prefs).writeTo(prefs)
        prefs[KEY_SHOW_COMPLETED] = false
        assertEquals(WidgetFocus(today = true, overdueDays = WidgetFocus.OFF, doneDays = 0), WidgetFocus.from(prefs))
        assertNull(prefs[KEY_SELECTED_FOCUS_MODE])
    }
}
