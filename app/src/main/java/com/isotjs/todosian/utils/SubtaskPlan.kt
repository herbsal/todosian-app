package com.isotjs.todosian.utils

import com.isotjs.todosian.data.model.Todo
import java.time.LocalDate

/** Something a task can hand to its subtasks: one of its tags, or with [due] its due date. */
data class PassOn(
    val tag: String,
    val group: TagGroup? = null,
    val term: TagTerm? = null,
    val due: String? = null,
) {
    /** Tells it apart from the task's other tags. */
    val key: String get() = if (due != null) DUE_KEY else (term?.primaryTag ?: tag).lowercase()

    /** What the choice "for all subtasks" is remembered by: the tag's group, else the tag itself. */
    val choiceKey: String get() = group?.name?.lowercase() ?: key

    fun isIn(text: String): Boolean =
        TagText.tagsIn(text).any { found -> term?.matches(found) ?: found.equals(tag, ignoreCase = true) }

    private companion object {
        const val DUE_KEY = "\u0000due"
    }
}

/**
 * One subtask while a task is being split: its [words], the [tags] of the tag note set in it and
 * its fields. [existing] is the task in the note, null for a new one.
 */
data class SubtaskStep(
    val id: Long,
    val words: String,
    val tags: List<String> = emptyList(),
    val meta: MarkdownParser.TasksMeta = MarkdownParser.TasksMeta(),
    val existing: Todo? = null,
    /** An Obsidian `^block-id`, which has to stay at the very end of the text. */
    private val blockId: String = "",
    private val textBefore: String? = null,
) {
    /** The text without a block id, for changing tags in it, see [withText]. */
    val openText: String get() = TagText.join(words.trim(), tags)
    val text: String get() = openText + blockId

    /** Something about a subtask of the note changed; without words it stays as it was. */
    val isChanged: Boolean
        get() = existing != null && words.isNotBlank() && (text != textBefore || meta != existing.toMeta())

    /** The step with a new [openText]. */
    fun withText(text: String, definitions: TagDefinitions): SubtaskStep {
        val split = TagText.split(text, 0, definitions)
        return copy(words = split.words, tags = split.tags)
    }

    /** The same step with its text split by newly read [definitions]. */
    fun splitBy(definitions: TagDefinitions): SubtaskStep {
        if (existing != null && !isChanged) return of(id, existing.text, meta, definitions, existing)
        val split = of(id, words, meta, definitions)
        // Tags set before stay tags, also those the note does not define.
        return copy(
            words = split.words,
            tags = (split.tags + tags).distinctBy { it.lowercase() },
            textBefore = existing?.let { of(id, it.text, it.toMeta(), definitions, it).textBefore },
        )
    }

    companion object {
        fun of(id: Long, text: String, meta: MarkdownParser.TasksMeta, definitions: TagDefinitions, existing: Todo? = null): SubtaskStep {
            val blockId = TaskText.blockIdOf(text).trimEnd()
            val split = TagText.split(text.trimEnd().removeSuffix(blockId), 0, definitions)
            val step = SubtaskStep(id, split.words, split.tags, meta, existing, blockId)
            return if (existing == null) step else step.copy(textBefore = step.text)
        }
    }
}

/** What to write once a task is split. */
data class SubtaskEdit(
    /** The task's own text and fields when they were changed too; null leaves its line alone. */
    val parentText: String? = null,
    val parentMeta: MarkdownParser.TasksMeta? = null,
    /** The open subtasks as they should be, in their order. */
    val steps: List<SubtaskStep> = emptyList(),
    /** Subtasks to delete, each with its own subtasks. */
    val removed: List<Todo> = emptyList(),
    /** The task above [parentText]'s moves to its new day, see [RelatedMoves.moveParent]. */
    val moveParent: Boolean = false,
)

/** The task's tags changed: what it no longer has and what is new. */
data class ParentTagChange(
    val removed: List<PassOn>,
    val added: List<PassOn>,
    val definitions: TagDefinitions,
    /** All tags the task had before or has now; another value of their group is a subtask's own. */
    val known: List<PassOn>,
)

/**
 * Splitting a task into subtasks. Tags are really written into each subtask, so it is found by them
 * in Obsidian too; nothing is only inherited in the app.
 */
object SubtaskPlan {
    private val effortAndEnergy = listOf("aufwand", "effort", "dauer", "zeit", "time", "duration", "energie", "energy")
    private val effortAndEnergyIcons = listOf("⏱", "⏲", "⌛", "⏳", "🔋", "🪫")

