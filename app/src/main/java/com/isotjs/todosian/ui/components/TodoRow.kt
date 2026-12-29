package com.isotjs.todosian.ui.components

import com.isotjs.todosian.utils.TaskTree
import com.isotjs.todosian.utils.RowPlace
import com.isotjs.todosian.utils.DateHint
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.alpha
import androidx.compose.foundation.clickable
import com.isotjs.todosian.utils.TagDisplaySettings
import com.isotjs.todosian.utils.TagDisplay
import com.isotjs.todosian.utils.TagDefinitions
import com.isotjs.todosian.utils.TagBadge
import androidx.compose.runtime.remember
import androidx.compose.material3.Surface
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.HorizontalDivider
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.Dp
import com.isotjs.todosian.utils.DateUrgency
import com.isotjs.todosian.utils.RelativeDay
import com.isotjs.todosian.utils.TodoDates
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import android.Manifest
import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.pm.PackageManager
import android.os.Build
import android.text.format.DateFormat
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.outlined.AddCircle
import androidx.compose.material.icons.outlined.Alarm
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Event
import androidx.compose.material.icons.outlined.FlightTakeoff
import androidx.compose.material.icons.outlined.Repeat
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material.icons.outlined.SubdirectoryArrowRight
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxState
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.isotjs.todosian.R
import com.isotjs.todosian.data.model.TasksPriority
import com.isotjs.todosian.data.model.Todo
import com.isotjs.todosian.utils.MarkdownParser
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Suppress("DEPRECATION") // dismissState this little fella causes problems with the new Material3 API, so we have to use the deprecated one for now
@Composable
fun TodoRow(
    todo: Todo,
    enableTasksPluginSupport: Boolean,
    useEmojisInUi: Boolean,
    onToggle: () -> Unit,
    onEdit: () -> Unit,
    onAddSubtask: () -> Unit,
    onRequestDelete: () -> Unit,
    onRequestMove: (() -> Unit)?,
    modifier: Modifier = Modifier,
    /** A long press shows the task in its note. */
    onShowNote: (() -> Unit)? = null,
    allowMove: Boolean = onRequestMove != null,
    showSubtaskButton: Boolean = true,
    tagDefinitions: TagDefinitions = TagDefinitions.EMPTY,
    tagDisplay: TagDisplaySettings = TagDisplaySettings(),
    shape: Shape = MaterialTheme.shapes.large,
    showDivider: Boolean = false,
    /** Where the row stands below its parent task; indents it and draws the connecting line. */
    place: RowPlace = RowPlace(),
    /** The task this one belongs to, written above the title when it is not shown right above. */
    parent: Todo? = null,
    /** How far the subtasks are, e.g. "1/3". */
    badge: String? = null,
    onBadgeClick: (() -> Unit)? = null,
    badgeClickLabel: String? = null,
    /** Dates that do not fit, see [DateHint]. */
    hint: DateHint? = null,
    /** Only there to show what a subtask belongs to. */
    dimmed: Boolean = false,
    note: RowNote? = null,
    /** When a repeating task was last done. */
    lastDone: LocalDate? = null,
    /** While tasks are being selected: whether this one is. A tap calls [onSelect] and nothing else works. */
    selected: Boolean? = null,
    onSelect: () -> Unit = {},
) {
    // Keywords appear below the title instead of #tags in the text; people as initials on the right.
    val display = remember(todo.text, tagDefinitions, tagDisplay) { TagDisplay.split(todo.text, tagDefinitions, tagDisplay) }
    val people = remember(display) { display.badges.filter { it.isPerson } }
    val otherBadges = remember(display) { display.badges.filterNot { it.isPerson } }
    val depth = place.depth.coerceAtMost(MAX_SHOWN_DEPTH)
    val indentPadding = SubtaskIndent * depth
    val lineColor = MaterialTheme.colorScheme.outlineVariant
    val dismissState = rememberSwipeToDismissBoxState(
        confirmValueChange = { value ->
            when (value) {
                SwipeToDismissBoxValue.EndToStart -> onRequestDelete()
                SwipeToDismissBoxValue.StartToEnd -> {
                    if (todo.indentLevel == 0) {
                        onRequestMove?.invoke()
                    }
                }
                else -> Unit
            }
            false
        },
    )

    SwipeToDismissBox(
        modifier = modifier,
        state = dismissState,
        enableDismissFromStartToEnd = allowMove && todo.indentLevel == 0,
        gesturesEnabled = selected == null,
        backgroundContent = {
            TodoSwipeBackground(
                dismissState = dismissState,
                shape = shape,
            )
        },
        content = {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        color = if (selected == true) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainer,
                        shape = shape,
                    )
                    .clip(shape)
                    .drawBehind { drawSubtaskLines(place, depth, lineColor) }
                    .alpha(if (dimmed) 0.6f else 1f),
            ) {
                if (showDivider && depth == 0) {
                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(start = 56.dp + indentPadding),
                    )
                }
                Row(
                    verticalAlignment = Alignment.Top,
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(
                            if (selected != null) Modifier.toggleable(value = selected, role = Role.Checkbox, onValueChange = { onSelect() }) else {
                                Modifier.combinedClickable(
                                    onLongClickLabel = stringResource(R.string.preview_show_in_note),
                                    onLongClick = onShowNote,
                                    onClick = onEdit,
                                )
                            },
                        )
                        .padding(start = 6.dp + indentPadding, end = 8.dp, top = 4.dp, bottom = 4.dp),
                ) {
                    if (selected != null) {
                        // The tap is the row's; same room as the check circle.
                        Checkbox(checked = selected, onCheckedChange = null, modifier = Modifier.size(40.dp))
                    } else RoundCheckbox(
                        checked = todo.isDone,
                        inProgress = todo.isInProgress,
                        cancelled = todo.isCancelled,
                        onToggle = onToggle,
                        accent = priorityColorFor(todo.priority),
                    )
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(start = 4.dp, top = 8.dp, bottom = 6.dp),
                    ) {
                        val targetColor = if (todo.isDone) {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        }
                        val textColor by animateColorAsState(
                            targetValue = targetColor,
                            animationSpec = tween(300),
                            label = "todo-text-color",
                        )
                        if (parent != null) {
                            val parentTitle = remember(parent.text, tagDefinitions, tagDisplay) {
                                TagDisplay.split(parent.text, tagDefinitions, tagDisplay).title
                            }
                            val description = stringResource(R.string.cd_subtask_of, parentTitle)
                            Text(
                                text = parentLabel(parentTitle, parent.isDone),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.semantics { contentDescription = description },
                            )
                        }
                        Text(
                            text = display.title,
                            style = MaterialTheme.typography.bodyLarge,
                            textDecoration = if (todo.isDone) TextDecoration.LineThrough else TextDecoration.None,
                            color = textColor,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        val metaItems = buildMetaItems(
                            todo = todo,
                            enableTasksPluginSupport = enableTasksPluginSupport,
                            useEmojisInUi = useEmojisInUi,
                            badges = otherBadges,
                        ) + listOfNotNull(
                            hint?.let { TodoMetaItem(text = dateHintLabel(it), tone = MetaTone.URGENT) },
                            lastDone?.let { TodoMetaItem(text = lastDoneLabel(it, LocalDate.now())) },
                            note?.let { TodoMetaItem(text = it.text, tone = if (it.urgent) MetaTone.URGENT else MetaTone.NORMAL) },
                            if (todo.isCancelled) TodoMetaItem(text = stringResource(R.string.task_cancelled)) else null,
                        )
                        if (metaItems.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(2.dp))
                            TodoMetaLine(items = metaItems, muted = todo.isDone)
                        }
                    }
                    if (badge != null) {
                        SubtaskBadge(
                            text = badge,
                            onClick = onBadgeClick,
                            onClickLabel = badgeClickLabel,
                            modifier = Modifier.padding(start = 8.dp, top = 6.dp),
                        )
                    }
                    if (people.isNotEmpty()) {
                        PersonAvatars(
                            people = people,
                            modifier = Modifier.padding(start = 8.dp, top = 9.dp),
                        )
                    }
                    if (showSubtaskButton && selected == null && todo.indentLevel < 2) {
                        IconButton(
                            onClick = onAddSubtask,
                            modifier = Modifier.size(40.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.SubdirectoryArrowRight,
                                contentDescription = stringResource(R.string.cd_add_subtask),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }
            }
        },
    )
}

