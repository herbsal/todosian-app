package com.isotjs.todosian.utils

import com.isotjs.todosian.data.model.Todo
import java.time.LocalDate

/**
 * How often each open task was put off, found by comparing its day with the one seen before. This
 * way it does not matter whether it was moved in the app, from a notification or in Obsidian.
 */
object PostponeCount {
    const val DEFAULT_THRESHOLD = 3
    val THRESHOLDS = 2..10

    data class Entry(
        val note: String,
        val text: String,
        val taskId: String?,
        val day: LocalDate,
        val count: Int = 0,
        /** The last day a move was counted on. */
        val countedOn: LocalDate? = null,
        /** The last ✅ of a task with the same text in the note, when a repeating task was done. */
        val doneOn: LocalDate? = null,
    )

    /** What to remember for the next look, and the tasks put off since the last one with their count. */
    data class Look(val entries: List<Entry>, val postponed: List<Pair<LinkedTask, Int>>)

    /** Empty [before]: the first look, which has nothing to compare with. */
    fun look(tasks: List<LinkedTask>, before: List<Entry>, today: LocalDate): Look {
        val byId = before.filter { it.taskId != null }.associateBy { it.note to it.taskId }
        val byText = before.groupBy { it.note to it.text }
        val done = tasks.filter { it.todo.isDone }.groupBy({ it.note to it.todo.text }, { TodoDates.parseDate(it.todo.completionDate) })
        val open = tasks.filter { !it.todo.isDone && CalendarAgenda.dateOf(it.todo) != null && !DecisionTasks.isSomeday(it.todo) }
        val sameText = open.groupingBy { it.note to it.todo.text }.eachCount()

        val entries = mutableListOf<Entry>()
        val postponed = mutableListOf<Pair<LinkedTask, Int>>()
        open.forEach { task ->
            val place = task.note to task.todo.text
            val id = task.todo.taskId
            // Several tasks with the same text and no id cannot be told apart.
            if (id == null && sameText.getValue(place) > 1) return@forEach
            val old = id?.let { byId[task.note to it] } ?: byText[place]?.singleOrNull()?.takeIf { it.taskId == null || id == null }
            val day = CalendarAgenda.dateOf(task.todo) ?: return@forEach
            val doneOn = done[place]?.filterNotNull()?.maxOrNull()
            val fresh = Entry(task.note, task.todo.text, id, day, doneOn = doneOn)
            // Done in between: this is the next time of a repeating task.
            if (old == null || (doneOn != null && (old.doneOn == null || doneOn > old.doneOn))) {
                entries += fresh
                return@forEach
            }
            val counts = day > old.day && old.day <= today && old.countedOn != today && !isNextRepetition(task.todo, old.day, today)
            val count = if (counts) old.count + 1 else old.count
            entries += fresh.copy(count = count, countedOn = if (counts) today else old.countedOn)
            if (counts) postponed += task to count
        }
        return Look(entries, postponed)
    }

    /** [entries] with the count of one task at zero; further moves on [today] do not count either. */
    fun reset(entries: List<Entry>, note: String, text: String, today: LocalDate): List<Entry> =
        entries.map { if (it.note == note && it.text == text) it.copy(count = 0, countedOn = today) else it }

    /** The day of [todo] is the one that follows [oldDay] in its repetition: skipped or done, not put off. */
    private fun isNextRepetition(todo: Todo, oldDay: LocalDate, today: LocalDate): Boolean {
        if (todo.recurrence.isNullOrBlank()) return false
        val before = when {
            todo.dueDate != null -> todo.copy(dueDate = oldDay.toString())
            todo.reminder != null -> todo.copy(reminder = oldDay.toString() + todo.reminder.drop(DATE_LENGTH))
            else -> todo.copy(scheduledDate = oldDay.toString())
        }
        return SkipRepetition.target(before, today) == CalendarAgenda.dateOf(todo)
    }

    fun encode(entries: List<Entry>): String = entries.joinToString("\n") { entry ->
        // The text comes last, as it may hold tabs itself.
        listOf(entry.note, entry.taskId.orEmpty(), entry.day, entry.count, entry.countedOn ?: "", entry.doneOn ?: "", entry.text)
            .joinToString("\t")
    }

    fun decode(stored: String): List<Entry> = stored.lineSequence().mapNotNull { line ->
        val parts = line.split('\t', limit = FIELDS)
        if (parts.size < FIELDS) return@mapNotNull null
        Entry(
            note = parts[0],
            taskId = parts[1].ifEmpty { null },
            day = TodoDates.parseDate(parts[2]) ?: return@mapNotNull null,
            count = parts[3].toIntOrNull() ?: return@mapNotNull null,
            countedOn = TodoDates.parseDate(parts[4]),
            doneOn = TodoDates.parseDate(parts[5]),
            text = parts[6],
        )
    }.toList()

    private const val DATE_LENGTH = 10
    private const val FIELDS = 7
}
