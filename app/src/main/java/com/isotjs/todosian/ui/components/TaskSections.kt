package com.isotjs.todosian.ui.components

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

/** A task with the list it belongs to, for views across lists (lists tab, agenda, daily focus). */
/** A task with its list; [listPath] is the list's path inside its [vault], for saved views limited to a folder. */
data class TaskItem(val todo: Todo, val listUri: Uri, val listName: String, val vault: Uri? = null, val listPath: String = listName)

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
    item: TaskItem,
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
) {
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
        )
        if (showListName) {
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
) {
    itemsIndexed(items, key = { _, t -> "$section:${t.listUri}:${t.todo.lineIndex}:${t.todo.text}" }) { index, item ->
        GroupedTaskRow(
            item = item,
            index = index,
            count = items.size + extraRows,
            showListName = showListName,
            settings = settings,
            tagDefinitions = tagDefinitionsOf(item.listUri),
            tagDisplay = tagDisplay,
            onToggle = { onToggle(item) },
            onEdit = { onEdit(item) },
            onDelete = onDelete?.let { delete -> { delete(item) } },
            onShowNote = onShowNote?.let { show -> { show(item) } },
            modifier = Modifier.animateItem(),
        )
    }
}
