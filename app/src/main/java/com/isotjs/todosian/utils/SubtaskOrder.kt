package com.isotjs.todosian.utils

import com.isotjs.todosian.data.model.Todo

/**
 * The order of the steps of a task. A step only changes places with others below the same task and
 * takes its own subtasks along.
 *
 * [root] is the line of the task the steps belong to, null while it is not in a note.
 */
class SubtaskOrder(private val steps: List<SubtaskStep>, private val tree: TaskTree?, private val root: Int?) {
    private fun parentOf(step: SubtaskStep): Int? = if (step.existing == null) root else step.existing.parentLine

    private fun isBelow(step: SubtaskStep, above: SubtaskStep): Boolean {
        val todo = step.existing ?: return false
        val line = above.existing?.lineIndex ?: return false
        return tree?.ancestorsOf(todo).orEmpty().any { it.lineIndex == line }
    }

    private fun blockEnd(index: Int): Int {
        var end = index + 1
        while (end < steps.size && isBelow(steps[end], steps[index])) end++
        return end
    }

    private fun neighbour(index: Int, down: Boolean): Int? {
        val candidates = if (down) blockEnd(index) until steps.size else (index - 1 downTo 0)
        return candidates.firstOrNull { parentOf(steps[it]) == parentOf(steps[index]) }
    }

    /** The step [id] with its own subtasks. */
    fun blockOf(id: Long): List<SubtaskStep> {
        val index = steps.indexOfFirst { it.id == id }
        return if (index < 0) emptyList() else steps.subList(index, blockEnd(index))
    }

    /** The steps that [id] passes when it moves by one place; empty when it can't. */
    fun passedBy(id: Long, down: Boolean): List<SubtaskStep> {
        val index = steps.indexOfFirst { it.id == id }
        if (index < 0) return emptyList()
        val other = neighbour(index, down) ?: return emptyList()
        return if (down) steps.subList(blockEnd(index), blockEnd(other)) else steps.subList(other, index)
    }

    /** The steps with [id] and its neighbour having changed places. */
    fun move(id: Long, down: Boolean): List<SubtaskStep> {
        val index = steps.indexOfFirst { it.id == id }
        if (index < 0) return steps
        val other = neighbour(index, down) ?: return steps
        val first = minOf(index, other)
        val second = maxOf(index, other)
        return steps.subList(0, first) +
            steps.subList(second, blockEnd(second)) +
            steps.subList(blockEnd(first), second) +
            steps.subList(first, blockEnd(first)) +
            steps.subList(blockEnd(second), steps.size)
    }

    /** The steps with the new step [added] after [id], or after the step of the task that [id] is below. */
    fun insertAfter(id: Long, added: SubtaskStep): List<SubtaskStep> {
        val index = steps.indexOfFirst { it.id == id }
        if (index < 0) return steps + added
        val top = (index downTo 0).firstOrNull { parentOf(steps[it]) == root && blockEnd(it) > index } ?: index
        val at = blockEnd(top)
        return steps.subList(0, at) + added + steps.subList(at, steps.size)
    }

    companion object {
        /** The steps are no longer in the order of the note with the new ones at the end. */
        fun isChanged(steps: List<SubtaskStep>): Boolean =
            steps.map { it.existing?.lineIndex ?: Int.MAX_VALUE }.zipWithNext().any { (a, b) -> a > b }

        /**
         * [lines] with the subtasks of the task at [task] in the [order] of their ids; [ids] has them by
         * line. All others, e.g. finished ones, and notes between them keep their place.
         */
        fun write(lines: List<String>, task: Int, ids: List<Long?>, order: List<Long>, markers: TaskMarkers): List<String> {
            val tree = TaskTree(MarkdownParser.parse(lines, markers))
            val root = tree.at(task) ?: return lines
            val rank = order.withIndex().associate { (index, id) -> id to index }

            /** The lines from [from] to [until], which hold the [children]. */
            fun arranged(from: Int, until: Int, children: List<Todo>): List<String> {
                val movable = children.filter { ids[it.lineIndex] in rank }
                val sorted = movable.sortedBy { rank.getValue(ids[it.lineIndex]!!) }
                val placed = movable.zip(sorted).toMap()
                // Of different depth, one could end up below another.
                val indent = children.firstOrNull()?.takeIf { first -> movable != sorted && children.any { it.indentLevel != first.indentLevel } }
                    ?.let { MarkdownParser.indentPrefixOf(lines[it.lineIndex]) }
                val result = mutableListOf<String>()
                var next = from
                for (child in children) {
                    result += lines.subList(next, child.lineIndex)
                    val shown = placed[child] ?: child
                    val block = listOf(lines[shown.lineIndex]) +
                        arranged(shown.lineIndex + 1, MarkdownParser.blockEnd(lines, tree, shown), tree.childrenOf(shown))
                    val own = MarkdownParser.indentPrefixOf(lines[shown.lineIndex])
                    result += if (indent == null) block else block.map { if (it.startsWith(own)) indent + it.removePrefix(own) else it }
                    next = MarkdownParser.blockEnd(lines, tree, child)
                }
                return result + lines.subList(next, until)
            }

            val end = MarkdownParser.blockEnd(lines, tree, root)
            return lines.subList(0, task + 1) + arranged(task + 1, end, tree.childrenOf(root)) + lines.subList(end, lines.size)
        }
    }
}