/** "↳ Plan the party ✓": the task a subtask belongs to, ticked when that one is done. */
internal fun parentLabel(title: String, isDone: Boolean): String = if (isDone) "↳ $title ✓" else "↳ $title"

/** The text of the subtask counter of [todo]; null without subtasks to count. */
@Composable
internal fun subtaskBadge(todo: Todo, tree: TaskTree): String? {
    val progress = remember(todo, tree) { tree.progressOf(todo) }
    return when {
        todo.isDone && progress.open > 0 -> pluralStringResource(R.plurals.subtasks_open, progress.open, progress.open)
        !todo.isDone && progress.total > 0 -> stringResource(R.string.subtasks_progress, progress.done, progress.total)
        else -> null
    }
}

@Composable
private fun SubtaskBadge(text: String, onClick: (() -> Unit)?, onClickLabel: String?, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(10.dp)
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .clip(shape)
            .then(if (onClick != null) Modifier.clickable(onClickLabel = onClickLabel, role = Role.Button, onClick = onClick) else Modifier)
            // Room around the pill, so it is easy to hit.
            .padding(vertical = 4.dp)
            .background(MaterialTheme.colorScheme.secondaryContainer, shape)
            .padding(horizontal = 8.dp, vertical = 3.dp),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSecondaryContainer,
            maxLines = 1,
        )
    }
}

