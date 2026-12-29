package com.isotjs.todosian.ui.components

import android.content.res.Resources
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.DriveFileMove
import androidx.compose.material.icons.automirrored.outlined.Label
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.outlined.Bedtime
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Event
import androidx.compose.material.icons.outlined.EventRepeat
import androidx.compose.material.icons.outlined.PersonAdd
import androidx.compose.material.icons.outlined.Today
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.isotjs.todosian.R
import com.isotjs.todosian.data.FileRepository
import com.isotjs.todosian.data.model.Category
import com.isotjs.todosian.data.model.Todo
import com.isotjs.todosian.data.settings.AppSettings
import com.isotjs.todosian.data.undo.UndoKind
import com.isotjs.todosian.data.undo.recordUndo
import com.isotjs.todosian.utils.BatchChange
import com.isotjs.todosian.utils.BatchEdit
import com.isotjs.todosian.utils.ClaimMode
import com.isotjs.todosian.utils.CompletionOptions
import com.isotjs.todosian.utils.CutLinks
import com.isotjs.todosian.utils.OpenSubtasks
import com.isotjs.todosian.utils.People
import com.isotjs.todosian.utils.SkipRepetition
import com.isotjs.todosian.utils.TagDisplay
import com.isotjs.todosian.utils.TagGroup
import com.isotjs.todosian.utils.TagTerm
import com.isotjs.todosian.utils.TagText
import com.isotjs.todosian.utils.TaskAction
import com.isotjs.todosian.utils.TaskDecision
import com.isotjs.todosian.utils.TodoDates
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.LocalDateTime
import com.isotjs.todosian.ui.home.somedayLabel

private enum class SelectionStep { DATE, TAGS, LIST, MORE, DONE, CANCEL, DELETE, CLAIM }

/**
 * What can be done with the selected tasks, at the bottom while selecting. Everything is one step
 * to undo; afterwards the selection ends. [scope] is the screen's, as the bar is gone by then.
 */
