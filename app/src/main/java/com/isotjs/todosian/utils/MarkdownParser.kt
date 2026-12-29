package com.isotjs.todosian.utils

import com.isotjs.todosian.data.model.TasksPriority
import com.isotjs.todosian.data.model.Todo
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.UUID
import kotlin.math.abs

data class TaskMarkers(
    val created: String = "➕",
    val start: String = "🛫",
    val scheduled: String = "⏳",
    val due: String = "📅",
    val done: String = "✅",
    val recurrence: String = "🔁",
) {
    companion object {
        val Default = TaskMarkers()
    }
}

private const val ON_COMPLETION_MARKER = "🏁"
private const val ON_COMPLETION_DELETE = "delete"

/** Enough for a daily task left alone for over ten years. */
private const val MAX_SKIPPED_REPETITIONS = 4000

/** Todosian's own reminder field, written right after the description: `⏰ 2026-11-24 19:00`. */
const val REMINDER_MARKER = "⏰"

/** Obsidian Tasks id field: `🆔 a1b2c3`. */
const val TASK_ID_MARKER = "🆔"

/** Obsidian Tasks field for the tasks this one waits for: `⛔ a1b2c3,d4e5f6`. */
const val DEPENDS_ON_MARKER = "⛔"

/** Obsidian Tasks date of a task that was given up (`[-]`): `❌ 2026-11-24`. */
const val CANCELLED_MARKER = "❌"
private val REMINDER_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")

object MarkdownParser {
    private val todoRegex = Regex("""^([ \t]*)- \[([ xX/\-])\] (.*)$""")

    // Headings and list items that are not tasks: they end the task above for what follows deeper.
    private val structureRegex = Regex("""^([ \t]*)(?:#{1,6}|[-*+]|\d+[.)])(?:\s.*)?$""")

    private val prioritySuffixRegex = Regex("""\s(🔺|⏫|🔼|🔽|⏬️?|⏬)\s*$""")

    // Obsidian Tasks "on completion" field; the plugin only defines keep and delete.
    private val onCompletionSuffixRegex = Regex("""\s🏁\s*(keep|delete)\s*$""", RegexOption.IGNORE_CASE)

    private val tagSuffixRegex = Regex("""\s#[^\s#]+\s*$""")

    // Obsidian Tasks id field (`🆔 a1b2c3`); also the target of ⛔ dependencies.
    private val idSuffixRegex = Regex("""\s$TASK_ID_MARKER\s*([A-Za-z0-9_-]+)\s*$""")

    private val dependsOnSuffixRegex =
        Regex("""\s$DEPENDS_ON_MARKER\x{FE0F}?\s*([A-Za-z0-9_-]+(?:\s*,\s*[A-Za-z0-9_-]+)*)\s*$""")

    // An Obsidian block id at the very end of the line; it stays part of the text.
    private val blockIdRegex = Regex("""\s\^([A-Za-z0-9-]+)\s*$""")

    // Anywhere in the line, so a reminder typed after the Tasks fields is still found.
    private val reminderRegex = Regex("""(^|\s)⏰\x{FE0F}?\s*(\d{4}-\d{2}-\d{2})[ T](\d{1,2}:\d{2})(?=\s|$)""")

    /** Parses a reminder value such as `2026-11-24 19:00`; null when it is not a valid date and time. */
    fun parseReminder(value: String?): LocalDateTime? {
        if (value.isNullOrBlank()) return null
        val normalized = value.trim().replace('T', ' ').let { raw ->
            // Accept a single-digit hour like "9:30".
            if (raw.length == 15) raw.substring(0, 11) + "0" + raw.substring(11) else raw
        }
        return runCatching { LocalDateTime.parse(normalized, REMINDER_FORMAT) }.getOrNull()
    }

    fun formatReminder(value: LocalDateTime): String = value.format(REMINDER_FORMAT)

    /**
     * Index of the open todo with this [text] and [reminder], as a reminder alarm remembers it.
     * Matching by content instead of line number survives lines added or removed by other apps.
     */
    fun locateReminderTodo(
        lines: List<String>,
        text: String,
        reminder: String,
        lineIndexHint: Int = -1,
        markers: TaskMarkers = TaskMarkers.Default,
    ): Int? {
        val matches = parse(lines, markers)
            .filter { !it.isDone && it.text == text && it.reminder == reminder }
            .map { it.lineIndex }
        return matches.minByOrNull { abs(it - lineIndexHint) }
    }

    /** Replaces the reminder of the todo at [lineIndex] with [newReminder], leaving the rest of the line as it is. */
    fun replaceReminder(lines: List<String>, lineIndex: Int, newReminder: LocalDateTime): List<String>? {
        val line = lines.getOrNull(lineIndex) ?: return null
        if (!isTodoLine(line)) return null
        val match = reminderRegex.findAll(line).lastOrNull() ?: return null
        val replacement = "${match.groupValues[1]}$REMINDER_MARKER ${formatReminder(newReminder)}"
        val newLine = line.replaceRange(match.range, replacement)
        return lines.toMutableList().apply { this[lineIndex] = newLine }
    }

