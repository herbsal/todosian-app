package com.isotjs.todosian.ui.components

import java.time.LocalDate
import com.isotjs.todosian.utils.LinkedTask
import com.isotjs.todosian.utils.TaskTree
import com.isotjs.todosian.utils.TaskRows
import com.isotjs.todosian.utils.PlacedRow
import com.isotjs.todosian.utils.DateChecks
import com.isotjs.todosian.R
import androidx.compose.ui.res.stringResource
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.unit.dp
import androidx.compose.material3.Text
import com.isotjs.todosian.data.model.Todo
import com.isotjs.todosian.data.settings.AppSettings
import com.isotjs.todosian.utils.TagDefinitions
import com.isotjs.todosian.utils.TagDisplaySettings

/**
 * A task with the list it belongs to, for views across lists (lists tab, agenda, daily focus).
 * [listPath] is the list's path inside its [vault], for saved views limited to a folder; [tree]
 * holds all tasks of the list.
 */
data class TaskItem(
    val todo: Todo,
    val listUri: Uri,
    val listName: String,
    val vault: Uri? = null,
    val listPath: String = listName,
    val tree: TaskTree? = null,
) {
    internal val key: Pair<Uri, Int> get() = listUri to todo.lineIndex
}

/** The tasks whose subtasks are unfolded with a tap on their counter. */
class UnfoldedTasks internal constructor() {
    private var keys by mutableStateOf(emptySet<Pair<Uri, Int>>())

    operator fun contains(item: TaskItem): Boolean = item.key in keys

    fun toggle(item: TaskItem) {
        keys = if (item.key in keys) keys - item.key else keys + item.key
    }
}

@Composable
fun rememberUnfoldedTasks(): UnfoldedTasks = remember { UnfoldedTasks() }

/** The rows of a section: subtasks below their task when both are in it, unfolded ones added. */
internal fun placedRows(items: List<TaskItem>, unfolded: UnfoldedTasks?): List<PlacedRow<TaskItem>> {
    val shown = LinkedHashMap<Pair<Uri, Int>, TaskItem>()
    items.forEach { shown[it.key] = it }
    if (unfolded != null) {
        items.filter { it in unfolded }.forEach { item ->
            val tree = item.tree ?: return@forEach
            tree.subtasksOf(item.todo).filter { it.lineIndex !in tree.olderRepetitions }.forEach { subtask ->
                val added = item.copy(todo = subtask)
                shown.getOrPut(added.key) { added }
            }
        }
    }
    return TaskRows.arrange(
        items = shown.values.toList(),
        keyOf = { it.key },
        ancestorsOf = { item -> item.tree?.ancestorsOf(item.todo).orEmpty().map { item.listUri to it.lineIndex } },
    )
}

/** The heading of a section of tasks: a list, a day or an agenda bucket. */
@Composable
fun TaskSectionHeader(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    vaultColor: Int? = null,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = modifier.padding(start = 4.dp, top = 12.dp, bottom = 4.dp),
    ) {
        if (vaultColor != null) VaultDot(vaultColor, size = 8.dp)
        Text(text = text, style = MaterialTheme.typography.titleSmall, color = color)
    }
}

/**
 * One task of a section, drawn the same in every view: the rows of a section form one rounded
 * block. With [showListName] the list's name is written below, for sections that mix lists.
 * [onDelete] null: swiping does nothing.
 */
