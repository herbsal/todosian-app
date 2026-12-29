package com.isotjs.todosian.ui.home

import com.isotjs.todosian.ui.components.RowNote
import com.isotjs.todosian.ui.components.lastDoneLabel
import com.isotjs.todosian.ui.components.lastDoneOf
import com.isotjs.todosian.ui.components.SelectButton
import com.isotjs.todosian.ui.components.SelectionHeader
import com.isotjs.todosian.ui.components.SelectionSource
import com.isotjs.todosian.ui.components.TaskItem
import com.isotjs.todosian.ui.components.TaskSectionHeader
import com.isotjs.todosian.ui.components.TaskSelection
import com.isotjs.todosian.ui.components.groupedTaskRows
import com.isotjs.todosian.ui.components.rememberTaskCanceller
import com.isotjs.todosian.ui.components.subtaskBadge
import com.isotjs.todosian.ui.components.rememberTaskCompleter
import com.isotjs.todosian.ui.components.parentLabel
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.Today
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.isotjs.todosian.R
import com.isotjs.todosian.data.model.Category
import com.isotjs.todosian.data.settings.AppSettings
import com.isotjs.todosian.ui.components.LocalVaultColors
import com.isotjs.todosian.ui.components.NumberWheelDialog
import com.isotjs.todosian.ui.components.TodoMetaLine
import com.isotjs.todosian.ui.components.VaultDot
import com.isotjs.todosian.ui.components.buildMetaItems
import com.isotjs.todosian.ui.components.dayLabel
import com.isotjs.todosian.ui.components.showDatePicker
import com.isotjs.todosian.utils.CalendarAgenda
import com.isotjs.todosian.utils.DecisionReason
import com.isotjs.todosian.utils.DecisionTasks
import com.isotjs.todosian.utils.SkipRepetition
import com.isotjs.todosian.utils.TagDefinitions
import com.isotjs.todosian.utils.TagDisplay
import com.isotjs.todosian.utils.TagDisplaySettings
import com.isotjs.todosian.utils.TaskAction
import com.isotjs.todosian.utils.TaskDecision
import com.isotjs.todosian.utils.TodoDates
import kotlinx.coroutines.delay
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import androidx.compose.material.icons.automirrored.filled.CallSplit
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.EventRepeat
import androidx.compose.material3.TextButton
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.saveable.rememberSaveable

/** Where the user is in a round of [DecisionTasks.ROUND_SIZE] tasks. */
data class DecisionRound(
    val decided: Int = 0,
    /** Skipped tasks (see [DecisionItem.key]); they come again in the next round. */
    val skipped: Set<String> = emptySet(),
) : java.io.Serializable {
    /** Tasks of this round already seen; [waiting] are the keys of all tasks that wait. */
    private fun shown(waiting: Set<String>): Int = decided + skipped.count { it in waiting }

    fun isOver(waiting: Set<String>): Boolean = shown(waiting) >= DecisionTasks.ROUND_SIZE || skipped.containsAll(waiting)

    /** How many tasks this round has: [DecisionTasks.ROUND_SIZE], or fewer when fewer wait. */
    fun size(waiting: Set<String>): Int = minOf(DecisionTasks.ROUND_SIZE, decided + waiting.size)

    /** The number of the task being asked about, from 1 to [size]. */
    fun position(waiting: Set<String>): Int = (shown(waiting) + 1).coerceAtMost(size(waiting))
}

/**
 * "Needs a decision": the tasks that would be forgotten, undated or long overdue, one at a time.
 * One tap decides and the next one follows.
 */
