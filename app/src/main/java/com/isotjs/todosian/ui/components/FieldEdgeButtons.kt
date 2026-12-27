package com.isotjs.todosian.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.CallSplit
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.isotjs.todosian.R

/** How far the round buttons above a text field reach into it: not as far as its first line. */
private val EdgeOverlap = 12.dp

/** The upper edge of a text field with a label lies this much below its top. */
private val LabelSpace = 8.dp

/** Between the [title][FieldWithEdgeButtons] and the text field. */
private val TitleGap = 12.dp

/**
 * A task's text field with its round buttons (tag recognition, AI cleanup, subtasks) side by side
 * on its upper right edge. Most of them is beside the [title], so they need no height of their own
 * and take no width from the words. [hasLabel] says whether the field has a label on its edge.
 */
@Composable
internal fun FieldWithEdgeButtons(
    title: @Composable () -> Unit,
    buttons: @Composable RowScope.() -> Unit,
    modifier: Modifier = Modifier,
    hasLabel: Boolean = true,
    field: @Composable () -> Unit,
) {
    Layout(
        contents = listOf(
            title,
            field,
            { Row(horizontalArrangement = Arrangement.spacedBy(8.dp), content = buttons) },
        ),
        modifier = modifier.fillMaxWidth(),
    ) { (titles, fields, rows), constraints ->
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val row = rows.first().measure(loose)
        val end = 12.dp.roundToPx()
        val titleWidth = (constraints.maxWidth - row.width - end - 8.dp.roundToPx()).coerceAtLeast(0)
        val heading = titles.map { it.measure(loose.copy(maxWidth = titleWidth)) }
        val text = fields.map { it.measure(loose.copy(minWidth = constraints.maxWidth)) }

        // From the top of the field to where the buttons end.
        val overlap = (if (hasLabel) LabelSpace else 0.dp).roundToPx() + EdgeOverlap.roundToPx()
        val headingHeight = (heading.maxOfOrNull { it.height } ?: 0) + TitleGap.roundToPx()
        val fieldTop = maxOf(headingHeight, row.height - overlap)
        layout(constraints.maxWidth, fieldTop + (text.maxOfOrNull { it.height } ?: 0)) {
            heading.forEach { it.placeRelative(0, 0) }
            text.forEach { it.placeRelative(0, fieldTop) }
            row.placeRelative(constraints.maxWidth - row.width - end, fieldTop + overlap - row.height)
        }
    }
}

/** Opens a task's subtasks; [count] tells how many open ones there are. */
@Composable
internal fun SubtasksButton(count: Int, enabled: Boolean, onClick: () -> Unit) {
    val description = if (count == 0) stringResource(R.string.subtask_plan_open) else {
        pluralStringResource(R.plurals.subtask_plan_open_count, count, count)
    }
    BadgedBox(badge = { if (count > 0) Badge { Text(text = "$count") } }) {
        EdgeIconButton(onClick = onClick, selected = count > 0, enabled = enabled, description = description) {
            Icon(
                Icons.AutoMirrored.Filled.CallSplit,
                contentDescription = null,
                tint = LocalContentColor.current.copy(alpha = edgeIconAlpha(enabled)),
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

/** Greys out the symbol of a button that has nothing to work on yet. */
internal fun edgeIconAlpha(enabled: Boolean): Float = if (enabled) 1f else 0.38f

/** A small round button on a text field's edge; [selected] fills it (e.g. recognition on). */
@Composable
internal fun EdgeIconButton(
    onClick: () -> Unit,
    selected: Boolean,
    description: String,
    enabled: Boolean = true,
    content: @Composable () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    // Small on purpose, to fit on the field's edge; the field around it keeps taps apart.
    CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides 0.dp) {
        Surface(
            onClick = onClick,
            enabled = enabled,
            shape = CircleShape,
            color = if (selected) colors.secondaryContainer else colors.surfaceContainerLow,
            contentColor = if (selected) colors.onSecondaryContainer else colors.onSurfaceVariant,
            border = BorderStroke(1.dp, if (selected) colors.secondaryContainer else colors.outlineVariant),
            modifier = Modifier.size(38.dp).semantics { contentDescription = description },
        ) {
            Box(contentAlignment = Alignment.Center) { content() }
        }
    }
}

/** One four-pointed star, without the small stars of the usual sparkle, so a badge fits beside it. */
internal val SingleSparkleOutlined: ImageVector by lazy { singleSparkle(filled = false) }
internal val SingleSparkleFilled: ImageVector by lazy { singleSparkle(filled = true) }

private fun singleSparkle(filled: Boolean): ImageVector =
    ImageVector.Builder(
        name = if (filled) "SingleSparkleFilled" else "SingleSparkleOutlined",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).path(
        fill = if (filled) SolidColor(Color.Black) else null,
        stroke = SolidColor(Color.Black),
        strokeLineWidth = 1.8f,
        strokeLineJoin = StrokeJoin.Round,
    ) {
        moveTo(10f, 22f)
        curveToRelative(0.7f, -4f, 2.1f, -6.6f, 7f, -7.5f)
        curveToRelative(-4.9f, -0.9f, -6.3f, -3.5f, -7f, -7.7f)
        curveToRelative(-0.7f, 4.2f, -2.1f, 6.8f, -7f, 7.7f)
        curveToRelative(4.9f, 0.9f, 6.3f, 3.5f, 7f, 7.5f)
        close()
    }.build()
