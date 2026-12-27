package com.isotjs.todosian.utils

enum class NoteBlockKind { PROPERTIES, HEADING, TASK, LIST_ITEM, TEXT, QUOTE, TABLE, CODE, COMMENT }

/** Lines [from] until [to] of a note that belong together, without the blank lines after them. */
data class NoteBlock(val from: Int, val to: Int, val kind: NoteBlockKind)

/** A task goes to gap [gap] of the note that read [lines] when the place was chosen, see [NotePlaces]. */
data class TaskPlace(val lines: List<String>, val gap: Int)

/**
 * The places of a note a task can stand at: only between whole [blocks], so it never ends up inside
 * another task, a table or code, and no line changes the task it belongs to. Gap `n` is above block
 * `n`, the last one at the end of the note.
 *
 * With [task], the line of a task that is to change its place, its block is [taken] out of [blocks].
 */
class NotePlaces(private val lines: List<String>, task: Int? = null) {
    /** The task with its subtasks and notes; null when it is not a block of its own, e.g. a subtask. */
    val taken: NoteBlock?
    val blocks: List<NoteBlock>

    /** The gap [taken] is in now. */
    val current: Int?

    init {
        val all = NoteBlocks.of(lines)
        taken = all.firstOrNull { it.kind == NoteBlockKind.TASK && it.from == task && !startsIndented(it) }
        blocks = all - setOfNotNull(taken)
        current = taken?.let { own -> blocks.count { it.from < own.from } }
    }

    val gaps: List<Int> = (0..blocks.size).filter { gap ->
        val next = blocks.getOrNull(gap)
        // Below a task, an indented line would become part of it.
        gap == current || next == null || (next.kind != NoteBlockKind.PROPERTIES && !startsIndented(next))
    }

    private fun startsIndented(block: NoteBlock): Boolean = lines[block.from].first().isWhitespace()

    /** The first gap below block [index]. */
    fun below(index: Int): Int = gaps.first { it > index }

    /** The note with [taken] in [gap]. */
    fun moved(gap: Int): List<String> {
        val own = taken
        if (own == null || gap == current) return lines
        val block = lines.subList(own.from, own.to)
        val at = lineOf(gap)
        return if (at <= own.from) {
            val between = lines.subList(at, own.from)
            put(lines.subList(0, at), block, gap) + between + separator(own) + lines.subList(own.to, lines.size)
        } else {
            val between = lines.subList(own.to, at)
            put(lines.subList(0, own.from) + separator(own) + between, block, gap) + lines.subList(at, lines.size)
        }
    }

    /** The note without [taken]. */
    fun without(): List<String> {
        val own = taken ?: return lines
        return lines.subList(0, own.from) + separator(own) + lines.subList(own.to, lines.size)
    }

    /** The note with the task lines [block] of another one in [gap]. */
    fun inserted(gap: Int, block: List<String>): List<String> {
        val at = lineOf(gap)
        return put(lines.subList(0, at), block, gap) + lines.subList(at, lines.size)
    }

    private fun lineOf(gap: Int): Int {
        val above = blocks.getOrNull(gap - 1)
        val below = blocks.getOrNull(gap)
        // The first task of a list joins it, below the blank line that sets the list apart.
        val startsList = above?.kind != NoteBlockKind.TASK && below?.kind == NoteBlockKind.TASK
        return if (above == null || startsList) below?.from ?: 0 else above.to
    }

    /** [block] below [above]; text right after it would read as part of the task without a blank line. */
    private fun put(above: List<String>, block: List<String>, gap: Int): List<String> {
        val next = blocks.getOrNull(gap)?.takeIf { it.from == lineOf(gap) }
        return above + block + if (next != null && next.kind in FLOWING) listOf("") else emptyList()
    }

    /** A blank line when the text above and below [own] would run together without it. */
    private fun separator(own: NoteBlock): List<String> {
        val above = blocks.lastOrNull { it.to == own.from } ?: return emptyList()
        val below = blocks.firstOrNull { it.from == own.to } ?: return emptyList()
        val runsOn = above.kind in FLOWING || above.kind == NoteBlockKind.QUOTE
        return if (runsOn && below.kind in FLOWING) listOf("") else emptyList()
    }

    private companion object {
        val FLOWING = setOf(NoteBlockKind.TEXT, NoteBlockKind.TABLE)
    }
}