    /** The tags of [text], and its due date when [due] is set. "Someday" is about the task alone. */
    fun passable(text: String, due: String?, definitions: TagDefinitions): List<PassOn> {
        val tags = TagText.tagsIn(text)
            .filterNot { it.equals(DecisionTasks.SOMEDAY_TAG, ignoreCase = true) }
            .map { tag ->
                val group = definitions.groups.firstOrNull { g -> g.terms.any { it.matches(tag) } }
                PassOn(tag, group, group?.terms?.first { it.matches(tag) })
            }
            .distinctBy { it.key }
        return tags + listOfNotNull(due?.let { PassOn(tag = "", due = it) })
    }

    /**
     * Whether all subtasks get [item] unless the user says otherwise: every tag but effort and energy,
     * which are about the whole task, and not the date. [choices] are the user's by [PassOn.choiceKey].
     */
    fun isOnAtFirst(item: PassOn, choices: Map<String, Boolean>): Boolean {
        if (item.due != null) return false
        return choices[item.choiceKey] ?: !isEffortOrEnergy(item.group)
    }

    /** The user's choices as a setting: "group|1" for a tag that goes to all subtasks, "group|0" for one that does not. */
    fun decodeChoices(setting: Set<String>): Map<String, Boolean> =
        setting.filter { '|' in it }.associate { it.substringBeforeLast('|') to it.endsWith("|1") }

    fun encodeChoices(choices: Map<String, Boolean>): Set<String> =
        choices.map { (key, on) -> "$key|${if (on) 1 else 0}" }.toSet()

    private fun isEffortOrEnergy(group: TagGroup?): Boolean {
        val name = group?.name?.lowercase() ?: return false
        return effortAndEnergyIcons.any { group.icon?.startsWith(it) == true } || effortAndEnergy.any { it in name }
    }

    fun has(step: SubtaskStep, item: PassOn): Boolean =
        if (item.due != null) step.meta.dueDate == item.due else item.isIn(step.text)

    /** True when [step] lacks [item] and has nothing of its own in its place, e.g. another person. */
    fun lacks(step: SubtaskStep, item: PassOn, ofParent: List<PassOn>): Boolean = when {
        has(step, item) -> false
        item.due != null -> DateChecks.dayOf(step.meta) == null
        else -> !hasOwnValue(step.text, item, ofParent)
    }

    private fun hasOwnValue(text: String, item: PassOn, ofParent: List<PassOn>): Boolean {
        val group = item.group?.takeIf { it.exclusive || it.isPerson } ?: return false
        val tags = TagText.tagsIn(text)
        return group.terms.any { term -> tags.any(term::matches) && (group.exclusive || ofParent.none { it.term == term }) }
    }

    fun give(step: SubtaskStep, item: PassOn, ofParent: List<PassOn>): SubtaskStep = when {
        !lacks(step, item, ofParent) -> step
        item.due != null -> step.copy(meta = step.meta.copy(dueDate = item.due))
        else -> step.copy(tags = step.tags + item.tag)
    }

    fun take(step: SubtaskStep, item: PassOn, definitions: TagDefinitions): SubtaskStep = when {
        !has(step, item) -> step
        item.due != null -> step.copy(meta = step.meta.copy(dueDate = null))
        else -> step.withText(without(step.openText, item), definitions)
    }

    /** [step] with the tag of [term] in place of any other of an exclusive group. */
    fun set(step: SubtaskStep, group: TagGroup, term: TagTerm, definitions: TagDefinitions): SubtaskStep =
        if (TagText.hasTerm(step.text, term)) step else step.withText(TagText.toggle(step.openText, group, term), definitions)

    private fun without(text: String, item: PassOn): String {
        val tags = item.term?.tags ?: listOf(item.tag)
        return tags.fold(text) { acc, tag ->
            Regex("""(^|\s)${Regex.escape(tag)}(?=\s|$)""", RegexOption.IGNORE_CASE).replace(acc, "")
        }.trim()
    }

    /** The first open step gets [day] as the day it is planned for, unless one already has a day. */
    fun planFirst(steps: List<SubtaskStep>, day: LocalDate?): List<SubtaskStep> {
        if (day == null || hasPlannedStep(steps)) return steps
        val first = steps.indexOfFirst { it.words.isNotBlank() }
        return steps.mapIndexed { index, step ->
            if (index == first) step.copy(meta = step.meta.copy(scheduledDate = day.toString())) else step
        }
    }

    fun hasPlannedStep(steps: List<SubtaskStep>): Boolean = steps.any { DateChecks.dayOf(it.meta) != null }

