package com.isotjs.todosian.utils

import com.isotjs.todosian.data.model.Todo
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** What happens to the open subtasks of a task that is ticked off. */
enum class OpenSubtasks {
    /** They stay open; below a repeating task they go along to its next date. */
    KEEP,

    /** They are ticked off too. */
    COMPLETE,
}

/** The answers to a [CompletionQuestion]; the defaults apply where nobody can be asked (widget, notification). */
data class CompletionOptions(
    val openSubtasks: OpenSubtasks = OpenSubtasks.KEEP,
    /** The next date is the first one that is not past, instead of the rule's next one. */
    val nextFromToday: Boolean = false,
    /** Subtasks whose moved date would already be past are put on today. */
    val overdueSubtasksToday: Boolean = false,
)

/** What to ask before a task is ticked off. */
data class CompletionQuestion(
    val openSubtasks: List<Todo>,
    val repeats: Boolean,
    /** The rule's next date when it is already past, with the first one that is not. */
    val pastNext: Pair<LocalDate, LocalDate>?,
    /** The number of subtasks that would be overdue on the next date, without and with [CompletionOptions.nextFromToday]. */
    private val overdueByRule: Int,
    private val overdueFromToday: Int,
) {
    fun overdueSubtasks(nextFromToday: Boolean): Int = if (nextFromToday) overdueFromToday else overdueByRule

    val isNeeded: Boolean
        get() = openSubtasks.isNotEmpty() || pastNext != null || overdueByRule > 0
}

/**
 * Ticking tasks with subtasks. The next date of a repeating task gets its subtasks again, all open
 * and moved by the same number of days; a subtask that repeats by itself moves over as it is.
 */
object TaskCompletion {
    fun question(todo: Todo, tree: TaskTree, enableTasksPlugin: Boolean, today: LocalDate): CompletionQuestion? {
        if (todo.isDone) return null
        val meta = todo.toMeta()
        val byRule = if (enableTasksPlugin) MarkdownParser.nextMeta(meta, today) else null
        val fromToday = byRule?.let { MarkdownParser.nextMeta(meta, today, fromToday = true) }
        val ruleDay = byRule?.day()
        val todayDay = fromToday?.day()
        val subtasks = if (byRule == null) emptyList() else plainSubtasksOf(todo, tree)
        fun overdue(next: MarkdownParser.TasksMeta?): Int {
            val days = shiftDays(meta, next ?: return 0, today)
            return subtasks.count { it.toMeta().shifted(days).day()?.isBefore(today) == true }
        }
        return CompletionQuestion(
            openSubtasks = tree.openSubtasksOf(todo),
            repeats = byRule != null,
            pastNext = if (ruleDay != null && todayDay != null && ruleDay < today && todayDay > ruleDay) ruleDay to todayDay else null,
            overdueByRule = overdue(byRule),
            overdueFromToday = overdue(fromToday),
        ).takeIf { it.isNeeded }
    }

    /**
     * Ticks the task at [lineIndex] off or on again, with its subtasks; null when there is no task.
     * Lines that are not tasks stay, except notes below a subtask that moves: they move with it.
     */
    fun toggle(
        lines: List<String>,
        lineIndex: Int,
        enableTasksPlugin: Boolean,
        options: CompletionOptions = CompletionOptions(),
        today: LocalDate = LocalDate.now(),
        markers: TaskMarkers = TaskMarkers.Default,
    ): List<String>? {
        val tree = TaskTree(MarkdownParser.parse(lines, markers))
        val todo = tree.at(lineIndex) ?: return null
        if (todo.isDone) {
            if (enableTasksPlugin) takeBackNext(lines, todo, tree, markers)?.let { return it }
            return MarkdownParser.tryToggleLine(lines, lineIndex, enableTasksPlugin, today, markers)
        }
        val hasSubtasks = tree.childrenOf(todo).isNotEmpty()
        val next = if (enableTasksPlugin) MarkdownParser.nextMeta(todo.toMeta(), today, options.nextFromToday) else null
        if (!hasSubtasks || next == null) {
            val withSubtasks = if (options.openSubtasks == OpenSubtasks.COMPLETE) {
                val open = tree.openSubtasksOf(todo).mapTo(HashSet()) { it.lineIndex }
                lines.mapIndexed { index, line ->
                    if (index in open) MarkdownParser.finishedLine(line, enableTasksPlugin, today, markers) else line
                }
            } else {
                lines
            }
            return MarkdownParser.tryToggleLine(withSubtasks, lineIndex, enableTasksPlugin, today, markers, options.nextFromToday)
        }
        return Repetition(lines, tree, options, today, markers).finish(todo, next)
    }

