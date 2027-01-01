package com.isotjs.todosian.ui.postpone

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.CallSplit
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.HourglassEmpty
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.EventRepeat
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.isotjs.todosian.R
import com.isotjs.todosian.data.model.Todo
import com.isotjs.todosian.data.settings.AppSettings
import com.isotjs.todosian.ui.components.SomedayDialog
import com.isotjs.todosian.ui.components.dayLabel
import com.isotjs.todosian.ui.components.showDatePicker
import com.isotjs.todosian.utils.DailyQuestion
import com.isotjs.todosian.utils.QuestionAnswer
import com.isotjs.todosian.utils.SkipRepetition
import com.isotjs.todosian.utils.TaskAction
import com.isotjs.todosian.utils.TaskDecision
import com.isotjs.todosian.utils.TodoDates
import java.time.LocalDate

private enum class PostponeStep { REASONS, WAITING, NOT_NOW }

/** The reasons for putting off [todo] again, each with a step that helps. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PostponeSheet(
    title: String,
    count: Int,
    todo: Todo,
    settings: AppSettings,
    onSplit: () -> Unit,
    onStartTimer: () -> Unit,
    onDecide: (TaskDecision) -> Unit,
    onCancelTask: () -> Unit,
    /** Moved, and that is it. */
    onKeep: () -> Unit,
    onDismiss: () -> Unit,
) {
    var step by rememberSaveable { mutableStateOf(PostponeStep.REASONS) }
    var askSomeday by rememberSaveable { mutableStateOf(false) }
    val today = remember { LocalDate.now() }
    val context = LocalContext.current
    val pickDate = {
        showDatePicker(context, today.plusDays(1)) { picked ->
            TodoDates.parseDate(picked)?.let { onDecide(TaskDecision.MoveTo(it)) }
        }
    }
    if (askSomeday) {
        SomedayDialog(
            defaultMonths = settings.somedayMonths,
            onConfirm = {
                askSomeday = false
                onDecide(it)
            },
            onDismiss = { askSomeday = false },
        )
    }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        BackHandler(enabled = step != PostponeStep.REASONS) { step = PostponeStep.REASONS }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(bottom = 16.dp),
        ) {
            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                Text(
                    text = stringResource(
                        when (step) {
                            PostponeStep.REASONS -> R.string.postpone_title
                            PostponeStep.WAITING -> R.string.postpone_waiting_title
                            PostponeStep.NOT_NOW -> R.string.postpone_not_now_title
                        },
                    ),
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.semantics { heading() },
                )
                Text(text = title, style = MaterialTheme.typography.bodyLarge)
                if (step == PostponeStep.REASONS && count > 0) {
                    Text(
                        text = pluralStringResource(R.plurals.postpone_count, count, count),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            when (step) {
                PostponeStep.REASONS -> {
                    Choice(Icons.AutoMirrored.Filled.CallSplit, stringResource(R.string.postpone_too_big), stringResource(R.string.postpone_too_big_detail), onSplit)
                    Choice(
                        Icons.Filled.Timer,
                        stringResource(R.string.postpone_no_drive),
                        pluralStringResource(R.plurals.postpone_no_drive_detail, settings.focusTimerMinutes, settings.focusTimerMinutes),
                        onStartTimer,
                    )
                    Choice(Icons.Filled.HourglassEmpty, stringResource(R.string.postpone_waiting), stringResource(R.string.postpone_waiting_detail)) {
                        step = PostponeStep.WAITING
                    }
                    Choice(Icons.Filled.Event, stringResource(R.string.postpone_not_now), stringResource(R.string.postpone_not_now_detail)) {
                        step = PostponeStep.NOT_NOW
                    }
                    Choice(Icons.Outlined.Block, stringResource(R.string.postpone_not_needed), stringResource(R.string.postpone_not_needed_detail), onCancelTask)
                    Choice(Icons.AutoMirrored.Filled.ArrowForward, stringResource(R.string.postpone_just_move), stringResource(R.string.postpone_just_move_detail), onKeep)
                }
                PostponeStep.WAITING -> {
                    val soon = today.plusDays(WAIT_DAYS)
                    val week = today.plusWeeks(1)
                    Choice(Icons.Filled.Event, stringResource(R.string.postpone_in_three_days), dayLabel(soon, today)) { onDecide(TaskDecision.MoveTo(soon)) }
                    Choice(Icons.Filled.DateRange, stringResource(R.string.postpone_in_a_week), dayLabel(week, today)) { onDecide(TaskDecision.MoveTo(week)) }
                    Choice(Icons.Filled.Event, stringResource(R.string.decision_pick_date), onClick = pickDate)
                }
                PostponeStep.NOT_NOW -> {
                    val nextWeek = DailyQuestion.decisionFor(QuestionAnswer.NEXT_WEEK, today, settings.somedayMonths)
                    Choice(
                        Icons.Filled.DateRange,
                        stringResource(R.string.select_next_week),
                        (nextWeek as? TaskDecision.MoveTo)?.let { dayLabel(it.day, today) },
                    ) { onDecide(nextWeek) }
                    Choice(Icons.Filled.Event, stringResource(R.string.decision_pick_date), onClick = pickDate)
                    // Someday would end the repetition of a repeating task.
                    if (todo.recurrence.isNullOrBlank()) {
                        Choice(Icons.Filled.Bedtime, stringResource(R.string.decision_someday)) { askSomeday = true }
                    } else {
                        remember(todo) { SkipRepetition.target(todo, today) }?.let { day ->
                            Choice(Icons.Outlined.EventRepeat, stringResource(R.string.skip_repetition), dayLabel(day, today)) {
                                onDecide(TaskDecision.Act(TaskAction.Skip))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Choice(icon: ImageVector, label: String, detail: String? = null, onClick: () -> Unit) {
    ListItem(
        headlineContent = { Text(text = label) },
        supportingContent = detail?.let { { Text(text = it) } },
        leadingContent = { Icon(imageVector = icon, contentDescription = null) },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        modifier = Modifier.clickable(role = Role.Button, onClick = onClick),
    )
}

private const val WAIT_DAYS = 3L
