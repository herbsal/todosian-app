package com.isotjs.todosian.ui.components

import android.net.Uri
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusEvent
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import com.isotjs.todosian.R
import com.isotjs.todosian.data.model.Category
import com.isotjs.todosian.data.model.Todo
import com.isotjs.todosian.data.settings.AppSettings
import com.isotjs.todosian.data.settings.AppSettingsRepository
import com.isotjs.todosian.ui.preview.ShowInNoteButton
import com.isotjs.todosian.utils.MarkdownParser
import com.isotjs.todosian.utils.ParentTagChange
import com.isotjs.todosian.utils.RelatedMoves
import com.isotjs.todosian.utils.SubtaskPlan
import com.isotjs.todosian.utils.TagDefinitions
import com.isotjs.todosian.utils.TagDisplay
import com.isotjs.todosian.utils.TagDisplaySettings
import com.isotjs.todosian.utils.TagText
import com.isotjs.todosian.utils.TaskAction
import com.isotjs.todosian.utils.TaskMarkers
import com.isotjs.todosian.utils.TaskTree
import com.isotjs.todosian.utils.toMeta
import kotlin.math.abs
import kotlinx.coroutines.launch

/** A task as it was edited, with what its subtasks and the task above should do. */
internal class TaskEdit(
    val text: String,
    val meta: MarkdownParser.TasksMeta,
    val moves: RelatedMoves,
    /** Set when the open subtasks follow the task's new tags. */
    val tagChange: ParentTagChange?,
    /** The list the task goes to once it is written; null where it stays. */
    val moveTo: Category? = null,
) {
    /**
     * The task as it stands in the [written] lines of its note [source], to choose its place in the
     * list it goes to; null where it stays. [todo] is the task before it was edited.
     */
    fun placed(source: Uri, todo: Todo, written: List<String>, markers: TaskMarkers): PlacedTask? {
        val target = moveTo ?: return null
        val todos = MarkdownParser.parse(written, markers)
        val task = todos.filter { it.text == text }.minByOrNull { abs(it.lineIndex - todo.lineIndex) }
            ?: todos.firstOrNull { it.lineIndex == todo.lineIndex }
            ?: return null
        return PlacedTask(source, target.uri, task.lineIndex, written[task.lineIndex], targetName = target.displayName)
    }
}

/**
 * The text of a task being edited. Its tags of the tag note show as tiles, so the [field] has only
 * the other words; in [text] each tag stays where it is in the note.
 */
@Stable
private class EditedText(initial: String, private var definitions: TagDefinitions) {
    var text by mutableStateOf(initial)
        private set
    var field by mutableStateOf(TextFieldValue())
        private set
    private var tags = emptyList<String>()

    init {
        setText(initial)
    }

    /** A new whole text, e.g. with a tag set or taken off. */
    fun setText(full: String, cursor: Int = full.length) {
        val split = TagText.split(full, cursor, definitions)
        text = full
        tags = split.tags
        if (split.words != field.text) field = TextFieldValue(split.words, TextRange(split.cursor))
    }

    fun type(value: TextFieldValue) {
        val ended = endsTypedWord(field.text, value)
        text = TagText.withWords(text, field.text, value.text, tags, definitions)
        field = value
        // A tag typed with # moves to its tile once its word ends.
        if (ended) settle()
    }

    /** Tags typed into the field move to their tiles. */
    fun settle() {
        if (TagText.tagsIn(field.text).any { definitions.termFor(it) != null }) {
            setText(TagText.join(field.text, tags), field.selection.end)
        }
    }

    fun applyDefinitions(read: TagDefinitions) {
        if (read == definitions) return
        definitions = read
        setText(text)
    }
}