@Composable
internal fun SelectionBar(
    selection: TaskSelection,
    settings: AppSettings,
    fileRepository: FileRepository,
    snackbarHostState: SnackbarHostState,
    scope: CoroutineScope,
) {
    BackHandler(onBack = selection::stop)
    val resources = LocalResources.current
    var step by remember { mutableStateOf<SelectionStep?>(null) }
    var writing by remember { mutableStateOf(false) }
    var askLinks by remember { mutableStateOf<Pair<Category, CutLinks>?>(null) }
    val items = selection.items.toList()
    val open = items.filterNot { it.todo.isDone }

    fun write(kind: UndoKind, edit: suspend (Map<Uri, List<Todo>>) -> Int) {
        if (writing) return
        writing = true
        step = null
        scope.launch {
            // Leaving the screen must not stop halfway through the notes.
            val changed = withContext(NonCancellable) {
                recordUndo(kind, { countLabel(resources, it, items.size) }, isBatch = true) {
                    edit(items.groupBy({ it.listUri }, { it.todo }))
                }
            }
            writing = false
            selection.stop()
            selection.onChanged()
            if (changed == 0) snackbarHostState.showSnackbar(resources.getString(R.string.error_todo_changed_externally))
        }
    }

    fun apply(kind: UndoKind, changeFor: (Uri) -> BatchChange?) = write(kind) { byNote ->
        val now = LocalDateTime.now()
        val markers = settings.toTaskMarkers()
        byNote.entries.sumOf { (uri, todos) ->
            val change = changeFor(uri) ?: return@sumOf 0
            var done = 0
            val written = fileRepository.updateLines(uri) { lines ->
                val result = BatchEdit.apply(lines, todos, change, now, settings.enableTasksPluginSupport, markers)
                done = result.done
                result.lines
            }
            if (written.isSuccess) done else 0
        }
    }

    fun moveTo(list: Category, unlink: CutLinks) = write(UndoKind.MOVE) { byNote ->
        val markers = settings.toTaskMarkers()
        // The tasks as they read once their links are gone.
        val cut = unlink.moved.associate { (it.waiter.note to BatchEdit.contentOf(it.waiter.todo)) to it.ids }
        val selected = byNote.mapValues { (uri, todos) ->
            todos.map { todo -> todo.copy(dependsOn = todo.dependsOn - cut[uri.toString() to BatchEdit.contentOf(todo)].orEmpty()) }
        }
        runCatching {
            removeLinks(fileRepository, unlink.moved, markers)
            fileRepository.moveTodos(selected, list.uri, markers).getOrThrow().also { moved ->
                if (moved > 0) removeLinks(fileRepository, unlink.left, markers)
            }
        }.getOrDefault(0)
    }

    askLinks?.let { (list, links) ->
        CutLinksDialog(
            links = links,
            onConfirm = {
                askLinks = null
                moveTo(list, links)
            },
            onDismiss = { askLinks = null },
        )
    }

    fun decide(kind: UndoKind, decision: TaskDecision) = apply(kind) { BatchChange.Decide(decision) }

    // Who I am and who is on the tasks, by the tags of each vault.
    val definitions = rememberTagDefinitions(fileRepository, remember(items) { items.map { it.listUri }.distinct() })
    val claimable = open.filter { item ->
        definitions[item.listUri]?.let { known -> known.me != null && known.me !in People.assigned(item.todo.text, known) } == true
    }

    fun claim(mode: ClaimMode) = apply(UndoKind.EDIT) { uri ->
        definitions[uri]?.let { People.claim(it, replace = mode == ClaimMode.REPLACE) }
    }

    val enabled = items.isNotEmpty() && !writing
    NavigationBar {
        if (settings.enableTasksPluginSupport) {
            BarItem(Icons.Outlined.Event, R.string.select_date, enabled && open.isNotEmpty()) { step = SelectionStep.DATE }
        }
        BarItem(Icons.AutoMirrored.Outlined.Label, R.string.select_tags, enabled) { step = SelectionStep.TAGS }
        BarItem(Icons.AutoMirrored.Outlined.DriveFileMove, R.string.select_list, enabled) { step = SelectionStep.LIST }
        BarItem(Icons.Filled.Check, R.string.select_done, enabled && open.isNotEmpty()) { step = SelectionStep.DONE }
        BarItem(Icons.Filled.MoreVert, R.string.select_more, enabled) { step = SelectionStep.MORE }
    }

    val dismiss = { step = null }
    when (step) {
        null -> Unit
        SelectionStep.DATE -> DateSheet(onPick = { decide(UndoKind.EDIT, TaskDecision.MoveTo(it)) }, onDismiss = dismiss)
        SelectionStep.TAGS -> TagsSheet(items, fileRepository, onApply = { change -> apply(UndoKind.EDIT) { change } }, onDismiss = dismiss)
        SelectionStep.LIST -> ListSheet(
            items = items,
            settings = settings,
            fileRepository = fileRepository,
            onChoose = { list ->
                step = null
                scope.launch {
                    val links = findCutLinks(fileRepository, settings, items.groupBy({ it.listUri }, { it.todo }), list.uri)
                    if (links.isEmpty) moveTo(list, links) else askLinks = list to links
                }
            },
            onDismiss = dismiss,
        )
        SelectionStep.MORE -> MoreSheet(
            open = open,
            settings = settings,
            onClaim = {
                val taken = claimable.any { item -> People.assigned(item.todo.text, definitions.getValue(item.listUri)).isNotEmpty() }
                if (taken) step = SelectionStep.CLAIM else claim(ClaimMode.JOIN)
            }.takeIf { claimable.isNotEmpty() && claimable.size == items.size },
            onSomeday = { decide(UndoKind.EDIT, TaskDecision.Someday(settings.somedayMonths)) },
            onSkip = { decide(UndoKind.SKIP, TaskDecision.Act(TaskAction.Skip)) },
            onCancel = { step = SelectionStep.CANCEL },
            onDelete = { step = SelectionStep.DELETE },
            onDismiss = dismiss,
        )
        SelectionStep.CLAIM -> ClaimQuestionDialog(names = null, onAnswer = { claim(it) }, onDismiss = dismiss)
        SelectionStep.DONE -> EndDialog(
            title = pluralStringResource(R.plurals.select_done_title, open.size, open.size),
            confirm = R.string.select_done,
            openSubtasks = openSubtasksBesides(open, selection),
            note = null,
            onAnswer = { withSubtasks ->
                val options = CompletionOptions(
                    openSubtasks = if (withSubtasks) OpenSubtasks.COMPLETE else OpenSubtasks.KEEP,
                    nextFromToday = true,
                    overdueSubtasksToday = true,
                )
                decide(UndoKind.CHECK, TaskDecision.Done(options))
            },
            onDismiss = dismiss,
        )
        SelectionStep.CANCEL -> EndDialog(
            title = pluralStringResource(R.plurals.select_cancel_title, open.size, open.size),
            confirm = R.string.cancel_task_confirm,
            openSubtasks = openSubtasksBesides(open, selection),
            note = R.string.select_repeat_ends.takeIf { open.any { !it.todo.recurrence.isNullOrBlank() } },
            onAnswer = { decide(UndoKind.CANCEL, TaskDecision.Act(TaskAction.Cancel(withSubtasks = it))) },
            onDismiss = dismiss,
        )
        SelectionStep.DELETE -> AlertDialog(
            onDismissRequest = dismiss,
            title = { Text(text = pluralStringResource(R.plurals.select_delete_title, items.size, items.size)) },
            text = { Text(text = stringResource(R.string.select_delete_body)) },
            confirmButton = {
                Column(modifier = Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    Button(onClick = { decide(UndoKind.DELETE, TaskDecision.Delete) }, modifier = Modifier.fillMaxWidth()) {
                        Text(text = stringResource(R.string.category_delete_todo_confirm))
                    }
                    if (open.isNotEmpty()) {
                        OutlinedButton(onClick = { step = SelectionStep.CANCEL }, modifier = Modifier.fillMaxWidth()) {
                            Text(text = stringResource(R.string.cancel_task))
                        }
                    }
                    TextButton(onClick = dismiss) { Text(text = stringResource(R.string.action_cancel)) }
                }
            },
        )
    }
}

