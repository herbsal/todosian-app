package com.isotjs.todosian.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.EventRepeat
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.isotjs.todosian.R
import com.isotjs.todosian.data.model.Todo
import com.isotjs.todosian.utils.SkipRepetition
import com.isotjs.todosian.utils.TaskAction
import com.isotjs.todosian.utils.TaskTree
import java.time.LocalDate

/** Gives tasks up, and asks first when open subtasks or a repetition go with them. */
class TaskCanceller internal constructor() {
    internal class Pending(val todo: Todo, val openSubtasks: List<Todo>, val skipTo: LocalDate?, val write: (TaskAction) -> Unit)

    internal var pending by mutableStateOf<Pending?>(null)

    /** Runs [write] at once, or after the question was answered; not at all when it is dismissed. */
    fun cancel(todo: Todo, tree: TaskTree?, enableTasksPlugin: Boolean, write: (TaskAction) -> Unit) {
        val open = tree?.openSubtasksOf(todo).orEmpty()
        val repeats = enableTasksPlugin && !todo.recurrence.isNullOrBlank()
        if (open.isEmpty() && !repeats) {
            write(TaskAction.Cancel(withSubtasks = false))
        } else {
            pending = Pending(todo, open, if (repeats) SkipRepetition.target(todo, LocalDate.now()) else null, write)
        }
    }
}

/** A [TaskCanceller] whose question shows on top of the calling screen. */
@Composable
fun rememberTaskCanceller(): TaskCanceller {
    val canceller = remember { TaskCanceller() }
    canceller.pending?.let { pending ->
        CancelTaskDialog(
            pending = pending,
            onAnswer = { action ->
                canceller.pending = null
                pending.write(action)
            },
            onDismiss = { canceller.pending = null },
        )
    }
    return canceller
}

@Composable
private fun CancelTaskDialog(pending: TaskCanceller.Pending, onAnswer: (TaskAction) -> Unit, onDismiss: () -> Unit) {
    val open = pending.openSubtasks
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = stringResource(R.string.cancel_task_title, shortLabel(pending.todo.text))) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.verticalScroll(rememberScrollState())) {
                if (!pending.todo.recurrence.isNullOrBlank()) Text(text = stringResource(R.string.cancel_task_repeats))
                if (open.isNotEmpty()) {
                    Text(
                        text = pluralStringResource(R.plurals.complete_open_subtasks, open.size, open.size) +
                            ": " + open.take(MAX_NAMES).joinToString(", ") { shortLabel(it.text) } + if (open.size > MAX_NAMES) ", …" else "",
                    )
                }
            }
        },
        confirmButton = {
            Column(modifier = Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                pending.skipTo?.let { day ->
                    Button(onClick = { onAnswer(TaskAction.Skip) }, modifier = Modifier.fillMaxWidth()) {
                        Text(text = stringResource(R.string.cancel_task_skip_instead, dayLabel(day, LocalDate.now())))
                    }
                }
                if (open.isNotEmpty()) {
                    OutlinedButton(onClick = { onAnswer(TaskAction.Cancel(withSubtasks = true)) }, modifier = Modifier.fillMaxWidth()) {
                        Text(text = stringResource(R.string.cancel_task_all, open.size + 1))
                    }
                }
                OutlinedButton(onClick = { onAnswer(TaskAction.Cancel(withSubtasks = false)) }, modifier = Modifier.fillMaxWidth()) {
                    Text(text = stringResource(if (open.isEmpty()) R.string.cancel_task_confirm else R.string.cancel_task_only))
                }
                TextButton(onClick = onDismiss) { Text(text = stringResource(R.string.action_cancel)) }
            }
        },
    )
}

/**
 * Below the fields of an open task: leave out this time of a repeating one, or give it up. Off while
 * [enabled] is false, e.g. over an unsaved draft: both write the task as it is in the note.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TaskEndActions(
    todo: Todo,
    tree: TaskTree?,
    enableTasksPlugin: Boolean,
    enabled: Boolean,
    onAction: (TaskAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (todo.isDone) return
    val canceller = rememberTaskCanceller()
    val today = LocalDate.now()
    val skipTo = remember(todo, enableTasksPlugin, today) { if (enableTasksPlugin) SkipRepetition.target(todo, today) else null }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = modifier.fillMaxWidth()) {
        if (skipTo != null) {
            ActionButton(Icons.Outlined.EventRepeat, stringResource(R.string.skip_repetition_to, dayLabel(skipTo, today)), enabled) {
                onAction(TaskAction.Skip)
            }
        }
        ActionButton(Icons.Outlined.Block, stringResource(R.string.cancel_task), enabled) {
            canceller.cancel(todo, tree, enableTasksPlugin, onAction)
        }
    }
}

@Composable
private fun ActionButton(icon: ImageVector, label: String, enabled: Boolean, onClick: () -> Unit) {
    TextButton(onClick = onClick, enabled = enabled) {
        Icon(imageVector = icon, contentDescription = null, modifier = Modifier.size(18.dp))
        Text(text = label, modifier = Modifier.padding(start = 8.dp))
    }
}

private const val MAX_NAMES = 4