/** Splits a note into its [NoteBlock]s. */
private object NoteBlocks {
    private val FENCE = Regex("""^\s*(`{3,}|~{3,})(.*)$""")
    private val HEADING = Regex("""^\s{0,3}#{1,6}(\s|$)""")
    private val LIST_ITEM = Regex("""^\s*([-*+]|\d+[.)])(\s|$)""")

    /** Obsidian comments and formulas: both can hold blank lines. */
    private val PAIRED = listOf("%%", "$$")

    fun of(lines: List<String>): List<NoteBlock> {
        val tree = TaskTree(MarkdownParser.parse(lines))
        val blocks = mutableListOf<NoteBlock>()
        var from = propertiesEnd(lines)
        if (from > 0) blocks += NoteBlock(0, from, NoteBlockKind.PROPERTIES)
        while (from < lines.size) {
            if (lines[from].isBlank()) {
                from++
                continue
            }
            val kind = kindOf(lines[from])
            val end = when (kind) {
                NoteBlockKind.CODE -> fenceEnd(lines, from)
                NoteBlockKind.HEADING, NoteBlockKind.COMMENT -> from + 1
                NoteBlockKind.TASK -> tree.at(from)?.let { MarkdownParser.blockEnd(lines, tree, it) } ?: (from + 1)
                NoteBlockKind.LIST_ITEM -> itemEnd(lines, from)
                else -> textEnd(lines, from)
            }
            val whole = if (kind == NoteBlockKind.CODE) end else closed(lines, from, end)
            blocks += NoteBlock(from, whole, kind)
            from = whole
        }
        return blocks
    }

    private fun kindOf(line: String): NoteBlockKind {
        val start = line.trimStart()
        return when {
            FENCE.matches(line) -> NoteBlockKind.CODE
            MarkdownParser.isTaskLine(line) -> NoteBlockKind.TASK
            HEADING.containsMatchIn(line) -> NoteBlockKind.HEADING
            LIST_ITEM.containsMatchIn(line) -> NoteBlockKind.LIST_ITEM
            start.startsWith("%%") -> NoteBlockKind.COMMENT
            start.startsWith("|") -> NoteBlockKind.TABLE
            start.startsWith(">") -> NoteBlockKind.QUOTE
            else -> NoteBlockKind.TEXT
        }
    }

    private fun propertiesEnd(lines: List<String>): Int {
        if (lines.firstOrNull()?.removePrefix("\uFEFF")?.trimEnd() != "---") return 0
        val end = lines.drop(1).indexOfFirst { it.trimEnd() == "---" }
        return if (end < 0) 0 else end + 2
    }

    /** The line after the code that starts at [from]; it runs to the end of the note when nothing closes it. */
    private fun fenceEnd(lines: List<String>, from: Int): Int {
        val mark = FENCE.matchEntire(lines[from])?.groupValues?.get(1) ?: return from + 1
        for (index in from + 1 until lines.size) {
            val match = FENCE.matchEntire(lines[index]) ?: continue
            if (match.groupValues[1].startsWith(mark) && match.groupValues[2].isBlank()) return index + 1
        }
        return lines.size
    }

    private fun itemEnd(lines: List<String>, from: Int): Int {
        var end = from + 1
        for (index in from + 1 until lines.size) {
            if (lines[index].isBlank()) continue
            if (!lines[index].first().isWhitespace()) break
            end = index + 1
        }
        return end
    }

    private fun textEnd(lines: List<String>, from: Int): Int {
        val breaks = setOf(NoteBlockKind.CODE, NoteBlockKind.TASK, NoteBlockKind.HEADING, NoteBlockKind.LIST_ITEM, NoteBlockKind.COMMENT)
        var end = from + 1
        while (end < lines.size && lines[end].isNotBlank() && kindOf(lines[end]) !in breaks) end++
        return end
    }

    /** [end], or later when code, a comment or a formula that starts in the block goes on below it. */
    private fun closed(lines: List<String>, from: Int, end: Int): Int {
        var to = end
        var index = from
        while (index < to) {
            if (FENCE.matches(lines[index])) {
                index = fenceEnd(lines, index)
                to = maxOf(to, index)
                continue
            }
            val open = PAIRED.firstOrNull { lines[index].split(it).size % 2 == 0 }
            val close = open?.let { mark -> (index + 1 until lines.size).firstOrNull { mark in lines[it] } }
            if (close != null) {
                index = close
                to = maxOf(to, close + 1)
            }
            index++
        }
        return to
    }
}