    /**
     * Gives the todo at [lineIndex] the reminder [newReminder]: replaces its ⏰ or, if it has none,
     * inserts one right after the text, before the Tasks fields.
     */
    fun setReminder(
        lines: List<String>,
        lineIndex: Int,
        newReminder: LocalDateTime,
        markers: TaskMarkers = TaskMarkers.Default,
    ): List<String>? {
        val line = lines.getOrNull(lineIndex) ?: return null
        val match = todoRegex.matchEntire(line) ?: return null
        if (reminderRegex.containsMatchIn(line)) return replaceReminder(lines, lineIndex, newReminder)
        val parsed = parseRemainder(match.groupValues[3], markers)
        val newRemainder = buildString {
            append(parsed.mainText.trimEnd())
            append(" $REMINDER_MARKER ${formatReminder(newReminder)}")
            if (parsed.suffixRaw.isNotEmpty()) append(parsed.suffixRaw)
        }
        val newLine = "${match.groupValues[1]}- [${match.groupValues[2]}] ${newRemainder.trim()}"
        return lines.toMutableList().apply { this[lineIndex] = newLine }
    }

    /** Line of the open todo with this 🆔 (or `^block` id); ids are unique, so no hint is needed. */
    fun locateOpenTodoById(
        lines: List<String>,
        taskId: String,
        markers: TaskMarkers = TaskMarkers.Default,
    ): Int? = parse(lines, markers).firstOrNull { !it.isDone && it.taskId == taskId }?.lineIndex

    /** Line of the open todo with [text], nearest to [lineIndexHint]; for reminders that come from a profile. */
    fun locateOpenTodo(
        lines: List<String>,
        text: String,
        lineIndexHint: Int = -1,
        markers: TaskMarkers = TaskMarkers.Default,
    ): Int? = parse(lines, markers)
        .filter { !it.isDone && it.text == text }
        .map { it.lineIndex }
        .minByOrNull { abs(it - lineIndexHint) }

    private fun dateSuffixRegex(marker: String) =
        Regex("""\s${Regex.escape(marker)}\s*(\d{4}-\d{2}-\d{2})\s*$""")

    private fun recurrenceSuffixRegex(marker: String) =
        Regex("""\s${Regex.escape(marker)}\s*(.+?)\s*$""")

    private fun completionAnywhereRegex(marker: String) =
        Regex("""\s${Regex.escape(marker)}\s*\d{4}-\d{2}-\d{2}(?=\s|$)""")

    private const val CANCELLED = "-"
    private const val IN_PROGRESS = "/"

    private fun isDoneMark(mark: String): Boolean = mark == "x" || mark == "X" || mark == CANCELLED

    private fun isTodoLine(line: String): Boolean = todoRegex.matches(line)

    /**
     * Finds [expectedLine] in [lines], which may have been changed by another app since
     * [expectedLine] was read at [lineIndex]. Returns [lineIndex] when the line is still there,
     * otherwise the index of the nearest identical todo line, or null when the todo is gone or was
     * edited elsewhere. Callers then refuse to write instead of overwriting the newer content.
     */
    fun locateTodoLine(lines: List<String>, lineIndex: Int, expectedLine: String): Int? {
        if (!isTodoLine(expectedLine)) return null
        if (lines.getOrNull(lineIndex) == expectedLine) return lineIndex
        return lines.indices
            .filter { lines[it] == expectedLine }
            .minByOrNull { abs(it - lineIndex) }
    }

    /** Whether [parse] reads a task from [line]; other lines never matter to it. */
    fun isTaskLine(line: String): Boolean = todoRegex.matches(line)

    /**
     * What the note index keeps of a line that is not a task: its indent and a list marker when the
     * line separates a following subtask from a task above, else null. Never the text itself.
     */
    fun structureOf(line: String): String? = structureRegex.matchEntire(line)?.let { it.groupValues[1] + "-" }

    fun parse(lines: List<String>, markers: TaskMarkers = TaskMarkers.Default): List<Todo> {
        // The tasks the current line may be nested in, as line to indent level, innermost last.
        val open = ArrayDeque<Pair<Int, Int>>()
        return lines.mapIndexedNotNull { index, line ->
            val match = todoRegex.matchEntire(line)
            if (match == null) {
                structureRegex.matchEntire(line)?.let { other ->
                    val level = indentLevel(other.groupValues[1])
                    while (open.isNotEmpty() && open.last().second >= level) open.removeLast()
                }
                return@mapIndexedNotNull null
            }
            val indentPrefix = match.groupValues[1]
            val level = indentLevel(indentPrefix)
            while (open.isNotEmpty() && open.last().second >= level) open.removeLast()
            val parentLine = open.lastOrNull()?.first
            open.addLast(index to level)
            val mark = match.groupValues[2]
            val remainder = match.groupValues[3]

            val parsed = parseRemainder(remainder, markers)
            Todo(
                id = UUID.randomUUID().toString(),
                text = parsed.mainText,
                isDone = isDoneMark(mark),
                lineIndex = index,
                indentLevel = level,
                dueDate = parsed.meta.dueDate,
                startDate = parsed.meta.startDate,
                scheduledDate = parsed.meta.scheduledDate,
                completionDate = parsed.meta.completionDate,
                createdDate = parsed.meta.createdDate,
                priority = parsed.meta.priority,
                recurrence = parsed.meta.recurrence,
                onCompletion = parsed.meta.onCompletion,
                reminder = parsed.meta.reminder,
                // Fields in front of a `^block-id` stay part of the text; the 🆔 counts there, too.
                taskId = parsed.meta.id ?: taskIdOf(parsed.mainText) ?: blockIdRegex.find(parsed.mainText)?.let { "^" + it.groupValues[1] },
                parentLine = parentLine,
                isCancelled = mark == CANCELLED,
                isInProgress = mark == IN_PROGRESS,
                cancelledDate = parsed.meta.cancelledDate,
                dependsOn = parsed.meta.dependsOn.orEmpty(),
            )
        }
    }

