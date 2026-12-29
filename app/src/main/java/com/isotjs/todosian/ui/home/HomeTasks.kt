package com.isotjs.todosian.ui.home

import com.isotjs.todosian.ui.components.LocalTaskSelection
import com.isotjs.todosian.ui.components.SelectionSource
import com.isotjs.todosian.ui.components.rememberUnfoldedTasks
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import com.isotjs.todosian.data.FileRepository
import com.isotjs.todosian.ui.components.FilterEmptyText
import com.isotjs.todosian.ui.components.TaskFilterBar
import com.isotjs.todosian.ui.components.rememberFilterBar
import com.isotjs.todosian.utils.FilterSelection
import com.isotjs.todosian.utils.FilterTask
import com.isotjs.todosian.utils.SavedView
import com.isotjs.todosian.utils.TaskFilter
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.isotjs.todosian.R
import com.isotjs.todosian.data.model.Category
import com.isotjs.todosian.data.model.Todo
import com.isotjs.todosian.data.settings.AppSettings
import com.isotjs.todosian.ui.components.LocalVaultColors
import com.isotjs.todosian.ui.components.TaskItem
import com.isotjs.todosian.ui.components.VaultDot
import com.isotjs.todosian.ui.components.TaskSectionHeader
import com.isotjs.todosian.ui.components.groupedTaskRows
import com.isotjs.todosian.data.settings.TodoSort
import com.isotjs.todosian.utils.TodoSorting
import com.isotjs.todosian.utils.AgendaBucket
import com.isotjs.todosian.utils.CalendarAgenda
import com.isotjs.todosian.utils.TagDefinitions
import com.isotjs.todosian.utils.TagDisplaySettings
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle

private fun Category.shortName(): String = pathInVault.substringAfterLast('/')

private fun Category.item(todo: Todo) = TaskItem(todo, uri, shortName(), vault, pathInVault, tree)

/** The tasks of the list that are not subtasks and hold something open, themselves or in a subtask. */
private fun openBlocks(category: Category): List<Todo> = category.tree.roots.filter { !category.tree.isFinished(it) }

/** The day a block comes up: that of its task, or of the first open subtask when the task is done. */
private fun blockDay(category: Category, todo: Todo): LocalDate? =
    if (todo.isDone) category.tree.openSubtasksOf(todo).mapNotNull(CalendarAgenda::dateOf).minOrNull() else CalendarAgenda.dateOf(todo)

/**
 * The first tasks of a list with something open. In file order (the default) dated ones come first
 * (earliest first), then the rest in file order; any other order is the one chosen with the sort button.
 */
internal fun previewTasks(category: Category, count: Int, settings: AppSettings, definitions: TagDefinitions): List<Todo> {
    val blocks = openBlocks(category)
    if (settings.todoSort != TodoSort.FILE_ORDER) {
        return TodoSorting.sortAcrossLists(blocks, settings.todoSort, settings.todoSortGroup, { it }, { definitions }).take(count)
    }
    val (dated, undated) = blocks.partition { blockDay(category, it) != null }
    return (dated.sortedBy { blockDay(category, it) } + undated).take(count)
}

/** The tasks of the lists tab as its filter sees them: the open ones, subtasks too. */
internal fun listFilterTasks(categories: List<Category>, tagDefinitions: Map<Uri, TagDefinitions>): List<FilterTask> =
    categories.flatMap { category ->
        val definitions = tagDefinitions[category.uri] ?: TagDefinitions.EMPTY
        category.openTodos.map { FilterTask(it.text, definitions, category.vault?.toString(), category.pathInVault) }
    }

/** Tasks of several lists in the order of the sort button; in file order as given. */
private fun List<TaskItem>.sortedBy(settings: AppSettings, tagDefinitions: Map<Uri, TagDefinitions>): List<TaskItem> =
    TodoSorting.sortAcrossLists(this, settings.todoSort, settings.todoSortGroup, { it.todo }, { tagDefinitions[it.listUri] ?: TagDefinitions.EMPTY })

