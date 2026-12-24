package com.isotjs.todosian.utils

/** Where a row stands below its parent, for indenting it and drawing the connecting lines. */
data class RowPlace(
    val depth: Int = 0,
    /** No further row on the same level follows below the same parent. */
    val isLast: Boolean = true,
    /** For each level above this one, outermost first: whether its line goes on below this row. */
    val lines: List<Boolean> = emptyList(),
    /** Rows of its own follow, so a line starts at its check circle. */
    val hasRowsBelow: Boolean = false,
)

data class PlacedRow<T>(
    val item: T,
    val place: RowPlace,
    /** The parent task is not the row right above in the tree, so its name has to be written. */
    val needsParentName: Boolean,
)

object TaskRows {
    /**
     * Puts each item below the nearest of its ancestors among [items]; everything else keeps the
     * given order. [ancestorsOf] lists the keys of an item's ancestors, the parent first.
     */
    fun <T> arrange(items: List<T>, keyOf: (T) -> Any, ancestorsOf: (T) -> List<Any>): List<PlacedRow<T>> {
        val keys = items.mapTo(HashSet(), keyOf)
        val nestedUnder = items.associateWith { item -> ancestorsOf(item).firstOrNull { it in keys } }
        val children = items.filter { nestedUnder[it] != null }.groupBy { nestedUnder[it] }
        val rows = ArrayList<PlacedRow<T>>(items.size)

        fun add(item: T, depth: Int, isLast: Boolean, lines: List<Boolean>) {
            val below = children[keyOf(item)].orEmpty()
            val parent = ancestorsOf(item).firstOrNull()
            rows += PlacedRow(
                item = item,
                place = RowPlace(depth, isLast, lines, hasRowsBelow = below.isNotEmpty()),
                needsParentName = parent != null && parent != nestedUnder[item],
            )
            // The line of this row's own level goes on beside the rows below it.
            val nextLines = if (depth == 0) emptyList() else lines + !isLast
            below.forEachIndexed { index, child -> add(child, depth + 1, index == below.lastIndex, nextLines) }
        }
        items.filter { nestedUnder[it] == null }.forEach { add(it, 0, true, emptyList()) }
        return rows
    }
}
