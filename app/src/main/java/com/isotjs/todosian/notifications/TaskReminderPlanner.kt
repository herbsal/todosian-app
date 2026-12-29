package com.isotjs.todosian.notifications

import com.isotjs.todosian.data.settings.ReminderRepeat
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/** An open todo with a ⏰ reminder, found in the note [fileKey] (its URI as a string). */
data class ReminderCandidate(
    val fileKey: String,
    val text: String,
    val reminder: LocalDateTime,
    val lineIndex: Int,
    /** True when the reminder comes from a reminder profile rather than a ⏰ in the line. */
    val fromProfile: Boolean = false,
    /** Overrides the "Remind again" setting, set by a profile rule. */
    val repeat: ReminderRepeat? = null,
    /** The task as the notification shows it, tags as symbols per the display setting. */
    val displayText: String? = null,
    /** The task's 🆔 (or `^block` id); with it, the reminder survives text changes. */
    val taskId: String? = null,
    /** The task has a date but no time; it reminds on that day at the time from the settings. */
    val dayOnly: Boolean = false,
    /** For a subtask, the task it belongs to, as the notification shows it. */
    val parentText: String? = null,
    /** Subtasks for the same day that this reminder tells along, as the notification shows them. */
    val steps: List<String> = emptyList(),
    /** What has to be done first, as the notification shows it. */
    val waitsFor: String? = null,
)

data class PlannedReminder(
    val key: String,
    val candidate: ReminderCandidate,
    val triggerAt: LocalDateTime,
)

/** Reminders for tasks with a date but no time. Free of Android types for tests. */
object DayReminderPlanner {
    /**
     * The reminder of a task on its [date] at [time]; null when it has none. A ⏰ on the task wins,
     * and so does a profile reminder on the same day ([fromProfile]). It never repeats: "remind
     * again" is meant for tasks with ⏰.
     */
    fun candidate(
        fileKey: String,
        text: String,
        lineIndex: Int,
        taskId: String?,
        date: LocalDate?,
        time: LocalTime,
        hasOwnReminder: Boolean,
        fromProfile: List<ReminderCandidate> = emptyList(),
    ): ReminderCandidate? {
        if (date == null || hasOwnReminder) return null
        if (fromProfile.any { it.lineIndex == lineIndex && it.reminder.toLocalDate() == date }) return null
        return ReminderCandidate(
            fileKey = fileKey,
            text = text,
            reminder = date.atTime(time),
            lineIndex = lineIndex,
            repeat = ReminderRepeat.OFF,
            taskId = taskId,
            dayOnly = true,
        )
    }

    /**
     * A task and its subtasks for the same day, all without a time, remind once: the subtasks move
     * into the reminder of the task furthest up. [ancestorsOf] gives the lines above a task's line,
     * nearest first; the [candidates] are those of one note.
     */
    fun merge(candidates: List<ReminderCandidate>, ancestorsOf: (lineIndex: Int) -> List<Int>): List<ReminderCandidate> {
        val dayOnly = candidates.filter { it.dayOnly }.associateBy { it.lineIndex }
        val hostOf = dayOnly.values.mapNotNull { candidate ->
            ancestorsOf(candidate.lineIndex).lastOrNull { dayOnly[it]?.reminder == candidate.reminder }?.let { candidate.lineIndex to it }
        }.toMap()
        if (hostOf.isEmpty()) return candidates
        val stepsOf = hostOf.keys.sorted().groupBy(hostOf::getValue) { line -> dayOnly.getValue(line).let { it.displayText ?: it.text } }
        return candidates.filterNot { it.dayOnly && it.lineIndex in hostOf }
            .map { if (it.dayOnly) it.copy(steps = stepsOf[it.lineIndex].orEmpty()) else it }
    }
}

/** Decides which reminder alarms should exist. Kept free of Android types so it can be unit tested. */
object TaskReminderPlanner {
    /** AlarmManager allows a few hundred alarms per app; the nearest ones are enough. */
    const val MAX_ALARMS = 100

    /** Reminders missed while the phone was off are still shown if they are at most this old. */
    val CATCH_UP: Duration = Duration.ofHours(24)

    private const val SEPARATOR = '\u001F'

    /**
     * Identifies a reminder by note, text and time, so it survives lines moving around in the file.
     * A task with an id is identified by the id instead of its text.
     */
    fun keyOf(candidate: ReminderCandidate): String {
        val task = candidate.taskId?.let { ID_PREFIX + it } ?: candidate.text
        // Without a time of its own the day counts, so changing the setting does not remind twice.
        val at = if (candidate.dayOnly) candidate.reminder.toLocalDate() else candidate.reminder
        return "${candidate.fileKey}$SEPARATOR$task$SEPARATOR$at"
    }

    private const val ID_PREFIX = "\u0000id:"

