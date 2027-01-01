package com.isotjs.todosian.ui.components

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AddCircle
import androidx.compose.material.icons.outlined.Alarm
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Event
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.FlightTakeoff
import androidx.compose.material.icons.outlined.HourglassEmpty
import androidx.compose.material.icons.outlined.Repeat
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.isotjs.todosian.R
import com.isotjs.todosian.data.model.TasksPriority
import com.isotjs.todosian.data.model.Todo
import com.isotjs.todosian.data.settings.AppSettings
import com.isotjs.todosian.utils.MarkdownParser
import com.isotjs.todosian.utils.TagDefinitions
import com.isotjs.todosian.utils.TagDisplay
import com.isotjs.todosian.utils.TagDisplaySettings
import com.isotjs.todosian.utils.TagGroup
import com.isotjs.todosian.utils.TagHit
import com.isotjs.todosian.utils.TagTerm
import com.isotjs.todosian.utils.TagText
import com.isotjs.todosian.utils.TodoDates
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** One field of a task: its place among the tiles, its value and how it is changed. */
private class FieldTile(
    val key: String,
    val label: String,
    /** What is set; null while the field is empty. */
    val value: String?,
    val symbol: @Composable () -> Unit,
    /** Opens a dialog right away instead of the choices below the tile. */
    val pick: (() -> Unit)? = null,
    val choices: @Composable (close: () -> Unit) -> Unit = {},
)

/**
 * The fields of a task as tiles, the same for a new task, an edited one and a subtask: each has a
 * fixed place, is filled once it is set and then shows its value. A tap opens the choices right
 * below its row, or the dialog when there is nothing to choose from yet.
 *
 * The groups of the tag note are tiles of their own, in the note's order. A group switched off for
 * this device is left out unless one of its tags is set. Tags [recognized] in the words count as
 * set; taking one off or choosing another one of its group calls [onOverride].
 */
@Composable
internal fun TaskFieldTiles(
    settings: AppSettings,
    definitions: TagDefinitions,
    text: String,
    onTextChange: (String) -> Unit,
    meta: MarkdownParser.TasksMeta,
    onMetaChange: (MarkdownParser.TasksMeta) -> Unit,
    modifier: Modifier = Modifier,
    recognized: List<TagHit> = emptyList(),
    onOverride: (TagHit) -> Unit = {},
    /** The task as it is in its note; null for a new one. */
    todo: Todo? = null,
    /** Where the task is, to choose what it waits for; null hides that. */
    place: TaskPlaceInVault? = null,
    /** A new task gets its created date by itself, so it is not shown. */
    isNew: Boolean = false,
) {
    val tiles = mutableListOf<FieldTile>()
    val dates = if (settings.enableTasksPluginSupport) dateTiles(meta, onMetaChange, settings.tasksPluginUseEmojisInUi) else null
    dates?.let { tiles += it.first }
    tiles += tagTiles(settings, definitions, text, onTextChange, recognized, onOverride)
    if (dates != null) {
        tiles += priorityTile(meta, onMetaChange, settings.tasksPluginUseEmojisInUi)
        tiles += dates.planned
        if (place != null && todo?.isDone != true) tiles += waitTile(place, todo, meta, onMetaChange, settings)
        tiles += if (isNew) dates.recorded.filter { it.key != CREATED_KEY } else dates.recorded
    }
    if (tiles.isNotEmpty()) TileGrid(tiles, modifier)
}

@Composable
private fun TileGrid(tiles: List<FieldTile>, modifier: Modifier) {
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val fontScale = LocalDensity.current.fontScale
    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val width = maxWidth / fontScale
        val columns = if (width < TWO_COLUMNS_BELOW) 2 else if (width < FOUR_COLUMNS_FROM) 3 else 4
        Column(verticalArrangement = Arrangement.spacedBy(TileGap)) {
            tiles.chunked(columns).forEach { row ->
                Column {
                    Row(horizontalArrangement = Arrangement.spacedBy(TileGap), modifier = Modifier.height(IntrinsicSize.Min)) {
                        row.forEach { tile ->
                            Tile(
                                tile = tile,
                                isOpen = open == tile.key,
                                onClick = {
                                    // The keyboard would cover the choices.
                                    focusManager.clearFocus()
                                    keyboard?.hide()
                                    val pick = tile.pick
                                    if (pick == null) {
                                        open = if (open == tile.key) null else tile.key
                                    } else {
                                        open = null
                                        pick()
                                    }
                                },
                                modifier = Modifier.weight(1f).fillMaxHeight(),
                            )
                        }
                        repeat(columns - row.size) { Spacer(modifier = Modifier.weight(1f)) }
                    }
                    TileChoices(tile = row.firstOrNull { it.key == open && it.pick == null }, row = row, onClose = { open = null })
                }
            }
        }
    }
}