    /**
     * [lines] with [edit] applied to the open task [parent]; null when it or a subtask to change is no
     * longer there as it was shown, so a newer version is never overwritten.
     */
    fun write(lines: List<String>, parent: Todo, edit: SubtaskEdit, tasksPlugin: Boolean, markers: TaskMarkers): List<String>? {
        val tree = TaskTree(MarkdownParser.parse(lines, markers))
        val task = find(tree.todos, parent) ?: return null
        val below = tree.subtasksOf(task).toMutableList()
        fun claim(expected: Todo): Todo? = find(below, expected)?.also { below.remove(it) }

        var result = lines
        val ids = arrayOfNulls<Long>(lines.size)
        // Lines keep their number while texts change.
        for (step in edit.steps) {
            val existing = step.existing?.takeIf { step.isChanged } ?: continue
            val line = (claim(existing) ?: return null).lineIndex
            ids[line] = step.id
            result = edited(result, line, step.text, step.meta, tasksPlugin, markers)
        }
        for (step in edit.steps) {
            val existing = step.existing?.takeIf { !step.isChanged } ?: continue
            claim(existing)?.let { ids[it.lineIndex] = step.id }
        }
        val gone = HashSet<Int>()
        for (todo in edit.removed) {
            val target = find(tree.subtasksOf(task), todo) ?: return null
            gone += target.lineIndex
            tree.subtasksOf(target).mapTo(gone) { it.lineIndex }
        }
        if (edit.parentText != null) {
            val meta = edit.parentMeta ?: task.toMeta()
            if (edit.moveParent) {
                result = DateChecks.applyMoves(result, task.lineIndex, task.toMeta(), meta, RelatedMoves(moveParent = true), markers)
            }
            result = edited(result, task.lineIndex, edit.parentText, meta, tasksPlugin, markers)
        }
        // All of them are below the task, so its own line stays where it is.
        result = result.filterIndexed { index, _ -> index !in gone }
        val idsLeft = ids.filterIndexedTo(mutableListOf()) { index, _ -> index !in gone }
        edit.steps.filter { it.existing == null && it.words.isNotBlank() }.forEach { step ->
            val before = TaskTree(MarkdownParser.parse(result, markers))
            idsLeft.add(MarkdownParser.blockEnd(result, before, before.at(task.lineIndex) ?: return null), step.id)
            result = MarkdownParser.addSubTodo(
                lines = result,
                parentLineIndex = task.lineIndex,
                text = step.text,
                meta = if (tasksPlugin) step.meta else null,
                enableTasksPlugin = tasksPlugin,
                markers = markers,
            ) ?: return null
        }
        if (!SubtaskOrder.isChanged(edit.steps)) return result
        return SubtaskOrder.write(result, task.lineIndex, idsLeft, edit.steps.map { it.id }, markers)
    }

    /**
     * [lines] with [parent] edited to [text] and [meta] (null without the Tasks plugin), and what
     * [moves] and [change] mean for related tasks; null when it is no longer there as it was shown.
     */
    fun editTask(
        lines: List<String>,
        parent: Todo,
        text: String,
        meta: MarkdownParser.TasksMeta?,
        moves: RelatedMoves,
        change: ParentTagChange?,
        markers: TaskMarkers,
    ): List<String>? {
        val task = find(MarkdownParser.parse(lines, markers), parent) ?: return null
        val tagged = if (change == null) lines else applyTagChange(lines, task.lineIndex, change, markers)
        val moved = if (meta == null) tagged else DateChecks.applyMoves(tagged, task.lineIndex, task.toMeta(), meta, moves, markers)
        return edited(moved, task.lineIndex, text, meta ?: task.toMeta(), tasksPlugin = meta != null, markers)
    }

    private fun edited(
        lines: List<String>,
        line: Int,
        text: String,
        meta: MarkdownParser.TasksMeta,
        tasksPlugin: Boolean,
        markers: TaskMarkers,
    ): List<String> =
        if (tasksPlugin) {
            MarkdownParser.editTodo(lines, line, text, meta, enableTasksPlugin = true, markers = markers)
        } else {
            MarkdownParser.editTodoText(lines, line, text, markers)
        }

    /** The task in [todos] that still reads like [expected], the nearest one if there are several. */
    fun find(todos: List<Todo>, expected: Todo): Todo? =
        todos.filter { it.copy(id = expected.id, lineIndex = expected.lineIndex, taskId = expected.taskId, parentLine = expected.parentLine) == expected }
            .minByOrNull { kotlin.math.abs(it.lineIndex - expected.lineIndex) }

    /** What changed between the task's [old] and [new] text that its subtasks should follow; null for nothing. */
    fun tagChange(old: String, new: String, definitions: TagDefinitions, choices: Map<String, Boolean>): ParentTagChange? {
        val before = passable(old, null, definitions)
        val after = passable(new, null, definitions)
        val removed = before.filter { item -> after.none { it.key == item.key } && isOnAtFirst(item, choices) }
        val added = after.filter { item -> before.none { it.key == item.key } && isOnAtFirst(item, choices) }
        if (removed.isEmpty() && added.isEmpty()) return null
        return ParentTagChange(removed, added, definitions, (before + after).distinctBy { it.key })
    }

