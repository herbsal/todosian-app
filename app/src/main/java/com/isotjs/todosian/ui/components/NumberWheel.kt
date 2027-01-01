package com.isotjs.todosian.ui.components

import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.isotjs.todosian.R
import kotlinx.coroutines.launch

/**
 * Scroll wheel for a number in [range]; the row in the middle is the chosen one. A tap on a
 * neighbour turns the wheel to it. [firstLabel] replaces the lowest number, e.g. "∞" for no limit;
 * [label] replaces them all, for a wheel of words.
 */
@Composable
internal fun NumberWheel(
    value: Int,
    range: IntRange,
    onChange: (Int) -> Unit,
    firstLabel: String? = null,
    firstDescription: String? = firstLabel,
    width: Dp = 72.dp,
    label: @Composable (Int) -> String = { it.toString() },
) {
    val state = rememberLazyListState(initialFirstVisibleItemIndex = value.coerceIn(range) - range.first)
    val rowHeightPx = with(LocalDensity.current) { WheelRowHeight.toPx() }
    val scope = rememberCoroutineScope()
    val currentOnChange by rememberUpdatedState(onChange)

    LaunchedEffect(state, rowHeightPx) {
        snapshotFlow { state.firstVisibleItemIndex + if (state.firstVisibleItemScrollOffset > rowHeightPx / 2) 1 else 0 }
            .collect { currentOnChange(range.first + it) }
    }

    Box(contentAlignment = Alignment.Center, modifier = Modifier.width(width)) {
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
            items(count = range.last - range.first + 1) { index ->
                val number = range.first + index
                val chosen = number == value
                val special = firstLabel.takeIf { index == 0 }
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(WheelRowHeight)
                        .selectable(selected = chosen, onClick = { scope.launch { state.animateScrollToItem(index) } }),
                ) {
                    Text(
                        text = special ?: label(number),
                        maxLines = 1,
                        style = MaterialTheme.typography.titleMedium,
                        color = if (chosen) {
                            MaterialTheme.colorScheme.onSecondaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                        },
                        modifier = if (special != null && firstDescription != null) {
                            Modifier.semantics { contentDescription = firstDescription }
                        } else {
                            Modifier
                        },
                    )
                }
            }
        }
    }
}

/** A dialog that asks for one number with a [NumberWheel]; [unit] follows the wheel, e.g. "days". */
@Composable
internal fun NumberWheelDialog(
    title: String,
    text: String,
    initial: Int,
    range: IntRange,
    unit: @Composable (Int) -> String,
    onConfirm: (Int) -> Unit,
    onDismiss: () -> Unit,
    firstLabel: String? = null,
) {
    var value by rememberSaveable { mutableIntStateOf(initial.coerceIn(range)) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(text = text)
                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    NumberWheel(value = value, range = range, onChange = { value = it }, firstLabel = firstLabel)
                    Text(text = unit(value), style = MaterialTheme.typography.bodyLarge)
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    onConfirm(value)
                    onDismiss()
                },
            ) { Text(text = stringResource(R.string.action_save)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(text = stringResource(R.string.action_cancel)) }
        },
    )
}

private val WheelRowHeight = 40.dp
