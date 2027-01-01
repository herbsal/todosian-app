package com.isotjs.todosian.ui.components

import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import com.isotjs.todosian.R
import com.isotjs.todosian.TodosianApplication
import com.isotjs.todosian.data.FileRepository
import com.isotjs.todosian.data.model.Todo
import com.isotjs.todosian.data.model.linked
import com.isotjs.todosian.data.settings.AppSettings
import com.isotjs.todosian.utils.CutLink
import com.isotjs.todosian.utils.CutLinks
import com.isotjs.todosian.utils.LinkedTask
import com.isotjs.todosian.utils.TagDefinitions
import com.isotjs.todosian.utils.TagDisplay
import com.isotjs.todosian.utils.TagDisplaySettings
import com.isotjs.todosian.utils.TaskKey
import com.isotjs.todosian.utils.TaskMarkers
import kotlin.math.abs
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow

private const val MAX_CARDS = 20

/** The links that end when [selected], by their notes, go to the list [target]; none within a vault. */
internal suspend fun findCutLinks(
    fileRepository: FileRepository,
    settings: AppSettings,
    selected: Map<Uri, List<Todo>>,
    target: Uri,
    copy: Boolean = false,
): CutLinks {
    if (!settings.enableTasksPluginSupport) return CutLinks.NONE
    val categories = fileRepository.getIndexedCategories(settings.toTaskMarkers())
    val targetVault = categories.firstOrNull { it.uri == target }?.vault ?: return CutLinks.NONE
    val moving = HashSet<TaskKey>()
    categories.filter { it.vault != targetVault }.forEach { category ->
        selected[category.uri].orEmpty().forEach { wanted ->
            val todo = category.todos.filter { it.text == wanted.text && it.isDone == wanted.isDone }
                .minByOrNull { abs(it.lineIndex - wanted.lineIndex) } ?: return@forEach
            // Moving takes along what is below the task, a copy is the task alone.
            (if (copy) listOf(todo) else category.tree.subtasksOf(todo) + todo).mapTo(moving) { category.linked(it).key }
        }
    }
    if (moving.isEmpty()) return CutLinks.NONE
    return CutLinks.of(categories.flatMap { list -> list.todos.map { list.linked(it) } }, moving, targetVault.toString(), copy)
}

/** Takes the links of [cuts] out of their notes. */
internal suspend fun removeLinks(fileRepository: FileRepository, cuts: List<CutLink>, markers: TaskMarkers) {
    cuts.groupBy { it.waiter.note }.forEach { (note, ofNote) ->
        fileRepository.updateLines(note.toUri()) { lines -> CutLinks.removed(lines, ofNote, markers) }.getOrThrow()
    }
}

/** Who waits for whom: a card for each waiting task, with the tasks it waits for below it. */
@Composable
internal fun CutLinkCards(cuts: List<CutLink>) {
    val shown = cuts.take(MAX_CARDS)
    val look = rememberTaskLook(shown.flatMap { it.blockers + it.waiter })
    shown.forEach { cut ->
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainerHighest,
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(12.dp)) {
                LinkedTaskText(cut.waiter, look)
                Text(
                    text = stringResource(R.string.link_cut_waits_for),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(top = 8.dp, bottom = 4.dp),
                )
                BlockerTexts(cut.blockers, look, Modifier.padding(start = 12.dp))
            }
        }
    }
    if (cuts.size > shown.size) Text(text = stringResource(R.string.subtask_plan_more, cuts.size - shown.size))
}

/** The tasks another one waits for, with what tells them apart. */
@Composable
internal fun BlockerCard(blockers: List<LinkedTask>) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier.fillMaxWidth(),
    ) { BlockerTexts(blockers, rememberTaskLook(blockers), Modifier.padding(12.dp)) }
}

@Composable
private fun BlockerTexts(blockers: List<LinkedTask>, look: TaskLook, modifier: Modifier) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        blockers.forEach { LinkedTaskText(it, look) }
    }
}

/** How tasks of several notes are shown: the tags of each note, and the settings. */
private class TaskLook(val definitions: Map<Uri, TagDefinitions>, val tagDisplay: TagDisplaySettings, val settings: AppSettings)

@Composable
private fun rememberTaskLook(tasks: List<LinkedTask>): TaskLook {
    val app = LocalContext.current.applicationContext as TodosianApplication
    val settings = app.appSettingsRepository.current
    val notes = tasks.map { it.note }.distinct()
    val definitions = rememberTagDefinitions(app.fileRepository, remember(notes) { notes.map { it.toUri() } })
    return remember(definitions, settings) { TaskLook(definitions, TagDisplaySettings.decode(settings.tagDisplay), settings) }
}

/** The title without tags, then the list, then dates, people and the other tags as in a task row. */
@Composable
private fun LinkedTaskText(task: LinkedTask, look: TaskLook) {
    val display = remember(task, look) {
        TagDisplay.split(task.todo.text, look.definitions[task.note.toUri()] ?: TagDefinitions.EMPTY, look.tagDisplay)
    }
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = display.title.ifBlank { stringResource(R.string.notification_task_reminder_untitled) },
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
        )
        if (task.listName.isNotEmpty()) {
            Text(
                text = stringResource(R.string.link_cut_list, task.listName),
                style = MaterialTheme.typography.bodySmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        val details = buildMetaItems(task.todo, look.settings.enableTasksPluginSupport, look.settings.tasksPluginUseEmojisInUi, display.badges)
        if (details.isNotEmpty()) TodoMetaLine(items = details, muted = false)
    }
}

/** Asks before tasks go to another vault without their [links], which mean nothing there. */
@Composable
internal fun CutLinksDialog(links: CutLinks, onConfirm: () -> Unit, onDismiss: () -> Unit, copy: Boolean = false) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = stringResource(R.string.link_cut_title)) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(text = stringResource(R.string.link_cut_message))
                CutLinkCards(links.moved + links.left)
            }
        },
        confirmButton = {
            TextButton(onClick = onConfirm) { Text(text = stringResource(if (copy) R.string.link_cut_copy else R.string.link_cut_move)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(text = stringResource(R.string.action_cancel)) } },
    )
}