    fun toggleLine(
        lines: List<String>,
        lineIndex: Int,
        enableTasksPlugin: Boolean,
        today: LocalDate = LocalDate.now(),
        markers: TaskMarkers = TaskMarkers.Default,
        nextFromToday: Boolean = false,
    ): List<String> {
        if (lineIndex !in lines.indices) return lines

        val line = lines[lineIndex]
        val match = todoRegex.matchEntire(line) ?: return lines

        val indentPrefix = match.groupValues[1]
        val isDone = isDoneMark(match.groupValues[2])
        val wasCancelled = match.groupValues[2] == CANCELLED
        val remainder = match.groupValues[3]
        val newMark = if (isDone) " " else "x"

        val todayStr = today.toString()

        val newRemainder = if (!enableTasksPlugin) {
            if (wasCancelled) removeEndDates(remainder, markers) else remainder
        } else {
            val withoutDoneDate = removeEndDates(remainder, markers)
            if (!isDone) {
                withoutDoneDate + " ${markers.done} $todayStr"
            } else {
                withoutDoneDate
            }
        }

        val newLine = "$indentPrefix- [$newMark] ${newRemainder.trimEnd()}"
        val updatedLines = lines.toMutableList().apply {
            this[lineIndex] = newLine
        }

        // Unchecking a recurring task takes back the next one its checking added above it, as long
        // as that line is still exactly as it was written; checking it again would add a second one.
        // Giving a task up added none.
        if (isDone && !wasCancelled && enableTasksPlugin && lineIndex > 0) {
            val parsed = parseRemainder(remainder, markers)
            val rule = parsed.meta.recurrence?.takeIf { it.isNotBlank() }
            val doneOn = parsed.meta.completionDate?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
            if (rule != null && doneOn != null) {
                if (withoutTaskId(lines[lineIndex - 1]) in nextLinesOf(line, doneOn, markers)) {
                    updatedLines.removeAt(lineIndex - 1)
                }
            }
        }

        if (!isDone && enableTasksPlugin) {
            val parsed = parseRemainder(remainder, markers)
            val nextLine = parsed.meta.recurrence?.takeIf { it.isNotBlank() }?.let { rule ->
                buildRecurredTaskLine(
                    indentPrefix = indentPrefix,
                    taskText = parsed.mainText,
                    originalMeta = parsed.meta,
                    rule = rule,
                    today = today,
                    markers = markers,
                    fromToday = nextFromToday,
                )
            }
            // 🏁 delete drops the finished line like Obsidian Tasks does, unless subtasks would lose their parent.
            val deleteDone = parsed.meta.onCompletion.equals(ON_COMPLETION_DELETE, ignoreCase = true) &&
                parse(lines, markers).none { it.parentLine == lineIndex }
            if (nextLine != null || deleteDone) {
                return updatedLines.toMutableList().apply {
                    if (deleteDone) removeAt(lineIndex)
                    if (nextLine != null) add(lineIndex, nextLine)
                }
            }
        }

        return updatedLines
    }

    fun tryToggleLine(
        lines: List<String>,
        lineIndex: Int,
        enableTasksPlugin: Boolean,
        today: LocalDate = LocalDate.now(),
        markers: TaskMarkers = TaskMarkers.Default,
        nextFromToday: Boolean = false,
    ): List<String>? {
        if (lineIndex !in lines.indices) return null
        val line = lines[lineIndex]
        if (!isTodoLine(line)) return null
        return toggleLine(lines, lineIndex, enableTasksPlugin, today, markers, nextFromToday)
    }

    fun addTodo(
        lines: List<String>,
        text: String,
        meta: TasksMeta? = null,
        enableTasksPlugin: Boolean = false,
        addAtStart: Boolean = false,
        markers: TaskMarkers = TaskMarkers.Default,
    ): List<String> {
        val cleaned = text.trim()
        if (cleaned.isEmpty()) return lines

        val newLine = buildTodoLine(
            text = cleaned,
            meta = meta,
            enableTasksPlugin = enableTasksPlugin,
            indentPrefix = "",
            markers = markers,
        )

        if (lines.isEmpty()) return listOf(newLine)
        return lines.toMutableList().apply {
            if (addAtStart) add(frontmatterEndIndex(this), newLine) else add(newLine)
        }
    }

    private fun frontmatterEndIndex(lines: List<String>): Int {
        if (lines.firstOrNull() != "---") return 0
        for (i in 1 until lines.size) {
            if (lines[i] == "---") return i + 1
        }
        return 0
    }