/** "12 tasks", or "10 of 12 tasks" when some could not be changed. */
private fun countLabel(resources: Resources, changed: Int, selected: Int): String =
    if (changed >= selected) resources.getQuantityString(R.plurals.tasks_count, selected, selected) else {
        resources.getQuantityString(R.plurals.select_some_changed, selected, changed, selected)
    }

/** The open subtasks of [open] that are not selected themselves. */
private fun openSubtasksBesides(open: List<TaskItem>, selection: TaskSelection): Int =
    open.flatMap { item -> item.tree?.openSubtasksOf(item.todo).orEmpty().map { item.copy(todo = it) } }
        .filterNot { it in selection }
        .distinctBy { it.key }
        .size

@Composable
private fun RowScope.BarItem(icon: ImageVector, label: Int, enabled: Boolean, onClick: () -> Unit) {
    NavigationBarItem(
        selected = false,
        onClick = onClick,
        enabled = enabled,
        icon = { Icon(imageVector = icon, contentDescription = null) },
        label = { Text(text = stringResource(label), maxLines = 1) },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun StepSheet(title: Int?, onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 16.dp)) {
            if (title != null) {
                Text(text = stringResource(title), style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(bottom = 8.dp))
            }
            content()
        }
    }
}

@Composable
private fun SheetRow(icon: ImageVector, label: String, detail: String? = null, color: Color = Color.Unspecified, onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).heightIn(min = 56.dp).padding(horizontal = 8.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (color == Color.Unspecified) MaterialTheme.colorScheme.onSurfaceVariant else color,
        )
        Text(text = label, color = color, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        if (detail != null) Text(text = detail, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun DateSheet(onPick: (LocalDate) -> Unit, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val today = LocalDate.now()
    StepSheet(R.string.select_date_title, onDismiss) {
        SheetRow(Icons.Outlined.Today, stringResource(R.string.date_today)) { onPick(today) }
        SheetRow(Icons.Outlined.Event, stringResource(R.string.date_tomorrow)) { onPick(today.plusDays(1)) }
        BatchEdit.weekend(today).let { day ->
            SheetRow(Icons.Outlined.Event, stringResource(R.string.select_weekend), dayLabel(day, today)) { onPick(day) }
        }
        BatchEdit.nextWeek(today).let { day ->
            SheetRow(Icons.Outlined.Event, stringResource(R.string.select_next_week), dayLabel(day, today)) { onPick(day) }
        }
        SheetRow(Icons.Outlined.Event, stringResource(R.string.decision_pick_date)) {
            showDatePicker(context, today.plusDays(1)) { picked -> TodoDates.parseDate(picked)?.let(onPick) }
        }
        SheetNote(R.string.select_date_note)
    }
}

@Composable
private fun SheetNote(text: Int) {
    Text(
        text = stringResource(text),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
    )
}

@Composable
private fun MoreSheet(
    open: List<TaskItem>,
    settings: AppSettings,
    onClaim: (() -> Unit)?,
    onSomeday: () -> Unit,
    onSkip: () -> Unit,
    onCancel: () -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
) {
    val today = LocalDate.now()
    StepSheet(title = null, onDismiss = onDismiss) {
        if (onClaim != null) SheetRow(Icons.Outlined.PersonAdd, stringResource(R.string.claim_take), onClick = onClaim)
        if (settings.enableTasksPluginSupport && open.isNotEmpty()) {
            // Someday would end the repetition of a repeating task.
            if (open.all { it.todo.recurrence.isNullOrBlank() }) {
                SheetRow(Icons.Outlined.Bedtime, stringResource(R.string.decision_someday), somedayLabel(settings.somedayMonths), onClick = onSomeday)
            }
            if (open.all { SkipRepetition.target(it.todo, today) != null }) {
                SheetRow(Icons.Outlined.EventRepeat, stringResource(R.string.skip_repetition), onClick = onSkip)
            }
        }
        if (open.isNotEmpty()) SheetRow(Icons.Outlined.Block, stringResource(R.string.cancel_task), onClick = onCancel)
        SheetRow(Icons.Outlined.Delete, stringResource(R.string.decision_delete), color = MaterialTheme.colorScheme.error, onClick = onDelete)
    }
}

/** Asks before tasks are completed or given up; once for all when [openSubtasks] would be left behind. */
@Composable
private fun EndDialog(title: String, confirm: Int, openSubtasks: Int, note: Int?, onAnswer: (withSubtasks: Boolean) -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = title) },
        text = if (openSubtasks == 0 && note == null) null else {
            {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (note != null) Text(text = stringResource(note))
                    if (openSubtasks > 0) Text(text = pluralStringResource(R.plurals.complete_open_subtasks, openSubtasks, openSubtasks))
                }
            }
        },
        confirmButton = {
            Column(modifier = Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                if (openSubtasks > 0) {
                    Button(onClick = { onAnswer(true) }, modifier = Modifier.fillMaxWidth()) {
                        Text(text = stringResource(R.string.select_with_subtasks), textAlign = TextAlign.Center)
                    }
                    OutlinedButton(onClick = { onAnswer(false) }, modifier = Modifier.fillMaxWidth()) {
                        Text(text = stringResource(R.string.select_only_selected), textAlign = TextAlign.Center)
                    }
                } else {
                    Button(onClick = { onAnswer(false) }, modifier = Modifier.fillMaxWidth()) { Text(text = stringResource(confirm)) }
                }
                TextButton(onClick = onDismiss) { Text(text = stringResource(R.string.action_cancel)) }
            }
        },
    )
}

