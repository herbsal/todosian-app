package com.isotjs.todosian.utils

import com.isotjs.todosian.data.model.Todo

/** [waiter] no longer finds the open [blockers] it waits for, by their [ids]. */
data class CutLink(val waiter: LinkedTask, val ids: Set<String>, val blockers: List<Todo>)

/**
 * The "only after … is done" links that end when tasks go to another vault: of tasks that go along
 * ([moved]) and of those that stay ([left]). Links between tasks that move together stay valid.
 */
data class CutLinks(val moved: List<CutLink>, val left: List<CutLink>) {
    val isEmpty: Boolean get() = moved.isEmpty() && left.isEmpty()

    companion object {
        val NONE = CutLinks(emptyList(), emptyList())

        /** [moving] are those that go to [targetVault]. For a [copy] the tasks stay where they are, too. */
        fun of(tasks: List<LinkedTask>, moving: Set<TaskKey>, targetVault: String, copy: Boolean = false): CutLinks {
            val (going, staying) = tasks.filter { !it.todo.isDone }.partition { it.key in moving && it.vault != targetVault }
            if (going.isEmpty()) return NONE
            val leftBehind = if (copy) going + staying else staying
            fun cuts(waiters: List<LinkedTask>, blockers: List<LinkedTask>, along: List<LinkedTask>): List<CutLink> {
                val byId = blockers.filter { it.todo.taskId != null }.groupBy { it.vault to it.todo.taskId }
                val kept = along.mapTo(HashSet()) { it.vault to it.todo.taskId }
                return waiters.mapNotNull { waiter ->
                    val ids = waiter.todo.dependsOn.filter { id -> (waiter.vault to id).let { it in byId && it !in kept } }.toSet()
                    if (ids.isEmpty()) null else {
                        CutLink(waiter, ids, ids.flatMap { byId.getValue(waiter.vault to it) }.map { it.todo })
                    }
                }
            }
            return CutLinks(
                moved = cuts(going, leftBehind, if (copy) emptyList() else going),
                left = if (copy) emptyList() else cuts(staying, going, staying),
            )
        }

        /** The tasks of other notes that wait for open ones of [note], which is to be deleted. */
        fun whenDeleting(note: String, tasks: List<LinkedTask>): List<CutLink> {
            val inNote = tasks.filter { it.note == note }
            // Gone is as good as in a vault that no task is in.
            return of(tasks, inNote.mapTo(HashSet()) { it.key }, targetVault = "\u0000").left
        }

        /** [lines] without the links of [cuts], all of tasks in this note; tasks changed since stay as they are. */
        fun removed(lines: List<String>, cuts: List<CutLink>, markers: TaskMarkers = TaskMarkers.Default): List<String> {
            val result = lines.toMutableList()
            cuts.forEach { cut ->
                val todo = cut.waiter.todo
                val index = MarkdownParser.locateOpenTodo(lines, todo.text, todo.lineIndex, markers) ?: return@forEach
                result[index] = MarkdownParser.withoutDependencies(result[index], cut.ids)
            }
            return result
        }
    }
}
