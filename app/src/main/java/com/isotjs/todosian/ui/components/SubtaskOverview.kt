package com.isotjs.todosian.ui.components

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusEvent
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.isotjs.todosian.R
import com.isotjs.todosian.data.FileRepository
import com.isotjs.todosian.data.model.Todo
import com.isotjs.todosian.data.settings.AppSettings
import com.isotjs.todosian.data.settings.AppSettingsRepository
import com.isotjs.todosian.ui.preview.ShowInNoteButton
import com.isotjs.todosian.utils.DecisionTasks
import com.isotjs.todosian.utils.MarkdownParser
import com.isotjs.todosian.utils.ParentTagChange
import com.isotjs.todosian.utils.PassOn
import com.isotjs.todosian.utils.RelatedMoves
import com.isotjs.todosian.utils.SubtaskPlan
import com.isotjs.todosian.utils.SubtaskStep
import com.isotjs.todosian.utils.SubtaskTemplate
import com.isotjs.todosian.utils.TagDisplay
import com.isotjs.todosian.utils.TaskAction
import com.isotjs.todosian.utils.TagDisplaySettings
import com.isotjs.todosian.utils.TodoDates
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/**
 * All subtasks of a task on one full screen: on top the task with what it hands on, below its
 * steps. A tap on a step opens its details, where swiping sideways leads to the others.
 */
@Composable
internal fun SubtaskOverviewDialog(
    state: SubtaskPlanState,
    settings: AppSettings,
    appSettingsRepository: AppSettingsRepository,
    fileRepository: FileRepository,
    /** The list the task is in or goes to: suggestions come from its vault. */
    noteUri: Uri?,
    onDismiss: () -> Unit,
    /** The day chosen for the first step when [askFirstDay] is set. */
    onDone: (firstDay: LocalDate?) -> Unit,
    /** The task is being decided on: asks when the first step is due. */
    askFirstDay: Boolean = false,
    /** Closing drops what was changed, so ask first. */
    askDiscard: Boolean = true,
    focusNewStep: Boolean = false,
    /** Where the task itself is edited when it is not in a note yet; null opens it from here. */
    onEditParent: (() -> Unit)? = null,
    title: Int = R.string.subtask_plan_title,
    /** The step to show first, instead of the overview. */
    initialStep: Long? = null,
    onShowNote: ((Todo) -> Unit)? = null,
    /** Skips or gives up one of the tasks right away, which closes this screen. */
    onAction: ((Todo, TaskAction) -> Unit)? = null,
) {
    // A task that is not in its note yet may still go to another vault.
    val place = remember(noteUri, onEditParent == null) { noteUri?.takeIf { onEditParent == null }?.let { TaskPlaceInVault(fileRepository, it) } }
    var openStep by remember { mutableStateOf(initialStep) }
    var showDiscard by remember { mutableStateOf(false) }
    var firstDay by remember { mutableStateOf<LocalDate?>(null) }
    var templates by remember { mutableStateOf<TemplatesRequest?>(null) }
    var editParent by remember { mutableStateOf(false) }
    // Read again after the templates were open.
    LaunchedEffect(noteUri, templates == null) {
        if (templates == null) state.sources = fileRepository.getSubtaskSources(noteUri, settings.toTaskMarkers())
    }

    fun close() {
        if (askDiscard && state.isChanged) showDiscard = true else onDismiss()
    }

    fun closeStep() {
        state.settle()
        state.dropEmpty()
        openStep = null
    }

    fun done() {
        state.addNewWords()
        state.settle()
        state.dropEmpty()
        onDone(firstDay)
    }

    Dialog(
        onDismissRequest = {
            if (openStep != null) closeStep() else close()
        },
        // The keyboard makes the screen shorter instead of pushing its top bar out of view.
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        val index = openStep?.let { id -> state.steps.indexOfFirst { it.id == id } } ?: -1
        if (index >= 0) {
            StepDetails(
                state = state,
                initialIndex = index,
                settings = settings,
                appSettingsRepository = appSettingsRepository,
                onBack = ::closeStep,
                onDone = ::done,
                onShowNote = onShowNote,
                onAction = onAction,
                place = place,
            )
        } else {
            Overview(
                state = state,
                title = title,
                onShowNote = onShowNote,
                onRemember = appSettingsRepository::setSubtaskTagChoices,
                onEditParent = onEditParent ?: { editParent = true },
                onOpen = { openStep = it.id },
                onClose = ::close,
                onDone = ::done,
                focusNewStep = focusNewStep,
                firstDay = firstDay,
                onFirstDayChange = if (askFirstDay && settings.enableTasksPluginSupport) { day -> firstDay = day } else null,
                onTemplates = { templates = TemplatesRequest(null) },
                onSaveTemplate = {
                    state.addNewWords()
                    templates = TemplatesRequest(SubtaskTemplate(state.parentTitle, steps = state.steps.map { it.words }))
                },
                ai = { AiPlanBox(state, settings, appSettingsRepository) },
            )
        }
    }

    val parent = state.currentParent
    if (editParent && parent != null) {
        TaskEditSheet(
            todo = parent,
            tree = state.tree,
            definitions = state.definitions,
            settings = settings,
            appSettingsRepository = appSettingsRepository,
            affected = state::affectedBy,
            onDismiss = { editParent = false },
            onSave = { edit ->
                editParent = false
                state.editParent(edit)
            },
            onAction = if (onAction == null || state.isChanged) null else {
                { action ->
                    editParent = false
                    onAction(parent, action)
                }
            },
            place = place,
        )
    }

    templates?.let { request ->
        SubtaskTemplatesDialog(
            fileRepository = fileRepository,
            initialFolder = fileRepository.folderOf(noteUri),
            newTemplate = request.template,
            onDismiss = { templates = null },
        )
    }

    if (showDiscard) {
        AlertDialog(
            onDismissRequest = { showDiscard = false },
            title = { Text(text = stringResource(R.string.category_discard_draft_title)) },
            text = { Text(text = stringResource(R.string.subtask_plan_discard_message)) },
            confirmButton = {
                TextButton(onClick = {
                    showDiscard = false
                    onDismiss()
                }) { Text(text = stringResource(R.string.category_discard_draft_discard)) }
            },
            dismissButton = {
                TextButton(onClick = { showDiscard = false }) { Text(text = stringResource(R.string.category_discard_draft_keep)) }
            },
        )
    }
}

