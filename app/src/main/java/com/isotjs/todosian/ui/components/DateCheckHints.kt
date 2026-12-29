package com.isotjs.todosian.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.AssistChip
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.isotjs.todosian.R
import com.isotjs.todosian.data.model.Todo
import com.isotjs.todosian.utils.DateChecks
import com.isotjs.todosian.utils.DateHint
import com.isotjs.todosian.utils.MarkdownParser
import com.isotjs.todosian.utils.RelatedMoves
import com.isotjs.todosian.utils.TaskTree
import com.isotjs.todosian.utils.TodoDates
import com.isotjs.todosian.utils.toMeta
import java.time.LocalDate
import kotlin.math.abs

/** The short text of a hint in a task's row. */
@Composable
internal fun dateHintLabel(hint: DateHint): String = stringResource(
    when (hint) {
        DateHint.AFTER_PARENT -> R.string.date_hint_after_parent
        DateHint.AFTER_NEXT_PARENT -> R.string.date_hint_after_next_parent
        DateHint.MISSED_REPETITION -> R.string.date_hint_missed
        DateHint.START_AFTER_DUE -> R.string.date_hint_start
        DateHint.REMINDER_AFTER_DUE -> R.string.date_hint_reminder
    },
)

/**
 * Dates in the edit sheet that do not fit, each with a tap that puts it right. Changes to this task
 * apply to the sheet at once; those to its task or subtasks are chosen here and written on saving.
 */
@Composable
fun DateCheckHints(
    meta: MarkdownParser.TasksMeta,
    onMetaChange: (MarkdownParser.TasksMeta) -> Unit,
    /** The task being edited as it is in the note; null for a new subtask. */
    todo: Todo?,
    tree: TaskTree?,
    parent: Todo?,
    moves: RelatedMoves,
    onMovesChange: (RelatedMoves) -> Unit,
    modifier: Modifier = Modifier,
) {
    val today = LocalDate.now()
    val hints = DateChecks.hints(meta, parent, today)
    val days = todo?.let { DateChecks.daysMoved(it.toMeta(), meta) } ?: 0L
    val movable = if (days != 0L && todo != null && tree != null) DateChecks.movableSubtasks(todo, tree) else emptyList()
    if (hints.isEmpty() && movable.isEmpty()) return

    Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = modifier.fillMaxWidth().padding(top = 8.dp)) {
        if (movable.isNotEmpty()) {
            val dayCount = abs(days).toInt()
            HintCard(
                text = pluralStringResource(
                    if (days > 0) R.plurals.date_hint_moved_later else R.plurals.date_hint_moved_earlier,
                    dayCount,
                    dayCount,
                ),
            ) {
                ChoiceChip(
                    label = pluralStringResource(R.plurals.date_hint_shift_subtasks, movable.size, movable.size),
                    selected = moves.shiftSubtasks,
                    onClick = { onMovesChange(moves.copy(shiftSubtasks = !moves.shiftSubtasks)) },
                )
            }
        }
        hints.forEach { hint ->
            HintCard(text = dateHintLabel(hint).replaceFirstChar { it.uppercase() }) {
                when (hint) {
                    DateHint.AFTER_PARENT -> DateChecks.dayOf(meta)?.let { day ->
                        ChoiceChip(
                            label = stringResource(R.string.date_hint_move_parent, dayLabel(day, today)),
                            selected = moves.moveParent,
                            onClick = { onMovesChange(moves.copy(moveParent = !moves.moveParent)) },
                        )
                    }
                    DateHint.AFTER_NEXT_PARENT -> parent?.let { DateChecks.dayOf(it.toMeta()) }?.let { day ->
                        FixChip(stringResource(R.string.date_hint_move_to, dayLabel(day, today))) { onMetaChange(DateChecks.movedTo(meta, day)) }
                    }
                    DateHint.MISSED_REPETITION -> DateChecks.missedTo(meta, today)?.let { target ->
                        val day = DateChecks.dayOf(target) ?: today
                        FixChip(stringResource(R.string.date_hint_move_to, dayLabel(day, today))) { onMetaChange(target) }
                    }
                    DateHint.START_AFTER_DUE -> FixChip(stringResource(R.string.date_hint_start_fix)) {
                        onMetaChange(meta.copy(startDate = meta.dueDate))
                    }
                    DateHint.REMINDER_AFTER_DUE -> FixChip(stringResource(R.string.date_hint_reminder_fix)) {
                        val due = TodoDates.parseDate(meta.dueDate)
                        val time = TodoDates.parseReminder(meta.reminder)?.toLocalTime()
                        if (due != null && time != null) {
                            onMetaChange(meta.copy(reminder = MarkdownParser.formatReminder(due.atTime(time))))
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun HintCard(text: String, action: @Composable () -> Unit) {
    Surface(
        color = MaterialTheme.colorScheme.tertiaryContainer,
        contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(start = 12.dp, end = 12.dp, top = 10.dp, bottom = 4.dp)) {
            Text(text = text, style = MaterialTheme.typography.bodyMedium)
            action()
        }
    }
}

@Composable
internal fun FixChip(label: String, onClick: () -> Unit) {
    AssistChip(onClick = onClick, label = { Text(text = label) })
}

@Composable
private fun ChoiceChip(label: String, selected: Boolean, onClick: () -> Unit) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(text = label) },
        leadingIcon = if (selected) {
            { Icon(imageVector = Icons.Filled.Check, contentDescription = null) }
        } else {
            null
        },
    )
}
