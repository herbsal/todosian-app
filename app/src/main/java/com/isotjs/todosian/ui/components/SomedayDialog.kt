package com.isotjs.todosian.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.isotjs.todosian.R
import com.isotjs.todosian.utils.DecisionTasks
import com.isotjs.todosian.utils.SomedayUnit
import com.isotjs.todosian.utils.TaskDecision
import java.time.LocalDate

/**
 * Asks when [tasks] tasks put off to "someday" come back: a number of weeks or months, or never.
 * The wheels start at [defaultMonths], the time from the settings.
 */
@Composable
internal fun SomedayDialog(
    defaultMonths: Int,
    onConfirm: (TaskDecision.Someday) -> Unit,
    onDismiss: () -> Unit,
    tasks: Int = 1,
) {
    val today = remember { LocalDate.now() }
    val start = if (defaultMonths > 0) defaultMonths else DecisionTasks.DEFAULT_SOMEDAY_MONTHS
    var count by rememberSaveable { mutableIntStateOf(start.coerceIn(COUNTS)) }
    var unit by rememberSaveable { mutableStateOf(SomedayUnit.MONTHS) }
    val back = unit.after(today, count)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = pluralStringResource(R.plurals.someday_ask_title, tasks)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    NumberWheel(value = count, range = COUNTS, onChange = { count = it })
                    NumberWheel(
                        value = unit.ordinal,
                        range = SomedayUnit.entries.indices,
                        onChange = { unit = SomedayUnit.entries[it] },
                        width = 112.dp,
                        label = { index ->
                            val name = when (SomedayUnit.entries[index]) {
                                SomedayUnit.WEEKS -> R.plurals.decision_weeks_unit
                                SomedayUnit.MONTHS -> R.plurals.decision_months_unit
                            }
                            pluralStringResource(name, count)
                        },
                    )
                }
                Text(
                    text = stringResource(R.string.someday_back_on, dayLabel(back, today)),
                    style = MaterialTheme.typography.bodyMedium,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            Row(modifier = Modifier.fillMaxWidth()) {
                TextButton(onClick = { onConfirm(TaskDecision.Someday(null)) }) { Text(text = stringResource(R.string.decision_never)) }
                Spacer(modifier = Modifier.weight(1f))
                TextButton(onClick = onDismiss) { Text(text = stringResource(R.string.action_cancel)) }
                TextButton(onClick = { onConfirm(TaskDecision.Someday(back)) }) { Text(text = stringResource(R.string.action_ok)) }
            }
        },
    )
}

private val COUNTS = 1..DecisionTasks.MAX_SOMEDAY_MONTHS