    /**
     * Keeps "already shown" across edits that Markdown cannot tell apart from a new task: a note
     * that was renamed ([renamedFiles], old to new key) and a task whose text changed while its
     * note and reminder time stayed. The second only counts when exactly one shown reminder and
     * one new reminder share note and time, so two tasks are never mixed up.
     */
    fun carryOverNotified(
        lastNotified: Map<String, LocalDateTime>,
        candidates: List<ReminderCandidate>,
        renamedFiles: Map<String, String> = emptyMap(),
    ): Map<String, LocalDateTime> {
        if (lastNotified.isEmpty()) return lastNotified
        val result = HashMap<String, LocalDateTime>()
        // Old keys under the note's current name.
        lastNotified.forEach { (key, at) ->
            val parts = key.split(SEPARATOR)
            val file = finalName(parts[0], renamedFiles)
            val moved = if (file != parts[0] && parts.size == 3) "$file$SEPARATOR${parts[1]}$SEPARATOR${parts[2]}" else key
            result[moved] = maxOf(at, result[moved] ?: at)
        }
        val keys = candidates.distinctBy { keyOf(it) }.associateBy { keyOf(it) }
        val unmatchedOld = result.keys.filter { it !in keys }
        val unmatchedNew = keys.keys.filter { it !in result }
        fun slot(key: String): String? = key.split(SEPARATOR).takeIf { it.size == 3 }?.let { "${it[0]}$SEPARATOR${it[2]}" }
        // A task with an id keeps its state when it moves to another note.
        fun idSlot(key: String): String? = key.split(SEPARATOR)
            .takeIf { it.size == 3 && it[1].startsWith(ID_PREFIX) }?.let { "${it[1]}$SEPARATOR${it[2]}" }
        val newById = unmatchedNew.mapNotNull { key -> idSlot(key)?.let { it to key } }.groupBy({ it.first }, { it.second })
        val takenOld = HashSet<String>()
        val takenNew = HashSet<String>()
        unmatchedOld.forEach { old ->
            val new = newById[idSlot(old) ?: return@forEach]?.singleOrNull() ?: return@forEach
            result[new] = maxOf(result.getValue(old), result[new] ?: result.getValue(old))
            takenOld.add(old)
            takenNew.add(new)
        }
        val oldBySlot = unmatchedOld.filter { it !in takenOld }.groupBy { slot(it) }
        val newBySlot = unmatchedNew.filter { it !in takenNew }.groupBy { slot(it) }
        oldBySlot.forEach { (slot, old) ->
            val new = newBySlot[slot] ?: return@forEach
            if (slot != null && old.size == 1 && new.size == 1) result[new.single()] = result.getValue(old.single())
        }
        return result.filterKeys { it in keys }
    }

    /** Follows a chain of renames (A to B, then B to C) to the last name. */
    private fun finalName(file: String, renamedFiles: Map<String, String>): String {
        var current = file
        repeat(renamedFiles.size) { current = renamedFiles[current] ?: return current }
        return current
    }

    /** The note part of a key made by [keyOf]. */
    fun fileKeyOf(key: String): String = key.substringBefore(SEPARATOR)

    /** What an alarm carries; an alarm whose signature did not change is left as it is. */
    fun signatureOf(planned: PlannedReminder): String =
        "${planned.triggerAt}$SEPARATOR${planned.candidate.lineIndex}$SEPARATOR${planned.candidate.fromProfile}$SEPARATOR" +
            "${planned.candidate.displayText}$SEPARATOR${planned.candidate.text}$SEPARATOR" +
            "${planned.candidate.parentText}$SEPARATOR${planned.candidate.steps.joinToString("\n")}" +
            planned.candidate.waitsFor?.let { "$SEPARATOR$it" }.orEmpty()

    /**
     * [previouslyPlanned] are the keys that already had an alarm. A task without a time only
     * catches up on a missed reminder if it had one: a task added for today at noon does not ring
     * at once for this morning.
     */
    fun plan(
        candidates: List<ReminderCandidate>,
        now: LocalDateTime,
        lastNotified: Map<String, LocalDateTime>,
        repeat: ReminderRepeat,
        previouslyPlanned: Set<String> = emptySet(),
    ): List<PlannedReminder> {
        return candidates
            .distinctBy { keyOf(it) }
            .mapNotNull { candidate ->
                val key = keyOf(candidate)
                val tooLate = candidate.dayOnly && candidate.reminder.isBefore(now) && key !in lastNotified && key !in previouslyPlanned
                if (tooLate) return@mapNotNull null
                val trigger = triggerFor(candidate.reminder, lastNotified[key], now, candidate.repeat ?: repeat)
                    ?: return@mapNotNull null
                PlannedReminder(key, candidate, trigger)
            }
            .sortedBy { it.triggerAt }
            .take(MAX_ALARMS)
    }

    private fun triggerFor(
        reminder: LocalDateTime,
        lastNotified: LocalDateTime?,
        now: LocalDateTime,
        repeat: ReminderRepeat,
    ): LocalDateTime? {
        if (lastNotified == null) {
            if (reminder.isBefore(now.minus(CATCH_UP))) return null
            return maxOf(reminder, now)
        }
        val interval = repeat.interval ?: return null
        return maxOf(lastNotified.plus(interval), now)
    }
}

val ReminderRepeat.interval: Duration?
    get() = when (this) {
        ReminderRepeat.OFF -> null
        ReminderRepeat.HOURLY -> Duration.ofHours(1)
        ReminderRepeat.DAILY -> Duration.ofDays(1)
    }
