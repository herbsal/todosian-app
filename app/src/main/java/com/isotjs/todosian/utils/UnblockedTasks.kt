package com.isotjs.todosian.utils

/** Which tasks no longer have to wait since the last look. */
object UnblockedTasks {
    /** All that wait now, by [keyOf], to compare with next time, and those that were set free. */
    data class Look(val waiting: Set<String>, val freed: List<LinkedTask>)

    /** Null [before]: the first look, which has nothing to compare with. */
    fun look(tasks: List<LinkedTask>, links: Dependencies, before: Set<String>?): Look {
        val waiting = links.waiting().mapTo(HashSet(), ::keyOf)
        // A task that lost its ⛔ was changed itself; that is no news.
        val freed = if (before.isNullOrEmpty()) emptyList() else {
            tasks.filter { !it.todo.isDone && it.todo.dependsOn.isNotEmpty() }
                .filter { task -> keyOf(task).let { it in before && it !in waiting } }
        }
        return Look(waiting, freed)
    }

    /** Survives the task moving within its note. */
    fun keyOf(task: LinkedTask): String = task.note + "\n" + (task.todo.taskId ?: task.todo.text)

    /** The ids of the open tasks in [before] that are not open in [after] any more. */
    fun closedIds(before: List<String>, after: List<String>): Set<String> = openIds(before) - openIds(after)

    private fun openIds(lines: List<String>): Set<String> =
        lines.filter { MarkdownParser.isOpenTaskLine(it) }.mapNotNullTo(HashSet(), MarkdownParser::taskIdOf)
}