    fun addSubTodo(
        lines: List<String>,
        parentLineIndex: Int,
        text: String,
        meta: TasksMeta? = null,
        enableTasksPlugin: Boolean = false,
        markers: TaskMarkers = TaskMarkers.Default,
    ): List<String>? {
        val cleaned = text.trim()
        if (cleaned.isEmpty()) return null
        if (parentLineIndex !in lines.indices) return null

        val parentLine = lines[parentLineIndex]
        val match = todoRegex.matchEntire(parentLine) ?: return null
        val parentIndentPrefix = match.groupValues[1]

        val tree = TaskTree(parse(lines, markers))
        val parent = tree.at(parentLineIndex) ?: return null
        val newIndentPrefix = tree.childrenOf(parent).lastOrNull()?.let { indentPrefixOf(lines[it.lineIndex]) }
            ?: (parentIndentPrefix + inferIndentUnit(parentIndentPrefix))

        val newLine = buildTodoLine(
            text = cleaned,
            meta = meta,
            enableTasksPlugin = enableTasksPlugin,
            indentPrefix = newIndentPrefix,
            markers = markers,
        )

        return lines.toMutableList().apply { add(blockEnd(lines, tree, parent), newLine) }
    }

    fun indentPrefixOf(line: String): String = line.takeWhile { it == ' ' || it == '\t' }

    /** The line after [todo], its subtasks and the notes indented below them. */
    fun blockEnd(lines: List<String>, tree: TaskTree, todo: Todo): Int {
        var end = (tree.subtasksOf(todo).lastOrNull() ?: todo).lineIndex + 1
        var next = end
        while (next < lines.size) {
            val line = lines[next++]
            if (line.isBlank()) continue
            if (todoRegex.matches(line) || indentOf(line) <= todo.indentLevel) break
            end = next
        }
        return end
    }

    /** Removes the task and its subtasks; notes between them stay. */
    fun tryDeleteTodoWithSubtasks(lines: List<String>, lineIndex: Int): List<String>? {
        val tree = TaskTree(parse(lines))
        val todo = tree.at(lineIndex) ?: return null
        val removed = tree.subtasksOf(todo).mapTo(hashSetOf(lineIndex)) { it.lineIndex }
        return lines.filterIndexed { index, _ -> index !in removed }
    }

    fun hasSubtasks(lines: List<String>, lineIndex: Int): Boolean = parse(lines).any { it.parentLine == lineIndex }

    fun editTodoText(
        lines: List<String>,
        lineIndex: Int,
        newText: String,
        markers: TaskMarkers = TaskMarkers.Default,
    ): List<String> {
        val cleaned = newText.trim()
        if (cleaned.isEmpty()) return lines
        if (lineIndex !in lines.indices) return lines

        val line = lines[lineIndex]
        val match = todoRegex.matchEntire(line) ?: return lines
        val indentPrefix = match.groupValues[1]
        val mark = match.groupValues[2]
        val remainder = match.groupValues[3]
        val parsed = parseRemainder(remainder, markers)

        val newRemainder = buildString {
            append(cleaned)
            parsed.meta.reminder?.let { append(" $REMINDER_MARKER $it") }
            if (parsed.suffixRaw.isNotEmpty()) append(parsed.suffixRaw)
        }

        val newLine = "$indentPrefix- [$mark] ${newRemainder.trimEnd()}"
        return lines.toMutableList().apply { this[lineIndex] = newLine }
    }

    fun tryEditTodoText(
        lines: List<String>,
        lineIndex: Int,
        newText: String,
        markers: TaskMarkers = TaskMarkers.Default,
    ): List<String>? {
        val cleaned = newText.trim()
        if (cleaned.isEmpty()) return null
        if (lineIndex !in lines.indices) return null

        val line = lines[lineIndex]
        if (!isTodoLine(line)) return null
        return editTodoText(lines, lineIndex, cleaned, markers)
    }

    /** Copies the task line to [gap] of the target note, see [NotePlaces]; without one to its end. */
    fun tryCopyTodoLine(
        sourceLines: List<String>,
        lineIndex: Int,
        targetLines: List<String>,
        gap: Int? = null,
        /** Tasks the copy does not wait for, see [CutLinks]. */
        withoutLinksTo: Set<String> = emptySet(),
    ): Pair<List<String>, List<String>>? {
        if (lineIndex !in sourceLines.indices) return null
        val line = sourceLines[lineIndex]
        if (!isTodoLine(line)) return null

        // A copy is a new task: it must not share the 🆔 of the original.
        val places = NotePlaces(targetLines)
        return sourceLines to places.inserted(gap ?: places.blocks.size, listOf(withoutDependencies(withoutTaskId(line), withoutLinksTo).trimStart()))
    }

    /**
     * Moves the task with its subtasks and the notes indented below it to [gap] of the target note,
     * see [NotePlaces]; without one to its end.
     */
    fun tryMoveTodoLine(
        sourceLines: List<String>,
        lineIndex: Int,
        targetLines: List<String>,
        gap: Int? = null,
    ): Pair<List<String>, List<String>>? {
        val source = NotePlaces(sourceLines, lineIndex)
        val own = source.taken
        val target = NotePlaces(targetLines)
        val targetGap = gap ?: target.blocks.size
        if (own != null) return source.without() to target.inserted(targetGap, sourceLines.subList(own.from, own.to))
        // Not a block of its own, e.g. inside code.
        val tree = TaskTree(parse(sourceLines))
        val end = blockEnd(sourceLines, tree, tree.at(lineIndex) ?: return null)
        val block = sourceLines.subList(lineIndex, end)
        return sourceLines.filterIndexed { index, _ -> index !in lineIndex until end } to target.inserted(targetGap, block)
    }