@Composable
fun GroupedTaskRow(
    row: PlacedRow<TaskItem>,
    index: Int,
    count: Int,
    showListName: Boolean,
    settings: AppSettings,
    tagDefinitions: TagDefinitions,
    tagDisplay: TagDisplaySettings,
    onToggle: () -> Unit,
    onEdit: () -> Unit,
    modifier: Modifier = Modifier,
    onDelete: (() -> Unit)? = null,
    onShowNote: (() -> Unit)? = null,
    unfolded: UnfoldedTasks? = null,
    note: RowNote? = null,
) {
    val item = row.item
    val tree = item.tree
    val links = LocalDependencies.current
    val task = LinkedTask(item.vault?.toString().orEmpty(), item.listUri.toString(), item.todo)
    val blockers = remember(links, task) { links.blockersOf(task.vault, task.todo) }
    val selection = LocalTaskSelection.current?.takeIf { it.active }
    val badge = tree?.let { subtaskBadge(item.todo, it) }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(groupedRowShape(index, count))
            .background(MaterialTheme.colorScheme.surfaceContainer),
    ) {
        TodoRow(
            todo = item.todo,
            enableTasksPluginSupport = settings.enableTasksPluginSupport,
            useEmojisInUi = settings.tasksPluginUseEmojisInUi,
            onToggle = onToggle,
            onEdit = onEdit,
            onAddSubtask = {},
            onRequestDelete = onDelete ?: {},
            onRequestMove = null,
            onShowNote = onShowNote,
            allowMove = false,
            showSubtaskButton = false,
            tagDefinitions = tagDefinitions,
            tagDisplay = tagDisplay,
            shape = RectangleShape,
            showDivider = index > 0,
            place = row.place,
            parent = if (row.needsParentName) tree?.parentOf(item.todo) else null,
            badge = badge,
            onBadgeClick = if (unfolded == null) null else ({ unfolded.toggle(item) }),
            badgeClickLabel = unfolded?.let {
                stringResource(if (item in it) R.string.subtasks_fold else R.string.subtasks_unfold)
            },
            hint = tree?.takeIf { settings.enableTasksPluginSupport }?.let { DateChecks.rowHint(item.todo, it, LocalDate.now()) },
            note = note ?: linkNote(blockers, links.waitersOf(task.key).size),
            lastDone = lastDoneOf(item.todo, tree, settings),
            dimmed = blockers.isNotEmpty(),
            selected = selection?.let { item in it },
            onSelect = { selection?.toggle(item) },
        )
        // Rows below their task are in the same list.
        if (showListName && row.place.depth == 0) {
            // With several vaults a dot in the vault's color tells where the task comes from.
            val vaultColor = item.vault?.let { LocalVaultColors.current[it] }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.padding(start = 40.dp, bottom = 6.dp),
            ) {
                if (vaultColor != null) VaultDot(vaultColor, size = 8.dp)
                Text(
                    text = item.listName,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** The rows of one section; [section] keeps the keys apart when a task shows in two sections. */
fun LazyListScope.groupedTaskRows(
    section: String,
    items: List<TaskItem>,
    showListName: Boolean,
    settings: AppSettings,
    tagDefinitionsOf: (Uri) -> TagDefinitions,
    tagDisplay: TagDisplaySettings,
    onToggle: (TaskItem) -> Unit,
    onEdit: (TaskItem) -> Unit,
    onDelete: ((TaskItem) -> Unit)? = null,
    onShowNote: ((TaskItem) -> Unit)? = null,
    extraRows: Int = 0,
    unfolded: UnfoldedTasks? = null,
    noteOf: (@Composable (TaskItem) -> RowNote?)? = null,
) {
    val rows = placedRows(items, unfolded)
    itemsIndexed(rows, key = { _, r -> "$section:${r.item.listUri}:${r.item.todo.lineIndex}:${r.item.todo.text}" }) { index, row ->
        val item = row.item
        GroupedTaskRow(
            row = row,
            index = index,
            count = rows.size + extraRows,
            showListName = showListName,
            settings = settings,
            tagDefinitions = tagDefinitionsOf(item.listUri),
            tagDisplay = tagDisplay,
            onToggle = { onToggle(item) },
            onEdit = { onEdit(item) },
            onDelete = onDelete?.let { delete -> { delete(item) } },
            onShowNote = onShowNote?.let { show -> { show(item) } },
            unfolded = unfolded,
            note = noteOf?.invoke(item),
            modifier = Modifier.animateItem(),
        )
    }
}