/** The choices of the open [tile] of a [row]; they stay while they close. */
@Composable
private fun TileChoices(tile: FieldTile?, row: List<FieldTile>, onClose: () -> Unit) {
    var last by remember { mutableStateOf<String?>(null) }
    if (tile != null && last != tile.key) last = tile.key
    val shown = row.firstOrNull { it.key == last }
    val intoView = remember { BringIntoViewRequester() }
    AnimatedVisibility(
        visible = tile != null,
        enter = expandVertically() + fadeIn(),
        exit = shrinkVertically() + fadeOut(),
    ) {
        val settled = transition.currentState == EnterExitState.Visible
        LaunchedEffect(settled, shown?.key) { if (settled) intoView.bringIntoView() }
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainerHighest,
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier.fillMaxWidth().padding(top = 4.dp).bringIntoViewRequester(intoView),
        ) {
            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)) { shown?.choices?.invoke(onClose) }
        }
    }
}

@Composable
private fun Tile(tile: FieldTile, isOpen: Boolean, onClick: () -> Unit, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    val isSet = tile.value != null
    Surface(
        onClick = onClick,
        shape = MaterialTheme.shapes.medium,
        color = if (isSet) colors.secondaryContainer else colors.surfaceContainerHigh,
        contentColor = if (isSet) colors.onSecondaryContainer else colors.onSurfaceVariant,
        border = if (isOpen) BorderStroke(2.dp, colors.primary) else null,
        modifier = modifier,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.heightIn(min = 56.dp).padding(horizontal = 8.dp, vertical = 6.dp),
        ) {
            tile.symbol()
            Column(modifier = Modifier.weight(1f)) {
                Text(text = tile.label, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (tile.value != null) {
                    Text(text = tile.value, style = MaterialTheme.typography.labelLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

/** The tiles for dates: [first] what is used most, [planned] the others, [recorded] what the app writes itself. */
private class DateTiles(val first: List<FieldTile>, val planned: List<FieldTile>, val recorded: List<FieldTile>)

@Composable
private fun dateTiles(
    meta: MarkdownParser.TasksMeta,
    onMetaChange: (MarkdownParser.TasksMeta) -> Unit,
    useEmojis: Boolean,
): DateTiles {
    val context = LocalContext.current
    val locale = LocalConfiguration.current.locales[0]
    val today = LocalDate.now()
    val timeFormat = remember(locale) { DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withLocale(locale) }
    var showRecurrence by remember { mutableStateOf(false) }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    val noTime = stringResource(R.string.category_tasks_due_no_time)

    fun askNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    val dueDay = TodoDates.parseDate(meta.dueDate)
    val reminderAt = TodoDates.parseReminder(meta.reminder)
    // A ⏰ on the due day is the due time; a ⏰ on another day is a reminder of its own.
    val dueTime = reminderAt?.takeIf { dueDay != null && it.toLocalDate() == dueDay }?.toLocalTime()

    fun setDue(day: LocalDate, time: LocalTime?) {
        val reminder = when {
            time != null -> MarkdownParser.formatReminder(day.atTime(time))
            dueTime != null -> null
            else -> meta.reminder
        }
        onMetaChange(meta.copy(dueDate = day.toString(), reminder = reminder))
        if (time != null) askNotificationPermission()
    }

    fun clearDue() {
        onMetaChange(meta.copy(dueDate = null, reminder = if (dueTime != null) null else meta.reminder))
    }

    fun pickDue() {
        showDueDatePicker(context, initialDay = dueDay ?: today, initialTime = dueTime, noTimeLabel = noTime, onPicked = ::setDue)
    }

    fun pickReminder() {
        val initial = reminderAt ?: LocalDateTime.now().plusHours(1).withMinute(0).withSecond(0).withNano(0)
        showDateTimePicker(context = context, initial = initial) { picked ->
            onMetaChange(meta.copy(reminder = MarkdownParser.formatReminder(picked)))
            askNotificationPermission()
        }
    }

    if (showRecurrence) {
        RecurrencePickerDialog(
            initial = meta.recurrence,
            start = dueDay ?: TodoDates.parseDate(meta.scheduledDate) ?: TodoDates.parseDate(meta.startDate) ?: today,
            dueDate = meta.dueDate,
            scheduledDate = meta.scheduledDate,
            startDate = meta.startDate,
            onDismiss = { showRecurrence = false },
            onApply = { rule ->
                showRecurrence = false
                onMetaChange(meta.copy(recurrence = rule))
            },
        )
    }

    val dueText = dueDay?.let { dayLabel(it, today) }
    val dueTile = FieldTile(
        key = "due",
        label = stringResource(R.string.category_tasks_due_label),
        value = if (dueText != null && dueTime != null) stringResource(R.string.date_with_time, dueText, dueTime.format(timeFormat)) else dueText,
        symbol = { MetaSymbol("📅", Icons.Outlined.Event, useEmojis) },
    ) { close ->
        ChoiceRow {
            val days = listOf(R.string.date_today to today, R.string.date_tomorrow to today.plusDays(1))
            days.forEach { (label, day) ->
                Choice(text = stringResource(label), selected = dueDay == day) {
                    // The time of day stays when only the day changes.
                    if (dueDay == day) clearDue() else setDue(day, dueTime)
                    close()
                }
            }
            AddMetaChip(label = stringResource(R.string.decision_pick_date)) {
                close()
                pickDue()
            }
            if (dueDay != null) {
                AddMetaChip(label = stringResource(R.string.action_clear)) {
                    clearDue()
                    close()
                }
            }
        }
    }

    // There is only one ⏰ per task: with a due time it is that time.
    val reminderText = when {
        dueTime != null -> dueTime.format(timeFormat)
        reminderAt != null -> stringResource(R.string.date_with_time, dayLabel(reminderAt.toLocalDate(), today), reminderAt.toLocalTime().format(timeFormat))
        else -> null
    }
    val reminderTile = pickedTile(
        key = "reminder",
        label = stringResource(R.string.category_tasks_reminder_label),
        value = reminderText,
        symbol = { MetaSymbol("⏰", Icons.Outlined.Alarm, useEmojis) },
        onPick = { if (dueTime != null) pickDue() else pickReminder() },
        onClear = { onMetaChange(meta.copy(reminder = null)) },
    )
    val recurrenceTile = pickedTile(
        key = "recurrence",
        label = stringResource(R.string.category_tasks_recurrence_label),
        value = meta.recurrence?.let { recurrenceSummary(it) },
        symbol = { MetaSymbol("🔁", Icons.Outlined.Repeat, useEmojis) },
        onPick = { showRecurrence = true },
        onClear = { onMetaChange(meta.copy(recurrence = null)) },
    )

    @Composable
    fun dateTile(key: String, label: Int, emoji: String, icon: ImageVector, value: String?, set: (String?) -> MarkdownParser.TasksMeta): FieldTile =
        pickedTile(
            key = key,
            label = stringResource(label),
            value = value?.let { raw -> TodoDates.parseDate(raw)?.let { dayLabel(it, today) } ?: raw },
            symbol = { MetaSymbol(emoji, icon, useEmojis) },
            onPick = {
                showDatePicker(context = context, initial = TodoDates.parseDate(value) ?: today) { onMetaChange(set(it)) }
            },
            onClear = { onMetaChange(set(null)) },
        )

    val planned = listOf(
        dateTile("start", R.string.category_tasks_start_label, "🛫", Icons.Outlined.FlightTakeoff, meta.startDate) { meta.copy(startDate = it) },
        dateTile("scheduled", R.string.category_tasks_scheduled_label, "⏳", Icons.Outlined.Schedule, meta.scheduledDate) {
            meta.copy(scheduledDate = it)
        },
    )
    val recorded = listOf(
        dateTile(CREATED_KEY, R.string.category_tasks_created_label, "➕", Icons.Outlined.AddCircle, meta.createdDate) { meta.copy(createdDate = it) },
        dateTile("done", R.string.category_tasks_done_label, "✅", Icons.Outlined.CheckCircle, meta.completionDate) { meta.copy(completionDate = it) },
        dateTile("cancelled", R.string.category_tasks_cancelled_label, "❌", Icons.Outlined.Block, meta.cancelledDate) { meta.copy(cancelledDate = it) },
    ).filter { it.value != null }
    return DateTiles(listOf(dueTile, reminderTile, recurrenceTile), planned, recorded)
}

/** A field set in a dialog of its own: that opens right away, and once it is set the tile offers to change or remove it. */
private fun pickedTile(
    key: String,
    label: String,
    value: String?,
    symbol: @Composable () -> Unit,
    onPick: () -> Unit,
    onClear: () -> Unit,
) = FieldTile(key, label, value, symbol, pick = onPick.takeIf { value == null }) { close ->
    ChoiceRow {
        AddMetaChip(label = stringResource(R.string.tile_change)) {
            close()
            onPick()
        }
        AddMetaChip(label = stringResource(R.string.action_clear)) {
            onClear()
            close()
        }
    }
}

@Composable
private fun priorityTile(
    meta: MarkdownParser.TasksMeta,
    onMetaChange: (MarkdownParser.TasksMeta) -> Unit,
    useEmojis: Boolean,
): FieldTile {
    // The emoji strings carry the Obsidian Tasks symbol ("⏫ Hoch"); the others get a colored flag.
    fun labelOf(priority: TasksPriority): Int = when (priority) {
        TasksPriority.HIGHEST -> if (useEmojis) R.string.category_tasks_priority_highest else R.string.category_tasks_priority_highest_label
        TasksPriority.HIGH -> if (useEmojis) R.string.category_tasks_priority_high else R.string.category_tasks_priority_high_label
        TasksPriority.MEDIUM -> if (useEmojis) R.string.category_tasks_priority_medium else R.string.category_tasks_priority_medium_label
        TasksPriority.LOW -> if (useEmojis) R.string.category_tasks_priority_low else R.string.category_tasks_priority_low_label
        TasksPriority.LOWEST -> if (useEmojis) R.string.category_tasks_priority_lowest else R.string.category_tasks_priority_lowest_label
        TasksPriority.NONE -> R.string.category_tasks_priority_none
    }
    val order = listOf(TasksPriority.HIGHEST, TasksPriority.HIGH, TasksPriority.MEDIUM, TasksPriority.LOW, TasksPriority.LOWEST)
    return FieldTile(
        key = "priority",
        label = stringResource(R.string.category_tasks_priority),
        value = meta.priority?.takeIf { it != TasksPriority.NONE }?.let { stringResource(labelOf(it)) },
        symbol = { MetaSymbol("🚩", Icons.Outlined.Flag, useEmojis) },
    ) { close ->
        ChoiceRow {
            order.forEach { priority ->
                Choice(
                    text = stringResource(labelOf(priority)),
                    selected = meta.priority == priority,
                    icon = if (useEmojis) null else {
                        { Icon(Icons.Outlined.Flag, contentDescription = null, tint = priorityColorFor(priority) ?: MaterialTheme.colorScheme.onSurface) }
                    },
                ) {
                    onMetaChange(meta.copy(priority = priority.takeIf { it != meta.priority }))
                    close()
                }
            }
        }
    }
}

@Composable
private fun waitTile(
    place: TaskPlaceInVault,
    todo: Todo?,
    meta: MarkdownParser.TasksMeta,
    onMetaChange: (MarkdownParser.TasksMeta) -> Unit,
    settings: AppSettings,
): FieldTile {
    val count = meta.dependsOn.orEmpty().size
    return FieldTile(
        key = "waits",
        label = stringResource(R.string.link_add),
        value = if (count == 0) null else pluralStringResource(R.plurals.tile_waits_for, count, count),
        symbol = { MetaSymbol("⛔", Icons.Outlined.HourglassEmpty, settings.tasksPluginUseEmojisInUi) },
    ) { WaitForEditor(place = place, todo = todo, meta = meta, onMetaChange = onMetaChange, settings = settings, chooseAtOnce = count == 0) }
}

@Composable
private fun tagTiles(
    settings: AppSettings,
    definitions: TagDefinitions,
    text: String,
    onTextChange: (String) -> Unit,
    recognized: List<TagHit>,
    onOverride: (TagHit) -> Unit,
): List<FieldTile> {
    val display = remember(settings.tagDisplay) { TagDisplaySettings.decode(settings.tagDisplay) }
    val withoutGroup = stringResource(R.string.tile_tags)

    fun isSet(term: TagTerm) = recognized.any { it.term == term } || TagText.hasTerm(text, term)

    fun toggle(group: TagGroup, term: TagTerm) {
        val hit = recognized.firstOrNull { it.term == term }
        if (hit != null) {
            onOverride(hit)
        } else {
            if (group.exclusive) recognized.filter { it.group == group }.forEach(onOverride)
            onTextChange(TagText.toggle(text, group, term))
        }
    }

    return definitions.groups.mapIndexedNotNull { index, group ->
        val set = group.terms.filter(::isSet)
        if (group.terms.isEmpty() || (set.isEmpty() && !display.offers(group))) return@mapIndexedNotNull null
        FieldTile(
            key = "tags$index",
            label = group.name ?: withoutGroup,
            value = if (set.isEmpty()) null else set.joinToString(", ") { it.label },
            symbol = { MetaSymbol(TagDisplay.iconFor(group), icon = null, useEmoji = true) },
        ) { close ->
            ChoiceRow {
                group.terms.forEach { term ->
                    Choice(text = term.label, selected = isSet(term)) {
                        toggle(group, term)
                        // Several people or free tags may be chosen one after the other.
                        if (group.exclusive) close()
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ChoiceRow(content: @Composable () -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { content() }
}

@Composable
private fun Choice(text: String, selected: Boolean, icon: (@Composable () -> Unit)? = null, onClick: () -> Unit) {
    FilterChip(selected = selected, onClick = onClick, label = { Text(text = text) }, leadingIcon = icon)
}

private const val CREATED_KEY = "created"
private val TileGap = 8.dp

/** Widths at normal font size; a larger font gets fewer columns. */
private val TWO_COLUMNS_BELOW = 300.dp
private val FOUR_COLUMNS_FROM = 560.dp