    fun editTodo(
        lines: List<String>,
        lineIndex: Int,
        newText: String,
        meta: TasksMeta?,
        enableTasksPlugin: Boolean,
        markers: TaskMarkers = TaskMarkers.Default,
    ): List<String> {
        val cleaned = newText.trim()
        if (cleaned.isEmpty()) return lines
        if (lineIndex !in lines.indices) return lines

        val line = lines[lineIndex]
        val match = todoRegex.matchEntire(line) ?: return lines
        val indentPrefix = match.groupValues[1]
        val mark = match.groupValues[2]
        // Fields an edit does not know, like the 🆔, stay, or dependencies would break.
        val old = parseRemainder(match.groupValues[3], markers).meta
        val kept = TasksMeta(id = meta?.id ?: old.id, dependsOn = meta?.dependsOn ?: old.dependsOn)

        val resolvedMeta = if (enableTasksPlugin) meta else null
        val newLine = buildString {
            append(indentPrefix)
            append("- [")
            append(mark)
            append("] ")
            append(cleaned)
            val suffix = resolvedMeta?.copy(id = kept.id, dependsOn = kept.dependsOn)?.toSuffixString(markers)
                ?: kept.copy(cancelledDate = old.cancelledDate).toSuffixString(markers)
            if (suffix.isNotEmpty()) append(suffix)
        }

        return lines.toMutableList().apply { this[lineIndex] = newLine }
    }

    /** [line] no longer waiting (`⛔`) for the tasks with these [ids]. */
    fun withoutDependencies(line: String, ids: Set<String>): String {
        if (ids.isEmpty() || DEPENDS_ON_MARKER !in line) return line
        return line.replace(Regex("""\s$DEPENDS_ON_MARKER\x{FE0F}?\s*([A-Za-z0-9_-]+(?:\s*,\s*[A-Za-z0-9_-]+)*)(?=\s|$)""")) { match ->
            val left = match.groupValues[1].split(',').map { it.trim() }.filterNot { it in ids }
            if (left.isEmpty()) "" else " $DEPENDS_ON_MARKER ${left.joinToString(",")}"
        }
    }

    /** [line] without its `🆔` field; other lines are returned unchanged. */
    fun withoutTaskId(line: String): String {
        if (!line.contains(TASK_ID_MARKER)) return line
        return line.replace(Regex("""\s$TASK_ID_MARKER\s*[A-Za-z0-9_-]+(?=\s|$)"""), "")
    }

    /** Whether [line] is a task that is still to be done. */
    fun isOpenTaskLine(line: String): Boolean = isTaskLine(line) && parse(listOf(line)).firstOrNull()?.isDone == false

    /** The `🆔` of the task in [line], or null. */
    fun taskIdOf(line: String): String? =
        Regex("""(?:^|\s)$TASK_ID_MARKER\s*([A-Za-z0-9_-]+)(?=\s|$)""").find(line)?.groupValues?.get(1)

    private fun todayString(today: LocalDate = LocalDate.now()): String = today.toString()

    private fun buildRecurredTaskLine(
        indentPrefix: String,
        taskText: String,
        originalMeta: TasksMeta,
        rule: String,
        today: LocalDate,
        markers: TaskMarkers,
        fromToday: Boolean = false,
    ): String? {
        val newMeta = nextMeta(originalMeta.copy(recurrence = rule), today, fromToday) ?: return null
        return "$indentPrefix- [ ] $taskText${newMeta.toSuffixString(markers)}"
    }

    /**
     * The fields of the next repetition of a task with [meta] that is done on [today]; null when it
     * does not repeat. The rule counts from the task's own date, so after a long time the next one
     * may still be past; [fromToday] goes on to the first one that is not.
     */
    fun nextMeta(meta: TasksMeta, today: LocalDate, fromToday: Boolean = false): TasksMeta? {
        var next = nextMetaOnce(meta, today) ?: return null
        if (fromToday) {
            var steps = 0
            while (next.day()?.isBefore(today) == true && steps++ < MAX_SKIPPED_REPETITIONS) {
                val following = nextMetaOnce(next, today) ?: break
                if (following.day() == next.day()) break
                next = following
            }
        }
        return next
    }

    private fun nextMetaOnce(meta: TasksMeta, today: LocalDate): TasksMeta? {
        val rule = meta.recurrence?.takeIf { it.isNotBlank() } ?: return null
        val next = RecurrenceEngine.nextOccurrence(
            ruleText = rule,
            dueDate = meta.dueDate,
            scheduledDate = meta.scheduledDate,
            startDate = meta.startDate,
            today = today,
        ) ?: return null

        // A recurring task without any date would come back without one, and so never show up
        // as due: the next one is due on the rule's next date ("every week" → in a week).
        val undated = next.dueDate == null && next.scheduledDate == null && next.startDate == null &&
            meta.reminder == null
        return meta.copy(
            dueDate = (if (undated) next.reference else next.dueDate)?.toString(),
            scheduledDate = next.scheduledDate?.toString(),
            startDate = next.startDate?.toString(),
            completionDate = null,
            createdDate = if (meta.createdDate != null) today.toString() else null,
            reminder = nextReminder(meta, next, rule, today),
            id = null,
            cancelledDate = null,
            dependsOn = null,
        )
    }

