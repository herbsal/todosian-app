package com.isotjs.todosian.utils

import com.isotjs.todosian.data.model.Todo
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** Something about a task's dates that does not fit. */
enum class DateHint {
    /** A subtask is due after its task. */
    AFTER_PARENT,

    /** A subtask is due after its repeating task is due again. */
    AFTER_NEXT_PARENT,

    /** A repeating task is so late that its next date has come too. */
    MISSED_REPETITION,
    START_AFTER_DUE,
    REMINDER_AFTER_DUE,
}

/** What else a changed date moves, chosen in the edit sheet. */
data class RelatedMoves(val shiftSubtasks: Boolean = false, val moveParent: Boolean = false)

/** Looks for dates that do not fit together. It only points them out; nothing is changed unasked. */
object DateChecks {
    /** All hints for a task with [meta] below [parent], for the edit sheet. */
    fun hints(meta: MarkdownParser.TasksMeta, parent: Todo?, today: LocalDate): List<DateHint> = buildList {
        relationHint(meta, parent, today)?.let(::add)
        if (missedTo(meta, today) != null) add(DateHint.MISSED_REPETITION)
        val due = TodoDates.parseDate(meta.dueDate) ?: return@buildList
        if (TodoDates.parseDate(meta.startDate)?.isAfter(due) == true) add(DateHint.START_AFTER_DUE)
        if (TodoDates.parseReminder(meta.reminder)?.toLocalDate()?.isAfter(due) == true) add(DateHint.REMINDER_AFTER_DUE)
    }

    /** The one hint worth a place in the task's row. */
    fun rowHint(todo: Todo, tree: TaskTree, today: LocalDate): DateHint? {
        if (todo.isDone) return null
        val meta = todo.toMeta()
        return relationHint(meta, tree.parentOf(todo), today)
            ?: DateHint.MISSED_REPETITION.takeIf { missedTo(meta, today) != null }
    }

    private fun relationHint(meta: MarkdownParser.TasksMeta, parent: Todo?, today: LocalDate): DateHint? {
        if (parent == null || parent.isDone) return null
        val day = dayOf(meta) ?: return null
        val parentMeta = parent.toMeta()
        val parentDay = dayOf(parentMeta) ?: return null
        val nextParentDay = MarkdownParser.nextMeta(parentMeta, today)?.let(::dayOf)
        return when {
            nextParentDay != null && day > nextParentDay && day > parentDay -> DateHint.AFTER_NEXT_PARENT
            // A subtask that repeats by itself passes the task's day all the time.
            day > parentDay && meta.recurrence.isNullOrBlank() -> DateHint.AFTER_PARENT
            else -> null
        }
    }

    /** [meta] on its first date that is not past, when it is overdue by more than one repetition. */
    fun missedTo(meta: MarkdownParser.TasksMeta, today: LocalDate): MarkdownParser.TasksMeta? {
        val day = dayOf(meta) ?: return null
        if (day >= today) return null
        val next = MarkdownParser.nextMeta(meta, today) ?: return null
        val nextDay = dayOf(next) ?: return null
        if (nextDay > today) return null
        val target = MarkdownParser.nextMeta(meta, today, fromToday = true) ?: return null
        // Still the same task, so what belongs to it stays.
        return target.copy(createdDate = meta.createdDate, id = meta.id)
    }

    /** The open subtasks that a move of [todo] by some days should take along: dated ones without a rhythm of their own. */
    fun movableSubtasks(todo: Todo, tree: TaskTree): List<Todo> =
        tree.openSubtasksOf(todo).filter { it.recurrence.isNullOrBlank() && it.toMeta().day() != null }

    /** Days between the task as it was and as it is being edited; 0 when one of them has no date. */
    fun daysMoved(old: MarkdownParser.TasksMeta, new: MarkdownParser.TasksMeta): Long {
        return ChronoUnit.DAYS.between(dayOf(old) ?: return 0, dayOf(new) ?: return 0)
    }

    /** [meta] moved so that it falls on [day]. */
    fun movedTo(meta: MarkdownParser.TasksMeta, day: LocalDate): MarkdownParser.TasksMeta =
        dayOf(meta)?.let { meta.shifted(ChronoUnit.DAYS.between(it, day)) } ?: meta

    /** Applies the chosen [moves] around the task at [lineIndex], whose fields change from [old] to [new]. */
    fun applyMoves(
        lines: List<String>,
        lineIndex: Int,
        old: MarkdownParser.TasksMeta,
        new: MarkdownParser.TasksMeta,
        moves: RelatedMoves,
        markers: TaskMarkers,
    ): List<String> {
        val tree = TaskTree(MarkdownParser.parse(lines, markers))
        val todo = tree.at(lineIndex) ?: return lines
        val result = lines.toMutableList()
        val days = daysMoved(old, new)
        if (moves.shiftSubtasks && days != 0L) {
            movableSubtasks(todo, tree).forEach { subtask ->
                result[subtask.lineIndex] = MarkdownParser.withMeta(lines[subtask.lineIndex], markers) { it.shifted(days) }
            }
        }
        val parent = tree.parentOf(todo)
        val day = dayOf(new)
        if (moves.moveParent && parent != null && day != null) {
            result[parent.lineIndex] = MarkdownParser.withMeta(lines[parent.lineIndex], markers) { movedTo(it, day) }
        }
        return result
    }

    /** The day a task shows on, as in the calendar: a start date alone is none. */
    fun dayOf(meta: MarkdownParser.TasksMeta): LocalDate? = meta.copy(startDate = null).day()
}
