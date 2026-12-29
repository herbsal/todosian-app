package com.isotjs.todosian.ui.components

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.Checklist
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.isotjs.todosian.R
import com.isotjs.todosian.utils.BatchEdit
import kotlin.math.abs

/** The tasks ticked for a change to all of them at once; while [active], a tap on a task selects it. */
class TaskSelection {
    var active by mutableStateOf(false)
        private set
    private var chosen by mutableStateOf<Map<Pair<Uri, Int>, TaskItem>>(emptyMap())

    /** The tasks "All" selects. */
    private var shown by mutableStateOf<List<TaskItem>>(emptyList())

    /** Reads the tasks again after they were changed; set by the screen that shows them. */
    internal var onChanged: () -> Unit = {}

    val items: Collection<TaskItem> get() = chosen.values
    val size: Int get() = chosen.size
    val hasAll: Boolean get() = hasAll(shown)

    operator fun contains(item: TaskItem): Boolean = item.key in chosen

    fun hasAll(items: List<TaskItem>): Boolean = items.isNotEmpty() && items.all { it in this }

    fun start() {
        chosen = emptyMap()
        active = true
    }

    fun stop() {
        active = false
        chosen = emptyMap()
    }

    fun toggle(item: TaskItem) {
        chosen = if (item in this) chosen - item.key else chosen + (item.key to item)
    }

    /** Selects all of [items], or none of them when all are selected already. */
    fun toggleAll(items: List<TaskItem> = shown) {
        active = true
        chosen = if (hasAll(items)) chosen - items.map { it.key }.toSet() else chosen + items.associateBy { it.key }
    }

    /**
     * The tasks were read again or filtered: selected ones that moved in their note stay selected,
     * those that are gone, changed or out of [pool] and what is below it do not.
     */
    internal fun update(pool: List<TaskItem>, shown: List<TaskItem>) {
        this.shown = shown
        if (chosen.isEmpty()) return
        val uris = chosen.values.mapTo(HashSet()) { it.listUri }
        val candidates = LinkedHashMap<Pair<Uri, Int>, TaskItem>()
        pool.filter { it.listUri in uris }.forEach { item ->
            candidates[item.key] = item
            item.tree?.subtasksOf(item.todo)?.forEach { below -> item.copy(todo = below).let { candidates.getOrPut(it.key) { it } } }
        }
        val byContent = candidates.values.groupByTo(HashMap()) { it.listUri to BatchEdit.contentOf(it.todo) }
        chosen = chosen.values.mapNotNull { old ->
            val same = byContent[old.listUri to BatchEdit.contentOf(old.todo)] ?: return@mapNotNull null
            same.minByOrNull { abs(it.todo.lineIndex - old.todo.lineIndex) }?.also(same::remove)
        }.associateBy { it.key }
    }
}

/** The selection of the screen; null where tasks cannot be selected. */
val LocalTaskSelection = compositionLocalOf<TaskSelection?> { null }

/** Tells [selection] about the tasks of a view: all of them, and those in sight. */
@Composable
internal fun SelectionSource(selection: TaskSelection, pool: List<TaskItem>, shown: List<TaskItem> = pool) {
    LaunchedEffect(selection, pool, shown) { selection.update(pool, shown) }
}

/** Starts selecting. */
@Composable
internal fun SelectButton(selection: TaskSelection, modifier: Modifier = Modifier) {
    IconButton(onClick = selection::start, modifier = modifier) {
        Icon(
            imageVector = Icons.Outlined.Checklist,
            contentDescription = stringResource(R.string.select_tasks),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** While selecting, in place of the filters: how many are selected, all of them, and the way out. */
@Composable
internal fun SelectionHeader(selection: TaskSelection, modifier: Modifier = Modifier) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.secondaryContainer, RoundedCornerShape(16.dp)),
    ) {
        IconButton(onClick = selection::stop) {
            Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.select_end))
        }
        Text(
            text = stringResource(R.string.select_count, selection.size),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.weight(1f).padding(start = 4.dp),
        )
        TextButton(onClick = { selection.toggleAll() }) {
            Text(text = stringResource(if (selection.hasAll) R.string.select_none else R.string.select_all))
        }
    }
}
