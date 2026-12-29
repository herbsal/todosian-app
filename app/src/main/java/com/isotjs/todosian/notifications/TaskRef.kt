package com.isotjs.todosian.notifications

import android.content.Intent
import com.isotjs.todosian.data.model.Todo
import com.isotjs.todosian.utils.MarkdownParser
import com.isotjs.todosian.utils.TaskMarkers

/** An open task as an intent carries it; it is looked up again in its note when it is needed. */
data class TaskRef(
    val note: String,
    val text: String,
    val line: Int,
    val taskId: String?,
    /** The text with tags as symbols, only for showing it. */
    val display: String,
) {
    /** The line of the task in [lines], or null when it is done or gone. */
    fun locate(lines: List<String>, markers: TaskMarkers): Int? =
        taskId?.let { MarkdownParser.locateOpenTodoById(lines, it, markers) } ?: MarkdownParser.locateOpenTodo(lines, text, line, markers)

    fun findIn(todos: List<Todo>): Todo? {
        val open = todos.filter { !it.isDone }
        return taskId?.let { id -> open.firstOrNull { it.taskId == id } }
            ?: open.filter { it.text == text }.minByOrNull { kotlin.math.abs(it.lineIndex - line) }
    }

    fun writeTo(intent: Intent): Intent = intent
        .putExtra(EXTRA_NOTE, note)
        .putExtra(EXTRA_TEXT, text)
        .putExtra(EXTRA_LINE, line)
        .putExtra(EXTRA_ID, taskId)
        .putExtra(EXTRA_DISPLAY, display)

    companion object {
        private const val EXTRA_NOTE = "note"
        private const val EXTRA_TEXT = "text"
        private const val EXTRA_LINE = "line"
        private const val EXTRA_ID = "task_id"
        private const val EXTRA_DISPLAY = "display"

        fun from(intent: Intent): TaskRef? {
            val text = intent.getStringExtra(EXTRA_TEXT) ?: return null
            return TaskRef(
                note = intent.getStringExtra(EXTRA_NOTE) ?: return null,
                text = text,
                line = intent.getIntExtra(EXTRA_LINE, -1),
                taskId = intent.getStringExtra(EXTRA_ID),
                display = intent.getStringExtra(EXTRA_DISPLAY) ?: text,
            )
        }
    }
}
