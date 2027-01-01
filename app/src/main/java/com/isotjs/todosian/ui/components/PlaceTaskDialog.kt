package com.isotjs.todosian.ui.components

import androidx.annotation.StringRes
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.CheckBoxOutlineBlank
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.isotjs.todosian.R
import com.isotjs.todosian.TodosianApplication
import com.isotjs.todosian.data.FileRepository
import com.isotjs.todosian.data.NoteChangedException
import com.isotjs.todosian.data.TodoLineChangedException
import com.isotjs.todosian.data.undo.UndoKind
import com.isotjs.todosian.data.undo.recordUndo
import com.isotjs.todosian.utils.BatchEdit
import com.isotjs.todosian.utils.CutLinks
import com.isotjs.todosian.utils.MarkdownParser
import com.isotjs.todosian.utils.NoteBlockKind
import com.isotjs.todosian.utils.NotePlaces
import com.isotjs.todosian.utils.TagDisplay
import com.isotjs.todosian.utils.TagDisplaySettings
import com.isotjs.todosian.utils.TaskMarkers
import com.isotjs.todosian.utils.TaskPlace
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import android.content.res.Resources
import android.net.Uri
import androidx.compose.ui.platform.LocalResources
import com.isotjs.todosian.data.settings.AppSettings

/** The task as its card shows it, or several as one, and the note to put it in. */
private class PlaceTaskContent(
    val state: PlaceTaskState,
    /** The text to name the action in the undo history. */
    val label: String,
    val titles: List<String>,
    val subtasks: Int,
    val hasNotes: Boolean,
)

private const val MAX_TITLES = 5

/** What is placed and how it gets there. */
private interface Placement {
    val staysInNote: Boolean get() = false
    val copy: Boolean get() = false
    val several: Boolean get() = false
    val targetName: String

    suspend fun load(markers: TaskMarkers): Result<PlaceTaskContent>

    /** The links that end when it goes there. */
    suspend fun cutLinks(settings: AppSettings): CutLinks

    suspend fun write(content: PlaceTaskContent, unlink: CutLinks, markers: TaskMarkers): Result<Unit>
}

/**
 * Chooses where a task stands in a note: a tap on a line puts it right below, or it is dragged by
 * its handle. The note is written once the button at the bottom is tapped, and only if it still
 * reads as shown.
 */
@Composable
internal fun PlaceTaskDialog(task: PlacedTask, onDismiss: () -> Unit, onPlaced: () -> Unit) {
    val repository = (LocalContext.current.applicationContext as TodosianApplication).fileRepository
    PlaceDialog(remember(task) { OnePlacement(repository, task) }, onDismiss, onPlaced)
}

/** As [PlaceTaskDialog], for [tasks] that go to another list together. */
@Composable
internal fun PlaceTasksDialog(tasks: PlacedTasks, onDismiss: () -> Unit, onPlaced: () -> Unit) {
    val repository = (LocalContext.current.applicationContext as TodosianApplication).fileRepository
    val resources = LocalResources.current
    PlaceDialog(remember(tasks) { SeveralPlacement(repository, tasks, resources) }, onDismiss, onPlaced)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PlaceDialog(task: Placement, onDismiss: () -> Unit, onPlaced: () -> Unit) {
    val app = LocalContext.current.applicationContext as TodosianApplication
    val scope = rememberCoroutineScope()
    var content by remember { mutableStateOf<PlaceTaskContent?>(null) }
    var message by remember { mutableStateOf<Int?>(null) }
    var attempt by remember { mutableIntStateOf(0) }
    var saving by remember { mutableStateOf(false) }
    var askLinks by remember { mutableStateOf<CutLinks?>(null) }

    LaunchedEffect(task, attempt) {
        content = null
        task.load(app.appSettingsRepository.current.toTaskMarkers())
            .onSuccess { content = it }
            .onFailure {
                message = when {
                    it !is TodoLineChangedException -> R.string.preview_unreadable
                    task.several -> R.string.place_tasks_gone
                    else -> R.string.place_task_gone
                }
            }
    }

    /** [answered]: the links to remove, once asked. */
    fun save(shown: PlaceTaskContent, answered: CutLinks? = null) {
        if (task.staysInNote && shown.state.gap == shown.state.places.current) {
            onDismiss()
            return
        }
        saving = true
        scope.launch {
            val settings = app.appSettingsRepository.current
            if (answered == null && !task.staysInNote) {
                val links = task.cutLinks(settings)
                if (!links.isEmpty) {
                    saving = false
                    askLinks = links
                    return@launch
                }
            }
            val result = withContext(NonCancellable) { task.write(shown, answered ?: CutLinks.NONE, settings.toTaskMarkers()) }
            saving = false
            when (result.exceptionOrNull()) {
                null -> onPlaced()
                is NoteChangedException, is TodoLineChangedException -> {
                    message = R.string.place_task_changed
                    attempt++
                }
                else -> message = R.string.error_write_failed
            }
        }
    }

    askLinks?.let { links ->
        CutLinksDialog(
            links = links,
            onConfirm = {
                askLinks = null
                content?.let { save(it, links) }
            },
            onDismiss = { askLinks = null },
            copy = task.copy,
        )
    }

    Dialog(
        onDismissRequest = { if (!saving) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = {
                        Text(
                            text = if (task.staysInNote) stringResource(R.string.place_task_title) else stringResource(R.string.place_task_target, task.targetName),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    navigationIcon = {
                        IconButton(onClick = onDismiss, enabled = !saving) {
                            if (task.staysInNote) {
                                Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.action_cancel))
                            } else {
                                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.cd_navigate_back))
                            }
                        }
                    },
                )
            },
            bottomBar = {
                content?.let { shown ->
                    Button(
                        onClick = { save(shown) },
                        enabled = !saving,
                        modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(16.dp),
                    ) {
                        Text(
                            text = stringResource(
                                when {
                                    task.staysInNote -> R.string.subtask_plan_done
                                    task.copy -> R.string.place_task_copy_here
                                    else -> R.string.place_task_move_here
                                },
                            ),
                        )
                    }
                }
            },
            modifier = Modifier.fillMaxSize(),
        ) { padding ->
            Column(modifier = Modifier.padding(padding).fillMaxSize()) {
                val shown = content
                Hint(message, if (task.several) R.string.place_tasks_hint else R.string.place_task_hint, showHint = shown != null)
                when {
                    shown != null -> Places(shown, enabled = !saving)
                    message == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { TodosianLoadingIndicator() }
                }
            }
        }
    }
}

