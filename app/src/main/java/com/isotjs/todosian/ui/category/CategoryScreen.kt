package com.isotjs.todosian.ui.category

import com.isotjs.todosian.utils.TagDisplaySettings
import java.time.LocalDateTime
import com.isotjs.todosian.utils.NaturalDates
import android.net.Uri
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import com.isotjs.todosian.ui.components.rememberVaults
import com.isotjs.todosian.ui.components.ListBrowser
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SegmentedButton
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Article
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.Checklist
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusEvent
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.isotjs.todosian.R
import com.isotjs.todosian.ui.components.UndoSnackbarEffect
import com.isotjs.todosian.ui.preview.NotePreviewSheet
import com.isotjs.todosian.ui.preview.ShowInNoteButton
import com.isotjs.todosian.data.FileRepository
import com.isotjs.todosian.data.model.Todo
import com.isotjs.todosian.data.settings.AppSettingsRepository
import com.isotjs.todosian.data.settings.NewTodoFilePosition
import com.isotjs.todosian.data.settings.TodoGrouping
import com.isotjs.todosian.data.VaultSync
import com.isotjs.todosian.ui.components.FilterEmptyText
import com.isotjs.todosian.ui.components.TaskFilterBar
import com.isotjs.todosian.ui.components.rememberFilterBar
import com.isotjs.todosian.ui.components.rememberSavedViews
import com.isotjs.todosian.utils.FilterSelection
import com.isotjs.todosian.utils.FilterTask
import com.isotjs.todosian.utils.SavedViews
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.isotjs.todosian.ui.components.TagQuickPicker
import com.isotjs.todosian.ui.components.AiCleanupButton
import com.isotjs.todosian.ui.components.AiCleanupNotice
import com.isotjs.todosian.ui.components.AiCleanupState
import com.isotjs.todosian.ui.components.RecognitionToggle
import com.isotjs.todosian.ui.components.EdgeFieldMinHeight
import com.isotjs.todosian.ui.components.EdgeFieldTrailingSpace
import com.isotjs.todosian.ui.components.FieldWithEdgeButtons
import com.isotjs.todosian.ui.components.aiCleanupShown
import com.isotjs.todosian.ui.components.keepsRecognized
import com.isotjs.todosian.ui.components.RecognizedDateChip
import com.isotjs.todosian.ui.components.RecognizedTagChips
import com.isotjs.todosian.ui.components.fieldValueFor
import com.isotjs.todosian.ui.components.tagsSetIn
import com.isotjs.todosian.ui.components.TagSettleEffect
import com.isotjs.todosian.ui.components.clearFocusOnTap
import com.isotjs.todosian.ui.components.KeyboardFirstBackHandler
import com.isotjs.todosian.ui.components.AddTaskSheet
import com.isotjs.todosian.data.model.Category
import androidx.compose.runtime.produceState
import com.isotjs.todosian.ui.components.endsTypedWord
import com.isotjs.todosian.ui.components.oneLineValue
import com.isotjs.todosian.ui.components.settleTags
import com.isotjs.todosian.utils.TagRecognition
import com.isotjs.todosian.utils.TagText
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.runtime.SideEffect
import androidx.compose.material3.SheetValue
import com.isotjs.todosian.ui.components.TaskInputRecognizer
import com.isotjs.todosian.ui.components.applyRecognizedDate
import com.isotjs.todosian.ui.components.TaskTextField
import com.isotjs.todosian.ui.components.TasksMetaEditor
import com.isotjs.todosian.ui.components.TodoRow
import com.isotjs.todosian.ui.components.TodoSortMenu
import com.isotjs.todosian.ui.components.groupedRowShape
import com.isotjs.todosian.utils.TodoSorting
import com.isotjs.todosian.ui.components.TodoSheetMode
import com.isotjs.todosian.ui.components.TodosianDimens
import com.isotjs.todosian.ui.components.TodosianEmptyState
import com.isotjs.todosian.ui.components.TodosianLoadingIndicator
import com.isotjs.todosian.ui.components.TodosianPullToRefreshBox
import com.isotjs.todosian.ui.components.TodosianSectionHeader
import com.isotjs.todosian.ui.components.todosianFabShape
import com.isotjs.todosian.utils.MarkdownParser
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import java.time.LocalDate
import com.isotjs.todosian.ui.components.TaskRecognition
import com.isotjs.todosian.ui.components.protectedWords

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun CategoryScreen(
    fileRepository: FileRepository,
    appSettingsRepository: AppSettingsRepository,
    categoryUri: Uri,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    autoOpenAddTodo: Boolean = false,
    initialAddText: String = "",
    /** The text of a task to open for editing at once (tapped in the widget), with its line as a hint. */
    editTodoText: String? = null,
    editTodoLine: Int = -1,
    /** The encoded [FilterSelection] of the tab the list was opened from. */
    initialFilter: String = "",
) {
    val viewModel: CategoryViewModel = viewModel(
        factory = CategoryViewModelFactory(
            fileRepository = fileRepository,
            categoryUri = categoryUri,
            appSettingsRepository = appSettingsRepository,
        ),
    )
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    // The note may have changed while the app was away (widget toggle, Obsidian edit, sync);
    // re-read the file whenever the screen becomes visible again.
    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(lifecycleOwner, viewModel) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            viewModel.refreshFromDisk(showLoading = false)
        }
    }

    val settings by appSettingsRepository.settings.collectAsStateWithLifecycle(
        initialValue = remember { appSettingsRepository.current },
    )

    val tagDisplay = remember(settings.tagDisplay) { TagDisplaySettings.decode(settings.tagDisplay) }

    val resources = LocalResources.current
    val snackbarHostState = remember { SnackbarHostState() }
    UndoSnackbarEffect(snackbarHostState, fileRepository) { viewModel.refreshFromDisk(showLoading = false) }
    LaunchedEffect(viewModel) {
        viewModel.events.collectLatest { event ->
            when (event) {
                is CategoryViewModel.Event.ShowMessage -> {
                    snackbarHostState.showSnackbar(resources.getString(event.messageResId))
                }
            }
        }
    }

    val scope = rememberCoroutineScope()
    // A draft with changes is not dropped by a swipe, a tap beside the sheet or Back: first ask.
    var askDiscardDraft by remember { mutableStateOf(false) }
    var draftChanged by remember { mutableStateOf(false) }
    var closingSheet by remember { mutableStateOf(false) }
    val todoSheetState = rememberModalBottomSheetState(
        skipPartiallyExpanded = true,
        confirmValueChange = { value ->
            if (value == SheetValue.Hidden && draftChanged && !closingSheet) {
                askDiscardDraft = true
                false
            } else {
                true
            }
        },
    )
    val moveSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var sheetMode by remember { mutableStateOf<TodoSheetMode?>(null) }
    var sheetText by remember { mutableStateOf("") }
    var sheetMeta by remember { mutableStateOf(MarkdownParser.TasksMeta()) }
    var sheetParentTodo by remember { mutableStateOf<Todo?>(null) }
    var sheetFirstStep by remember { mutableStateOf<String?>(null) }
    var deleteTodoTarget by remember { mutableStateOf<Todo?>(null) }
    var deleteTodoHasSubtasks by remember { mutableStateOf(false) }
    var moveTodoTarget by remember { mutableStateOf<Todo?>(null) }
    var showCopyOption by remember { mutableStateOf(false) }
    fun openEdit(todo: Todo) {
        sheetMode = TodoSheetMode.Edit(todo)
        sheetText = todo.text
        sheetMeta = MarkdownParser.TasksMeta(
            dueDate = todo.dueDate,
            startDate = todo.startDate,
            scheduledDate = todo.scheduledDate,
            completionDate = todo.completionDate,
            createdDate = todo.createdDate,
            priority = todo.priority,
            recurrence = todo.recurrence,
            onCompletion = todo.onCompletion,
            reminder = todo.reminder,
        )
    }
    // A task tapped in the widget opens for editing once the list is read: found by its line and text.
    var openedFromWidget by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(uiState.activeTodos, uiState.completedTodos, editTodoText) {
        val wanted = editTodoText ?: return@LaunchedEffect
        if (openedFromWidget) return@LaunchedEffect
        val todos = uiState.activeTodos + uiState.completedTodos
        val todo = todos.firstOrNull { it.lineIndex == editTodoLine && it.text == wanted }
            ?: todos.firstOrNull { it.text == wanted }
            ?: return@LaunchedEffect
        openedFromWidget = true
        openEdit(todo)
    }
    // What the sheet held when it opened, to tell whether the draft has changed since.
    val sheetOpened = remember(sheetMode) { Triple(sheetText, sheetMeta, sheetFirstStep) }
    val changed = sheetMode != null && (
        Triple(sheetText, sheetMeta, sheetFirstStep) != sheetOpened ||
            ((sheetMode == TodoSheetMode.Add || sheetMode == TodoSheetMode.AddSubtask) && sheetText.isNotBlank())
        )
    SideEffect { draftChanged = changed }
    val closeSheet: () -> Unit = {
        closingSheet = false
        sheetMode = null
        sheetText = ""
        sheetMeta = MarkdownParser.TasksMeta()
        sheetParentTodo = null
        sheetFirstStep = null
    }
    if (askDiscardDraft) {
        AlertDialog(
            onDismissRequest = { askDiscardDraft = false },
            title = { Text(text = stringResource(R.string.category_discard_draft_title)) },
            text = { Text(text = stringResource(R.string.category_discard_draft_message)) },
            confirmButton = {
                TextButton(onClick = {
                    askDiscardDraft = false
                    scope.launch {
                        closingSheet = true
                        todoSheetState.hide()
                        closeSheet()
                    }
                }) { Text(text = stringResource(R.string.category_discard_draft_discard)) }
            },
            dismissButton = {
                TextButton(onClick = { askDiscardDraft = false }) {
                    Text(text = stringResource(R.string.category_discard_draft_keep))
                }
            },
        )
    }

    // New tasks: the same "Add task" sheet as everywhere, with this list chosen and changeable.
    var addTaskText by remember { mutableStateOf<String?>(null) }
    // A task shown in its note; while it is being edited, above the sheet, so the draft stays.
    var previewTodo by remember { mutableStateOf<Todo?>(null) }
    var autoOpenedAddTodo by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (autoOpenAddTodo && !autoOpenedAddTodo) {
            autoOpenedAddTodo = true
            addTaskText = initialAddText
        }
    }
    // Read ahead while the sheet is closed, so it opens with the right vault and list right away.
    val addTaskLists by produceState(emptyList<Category>(), addTaskText != null, uiState.isLoading) {
        val needed = if (addTaskText != null) value.isEmpty() else !uiState.isLoading
        if (needed) {
            value = fileRepository.getIndexedCategories(settings.toTaskMarkers()).ifEmpty {
                fileRepository.getCategories(settings.toTaskMarkers()).getOrNull().orEmpty()
            }
        }
    }
    addTaskText?.let { initialText ->
        AddTaskSheet(
            categories = addTaskLists,
            settings = settings,
            fileRepository = fileRepository,
            appSettingsRepository = appSettingsRepository,
            initialListUri = categoryUri,
            initialListName = uiState.title.ifBlank { null },
            initialText = initialText,
            onDismiss = { addTaskText = null },
            onSaved = { listName ->
                addTaskText = null
                viewModel.refreshFromDisk(showLoading = false)
                if (listName != uiState.title.substringAfterLast('/')) {
                    scope.launch { snackbarHostState.showSnackbar(resources.getString(R.string.quick_add_saved, listName)) }
                }
            },
            onFailed = {
                scope.launch { snackbarHostState.showSnackbar(resources.getString(R.string.quick_add_failed)) }
            },
        )
    }

    if (sheetMode != null) {
        ModalBottomSheet(
            onDismissRequest = {
                sheetMode = null
                sheetText = ""
                sheetMeta = MarkdownParser.TasksMeta()
                sheetParentTodo = null
                sheetFirstStep = null
            },
            sheetState = todoSheetState,
        ) {
            KeyboardFirstBackHandler()
            val scrollState = rememberScrollState()
            var ignoreDateInText by remember(sheetMode) { mutableStateOf(false) }
            var ignoredTags by remember(sheetMode) { mutableStateOf(emptySet<String>()) }
            // Words that finished tag words were turned into, to bring them back when a tag is removed.
            var replacedWords by remember(sheetMode) { mutableStateOf(emptyMap<String, String>()) }
            var sheetField by remember(sheetMode) { mutableStateOf(TextFieldValue()) }
            var wordTyped by remember(sheetMode) { mutableStateOf(false) }
            var fieldFocused by remember(sheetMode) { mutableStateOf(false) }
            val aiCleanup = remember(sheetMode) { AiCleanupState() }
            val aiShown = aiCleanupShown(settings)
            val isNewTask = sheetMode == TodoSheetMode.Add || sheetMode == TodoSheetMode.AddSubtask
            // C2 and tag recognition: "morgen 17 Uhr", "5 Minuten", "Michael" in a new task's words.
            val recognition = remember(sheetText, isNewTask, ignoreDateInText, ignoredTags, settings.tagRecognition, uiState.tagDefinitions) {
                TaskInputRecognizer.recognize(
                    text = sheetText,
                    definitions = uiState.tagDefinitions,
                    recognizeTagsAndLists = isNewTask && settings.tagRecognition,
                    ignoreDate = !isNewTask || ignoreDateInText,
                    ignoredTags = ignoredTags,
                )
            }
            val applyDate: (String, MarkdownParser.TasksMeta) -> Pair<String, MarkdownParser.TasksMeta> = { text, meta ->
                if (!isNewTask) {
                    text to meta
                } else {
                    TaskInputRecognizer.build(
                        recognition = if (text == sheetText) recognition else TaskInputRecognizer.recognize(
                            text = text,
                            definitions = uiState.tagDefinitions,
                            recognizeTagsAndLists = settings.tagRecognition,
                            ignoreDate = ignoreDateInText,
                            ignoredTags = ignoredTags,
                        ),
                        meta = meta,
                        removeWords = settings.tagRecognitionRemoveWords,
                        tasksPlugin = settings.enableTasksPluginSupport,
                        markers = settings.toTaskMarkers(),
                    )
                }
            }
            val todoTextBringIntoView = remember { BringIntoViewRequester() }
            val recurrenceBringIntoView = remember { BringIntoViewRequester() }
            val titleRes = when (sheetMode) {
                TodoSheetMode.Add -> R.string.category_add_todo_title
                is TodoSheetMode.Edit -> R.string.category_edit_todo_title
                TodoSheetMode.AddSubtask -> R.string.category_add_subtask_title
                null -> R.string.category_add_todo_title
            }

            val hintRes = when (sheetMode) {
                TodoSheetMode.Add -> R.string.category_add_todo_hint
                is TodoSheetMode.Edit -> R.string.category_edit_todo_hint
                TodoSheetMode.AddSubtask -> R.string.category_add_subtask_hint
                null -> R.string.category_add_todo_hint
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .windowInsetsPadding(WindowInsets.ime)
                    .padding(bottom = 16.dp)
                    .verticalScroll(scrollState)
                    .clearFocusOnTap(),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = stringResource(titleRes),
                        style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.weight(1f),
                    )
                    (sheetMode as? TodoSheetMode.Edit)?.let { edit ->
                        ShowInNoteButton(onClick = { previewTodo = edit.todo })
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
                // Tag recognition always for a new task, as in quick capture: it also switches
                // the list words. The AI cleanup also when editing an existing task.
                val hasEdgeButtons = isNewTask || aiShown
                FieldWithEdgeButtons(
                    buttons = {
                        if (isNewTask) {
                            RecognitionToggle(
                                enabled = settings.tagRecognition,
                                onToggle = { appSettingsRepository.setTagRecognition(!settings.tagRecognition) },
                            )
                        }
                        if (aiShown) {
                            val recognizeWords: (String, LocalDateTime) -> TaskRecognition = { words, now ->
                                TaskInputRecognizer.recognize(
                                    text = words,
                                    definitions = uiState.tagDefinitions,
                                    recognizeTagsAndLists = isNewTask && settings.tagRecognition,
                                    ignoreDate = !isNewTask || ignoreDateInText,
                                    ignoredTags = ignoredTags,
                                    now = now,
                                )
                            }
                            AiCleanupButton(
                                state = aiCleanup,
                                settings = settings,
                                appSettingsRepository = appSettingsRepository,
                                currentText = { sheetText },
                                onCleaned = { cleaned ->
                                    sheetField = TextFieldValue(cleaned, TextRange(cleaned.length))
                                    sheetText = cleaned
                                },
                                markers = settings.toTaskMarkers(),
                                protect = { words -> protectedWords(words, recognizeWords) },
                                verify = { original, cleaned -> keepsRecognized(original, cleaned, recognizeWords) },
                            )
                        }
                    },
                ) {
                OutlinedTextField(
                    value = fieldValueFor(sheetField, sheetText),
                    onValueChange = { typed ->
                        val value = oneLineValue(typed)
                        if (value.text != sheetText) wordTyped = endsTypedWord(sheetText, value)
                        sheetField = value
                        sheetText = value.text
                    },
                    maxLines = TaskTextField.MAX_LINES,
                    keyboardOptions = TaskTextField.keyboardOptions,
                    label = { Text(text = stringResource(hintRes)) },
                    trailingIcon = if (hasEdgeButtons) {
                        { EdgeFieldTrailingSpace() }
                    } else {
                        null
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(if (hasEdgeButtons) Modifier.heightIn(min = EdgeFieldMinHeight) else Modifier)
                        .bringIntoViewRequester(todoTextBringIntoView)
                        .onFocusEvent { focusState ->
                            if (focusState.isFocused) {
                                scope.launch { todoTextBringIntoView.bringIntoView() }
                            } else if (fieldFocused && isNewTask && settings.tagRecognition) {
                                // Leaving the field: the last tag words (also dictated ones) become tags.
                                settleTags(fieldValueFor(sheetField, sheetText), uiState.tagDefinitions, ignoredTags, settings.tagRecognitionRemoveWords, all = true)
                                    ?.let { (value, replaced) ->
                                        replacedWords = replacedWords + replaced
                                        sheetField = value
                                        sheetText = value.text
                                    }
                            }
                            fieldFocused = focusState.isFocused
                        },
                )
                }
                AiCleanupNotice(
                    state = aiCleanup,
                    currentText = sheetText,
                    onUndo = { original ->
                        sheetField = TextFieldValue(original, TextRange(original.length))
                        sheetText = original
                    },
                )
                // Finished tag words typed on the keyboard turn into the tag: "5 Minuten " → "#5min ".
                TagSettleEffect(
                    value = fieldValueFor(sheetField, sheetText),
                    wordTyped = wordTyped,
                    enabled = isNewTask && settings.tagRecognition,
                    definitions = uiState.tagDefinitions,
                    ignoredTags = ignoredTags,
                    removeWords = settings.tagRecognitionRemoveWords,
                    onSettled = { value, replaced ->
                        replacedWords = replacedWords + replaced
                        wordTyped = false
                        sheetField = value
                        sheetText = value.text
                    },
                )

                // C2: "morgen 17 Uhr ..." becomes ⏰ / 📅 on save; the chip shows it and can turn it off.
                val dateMatch = recognition.date
                if (dateMatch != null) {
                    Spacer(modifier = Modifier.height(8.dp))
                    RecognizedDateChip(match = dateMatch, onIgnore = { ignoreDateInText = true })
                }
                // The task's tags with their symbol: those set in the text and those still in words.
                val tagsSet = if (isNewTask) tagsSetIn(sheetText, uiState.tagDefinitions) else emptyList()
                if (recognition.tags.isNotEmpty() || tagsSet.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    RecognizedTagChips(
                        hits = recognition.tags,
                        onRemove = { hit -> ignoredTags = ignoredTags + hit.term.primaryTag },
                        set = tagsSet,
                        onRemoveSet = { _, term ->
                            val tag = term.tags.firstOrNull { TagText.tagsIn(sheetText).any { t -> t.equals(it, ignoreCase = true) } } ?: term.primaryTag
                            ignoredTags = ignoredTags + term.primaryTag
                            sheetText = TagRecognition.unsettle(sheetText, tag, replacedWords[tag])
                        },
                    )
                }

                // U1: an optional small first step, saved as a subtask with its own ⏰.
                if (sheetMode == TodoSheetMode.Add) {
                    val firstStep = sheetFirstStep
                    if (firstStep == null) {
                        TextButton(onClick = { sheetFirstStep = "" }) {
                            Text(text = stringResource(R.string.category_first_step_add))
                        }
                    } else {
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedTextField(
                            value = firstStep,
                            onValueChange = { sheetFirstStep = TaskTextField.oneLine(it) },
                            maxLines = TaskTextField.MAX_LINES,
                            keyboardOptions = TaskTextField.keyboardOptions,
                            label = { Text(text = stringResource(R.string.category_first_step)) },
                            placeholder = { Text(text = stringResource(R.string.category_first_step_hint)) },
                            modifier = Modifier.fillMaxWidth(),
                        )
                        val stepMatch = remember(firstStep) { NaturalDates.find(firstStep, LocalDateTime.now()) }
                        if (stepMatch != null) {
                            Spacer(modifier = Modifier.height(8.dp))
                            RecognizedDateChip(match = stepMatch, onIgnore = null)
                        }
                    }
                }

                if (!uiState.tagDefinitions.isEmpty) {
                    Spacer(modifier = Modifier.height(8.dp))
                    TagQuickPicker(
                        definitions = uiState.tagDefinitions,
                        text = sheetText,
                        onTextChange = { sheetText = it },
                        recognized = recognition.tags,
                        onOverride = { hit -> ignoredTags = ignoredTags + hit.term.primaryTag },
                    )
                }

                if (settings.enableTasksPluginSupport) {
                    Spacer(modifier = Modifier.height(12.dp))
                    // A date recognized in the words shows in the date rows right away. Changing a row
                    // takes it over: its words leave the text and the rows hold the date from then on.
                    val recognizedDate = recognition.date
                    val shownMeta = if (recognizedDate == null) sheetMeta else {
                        applyRecognizedDate(recognizedDate, sheetText, sheetMeta, tasksPlugin = true, markers = settings.toTaskMarkers()).second
                    }
                    TasksMetaEditor(
                        mode = sheetMode,
                        meta = shownMeta,
                        onMetaChange = { changed ->
                            if (recognizedDate != null) sheetText = recognizedDate.text
                            sheetMeta = changed
                        },
                        useEmojisInUi = settings.tasksPluginUseEmojisInUi,
                        modifier = Modifier
                            .bringIntoViewRequester(recurrenceBringIntoView)
                            .onFocusEvent { focusState ->
                                if (focusState.isFocused) {
                                    scope.launch { recurrenceBringIntoView.bringIntoView() }
                                }
                            },
                    )
                }
                Spacer(modifier = Modifier.height(16.dp))
                Row(
                    horizontalArrangement = Arrangement.End,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    TextButton(
                        onClick = {
                            scope.launch {
                                closingSheet = true
                                todoSheetState.hide()
                                closeSheet()
                            }
                        },
                    ) {
                        Text(text = stringResource(R.string.action_cancel))
                    }
                    TextButton(
                        onClick = {
                            when (val mode = sheetMode) {
                                TodoSheetMode.Add -> {
                                    val (text, meta) = applyDate(sheetText, sheetMeta)
                                    val step = sheetFirstStep?.trim()?.takeIf { it.isNotEmpty() }
                                    val (stepText, stepMeta) = step?.let { raw ->
                                        applyRecognizedDate(
                                            NaturalDates.find(raw, LocalDateTime.now()),
                                            raw,
                                            MarkdownParser.TasksMeta(createdDate = meta.createdDate),
                                            settings.enableTasksPluginSupport,
                                            settings.toTaskMarkers(),
                                        )
                                    } ?: (null to null)
                                    viewModel.addTodo(
                                        text = text,
                                        meta = if (settings.enableTasksPluginSupport) meta else null,
                                        enableTasksPluginSupport = settings.enableTasksPluginSupport,
                                        addAtStart = settings.newTodoFilePosition == NewTodoFilePosition.TOP,
                                        firstStep = stepText,
                                        firstStepMeta = if (settings.enableTasksPluginSupport) stepMeta else null,
                                    )
                                }

                                is TodoSheetMode.Edit -> viewModel.editTodo(
                                    todo = mode.todo,
                                    newText = sheetText,
                                    meta = if (settings.enableTasksPluginSupport) sheetMeta else null,
                                    enableTasksPluginSupport = settings.enableTasksPluginSupport,
                                )

                                TodoSheetMode.AddSubtask -> {
                                    val parent = sheetParentTodo
                                    if (parent != null) {
                                        val (text, meta) = applyDate(sheetText, sheetMeta)
                                        viewModel.addSubTodo(
                                            parent = parent,
                                            text = text,
                                            meta = if (settings.enableTasksPluginSupport) meta else null,
                                            enableTasksPluginSupport = settings.enableTasksPluginSupport,
                                        )
                                    }
                                }

                                null -> Unit
                            }
                            scope.launch {
                                closingSheet = true
                                todoSheetState.hide()
                                closeSheet()
                            }
                        },
                        enabled = sheetText.trim().isNotEmpty(),
                    ) {
                        Text(text = stringResource(R.string.action_save))
                    }
                }
            }
        }
    }

    if (deleteTodoTarget != null) {
        val deleteBodyRes = if (deleteTodoHasSubtasks) {
            R.string.category_delete_todo_body_with_subtasks
        } else {
            R.string.category_delete_todo_body
        }
        AlertDialog(
            onDismissRequest = { deleteTodoTarget = null },
            title = { Text(text = stringResource(R.string.category_delete_todo_title)) },
            text = { Text(text = stringResource(deleteBodyRes)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        val target = deleteTodoTarget
                        if (target != null) {
                            viewModel.deleteTodo(target)
                        }
                        deleteTodoTarget = null
                        deleteTodoHasSubtasks = false
                    },
                ) {
                    Text(text = stringResource(R.string.category_delete_todo_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    deleteTodoTarget = null
                    deleteTodoHasSubtasks = false
                }) {
                    Text(text = stringResource(R.string.action_cancel))
                }
            },
        )
    }

    if (moveTodoTarget != null) {
        LaunchedEffect(moveTodoTarget) {
            viewModel.loadMoveTargets()
        }
        ModalBottomSheet(
            onDismissRequest = {
                moveTodoTarget = null
                showCopyOption = false
            },
            sheetState = moveSheetState,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 16.dp),
            ) {
                Text(
                    text = stringResource(R.string.category_move_title),
                    style = MaterialTheme.typography.titleLarge,
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = stringResource(R.string.category_move_body),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(16.dp))

                val targets = uiState.moveTargets
                when {
                    targets == null -> {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 24.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            TodosianLoadingIndicator()
                        }
                    }

                    targets.isEmpty() -> {
                        Text(
                            text = stringResource(R.string.category_move_empty),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    else -> {
                        // Move or copy, then the target list, chosen folder by folder.
                        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                            listOf(false to R.string.category_move_mode_move, true to R.string.category_move_mode_copy)
                                .forEachIndexed { index, (copy, label) ->
                                    SegmentedButton(
                                        selected = showCopyOption == copy,
                                        onClick = { showCopyOption = copy },
                                        shape = SegmentedButtonDefaults.itemShape(index = index, count = 2),
                                    ) { Text(text = stringResource(label)) }
                                }
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        ListBrowser(
                            vaults = rememberVaults(),
                            lists = targets.map { it.category },
                            startFrom = uiState.moveFrom,
                            onChoose = { list ->
                                val todo = moveTodoTarget
                                if (todo != null) {
                                    if (showCopyOption) viewModel.copyTodo(todo, list.uri) else viewModel.moveTodo(todo, list.uri)
                                }
                                moveTodoTarget = null
                                showCopyOption = false
                            },
                            modifier = Modifier.heightIn(max = 440.dp),
                        )
                    }
                }
            }
        }
    }

    var showPreview by remember { mutableStateOf(false) }
    if (showPreview || previewTodo != null) {
        NotePreviewSheet(
            noteUri = categoryUri,
            todo = previewTodo,
            markers = settings.toTaskMarkers(),
            onDismiss = {
                showPreview = false
                previewTodo = null
            },
            onObsidianMissing = {
                scope.launch { snackbarHostState.showSnackbar(resources.getString(R.string.preview_obsidian_missing)) }
            },
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = uiState.title,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.cd_navigate_back),
                        )
                    }
                },
                actions = {
                    // The whole note, rendered, with a way into Obsidian.
                    IconButton(onClick = { showPreview = true }) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Article,
                            contentDescription = stringResource(R.string.preview_show_note),
                        )
                    }
                    TodoSortMenu(
                        sort = settings.todoSort,
                        sortGroup = settings.todoSortGroup,
                        groupNames = uiState.tagDefinitions.groups.mapNotNull { group -> group.name.takeIf { group.terms.isNotEmpty() } },
                        onSelect = { sort, group ->
                            if (group != null) appSettingsRepository.setTodoSortGroup(group)
                            appSettingsRepository.setTodoSort(sort)
                        },
                    )
                },
            )
        },
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { addTaskText = "" },
                shape = todosianFabShape(),
                // See HomeScreen: concave shadow tessellation freezes the RenderThread.
                elevation = FloatingActionButtonDefaults.elevation(
                    defaultElevation = 0.dp,
                    pressedElevation = 0.dp,
                    focusedElevation = 0.dp,
                    hoveredElevation = 0.dp,
                ),
            ) {
                Icon(
                    imageVector = Icons.Filled.Add,
                    contentDescription = stringResource(R.string.cd_add_todo),
                )
            }
        },
        modifier = modifier.fillMaxSize(),
    ) { padding ->
        val anyTodos = uiState.activeTodos.isNotEmpty() || uiState.completedTodos.isNotEmpty()
        var filter by rememberSaveable { mutableStateOf(initialFilter) }
        val selection = remember(filter) { FilterSelection.decode(filter) }
        // Where the list lies, for views limited to a folder.
        val context = LocalContext.current
        val noteInfo by produceState<Pair<Uri, String>?>(null, categoryUri) {
            value = withContext(Dispatchers.IO) { runCatching { VaultSync.get(context).noteInfo(categoryUri) }.getOrNull() }
        }
        val listVault = noteInfo?.first?.toString()
        val listPath = noteInfo?.second
        val (allViews, reloadViews) = rememberSavedViews(fileRepository, categoryUri)
        // The views of the list's vault, and the one chosen in the tab before if another vault defines it.
        val shownViews = remember(allViews, listVault, selection.viewKey) {
            val own = SavedViews.forVault(allViews, listVault)
            val chosen = SavedViews.forVault(allViews, shownVault = null).filter { FilterSelection.viewKeyOf(it) == selection.viewKey }
            own + chosen.filter { view -> own.none { FilterSelection.viewKeyOf(it) == selection.viewKey } }
        }
        val filterTasks = remember(uiState.activeTodos, uiState.completedTodos, uiState.tagDefinitions, listVault, listPath) {
            (uiState.activeTodos + uiState.completedTodos).map { FilterTask(it.text, uiState.tagDefinitions, listVault, listPath) }
        }
        val listDefinitions = remember(uiState.tagDefinitions) { listOf(uiState.tagDefinitions) }
        val filterBar = rememberFilterBar(filterTasks, listDefinitions, shownViews, settings.filterBar, selection)
        val filteredActiveTodos = remember(uiState.activeTodos, filterBar.filter, listVault, listPath) {
            uiState.activeTodos.filter { filterBar.filter.matches(it.text, listVault, listPath) }
        }
        val filteredCompletedTodos = remember(uiState.completedTodos, filterBar.filter, listVault, listPath) {
            uiState.completedTodos.filter { filterBar.filter.matches(it.text, listVault, listPath) }
        }
        TodosianPullToRefreshBox(
            isRefreshing = uiState.isRefreshing,
            onRefresh = { viewModel.refreshFromDisk(pullRefresh = true) },
            enabled = !uiState.isLoading,
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = TodosianDimens.ScreenHorizontalPadding),
        ) {
            if (uiState.isLoading) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    TodosianLoadingIndicator()
                }
            } else if (!anyTodos) {
                LazyColumn(modifier = Modifier.fillMaxSize()) {
                    item {
                        TodosianEmptyState(
                            icon = Icons.Outlined.Checklist,
                            title = stringResource(R.string.category_empty_title),
                            subtitle = stringResource(R.string.category_empty_subtitle),
                            modifier = Modifier.fillParentMaxSize(),
                        )
                    }
                }
            } else {
                val sortKey = Triple(settings.todoSort, settings.todoSortGroup, uiState.tagDefinitions)
                val sortedActiveTodos = remember(filteredActiveTodos, sortKey) {
                    TodoSorting.sort(filteredActiveTodos, settings.todoSort, settings.todoSortGroup, uiState.tagDefinitions)
                }
                val sortedCompletedTodos = remember(filteredCompletedTodos, sortKey) {
                    TodoSorting.sort(filteredCompletedTodos, settings.todoSort, settings.todoSortGroup, uiState.tagDefinitions)
                }
                val sortedAllTodos = remember(filteredActiveTodos, filteredCompletedTodos, sortKey) {
                    TodoSorting.sort(
                        filteredActiveTodos + filteredCompletedTodos,
                        settings.todoSort,
                        settings.todoSortGroup,
                        uiState.tagDefinitions,
                    )
                }

                Column(modifier = Modifier.fillMaxSize()) {
                    TaskFilterBar(
                        model = filterBar,
                        tasks = filterTasks,
                        selection = selection,
                        onSelectionChange = { filter = it.encode() },
                        fileRepository = fileRepository,
                        views = shownViews,
                        shownVault = listVault,
                        onViewSaved = reloadViews,
                    )
                    LazyColumn(modifier = Modifier.weight(1f).fillMaxWidth()) {
                        if (filterBar.filter.isActive && sortedAllTodos.isEmpty()) {
                            item(key = "tag_filter_empty") { FilterEmptyText() }
                        }
                        if (settings.todoGrouping == TodoGrouping.FILE_ORDER) {
                            itemsIndexed(
                                items = sortedAllTodos,
                                key = { _, todo -> todo.id },
                            ) { index, todo ->
                                TodoRow(
                                    todo = todo,
                                    enableTasksPluginSupport = settings.enableTasksPluginSupport,
                                    useEmojisInUi = settings.tasksPluginUseEmojisInUi,
                                    showSubtaskButton = settings.enableSubtasks,
                                    tagDefinitions = uiState.tagDefinitions,
                                    tagDisplay = tagDisplay,
                                    shape = groupedRowShape(index, sortedAllTodos.size),
                                    showDivider = index > 0,
                                    onToggle = { viewModel.toggleTodo(todo, settings.enableTasksPluginSupport) },
                                    onEdit = { openEdit(todo) },
                                    onShowNote = { previewTodo = todo },
                                    onAddSubtask = {
                                        sheetMode = TodoSheetMode.AddSubtask
                                        sheetParentTodo = todo
                                        sheetText = ""
                                        sheetMeta = if (settings.enableTasksPluginSupport) {
                                            MarkdownParser.TasksMeta(createdDate = LocalDate.now().toString())
                                        } else {
                                            MarkdownParser.TasksMeta()
                                        }
                                    },
                                    onRequestDelete = {
                                        deleteTodoTarget = todo
                                        deleteTodoHasSubtasks = MarkdownParser.hasSubtasks(uiState.lines, todo.lineIndex)
                                    },
                                    onRequestMove = { moveTodoTarget = todo },
                                    modifier = Modifier.animateItem(
                                        fadeInSpec = tween(durationMillis = 180),
                                        placementSpec = spring(
                                            stiffness = Spring.StiffnessMediumLow,
                                        ),
                                        fadeOutSpec = tween(durationMillis = 160),
                                    ),
                                )
                            }
                            item { Spacer(modifier = Modifier.height(12.dp)) }
                            item { Spacer(modifier = Modifier.height(96.dp)) }
                            return@LazyColumn
                        }

                        if (sortedActiveTodos.isNotEmpty()) {
                            item { TodosianSectionHeader(text = stringResource(R.string.category_section_count, stringResource(R.string.category_active), sortedActiveTodos.size)) }
                            itemsIndexed(
                                items = sortedActiveTodos,
                                key = { _, todo -> todo.id },
                            ) { index, todo ->
                                TodoRow(
                                    todo = todo,
                                    enableTasksPluginSupport = settings.enableTasksPluginSupport,
                                    useEmojisInUi = settings.tasksPluginUseEmojisInUi,
                                    showSubtaskButton = settings.enableSubtasks,
                                    tagDefinitions = uiState.tagDefinitions,
                                    tagDisplay = tagDisplay,
                                    shape = groupedRowShape(index, sortedActiveTodos.size),
                                    showDivider = index > 0,
                                    onToggle = { viewModel.toggleTodo(todo, settings.enableTasksPluginSupport) },
                                    onEdit = { openEdit(todo) },
                                    onShowNote = { previewTodo = todo },
                                    onAddSubtask = {
                                        sheetMode = TodoSheetMode.AddSubtask
                                        sheetParentTodo = todo
                                        sheetText = ""
                                        sheetMeta = if (settings.enableTasksPluginSupport) {
                                            MarkdownParser.TasksMeta(createdDate = LocalDate.now().toString())
                                        } else {
                                            MarkdownParser.TasksMeta()
                                        }
                                    },
                                    onRequestDelete = {
                                        deleteTodoTarget = todo
                                        deleteTodoHasSubtasks = MarkdownParser.hasSubtasks(uiState.lines, todo.lineIndex)
                                    },
                                    onRequestMove = { moveTodoTarget = todo },
                                    modifier = Modifier.animateItem(
                                        fadeInSpec = tween(durationMillis = 180),
                                        placementSpec = spring(
                                            stiffness = Spring.StiffnessMediumLow,
                                        ),
                                        fadeOutSpec = tween(durationMillis = 160),
                                    ),
                                )
                            }
                            item { Spacer(modifier = Modifier.height(12.dp)) }
                        }

                        if (sortedCompletedTodos.isNotEmpty()) {
                            item { TodosianSectionHeader(text = stringResource(R.string.category_section_count, stringResource(R.string.category_completed), sortedCompletedTodos.size)) }
                            itemsIndexed(
                                items = sortedCompletedTodos,
                                key = { _, todo -> todo.id },
                            ) { index, todo ->
                                TodoRow(
                                    todo = todo,
                                    enableTasksPluginSupport = settings.enableTasksPluginSupport,
                                    useEmojisInUi = settings.tasksPluginUseEmojisInUi,
                                    showSubtaskButton = settings.enableSubtasks,
                                    tagDefinitions = uiState.tagDefinitions,
                                    tagDisplay = tagDisplay,
                                    shape = groupedRowShape(index, sortedCompletedTodos.size),
                                    showDivider = index > 0,
                                    onToggle = { viewModel.toggleTodo(todo, settings.enableTasksPluginSupport) },
                                    onEdit = { openEdit(todo) },
                                    onShowNote = { previewTodo = todo },
                                    onAddSubtask = {
                                        sheetMode = TodoSheetMode.AddSubtask
                                        sheetParentTodo = todo
                                        sheetText = ""
                                        sheetMeta = if (settings.enableTasksPluginSupport) {
                                            MarkdownParser.TasksMeta(createdDate = LocalDate.now().toString())
                                        } else {
                                            MarkdownParser.TasksMeta()
                                        }
                                    },
                                    onRequestDelete = {
                                        deleteTodoTarget = todo
                                        deleteTodoHasSubtasks = MarkdownParser.hasSubtasks(uiState.lines, todo.lineIndex)
                                    },
                                    onRequestMove = { moveTodoTarget = todo },
                                    modifier = Modifier.animateItem(
                                        fadeInSpec = tween(durationMillis = 180),
                                        placementSpec = spring(
                                            stiffness = Spring.StiffnessMediumLow,
                                        ),
                                        fadeOutSpec = tween(durationMillis = 160),
                                    ),
                                )
                            }
                            item { Spacer(modifier = Modifier.height(12.dp)) }
                        }

                        item { Spacer(modifier = Modifier.height(96.dp)) }
                    }
                }
            }
        }
    }
}

private class CategoryViewModelFactory(
    private val fileRepository: FileRepository,
    private val categoryUri: Uri,
    private val appSettingsRepository: AppSettingsRepository,
) : ViewModelProvider.Factory {
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(CategoryViewModel::class.java)) {
            @Suppress("UNCHECKED_CAST")
            return CategoryViewModel(fileRepository, categoryUri, appSettingsRepository) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class")
    }
}
