package com.isotjs.todosian.ui.components

import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.HourglassEmpty
import androidx.compose.material.icons.outlined.TaskAlt
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import com.isotjs.todosian.R
import com.isotjs.todosian.data.FileRepository
import com.isotjs.todosian.data.model.Category
import com.isotjs.todosian.data.model.Todo
import com.isotjs.todosian.data.model.dependencies
import com.isotjs.todosian.data.model.linked
import com.isotjs.todosian.data.settings.AppSettings
import com.isotjs.todosian.utils.Dependencies
import com.isotjs.todosian.utils.LinkedTask
import com.isotjs.todosian.utils.MarkdownParser
import com.isotjs.todosian.utils.TaskKey
import kotlinx.coroutines.launch

/** Where the task being edited is, for choosing what it waits for. */
class TaskPlaceInVault(val fileRepository: FileRepository, val noteUri: Uri)

private const val MAX_CHOICES = 100

/**
 * "Only after … is done": the tasks this one waits for, with a search to add more, and those that
 * wait for it. Says so when that is not possible, as the note is in none of the vaults.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun WaitForEditor(
    place: TaskPlaceInVault,
    /** The task as it is in its note; null for a new one. */
    todo: Todo?,
    meta: MarkdownParser.TasksMeta,
    onMetaChange: (MarkdownParser.TasksMeta) -> Unit,
    settings: AppSettings,
    modifier: Modifier = Modifier,
    /** Opens the search right away. */
    chooseAtOnce: Boolean = false,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var reads by remember { mutableIntStateOf(0) }
    var choosing by remember { mutableStateOf(chooseAtOnce) }
    // The id is written first; by then other fields may have been changed.
    val currentMeta by rememberUpdatedState(meta)
    val changeMeta by rememberUpdatedState(onMetaChange)
    val read by produceState<List<Category>?>(null, reads) {
        value = place.fileRepository.getIndexedCategories(settings.toTaskMarkers())
    }
    val categories = read.orEmpty()
    val own = categories.firstOrNull { it.uri == place.noteUri }
    if (read != null && own == null) {
        Text(
            text = stringResource(R.string.link_not_here),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = modifier.padding(vertical = 8.dp),
        )
        return
    }
    val links = remember(categories) { categories.dependencies(tasksPlugin = true) }
    val byId = remember(categories, own?.vault) {
        categories.filter { it.vault == own?.vault }.flatMap { it.todos }
            // The next task of a repeating one may still have the id of the one that is done.
            .sortedBy { it.isDone }
            .filter { it.taskId != null }.distinctBy { it.taskId }.associateBy { it.taskId.orEmpty() }
    }
    val inNote = todo?.let { edited -> own?.todos.orEmpty().filter { it.text == edited.text }.minByOrNull { kotlin.math.abs(it.lineIndex - edited.lineIndex) } }
    val waitsFor = meta.dependsOn.orEmpty()
    val waiter = own?.linked((inNote ?: Todo(id = "", text = "", isDone = false, lineIndex = -1)).copy(dependsOn = waitsFor))
    val waiters = if (inNote == null || waiter == null) emptyList() else links.waitersOf(TaskKey(waiter.note, inNote.lineIndex))

    fun choose(task: LinkedTask) {
        choosing = false
        scope.launch {
            place.fileRepository.ensureTaskId(task.note.toUri(), task.todo, settings.toTaskMarkers())
                .onSuccess { id -> changeMeta(currentMeta.copy(dependsOn = (currentMeta.dependsOn.orEmpty() + id).distinct())) }
                .onFailure { Toast.makeText(context, R.string.link_failed, Toast.LENGTH_LONG).show() }
            reads++
        }
    }

    Column(modifier = modifier.fillMaxWidth()) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            waitsFor.forEach { id ->
                val blocker = byId[id]
                val label = blocker?.let { shortLabel(it.text) } ?: if (read == null) "…" else stringResource(R.string.link_missing)
                SetMetaChip(
                    label = if (blocker?.isDone == false) stringResource(R.string.link_waits_for, label) else label,
                    emoji = if (blocker?.isDone == true) "✅" else "⛔",
                    icon = if (blocker?.isDone == true) Icons.Outlined.TaskAlt else Icons.Outlined.HourglassEmpty,
                    useEmoji = settings.tasksPluginUseEmojisInUi,
                    clearDescription = stringResource(R.string.category_tasks_remove_value, label),
                    onClick = { choosing = true },
                    onClear = { onMetaChange(meta.copy(dependsOn = waitsFor - id)) },
                )
            }
            AddMetaChip(
                label = stringResource(R.string.link_add),
                emoji = "⛔",
                icon = Icons.Outlined.HourglassEmpty,
                useEmoji = settings.tasksPluginUseEmojisInUi,
                onClick = { choosing = true },
            )
        }
        if (waiters.isNotEmpty()) {
            Text(
                text = stringResource(R.string.link_waiting_for_this, waiters.joinToString(", ") { shortLabel(it.todo.text) }),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }

    if (choosing && own != null && waiter != null) {
        // A task is done after its subtasks, so none of these can wait for it.
        val above = inNote?.let { own.tree.ancestorsOf(it) }.orEmpty().mapTo(HashSet()) { TaskKey(waiter.note, it.lineIndex) }
        WaitForSheet(
            links = links,
            waiter = waiter,
            without = above,
            nameOf = { note -> categories.firstOrNull { it.uri.toString() == note }?.displayName.orEmpty() },
            onChoose = ::choose,
            onDismiss = { choosing = false },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun WaitForSheet(
    links: Dependencies,
    waiter: LinkedTask,
    without: Set<TaskKey>,
    nameOf: (String) -> String,
    onChoose: (LinkedTask) -> Unit,
    onDismiss: () -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    val choices = remember(links, waiter, without, query) { links.choicesFor(waiter, query, without).take(MAX_CHOICES) }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
            Text(text = stringResource(R.string.link_title), style = MaterialTheme.typography.titleLarge)
            Text(
                text = stringResource(R.string.link_choose_hint),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 8.dp),
            )
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                singleLine = true,
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                placeholder = { Text(text = stringResource(R.string.link_search)) },
                modifier = Modifier.fillMaxWidth(),
            )
            if (choices.isEmpty()) {
                Text(
                    text = stringResource(R.string.link_nothing_found),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 16.dp),
                )
            }
            LazyColumn {
                items(choices) { task ->
                    ListItem(
                        headlineContent = { Text(text = shortLabel(task.todo.text), maxLines = 2, overflow = TextOverflow.Ellipsis) },
                        supportingContent = { Text(text = nameOf(task.note), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        modifier = Modifier.clickable { onChoose(task) },
                    )
                }
            }
        }
    }
}