/**
 * Edits [todo] over whatever is on screen, in the same sheet as "Add task": its words, list, dates
 * and tags. It starts without the keyboard, and closing it with changes asks first.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TaskEditSheet(
    /** The task as it is now; its line tells where it sits in [tree]. */
    todo: Todo,
    tree: TaskTree?,
    definitions: TagDefinitions,
    settings: AppSettings,
    appSettingsRepository: AppSettingsRepository,
    /** The open subtasks a change of tags is about. */
    affected: (ParentTagChange) -> List<Todo>,
    onDismiss: () -> Unit,
    onSave: (TaskEdit) -> Unit,
    /** Skips or gives up the task as it is in its note; null where it differs from it. */
    onAction: ((TaskAction) -> Unit)? = null,
    /** Where the task is, to choose what it waits for; null hides that. */
    place: TaskPlaceInVault? = null,
    /** The name of the list the task is in, to move it to another one; null (or no [place]) hides that. */
    listName: String? = null,
    onShowNote: (() -> Unit)? = null,
    /** Opens the subtasks with the task as it is edited so far. */
    onSubtasks: ((TaskEdit) -> Unit)? = null,
    /** Told whether something was changed that is not saved. */
    onChanged: (Boolean) -> Unit = {},
) {
    val scope = rememberCoroutineScope()
    val draft = remember { EditedText(todo.text, definitions) }
    val text = draft.text
    var meta by remember { mutableStateOf(todo.toMeta()) }
    var moves by remember { mutableStateOf(RelatedMoves()) }
    var moveTo by remember { mutableStateOf<Category?>(null) }
    var askTagChange by remember { mutableStateOf<ParentTagChange?>(null) }
    var askDiscard by remember { mutableStateOf(false) }
    var discardRequested by remember { mutableStateOf(false) }
    var closing by remember { mutableStateOf(false) }
    LaunchedEffect(definitions) { draft.applyDefinitions(definitions) }

    val changed = text.trim() != todo.text.trim() || meta != todo.toMeta() || moveTo != null
    SideEffect { onChanged(changed) }

    // Changes are not dropped by a swipe, a tap beside the sheet or Back: first ask.
    val confirmClose by rememberUpdatedState { value: SheetValue ->
        if (value == SheetValue.Hidden && changed && !closing) {
            // Only noted here: the question comes once the sheet is back up (see AskWhenSheetIsUp).
            if (!askDiscard) discardRequested = true
            false
        } else {
            true
        }
    }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true, confirmValueChange = { confirmClose(it) })

    fun close(then: () -> Unit) {
        closing = true
        scope.launch { sheetState.hide() }.invokeOnCompletion { then() }
    }

    fun edited(change: ParentTagChange? = null) = TaskEdit(text.trim(), meta, moves, change, moveTo)

    fun save(change: ParentTagChange?) {
        val edit = edited(change)
        close { onSave(edit) }
    }

    askTagChange?.let { change ->
        SubtaskTagChangeDialog(
            title = TagDisplay.split(text, definitions, TagDisplaySettings()).title,
            change = change,
            affected = affected(change),
            onAnswer = { follow ->
                askTagChange = null
                save(change.takeIf { follow })
            },
            onDismiss = { askTagChange = null },
        )
    }
    AskWhenSheetIsUp(sheetState, discardRequested) {
        discardRequested = false
        askDiscard = true
    }
    if (askDiscard) {
        DiscardDraftDialog(
            onDiscard = {
                askDiscard = false
                close(onDismiss)
            },
            onKeep = { askDiscard = false },
        )
    }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        KeyboardFirstBackHandler()
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .windowInsetsPadding(WindowInsets.ime)
                .padding(bottom = 16.dp)
                .verticalScroll(rememberScrollState())
                .clearFocusOnTap(),
        ) {
            EditedTextField(
                draft = draft,
                definitions = definitions,
                settings = settings,
                appSettingsRepository = appSettingsRepository,
                onClose = { if (changed) askDiscard = true else close(onDismiss) },
                onShowNote = onShowNote,
                subtasks = tree?.openSubtasksOf(todo).orEmpty().size,
                onSubtasks = onSubtasks?.takeIf { !todo.isDone }?.let { open -> { open(edited()) } },
            )
            if (place != null && listName != null) {
                Spacer(modifier = Modifier.height(8.dp))
                MoveToList(place, listName, moveTo, settings) { moveTo = it }
            }
            Spacer(modifier = Modifier.height(12.dp))
            TaskFieldTiles(
                settings = settings,
                definitions = definitions,
                text = text,
                onTextChange = { draft.setText(it) },
                meta = meta,
                onMetaChange = { meta = it },
                todo = todo,
                place = place,
            )
            if (!definitions.isEmpty && !todo.isDone) {
                ClaimButton(text = text, definitions = definitions, onTextChange = { draft.setText(it) })
            }
            if (settings.enableTasksPluginSupport) {
                RoutineHistoryCard(todo = todo, tree = tree, meta = meta, onMetaChange = { meta = it }, settings = settings)
                DateCheckHints(
                    meta = meta,
                    onMetaChange = { meta = it },
                    todo = todo,
                    tree = tree,
                    parent = tree?.parentOf(todo),
                    moves = moves,
                    onMovesChange = { moves = it },
                )
            }
            TaskSheetFooter(
                saveEnabled = text.isNotBlank(),
                onSave = {
                    // Its subtasks may be meant to follow, e.g. to another person.
                    val change = SubtaskPlan.tagChange(todo.text, text, definitions, SubtaskPlan.decodeChoices(settings.subtaskTagChoices))
                        ?.takeIf { affected(it).isNotEmpty() }
                    if (change != null) askTagChange = change else save(null)
                },
            ) {
                if (onAction != null) {
                    TaskEndActions(
                        todo = todo,
                        tree = tree,
                        enableTasksPlugin = settings.enableTasksPluginSupport,
                        enabled = !changed,
                        onAction = { action -> close { onAction(action) } },
                    )
                }
            }
        }
    }
}