    /**
     * Gives up the task at [lineIndex], with its open subtasks if [withSubtasks]: it no longer needs
     * doing, but stays in the note. A repeating task ends with it. Null when there is no open task.
     */
    fun cancel(
        lines: List<String>,
        lineIndex: Int,
        enableTasksPlugin: Boolean,
        withSubtasks: Boolean,
        today: LocalDate = LocalDate.now(),
        markers: TaskMarkers = TaskMarkers.Default,
    ): List<String>? {
        val tree = TaskTree(MarkdownParser.parse(lines, markers))
        val todo = tree.at(lineIndex)?.takeIf { !it.isDone } ?: return null
        val ended = hashSetOf(lineIndex)
        if (withSubtasks) tree.openSubtasksOf(todo).mapTo(ended) { it.lineIndex }
        return lines.mapIndexed { index, line ->
            if (index in ended) MarkdownParser.cancelledLine(line, enableTasksPlugin, today, markers) else line
        }
    }

    /** The days the subtasks move by when their task goes from [meta] to [next]. */
    private fun shiftDays(meta: MarkdownParser.TasksMeta, next: MarkdownParser.TasksMeta, today: LocalDate): Long =
        ChronoUnit.DAYS.between(meta.day() ?: today, next.day() ?: today)

    /** The subtasks that come back with the next date, not those that repeat by themselves. */
    private fun plainSubtasksOf(todo: Todo, tree: TaskTree): List<Todo> =
        tree.childrenOf(todo).filter { it.recurrence.isNullOrBlank() && !it.isCancelled }.flatMap { listOf(it) + plainSubtasksOf(it, tree) }

    /** Non-task lines right below the task at [line] that are indented deeper: notes on it. */
    private fun notesBelow(lines: List<String>, line: Int): IntRange {
        val indent = MarkdownParser.indentOf(lines[line])
        var end = line
        while (end + 1 < lines.size) {
            val next = lines[end + 1]
            if (next.isBlank() || MarkdownParser.isTaskLine(next) || MarkdownParser.indentOf(next) <= indent) break
            end++
        }
        return line + 1..end
    }

    /** Builds the next block of a repeating task above the finished one. */
    private class Repetition(
        private val lines: List<String>,
        private val tree: TaskTree,
        private val options: CompletionOptions,
        private val today: LocalDate,
        private val markers: TaskMarkers,
    ) {
        private val old = lines.toMutableList<String?>()
        private val new = mutableListOf<String>()
        private val completeOpen = options.openSubtasks == OpenSubtasks.COMPLETE

        fun finish(todo: Todo, next: MarkdownParser.TasksMeta): List<String> {
            val line = lines[todo.lineIndex]
            old[todo.lineIndex] = MarkdownParser.finishedLine(line, true, today, markers)
            new += MarkdownParser.reopenedLine(line, markers, asCopy = false) { next }
            val days = shiftDays(todo.toMeta(), next, today)
            tree.childrenOf(todo).forEach { carry(it, days, moving = false) }
            return lines.subList(0, todo.lineIndex) + new + old.drop(todo.lineIndex).filterNotNull()
        }

        /** [moving]: the parent leaves the old block, so everything below it has to come along. */
        private fun carry(todo: Todo, days: Long, moving: Boolean) {
            when {
                todo.isCancelled -> carryCancelled(todo, moving)
                !todo.recurrence.isNullOrBlank() -> carryRepeating(todo, moving)
                todo.isDone || (completeOpen && !moving) -> {
                    if (moving) old[todo.lineIndex] = null
                    if (!todo.isDone) finishOld(todo)
                    new += MarkdownParser.reopenedLine(lines[todo.lineIndex], markers, asCopy = true) { moved(it, days) }
                    tree.childrenOf(todo).forEach { carry(it, days, moving) }
                }
                else -> {
                    old[todo.lineIndex] = null
                    new += MarkdownParser.reopenedLine(lines[todo.lineIndex], markers, asCopy = false) { moved(it, days) }
                    moveNotes(todo)
                    tree.childrenOf(todo).forEach { carry(it, days, moving = true) }
                }
            }
        }

        private fun carryRepeating(todo: Todo, moving: Boolean) {
            val next = if (completeOpen && !todo.isDone && !moving) MarkdownParser.nextMeta(todo.toMeta(), today, options.nextFromToday) else null
            when {
                next != null -> {
                    finishOld(todo)
                    new += MarkdownParser.reopenedLine(lines[todo.lineIndex], markers, asCopy = true) { next }
                    val days = shiftDays(todo.toMeta(), next, today)
                    tree.childrenOf(todo).forEach { carry(it, days, moving = false) }
                }
                moving || (!todo.isDone && !completeOpen) -> moveAsItIs(todo)
                // Finished repetitions stay with the finished task.
                completeOpen -> (listOf(todo) + tree.openSubtasksOf(todo)).filter { !it.isDone }.forEach(::finishOld)
            }
        }

        /** A step given up does not come back; it only comes along when something open is below it. */
        private fun carryCancelled(todo: Todo, moving: Boolean) {
            val open = tree.openSubtasksOf(todo)
            when {
                moving || (open.isNotEmpty() && !completeOpen) -> moveAsItIs(todo)
                else -> open.forEach(::finishOld)
            }
        }

        private fun moveAsItIs(todo: Todo) = (listOf(todo) + tree.subtasksOf(todo)).forEach {
            old[it.lineIndex] = null
            new += lines[it.lineIndex]
            moveNotes(it)
        }

        private fun moved(meta: MarkdownParser.TasksMeta, days: Long): MarkdownParser.TasksMeta {
            val shifted = meta.shifted(days)
            val day = shifted.day()
            val result = if (options.overdueSubtasksToday && day != null && day < today) {
                shifted.shifted(ChronoUnit.DAYS.between(day, today))
            } else {
                shifted
            }
            return if (result.createdDate != null) result.copy(createdDate = today.toString()) else result
        }

        private fun finishOld(todo: Todo) {
            old[todo.lineIndex] = MarkdownParser.finishedLine(lines[todo.lineIndex], true, today, markers)
        }

        private fun moveNotes(todo: Todo) = notesBelow(lines, todo.lineIndex).forEach {
            old[it] = null
            new += lines[it]
        }
    }

