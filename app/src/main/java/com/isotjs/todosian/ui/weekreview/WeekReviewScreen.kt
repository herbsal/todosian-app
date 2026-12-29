package com.isotjs.todosian.ui.weekreview

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.outlined.Spa
import androidx.compose.material3.AssistChip
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.isotjs.todosian.R
import com.isotjs.todosian.data.FileRepository
import com.isotjs.todosian.data.PreferencesManager
import com.isotjs.todosian.data.VaultSettings
import com.isotjs.todosian.data.model.Category
import com.isotjs.todosian.data.model.Todo
import com.isotjs.todosian.data.settings.AppSettingsRepository
import com.isotjs.todosian.notifications.MyTasks
import com.isotjs.todosian.notifications.WeekReviewNotifier
import com.isotjs.todosian.ui.components.GroupedTaskRow
import com.isotjs.todosian.ui.components.TaskItem
import com.isotjs.todosian.ui.components.TaskSectionHeader
import com.isotjs.todosian.ui.components.TodosianDimens
import com.isotjs.todosian.ui.components.TodosianEmptyState
import com.isotjs.todosian.ui.components.TodosianLoadingIndicator
import com.isotjs.todosian.ui.components.UndoSnackbarEffect
import com.isotjs.todosian.ui.components.dayLabel
import com.isotjs.todosian.ui.components.groupedTaskRows
import com.isotjs.todosian.ui.components.placedRows
import com.isotjs.todosian.ui.components.rememberTaskCompleter
import com.isotjs.todosian.ui.home.HomeViewModel
import com.isotjs.todosian.ui.home.HomeViewModelFactory
import com.isotjs.todosian.ui.home.decisionItems
import com.isotjs.todosian.ui.home.decisionKey
import com.isotjs.todosian.ui.preview.NotePreviewRequest
import com.isotjs.todosian.ui.preview.NotePreviewSheet
import com.isotjs.todosian.utils.DailyQuestion
import com.isotjs.todosian.utils.ListRuleKind
import com.isotjs.todosian.utils.QuestionAnswer
import com.isotjs.todosian.utils.TagDefinitions
import com.isotjs.todosian.utils.TagDisplaySettings
import com.isotjs.todosian.utils.WeekReview
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate

