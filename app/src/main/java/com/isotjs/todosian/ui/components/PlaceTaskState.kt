package com.isotjs.todosian.ui.components

import android.net.Uri
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import com.isotjs.todosian.utils.MarkdownParser
import com.isotjs.todosian.utils.NoteBlock
import com.isotjs.todosian.utils.NoteBlockKind
import com.isotjs.todosian.utils.NotePlaces
import com.isotjs.todosian.utils.TagDefinitions
import com.isotjs.todosian.utils.TagDisplay
import com.isotjs.todosian.utils.TagDisplaySettings
import com.isotjs.todosian.utils.TaskMarkers
import com.isotjs.todosian.data.model.Todo

/** A task to put somewhere in the note [target], which can be the one it is in. */
internal data class PlacedTask(
    val source: Uri,
    val target: Uri,
    val lineIndex: Int,
    /** The whole line, to find the task again when the note changed. */
    val line: String,
    val copy: Boolean = false,
    val targetName: String = "",
) {
    val staysInNote: Boolean get() = source == target
}

/** The [selected] tasks, by their notes, to put together somewhere in the note [target]. */
internal data class PlacedTasks(val selected: Map<Uri, List<Todo>>, val target: Uri, val targetName: String)

/** The note [lines] while the place of a task in it is chosen; [ownLine] is its line when it is in there already. */
@Stable
internal class PlaceTaskState(
    val lines: List<String>,
    ownLine: Int?,
    definitions: TagDefinitions,
    markers: TaskMarkers,
) : DragOrder {
    val places = NotePlaces(lines, ownLine)

    /** Where the task goes; a new one starts at the end of the note. */
    var gap by mutableIntStateOf(places.current ?: places.gaps.last())
        private set

    /** What is shown of each block, by its id; the properties are left out, nothing goes above them. */
    val rows: Map<Long, PlaceRow>

    init {
        val todos = MarkdownParser.parse(lines, markers).associateBy { it.lineIndex }
        fun titleOf(text: String) = TagDisplay.split(text, definitions, TagDisplaySettings()).title
        rows = places.blocks.withIndex()
            .filter { (_, block) -> block.kind != NoteBlockKind.PROPERTIES }
            .associate { (index, block) ->
                val tasks = if (block.kind != NoteBlockKind.TASK) emptyList() else {
                    (block.from until block.to).mapNotNull(todos::get)
                        .map { PlaceRow.Task(titleOf(it.text), it.isDone, it.indentLevel) }
                }
                index.toLong() to PlaceRow(block, textOf(block), tasks)
            }
    }

    /** The ids in the order shown, with the task where it goes. */
    val order: List<Long>
        get() = rows.keys.filter { it < gap } + TASK + rows.keys.filter { it >= gap }

    /** The task was above everything that is shown. */
    val wasFirst: Boolean get() = places.current != null && rows.keys.none { it < places.current }

    private fun textOf(block: NoteBlock): String {
        val line = lines[block.from].trim()
        return when (block.kind) {
            NoteBlockKind.HEADING -> line.trim('#', ' ')
            NoteBlockKind.QUOTE -> line.trimStart('>', ' ')
            else -> line
        }
    }

    fun placeFirst() {
        gap = places.gaps.first()
    }

    fun placeBelow(id: Long) {
        gap = places.below(id.toInt())
    }

    private fun nextGap(down: Boolean): Int? =
        if (down) places.gaps.firstOrNull { it > gap } else places.gaps.lastOrNull { it < gap }

    fun canMove(down: Boolean): Boolean = nextGap(down) != null

    override fun blockOf(id: Long): Set<Long> = setOf(id)

    override fun passedBy(id: Long, down: Boolean): List<Long> {
        val next = nextGap(down) ?: return emptyList()
        return (minOf(gap, next) until maxOf(gap, next)).map { it.toLong() }
    }

    override fun move(id: Long, down: Boolean) {
        gap = nextGap(down) ?: return
    }

    companion object {
        /** The id of the task that is placed; the others are the numbers of their blocks. */
        const val TASK = -1L
    }
}

/** A block of the note: its first line, or its [tasks] when it is one with subtasks. */
internal data class PlaceRow(val block: NoteBlock, val text: String, val tasks: List<Task>) {
    data class Task(val title: String, val isDone: Boolean, val indentLevel: Int)
}
