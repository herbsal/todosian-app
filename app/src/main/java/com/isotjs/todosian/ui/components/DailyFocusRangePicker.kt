package com.isotjs.todosian.ui.components

import android.content.res.Resources
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.isotjs.todosian.R
import com.isotjs.todosian.data.settings.DailyFocusMode
import com.isotjs.todosian.data.settings.DailyFocusRange

/** The range in words, e.g. "Today + 3 days overdue"; also used by the widget's title. */
internal fun dailyFocusRangeLabel(resources: Resources, range: DailyFocusRange): String = when (range.mode) {
    DailyFocusMode.TODAY -> resources.getString(R.string.settings_daily_focus_mode_today)
    DailyFocusMode.TODAY_AND_OVERDUE -> range.maxOverdueDays?.let { days ->
        resources.getQuantityString(R.plurals.settings_daily_focus_mode_today_overdue_limited, days, days)
    } ?: resources.getString(R.string.settings_daily_focus_mode_today_overdue)
    DailyFocusMode.OVERDUE -> resources.getString(R.string.settings_daily_focus_mode_overdue)
}

/** Picks what the daily focus covers; the same dialog in the settings and for a widget. */
@Composable
internal fun DailyFocusRangeDialog(
    initial: DailyFocusRange,
    onConfirm: (DailyFocusRange) -> Unit,
    onDismiss: () -> Unit,
) {
    var mode by rememberSaveable { mutableStateOf(initial.mode) }
    var overdueDays by rememberSaveable { mutableIntStateOf(initial.storedOverdueDays) }
    val resources = LocalResources.current

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = stringResource(R.string.settings_daily_focus_mode)) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                DailyFocusMode.entries.forEach { option ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .selectable(
                                selected = option == mode,
                                role = Role.RadioButton,
                                onClick = { mode = option },
                            )
                            .padding(horizontal = 8.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = option == mode, onClick = null)
                        Text(
                            text = dailyFocusRangeLabel(resources, DailyFocusRange(option, overdueDays.toLimit())),
                            style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier.padding(start = 8.dp),
                        )
                    }
                    // The limit belongs to this option only, so it appears right below it.
                    if (option == DailyFocusMode.TODAY_AND_OVERDUE && mode == option) {
                        Row(
                            modifier = Modifier.padding(start = 36.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(text = stringResource(R.string.settings_daily_focus_days_prefix), style = MaterialTheme.typography.bodyLarge)
                            NumberWheel(
                                value = overdueDays,
                                // The first row, 0, is NO_LIMIT.
                                range = DailyFocusRange.NO_LIMIT..DailyFocusRange.HIGHEST_OVERDUE_LIMIT,
                                onChange = { overdueDays = it },
                                firstLabel = "∞",
                                firstDescription = stringResource(R.string.settings_daily_focus_days_no_limit),
                            )
                            Text(
                                text = pluralStringResource(R.plurals.settings_daily_focus_days_unit, overdueDays),
                                style = MaterialTheme.typography.bodyLarge,
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    onConfirm(DailyFocusRange(mode, overdueDays.toLimit()))
                    onDismiss()
                },
            ) {
                Text(text = stringResource(R.string.action_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(text = stringResource(R.string.action_cancel))
            }
        },
    )
}

private fun Int.toLimit(): Int? = takeIf { it != DailyFocusRange.NO_LIMIT }
