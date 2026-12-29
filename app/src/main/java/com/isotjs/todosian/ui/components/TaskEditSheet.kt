package com.isotjs.todosian.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusEvent
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.isotjs.todosian.R
import com.isotjs.todosian.data.model.Todo
import com.isotjs.todosian.data.settings.AppSettings
import com.isotjs.todosian.data.settings.AppSettingsRepository
import com.isotjs.todosian.utils.MarkdownParser
import com.isotjs.todosian.utils.ParentTagChange
import com.isotjs.todosian.utils.RelatedMoves
import com.isotjs.todosian.utils.SubtaskPlan
import com.isotjs.todosian.utils.TagDefinitions
import com.isotjs.todosian.utils.TagDisplay
import com.isotjs.todosian.utils.TagDisplaySettings
import com.isotjs.todosian.utils.TaskAction
import com.isotjs.todosian.utils.TaskTree
import com.isotjs.todosian.utils.toMeta
import kotlinx.coroutines.launch

/** A task as it was edited, with what its subtasks and the task above should do. */
internal class TaskEdit(
    val text: String,
    val meta: MarkdownParser.TasksMeta,
    val moves: RelatedMoves,
    /** Set when the open subtasks follow the task's new tags. */
    val tagChange: ParentTagChange?,
)

/** Edits [todo] over whatever is on screen: its text, tags, dates and reminder. */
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
) {
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var text by remember { mutableStateOf(todo.text) }
    var meta by remember { mutableStateOf(todo.toMeta()) }
    var moves by remember { mutableStateOf(RelatedMoves()) }
    var askTagChange by remember { mutableStateOf<ParentTagChange?>(null) }

    fun close(then: () -> Unit) {
        scope.launch { sheetState.hide() }.invokeOnCompletion { then() }
    }

    fun save(change: ParentTagChange?) = close { onSave(TaskEdit(text.trim(), meta, moves, change)) }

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

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        KeyboardFirstBackHandler()
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .windowInsetsPadding(WindowInsets.ime)
                .padding(bottom = 16.dp)
                .verticalScroll(rememberScrollState()),
        ) {
            TaskEditFields(
                text = text,
                onTextChange = { text = it },
                meta = meta,
                onMetaChange = { meta = it },
                moves = moves,
                onMovesChange = { moves = it },
                todo = todo,
                tree = tree,
                definitions = definitions,
                settings = settings,
                appSettingsRepository = appSettingsRepository,
                place = place,
            )
            if (onAction != null) {
                TaskEndActions(
                    todo = todo,
                    tree = tree,
                    enableTasksPlugin = settings.enableTasksPluginSupport,
                    enabled = text == todo.text && meta == todo.toMeta(),
                    onAction = { action -> close { onAction(action) } },
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
            Spacer(modifier = Modifier.height(16.dp))
            Row(
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                TextButton(onClick = { close(onDismiss) }) { Text(text = stringResource(R.string.action_cancel)) }
                TextButton(
                    onClick = {
                        val change = SubtaskPlan.tagChange(todo.text, text, definitions, SubtaskPlan.decodeChoices(settings.subtaskTagChoices))
                            ?.takeIf { affected(it).isNotEmpty() }
                        if (change != null) askTagChange = change else save(null)
                    },
                    enabled = text.isNotBlank(),
                ) { Text(text = stringResource(R.string.action_save)) }
            }
        }
    }
}

/** The title and fields to edit a task: its text, the tags of its vault, dates and what they mean for related tasks. */
@Composable
internal fun TaskEditFields(
    text: String,
    onTextChange: (String) -> Unit,
    meta: MarkdownParser.TasksMeta,
    onMetaChange: (MarkdownParser.TasksMeta) -> Unit,
    moves: RelatedMoves,
    onMovesChange: (RelatedMoves) -> Unit,
    todo: Todo?,
    tree: TaskTree?,
    definitions: TagDefinitions,
    settings: AppSettings,
    appSettingsRepository: AppSettingsRepository,
    /** More buttons on the text field, before and after the one for the AI. */
    buttonsBefore: @Composable () -> Unit = {},
    buttonsAfter: @Composable () -> Unit = {},
    /** Where the task is, to choose what it waits for; null hides that. */
    place: TaskPlaceInVault? = null,
) {
    val scope = rememberCoroutineScope()
    val textIntoView = remember { BringIntoViewRequester() }
    val metaIntoView = remember { BringIntoViewRequester() }
    // The AI answers later: by then the text may be another one.
    val currentText by rememberUpdatedState(text)
    val changeText by rememberUpdatedState(onTextChange)
    val aiCleanup = rememberAiCleanupState<String>()
    val aiTags = remember { AiTagIdeasState() }
    val aiShown = aiCleanupShown(settings)
    FieldWithEdgeButtons(
        title = { Text(text = stringResource(R.string.category_edit_todo_title), style = MaterialTheme.typography.titleLarge) },
        buttons = {
            buttonsBefore()
            if (aiShown) {
                AiCleanupButton(
                    state = aiCleanup,
                    settings = settings,
                    appSettingsRepository = appSettingsRepository,
                    currentText = { currentText },
                    snapshot = { currentText },
                    onCleaned = { changeText(it) },
                    markers = settings.toTaskMarkers(),
                    onAnswered = { cleaned -> aiTags.ask(cleaned ?: currentText, definitions) },
                )
            }
            buttonsAfter()
        },
    ) {
        OutlinedTextField(
            value = text,
            onValueChange = { onTextChange(TaskTextField.oneLine(it)) },
            maxLines = TaskTextField.MAX_LINES,
            keyboardOptions = TaskTextField.keyboardOptions,
            label = { Text(text = stringResource(R.string.category_edit_todo_hint)) },
            modifier = Modifier
                .fillMaxWidth()
                .bringIntoViewRequester(textIntoView)
                .onFocusEvent { if (it.isFocused) scope.launch { textIntoView.bringIntoView() } },
        )
    }
    AiCleanupNotice(state = aiCleanup, currentText = text, snapshot = text, onRestore = onTextChange)
    AiTagIdeas(aiTags, text, definitions) { tagged ->
        aiCleanup.taken(text)
        onTextChange(tagged)
    }
    if (!definitions.isEmpty) {
        Spacer(modifier = Modifier.height(8.dp))
        TagQuickPicker(definitions = definitions, text = text, onTextChange = onTextChange)
        if (todo?.isDone == false) ClaimButton(text = text, definitions = definitions, onTextChange = onTextChange)
    }
    if (settings.enableTasksPluginSupport) {
        Spacer(modifier = Modifier.height(12.dp))
        TasksMetaEditor(
            mode = todo?.let { TodoSheetMode.Edit(it) },
            meta = meta,
            onMetaChange = onMetaChange,
            useEmojisInUi = settings.tasksPluginUseEmojisInUi,
            modifier = Modifier
                .bringIntoViewRequester(metaIntoView)
                .onFocusEvent { if (it.isFocused) scope.launch { metaIntoView.bringIntoView() } },
        )
        if (place != null && todo?.isDone != true) {
            WaitForEditor(place = place, todo = todo, meta = meta, onMetaChange = onMetaChange, settings = settings)
        }
        RoutineHistoryCard(todo = todo, tree = tree, meta = meta, onMetaChange = onMetaChange, settings = settings)
        DateCheckHints(
            meta = meta,
            onMetaChange = onMetaChange,
            todo = todo,
            tree = tree,
            parent = todo?.let { tree?.parentOf(it) },
            moves = moves,
            onMovesChange = onMovesChange,
        )
    }
}
