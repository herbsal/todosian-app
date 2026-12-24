package com.isotjs.todosian.data.model

import android.net.Uri
import com.isotjs.todosian.utils.TaskTree

data class Category(
    val displayName: String,
    val uri: Uri,
    val todoCount: Int,
    val doneCount: Int,
    val dueTodayCount: Int,
    val overdueCount: Int,
    /** The open tasks in file order, for the task preview and the calendar on the home screen. */
    val openTodos: List<Todo> = emptyList(),
    /** All tasks in file order, done ones too, for the widgets. */
    val todos: List<Todo> = emptyList(),
    /** The vault (selected folder) the note belongs to; null when unknown. */
    val vault: Uri? = null,
    /** The note's path inside its vault, without the vault name in front that [displayName] may have. */
    val pathInVault: String = displayName,
) {
    /** [todos] with their subtasks. */
    val tree: TaskTree by lazy { TaskTree(todos) }
}