    /**
     * Unticking a repeating task: removes the block of its next date again and gives back what had
     * moved there. Null when there is no such block or it was changed since; it then stays.
     */
    private fun takeBackNext(lines: List<String>, done: Todo, tree: TaskTree, markers: TaskMarkers): List<String>? {
        val doneOn = TodoDates.parseDate(done.completionDate) ?: return null
        val siblings = tree.todos.filter { it.parentLine == done.parentLine && it.lineIndex < done.lineIndex }
        val next = siblings.lastOrNull()?.takeIf { !it.isDone } ?: return null
        val added = tree.subtasksOf(next)
        // Without subtasks the line alone is taken back by the parser.
        if (added.isEmpty() || added.any { it.isDone }) return null
        if (MarkdownParser.withoutTaskId(lines[next.lineIndex]) !in MarkdownParser.nextLinesOf(lines[done.lineIndex], doneOn, markers)) return null
        val blockLines = (listOf(next) + added).flatMap { listOf(it.lineIndex) + notesBelow(lines, it.lineIndex) }.toSet()
        if ((next.lineIndex until done.lineIndex).any { it !in blockLines }) return null

        val days = shiftDays(done.toMeta(), next.toMeta(), doneOn)
        val givenBack = mutableListOf<String>()

        /** False when the block does not look as it was written. */
        fun compare(newTasks: List<Todo>, oldTasks: List<Todo>, top: Boolean): Boolean = newTasks.all { task ->
            val repeats = !task.recurrence.isNullOrBlank()
            val original = oldTasks.firstOrNull { !repeats && it.isDone && !it.isCancelled && it.recurrence.isNullOrBlank() && it.text == task.text }
            when {
                original != null ->
                    task.toMeta().copy(createdDate = null) == original.toMeta().copy(createdDate = null, completionDate = null, dependsOn = null).shifted(days) &&
                        compare(tree.childrenOf(task), tree.childrenOf(original), top = false)
                // It moved here from the finished block. On the day of completion its old date is unknown.
                !top || (!repeats && task.toMeta().day() == doneOn) -> false
                else -> {
                    (listOf(task) + tree.subtasksOf(task)).forEach { moved ->
                        val line = lines[moved.lineIndex]
                        givenBack += if (repeats) line else MarkdownParser.withMeta(line, markers) { it.shifted(-days) }
                        givenBack += notesBelow(lines, moved.lineIndex).map(lines::get)
                    }
                    true
                }
            }
        }
        if (!compare(tree.childrenOf(next), tree.childrenOf(done), top = true)) return null

        val lastOld = (listOf(done) + tree.subtasksOf(done)).maxOf { it.lineIndex }
        val end = notesBelow(lines, lastOld).last.coerceAtLeast(lastOld)
        val block = lines.subList(done.lineIndex, end + 1)
        val reopened = MarkdownParser.reopenedLine(block.first(), markers, asCopy = false) { it }
        return lines.subList(0, next.lineIndex) + reopened + block.drop(1) + givenBack + lines.drop(end + 1)
    }

    /**
     * The task to offer ticking off after a change: its last open subtask was just finished, while
     * the task itself is still open.
     */
    fun parentToOffer(before: List<String>, after: List<String>, markers: TaskMarkers): Todo? {
        val old = TaskTree(MarkdownParser.parse(before, markers))
        val new = TaskTree(MarkdownParser.parse(after, markers))
        val oldUnfinished = old.todos.filter { !it.isDone && old.progressOf(it).let { p -> p.total > 0 && !p.isComplete } }
            .mapTo(HashSet()) { it.text }
        return new.todos.lastOrNull { !it.isDone && it.text in oldUnfinished && new.progressOf(it).isComplete }
    }
}
