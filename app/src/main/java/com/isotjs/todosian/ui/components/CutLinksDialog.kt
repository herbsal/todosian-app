package com.isotjs.todosian.ui.components

import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import com.isotjs.todosian.R
import com.isotjs.todosian.data.FileRepository
import com.isotjs.todosian.data.model.Todo
import com.isotjs.todosian.data.model.linked
import com.isotjs.todosian.data.settings.AppSettings
import com.isotjs.todosian.utils.CutLink
import com.isotjs.todosian.utils.CutLinks
import com.isotjs.todosian.utils.TaskKey
import com.isotjs.todosian.utils.TaskMarkers
import kotlin.math.abs

private const val MAX_LINES = 5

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

/** Asks what becomes of [links] before tasks go to another vault. */
@Composable
internal fun CutLinksDialog(links: CutLinks, onAnswer: (remove: Boolean) -> Unit, onDismiss: () -> Unit) {
    val cuts = links.moved + links.left
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = stringResource(R.string.link_cut_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(text = stringResource(R.string.link_cut_message))
                cuts.take(MAX_LINES).forEach { cut ->
                    Text(
                        text = stringResource(
                            R.string.link_cut_line,
                            shortLabel(cut.waiter.todo.text),
                            cut.blockers.joinToString(", ") { shortLabel(it.text) },
                        ),
                    )
                }
                if (cuts.size > MAX_LINES) Text(text = "…")
                Text(text = stringResource(R.string.link_cut_keep_note), style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = {
            Column(horizontalAlignment = Alignment.End) {
                TextButton(onClick = { onAnswer(true) }) { Text(text = stringResource(R.string.link_cut_remove)) }
                TextButton(onClick = { onAnswer(false) }) { Text(text = stringResource(R.string.link_cut_keep)) }
                TextButton(onClick = onDismiss) { Text(text = stringResource(R.string.action_cancel)) }
            }
        },
    )
}