    /** [step] after the change on its task; a value of its own stays. */
    fun follow(step: SubtaskStep, change: ParentTagChange): SubtaskStep {
        val cleared = change.removed.fold(step) { acc, item -> take(acc, item, change.definitions) }
        return change.added.fold(cleared) { acc, item -> give(acc, item, change.known) }
    }

    /** The subtasks of the note among [steps] that [change] is about. */
    fun affected(steps: List<SubtaskStep>, change: ParentTagChange): List<SubtaskStep> =
        steps.filter { it.existing != null && follow(it, change) != it }

    /**
     * [steps] of the note after their task went from [old] to [new]: they follow a [change] of its tags,
     * and with [shift] those with a date move along with it. Repeating ones keep their own rhythm.
     */
    fun afterParentEdit(
        steps: List<SubtaskStep>,
        old: MarkdownParser.TasksMeta,
        new: MarkdownParser.TasksMeta,
        shift: Boolean,
        change: ParentTagChange?,
    ): List<SubtaskStep> {
        val days = if (shift) DateChecks.daysMoved(old, new) else 0L
        return steps.map { step ->
            if (step.existing == null) return@map step
            val tagged = if (change == null) step else follow(step, change)
            val day = DateChecks.dayOf(tagged.meta)
            if (days == 0L || day == null || !tagged.meta.recurrence.isNullOrBlank()) tagged else {
                tagged.copy(meta = DateChecks.movedTo(tagged.meta, day.plusDays(days)))
            }
        }
    }

    /** The open subtasks of [todo] that [change] is about. */
    fun affected(tree: TaskTree, todo: Todo, change: ParentTagChange): List<Todo> =
        tree.openSubtasksOf(todo).filter { subtask ->
            val step = SubtaskStep.of(0, subtask.text, subtask.toMeta(), change.definitions, subtask)
            follow(step, change).isChanged
        }

    /** [lines] with [change] carried over to the open subtasks of the task at [lineIndex]. */
    fun applyTagChange(lines: List<String>, lineIndex: Int, change: ParentTagChange, markers: TaskMarkers): List<String> {
        val tree = TaskTree(MarkdownParser.parse(lines, markers))
        val todo = tree.at(lineIndex) ?: return lines
        return affected(tree, todo, change).fold(lines) { acc, subtask ->
            val step = follow(SubtaskStep.of(0, subtask.text, subtask.toMeta(), change.definitions, subtask), change)
            MarkdownParser.editTodoText(acc, subtask.lineIndex, step.text, markers)
        }
    }
}

/** A task written with its subtasks in one go: "Plan the party: invite guests, order drinks and borrow a grill". */
data class SpokenSubtasks(val title: String, val steps: List<String>)

object SubtaskWords {
    // A colon after a word; not the one of a time (17:00) or a link.
    private val colon = Regex("""(?<=[\p{L}\p{N})]):\s+""")
    private val separator = Regex("""\s*(?:,\s|;)\s*(?:(?:und|and)\s+)?""", RegexOption.IGNORE_CASE)
    private val lastAnd = Regex("""\s+(?:und|and)\s+""", RegexOption.IGNORE_CASE)
    private val bullet = Regex("""^\s*(?:[-*+]\s+(?:\[.]\s+)?|\d+[.)]\s+)""")

    /** Null unless a title, a colon and at least two parts are there. */
    fun find(text: String): SpokenSubtasks? {
        val at = colon.find(text) ?: return null
        val title = text.substring(0, at.range.first).trim()
        val parts = text.substring(at.range.last + 1).split(separator).toMutableList()
        // "a, b and c": only the last part can hold the "and" of the list.
        parts.removeLastOrNull()?.let { last ->
            val and = lastAnd.findAll(last).lastOrNull()
            if (and == null) parts += last else parts += listOf(last.substring(0, and.range.first), last.substring(and.range.last + 1))
        }
        val steps = parts.map { it.trim().trimEnd('.').trim() }.filter { part -> part.any { it.isLetter() } }
        if (title.none { it.isLetter() } || steps.size < 2) return null
        return SpokenSubtasks(title, steps.map(::capitalized))
    }

    /** Typed or pasted [text] as one subtask per line, without list markers. */
    fun lines(text: String): List<String> =
        text.lines().map { it.replace(bullet, "").trim() }.filter { it.isNotEmpty() }

    private fun capitalized(text: String): String = text.replaceFirstChar { it.uppercase() }
}
