package com.isotjs.todosian.utils

import com.isotjs.todosian.data.model.Todo

/** One row of an open list. */
data class ListRow(
    val todo: Todo,
    val place: RowPlace,
    /** Shown only because a subtask of it matches the filter. */
    val isContext: Boolean,
    /** Position inside its rounded card and the number of rows of that card. */
    val indexInCard: Int,
    val cardSize: Int,
)

/** The rows of a list, split into what still has something open and what is finished. */
data class ListSections(val active: List<ListRow>, val completed: List<ListRow>) {
    val openCount: Int get() = active.count { !it.isContext && !it.todo.isDone }
    val completedCount: Int get() = completed.count { !it.isContext }
}

/**
 * Lays out an open list in blocks: a task and its subtasks stay together, and the block counts as
 * active until everything in it is done.
 */
object ListBlocks {
    /** [blocks] in display order, each a task with its subtasks in file order. */
    fun sections(tree: TaskTree, blocks: List<List<Todo>>, matches: (Todo) -> Boolean): ListSections {
        val (active, completed) = blocks.partition { block -> block.any { !it.isDone } }
        return ListSections(rows(tree, active, matches), rows(tree, completed, matches))
    }

    fun rows(tree: TaskTree, blocks: List<List<Todo>>, matches: (Todo) -> Boolean): List<ListRow> {
        val placed = blocks.mapNotNull { block ->
            val matching = block.filter { it.lineIndex !in tree.olderRepetitions && matches(it) }
            val matchingLines = matching.mapTo(HashSet()) { it.lineIndex }
            val context = matching.flatMap(tree::ancestorsOf).filter { it.lineIndex !in matchingLines }.distinct()
            TaskRows.arrange(
                items = (matching + context).sortedBy { it.lineIndex },
                keyOf = { it.lineIndex },
                ancestorsOf = { todo -> tree.ancestorsOf(todo).map { it.lineIndex } },
            ).map { it to (it.item.lineIndex !in matchingLines) }.takeIf { it.isNotEmpty() }
        }
        // Single tasks share one card; a task with subtasks gets a card of its own.
        val cards = ArrayList<MutableList<Pair<PlacedRow<Todo>, Boolean>>>()
        var joinable = false
        for (block in placed) {
            val single = block.size == 1
            if (single && joinable) cards.last().addAll(block) else cards.add(block.toMutableList())
            joinable = single
        }
        return cards.flatMap { card ->
            card.mapIndexed { index, (row, isContext) -> ListRow(row.item, row.place, isContext, index, card.size) }
        }
    }
}