/** The weekly review: what was finished, what was left over, what comes next. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WeekReviewScreen(
    fileRepository: FileRepository,
    appSettingsRepository: AppSettingsRepository,
    preferencesManager: PreferencesManager,
    onBack: () -> Unit,
    /** Opens a task for editing in its list. */
    onEditTask: (Category, Todo) -> Unit,
    /** Opens the tab "Needs a decision"; null when it is off. */
    onDecide: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val viewModel: HomeViewModel = viewModel(factory = HomeViewModelFactory(fileRepository, appSettingsRepository))
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val settings by appSettingsRepository.settings.collectAsStateWithLifecycle(
        initialValue = remember { appSettingsRepository.current },
    )
    val context = LocalContext.current
    val resources = LocalResources.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    // Back from editing a task: the note may have changed.
    LaunchedEffect(viewModel) { viewModel.refresh(showLoading = false) }
    UndoSnackbarEffect(snackbarHostState, fileRepository) { viewModel.refresh(showLoading = false) }
    LaunchedEffect(viewModel) {
        viewModel.events.collectLatest { event ->
            if (event is HomeViewModel.Event.ShowMessage) snackbarHostState.showSnackbar(resources.getString(event.messageResId))
        }
    }

    val today = LocalDate.now()
    val mine by produceState<MyTasks?>(null, uiState.categories) {
        value = withContext(Dispatchers.IO) { MyTasks.load(context.applicationContext, preferencesManager, uiState.categories) }
    }
    val review = remember(uiState.categories, uiState.deciding, mine, today) {
        mine?.let { tasks ->
            WeekReviewNotifier.reviewOf(uiState.categories, tasks, today).let { all ->
                all.copy(leftOver = all.leftOver.filter { (category, todo) -> decisionKey(category.uri, todo) !in uiState.deciding })
            }
        }
    }
    val waiting = remember(uiState.categories, settings, onDecide != null) {
        val rules = VaultSettings.get(context)
        if (onDecide == null) 0 else {
            decisionItems(uiState.categories, settings, rulesOf = { rules.listRules(ListRuleKind.DECISIONS, it) }).size
        }
    }
    val tagDisplay = remember(settings.tagDisplay) { TagDisplaySettings.decode(settings.tagDisplay) }
    val completer = rememberTaskCompleter()
    var showDone by rememberSaveable { mutableStateOf(false) }
    var preview by remember { mutableStateOf<NotePreviewRequest?>(null) }

    preview?.let { request ->
        NotePreviewSheet(
            noteUri = request.noteUri,
            todo = request.todo,
            markers = settings.toTaskMarkers(),
            onDismiss = { preview = null },
            onPlaced = {
                preview = null
                viewModel.refresh(showLoading = false)
            },
            onObsidianMissing = {
                scope.launch { snackbarHostState.showSnackbar(resources.getString(R.string.preview_obsidian_missing)) }
            },
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(text = stringResource(R.string.week_review_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.cd_navigate_back))
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        modifier = modifier.fillMaxSize(),
    ) { padding ->
        val shown: WeekReview<Pair<Category, Todo>>? = review.takeUnless { uiState.isLoading }
        if (shown == null) {
            Box(modifier = Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) { TodosianLoadingIndicator() }
            return@Scaffold
        }
        if (shown.isEmpty && waiting == 0) {
            TodosianEmptyState(
                icon = Icons.Outlined.Spa,
                title = stringResource(R.string.week_review_empty_title),
                subtitle = stringResource(R.string.week_review_empty_subtitle),
                modifier = Modifier.fillMaxSize().padding(padding).padding(horizontal = TodosianDimens.ScreenHorizontalPadding),
            )
            return@Scaffold
        }
        val categories = uiState.categories.associateBy { it.uri }
        fun definitionsOf(category: Category?) = category?.let { mine?.definitionsOf(it) } ?: TagDefinitions.EMPTY
        fun toggle(item: TaskItem) = completer.toggle(item.todo, item.tree, settings.enableTasksPluginSupport) {
            viewModel.toggleTodo(item.listUri, item.todo, it)
        }
        fun edit(item: TaskItem) {
            categories[item.listUri]?.let { onEditTask(it, item.todo) }
        }

        LazyColumn(
            contentPadding = PaddingValues(bottom = 24.dp),
            modifier = Modifier.fillMaxSize().padding(padding).padding(horizontal = TodosianDimens.ScreenHorizontalPadding),
        ) {
            item(key = "done") {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .animateContentSize()
                        .clickable(role = Role.Button, enabled = shown.done.isNotEmpty()) { showDone = !showDone },
                ) {
                    SectionTitle(R.string.week_review_done, shown.done.size, Modifier.weight(1f))
                    if (shown.done.isNotEmpty()) {
                        Icon(if (showDone) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore, contentDescription = null)
                    }
                }
            }
            if (showDone) {
                groupedTaskRows(
                    section = "done",
                    items = shown.done.map { it.item() },
                    showListName = true,
                    settings = settings,
                    tagDefinitionsOf = { definitionsOf(categories[it]) },
                    tagDisplay = tagDisplay,
                    onToggle = ::toggle,
                    onEdit = { preview = NotePreviewRequest(it.listUri, it.todo) },
                    onShowNote = { preview = NotePreviewRequest(it.listUri, it.todo) },
                )
            }

            item(key = "left") { SectionTitle(R.string.week_review_left, shown.leftOver.size) }
            items(shown.leftOver, key = { (category, todo) -> "left:${category.uri}:${todo.lineIndex}:${todo.text}" }) { task ->
                val (category, todo) = task
                Column(modifier = Modifier.animateItem().padding(bottom = 4.dp)) {
                    GroupedTaskRow(
                        row = placedRows(listOf(task.item()), null).single(),
                        index = 0,
                        count = 1,
                        showListName = true,
                        settings = settings,
                        tagDefinitions = definitionsOf(category),
                        tagDisplay = tagDisplay,
                        onToggle = { toggle(task.item()) },
                        onEdit = { edit(task.item()) },
                        onShowNote = { preview = NotePreviewRequest(category.uri, todo) },
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(start = 8.dp)) {
                        listOf(QuestionAnswer.TOMORROW to R.string.date_tomorrow, QuestionAnswer.NEXT_WEEK to R.string.select_next_week)
                            .forEach { (answer, label) ->
                                AssistChip(
                                    onClick = {
                                        viewModel.decide(category.uri, todo, DailyQuestion.decisionFor(answer, LocalDate.now(), settings.somedayMonths))
                                    },
                                    label = { Text(text = stringResource(label)) },
                                )
                            }
                    }
                }
            }

            item(key = "ahead") { SectionTitle(R.string.week_review_ahead, shown.aheadCount) }
            shown.ahead.forEach { (day, tasks) ->
                item(key = "day:$day") { TaskSectionHeader(text = dayLabel(day, today)) }
                groupedTaskRows(
                    section = "ahead:$day",
                    items = tasks.map { it.item() },
                    showListName = true,
                    settings = settings,
                    tagDefinitionsOf = { definitionsOf(categories[it]) },
                    tagDisplay = tagDisplay,
                    onToggle = ::toggle,
                    onEdit = ::edit,
                    onShowNote = { preview = NotePreviewRequest(it.listUri, it.todo) },
                )
            }

            if (waiting > 0 && onDecide != null) {
                item(key = "waiting") {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp).clickable(role = Role.Button, onClick = onDecide),
                    ) {
                        SectionTitle(R.string.decision_title, waiting, Modifier.weight(1f))
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null)
                    }
                }
            }
        }
    }
}

private fun Pair<Category, Todo>.item() =
    TaskItem(second, first.uri, first.pathInVault, first.vault, first.pathInVault, first.tree)

@Composable
private fun SectionTitle(title: Int, count: Int, modifier: Modifier = Modifier) {
    TaskSectionHeader(
        text = stringResource(R.string.category_section_count, stringResource(title), count),
        color = MaterialTheme.colorScheme.primary,
        modifier = modifier.padding(vertical = 4.dp),
    )
}
