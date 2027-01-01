package com.isotjs.todosian.ui.components

import android.net.Uri
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.CallSplit
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Icon
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import com.isotjs.todosian.data.VaultSettings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SheetValue
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.flow.first
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.runtime.snapshotFlow
import androidx.compose.material3.SheetState
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusEvent
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.isotjs.todosian.R
import com.isotjs.todosian.data.FileRepository
import com.isotjs.todosian.data.PeopleSettings
import com.isotjs.todosian.data.model.Category
import com.isotjs.todosian.data.settings.AppSettings
import com.isotjs.todosian.data.settings.AppSettingsRepository
import com.isotjs.todosian.data.settings.NewTodoFilePosition
import com.isotjs.todosian.utils.BatchEdit
import com.isotjs.todosian.utils.LinkedTask
import com.isotjs.todosian.utils.MarkdownParser
import com.isotjs.todosian.utils.People
import com.isotjs.todosian.utils.SubtaskEdit
import com.isotjs.todosian.utils.SubtaskPlan
import com.isotjs.todosian.utils.SubtaskWords
import com.isotjs.todosian.utils.TagChipEdit
import com.isotjs.todosian.utils.TagChips
import com.isotjs.todosian.utils.TagDefinitions
import com.isotjs.todosian.utils.TagText
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalDateTime
import com.isotjs.todosian.data.model.linked

/** Name of the list new tasks go to when no list is named or chosen and no default list is set. */
internal const val INBOX_LIST_NAME = "Inbox"

/** Lists by their own name, also when they sit in a subfolder ("Familie/Kinder"). */
internal fun listsByName(categories: List<Category>): Map<String, Category> =
    categories.associateBy { it.pathInVault.substringAfterLast('/') }

internal fun inboxOf(categories: List<Category>): Category? =
    listsByName(categories).entries.firstOrNull { it.key.equals(INBOX_LIST_NAME, ignoreCase = true) }?.value

/** Creates the Inbox in [vault], or in the default vault when null; null when that fails. */
internal suspend fun createInbox(fileRepository: FileRepository, vault: Uri?): Uri? =
    if (vault != null) {
        fileRepository.createCategory(vault, INBOX_LIST_NAME).getOrNull()
    } else {
        fileRepository.createCategoryByName(INBOX_LIST_NAME).getOrNull()
    }

