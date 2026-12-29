package com.isotjs.todosian.utils

import com.isotjs.todosian.data.model.Todo
import java.time.LocalDate

/** How far the subtasks of a task are; [open] also counts repeating ones, [done] and [total] do not. */
data class SubtaskProgress(val done: Int, val total: Int, val open: Int) {
    /** There were subtasks to finish, and all of them are. */
    val isComplete: Boolean get() = total > 0 && done == total
}

/** The tasks of one note as a tree, by the parents [MarkdownParser.parse] found. */
class TaskTree(todos: List<Todo>) {
    val todos: List<Todo> = todos.sortedBy { it.lineIndex }
    private val byLine = this.todos.associateBy { it.lineIndex }
    private val children = this.todos.filter { it.parentLine != null }.groupBy { it.parentLine }

    /** See [RoutineHistory.daysByText]. */
    internal val doneDays: Map<String, List<LocalDate>> by lazy { RoutineHistory.daysByText(this.todos) }

    /** Task blocks: every task that is not a subtask. */
    val roots: List<Todo> get() = todos.filter { parentOf(it) == null }

    fun at(lineIndex: Int): Todo? = byLine[lineIndex]

    fun parentOf(todo: Todo): Todo? = todo.parentLine?.let(byLine::get)

    /** From the parent up to the task the block starts with. */
    fun ancestorsOf(todo: Todo): List<Todo> = generateSequence(parentOf(todo), ::parentOf).toList()

    fun childrenOf(todo: Todo): List<Todo> = children[todo.lineIndex].orEmpty()

    /** All subtasks at any depth, in file order. */
    fun subtasksOf(todo: Todo): List<Todo> = childrenOf(todo).flatMap { listOf(it) + subtasksOf(it) }

    fun openSubtasksOf(todo: Todo): List<Todo> = subtasksOf(todo).filter { !it.isDone }

    /**
     * The open task that [todo] is edited together with: the topmost one above it, or [todo] itself
     * when it has open subtasks. Null when there is nothing else to edit along with it.
     */
    fun openFamilyOf(todo: Todo): Todo? {
        if (todo.isDone) return null
        return ancestorsOf(todo).takeWhile { !it.isDone }.lastOrNull() ?: todo.takeIf { openSubtasksOf(it).isNotEmpty() }
    }

    /** The task with all its subtasks holds nothing open. */
    fun isFinished(todo: Todo): Boolean = todo.isDone && openSubtasksOf(todo).isEmpty()

    /**
     * Repeating subtasks are left out of [SubtaskProgress.total]: one of them is always open, so
     * the count would never be complete. So are those given up.
     */
    fun progressOf(todo: Todo): SubtaskProgress {
        val subtasks = subtasksOf(todo)
        val counted = subtasks.filter { it.recurrence.isNullOrBlank() && !it.isCancelled }
        return SubtaskProgress(done = counted.count { it.isDone }, total = counted.size, open = subtasks.count { !it.isDone })
    }

    /**
     * Lines of finished repetitions of a subtask that a newer one stands above. Only the latest is
     * worth showing. One that still holds something open is never among them.
     */
    val olderRepetitions: Set<Int> by lazy {
        children.values.flatMap { siblings ->
            siblings.filter { !it.recurrence.isNullOrBlank() && isFinished(it) }
                .groupBy { it.text to it.recurrence }
                .values.flatMap { it.drop(1) }
        }.flatMap { listOf(it) + subtasksOf(it) }.mapTo(HashSet()) { it.lineIndex }
    }
}