@Composable
private fun Hint(@StringRes message: Int?, @StringRes hint: Int, showHint: Boolean) {
    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
        if (message != null) {
            Text(
                text = stringResource(message),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(bottom = 4.dp),
            )
        }
        if (showHint) {
            Text(
                text = stringResource(hint),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun Places(content: PlaceTaskContent, enabled: Boolean) {
    val state = content.state
    val scroll = rememberScrollState()
    val drag = remember(state) { StepDrag(state) }
    drag.ScrollAtTheEdges(scroll)
    val card = remember(state) { BringIntoViewRequester() }
    LaunchedEffect(state, state.gap) {
        // While it is dragged, the list scrolls with the finger.
        if (drag.block.isNotEmpty()) return@LaunchedEffect
        withFrameNanos { }
        card.bringIntoView()
    }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .onGloballyPositioned { drag.viewport = it }
            .verticalScroll(scroll)
            .padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        PlaceTarget(enabled, onClick = state::placeFirst) {
            SmallText(stringResource(R.string.place_task_start), Modifier.padding(vertical = 12.dp))
        }
        if (state.wasFirst) FormerPlace()
        state.order.forEach { id ->
            // Keeps the card, and with it the finger's hold on it, while it changes places.
            key(id) {
                Column(modifier = Modifier.draggedStep(drag, id)) {
                    val row = state.rows[id]
                    if (row == null) {
                        TaskCard(content, drag, Modifier.bringIntoViewRequester(card))
                    } else {
                        PlaceTarget(enabled, onClick = { state.placeBelow(id) }) { BlockContent(row) }
                        if (state.places.current == id.toInt() + 1) FormerPlace()
                    }
                }
            }
        }
    }
}

/** A line of the note; a tap puts the task right below it. */
@Composable
private fun PlaceTarget(enabled: Boolean, onClick: () -> Unit, content: @Composable () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled, onClickLabel = stringResource(R.string.place_task_below), onClick = onClick),
    ) {
        content()
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    }
}

@Composable
private fun BlockContent(row: PlaceRow) {
    val padding = Modifier.padding(vertical = 12.dp)
    when (row.block.kind) {
        NoteBlockKind.HEADING -> Text(text = row.text, style = MaterialTheme.typography.titleMedium, modifier = padding)
        NoteBlockKind.TASK -> Column(modifier = Modifier.padding(vertical = 6.dp)) {
            val level = row.tasks.firstOrNull()?.indentLevel ?: 0
            row.tasks.forEach { task ->
                TaskLine(task.title, task.isDone, Modifier.padding(start = 20.dp * (task.indentLevel - level).coerceIn(0, 3)))
            }
        }
        NoteBlockKind.TABLE -> SmallText(stringResource(R.string.place_task_table), padding)
        NoteBlockKind.CODE -> SmallText(stringResource(R.string.place_task_code), padding)
        NoteBlockKind.COMMENT -> SmallText(stringResource(R.string.place_task_comment), padding)
        NoteBlockKind.LIST_ITEM, NoteBlockKind.TEXT, NoteBlockKind.QUOTE, NoteBlockKind.PROPERTIES -> SmallText(row.text, padding)
    }
}