private const val MAX_SHOWN_DEPTH = 3
private val SubtaskIndent = 26.dp

/** Lines from a task's check circle down to the circles of its subtasks. */
private fun DrawScope.drawSubtaskLines(place: RowPlace, depth: Int, color: Color) {
    val stroke = 2.dp.toPx()
    val indent = SubtaskIndent.toPx()
    // The middle of the check circle: 6 dp row padding and half of its 40 dp, 4 dp from the top.
    val firstCenter = 26.dp.toPx()
    val centerY = 24.dp.toPx()
    val radius = 12.dp.toPx()
    fun vertical(level: Int, from: Float, to: Float) {
        val x = firstCenter + indent * level
        drawLine(color, Offset(x, from), Offset(x, to), stroke)
    }
    if (depth > 0) {
        place.lines.take(depth - 1).forEachIndexed { level, goesOn -> if (goesOn) vertical(level, 0f, size.height) }
        vertical(depth - 1, 0f, if (place.isLast) centerY else size.height)
        val x = firstCenter + indent * (depth - 1)
        drawLine(color, Offset(x, centerY), Offset(x + indent - radius, centerY), stroke)
    }
    if (place.hasRowsBelow && place.depth < MAX_SHOWN_DEPTH) vertical(depth, centerY + radius, size.height)
}

/** Shape of a row inside one rounded list surface: only the first and last row round their outer corners. */
fun groupedRowShape(index: Int, count: Int, radius: Dp = 16.dp): Shape = when {
    count <= 1 -> RoundedCornerShape(radius)
    index == 0 -> RoundedCornerShape(topStart = radius, topEnd = radius)
    index == count - 1 -> RoundedCornerShape(bottomStart = radius, bottomEnd = radius)
    else -> RectangleShape
}

/**
 * A round check circle like in most todo apps; its ring takes the priority colour. Half full for a
 * task in progress, with a line instead of the tick for one that was given up.
 */
@Composable
private fun RoundCheckbox(
    checked: Boolean,
    inProgress: Boolean,
    cancelled: Boolean,
    onToggle: () -> Unit,
    accent: Color?,
) {
    val progressLabel = stringResource(R.string.cd_task_in_progress)
    val ringColor = accent ?: MaterialTheme.colorScheme.outline
    val fillColor by animateColorAsState(
        targetValue = if (checked) MaterialTheme.colorScheme.primary else Color.Transparent,
        animationSpec = tween(200),
        label = "check-fill",
    )
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(40.dp)
            .clip(CircleShape)
            .toggleable(value = checked, role = Role.Checkbox, onValueChange = { onToggle() })
            .then(if (inProgress) Modifier.semantics { stateDescription = progressLabel } else Modifier),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(20.dp)
                .background(color = fillColor, shape = CircleShape)
                .border(
                    width = 2.dp,
                    color = if (checked) MaterialTheme.colorScheme.primary else ringColor,
                    shape = CircleShape,
                )
                .then(if (inProgress) Modifier.clip(CircleShape).drawBehind { drawRect(ringColor, topLeft = Offset(0f, size.height / 2)) } else Modifier),
        ) {
            if (checked) {
                Icon(
                    imageVector = if (cancelled) Icons.Filled.Remove else Icons.Filled.Check,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(14.dp),
                )
            }
        }
    }
}

/** A remark a view adds below a task, e.g. how long it is overdue. */
data class RowNote(val text: String, val urgent: Boolean = false)