@Composable
fun DecisionTab(
    /** All tasks that wait, also the skipped ones; without those being written. */
    items: List<DecisionItem>,
    /** The tasks selected in the list. */
    selection: TaskSelection,
    round: DecisionRound,
    onRoundChange: (DecisionRound) -> Unit,
    settings: AppSettings,
    tagDefinitionsOf: (Category) -> TagDefinitions?,
    tagDisplay: TagDisplaySettings,
    onDecide: (DecisionItem, TaskDecision) -> Unit,
    onSplit: (DecisionItem) -> Unit,
    onEdit: (DecisionItem) -> Unit,
    onOpenList: (Category) -> Unit,
    onShowNote: (DecisionItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    var asList by rememberSaveable { mutableStateOf(false) }
    Column(modifier = modifier) {
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
            listOf(false to R.string.decision_view_single, true to R.string.decision_view_list).forEachIndexed { index, (list, label) ->
                SegmentedButton(
                    selected = asList == list,
                    // The cards ask about one task at a time, so nothing stays selected there.
                    onClick = {
                        asList = list
                        if (!list) selection.stop()
                    },
                    shape = SegmentedButtonDefaults.itemShape(index = index, count = 2),
                ) { Text(text = stringResource(label)) }
            }
        }
        if (asList && items.isNotEmpty()) {
            DecisionList(items, selection, settings, tagDefinitionsOf, tagDisplay, onDecide, onEdit, onOpenList, onShowNote, Modifier.weight(1f))
        } else {
            DecisionCards(
                items, round, onRoundChange, settings, tagDefinitionsOf, tagDisplay, onDecide, onSplit, onEdit, onOpenList, onShowNote,
                Modifier.weight(1f),
            )
        }
    }
}

/** All tasks that wait at once, list by list, to decide on several together. */
@Composable
private fun DecisionList(
    items: List<DecisionItem>,
    selection: TaskSelection,
    settings: AppSettings,
    tagDefinitionsOf: (Category) -> TagDefinitions?,
    tagDisplay: TagDisplaySettings,
    onDecide: (DecisionItem, TaskDecision) -> Unit,
    onEdit: (DecisionItem) -> Unit,
    onOpenList: (Category) -> Unit,
    onShowNote: (DecisionItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    val today = LocalDate.now()
    val completer = rememberTaskCompleter()
    val groups = remember(items) {
        items.groupBy { it.category }.mapValues { (category, waiting) ->
            waiting.associateBy { TaskItem(it.todo, category.uri, category.pathInVault, category.vault, category.pathInVault, category.tree) }
        }
    }
    SelectionSource(selection, remember(groups) { groups.values.flatMap { it.keys } })
    Column(modifier = modifier) {
        if (selection.active) SelectionHeader(selection) else {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = stringResource(R.string.decision_open_count, items.size),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f).padding(start = 4.dp),
                )
                SelectButton(selection)
            }
        }
        LazyColumn(contentPadding = PaddingValues(bottom = 96.dp), modifier = Modifier.fillMaxSize()) {
            groups.forEach { (category, waiting) ->
                val tasks = waiting.keys.toList()
                item(key = "group:${category.uri}") {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        TaskSectionHeader(
                            text = stringResource(R.string.category_section_count, category.pathInVault, tasks.size),
                            color = MaterialTheme.colorScheme.primary,
                            vaultColor = category.vault?.let { LocalVaultColors.current[it] },
                            modifier = Modifier
                                .weight(1f)
                                .clickable(onClickLabel = stringResource(R.string.decision_open_list), enabled = !selection.active) { onOpenList(category) },
                        )
                        TextButton(onClick = { selection.toggleAll(tasks) }) {
                            Text(text = stringResource(if (selection.hasAll(tasks)) R.string.decision_unselect_group else R.string.decision_select_group))
                        }
                    }
                }
                groupedTaskRows(
                    section = "decide",
                    items = tasks,
                    showListName = false,
                    settings = settings,
                    tagDefinitionsOf = { tagDefinitionsOf(category) ?: TagDefinitions.EMPTY },
                    tagDisplay = tagDisplay,
                    onToggle = { task ->
                        waiting[task]?.let { item ->
                            completer.toggle(item.todo, category.tree, settings.enableTasksPluginSupport) { onDecide(item, TaskDecision.Done(it)) }
                        }
                    },
                    onEdit = { task -> waiting[task]?.let(onEdit) },
                    onShowNote = { task -> waiting[task]?.let(onShowNote) },
                    noteOf = { task ->
                        waiting[task]?.let { RowNote(ageLabel(it, today), urgent = it.reason == DecisionReason.OVERDUE) }
                    },
                )
            }
        }
    }
}

