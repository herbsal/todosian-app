package com.isotjs.todosian.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.isotjs.todosian.R
import com.isotjs.todosian.data.model.Todo
import com.isotjs.todosian.utils.CompletionOptions
import com.isotjs.todosian.utils.CompletionQuestion
import com.isotjs.todosian.utils.OpenSubtasks
import com.isotjs.todosian.utils.TaskCompletion
import com.isotjs.todosian.utils.TaskTree
import java.time.LocalDate

/** Ticks tasks, and asks first when open subtasks or the next date need a decision. */
class TaskCompleter internal constructor() {
    internal class Pending(val todo: Todo, val question: CompletionQuestion, val write: (CompletionOptions) -> Unit)

    internal var pending by mutableStateOf<Pending?>(null)

    /** Runs [write] at once, or after the question was answered; not at all when it is cancelled. */
    fun toggle(todo: Todo, tree: TaskTree?, enableTasksPlugin: Boolean, write: (CompletionOptions) -> Unit) {
        val question = tree?.let { TaskCompletion.question(todo, it, enableTasksPlugin, LocalDate.now()) }
        if (question == null) write(CompletionOptions()) else pending = Pending(todo, question, write)
    }
}

/** A [TaskCompleter] whose question shows on top of the calling screen. */
@Composable
fun rememberTaskCompleter(): TaskCompleter {
    val completer = remember { TaskCompleter() }
    completer.pending?.let { pending ->
        CompleteTaskDialog(
            todo = pending.todo,
            question = pending.question,
            onAnswer = { options ->
                completer.pending = null
                pending.write(options)
            },
            onDismiss = { completer.pending = null },
        )
    }
    return completer
}

@Composable
private fun CompleteTaskDialog(
    todo: Todo,
    question: CompletionQuestion,
    onAnswer: (CompletionOptions) -> Unit,
    onDismiss: () -> Unit,
) {
    val today = LocalDate.now()
    val open = question.openSubtasks
    var fromToday by remember(question) { mutableStateOf(question.pastNext != null) }
    var overdueToday by remember(question) { mutableStateOf(true) }
    val overdue = question.overdueSubtasks(fromToday)

    fun answer(openSubtasks: OpenSubtasks) = onAnswer(
        CompletionOptions(openSubtasks, nextFromToday = fromToday, overdueSubtasksToday = overdue > 0 && overdueToday),
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (open.isEmpty()) {
                    stringResource(R.string.complete_title, shortLabel(todo.text))
                } else {
                    pluralStringResource(R.plurals.complete_open_subtasks, open.size, open.size)
                },
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.verticalScroll(rememberScrollState())) {
                if (open.isNotEmpty()) {
                    val shown = open.take(MAX_NAMES).joinToString(", ") { shortLabel(it.text) }
                    val names = if (open.size > MAX_NAMES) "$shown, …" else shown
                    Text(text = stringResource(R.string.complete_subtask_names, shortLabel(todo.text), names))
                }
                question.pastNext?.let { (byRule, better) ->
                    CheckRow(
                        text = stringResource(R.string.complete_past_next, dayLabel(byRule, today), dayLabel(better, today)),
                        checked = fromToday,
                        onChange = { fromToday = it },
                    )
                }
                if (overdue > 0) {
                    CheckRow(
                        text = pluralStringResource(R.plurals.complete_overdue_subtasks, overdue, overdue),
                        checked = overdueToday,
                        onChange = { overdueToday = it },
                    )
                }
            }
        },
        confirmButton = {
            Column(modifier = Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Button(onClick = { answer(OpenSubtasks.KEEP) }, modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = stringResource(
                            when {
                                open.isEmpty() -> R.string.complete_confirm
                                question.repeats -> R.string.complete_take_along
                                else -> R.string.complete_only_task
                            },
                        ),
                    )
                }
                if (open.isNotEmpty()) {
                    OutlinedButton(onClick = { answer(OpenSubtasks.COMPLETE) }, modifier = Modifier.fillMaxWidth()) {
                        Text(text = stringResource(R.string.complete_all, open.size + 1))
                    }
                }
                TextButton(onClick = onDismiss) { Text(text = stringResource(R.string.action_cancel)) }
            }
        },
    )
}

@Composable
private fun CheckRow(text: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(value = checked, role = Role.Checkbox, onValueChange = onChange)
            .padding(vertical = 8.dp),
    ) {
        Checkbox(checked = checked, onCheckedChange = null)
        Text(text = text, style = MaterialTheme.typography.bodyMedium)
    }
}

private const val MAX_NAMES = 4