/** The templates are shown; with [template] to add this one. */
private class TemplatesRequest(val template: SubtaskTemplate?)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Overview(
    state: SubtaskPlanState,
    title: Int,
    onShowNote: ((Todo) -> Unit)?,
    onRemember: (Set<String>) -> Unit,
    onEditParent: () -> Unit,
    onOpen: (SubtaskStep) -> Unit,
    onClose: () -> Unit,
    onDone: () -> Unit,
    focusNewStep: Boolean,
    firstDay: LocalDate?,
    onFirstDayChange: ((LocalDate?) -> Unit)?,
    onTemplates: () -> Unit,
    onSaveTemplate: () -> Unit,
    ai: @Composable () -> Unit,
) {
    val scroll = rememberScrollState()
    val drag = remember(state) { StepDrag(state) }
    drag.ScrollAtTheEdges(scroll)
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(text = stringResource(title)) },
                navigationIcon = {
                    IconButton(onClick = onClose) { Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.action_cancel)) }
                },
                actions = {
                    state.currentParent?.let { parent -> if (onShowNote != null) ShowInNoteButton(onClick = { onShowNote(parent) }) }
                    TextButton(onClick = onDone) { Text(text = stringResource(R.string.subtask_plan_done)) }
                },
            )
        },
        modifier = Modifier.fillMaxSize().imePadding(),
    ) { padding ->
        Column(
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
                .onGloballyPositioned { drag.viewport = it }
                .verticalScroll(scroll)
                .padding(horizontal = 16.dp, vertical = 8.dp),
        ) {
            ParentCard(state, onRemember, onEditParent)
            Column {
                Text(
                    text = stringResource(R.string.subtask_plan_steps),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(bottom = 4.dp),
                )
                if (state.doneCount > 0) {
                    Text(
                        text = pluralStringResource(R.plurals.subtask_plan_finished, state.doneCount, state.doneCount),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 4.dp),
                    )
                }
                val level = state.steps.mapNotNull { it.existing?.indentLevel }.minOrNull() ?: 0
                state.steps.forEach { step ->
                    // Keeps the row, and with it the finger's hold on it, while it changes places.
                    key(step.id) {
                        Column(modifier = Modifier.draggedStep(drag, step.id)) {
                            StepRow(
                                step = step,
                                state = state,
                                depth = (step.existing?.indentLevel ?: level) - level,
                                drag = drag,
                                onClick = { onOpen(step) },
                            )
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        }
                    }
                }
                NewStepField(state, focusNewStep)
            }
            if (onFirstDayChange != null) FirstDay(state, firstDay, onFirstDayChange)
            ai()
            Suggestions(state, onTemplates, onSaveTemplate)
        }
    }
}