@Composable
private fun TaskLine(title: String, isDone: Boolean, modifier: Modifier = Modifier) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = modifier.padding(vertical = 6.dp)) {
        Icon(
            imageVector = if (isDone) Icons.Filled.CheckBox else Icons.Filled.CheckBoxOutlineBlank,
            contentDescription = if (isDone) stringResource(R.string.place_task_finished) else null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp),
        )
        Text(
            text = title.ifBlank { stringResource(R.string.notification_task_reminder_untitled) },
            style = MaterialTheme.typography.bodyLarge,
            color = if (isDone) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
            textDecoration = if (isDone) TextDecoration.LineThrough else null,
            modifier = Modifier.padding(start = 12.dp),
        )
    }
}

@Composable
private fun SmallText(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier,
    )
}

/** Always shown, also right above the task: rows that come and go would shake it while it is dragged. */
@Composable
private fun FormerPlace() {
    Text(
        text = stringResource(R.string.place_task_former),
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(8.dp))
            .padding(horizontal = 12.dp, vertical = 4.dp),
    )
}

@Composable
private fun TaskCard(content: PlaceTaskContent, drag: StepDrag, modifier: Modifier) {
    val state = content.state
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .border(2.dp, MaterialTheme.colorScheme.primary, CardDefaults.shape)
            .moveActions(state.canMove(down = false), state.canMove(down = true)) { state.move(PlaceTaskState.TASK, it) },
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = 16.dp)) {
            Column(modifier = Modifier.weight(1f).padding(vertical = 12.dp)) {
                val several = content.titles.size > 1
                if (several) {
                    Text(
                        text = pluralStringResource(R.plurals.tasks_count, content.titles.size, content.titles.size),
                        style = MaterialTheme.typography.titleSmall,
                    )
                }
                content.titles.take(MAX_TITLES).forEach { title ->
                    Text(
                        text = title.ifBlank { stringResource(R.string.notification_task_reminder_untitled) },
                        style = if (several) MaterialTheme.typography.bodyMedium else MaterialTheme.typography.bodyLarge,
                        maxLines = if (several) 1 else Int.MAX_VALUE,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                (content.titles.size - MAX_TITLES).takeIf { it > 0 }?.let { more ->
                    Text(text = stringResource(R.string.subtask_plan_more, more), style = MaterialTheme.typography.bodyMedium)
                }
                val along = when {
                    content.subtasks > 0 && content.hasNotes ->
                        pluralStringResource(R.plurals.place_task_with_subtasks_and_notes, content.subtasks, content.subtasks)
                    content.subtasks > 0 -> pluralStringResource(R.plurals.place_task_with_subtasks, content.subtasks, content.subtasks)
                    content.hasNotes -> stringResource(R.string.place_task_with_notes)
                    else -> null
                }
                if (along != null) Text(text = along, style = MaterialTheme.typography.bodySmall)
            }
            DragHandle(drag, PlaceTaskState.TASK)
        }
    }
}

private class OnePlacement(private val repository: FileRepository, private val task: PlacedTask) : Placement {
    override val staysInNote get() = task.staysInNote
    override val copy get() = task.copy
    override val targetName get() = task.targetName

    override suspend fun load(markers: TaskMarkers): Result<PlaceTaskContent> = runCatching {
        val source = repository.readLines(task.source).getOrThrow()
        val line = MarkdownParser.locateTodoLine(source, task.lineIndex, task.line) ?: throw TodoLineChangedException()
        val target = if (task.staysInNote) source else repository.readLines(task.target).getOrThrow()
        val definitions = repository.getTagDefinitions(task.source)
        val text = MarkdownParser.parse(listOf(source[line]), markers).first().text
        // A copy is the task alone.
        val own = if (task.copy) null else NotePlaces(source, line).taken
        val below = own?.let { source.subList(it.from + 1, it.to) }.orEmpty().filter { it.isNotBlank() }
        PlaceTaskContent(
            state = PlaceTaskState(target, line.takeIf { task.staysInNote }, definitions, markers),
            label = text,
            titles = listOf(TagDisplay.split(text, definitions, TagDisplaySettings()).title),
            subtasks = below.count(MarkdownParser::isTaskLine),
            hasNotes = !below.all(MarkdownParser::isTaskLine),
        )
    }