@Composable
private fun DecisionCards(
    items: List<DecisionItem>,
    round: DecisionRound,
    onRoundChange: (DecisionRound) -> Unit,
    settings: AppSettings,
    tagDefinitionsOf: (Category) -> TagDefinitions?,
    tagDisplay: TagDisplaySettings,
    onDecide: (DecisionItem, TaskDecision) -> Unit,
    onSplit: (DecisionItem) -> Unit,
    onEdit: (DecisionItem) -> Unit,
    onOpenList: (Category) -> Unit,
    onShowNote: (DecisionItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    val waiting = remember(items) { items.mapTo(HashSet()) { it.key } }
    val next = if (round.isOver(waiting)) null else items.firstOrNull { it.key !in round.skipped }
    AnimatedContent(
        targetState = next,
        contentKey = { it?.key },
        transitionSpec = {
            (slideInHorizontally(tween(220)) { it / 4 } + fadeIn(tween(220))) togetherWith fadeOut(tween(120))
        },
        label = "decision",
        modifier = modifier,
    ) { item ->
        if (item == null) {
            RoundEnd(
                waiting = items.size,
                round = round,
                onContinue = { onRoundChange(DecisionRound()) },
            )
        } else {
            DecisionPage(
                item = item,
                current = item.key == next?.key,
                progress = stringResource(R.string.decision_progress, round.position(waiting), round.size(waiting)),
                open = items.size,
                settings = settings,
                definitions = tagDefinitionsOf(item.category) ?: TagDefinitions.EMPTY,
                tagDisplay = tagDisplay,
                onDecide = { decision ->
                    onRoundChange(round.copy(decided = round.decided + 1))
                    onDecide(item, decision)
                },
                onSkip = { onRoundChange(round.copy(skipped = round.skipped + item.key)) },
                onSplit = { onSplit(item) },
                onEdit = { onEdit(item) },
                onOpenList = { onOpenList(item.category) },
                onShowNote = { onShowNote(item) },
            )
        }
    }
}

@Composable
private fun DecisionPage(
    item: DecisionItem,
    /** False while the page slides out: its buttons no longer count. */
    current: Boolean,
    progress: String,
    /** All tasks that wait, the same number as on the tab. */
    open: Int,
    settings: AppSettings,
    definitions: TagDefinitions,
    tagDisplay: TagDisplaySettings,
    onDecide: (TaskDecision) -> Unit,
    onSkip: () -> Unit,
    onSplit: () -> Unit,
    onEdit: () -> Unit,
    onOpenList: () -> Unit,
    onShowNote: () -> Unit,
) {
    val context = LocalContext.current
    val today = LocalDate.now()
    val thisWeek = DecisionTasks.thisWeek(today)
    var askSomeday by remember { mutableStateOf(false) }
    val completer = rememberTaskCompleter()
    val canceller = rememberTaskCanceller()
    // A double tap must not decide about the next task unseen.
    var ready by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(TAP_GUARD_MS)
        ready = true
    }
    val enabled = current && ready

    if (askSomeday) {
        NumberWheelDialog(
            title = stringResource(R.string.decision_someday_dialog_title),
            text = stringResource(R.string.decision_someday_dialog_text),
            initial = settings.somedayMonths,
            range = 0..DecisionTasks.MAX_SOMEDAY_MONTHS,
            unit = { monthsUnit(it) },
            firstLabel = stringResource(R.string.decision_never),
            onConfirm = { onDecide(TaskDecision.Someday(it)) },
            onDismiss = { askSomeday = false },
        )
    }

    Column(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            // Room for the quick capture button.
            .padding(bottom = 88.dp),
    ) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = stringResource(R.string.decision_title),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = stringResource(R.string.decision_open_count, open),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(text = progress, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        TaskCard(item, today, settings, definitions, tagDisplay, enabled, onOpenList, onShowNote)

        ButtonRow {
            DecisionButton(
                icon = Icons.Filled.Today,
                label = stringResource(R.string.date_today),
                enabled = enabled,
                primary = true,
                modifier = Modifier.weight(1f),
            ) { onDecide(TaskDecision.MoveTo(today)) }
            DecisionButton(
                icon = Icons.Filled.DateRange,
                label = stringResource(R.string.decision_this_week),
                detail = dayLabel(thisWeek, today),
                enabled = enabled,
                primary = true,
                modifier = Modifier.weight(1f),
            ) { onDecide(TaskDecision.MoveTo(thisWeek)) }
        }
        // Someday would end the repetition of a repeating task.
        val repeats = !item.todo.recurrence.isNullOrBlank()
        val skipTo = remember(item.todo, today) { if (settings.enableTasksPluginSupport) SkipRepetition.target(item.todo, today) else null }
        ButtonRow {
            DecisionButton(
                icon = Icons.Filled.Event,
                label = stringResource(R.string.decision_pick_date),
                enabled = enabled,
                primary = true,
                modifier = Modifier.weight(1f),
            ) {
                showDatePicker(context, today.plusDays(1)) { picked ->
                    TodoDates.parseDate(picked)?.let { onDecide(TaskDecision.MoveTo(it)) }
                }
            }
            if (!repeats) {
                DecisionButton(
                    icon = Icons.Filled.Bedtime,
                    label = stringResource(R.string.decision_someday),
                    detail = somedayLabel(settings.somedayMonths),
                    enabled = enabled,
                    primary = true,
                    onLongClick = { askSomeday = true },
                    onLongClickLabel = stringResource(R.string.decision_someday_dialog_title),
                    modifier = Modifier.weight(1f),
                ) { onDecide(TaskDecision.Someday(settings.somedayMonths)) }
            } else if (skipTo != null) {
                DecisionButton(
                    icon = Icons.Outlined.EventRepeat,
                    label = stringResource(R.string.skip_repetition),
                    detail = "→ ${dayLabel(skipTo, today)}",
                    enabled = enabled,
                    primary = true,
                    modifier = Modifier.weight(1f),
                ) { onDecide(TaskDecision.Act(TaskAction.Skip)) }
            }
        }
        ButtonRow {
            DecisionButton(
                icon = Icons.AutoMirrored.Filled.CallSplit,
                label = stringResource(R.string.decision_split),
                enabled = enabled,
                modifier = Modifier.weight(1f),
                onClick = onSplit,
            )
            DecisionButton(
                icon = Icons.Filled.Edit,
                label = stringResource(R.string.decision_edit),
                enabled = enabled,
                modifier = Modifier.weight(1f),
                onClick = onEdit,
            )
        }
        ButtonRow {
            DecisionButton(
                icon = Icons.Filled.Check,
                label = stringResource(R.string.decision_done),
                enabled = enabled,
                modifier = Modifier.weight(1f),
            ) {
                completer.toggle(item.todo, item.category.tree, settings.enableTasksPluginSupport) { onDecide(TaskDecision.Done(it)) }
            }
            DecisionButton(
                icon = Icons.Outlined.Block,
                label = stringResource(R.string.cancel_task),
                enabled = enabled,
                modifier = Modifier.weight(1f),
            ) {
                canceller.cancel(item.todo, item.category.tree, settings.enableTasksPluginSupport) { onDecide(TaskDecision.Act(it)) }
            }
        }
        ButtonRow {
            DecisionButton(
                icon = Icons.Filled.Delete,
                label = stringResource(R.string.decision_delete),
                enabled = enabled,
                modifier = Modifier.weight(1f),
            ) { onDecide(TaskDecision.Delete) }
            DecisionButton(
                icon = Icons.Filled.SkipNext,
                label = stringResource(R.string.decision_skip),
                enabled = enabled,
                modifier = Modifier.weight(1f),
                onClick = onSkip,
            )
        }
        if (!repeats) {
            Text(
                text = stringResource(R.string.decision_someday_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun TaskCard(
    item: DecisionItem,
    today: LocalDate,
    settings: AppSettings,
    definitions: TagDefinitions,
    tagDisplay: TagDisplaySettings,
    enabled: Boolean,
    onOpenList: () -> Unit,
    /** Tapping the task shows it in its note, with everything around it. */
    onShowNote: () -> Unit,
) {
    val shown = remember(item.todo.text, definitions, tagDisplay) { TagDisplay.split(item.todo.text, definitions, tagDisplay) }
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .clickable(enabled = enabled, onClickLabel = stringResource(R.string.preview_show_in_note), onClick = onShowNote)
                .padding(20.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .clickable(onClickLabel = stringResource(R.string.decision_open_list), onClick = onOpenList)
                    .padding(vertical = 4.dp),
            ) {
                val vaultColors = LocalVaultColors.current
                item.category.vault?.let { vaultColors[it] }?.let { VaultDot(colorIndex = it) }
                Text(
                    text = item.category.pathInVault,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            item.category.tree.parentOf(item.todo)?.let { parent ->
                val parentTitle = remember(parent.text, definitions, tagDisplay) { TagDisplay.split(parent.text, definitions, tagDisplay).title }
                Text(
                    text = parentLabel(parentTitle, parent.isDone),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(text = shown.title, style = MaterialTheme.typography.headlineSmall)
            subtaskBadge(item.todo, item.category.tree)?.let { progress ->
                Text(
                    text = stringResource(R.string.subtasks_label, progress),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            val meta = buildMetaItems(item.todo, enableTasksPluginSupport = true, useEmojisInUi = settings.tasksPluginUseEmojisInUi, badges = shown.badges)
            if (meta.isNotEmpty()) TodoMetaLine(items = meta, muted = false)
            lastDoneOf(item.todo, item.category.tree, settings)?.let { day ->
                Text(
                    text = lastDoneLabel(day, today).replaceFirstChar { it.uppercase() },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(
                text = ageLabel(item, today),
                style = MaterialTheme.typography.bodyMedium,
                color = if (item.reason == DecisionReason.OVERDUE) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun ageLabel(item: DecisionItem, today: LocalDate): String {
    fun daysSince(date: LocalDate): Int = ChronoUnit.DAYS.between(date, today).toInt()
    return when (item.reason) {
        DecisionReason.OVERDUE -> {
            val days = CalendarAgenda.dateOf(item.todo)?.let(::daysSince) ?: 0
            pluralStringResource(R.plurals.decision_overdue, days, days)
        }
        DecisionReason.SOMEDAY_BACK -> stringResource(R.string.decision_someday_back)
        DecisionReason.UNDATED -> TodoDates.parseDate(item.todo.createdDate)?.let(::daysSince)?.let { days ->
            pluralStringResource(R.plurals.decision_undated_since, days, days)
        } ?: stringResource(R.string.decision_undated)
    }
}

/** After a round: how many still wait, or that nothing does. */
@Composable
private fun RoundEnd(waiting: Int, round: DecisionRound, onContinue: () -> Unit) {
    Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.padding(24.dp),
        ) {
            Text(
                text = stringResource(if (waiting == 0) R.string.decision_empty_title else R.string.decision_round_title),
                style = MaterialTheme.typography.titleLarge,
                textAlign = TextAlign.Center,
            )
            Text(
                text = when {
                    waiting > 0 -> pluralStringResource(R.plurals.decision_round_waiting, waiting, waiting)
                    round.decided > 0 -> stringResource(R.string.decision_all_decided)
                    else -> stringResource(R.string.decision_empty_text)
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            if (waiting > 0) {
                Button(onClick = onContinue) { Text(text = stringResource(R.string.decision_continue)) }
            }
        }
    }
}

@Composable
private fun ButtonRow(content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth(), content = content)
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun DecisionButton(
    icon: ImageVector,
    label: String,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    detail: String? = null,
    primary: Boolean = false,
    onLongClick: (() -> Unit)? = null,
    onLongClickLabel: String? = null,
    onClick: () -> Unit,
) {
    val container: Color
    val content: Color
    if (primary) {
        container = MaterialTheme.colorScheme.secondaryContainer
        content = MaterialTheme.colorScheme.onSecondaryContainer
    } else {
        container = MaterialTheme.colorScheme.surfaceContainerHigh
        content = MaterialTheme.colorScheme.onSurface
    }
    Surface(shape = MaterialTheme.shapes.large, color = container, contentColor = content, modifier = modifier) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier
                .combinedClickable(
                    enabled = enabled,
                    role = Role.Button,
                    onLongClickLabel = onLongClickLabel,
                    onLongClick = onLongClick,
                    onClick = onClick,
                )
                .fillMaxWidth()
                .heightIn(min = if (primary) 84.dp else 64.dp)
                .padding(8.dp),
        ) {
            Icon(imageVector = icon, contentDescription = null, modifier = Modifier.size(20.dp))
            Text(text = label, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center)
            if (detail != null) {
                Text(text = detail, style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center)
            }
        }
    }
}

/** "back in 3 months" or "does not come back". */
@Composable
internal fun somedayLabel(months: Int): String =
    if (months == 0) stringResource(R.string.decision_someday_never) else pluralStringResource(R.plurals.decision_someday_months, months, months)

/** The word after the number of months; nothing after "never". */
@Composable
internal fun monthsUnit(months: Int): String = if (months == 0) "" else pluralStringResource(R.plurals.decision_months_unit, months)

private const val TAP_GUARD_MS = 300L
