package com.isotjs.todosian.ui.components

import android.content.res.Resources
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.isotjs.todosian.R
import com.isotjs.todosian.data.settings.DailyFocusMode
import com.isotjs.todosian.data.settings.DailyFocusRange
import kotlinx.coroutines.launch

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
                            OverdueLimitWheel(days = overdueDays, onChange = { overdueDays = it })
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

/**
 * Scroll wheel for the days: ∞ ([DailyFocusRange.NO_LIMIT]) first, then 1, 2, 3 …; the row in the
 * middle is the chosen one. A tap on a neighbour turns the wheel to it.
 */
@Composable
private fun OverdueLimitWheel(days: Int, onChange: (Int) -> Unit) {
    // The row index is the number of days, as NO_LIMIT is 0.
    val state = rememberLazyListState(initialFirstVisibleItemIndex = days)
    val rowHeightPx = with(LocalDensity.current) { WheelRowHeight.toPx() }
    val scope = rememberCoroutineScope()
    val currentOnChange by rememberUpdatedState(onChange)
    val noLimit = stringResource(R.string.settings_daily_focus_days_no_limit)

    LaunchedEffect(state, rowHeightPx) {
        snapshotFlow { state.firstVisibleItemIndex + if (state.firstVisibleItemScrollOffset > rowHeightPx / 2) 1 else 0 }
            .collect { currentOnChange(it) }
    }

    Box(contentAlignment = Alignment.Center, modifier = Modifier.width(72.dp)) {
        Surface(
            shape = MaterialTheme.shapes.small,
            color = MaterialTheme.colorScheme.secondaryContainer,
            modifier = Modifier
                .fillMaxWidth()
                .height(WheelRowHeight),
        ) {}
        LazyColumn(
            state = state,
            flingBehavior = rememberSnapFlingBehavior(state),
            // One free row above and below, so the first and last value reach the middle.
            contentPadding = PaddingValues(vertical = WheelRowHeight),
            modifier = Modifier
                .fillMaxWidth()
                .height(WheelRowHeight * 3),
        ) {
            items(count = DailyFocusRange.HIGHEST_OVERDUE_LIMIT + 1) { value ->
                val chosen = value == days
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(WheelRowHeight)
                        .selectable(selected = chosen, onClick = { scope.launch { state.animateScrollToItem(value) } }),
                ) {
                    Text(
                        text = if (value == DailyFocusRange.NO_LIMIT) "∞" else value.toString(),
                        style = MaterialTheme.typography.titleMedium,
                        color = if (chosen) {
                            MaterialTheme.colorScheme.onSecondaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                        },
                        modifier = if (value == DailyFocusRange.NO_LIMIT) {
                            Modifier.semantics { contentDescription = noLimit }
                        } else {
                            Modifier
                        },
                    )
                }
            }
        }
    }
}

private val WheelRowHeight = 40.dp