/**
 * "Add task", the same from everywhere: a list, the home screen or the daily focus.
 * With [quickCapture] (⚡ on the home screen, the widget) it starts small: the field, where the
 * task goes and the recognized words. Pulling it up or "All options" shows everything else in the
 * same sheet, so the words, the focus and the keyboard stay; the task still goes to the list
 * chosen for the vault (e.g. this month's) unless another list is chosen or named. The list can be changed here;
 * [initialListUri] is chosen at first (the list it was opened from, named [initialListName]), else a list named in
 * the words, else the vault's list, else "Inbox" (created when missing). The sheet opens over the current screen and leaves it there.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddTaskSheet(
    categories: List<Category>,
    settings: AppSettings,
    fileRepository: FileRepository,
    appSettingsRepository: AppSettingsRepository,
    onDismiss: () -> Unit,
    onSaved: (listName: String) -> Unit,
    onFailed: () -> Unit,
    initialListUri: Uri? = null,
    /** The vault the task goes to at first; null: the vault of [initialListUri], else the default vault. */
    vault: Uri? = null,
    initialListName: String? = null,
    initialText: String = "",
    quickCapture: Boolean = false,
) {
    val scope = rememberCoroutineScope()
    val tasksPlugin = settings.enableTasksPluginSupport
    val markers = remember(settings) { settings.toTaskMarkers() }

    // The words in the field; tags of the tag note show as chips below it.
    val draft = remember { TaskDraft(initialText) }
    val text = draft.text
    var meta by remember {
        mutableStateOf(if (tasksPlugin) MarkdownParser.TasksMeta(createdDate = LocalDate.now().toString()) else MarkdownParser.TasksMeta())
    }
    // Subtasks to save with the task; made when they are first opened or found in the words.
    var subtasks by remember { mutableStateOf<SubtaskPlanState?>(null) }
    var showSubtasks by remember { mutableStateOf(false) }
    // Both wait for the next composition, when the words just changed have been read again.
    var openSubtasks by remember { mutableStateOf(false) }
    var pendingSteps by remember { mutableStateOf(emptyList<String>()) }
    var ignoreDate by remember { mutableStateOf(false) }
    var ignoreList by remember { mutableStateOf(false) }
    var ignoredTags by remember { mutableStateOf(emptySet<String>()) }
    // "Give new tasks to me" (per vault): the tag that is added on saving, unless taken off here.
    var withoutMe by remember { mutableStateOf(false) }
    // Words that tag words were turned into, to bring them back when a tag is removed.
    var replacedWords by remember { mutableStateOf(emptyMap<String, String>()) }
    var wordTyped by remember { mutableStateOf(false) }
    var fieldFocused by remember { mutableStateOf(false) }
    var chosenList by remember { mutableStateOf<Category?>(null) }
    var saving by remember { mutableStateOf(false) }
    var askDiscard by remember { mutableStateOf(false) }
    // The vault to change to, while asking what becomes of the tasks this one waits for.
    var askVault by remember { mutableStateOf<Pair<Uri?, List<LinkedTask>>?>(null) }
    var discardRequested by remember { mutableStateOf(false) }
    var closing by remember { mutableStateOf(false) }
    val focusRequester = remember { FocusRequester() }
    val aiCleanup = rememberAiCleanupState<TaskDraft.Snapshot>()
    val aiTags = remember { AiTagIdeasState() }
    val aiShown = aiCleanupShown(settings)

    // Changes are not dropped by a swipe, a tap beside the sheet or Back: first ask.
    val confirmClose by rememberUpdatedState { value: SheetValue ->
        if (value == SheetValue.Hidden && (draft.text.isNotBlank() || subtasks?.steps?.isNotEmpty() == true) && !closing) {
            // Only noted here: the question comes once the sheet is back up (see AskWhenSheetIsUp).
            if (!askDiscard) discardRequested = true
            false
        } else {
            true
        }
    }
    // Quick capture is small, smaller than the keyboard: slid in on its own, it stopped and was then
    // pushed up a second time by the keyboard. So it starts up already, hidden, and shows once the
    // keyboard starts to come: then it rides up on the keyboard in one move. The full form is tall
    // enough that the keyboard hardly moves it, it slides in as usual.
    val density = LocalDensity.current
    val sheetState = remember {
        SheetState(
            skipPartiallyExpanded = true,
            positionalThreshold = { with(density) { SHEET_POSITIONAL_THRESHOLD.toPx() } },
            velocityThreshold = { with(density) { SHEET_VELOCITY_THRESHOLD.toPx() } },
            initialValue = if (quickCapture) SheetValue.Expanded else SheetValue.Hidden,
            confirmValueChange = { confirmClose(it) },
        )
    }
    var revealed by remember { mutableStateOf(!quickCapture) }
    val sheetAlpha by animateFloatAsState(
        targetValue = if (revealed) 1f else 0f,
        animationSpec = tween(REVEAL_FADE_MS),
        label = "sheetReveal",
    )

    var expanded by remember { mutableStateOf(!quickCapture) }

    // While the lists are still loading, the list it was opened from stands for itself.
    val initialList = remember(categories, initialListUri, initialListName) {
        categories.firstOrNull { it.uri == initialListUri }
            ?: initialListUri?.let { uri -> initialListName?.let { Category(it, uri, 0, 0, 0, 0) } }
    }
    // With several vaults the task goes to one of them, which can be changed here.
    val vaults = rememberVaults()
    var pickedVault by remember { mutableStateOf<Uri?>(null) }
    val currentVault: Uri? = pickedVault ?: vault ?: initialList?.vault ?: vaults.firstOrNull { it.isDefault }?.uri
    val severalVaults = vaults.size > 1
    // Lists named in the words, the Inbox and the list choice come from that vault.
    val vaultLists = remember(categories, currentVault, severalVaults) {
        if (!severalVaults || currentVault == null) categories else categories.filter { it.vault == currentVault }
    }
    val byName = remember(vaultLists) { listsByName(vaultLists) }
    val inbox = remember(vaultLists) { inboxOf(vaultLists) }
    // Another vault chosen: the list the sheet was opened from no longer applies.
    val startList = initialList?.takeIf { pickedVault == null || it.vault == null || it.vault == pickedVault }

    // Quick capture: the list chosen for the vault (e.g. this month's), created when the first task is saved.
    val vaultSettings = VaultSettings.get(LocalContext.current)
    val vaultSettingsVersion by vaultSettings.version.collectAsState()
    val quickPath = remember(quickCapture, currentVault, vaultSettingsVersion) {
        currentVault?.takeIf { quickCapture }?.let { vaultSettings.capturePath(it, LocalDate.now()) }
    }
    val quickList = remember(vaultLists, quickPath, currentVault) {
        quickPath?.let { path -> vaultLists.firstOrNull { it.vault == currentVault && it.pathInVault.equals(path, ignoreCase = true) } }
    }

    // Tags come from the folder of the list the task goes to; the list comes from the words first.
    // The tags last read count from the first frame, so the sheet does not grow while it slides in.
    var definitions by remember {
        val expected = startList ?: quickList ?: inbox ?: vaultLists.firstOrNull()
        mutableStateOf(fileRepository.cachedTagDefinitions(expected?.uri) ?: TagDefinitions.EMPTY)
    }
    val recognition = remember(text, ignoreDate, ignoreList, ignoredTags, chosenList, settings.tagRecognition, definitions, byName) {
        TaskInputRecognizer.recognize(
            text = text,
            definitions = definitions,
            listNames = byName.keys.toList(),
            recognizeTagsAndLists = settings.tagRecognition,
            ignoreDate = ignoreDate,
            ignoreList = ignoreList || chosenList != null,
            ignoredTags = ignoredTags,
        )
    }
    val chosenOrNamed: Category? = chosenList ?: recognition.list?.let { byName[it.name] } ?: startList
    // A quick-capture list that does not exist yet: no list to show, but its path to create on saving.
    val pendingQuickPath = quickPath.takeIf { chosenOrNamed == null && quickList == null }
    val target: Category? = chosenOrNamed ?: quickList ?: (if (pendingQuickPath != null) null else inbox)
    // A list that does not exist yet: any list of the vault stands for it, the tags are per vault.
    val tagsFrom = target?.uri ?: vaultLists.firstOrNull()?.uri
    val cachedDefinitions = remember(tagsFrom) { fileRepository.cachedTagDefinitions(tagsFrom) ?: TagDefinitions.EMPTY }
    val loadedDefinitions by produceState(cachedDefinitions, tagsFrom) {
        value = fileRepository.getTagDefinitions(tagsFrom)
    }
    LaunchedEffect(loadedDefinitions) {
        definitions = loadedDefinitions
        // Tags already in the text (e.g. from quick capture) move to the chips.
        draft.applyDefinitions(loadedDefinitions)
    }
    LaunchedEffect(Unit) {
        // Sheet and keyboard come up together in one move: the cursor is in the field from the first
        // frame, and the sheet rides up on the keyboard instead of being pushed up after it has stopped.
        withFrameNanos { }
        runCatching { focusRequester.requestFocus() }
    }

    /** A new whole text (words and tags), e.g. with tag words turned into tags. */
    fun setText(full: String, cursor: Int = full.length, replaced: Map<String, String> = emptyMap()) {
        replacedWords = replacedWords + replaced
        draft.setText(full, definitions, cursor)
    }

    /** A tag chip was changed or removed. */
    fun applyChip(edit: TagChipEdit) {
        wordTyped = false
        ignoredTags = edit.ignored
        setText(edit.text)
        replacedWords = edit.replaced
    }

    /** Turns all tag words into tags, also the last and the dictated ones. */
    fun settleAllTags() {
        if (!settings.tagRecognition) return
        settleTags(draft.value, definitions, ignoredTags, settings.tagRecognitionRemoveWords, all = true)
            ?.let { (value, replaced) -> setText(value.text, value.selection.end, replaced) }
    }

    fun close() {
        closing = true
        scope.launch { sheetState.hide() }.invokeOnCompletion { onDismiss() }
    }

    // Nobody named: the task is mine where the vault is set so.
    val peopleSettings = PeopleSettings.get(LocalContext.current)
    val autoMe = definitions.me?.takeIf {
        !withoutMe && currentVault != null && peopleSettings.assignsMe(currentVault) &&
            recognition.tags.none { hit -> hit.group.isPerson } && People.assigned(text, definitions).isEmpty()
    }

    /** The task as it would be saved now. */
    fun built(): Pair<String, MarkdownParser.TasksMeta> {
        val (taskText, taskMeta) = TaskInputRecognizer.build(
            recognition = recognition,
            meta = meta,
            removeWords = settings.tagRecognitionRemoveWords,
            tasksPlugin = tasksPlugin,
            markers = markers,
        )
        val claim = if (autoMe == null || taskText.isBlank()) null else People.claim(definitions, replace = false)
        return (claim?.let { BatchEdit.withTags(taskText, it) } ?: taskText) to taskMeta
    }

    /** The subtasks, with the tags and the date the task has now. */
    fun currentSubtasks(): SubtaskPlanState {
        val plan = subtasks ?: SubtaskPlanState(settings).also { subtasks = it }
        val (taskText, taskMeta) = built()
        plan.setParent(taskText, taskMeta.dueDate, definitions)
        return plan
    }

    fun save() {
        if (text.isBlank() || saving) return
        saving = true
        val (taskText, taskMeta) = built()
        val steps = if (subtasks == null) emptyList() else currentSubtasks().edit().steps
        scope.launch {
            val pendingPath = pendingQuickPath
            val targetUri: Uri? = target?.uri
                ?: if (pendingPath != null && currentVault != null) {
                    fileRepository.ensureNote(currentVault, pendingPath).getOrNull()
                } else {
                    createInbox(fileRepository, currentVault.takeIf { severalVaults })
                }
            val listName = target?.pathInVault?.substringAfterLast('/') ?: pendingPath?.substringAfterLast('/') ?: INBOX_LIST_NAME
            val written = targetUri != null && taskText.isNotBlank() && fileRepository.updateLines(targetUri) { lines ->
                val added = MarkdownParser.addTodo(
                    lines = lines,
                    text = taskText,
                    meta = if (tasksPlugin) taskMeta else null,
                    enableTasksPlugin = tasksPlugin,
                    addAtStart = settings.newTodoFilePosition == NewTodoFilePosition.TOP,
                    markers = markers,
                )
                if (steps.isEmpty() || added == lines) return@updateLines added
                val line = added.indices.firstOrNull { it >= lines.size || added[it] != lines[it] } ?: return@updateLines added
                val task = MarkdownParser.parse(added, markers).firstOrNull { it.lineIndex == line } ?: return@updateLines added
                SubtaskPlan.write(added, task, SubtaskEdit(steps = steps), tasksPlugin, markers) ?: added
            }.getOrNull() != null
            saving = false
            if (written) {
                closing = true
                sheetState.hide()
                onSaved(listName)
            } else {
                onFailed()
            }
        }
    }

    LaunchedEffect(pendingSteps, openSubtasks) {
        if (pendingSteps.isEmpty() && !openSubtasks) return@LaunchedEffect
        val plan = currentSubtasks()
        if (pendingSteps.isNotEmpty()) plan.addSteps(pendingSteps)
        pendingSteps = emptyList()
        if (openSubtasks) showSubtasks = true
        openSubtasks = false
    }
    /** Back from the subtasks; the AI may have changed the task itself there. */
    fun closeSubtasks(plan: SubtaskPlanState) {
        showSubtasks = false
        val (taskText, taskMeta) = built()
        if (plan.parentText == taskText) return
        // The date and list words are gone from the new text: what they said is kept.
        meta = taskMeta
        chosenList = chosenList ?: recognition.list?.let { byName[it.name] }
        aiCleanup.taken(draft.snapshot)
        setText(plan.parentText)
    }

    val openPlan = subtasks
    if (showSubtasks && openPlan != null) {
        LaunchedEffect(definitions) { openPlan.applyDefinitions(definitions) }
        SubtaskOverviewDialog(
            state = openPlan,
            settings = settings,
            appSettingsRepository = appSettingsRepository,
            fileRepository = fileRepository,
            noteUri = tagsFrom,
            onDismiss = { closeSubtasks(openPlan) },
            onDone = { closeSubtasks(openPlan) },
            // Nothing is written yet: the subtasks wait in the sheet for the task to be saved.
            askDiscard = false,
            focusNewStep = openPlan.steps.isEmpty(),
            // The sheet below is where the task is written; the steps wait in it.
            onEditParent = { closeSubtasks(openPlan) },
        )
    }

    AskWhenSheetIsUp(sheetState, discardRequested) {
        discardRequested = false
        askDiscard = true
    }
    if (askDiscard) {
        AlertDialog(
            onDismissRequest = { askDiscard = false },
            title = { Text(text = stringResource(R.string.category_discard_draft_title)) },
            text = { Text(text = stringResource(R.string.category_discard_draft_message)) },
            confirmButton = {
                TextButton(onClick = {
                    askDiscard = false
                    close()
                }) { Text(text = stringResource(R.string.category_discard_draft_discard)) }
            },
            dismissButton = {
                TextButton(onClick = { askDiscard = false }) {
                    Text(text = stringResource(R.string.category_discard_draft_keep))
                }
            },
        )
    }

    fun changeVault(picked: Uri?) {
        pickedVault = picked
        chosenList = null
    }

    askVault?.let { (picked, blockers) ->
        AlertDialog(
            onDismissRequest = { askVault = null },
            title = { Text(text = stringResource(R.string.link_change_vault_title)) },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(text = stringResource(R.string.link_change_vault_message))
                    if (blockers.isNotEmpty()) BlockerCard(blockers)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    askVault = null
                    meta = meta.copy(dependsOn = null)
                    changeVault(picked)
                }) { Text(text = stringResource(R.string.link_change_vault_confirm)) }
            },
            dismissButton = {
                TextButton(onClick = { askVault = null }) { Text(text = stringResource(R.string.link_change_vault_stay)) }
            },
        )
    }

    val pullDistance = with(LocalDensity.current) { PULL_UP_DISTANCE.toPx() }
    val expand = { expanded = true }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        modifier = Modifier.graphicsLayer { alpha = sheetAlpha },
        // Small quick capture: pulling the handle up shows all options.
        dragHandle = {
            Box(modifier = if (expanded) Modifier else Modifier.pullUp(pullDistance, expand)) {
                BottomSheetDefaults.DragHandle()
            }
        },
    ) {
        KeyboardFirstBackHandler()
        if (!revealed) {
            val ime = WindowInsets.ime
            LaunchedEffect(Unit) {
                // Without a soft keyboard (e.g. a hardware one) it shows after a moment anyway.
                withTimeoutOrNull(REVEAL_WAIT_MS) { snapshotFlow { ime.getBottom(density) > 0 }.first { it } }
                revealed = true
            }
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .windowInsetsPadding(WindowInsets.ime)
                .padding(bottom = 16.dp)
                .then(if (expanded) Modifier else Modifier.pullUp(pullDistance, expand))
                .verticalScroll(rememberScrollState())
                .clearFocusOnTap(),
        ) {
            FieldWithEdgeButtons(
                title = {
                    Text(
                        text = stringResource(if (expanded) R.string.category_add_todo_title else R.string.quick_add_title),
                        style = MaterialTheme.typography.titleLarge,
                    )
                },
                hasLabel = false,
                buttons = {
                        RecognitionToggle(
                            enabled = settings.tagRecognition,
                            onToggle = { appSettingsRepository.setTagRecognition(!settings.tagRecognition) },
                        )
                        if (aiShown) {
                            val recognizeWords: (String, LocalDateTime) -> TaskRecognition = { words, now ->
                                TaskInputRecognizer.recognize(
                                    text = words,
                                    definitions = definitions,
                                    listNames = byName.keys.toList(),
                                    recognizeTagsAndLists = settings.tagRecognition,
                                    ignoreDate = ignoreDate,
                                    ignoreList = ignoreList || chosenList != null,
                                    ignoredTags = ignoredTags,
                                    now = now,
                                )
                            }
                            AiCleanupButton(
                                state = aiCleanup,
                                settings = settings,
                                appSettingsRepository = appSettingsRepository,
                                currentText = { draft.words },
                                onCleaned = { cleaned -> draft.replaceWords(cleaned) },
                                markers = markers,
                                snapshot = { draft.snapshot },
                                prepare = {
                                    // Tags and date show as chips; the AI only gets the other words.
                                    settleAllTags()
                                    if (!ignoreDate) draft.holdDate()
                                },
                                protect = { words -> protectedWords(words, recognizeWords) },
                                verify = { original, cleaned -> keepsRecognized(original, cleaned, recognizeWords) },
                                onAnswered = { aiTags.ask(draft.text, definitions) },
                            )
                        }
                        SubtasksButton(
                            count = subtasks?.steps.orEmpty().size,
                            enabled = text.isNotBlank(),
                            onClick = {
                                settleAllTags()
                                openSubtasks = true
                            },
                        )
                },
            ) {
            OutlinedTextField(
                value = draft.field,
                onValueChange = { typed ->
                    val value = oneLineValue(typed)
                    if (value.text != draft.words) wordTyped = endsTypedWord(draft.words, value)
                    draft.type(value)
                    // A tag typed with # moves to the chips once its word ends.
                    if (wordTyped && TagText.tagsIn(value.text).any { definitions.termFor(it) != null }) {
                        draft.setText(draft.text, definitions, value.selection.end)
                    }
                },
                maxLines = TaskTextField.MAX_LINES,
                keyboardOptions = TaskTextField.keyboardOptions,
                // A placeholder, not a label: it stays while the field is empty, also with the cursor in it,
                // and its grey italics show that it is only help and not text of the task.
                placeholder = {
                    Text(
                        text = stringResource(if (quickCapture) R.string.quick_add_hint else R.string.category_add_todo_hint),
                        fontStyle = FontStyle.Italic,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                    )
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focusRequester)
                    .onFocusEvent { state ->
                        // Leaving the field: the last tag words (also dictated ones) become tags.
                        if (!state.isFocused && fieldFocused) settleAllTags()
                        fieldFocused = state.isFocused
                    },
            )
            }
            AiCleanupNotice(
                state = aiCleanup,
                currentText = draft.words,
                snapshot = draft.snapshot,
                onRestore = { restored ->
                    // The tag words that came back stay words for now.
                    wordTyped = false
                    draft.restore(restored)
                },
            )
            AiTagIdeas(aiTags, text, definitions) { tagged ->
                aiCleanup.taken(draft.snapshot)
                setText(tagged)
            }
            // Finished tag words typed on the keyboard turn into the tag: "5 Minuten " → "#5min ".
            TagSettleEffect(
                value = draft.value,
                wordTyped = wordTyped,
                enabled = settings.tagRecognition,
                definitions = definitions,
                ignoredTags = ignoredTags,
                removeWords = settings.tagRecognitionRemoveWords,
                onSettled = { value, replaced ->
                    wordTyped = false
                    setText(value.text, value.selection.end, replaced)
                },
            )
            Spacer(modifier = Modifier.height(8.dp))
            TaskTargetPicker(
                vaults = vaults,
                vault = currentVault,
                onVaultChange = { picked ->
                    // Links do not reach into another vault.
                    val ids = meta.dependsOn.orEmpty()
                    if (picked == currentVault || ids.isEmpty()) changeVault(picked) else {
                        scope.launch {
                            val open = fileRepository.getIndexedCategories(markers).filter { it.vault == currentVault }
                                .flatMap { list -> list.openTodos.filter { it.taskId in ids }.map { list.linked(it) } }
                            askVault = picked to open
                        }
                    }
                },
                lists = vaultLists,
                target = target,
                fallbackLabel = pendingQuickPath?.substringAfterLast('/'),
                recognized = recognition.list != null,
                chosen = chosenList != null,
                onChoose = { chosenList = it },
                onIgnore = {
                    chosenList = null
                    ignoreList = true
                },
            )
            recognition.date?.let { date ->
                Spacer(modifier = Modifier.height(8.dp))
                RecognizedDateChip(
                    match = date,
                    onIgnore = {
                        ignoreDate = true
                        draft.releaseDate()
                    },
                    onPick = { day, time -> draft.pickDate(day, time) },
                )
            }
            // The task's tags with their symbol: those set in the text and those still in words.
            val tagsSet = tagsSetIn(text, definitions)
            if (recognition.tags.isNotEmpty() || tagsSet.isNotEmpty()) {
                Spacer(modifier = Modifier.height(8.dp))
                RecognizedTagChips(
                    hits = recognition.tags,
                    onRemove = { hit -> ignoredTags = ignoredTags + hit.term.primaryTag },
                    set = tagsSet,
                    onRemoveSet = { _, term ->
                        applyChip(TagChips.remove(text, term, definitions, replacedWords, ignoredTags))
                    },
                    onSwap = { hit, new ->
                        val phrase = recognition.baseText.substring(hit.start, hit.end)
                        applyChip(TagChips.swap(text, hit.group, hit.term, new, definitions, replacedWords, ignoredTags, phrase))
                    },
                    onSwapSet = { group, old, new ->
                        applyChip(TagChips.swap(text, group, old, new, definitions, replacedWords, ignoredTags))
                    },
                )
            }

            if (autoMe != null) {
                Spacer(modifier = Modifier.height(8.dp))
                RemovableChip(label = stringResource(R.string.people_auto_chip, autoMe.label), onRemove = { withoutMe = true })
            }

            if (expanded) {
                if (!definitions.isEmpty) {
                    Spacer(modifier = Modifier.height(8.dp))
                    TagQuickPicker(
                        definitions = definitions,
                        text = text,
                        onTextChange = { setText(it) },
                        recognized = recognition.tags,
                        onOverride = { hit -> ignoredTags = ignoredTags + hit.term.primaryTag },
                    )
                }

                if (tasksPlugin) {
                    Spacer(modifier = Modifier.height(12.dp))
                    // A date recognized in the words shows in the date rows right away. Changing a row
                    // takes it over: its words leave the text and the rows hold the date from then on.
                    val recognizedDate = recognition.date
                    val shownMeta = if (recognizedDate == null) meta else {
                        applyRecognizedDate(recognizedDate, text, meta, tasksPlugin = true, markers = markers).second
                    }
                    TasksMetaEditor(
                        mode = TodoSheetMode.Add,
                        meta = shownMeta,
                        onMetaChange = { changed ->
                            if (recognizedDate != null) {
                                // The date words leave the text (list words too; the list stays chosen).
                                if (chosenList == null) chosenList = recognition.list?.let { byName[it.name] }
                                setText(recognizedDate.text)
                            }
                            meta = changed
                        },
                        useEmojisInUi = settings.tasksPluginUseEmojisInUi,
                    )
                    // For a list still to be created, any list of the vault stands for it.
                    if (tagsFrom != null) {
                        WaitForEditor(
                            place = remember(tagsFrom) { TaskPlaceInVault(fileRepository, tagsFrom) },
                            todo = null,
                            meta = meta,
                            onMetaChange = { meta = it },
                            settings = settings,
                        )
                    }
                }
            }

            // "Plan the party: invite guests, order drinks": a tap makes the parts subtasks.
            val spoken = remember(draft.words) { SubtaskWords.find(draft.words) }
            if (spoken != null) {
                Spacer(modifier = Modifier.height(8.dp))
                AssistChip(
                    onClick = {
                        draft.replaceWords(spoken.title)
                        // Taken over with the task's tags right after, see [currentSubtasks].
                        pendingSteps = spoken.steps
                    },
                    label = { Text(text = pluralStringResource(R.plurals.subtask_plan_split_words, spoken.steps.size, spoken.steps.size)) },
                    leadingIcon = {
                        Icon(Icons.AutoMirrored.Filled.CallSplit, contentDescription = null, modifier = Modifier.size(AssistChipDefaults.IconSize))
                    },
                )
            }
            val steps = subtasks?.steps.orEmpty()
            if (steps.isNotEmpty()) {
                Spacer(modifier = Modifier.height(8.dp))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClickLabel = stringResource(R.string.subtask_plan_overview)) {
                            openSubtasks = true
                        }
                        .padding(vertical = 4.dp),
                ) {
                    Text(
                        text = pluralStringResource(R.plurals.subtask_plan_open_count, steps.size, steps.size),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    steps.take(STEPS_SHOWN).forEach { step ->
                        Text(text = "↳ ${step.words}", style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    if (steps.size > STEPS_SHOWN) {
                        val more = steps.size - STEPS_SHOWN
                        Text(
                            text = stringResource(R.string.subtask_plan_more, more),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                if (!expanded) {
                    TextButton(onClick = expand) {
                        Icon(Icons.Filled.KeyboardArrowUp, contentDescription = null)
                        Text(text = stringResource(R.string.quick_add_all_options))
                    }
                }
                Spacer(modifier = Modifier.weight(1f))
                TextButton(onClick = { close() }) { Text(text = stringResource(R.string.action_cancel)) }
                TextButton(onClick = { save() }, enabled = text.isNotBlank() && !saving) {
                    Text(text = stringResource(R.string.action_save))
                }
            }
        }
    }
}

/** How many subtasks the sheet names; the overview shows all of them. */
private const val STEPS_SHOWN = 4

/** How long quick capture waits, hidden, for the keyboard to start coming before it shows anyway. */
private const val REVEAL_WAIT_MS = 500L

/** Quick capture fades in while it rides up on the keyboard. */
private const val REVEAL_FADE_MS = 120

/** As Material's sheet: how far and how fast a drag must go to close the sheet. */
private val SHEET_POSITIONAL_THRESHOLD = 56.dp
private val SHEET_VELOCITY_THRESHOLD = 125.dp

/** How far the small quick-capture sheet is pulled up to show all options. */
private val PULL_UP_DISTANCE = 40.dp

/**
 * Calls [onPull] once the finger has moved [distance] upwards. The gesture is only watched,
 * never consumed, so the sheet still closes when pulled down.
 */
private fun Modifier.pullUp(distance: Float, onPull: () -> Unit): Modifier = pointerInput(distance) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        var dragged = 0f
        while (true) {
            val change = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == down.id } ?: break
            if (!change.pressed) break
            dragged += change.position.y - change.previousPosition.y
            if (dragged < -distance) {
                onPull()
                break
            }
        }
    }
}