/** The title and the words of the task, with the round buttons on the field. */
@Composable
private fun EditedTextField(
    draft: EditedText,
    definitions: TagDefinitions,
    settings: AppSettings,
    appSettingsRepository: AppSettingsRepository,
    onClose: () -> Unit,
    onShowNote: (() -> Unit)?,
    subtasks: Int,
    onSubtasks: (() -> Unit)?,
) {
    val scope = rememberCoroutineScope()
    val intoView = remember { BringIntoViewRequester() }
    var focused by remember { mutableStateOf(false) }
    val aiCleanup = rememberAiCleanupState<String>()
    val aiTags = remember { AiTagIdeasState() }
    val aiShown = aiCleanupShown(settings)
    // The AI answers later: by then the tag note may have been read again.
    val currentDefinitions by rememberUpdatedState(definitions)
    FieldWithEdgeButtons(
        title = { TaskSheetTitle(stringResource(R.string.category_edit_todo_title), onClose) },
        buttons = {
            if (onShowNote != null) ShowInNoteButton(onClick = onShowNote)
            if (aiShown) {
                AiCleanupButton(
                    state = aiCleanup,
                    settings = settings,
                    appSettingsRepository = appSettingsRepository,
                    // Without the tags: they are beside the words and stay as they are.
                    prepare = draft::settle,
                    currentText = { draft.field.text },
                    snapshot = { draft.text },
                    onCleaned = { cleaned -> draft.type(TextFieldValue(cleaned, TextRange(cleaned.length))) },
                    markers = settings.toTaskMarkers(),
                    onAnswered = { aiTags.ask(draft.text, currentDefinitions) },
                )
            }
            if (onSubtasks != null) SubtasksButton(count = subtasks, enabled = draft.text.isNotBlank(), onClick = onSubtasks)
        },
    ) {
        OutlinedTextField(
            value = draft.field,
            onValueChange = { draft.type(oneLineValue(it)) },
            maxLines = TaskTextField.MAX_LINES,
            keyboardOptions = TaskTextField.keyboardOptions,
            label = { Text(text = stringResource(R.string.category_edit_todo_hint)) },
            modifier = Modifier
                .fillMaxWidth()
                .bringIntoViewRequester(intoView)
                .onFocusEvent {
                    if (it.isFocused) scope.launch { intoView.bringIntoView() } else if (focused) draft.settle()
                    focused = it.isFocused
                },
        )
    }
    AiCleanupNotice(state = aiCleanup, currentText = draft.field.text, snapshot = draft.text, onRestore = { draft.setText(it) })
    AiTagIdeas(aiTags, draft.text, definitions) { tagged ->
        aiCleanup.taken(draft.text)
        draft.setText(tagged)
    }
}

/** The list the task is in; choosing another one moves it there when it is saved. */
@Composable
private fun MoveToList(place: TaskPlaceInVault, listName: String, moveTo: Category?, settings: AppSettings, onMoveTo: (Category?) -> Unit) {
    val lists by produceState(emptyList<Category>(), place.noteUri) {
        value = place.fileRepository.getIndexedCategories(settings.toTaskMarkers())
    }
    val vaults = rememberVaults()
    val own = lists.firstOrNull { it.uri == place.noteUri }
    var pickedVault by remember { mutableStateOf<Uri?>(null) }
    val vault = pickedVault ?: own?.vault
    TaskTargetPicker(
        // The vault is known once the lists are read; until then the default one would show.
        vaults = if (own == null) emptyList() else vaults,
        vault = vault,
        onVaultChange = { picked ->
            pickedVault = picked
            val there = lists.filter { it.vault == picked }
            onMoveTo(if (picked == own?.vault) null else inboxOf(there) ?: there.firstOrNull())
        },
        lists = if (vaults.size > 1 && vault != null) lists.filter { it.vault == vault } else lists,
        target = moveTo ?: own,
        recognized = false,
        chosen = false,
        onChoose = { chosen -> onMoveTo(chosen.takeIf { it.uri != place.noteUri }) },
        onIgnore = {},
        fallbackLabel = listName,
    )
}