    /** Both lines that finishing the done task [line] on [doneOn] may have added, without 🆔. */
    internal fun nextLinesOf(line: String, doneOn: LocalDate, markers: TaskMarkers): Set<String> {
        val match = todoRegex.matchEntire(line) ?: return emptySet()
        val parsed = parseRemainder(match.groupValues[3], markers)
        val rule = parsed.meta.recurrence?.takeIf { it.isNotBlank() } ?: return emptySet()
        return listOf(false, true).mapNotNullTo(HashSet()) { fromToday ->
            buildRecurredTaskLine(match.groupValues[1], parsed.mainText, parsed.meta, rule, doneOn, markers, fromToday)
                ?.let(::withoutTaskId)
        }
    }

    /** The open task [line] ticked off, without a next repetition. */
    internal fun finishedLine(line: String, enableTasksPlugin: Boolean, today: LocalDate, markers: TaskMarkers): String {
        val match = todoRegex.matchEntire(line) ?: return line
        val remainder = match.groupValues[3]
        val done = if (enableTasksPlugin) removeEndDates(remainder, markers) + " ${markers.done} $today" else remainder
        return "${match.groupValues[1]}- [x] ${done.trimEnd()}"
    }

    /** The open task [line] given up: not finished, and nothing comes after it. */
    internal fun cancelledLine(line: String, enableTasksPlugin: Boolean, today: LocalDate, markers: TaskMarkers): String {
        val match = todoRegex.matchEntire(line) ?: return line
        val remainder = match.groupValues[3]
        val ended = if (enableTasksPlugin) removeEndDates(remainder, markers) + " $CANCELLED_MARKER $today" else remainder
        return "${match.groupValues[1]}- [$CANCELLED] ${ended.trimEnd()}"
    }

    /**
     * The task [line] as an open task with its fields changed by [change]. With [asCopy] it is a new
     * task, so the ids of the original are left out.
     */
    internal fun reopenedLine(line: String, markers: TaskMarkers, asCopy: Boolean, change: (TasksMeta) -> TasksMeta): String {
        val match = todoRegex.matchEntire(line) ?: return line
        val parsed = parseRemainder(match.groupValues[3], markers)
        val open = parsed.meta.copy(completionDate = null, cancelledDate = null)
        val meta = change(if (asCopy) open.copy(id = null, dependsOn = null) else open)
        val text = if (asCopy) parsed.mainText.replace(blockIdRegex, "") else parsed.mainText
        return "${match.groupValues[1]}- [ ] $text${meta.toSuffixString(markers)}"
    }

    /** The task [line] with its fields changed by [change], everything else as it is. */
    internal fun withMeta(line: String, markers: TaskMarkers, change: (TasksMeta) -> TasksMeta): String {
        val match = todoRegex.matchEntire(line) ?: return line
        val parsed = parseRemainder(match.groupValues[3], markers)
        return "${match.groupValues[1]}- [${match.groupValues[2]}] ${parsed.mainText}${change(parsed.meta).toSuffixString(markers)}"
    }

    internal fun indentOf(line: String): Int = indentLevel(line.takeWhile { it == ' ' || it == '\t' })

    /**
     * Moves the reminder of a recurring task along with it: by the same number of days as its
     * due, scheduled or start date, or by the rule itself when the reminder is the only date.
     */
    private fun nextReminder(
        originalMeta: TasksMeta,
        next: RecurrenceEngine.NextOccurrence,
        rule: String,
        today: LocalDate,
    ): String? {
        val reminder = parseReminder(originalMeta.reminder) ?: return null
        val pairs = listOf(
            originalMeta.dueDate to next.dueDate,
            originalMeta.scheduledDate to next.scheduledDate,
            originalMeta.startDate to next.startDate,
        )
        val (from, to) = pairs.firstOrNull { (old, new) -> old != null && new != null }
            ?.let { (old, new) -> runCatching { LocalDate.parse(old) }.getOrNull() to new }
            ?: run {
                val onlyReminder = RecurrenceEngine.nextOccurrence(
                    ruleText = rule,
                    dueDate = reminder.toLocalDate().toString(),
                    scheduledDate = null,
                    startDate = null,
                    today = today,
                ) ?: return null
                reminder.toLocalDate() to onlyReminder.dueDate
            }
        if (from == null || to == null) return null
        val days = to.toEpochDay() - from.toEpochDay()
        return formatReminder(reminder.plusDays(days))
    }

    private fun buildTodoLine(
        text: String,
        meta: TasksMeta?,
        enableTasksPlugin: Boolean,
        indentPrefix: String,
        markers: TaskMarkers,
    ): String {
        val resolvedMeta = if (enableTasksPlugin) {
            (meta ?: TasksMeta()).let { current ->
                if (current.createdDate == null) current.copy(createdDate = todayString()) else current
            }
        } else {
            null
        }

        return buildString {
            append(indentPrefix)
            append("- [ ] ")
            append(text)
            val suffix = resolvedMeta?.toSuffixString(markers).orEmpty()
            if (suffix.isNotEmpty()) append(suffix)
        }
    }

    private fun indentLevel(prefix: String): Int {
        if (prefix.isEmpty()) return 0
        var width = 0
        for (char in prefix) {
            width += if (char == '\t') 4 else 1
        }
        return (width / 2).coerceAtLeast(0)
    }

