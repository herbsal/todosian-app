package com.isotjs.todosian.utils

import com.isotjs.todosian.data.model.Todo
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/**
 * Leaves out one time of a repeating task: the same line moves to its next date and stays open, so
 * nothing counts as done.
 */
object SkipRepetition {
    /** The fields of [todo] on the first date after its own that is not past; null when its rule gives none. */
    fun nextMeta(todo: Todo, today: LocalDate): MarkdownParser.TasksMeta? {
        if (todo.isDone) return null
        val meta = todo.toMeta()
        val day = meta.day()
        // "When done" counts from the day it would have been done: its own, or today once that is past.
        val from = if (day != null && day > today) day else today
        val next = MarkdownParser.nextMeta(meta, from, fromToday = true) ?: return null
        val target = next.day() ?: return null
        if (target < today || (day != null && target <= day)) return null
        return next.copy(createdDate = meta.createdDate, dependsOn = meta.dependsOn)
    }

    fun target(todo: Todo, today: LocalDate): LocalDate? = nextMeta(todo, today)?.day()

    /**
     * Moves the task at [lineIndex] to its next date. Its subtasks go along by the same number of
     * days and are open again; those that repeat by themselves or were given up stay as they are.
     */
    fun apply(
        lines: List<String>,
        lineIndex: Int,
        today: LocalDate = LocalDate.now(),
        markers: TaskMarkers = TaskMarkers.Default,
    ): List<String>? {
        val tree = TaskTree(MarkdownParser.parse(lines, markers))
        val todo = tree.at(lineIndex) ?: return null
        val next = nextMeta(todo, today) ?: return null
        val days = ChronoUnit.DAYS.between(todo.toMeta().day() ?: today, next.day() ?: return null)
        val result = lines.toMutableList()
        result[lineIndex] = MarkdownParser.reopenedLine(lines[lineIndex], markers, asCopy = false) { next.copy(id = it.id) }
        fun move(parent: Todo) {
            tree.childrenOf(parent).filter { it.recurrence.isNullOrBlank() && !it.isCancelled }.forEach { step ->
                result[step.lineIndex] = MarkdownParser.reopenedLine(lines[step.lineIndex], markers, asCopy = false) { it.shifted(days) }
                move(step)
            }
        }
        move(todo)
        return result
    }
}
