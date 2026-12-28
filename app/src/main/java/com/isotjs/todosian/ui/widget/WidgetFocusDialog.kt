package com.isotjs.todosian.ui.widget

import android.content.res.Resources
import androidx.annotation.PluralsRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import com.isotjs.todosian.data.settings.DailyFocusRange
import com.isotjs.todosian.ui.components.NumberWheel
import com.isotjs.todosian.ui.components.dailyFocusRangeLabel

/** The focus in words for the widget's title, e.g. "Today + 3 days overdue". */
internal fun widgetFocusLabel(resources: Resources, focus: WidgetFocus): String =
    focus.openRange?.let { dailyFocusRangeLabel(resources, it) } ?: resources.getString(R.string.widget_focus_done)

private enum class Period { OVERDUE, DONE }

/** Picks separately which open, overdue and completed tasks a daily focus widget shows. */
@Composable
internal fun WidgetFocusDialog(
    initial: WidgetFocus,
    onConfirm: (WidgetFocus) -> Unit,
    onDismiss: () -> Unit,
) {
    var today by rememberSaveable { mutableStateOf(initial.today) }
    var showOverdue by rememberSaveable { mutableStateOf(initial.overdueDays != WidgetFocus.OFF) }
    var showDone by rememberSaveable { mutableStateOf(initial.doneDays != WidgetFocus.OFF) }
    // Kept while a part is switched off, so switching it on again brings its period back.
    var overdueDays by rememberSaveable {
        mutableIntStateOf(if (showOverdue) initial.overdueDays else WidgetFocus.NO_LIMIT)
    }
    var doneDays by rememberSaveable { mutableIntStateOf(if (showDone) initial.doneDays else 0) }
    var opened by rememberSaveable { mutableStateOf<Period?>(null) }

    val chosen = WidgetFocus(
        today = today,
        overdueDays = if (showOverdue) overdueDays else WidgetFocus.OFF,
        doneDays = if (showDone) doneDays else WidgetFocus.OFF,
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = stringResource(R.string.widget_focus_title)) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                FocusPart(
                    title = stringResource(R.string.settings_daily_focus_mode_today),
                    hint = stringResource(R.string.widget_focus_today_hint),
                    checked = today,
                    onCheckedChange = { today = it },
                )
                FocusPart(
                    title = stringResource(R.string.widget_focus_overdue),
                    hint = stringResource(R.string.widget_focus_overdue_hint),
                    checked = showOverdue,
                    onCheckedChange = { showOverdue = it },
                    days = overdueDays,
                    isOpen = opened == Period.OVERDUE,
                    onOpenChange = { opened = if (it) Period.OVERDUE else null },
                ) {
                    DaysWheel(
                        days = overdueDays,
                        lowest = 1,
                        prefix = stringResource(R.string.settings_daily_focus_days_prefix),
                        unit = R.plurals.settings_daily_focus_days_unit,
                        onChange = { overdueDays = it },
                    )
                }
                FocusPart(
                    title = stringResource(R.string.widget_focus_done),
                    hint = stringResource(R.string.widget_focus_done_hint),
                    checked = showDone,
                    onCheckedChange = { showDone = it },
                    days = doneDays,
                    isOpen = opened == Period.DONE,
                    onOpenChange = { opened = if (it) Period.DONE else null },
                ) {
                    DaysWheel(
                        days = doneDays,
                        lowest = 0,
                        prefix = stringResource(R.string.widget_focus_done_prefix),
                        unit = R.plurals.widget_focus_done_unit,
                        onChange = { doneDays = it },
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = chosen.showsAnything,
                onClick = {
                    onConfirm(chosen)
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

/** One part with its checkbox; with [days] also its period, which opens [wheel] below. */
@Composable
private fun FocusPart(
    title: String,
    hint: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    days: Int? = null,
    isOpen: Boolean = false,
    onOpenChange: (Boolean) -> Unit = {},
    wheel: @Composable () -> Unit = {},
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .weight(1f)
                .toggleable(value = checked, role = Role.Checkbox, onValueChange = onCheckedChange)
                .padding(vertical = 10.dp),
        ) {
            Checkbox(checked = checked, onCheckedChange = null)
            Column {
                Text(text = title, style = MaterialTheme.typography.bodyLarge)
                Text(
                    text = hint,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (checked && days != null) {
            FilterChip(
                selected = isOpen,
                onClick = { onOpenChange(!isOpen) },
                label = { Text(text = daysLabel(LocalResources.current, days)) },
                trailingIcon = { Icon(imageVector = Icons.Filled.ArrowDropDown, contentDescription = null) },
                modifier = Modifier.padding(start = 8.dp),
            )
        }
    }
    if (checked && isOpen) wheel()
}

private fun daysLabel(resources: Resources, days: Int): String = when (days) {
    WidgetFocus.NO_LIMIT -> resources.getString(R.string.settings_daily_focus_days_no_limit)
    0 -> resources.getString(R.string.widget_focus_only_today)
    else -> resources.getQuantityString(R.plurals.widget_focus_days, days, days)
}

@Composable
private fun DaysWheel(days: Int, lowest: Int, prefix: String, @PluralsRes unit: Int, onChange: (Int) -> Unit) {
    // The row before the lowest number stands for no limit, as in the daily focus settings.
    val noLimitRow = lowest - 1
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(text = prefix, style = MaterialTheme.typography.bodyLarge)
        NumberWheel(
            value = if (days == WidgetFocus.NO_LIMIT) noLimitRow else days,
            range = noLimitRow..DailyFocusRange.HIGHEST_OVERDUE_LIMIT,
            onChange = { onChange(if (it == noLimitRow) WidgetFocus.NO_LIMIT else it) },
            firstLabel = "∞",
            firstDescription = stringResource(R.string.settings_daily_focus_days_no_limit),
        )
        Text(text = pluralStringResource(unit, days), style = MaterialTheme.typography.bodyLarge)
    }
}