/** The task with its tags and date; those switched on go to all steps. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ParentCard(state: SubtaskPlanState, onRemember: (Set<String>) -> Unit, onEdit: () -> Unit) {
    val today = LocalDate.now()
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .clickable(onClickLabel = stringResource(R.string.category_edit_todo_title), onClick = onEdit)
                .padding(16.dp),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = state.parentTitle.ifBlank { stringResource(R.string.notification_task_reminder_untitled) },
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f),
                )
                Icon(Icons.Filled.Edit, contentDescription = null, modifier = Modifier.size(20.dp))
            }
            if (state.parentItems.isNotEmpty()) {
                Text(text = stringResource(R.string.subtask_plan_pass_on), style = MaterialTheme.typography.bodySmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    state.parentItems.forEach { item ->
                        val on = state.isOn(item)
                        val missing = state.missing(item)
                        val label = passOnLabel(item, today)
                        FilterChip(
                            selected = on,
                            onClick = { state.toggle(item)?.let(onRemember) },
                            label = {
                                Text(
                                    text = if (missing == 0) label else {
                                        pluralStringResource(R.plurals.subtask_plan_missing, missing, label, missing)
                                    },
                                )
                            },
                            leadingIcon = if (on && missing == 0) {
                                { Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(18.dp)) }
                            } else {
                                null
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun passOnLabel(item: PassOn, today: LocalDate): String =
    item.due?.let { due -> "📅 ${TodoDates.parseDate(due)?.let { dayLabel(it, today) } ?: due}" }
        ?: TagDisplay.labelOf(item.tag, item.group, item.term)

@Composable
private fun StepRow(step: SubtaskStep, state: SubtaskPlanState, depth: Int, drag: StepDrag, onClick: () -> Unit) {
    val up = state.canMove(step.id, down = false)
    val down = state.canMove(step.id, down = true)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClickLabel = stringResource(R.string.subtask_plan_open_step), onClick = onClick)
            .moveActions(up, down) { state.move(step.id, it) }
            .padding(start = 20.dp * depth),
    ) {
        if (up || down) DragHandle(drag, step.id)
        Column(modifier = Modifier.weight(1f).padding(vertical = 12.dp)) {
            Text(
                text = step.words.ifBlank { stringResource(R.string.notification_task_reminder_untitled) },
                style = MaterialTheme.typography.bodyLarge,
            )
            // What the step has of its own stands out from what it was given.
            val passedOn = state.parentItems
            val items = SubtaskPlan.passable(step.text, null, state.definitions)
                .map { item -> TagDisplay.labelOf(item.tag, item.group, item.term) to passedOn.none { it.key == item.key } }
            val dates = dateLabels(step.meta).map { (label, isDue) -> label to !(isDue && passedOn.any { SubtaskPlan.has(step, it) && it.due != null }) }
            val parts = items + dates
            if (parts.isNotEmpty()) {
                val ownColor = MaterialTheme.colorScheme.primary
                Text(
                    text = buildAnnotatedString {
                        parts.forEachIndexed { i, (label, own) ->
                            if (i > 0) append(" · ")
                            if (own) withStyle(SpanStyle(color = ownColor, fontWeight = FontWeight.Medium)) { append(label) } else append(label)
                        }
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Icon(
            Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** The dates of a step in short; the second value tells the due date from the others. */