    override suspend fun cutLinks(settings: AppSettings): CutLinks {
        val todo = MarkdownParser.parse(listOf(task.line), settings.toTaskMarkers()).firstOrNull()?.copy(lineIndex = task.lineIndex)
        return findCutLinks(repository, settings, mapOf(task.source to listOfNotNull(todo)), task.target, task.copy)
    }

    override suspend fun write(content: PlaceTaskContent, unlink: CutLinks, markers: TaskMarkers): Result<Unit> {
        val state = content.state
        val place = TaskPlace(state.lines, state.gap)
        return when {
            task.staysInNote -> recordUndo(UndoKind.MOVE, content.label) {
                repository.updateLines(task.source) { lines -> if (lines == state.lines) state.places.moved(state.gap) else null }
            }.mapCatching { if (it == null) throw NoteChangedException() }
            task.copy -> repository.copyTodoLine(task.source, task.target, task.lineIndex, task.line, place, unlink.moved.flatMapTo(HashSet()) { it.ids })
            else -> recordUndo(UndoKind.MOVE, content.label) {
                if (unlink.isEmpty) repository.moveTodoLine(task.source, task.target, task.lineIndex, task.line, place) else {
                    runCatching {
                        val index = MarkdownParser.locateTodoLine(repository.readLines(task.source).getOrThrow(), task.lineIndex, task.line)
                            ?: throw TodoLineChangedException()
                        repository.checkUnchanged(task.target, place)
                        removeLinks(repository, unlink.moved, markers)
                        // No line was added or removed, but the task's own may read differently now.
                        val line = repository.readLines(task.source).getOrThrow().getOrNull(index) ?: throw TodoLineChangedException()
                        repository.moveTodoLine(task.source, task.target, index, line, place).getOrThrow()
                        removeLinks(repository, unlink.left, markers)
                    }
                }
            }
        }
    }
}

private class SeveralPlacement(
    private val repository: FileRepository,
    private val tasks: PlacedTasks,
    private val resources: Resources,
) : Placement {
    override val several get() = selected.values.sumOf { it.size } > 1
    override val targetName get() = tasks.targetName

    /** Those that are in the list already stay where they are. */
    private val selected = tasks.selected - tasks.target

    override suspend fun load(markers: TaskMarkers): Result<PlaceTaskContent> = runCatching {
        val blocks = selected.flatMap { (uri, todos) ->
            val definitions = repository.getTagDefinitions(uri)
            BatchEdit.take(repository.readLines(uri).getOrThrow(), todos, markers).blocks.map { it to definitions }
        }
        if (blocks.isEmpty()) throw TodoLineChangedException()
        val below = blocks.flatMap { (block, _) -> block.drop(1) }.filter { it.isNotBlank() }
        PlaceTaskContent(
            state = PlaceTaskState(repository.readLines(tasks.target).getOrThrow(), null, repository.getTagDefinitions(tasks.target), markers),
            label = "",
            titles = blocks.map { (block, definitions) ->
                val text = MarkdownParser.parse(block.take(1), markers).firstOrNull()?.text.orEmpty()
                TagDisplay.split(text, definitions, TagDisplaySettings()).title
            },
            subtasks = below.count(MarkdownParser::isTaskLine),
            hasNotes = !below.all(MarkdownParser::isTaskLine),
        )
    }

    override suspend fun cutLinks(settings: AppSettings): CutLinks = findCutLinks(repository, settings, selected, tasks.target)

    override suspend fun write(content: PlaceTaskContent, unlink: CutLinks, markers: TaskMarkers): Result<Unit> {
        val place = TaskPlace(content.state.lines, content.state.gap)
        // The tasks as they read once their links are gone.
        val cut = unlink.moved.associate { (it.waiter.note to BatchEdit.contentOf(it.waiter.todo)) to it.ids }
        val unlinked = selected.mapValues { (uri, todos) ->
            todos.map { todo -> todo.copy(dependsOn = todo.dependsOn - cut[uri.toString() to BatchEdit.contentOf(todo)].orEmpty()) }
        }
        val count = selected.values.sumOf { it.size }
        return recordUndo(UndoKind.MOVE, { moved: Result<Int> -> countLabel(resources, moved.getOrDefault(0), count) }, isBatch = true) {
            runCatching {
                repository.checkUnchanged(tasks.target, place)
                removeLinks(repository, unlink.moved, markers)
                val moved = repository.moveTodos(unlinked, tasks.target, markers, place).getOrThrow()
                if (moved == 0) throw TodoLineChangedException()
                removeLinks(repository, unlink.left, markers)
                moved
            }
        }.map { }
    }
}

/** Before links are removed for a move that would then fail. */
private suspend fun FileRepository.checkUnchanged(note: Uri, place: TaskPlace) {
    if (readLines(note).getOrThrow() != place.lines) throw NoteChangedException()
}