    private fun inferIndentUnit(prefix: String): String {
        return if (prefix.contains('\t')) "\t" else "  "
    }

    /** Without the day the task was finished or given up. */
    private fun removeEndDates(remainder: String, markers: TaskMarkers): String {
        val removed = remainder.replace(completionAnywhereRegex(markers.done), "")
            .replace(completionAnywhereRegex(CANCELLED_MARKER), "")
        return removed.replace(Regex("""\s{2,}"""), " ").trimEnd()
    }

    private data class ParsedRemainder(
        val mainText: String,
        val suffixRaw: String,
        val meta: TasksMeta,
    )

    data class TasksMeta(
        val dueDate: String? = null,
        val startDate: String? = null,
        val scheduledDate: String? = null,
        val completionDate: String? = null,
        val createdDate: String? = null,
        val priority: TasksPriority? = null,
        val recurrence: String? = null,
        /** Obsidian Tasks on-completion action (`🏁 keep` or `🏁 delete`). */
        val onCompletion: String? = null,
        /** Todosian reminder, `yyyy-MM-dd HH:mm`; written before the Tasks fields so Obsidian Tasks keeps reading them. */
        val reminder: String? = null,
        /** Obsidian Tasks `🆔`; written after the fields the app shows. The app never shows it. */
        val id: String? = null,
        val cancelledDate: String? = null,
        /** The 🆔 values the task waits for; null when unknown, which leaves those of the line as they are. */
        val dependsOn: List<String>? = null,
    ) {
        /** The day the task counts for, as in the calendar: due, else ⏰, else scheduled; last the start. */
        fun day(): LocalDate? =
            TodoDates.parseDate(dueDate) ?: parseReminder(reminder)?.toLocalDate()
                ?: TodoDates.parseDate(scheduledDate) ?: TodoDates.parseDate(startDate)

        /** Every date moved by [days]; the created and done dates stay. */
        fun shifted(days: Long): TasksMeta {
            fun move(date: String?) = TodoDates.parseDate(date)?.plusDays(days)?.toString() ?: date
            return copy(
                dueDate = move(dueDate),
                scheduledDate = move(scheduledDate),
                startDate = move(startDate),
                reminder = parseReminder(reminder)?.plusDays(days)?.let(::formatReminder) ?: reminder,
            )
        }

        fun toSuffixString(markers: TaskMarkers = TaskMarkers.Default): String {
            val parts = ArrayList<String>(9)
            if (!reminder.isNullOrBlank()) parts.add("$REMINDER_MARKER ${reminder.trim()}")
            if (createdDate != null) parts.add("${markers.created} $createdDate")
            if (startDate != null) parts.add("${markers.start} $startDate")
            if (scheduledDate != null) parts.add("${markers.scheduled} $scheduledDate")
            if (dueDate != null) parts.add("${markers.due} $dueDate")
            if (completionDate != null) parts.add("${markers.done} $completionDate")
            if (cancelledDate != null) parts.add("$CANCELLED_MARKER $cancelledDate")
            if (!recurrence.isNullOrBlank()) parts.add("${markers.recurrence} ${recurrence.trim()}")
            if (!onCompletion.isNullOrBlank()) parts.add("$ON_COMPLETION_MARKER ${onCompletion.trim()}")
            val prio = priority
            if (prio != null && prio != TasksPriority.NONE) {
                parts.add(priorityToEmoji(prio))
            }
            if (!id.isNullOrBlank()) parts.add("$TASK_ID_MARKER ${id.trim()}")
            if (!dependsOn.isNullOrEmpty()) parts.add("$DEPENDS_ON_MARKER ${dependsOn.joinToString(",")}")

            return if (parts.isEmpty()) {
                ""
            } else {
                " " + parts.joinToString(separator = " ")
            }
        }
    }

