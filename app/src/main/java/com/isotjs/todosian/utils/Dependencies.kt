package com.isotjs.todosian.utils

import com.isotjs.todosian.data.model.Todo

/** A task with where it is: its [note] and the [vault] of that, both as URI strings; [listName] only to show it. */
data class LinkedTask(val vault: String, val note: String, val todo: Todo, val listName: String = "") {
    val key: TaskKey get() = TaskKey(note, todo.lineIndex)
}

data class TaskKey(val note: String, val line: Int)

/**
 * Which tasks wait for others (`⛔ id` in Obsidian Tasks). A task waits while any task it depends on
 * is open. An id that no task of its vault has holds nothing up, and neither does a task that waits
 * for it in turn, so tasks waiting for each other never disappear. Subtasks do not wait along.
 */
class Dependencies(tasks: List<LinkedTask>) {
    private val open = tasks.filter { !it.todo.isDone }
    private val dependent = open.filter { it.todo.dependsOn.isNotEmpty() }

    /** Open tasks by vault and id; empty when nothing depends on anything. */
    private val byId: Map<Pair<String, String>, List<LinkedTask>> =
        if (dependent.isEmpty()) emptyMap() else {
            open.mapNotNull { task -> task.todo.taskId?.let { (task.vault to it) to task } }.groupBy({ it.first }, { it.second })
        }

    private val waitersOf: Map<TaskKey, List<LinkedTask>> =
        dependent.flatMap { waiter -> direct(waiter.vault, waiter.todo).map { it.key to waiter } }
            .groupBy({ it.first }, { it.second })
            .mapValues { (_, waiters) -> waiters.distinctBy { it.key } }

    private fun direct(vault: String, todo: Todo): List<LinkedTask> =
        todo.dependsOn.flatMap { byId[vault to it].orEmpty() }

    /** The open tasks [todo] waits for. */
    fun blockersOf(vault: String, todo: Todo): List<LinkedTask> {
        if (todo.isDone || todo.dependsOn.isEmpty()) return emptyList()
        return direct(vault, todo).filterNot { reaches(it, todo.taskId) }.distinctBy { it.key }
    }

    fun isWaiting(vault: String, todo: Todo): Boolean = blockersOf(vault, todo).isNotEmpty()

    fun isWaiting(task: LinkedTask): Boolean = isWaiting(task.vault, task.todo)

    /** The open tasks that wait for the task at [key]. */
    fun waitersOf(key: TaskKey): List<LinkedTask> =
        waitersOf[key].orEmpty().filter { waiter -> blockersOf(waiter.vault, waiter.todo).any { it.key == key } }

    /** All tasks that wait now. */
    fun waiting(): List<LinkedTask> = dependent.filter(::isWaiting)

    /**
     * What to do first for the waiting tasks among those [due] says are due: every task that is not
     * waiting itself and holds one of them up, directly or through others, with the earliest of them.
     */
    fun holdingUp(due: (LinkedTask) -> Boolean): Map<TaskKey, HeldUp> {
        val result = LinkedHashMap<TaskKey, HeldUp>()
        dependent.filter { isWaiting(it) && due(it) }
            .sortedBy { DailyFocusFilter.dayOf(it.todo) ?: "" }
            .forEach { waiter ->
                val seen = HashSet<TaskKey>()
                fun visit(task: LinkedTask) {
                    val blockers = blockersOf(task.vault, task.todo).filter { seen.add(it.key) }
                    blockers.forEach { blocker ->
                        if (isWaiting(blocker)) visit(blocker) else result.getOrPut(blocker.key) { HeldUp(blocker, waiter) }
                    }
                }
                visit(waiter)
            }
        return result
    }

    /** Whether [from] waits for the task [id], directly or through others. */
    private fun reaches(from: LinkedTask, id: String?): Boolean {
        if (id == null) return false
        val seen = HashSet<TaskKey>()
        val queue = ArrayDeque(listOf(from))
        while (queue.isNotEmpty()) {
            val task = queue.removeFirst()
            if (task.todo.taskId == id) return true
            if (seen.add(task.key)) queue.addAll(direct(task.vault, task.todo))
        }
        return false
    }

    /** Whether [waiter] could wait for [blocker] without both ending up waiting for each other. */
    fun canWaitFor(waiter: LinkedTask, blocker: LinkedTask): Boolean =
        waiter.vault == blocker.vault && waiter.key != blocker.key && !reaches(blocker, waiter.todo.taskId)

    /**
     * The open tasks [waiter] can wait for that have all the words of [query]: those of its own note
     * first. Leaves out [without], e.g. the tasks above it, and those it waits for already.
     */
    fun choicesFor(waiter: LinkedTask, query: String, without: Set<TaskKey> = emptySet()): List<LinkedTask> {
        val words = query.lowercase().split(' ').filter { it.isNotBlank() }
        return open.filter { task ->
            val text = task.todo.text.lowercase()
            task.key !in without && words.all { it in text } && task.todo.taskId !in waiter.todo.dependsOn && canWaitFor(waiter, task)
        }.sortedBy { it.note != waiter.note }
    }

    /** What a view of due tasks shows, e.g. the daily focus. */
    fun focus(due: (LinkedTask) -> Boolean): FocusTasks = FocusTasks(this, due)

    companion object {
        val NONE = Dependencies(emptyList())
    }
}

/** The tasks [due] says are due without those that wait, but with what holds these up. */
class FocusTasks internal constructor(private val links: Dependencies, private val due: (LinkedTask) -> Boolean) {
    private val heldUp = links.holdingUp(due)

    operator fun contains(task: LinkedTask): Boolean = (due(task) && !links.isWaiting(task)) || task.key in heldUp

    /** The due task that waits for the one at [key]. */
    fun waiterOf(key: TaskKey): Todo? = heldUp[key]?.waiter?.todo
}

/** [blocker] should be done first: [waiter], which is due, waits for it. */
data class HeldUp(val blocker: LinkedTask, val waiter: LinkedTask)