internal enum class MetaTone { NORMAL, URGENT, SOON }

/** One small item of the line below the title, e.g. a calendar icon with "Morgen". */
internal data class TodoMetaItem(
    val text: String,
    val icon: ImageVector? = null,
    val emoji: String? = null,
    val tone: MetaTone = MetaTone.NORMAL,
    val contentDescription: String? = null,
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TodoMetaLine(items: List<TodoMetaItem>, muted: Boolean) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        items.forEach { item ->
            val color = when {
                muted -> MaterialTheme.colorScheme.onSurfaceVariant
                item.tone == MetaTone.URGENT -> MaterialTheme.colorScheme.error
                item.tone == MetaTone.SOON -> MaterialTheme.colorScheme.tertiary
                else -> MaterialTheme.colorScheme.onSurfaceVariant
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                when {
                    item.icon != null -> Icon(
                        imageVector = item.icon,
                        contentDescription = item.contentDescription,
                        tint = color,
                        modifier = Modifier.size(14.dp),
                    )
                    item.emoji != null -> Text(
                        text = item.emoji,
                        style = MaterialTheme.typography.labelMedium,
                    )
                }
                if (item.text.isNotEmpty()) {
                    Text(
                        text = item.text,
                        style = MaterialTheme.typography.labelMedium,
                        color = color,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

/** People of a task as overlapping initials; more than three show as "+n". */
@Composable
private fun PersonAvatars(people: List<TagBadge>, modifier: Modifier = Modifier) {
    val names = people.joinToString(", ") { it.label }
    val description = stringResource(R.string.cd_assigned_people, names)
    val palette = listOf(
        MaterialTheme.colorScheme.primary to MaterialTheme.colorScheme.onPrimary,
        MaterialTheme.colorScheme.tertiary to MaterialTheme.colorScheme.onTertiary,
        MaterialTheme.colorScheme.secondary to MaterialTheme.colorScheme.onSecondary,
    )
    val shown = if (people.size > 3) people.take(2) else people
    val extra = people.size - shown.size
    Row(
        horizontalArrangement = Arrangement.spacedBy((-6).dp),
        modifier = modifier.semantics(mergeDescendants = true) { contentDescription = description },
    ) {
        shown.forEach { person ->
            val (container, content) = palette[Math.floorMod(person.label.lowercase().hashCode(), palette.size)]
            AvatarCircle(text = initialsOf(person.label), container = container, content = content)
        }
        if (extra > 0) {
            AvatarCircle(
                text = "+$extra",
                container = MaterialTheme.colorScheme.surfaceContainerHighest,
                content = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

@Composable
private fun AvatarCircle(text: String, container: Color, content: Color) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(22.dp)
            .border(width = 1.5.dp, color = MaterialTheme.colorScheme.surfaceContainer, shape = CircleShape)
            .padding(1.dp)
            .background(color = container, shape = CircleShape),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = content,
            maxLines = 1,
        )
    }
}

/** "Michael" → "M", "Anna Lena" → "AL". */
internal fun initialsOf(name: String): String {
    val words = name.trim().split(Regex("""[\s_\-/]+""")).filter { it.isNotEmpty() }
    if (words.isEmpty()) return "?"
    return words.take(2).joinToString("") { word -> word.first().uppercaseChar().toString() }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TodoSwipeBackground(
    dismissState: SwipeToDismissBoxState,
    shape: Shape,
) {
    val direction = dismissState.dismissDirection
    val targetBackgroundColor = when (direction) {
        SwipeToDismissBoxValue.EndToStart -> MaterialTheme.colorScheme.errorContainer
        SwipeToDismissBoxValue.StartToEnd -> MaterialTheme.colorScheme.secondaryContainer
        else -> MaterialTheme.colorScheme.surfaceContainer
    }
    val backgroundColor by animateColorAsState(
        targetValue = targetBackgroundColor,
        animationSpec = MaterialTheme.motionScheme.defaultEffectsSpec(),
        label = "swipe-bg-color",
    )
    val icon = when (direction) {
        SwipeToDismissBoxValue.EndToStart -> Icons.Filled.Delete
        SwipeToDismissBoxValue.StartToEnd -> Icons.AutoMirrored.Outlined.ArrowForward
        else -> Icons.Filled.Delete
    }
    val targetContentColor = when (direction) {
        SwipeToDismissBoxValue.EndToStart -> MaterialTheme.colorScheme.onErrorContainer
        SwipeToDismissBoxValue.StartToEnd -> MaterialTheme.colorScheme.onSecondaryContainer
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    val contentColor by animateColorAsState(
        targetValue = targetContentColor,
        animationSpec = MaterialTheme.motionScheme.defaultEffectsSpec(),
        label = "swipe-content-color",
    )
    val alignment = when (direction) {
        SwipeToDismissBoxValue.EndToStart -> Alignment.CenterEnd
        SwipeToDismissBoxValue.StartToEnd -> Alignment.CenterStart
        else -> Alignment.CenterEnd
    }
    val isThresholdReached = dismissState.targetValue != SwipeToDismissBoxValue.Settled
    val iconScale by animateFloatAsState(
        targetValue = if (isThresholdReached) 1.25f else 0.85f,
        animationSpec = MaterialTheme.motionScheme.slowSpatialSpec(),
        label = "swipe-icon-scale",
    )
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                color = backgroundColor,
                shape = shape,
            )
            .padding(horizontal = 20.dp),
        contentAlignment = alignment,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = if (direction == SwipeToDismissBoxValue.StartToEnd) {
                stringResource(R.string.category_move_title)
            } else {
                stringResource(R.string.cd_delete)
            },
            tint = contentColor,
            modifier = Modifier.graphicsLayer {
                scaleX = iconScale
                scaleY = iconScale
            },
        )
    }
}

sealed interface TodoSheetMode {
    data object Add : TodoSheetMode
    data class Edit(val todo: Todo) : TodoSheetMode
    data object AddSubtask : TodoSheetMode
}

internal fun showDatePicker(
    context: android.content.Context,
    initial: LocalDate,
    onPicked: (String) -> Unit,
) {
    DatePickerDialog(
        context,
        { _, year, month, dayOfMonth ->
            val picked = LocalDate.of(year, month + 1, dayOfMonth)
            onPicked(picked.toString())
        },
        initial.year,
        initial.monthValue - 1,
        initial.dayOfMonth,
    ).show()
}

/** Picks a day, then its time or [noTimeLabel] for a day without one. */
internal fun showDueDatePicker(
    context: android.content.Context,
    initialDay: LocalDate,
    initialTime: LocalTime?,
    noTimeLabel: String,
    onPicked: (LocalDate, LocalTime?) -> Unit,
) {
    val startTime = initialTime ?: LocalTime.of(9, 0)
    DatePickerDialog(
        context,
        { _, year, month, dayOfMonth ->
            val day = LocalDate.of(year, month + 1, dayOfMonth)
            TimePickerDialog(
                context,
                { _, hour, minute -> onPicked(day, LocalTime.of(hour, minute)) },
                startTime.hour,
                startTime.minute,
                DateFormat.is24HourFormat(context),
            ).apply {
                setButton(android.content.DialogInterface.BUTTON_NEUTRAL, noTimeLabel) { _, _ -> onPicked(day, null) }
            }.show()
        },
        initialDay.year,
        initialDay.monthValue - 1,
        initialDay.dayOfMonth,
    ).show()
}

internal fun showDateTimePicker(
    context: android.content.Context,
    initial: LocalDateTime,
    onPicked: (LocalDateTime) -> Unit,
) {
    DatePickerDialog(
        context,
        { _, year, month, dayOfMonth ->
            TimePickerDialog(
                context,
                { _, hour, minute ->
                    onPicked(LocalDateTime.of(year, month + 1, dayOfMonth, hour, minute))
                },
                initial.hour,
                initial.minute,
                DateFormat.is24HourFormat(context),
            ).show()
        },
        initial.year,
        initial.monthValue - 1,
        initial.dayOfMonth,
    ).show()
}

@Composable
internal fun priorityColorFor(priority: TasksPriority?): Color? {
    return when (priority) {
        TasksPriority.LOWEST -> colorResource(R.color.priority_lowest)
        TasksPriority.LOW -> colorResource(R.color.priority_low)
        TasksPriority.MEDIUM -> colorResource(R.color.priority_medium)
        TasksPriority.HIGH -> colorResource(R.color.priority_high)
        TasksPriority.HIGHEST -> colorResource(R.color.priority_highest)
        TasksPriority.NONE, null -> null
    }
}

@Composable
internal fun dayLabel(date: LocalDate, today: LocalDate): String {
    val locale = LocalConfiguration.current.locales[0]
    return when (TodoDates.relativeDay(date, today)) {
        RelativeDay.TODAY -> stringResource(R.string.date_today)
        RelativeDay.TOMORROW -> stringResource(R.string.date_tomorrow)
        RelativeDay.YESTERDAY -> stringResource(R.string.date_yesterday)
        RelativeDay.OTHER -> {
            val skeleton = if (date.year == today.year) "EEEMMMd" else "MMMdyyyy"
            val pattern = remember(locale, skeleton) { DateFormat.getBestDateTimePattern(locale, skeleton) }
            date.format(DateTimeFormatter.ofPattern(pattern, locale))
        }
    }
}

private fun toneFor(date: LocalDate, today: LocalDate): MetaTone = when (TodoDates.urgency(date, today)) {
    DateUrgency.OVERDUE, DateUrgency.TODAY -> MetaTone.URGENT
    DateUrgency.SOON -> MetaTone.SOON
    DateUrgency.LATER -> MetaTone.NORMAL
}

/**
 * The compact line below a task title: due date, reminder, scheduled and start date as short
 * relative dates, recurrence as an icon, then the keywords. Priority shows on the check circle.
 */
@Composable
internal fun buildMetaItems(
    todo: Todo,
    enableTasksPluginSupport: Boolean,
    useEmojisInUi: Boolean,
    badges: List<TagBadge>,
): List<TodoMetaItem> {
    val items = ArrayList<TodoMetaItem>(6)
    val today = LocalDate.now()
    val locale = LocalConfiguration.current.locales[0]

    if (enableTasksPluginSupport) {
        val reminderAt = TodoDates.parseReminder(todo.reminder)
        val dueDay = TodoDates.parseDate(todo.dueDate)
        // A ⏰ on the due day is the due time: one item "Today, 14:00" instead of two.
        val dueTime = reminderAt?.takeIf { it.toLocalDate() == dueDay }?.toLocalTime()
            ?.format(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withLocale(locale))
        dueDay?.let { date ->
            items.add(
                TodoMetaItem(
                    text = if (dueTime != null) stringResource(R.string.date_with_time, dayLabel(date, today), dueTime) else dayLabel(date, today),
                    icon = if (useEmojisInUi) null else Icons.Outlined.Event,
                    emoji = if (useEmojisInUi) "📅" else null,
                    tone = toneFor(date, today),
                    contentDescription = stringResource(R.string.category_tasks_due_label),
                ),
            )
        } ?: todo.dueDate?.let { raw -> items.add(TodoMetaItem(text = raw, icon = Icons.Outlined.Event)) }

        reminderAt?.takeIf { dueTime == null }?.let { at ->
            val time = at.toLocalTime().format(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withLocale(locale))
            items.add(
                TodoMetaItem(
                    text = stringResource(R.string.date_with_time, dayLabel(at.toLocalDate(), today), time),
                    icon = if (useEmojisInUi) null else Icons.Outlined.Alarm,
                    emoji = if (useEmojisInUi) "⏰" else null,
                    tone = toneFor(at.toLocalDate(), today),
                    contentDescription = stringResource(R.string.category_tasks_reminder_label),
                ),
            )
        }

        TodoDates.parseDate(todo.scheduledDate)?.let { date ->
            items.add(
                TodoMetaItem(
                    text = dayLabel(date, today),
                    icon = if (useEmojisInUi) null else Icons.Outlined.Schedule,
                    emoji = if (useEmojisInUi) "⏳" else null,
                    contentDescription = stringResource(R.string.category_tasks_scheduled_label),
                ),
            )
        }

        TodoDates.parseDate(todo.startDate)?.takeIf { it.isAfter(today) }?.let { date ->
            items.add(
                TodoMetaItem(
                    text = dayLabel(date, today),
                    icon = if (useEmojisInUi) null else Icons.Outlined.FlightTakeoff,
                    emoji = if (useEmojisInUi) "🛫" else null,
                    contentDescription = stringResource(R.string.category_tasks_start_label),
                ),
            )
        }

        if (!todo.recurrence.isNullOrBlank()) {
            items.add(
                TodoMetaItem(
                    text = "",
                    icon = if (useEmojisInUi) null else Icons.Outlined.Repeat,
                    emoji = if (useEmojisInUi) "🔁" else null,
                    contentDescription = stringResource(R.string.category_tasks_chip_recurrence_label, todo.recurrence),
                ),
            )
        }
    }

    badges.forEach { badge -> items.add(TodoMetaItem(text = badge.label, emoji = badge.icon)) }
    return items
}