@Composable
private fun dateLabels(meta: MarkdownParser.TasksMeta): List<Pair<String, Boolean>> {
    val today = LocalDate.now()
    val locale = LocalConfiguration.current.locales[0]
    val labels = mutableListOf<Pair<String, Boolean>>()
    TodoDates.parseDate(meta.dueDate)?.let { labels += "📅 ${dayLabel(it, today)}" to true }
    TodoDates.parseDate(meta.scheduledDate)?.let { labels += "⏳ ${dayLabel(it, today)}" to false }
    TodoDates.parseReminder(meta.reminder)?.let { at ->
        val time = at.toLocalTime().format(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withLocale(locale))
        labels += "⏰ ${stringResource(R.string.date_with_time, dayLabel(at.toLocalDate(), today), time)}" to false
    }
    return labels
}

/** The empty row at the end: "Next" on the keyboard adds the step and waits for another one. */
@Composable
private fun NewStepField(state: SubtaskPlanState, focus: Boolean) {
    val focusRequester = remember { FocusRequester() }
    val bringIntoView = remember { BringIntoViewRequester() }
    var focused by remember { mutableStateOf(false) }
    // Only when the screen opens, not on the way back from a step.
    var focusPending by remember { mutableStateOf(focus && !state.isChanged) }
    LaunchedEffect(Unit) {
        if (!focusPending) return@LaunchedEffect
        focusPending = false
        withFrameNanos { }
        runCatching { focusRequester.requestFocus() }
    }
    LaunchedEffect(state.steps.size) {
        if (!focused) return@LaunchedEffect
        withFrameNanos { }
        bringIntoView.bringIntoView()
    }
    OutlinedTextField(
        value = state.newWords,
        onValueChange = { typed ->
            state.newWords = typed
            // A pasted list, or Enter on a real keyboard.
            if ('\n' in typed) state.addNewWords()
        },
        maxLines = TaskTextField.MAX_LINES,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
        keyboardActions = KeyboardActions(onNext = { state.addNewWords() }),
        placeholder = {
            Text(
                text = stringResource(R.string.subtask_plan_next_step),
                fontStyle = FontStyle.Italic,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
            )
        },
        trailingIcon = if (state.newWords.isBlank()) null else {
            {
                IconButton(onClick = { state.addNewWords() }) {
                    Icon(Icons.Filled.Check, contentDescription = stringResource(R.string.subtask_plan_add_step))
                }
            }
        },
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp)
            .bringIntoViewRequester(bringIntoView)
            .focusRequester(focusRequester)
            .onFocusEvent { focused = it.isFocused },
    )
}