    private fun parseRemainder(remainder: String, markers: TaskMarkers): ParsedRemainder {
        var working = remainder.trimEnd()

        var reminder: String? = null
        reminderRegex.findAll(working).lastOrNull()?.let { match ->
            val value = "${match.groupValues[2]} ${match.groupValues[3]}"
            parseReminder(value)?.let { parsedReminder ->
                reminder = formatReminder(parsedReminder)
                val before = working.substring(0, match.range.first)
                val after = working.substring(match.range.last + 1)
                working = (before.trimEnd() + " " + after.trimStart()).trim()
            }
        }

        val completionRegex = dateSuffixRegex(markers.done)
        val cancelledRegex = dateSuffixRegex(CANCELLED_MARKER)
        // "📅 2026-12-19 08:00" is not Obsidian Tasks syntax, but people write it: the time
        // becomes the ⏰ on that day when the line has none.
        val dueRegex = Regex("""\s${Regex.escape(markers.due)}\s*(\d{4}-\d{2}-\d{2})(?:[ T](\d{1,2}:\d{2}))?\s*$""")
        val startRegex = dateSuffixRegex(markers.start)
        val scheduledRegex = dateSuffixRegex(markers.scheduled)
        val createdRegex = dateSuffixRegex(markers.created)
        val recurrenceRegex = recurrenceSuffixRegex(markers.recurrence)

        val suffixParts = mutableListOf<String>()

        var dueDate: String? = null
        var startDate: String? = null
        var scheduledDate: String? = null
        var completionDate: String? = null
        var createdDate: String? = null
        var priority: TasksPriority? = null
        var recurrence: String? = null
        var onCompletion: String? = null
        var id: String? = null
        var cancelledDate: String? = null
        var dependsOn: List<String>? = null

        // Tags found while peeling fields off the end. Tags that sit between fields move into the
        // description (as in Obsidian Tasks); tags left of every field stay exactly as written.
        var beforeTags: String? = null
        val pendingTags = mutableListOf<String>()
        val movedTags = mutableListOf<String>()

        fun peel(match: MatchResult) {
            suffixParts.add(0, working.substring(match.range.first))
            working = working.substring(0, match.range.first).trimEnd()
            movedTags.addAll(0, pendingTags)
            pendingTags.clear()
            beforeTags = null
        }

        while (true) {
            completionRegex.find(working)?.let { completionDate = it.groupValues[1]; peel(it); continue }
            dueRegex.find(working)?.let { match ->
                dueDate = match.groupValues[1]
                val time = match.groupValues[2]
                if (reminder == null && time.isNotEmpty()) {
                    parseReminder("${match.groupValues[1]} $time")?.let { reminder = formatReminder(it) }
                }
                peel(match)
                continue
            }
            startRegex.find(working)?.let { startDate = it.groupValues[1]; peel(it); continue }
            scheduledRegex.find(working)?.let { scheduledDate = it.groupValues[1]; peel(it); continue }
            createdRegex.find(working)?.let { createdDate = it.groupValues[1]; peel(it); continue }
            prioritySuffixRegex.find(working)?.let { priority = emojiToPriority(it.groupValues[1]); peel(it); continue }
            onCompletionSuffixRegex.find(working)?.let { onCompletion = it.groupValues[1].lowercase(); peel(it); continue }
            cancelledRegex.find(working)?.let { cancelledDate = it.groupValues[1]; peel(it); continue }
            dependsOnSuffixRegex.find(working)?.let { match ->
                dependsOn = match.groupValues[1].split(',').map { it.trim() }.distinct()
                peel(match)
                continue
            }
            idSuffixRegex.find(working)?.let { id = it.groupValues[1]; peel(it); continue }

            val tag = tagSuffixRegex.find(working)
            if (tag != null) {
                if (beforeTags == null) beforeTags = working
                pendingTags.add(0, working.substring(tag.range.first).trim())
                working = working.substring(0, tag.range.first).trimEnd()
                continue
            }

            // Last: the rule runs to the end of the line, so every other field must be peeled first.
            recurrenceRegex.find(working)?.let { recurrence = it.groupValues[1].trim(); peel(it); continue }

            break
        }
        beforeTags?.let { working = it }
        if (movedTags.isNotEmpty()) working = (listOf(working.trimEnd()) + movedTags).joinToString(" ")

        return ParsedRemainder(
            mainText = working.trimEnd(),
            suffixRaw = suffixParts.joinToString(separator = ""),
            meta = TasksMeta(
                dueDate = dueDate,
                startDate = startDate,
                scheduledDate = scheduledDate,
                completionDate = completionDate,
                createdDate = createdDate,
                priority = priority,
                recurrence = recurrence,
                onCompletion = onCompletion,
                reminder = reminder,
                id = id,
                cancelledDate = cancelledDate,
                dependsOn = dependsOn,
            ),
        )
    }

    private fun priorityToEmoji(priority: TasksPriority): String {
        return when (priority) {
            TasksPriority.HIGHEST -> "🔺"
            TasksPriority.HIGH -> "⏫"
            TasksPriority.MEDIUM -> "🔼"
            TasksPriority.LOW -> "🔽"
            TasksPriority.LOWEST -> "⏬"
            TasksPriority.NONE -> ""
        }
    }

    private fun emojiToPriority(emoji: String): TasksPriority? {
        return when (emoji) {
            "🔺" -> TasksPriority.HIGHEST
            "⏫" -> TasksPriority.HIGH
            "🔼" -> TasksPriority.MEDIUM
            "🔽" -> TasksPriority.LOW
            "⏬", "⏬️" -> TasksPriority.LOWEST
            else -> null
        }
    }
}

/** The task as it reads with a new [text] and [meta]. */
fun Todo.edited(text: String, meta: MarkdownParser.TasksMeta): Todo = copy(
    text = text,
    dueDate = meta.dueDate,
    startDate = meta.startDate,
    scheduledDate = meta.scheduledDate,
    completionDate = meta.completionDate,
    createdDate = meta.createdDate,
    priority = meta.priority,
    recurrence = meta.recurrence,
    onCompletion = meta.onCompletion,
    reminder = meta.reminder,
    cancelledDate = meta.cancelledDate,
    dependsOn = meta.dependsOn ?: dependsOn,
)

/** The Obsidian Tasks fields of a parsed task. */
fun Todo.toMeta(): MarkdownParser.TasksMeta = MarkdownParser.TasksMeta(
    dueDate = dueDate,
    startDate = startDate,
    scheduledDate = scheduledDate,
    completionDate = completionDate,
    createdDate = createdDate,
    priority = priority,
    recurrence = recurrence,
    onCompletion = onCompletion,
    reminder = reminder,
    cancelledDate = cancelledDate,
    dependsOn = dependsOn.ifEmpty { null },
)