/**
 * Tab "Lists" with tasks instead of tiles: per list a header with the number of open tasks,
 * the first [AppSettings.homeTasksPerList] open tasks and "+ n more", which opens the list.
 * Tapping the header folds the list, a long press leads to where it can be hidden.
 */
@Composable
internal fun HomeTaskSections(
    categories: List<Category>,
    settings: AppSettings,
    tagDefinitions: Map<Uri, TagDefinitions>,
    tagDisplay: TagDisplaySettings,
    onToggleCollapse: (Category) -> Unit,
    onOpenCategory: (Uri) -> Unit,
    onHideCategory: (Category) -> Unit,
    onToggleTodo: (Category, Todo) -> Unit,
    onShowNote: (TaskItem) -> Unit,
    header: LazyListScope.() -> Unit,
    modifier: Modifier = Modifier,
    /** The filter in force, or null for all tasks. */
    filter: TaskFilter? = null,
) {
    val unfolded = rememberUnfoldedTasks()
    LocalTaskSelection.current?.let { selection ->
        val matching = remember(categories, filter) {
            categories.associateWith { c -> c.openTodos.filter { filter == null || filter.matches(it.text, c.vault?.toString(), c.pathInVault) } }
        }
        val pool = remember(matching) { matching.flatMap { (category, todos) -> todos.map { category.item(it) } } }
        // "All" means the ones in sight, not those behind "+ n more" or in a folded list.
        val shown = remember(matching, settings, tagDefinitions) {
            matching.filterKeys { it.uri.toString() !in settings.homeCollapsed }.flatMap { (category, todos) ->
                val definitions = tagDefinitions[category.uri] ?: TagDefinitions.EMPTY
                (if (filter != null) todos else previewTasks(category, settings.homeTasksPerList, settings, definitions)).map { category.item(it) }
            }
        }
        SelectionSource(selection, pool, shown)
    }
    LazyColumn(
        contentPadding = PaddingValues(bottom = 96.dp),
        modifier = modifier.fillMaxSize(),
    ) {
        header()
        if (filter != null && categories.none { c -> c.openTodos.any { filter.matches(it.text, c.vault?.toString(), c.pathInVault) } }) {
            item(key = "filter-empty") { FilterEmptyText() }
        }
        categories.forEach { category ->
            val key = category.uri.toString()
            val definitions = tagDefinitions[category.uri] ?: TagDefinitions.EMPTY
            // With a filter: only its tasks, all of them, and lists without any are left out.
            val matching = filter?.let { chosen -> category.openTodos.filter { chosen.matches(it.text, category.vault?.toString(), category.pathInVault) } }
            if (matching != null && matching.isEmpty()) return@forEach
            val collapsed = key in settings.homeCollapsed
            val open = matching?.size ?: (category.todoCount - category.doneCount)
            item(key = "header:$key") {
                ListHeader(
                    name = category.shortName(),
                    vaultColor = category.vault?.let { LocalVaultColors.current[it] },
                    open = open,
                    overdue = if (matching == null) category.overdueCount else 0,
                    collapsed = collapsed,
                    onToggle = { onToggleCollapse(category) },
                    onOpen = { onOpenCategory(category.uri) },
                    onHide = { onHideCategory(category) },
                )
            }
            if (!collapsed) {
                val preview = if (matching != null) {
                    TodoSorting.sortAcrossLists(matching, settings.todoSort, settings.todoSortGroup, { it }, { definitions })
                } else {
                    previewTasks(category, settings.homeTasksPerList, settings, definitions)
                }
                val more = if (matching != null) 0 else openBlocks(category).size - preview.size
                val rows = preview.size + if (more > 0) 1 else 0
                if (preview.isEmpty()) {
                    item(key = "empty:$key") {
                        Text(
                            text = stringResource(R.string.home_list_all_done),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(start = 12.dp, bottom = 4.dp),
                        )
                    }
                }
                groupedTaskRows(
                    section = "list",
                    items = preview.map { category.item(it) },
                    showListName = false,
                    settings = settings,
                    tagDefinitionsOf = { definitions },
                    tagDisplay = tagDisplay,
                    onToggle = { onToggleTodo(category, it.todo) },
                    onEdit = { onOpenCategory(category.uri) },
                    onShowNote = onShowNote,
                    extraRows = rows - preview.size,
                    unfolded = unfolded,
                )
                if (more > 0) {
                    item(key = "more:$key") {
                        MoreRow(more = more, onClick = { onOpenCategory(category.uri) })
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ListHeader(
    name: String,
    vaultColor: Int?,
    open: Int,
    overdue: Int,
    collapsed: Boolean,
    onToggle: () -> Unit,
    onOpen: () -> Unit,
    onHide: () -> Unit,
) {
    val hideLabel = stringResource(R.string.home_category_action_hide)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .combinedClickable(onLongClickLabel = hideLabel, onLongClick = onHide, onClick = onToggle)
            .padding(start = 4.dp, top = 12.dp, bottom = 4.dp),
    ) {
        if (vaultColor != null) VaultDot(vaultColor, size = 8.dp, modifier = Modifier.padding(end = 6.dp))
        Text(
            text = name,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.combinedClickable(onLongClickLabel = hideLabel, onLongClick = onHide, onClick = onOpen),
        )
        Text(
            text = " · $open",
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (overdue > 0) {
            Text(
                text = "  " + pluralStringResource(R.plurals.home_list_overdue, overdue, overdue),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.error,
            )
        }
        Spacer(modifier = Modifier.weight(1f))
        Icon(
            imageVector = if (collapsed) Icons.Filled.ExpandMore else Icons.Filled.ExpandLess,
            contentDescription = stringResource(if (collapsed) R.string.home_list_expand else R.string.home_list_collapse),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun MoreRow(more: Int, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceContainer, RoundedCornerShape(bottomStart = 16.dp, bottomEnd = 16.dp))
            .clip(RoundedCornerShape(bottomStart = 16.dp, bottomEnd = 16.dp))
            .clickable(onClick = onClick)
            .padding(start = 48.dp, top = 8.dp, bottom = 10.dp),
    ) {
        Text(
            text = pluralStringResource(R.plurals.home_list_more, more, more),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
        )
    }
}

private enum class CalendarMode { MONTH, AGENDA }

/** Tab "Calendar": a month with dots on days with tasks, or an agenda across all lists. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CalendarTab(
    categories: List<Category>,
    settings: AppSettings,
    tagDefinitions: Map<Uri, TagDefinitions>,
    tagDisplay: TagDisplaySettings,
    onOpenCategory: (Uri) -> Unit,
    onToggleTodo: (Category, Todo) -> Unit,
    onShowNote: (TaskItem) -> Unit,
    fileRepository: FileRepository,
    views: List<SavedView>,
    shownVault: String?,
    selection: FilterSelection,
    onSelectionChange: (FilterSelection) -> Unit,
    onViewSaved: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var mode by rememberSaveable { mutableStateOf(CalendarMode.MONTH) }
    val unfolded = rememberUnfoldedTasks()
    val today = LocalDate.now()
    var month by rememberSaveable { mutableStateOf(today.withDayOfMonth(1).toString()) }
    var selected by rememberSaveable { mutableStateOf(today.toString()) }
    // Undated tasks never show here, so the filter does not count them either.
    val datedTasks = remember(categories) {
        categories.flatMap { c -> c.openTodos.filter { CalendarAgenda.dateOf(it) != null }.map { c.item(it) } }
    }
    val filterTasks = remember(datedTasks, tagDefinitions) {
        datedTasks.map { FilterTask(it.todo.text, tagDefinitions[it.listUri] ?: TagDefinitions.EMPTY, it.vault?.toString(), it.listPath) }
    }
    val filterBar = rememberFilterBar(filterTasks, tagDefinitions.values, views, settings.filterBar, selection)
    val tasks = remember(datedTasks, filterBar.filter, settings.todoSort, settings.todoSortGroup, tagDefinitions) {
        datedTasks.filter { filterBar.filter.matches(it.todo.text, it.vault?.toString(), it.listPath) }
            // Days and agenda buckets keep their date order; tasks of the same day follow the sort button.
            .sortedBy(settings, tagDefinitions)
    }
    val categoryByUri = remember(categories) { categories.associateBy { it.uri } }
    val toggle: (TaskItem) -> Unit = { item -> categoryByUri[item.listUri]?.let { onToggleTodo(it, item.todo) } }
    val open: (TaskItem) -> Unit = { item -> onOpenCategory(item.listUri) }
    val definitionsOf: (Uri) -> TagDefinitions = { tagDefinitions[it] ?: TagDefinitions.EMPTY }
    val byDate = remember(tasks) {
        tasks.mapNotNull { task -> CalendarAgenda.dateOf(task.todo)?.let { it to task } }.groupBy({ it.first }, { it.second })
    }

    LocalTaskSelection.current?.let { selection ->
        val shown = remember(tasks, byDate, mode, selected) {
            val day = LocalDate.parse(selected)
            when {
                mode == CalendarMode.AGENDA -> tasks
                day == today -> byDate.filterKeys { it <= today }.values.flatten()
                else -> byDate[day].orEmpty()
            }
        }
        SelectionSource(selection, tasks, shown)
    }

    Column(modifier = modifier.fillMaxSize()) {
        TaskFilterBar(
            model = filterBar,
            tasks = filterTasks,
            selection = selection,
            onSelectionChange = onSelectionChange,
            fileRepository = fileRepository,
            views = views,
            shownVault = shownVault,
            onViewSaved = onViewSaved,
            modifier = Modifier.padding(bottom = 8.dp),
        )
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
            CalendarMode.entries.forEachIndexed { index, entry ->
                SegmentedButton(
                    selected = mode == entry,
                    onClick = { mode = entry },
                    shape = SegmentedButtonDefaults.itemShape(index, CalendarMode.entries.size),
                ) {
                    Text(text = stringResource(if (entry == CalendarMode.MONTH) R.string.calendar_month else R.string.calendar_agenda))
                }
            }
        }
        LazyColumn(contentPadding = PaddingValues(bottom = 96.dp), modifier = Modifier.fillMaxSize()) {
            if (mode == CalendarMode.MONTH) {
                val shownMonth = LocalDate.parse(month)
                val selectedDay = LocalDate.parse(selected)
                item(key = "month") {
                    MonthGrid(
                        month = shownMonth,
                        today = today,
                        selected = selectedDay,
                        byDate = byDate,
                        onSelect = { selected = it.toString() },
                        onMonthChange = { month = it.toString() },
                    )
                }
                val dayTasks = byDate[selectedDay].orEmpty()
                item(key = "day-header") {
                    TaskSectionHeader(text = dayTitle(selectedDay, today) + " · ${dayTasks.size}", color = MaterialTheme.colorScheme.primary)
                }
                if (dayTasks.isEmpty()) {
                    item(key = "day-empty") {
                        Text(
                            text = stringResource(R.string.calendar_day_empty),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(start = 12.dp),
                        )
                    }
                }
                groupedTaskRows("day", dayTasks, true, settings, definitionsOf, tagDisplay, toggle, open, onShowNote = onShowNote, unfolded = unfolded)
                val overdue = byDate.filterKeys { it < today }.toSortedMap().values.flatten()
                if (selectedDay == today && overdue.isNotEmpty()) {
                    item(key = "overdue-header") {
                        TaskSectionHeader(text = stringResource(R.string.calendar_overdue) + " · ${overdue.size}", color = MaterialTheme.colorScheme.error)
                    }
                    groupedTaskRows("overdue", overdue, true, settings, definitionsOf, tagDisplay, toggle, open, onShowNote = onShowNote, unfolded = unfolded)
                }
            } else {
                val agenda = CalendarAgenda.agenda(tasks, today) { it.todo }
                if (agenda.isEmpty()) {
                    item(key = "agenda-empty") {
                        Text(
                            text = stringResource(R.string.calendar_agenda_empty),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(16.dp),
                        )
                    }
                }
                agenda.forEach { (bucket, items) ->
                    item(key = "bucket:$bucket") {
                        TaskSectionHeader(
                            text = stringResource(bucketLabel(bucket)) + " · ${items.size}",
                            color = if (bucket == AgendaBucket.OVERDUE) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    groupedTaskRows(bucket.name, items, true, settings, definitionsOf, tagDisplay, toggle, open, onShowNote = onShowNote, unfolded = unfolded)
                }
            }
        }
    }
}

private fun bucketLabel(bucket: AgendaBucket): Int = when (bucket) {
    AgendaBucket.OVERDUE -> R.string.calendar_overdue
    AgendaBucket.TODAY -> R.string.calendar_today
    AgendaBucket.TOMORROW -> R.string.calendar_tomorrow
    AgendaBucket.THIS_WEEK -> R.string.calendar_this_week
    AgendaBucket.LATER -> R.string.calendar_later
}

@Composable
private fun dayTitle(day: LocalDate, today: LocalDate): String {
    val locale = LocalConfiguration.current.locales[0]
    val date = day.format(DateTimeFormatter.ofPattern("EEE d. MMM", locale))
    return when (day) {
        today -> stringResource(R.string.calendar_today_with_date, date)
        today.plusDays(1) -> stringResource(R.string.calendar_tomorrow_with_date, date)
        else -> date
    }
}

@Composable
private fun MonthGrid(
    month: LocalDate,
    today: LocalDate,
    selected: LocalDate,
    byDate: Map<LocalDate, List<TaskItem>>,
    onSelect: (LocalDate) -> Unit,
    onMonthChange: (LocalDate) -> Unit,
) {
    val locale = LocalConfiguration.current.locales[0]
    val days = remember(month) { CalendarAgenda.monthGrid(month) }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceContainer, RoundedCornerShape(16.dp))
            .padding(8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            IconButton(onClick = { onMonthChange(month.minusMonths(1)) }) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = stringResource(R.string.calendar_previous_month))
            }
            Text(
                text = month.format(DateTimeFormatter.ofPattern("LLLL yyyy", locale)),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .weight(1f)
                    .clickable { onMonthChange(today.withDayOfMonth(1)); onSelect(today) },
                textAlign = TextAlign.Center,
            )
            IconButton(onClick = { onMonthChange(month.plusMonths(1)) }) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = stringResource(R.string.calendar_next_month))
            }
        }
        Row(modifier = Modifier.fillMaxWidth()) {
            DayOfWeek.entries.forEach { dow ->
                Text(
                    text = dow.getDisplayName(TextStyle.SHORT_STANDALONE, locale).take(2),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f),
                )
            }
        }
        days.chunked(7).forEach { week ->
            Row(modifier = Modifier.fillMaxWidth()) {
                week.forEach { day ->
                    DayCell(
                        day = day,
                        inMonth = day.month == month.month,
                        isToday = day == today,
                        isSelected = day == selected,
                        tasks = byDate[day].orEmpty(),
                        overdue = day < today,
                        onClick = { onSelect(day) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

@Composable
private fun DayCell(
    day: LocalDate,
    inMonth: Boolean,
    isToday: Boolean,
    isSelected: Boolean,
    tasks: List<TaskItem>,
    overdue: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val background = when {
        isToday -> colors.primary
        isSelected -> colors.secondaryContainer
        else -> Color.Transparent
    }
    val textColor = when {
        isToday -> colors.onPrimary
        !inMonth -> colors.onSurface.copy(alpha = 0.35f)
        else -> colors.onSurface
    }
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .padding(2.dp)
            .aspectRatio(1f)
            .clip(RoundedCornerShape(12.dp))
            .background(background)
            .clickable(onClick = onClick)
            .padding(top = 6.dp),
    ) {
        Text(text = day.dayOfMonth.toString(), style = MaterialTheme.typography.bodySmall, color = textColor)
        Row(horizontalArrangement = Arrangement.spacedBy(2.dp), modifier = Modifier.padding(top = 3.dp)) {
            tasks.take(3).forEach { _ ->
                Box(
                    modifier = Modifier
                        .size(5.dp)
                        .background(
                            color = when {
                                isToday -> colors.onPrimary
                                overdue -> colors.error
                                else -> colors.primary
                            },
                            shape = CircleShape,
                        ),
                )
            }
        }
    }
}
