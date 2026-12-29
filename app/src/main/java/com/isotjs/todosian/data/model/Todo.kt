package com.isotjs.todosian.data.model

enum class TasksPriority {
    LOWEST,
    LOW,
    NONE,
    MEDIUM,
    HIGH,
    HIGHEST,
}

fun TasksPriority?.priorityRank(): Int {
    return when (this) {
        TasksPriority.HIGHEST -> 5
        TasksPriority.HIGH -> 4
        TasksPriority.MEDIUM -> 3
        TasksPriority.LOW -> 2
        TasksPriority.LOWEST -> 1
        TasksPriority.NONE, null -> 0
    }
}

data class Todo(
    val id: String,
    val text: String,
    /** Nothing left to do: finished (`[x]`) or [isCancelled]. */
    val isDone: Boolean,
    val lineIndex: Int,
    val indentLevel: Int = 0,

    // Obsidian Tasks plugin metadata (Tasks Emoji Format)
    val dueDate: String? = null, // 📅 YYYY-MM-DD
    val startDate: String? = null, // 🛫 YYYY-MM-DD
    val scheduledDate: String? = null, // ⏳ YYYY-MM-DD
    val completionDate: String? = null, // ✅ YYYY-MM-DD
    val createdDate: String? = null, // ➕ YYYY-MM-DD
    val priority: TasksPriority? = null,
    val recurrence: String? = null, // 🔁 <text>
    val onCompletion: String? = null, // 🏁 keep|delete
    val reminder: String? = null, // ⏰ yyyy-MM-dd HH:mm
    /** Stable id of the task: its 🆔 value, or `^id` for an Obsidian block id. Hidden in the app. */
    val taskId: String? = null,
    /** Line of the task this one is a subtask of; null for a task of its own. */
    val parentLine: Int? = null,
    /** `[-]` in Obsidian Tasks: not needed any more. Such a task is also [isDone]. */
    val isCancelled: Boolean = false,
    /** `[/]` in Obsidian Tasks: started, still open. */
    val isInProgress: Boolean = false,
    val cancelledDate: String? = null, // ❌ YYYY-MM-DD
    /** The 🆔 values of the tasks this one waits for. */
    val dependsOn: List<String> = emptyList(), // ⛔ id,id
)