/** Steps from finished similar tasks and from templates; only a tap adds one. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Suggestions(state: SubtaskPlanState, onTemplates: () -> Unit, onSaveTemplate: () -> Unit) {
    val suggestions = remember(state.sources, state.steps, state.parentText) { state.suggestions() }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = stringResource(R.string.subtask_suggestions),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary,
        )
        if (suggestions.isEmpty()) {
            Text(
                text = stringResource(R.string.subtask_suggestions_none),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        suggestions.forEach { suggestion ->
            SuggestedSteps(suggestion.steps, state::addSteps) {
                Text(
                    text = stringResource(
                        if (suggestion.isTemplate) R.string.subtask_suggestions_template else R.string.subtask_suggestions_task,
                        suggestion.source,
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextButton(onClick = onTemplates) { Text(text = stringResource(R.string.subtask_templates_open)) }
            if (state.steps.size > 1) {
                TextButton(onClick = onSaveTemplate) { Text(text = stringResource(R.string.subtask_templates_save_steps)) }
            }
        }
    }
}

/** Chips to add [steps] one by one or all at once, below where they come from ([source]). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SuggestedSteps(steps: List<String>, onAdd: (List<String>) -> Unit, source: @Composable () -> Unit) {
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(modifier = Modifier.weight(1f)) { source() }
            if (steps.size > 1) {
                TextButton(onClick = { onAdd(steps) }) { Text(text = stringResource(R.string.subtask_suggestions_all)) }
            }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            steps.forEach { step ->
                AssistChip(onClick = { onAdd(listOf(step)) }, label = { Text(text = "+ $step") })
            }
        }
    }
}

/** When the first step is planned for, so the split task counts as decided. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FirstDay(state: SubtaskPlanState, day: LocalDate?, onChange: (LocalDate?) -> Unit) {
    if (state.steps.isEmpty() && state.newWords.isBlank()) return
    // A step with a day of its own answers the question.
    if (SubtaskPlan.hasPlannedStep(state.steps)) return
    val context = LocalContext.current
    val today = LocalDate.now()
    val thisWeek = DecisionTasks.thisWeek(today)
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = stringResource(R.string.subtask_plan_first_day),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary,
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val picked = day != null && day != today && day != thisWeek
            FilterChip(selected = day == today, onClick = { onChange(today) }, label = { Text(text = stringResource(R.string.date_today)) })
            if (thisWeek != today) {
                FilterChip(
                    selected = day == thisWeek,
                    onClick = { onChange(thisWeek) },
                    label = { Text(text = "${stringResource(R.string.decision_this_week)} (${dayLabel(thisWeek, today)})") },
                )
            }
            FilterChip(
                selected = picked,
                onClick = { showDatePicker(context, day ?: today.plusDays(1)) { value -> TodoDates.parseDate(value)?.let(onChange) } },
                label = { Text(text = if (picked) dayLabel(day, today) else stringResource(R.string.decision_pick_date)) },
            )
            FilterChip(selected = day == null, onClick = { onChange(null) }, label = { Text(text = stringResource(R.string.subtask_plan_no_day)) })
        }
        if (day == null) {
            Text(
                text = stringResource(R.string.subtask_plan_no_day_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun StepDetails(
    state: SubtaskPlanState,
    initialIndex: Int,
    settings: AppSettings,
    appSettingsRepository: AppSettingsRepository,
    onBack: () -> Unit,
    onDone: () -> Unit,
    onShowNote: ((Todo) -> Unit)?,
    onAction: ((Todo, TaskAction) -> Unit)?,
    place: TaskPlaceInVault?,
) {
    val pager = rememberPagerState(initialPage = initialIndex) { state.steps.size }
    val scope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current
    var removing by remember { mutableStateOf<SubtaskStep?>(null) }
    LaunchedEffect(pager.currentPage) {
        // The keyboard belongs to the step that was left.
        focusManager.clearFocus()
        state.settle()
    }
    val current = state.steps.getOrNull(pager.currentPage)

    fun remove(step: SubtaskStep) {
        state.remove(step)
        onBack()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(text = stringResource(R.string.subtask_plan_overview)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.subtask_plan_overview))
                    }
                },
                actions = {
                    IconButton(
                        onClick = {
                            val step = current ?: return@IconButton
                            if (step.existing == null) remove(step) else removing = step
                        },
                    ) { Icon(Icons.Filled.Delete, contentDescription = stringResource(R.string.subtask_plan_remove_step)) }
                    TextButton(onClick = onDone) { Text(text = stringResource(R.string.subtask_plan_done)) }
                },
            )
        },
        bottomBar = {
            fun go(page: Int) {
                scope.launch { pager.animateScrollToPage(page) }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 8.dp),
            ) {
                Box(modifier = Modifier.weight(1f)) {
                    state.steps.getOrNull(pager.currentPage - 1)?.let { previous ->
                        TextButton(onClick = { go(pager.currentPage - 1) }) {
                            Text(text = "‹ ${previous.words}", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
                FilledTonalButton(
                    enabled = current?.words?.isNotBlank() == true,
                    onClick = {
                        val step = current ?: return@FilledTonalButton
                        val added = state.addStepAfter(step.id)
                        go(state.steps.indexOfFirst { it.id == added })
                    },
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Text(text = stringResource(R.string.subtask_plan_new_step), modifier = Modifier.padding(start = 8.dp))
                }
                Box(contentAlignment = Alignment.CenterEnd, modifier = Modifier.weight(1f)) {
                    state.steps.getOrNull(pager.currentPage + 1)?.let { next ->
                        TextButton(onClick = { go(pager.currentPage + 1) }) {
                            Text(text = "${next.words} ›", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        },
        modifier = Modifier.fillMaxSize().imePadding(),
    ) { padding ->
        Column(modifier = Modifier.padding(padding).fillMaxSize()) {
            if (state.steps.size in 2..MAX_DOTS) PageDots(count = state.steps.size, current = pager.currentPage)
            HorizontalPager(
                state = pager,
                key = { page -> state.steps.getOrNull(page)?.id ?: -1L },
                verticalAlignment = Alignment.Top,
                modifier = Modifier.weight(1f),
            ) { page ->
                state.steps.getOrNull(page)?.let { step -> StepPage(step, state, settings, appSettingsRepository, isShown = pager.settledPage == page, onShowNote, onAction, place) }
            }
        }
    }

    removing?.let { step ->
        val below = state.subtasksOf(step)
        AlertDialog(
            onDismissRequest = { removing = null },
            title = { Text(text = stringResource(R.string.subtask_plan_remove_title)) },
            text = {
                Text(
                    text = if (below == 0) stringResource(R.string.subtask_plan_remove_text, step.words) else {
                        pluralStringResource(R.plurals.subtask_plan_remove_text_with_subtasks, below, step.words, below)
                    },
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    removing = null
                    remove(step)
                }) { Text(text = stringResource(R.string.subtask_plan_remove_step)) }
            },
            dismissButton = { TextButton(onClick = { removing = null }) { Text(text = stringResource(R.string.action_cancel)) } },
        )
    }
}

@Composable
private fun PageDots(count: Int, current: Int) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
    ) {
        repeat(count) { page ->
            val color = if (page == current) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
            Box(modifier = Modifier.size(8.dp).background(color, CircleShape))
        }
    }
}

@Composable
private fun StepPage(
    step: SubtaskStep,
    state: SubtaskPlanState,
    settings: AppSettings,
    appSettingsRepository: AppSettingsRepository,
    isShown: Boolean,
    onShowNote: ((Todo) -> Unit)?,
    onAction: ((Todo, TaskAction) -> Unit)?,
    place: TaskPlaceInVault?,
) {
    val aiCleanup = remember { AiCleanupState<String>() }
    val focusRequester = remember { FocusRequester() }
    // A new step is there to be written.
    LaunchedEffect(isShown) {
        if (isShown && step.existing == null && step.words.isBlank()) runCatching { focusRequester.requestFocus() }
    }
    var focused by remember { mutableStateOf(false) }
    Column(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .clearFocusOnTap()
            .padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        val aiShown = aiCleanupShown(settings)
        FieldWithEdgeButtons(
            title = {
                Text(
                    text = "↳ ${state.parentTitle}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            },
            buttons = {
                step.existing?.let { todo -> if (onShowNote != null) ShowInNoteButton(onClick = { onShowNote(todo) }) }
                if (aiShown) {
                    AiCleanupButton(
                        state = aiCleanup,
                        settings = settings,
                        appSettingsRepository = appSettingsRepository,
                        // Tags and date words were taken out of the words before.
                        prepare = state::settle,
                        currentText = { state.wordsOf(step.id) },
                        snapshot = { state.wordsOf(step.id) },
                        onCleaned = { cleaned -> state.setWords(step.id, cleaned) },
                        markers = settings.toTaskMarkers(),
                    )
                }
            },
        ) {
            OutlinedTextField(
                value = step.words,
                onValueChange = { state.setWords(step.id, TaskTextField.oneLine(it)) },
                maxLines = TaskTextField.MAX_LINES,
                keyboardOptions = TaskTextField.keyboardOptions,
                label = { Text(text = stringResource(R.string.category_add_subtask_hint)) },
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focusRequester)
                    .onFocusEvent {
                        if (focused && !it.isFocused) state.settle()
                        focused = it.isFocused
                    },
            )
        }
        AiCleanupNotice(
            state = aiCleanup,
            currentText = step.words,
            snapshot = step.words,
            onRestore = { restored -> state.setWords(step.id, restored) },
        )
        val (given, own) = SubtaskPlan.passable(step.text, null, state.definitions)
            .partition { item -> state.parentItems.any { it.key == item.key } }
        StepTags(R.string.subtask_plan_from_above, given, step, state)
        StepTags(R.string.subtask_plan_own, own, step, state, forAll = state.steps.size > 1)
        TagQuickPicker(
            definitions = state.definitions,
            text = step.openText,
            onTextChange = { text -> state.update(step.id) { it.withText(text, state.definitions) } },
        )
        if (settings.enableTasksPluginSupport) {
            TasksMetaEditor(
                mode = TodoSheetMode.AddSubtask,
                meta = step.meta,
                onMetaChange = { meta -> state.update(step.id) { it.copy(meta = meta) } },
                useEmojisInUi = settings.tasksPluginUseEmojisInUi,
            )
            if (place != null) {
                WaitForEditor(
                    place = place,
                    todo = step.existing,
                    meta = step.meta,
                    onMetaChange = { meta -> state.update(step.id) { it.copy(meta = meta) } },
                    settings = settings,
                )
            }
            RoutineHistoryCard(
                todo = step.existing,
                tree = state.tree,
                meta = step.meta,
                onMetaChange = { meta -> state.update(step.id) { it.copy(meta = meta) } },
                settings = settings,
            )
            DateCheckHints(
                meta = step.meta,
                onMetaChange = { meta -> state.update(step.id) { it.copy(meta = meta) } },
                todo = null,
                tree = null,
                parent = state.aboveOf(step),
                moves = RelatedMoves(),
                onMovesChange = { state.moveAboveOf(step) },
            )
        }
        val existing = step.existing
        if (existing != null && onAction != null) {
            TaskEndActions(
                todo = existing,
                tree = state.tree,
                enableTasksPlugin = settings.enableTasksPluginSupport,
                enabled = !state.isChanged,
                onAction = { onAction(existing, it) },
            )
        }
    }
}

/** Chips of the step's tags. ✕ takes one off; with [forAll] a tap offers it to all steps. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StepTags(title: Int, items: List<PassOn>, step: SubtaskStep, state: SubtaskPlanState, forAll: Boolean = false) {
    if (items.isEmpty()) return
    Column {
        Text(text = stringResource(title), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items.forEach { item ->
                var menu by remember(item.key) { mutableStateOf(false) }
                val label = TagDisplay.labelOf(item.tag, item.group, item.term)
                Box {
                    RemovableChip(
                        label = label,
                        onRemove = { state.update(step.id) { SubtaskPlan.take(it, item, state.definitions) } },
                        onClick = { menu = forAll },
                        removeDescription = stringResource(R.string.category_tasks_remove_value, label),
                    )
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        DropdownMenuItem(
                            text = { Text(text = stringResource(R.string.subtask_plan_for_all)) },
                            onClick = {
                                menu = false
                                state.giveToAll(item)
                            },
                        )
                    }
                }
            }
        }
    }
}

/** The task got or lost a tag: should its subtasks follow? */
@Composable
internal fun SubtaskTagChangeDialog(
    title: String,
    change: ParentTagChange,
    affected: List<Todo>,
    onAnswer: (follow: Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    fun labels(items: List<PassOn>) = items.joinToString(", ") { TagDisplay.labelOf(it.tag, it.group, it.term) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = stringResource(R.string.subtask_change_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.verticalScroll(rememberScrollState())) {
                val before = labels(change.removed)
                val after = labels(change.added)
                Text(
                    text = when {
                        after.isEmpty() -> stringResource(R.string.subtask_change_removed, title, before)
                        before.isEmpty() -> stringResource(R.string.subtask_change_added, title, after)
                        else -> stringResource(R.string.subtask_change_replaced, title, before, after)
                    },
                )
                Text(
                    text = pluralStringResource(R.plurals.subtask_change_affected, affected.size, affected.size) +
                        affected.joinToString("") { "\n• ${TagDisplay.split(it.text, change.definitions, TagDisplaySettings()).title}" },
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onAnswer(true) }) {
                Text(text = pluralStringResource(R.plurals.subtask_change_all, affected.size, affected.size))
            }
        },
        dismissButton = { TextButton(onClick = { onAnswer(false) }) { Text(text = stringResource(R.string.subtask_change_only_task)) } },
    )
}

private const val MAX_DOTS = 12