@Composable
private fun TagsSheet(items: List<TaskItem>, fileRepository: FileRepository, onApply: (BatchChange.Tags) -> Unit, onDismiss: () -> Unit) {
    val uris = remember(items) { items.map { it.listUri }.distinct() }
    val definitions = rememberTagDefinitions(fileRepository, uris)
    val groups = remember(definitions) { BatchEdit.mergedGroups(definitions.values) }
    // What was tapped: on or off for all; the rest stays as each task has it.
    var changes by remember { mutableStateOf<Map<TagTerm, Boolean>>(emptyMap()) }

    fun stateOf(term: TagTerm): Boolean? = changes[term] ?: items.count { TagText.hasTerm(it.todo.text, term) }.let {
        when (it) {
            0 -> false
            items.size -> true
            else -> null
        }
    }

    fun tap(group: TagGroup, term: TagTerm) {
        val on = stateOf(term) != true
        val others = if (on && group.exclusive) group.terms.filter { it != term }.associateWith { false } else emptyMap()
        changes = changes + others + (term to on)
    }

    StepSheet(R.string.select_tags, onDismiss) {
        if (groups.isEmpty()) {
            SheetNote(R.string.select_tags_none)
            return@StepSheet
        }
        Column(modifier = Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
            groups.forEach { group ->
                val icon = TagDisplay.iconFor(group)
                MetaRow(label = group.name) {
                    group.terms.forEach { term ->
                        val state = stateOf(term)
                        FilterChip(
                            selected = state != false,
                            onClick = { tap(group, term) },
                            label = { Text(text = "$icon ${term.label}", maxLines = 1) },
                            leadingIcon = if (state == false) null else {
                                {
                                    Icon(
                                        imageVector = if (state == true) Icons.Filled.Check else Icons.Filled.Remove,
                                        contentDescription = null,
                                        modifier = Modifier.size(FilterChipDefaults.IconSize),
                                    )
                                }
                            },
                        )
                    }
                }
            }
        }
        if (groups.any { group -> group.terms.any { stateOf(it) == null } }) SheetNote(R.string.select_tags_note)
        Button(
            onClick = {
                val add = groups.flatMap { group -> group.terms.filter { changes[it] == true }.map { group to it } }
                onApply(BatchChange.Tags(add, changes.filterValues { !it }.keys.toList()))
            },
            enabled = changes.isNotEmpty(),
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
        ) { Text(text = stringResource(R.string.select_tags_apply)) }
    }
}

@Composable
private fun ListSheet(
    items: List<TaskItem>,
    settings: AppSettings,
    fileRepository: FileRepository,
    onChoose: (Category) -> Unit,
    onDismiss: () -> Unit,
) {
    val lists by produceState<List<Category>?>(null) {
        val markers = settings.toTaskMarkers()
        value = fileRepository.getIndexedCategories(markers).ifEmpty { fileRepository.getCategories(markers).getOrNull().orEmpty() }
    }
    // The only list all of them are in is no target.
    val from = items.map { it.listUri }.distinct().singleOrNull()
    StepSheet(R.string.select_list_title, onDismiss) {
        val known = lists
        if (known == null) {
            TodosianLoadingIndicator(modifier = Modifier.align(Alignment.CenterHorizontally).padding(vertical = 24.dp))
        } else {
            ListBrowser(
                vaults = rememberVaults(),
                lists = known.filter { it.uri != from },
                startFrom = known.firstOrNull { it.uri == from },
                onChoose = onChoose,
                modifier = Modifier.heightIn(max = 440.dp),
            )
        }
    }
}
