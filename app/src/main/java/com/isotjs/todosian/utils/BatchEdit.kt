package com.isotjs.todosian.utils

import com.isotjs.todosian.data.model.Todo
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.temporal.TemporalAdjusters
import kotlin.math.abs

/** What is done to all selected tasks at once. */
sealed interface BatchChange {
    /** A decision as for a single task: a day, someday, done, deleted, skipped or given up. */
    data class Decide(val decision: TaskDecision) : BatchChange

    /** Sets and takes off tags; a term is set together with its group, so an exclusive one replaces the others. */
    data class Tags(val add: List<Pair<TagGroup, TagTerm>>, val remove: List<TagTerm>) : BatchChange
}

/** A note after a change: how many of its selected tasks it was made to; [lines] null when it stays as it is. */
data class BatchResult(val lines: List<String>?, val done: Int)

/** Tasks taken out of a note to be put into another one, each with everything below it. */
data class BatchTaken(val rest: List<String>, val blocks: List<List<String>>, val done: Int)

/**
 * Changes to several tasks of one note in a single write. Every task is looked up as it was
 * selected; those that are gone or were changed since are left out and not counted.
 */
object BatchEdit {
    fun apply(
        lines: List<String>,
        selected: List<Todo>,
        change: BatchChange,
        now: LocalDateTime,
        tasksPlugin: Boolean,
        markers: TaskMarkers = TaskMarkers.Default,
    ): BatchResult {
        var result = lines
        var done = 0
        // From the bottom up: a change only touches its own line and what is below it.
        for (line in locate(lines, selected, markers).sortedDescending()) {
            val todo = MarkdownParser.parse(result, markers).firstOrNull { it.lineIndex == line } ?: continue
            result = when (change) {
                is BatchChange.Decide -> if (todo.isDone && change.decision != TaskDecision.Delete) null else {
                    DecisionTasks.applyTo(result, todo, change.decision, now, tasksPlugin, markers)
                }
                is BatchChange.Tags -> MarkdownParser.tryEditTodoText(result, line, withTags(todo.text, change), markers)
            } ?: continue
            done++
        }
        return BatchResult(result.takeIf { it != lines }, done)
    }

    /** Takes the selected tasks out of the note, those below another selected one with it. */
    fun take(lines: List<String>, selected: List<Todo>, markers: TaskMarkers = TaskMarkers.Default): BatchTaken {
        val located = locate(lines, selected, markers).toSet()
        val tree = TaskTree(MarkdownParser.parse(lines, markers))
        val tops = located.filter { line -> tree.at(line)?.let(tree::ancestorsOf).orEmpty().none { it.lineIndex in located } }
        var rest = lines
        val blocks = ArrayDeque<List<String>>()
        for (line in tops.sortedDescending()) {
            val (source, block) = MarkdownParser.tryMoveTodoLine(rest, line, emptyList()) ?: continue
            rest = source
            // A subtask on its own must not end up below whatever task the other note ends with.
            val indent = block.first().takeWhile { it.isWhitespace() }
            blocks.addFirst(block.map { it.removePrefix(indent) })
        }
        return BatchTaken(rest, blocks, if (blocks.size == tops.size) located.size else blocks.size)
    }

    /** [blocks] in their order in [gap] of the note, see [NotePlaces]; at its end without one. */
    fun put(lines: List<String>, blocks: List<List<String>>, gap: Int? = null): List<String> {
        val places = NotePlaces(lines)
        return places.inserted(gap ?: places.blocks.size, blocks.flatten())
    }

    /** The lines the [selected] tasks are on now; each line stands for one of them. */
    private fun locate(lines: List<String>, selected: List<Todo>, markers: TaskMarkers): List<Int> {
        val byContent = MarkdownParser.parse(lines, markers).groupByTo(HashMap(), ::contentOf)
        return selected.sortedBy { it.lineIndex }.mapNotNull { wanted ->
            val same = byContent[contentOf(wanted)] ?: return@mapNotNull null
            same.minByOrNull { abs(it.lineIndex - wanted.lineIndex) }?.also(same::remove)?.lineIndex
        }
    }

    /** The task without what depends on where it stands, or an id it may have got since. */
    fun contentOf(todo: Todo): Todo = todo.copy(id = "", lineIndex = 0, taskId = null, parentLine = null)

    /** [text] with the tags of [change] set and taken off. */
    internal fun withTags(text: String, change: BatchChange.Tags): String {
        // An Obsidian block id only works at the end of the text.
        val blockId = Regex("""\s\^[A-Za-z0-9-]+\s*$""").find(text)?.value.orEmpty()
        val cleared = change.remove.fold(text.removeSuffix(blockId)) { acc, term ->
            if (TagText.hasTerm(acc, term)) TagText.toggle(acc, TagGroup(null, listOf(term)), term) else acc
        }
        val tagged = change.add.fold(cleared) { acc, (group, term) -> if (TagText.hasTerm(acc, term)) acc else TagText.toggle(acc, group, term) }
        return (tagged + blockId).ifBlank { text }
    }

    /** The groups of several vaults as one: those of the same name together, each keyword once. */
    fun mergedGroups(definitions: Collection<TagDefinitions>): List<TagGroup> =
        definitions.distinct().flatMap { it.groups }.filter { it.terms.isNotEmpty() }
            .groupBy { it.name?.lowercase() }.values
            .map { same -> same.first().copy(terms = same.flatMap { it.terms }.distinctBy { it.primaryTag.lowercase() }) }

    /** The next Saturday; from Saturday on the one after. */
    fun weekend(today: LocalDate): LocalDate = today.with(TemporalAdjusters.next(DayOfWeek.SATURDAY))

    fun nextWeek(today: LocalDate): LocalDate = today.with(TemporalAdjusters.next(DayOfWeek.MONDAY))
}
