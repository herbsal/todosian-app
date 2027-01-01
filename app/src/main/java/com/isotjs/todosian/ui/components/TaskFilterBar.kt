package com.isotjs.todosian.ui.components

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.ArrowDropUp
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.isotjs.todosian.R
import com.isotjs.todosian.data.FileRepository
import com.isotjs.todosian.utils.FilterBar
import com.isotjs.todosian.utils.FilterBarModel
import com.isotjs.todosian.utils.FilterBarSettings
import com.isotjs.todosian.utils.FilterChipItem
import com.isotjs.todosian.utils.FilterSelection
import com.isotjs.todosian.utils.FilterTask
import com.isotjs.todosian.utils.SavedView
import com.isotjs.todosian.sync.FolderChangeCheck
import com.isotjs.todosian.utils.SavedViews
import com.isotjs.todosian.utils.TagDefinitionParser
import com.isotjs.todosian.utils.TagDefinitions
import com.isotjs.todosian.utils.TagNoteEdits
import kotlinx.coroutines.launch

/** The filter bar for [tasks]; [settings] is `AppSettings.filterBar`. */
@Composable
fun rememberFilterBar(
    tasks: List<FilterTask>,
    definitions: Collection<TagDefinitions>,
    views: List<SavedView>,
    settings: String,
    selection: FilterSelection,
): FilterBarModel = remember(tasks, definitions, views, settings, selection) {
    FilterBar.build(tasks, definitions, views, FilterBarSettings.decode(settings), selection)
}

/**
 * The filter of a task list: favorites first, then one chip per tag group that opens its tags
 * below the row. While a filter is on, a line says how many tasks it leaves, so hidden tasks are
 * not mistaken for done ones.
 */
@Composable
fun TaskFilterBar(
    model: FilterBarModel,
    tasks: List<FilterTask>,
    selection: FilterSelection,
    onSelectionChange: (FilterSelection) -> Unit,
    fileRepository: FileRepository,
    views: List<SavedView>,
    shownVault: String?,
    /** The views note has a new view; read it again. */
    onViewSaved: () -> Unit,
    modifier: Modifier = Modifier,
    /** Whether the chosen tags may be saved as a quick view. */
    canSaveView: Boolean = true,
    /** Whether the tasks below can be selected; needs a [LocalTaskSelection]. */
    canSelect: Boolean = true,
    /** Further buttons at the end of the row, before the one to select tasks. */
    actions: (@Composable () -> Unit)? = null,
) {
    val taskSelection = LocalTaskSelection.current?.takeIf { canSelect }
    if (taskSelection?.active == true) {
        SelectionHeader(taskSelection, modifier)
        return
    }
    if (model.chips.isEmpty() && !model.filter.isActive) {
        if (taskSelection != null || actions != null) {
            Row(horizontalArrangement = Arrangement.End, modifier = modifier.fillMaxWidth()) {
                actions?.invoke()
                if (taskSelection != null) SelectButton(taskSelection)
            }
        }
        return
    }
    val alternatives = remember(model.filter) { model.filter.asViewAlternatives() }.takeIf { canSaveView }
    var showSave by rememberSaveable { mutableStateOf(false) }
    if (showSave && alternatives != null) {
        SaveFilterViewDialog(
            fileRepository = fileRepository,
            alternatives = alternatives,
            views = views,
            shownVault = shownVault,
            onSaved = {
                showSave = false
                onSelectionChange(it)
                onViewSaved()
            },
            onDismiss = { showSave = false },
        )
    }
    var openKey by rememberSaveable { mutableStateOf<String?>(null) }
    val openGroup = model.chips.firstOrNull { it.key == openKey } as? FilterChipItem.Group
    Column(verticalArrangement = Arrangement.spacedBy(4.dp), modifier = modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
          LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.weight(1f)) {
            items(model.chips, key = { it.key }) { chip ->
                when (chip) {
                    is FilterChipItem.View -> ChoiceChip(
                        label = chip.view.name,
                        selected = chip.viewKey == selection.viewKey,
                        onClick = { onSelectionChange(selection.toggleView(chip.viewKey)) },
                        favorite = true,
                    )
                    is FilterChipItem.Tag -> ChoiceChip(
                        label = "${chip.icon} ${chip.term.label}",
                        selected = chip.term.key in selection.tagKeys,
                        onClick = { onSelectionChange(selection.toggleTag(chip.term.key)) },
                        favorite = true,
                    )
                    is FilterChipItem.Group -> GroupChip(
                        group = chip,
                        selection = selection,
                        open = chip.key == openGroup?.key,
                        onClick = { openKey = chip.key.takeIf { it != openGroup?.key } },
                    )
                }
            }
          }
          actions?.invoke()
          if (taskSelection != null) SelectButton(taskSelection)
        }
        if (openGroup != null) {
            GroupPanel(openGroup, model, tasks, selection, onSelectionChange)
        }
        if (model.filter.isActive) {
            FilterSummary(
                model = model,
                onClear = { onSelectionChange(FilterSelection.NONE) },
                onSaveView = if (alternatives != null) ({ showSave = true }) else null,
            )
        }
    }
}

@Composable
private fun ChoiceChip(label: String, selected: Boolean, onClick: () -> Unit, favorite: Boolean = false) {
    val icon = if (selected) Icons.Filled.Check else Icons.Filled.Star.takeIf { favorite }
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(text = label, maxLines = 1) },
        leadingIcon = icon?.let {
            { Icon(imageVector = it, contentDescription = null, modifier = Modifier.size(FilterChipDefaults.IconSize)) }
        },
    )
}

/** The name of a group chip; the two groups without a name of their own have a fixed one. */
@Composable
fun filterGroupTitle(group: FilterChipItem.Group): String = when (group.key) {
    FilterChipItem.VIEWS_KEY -> stringResource(R.string.keyword_editor_views)
    FilterChipItem.OTHER_KEY -> "${group.icon} ${stringResource(R.string.filter_group_other)}"
    else -> "${group.icon} ${group.name}"
}

@Composable
private fun GroupChip(group: FilterChipItem.Group, selection: FilterSelection, open: Boolean, onClick: () -> Unit) {
    val chosen = group.terms.filter { it.key in selection.tagKeys }.map { it.label } +
        group.views.filter { FilterSelection.viewKeyOf(it) == selection.viewKey }.map { it.name }
    val title = filterGroupTitle(group)
    FilterChip(
        selected = chosen.isNotEmpty(),
        onClick = onClick,
        label = {
            Text(
                text = when (chosen.size) {
                    0 -> title
                    1 -> "$title: ${chosen.single()}"
                    else -> "$title: ${chosen.size}"
                },
                maxLines = 1,
            )
        },
        trailingIcon = {
            Icon(
                imageVector = if (open) Icons.Filled.ArrowDropUp else Icons.Filled.ArrowDropDown,
                contentDescription = stringResource(if (open) R.string.home_list_collapse else R.string.home_list_expand),
                modifier = Modifier.size(FilterChipDefaults.IconSize),
            )
        },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GroupPanel(
    group: FilterChipItem.Group,
    model: FilterBarModel,
    tasks: List<FilterTask>,
    selection: FilterSelection,
    onSelectionChange: (FilterSelection) -> Unit,
) {
    val counts = remember(tasks, model.filter, group) { FilterBar.counts(tasks, model.filter, group) }
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer)
            // Many tags must not push the tasks off the screen.
            .heightIn(max = 220.dp)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 12.dp, vertical = 4.dp),
    ) {
        group.views.forEach { view ->
            val key = FilterSelection.viewKeyOf(view)
            ChoiceChip(label = view.name, selected = key == selection.viewKey, onClick = { onSelectionChange(selection.toggleView(key)) })
        }
        group.terms.forEach { term ->
            ChoiceChip(
                label = "${term.label} · ${counts[term.key] ?: 0}",
                selected = term.key in selection.tagKeys,
                onClick = { onSelectionChange(selection.toggleTag(term.key)) },
            )
        }
    }
}

@Composable
private fun FilterSummary(model: FilterBarModel, onClear: () -> Unit, onSaveView: (() -> Unit)?) {
    val names = listOfNotNull(model.filter.view?.name) + model.filter.terms.map { it.label }
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Text(
            text = stringResource(R.string.filter_shown, model.shown, model.total) + " · " + names.joinToString(", "),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).padding(start = 4.dp),
        )
        if (onSaveView != null) {
            IconButton(onClick = onSaveView) {
                Icon(Icons.Filled.BookmarkAdd, contentDescription = stringResource(R.string.filter_save_view))
            }
        }
        TextButton(onClick = onClear) { Text(text = stringResource(R.string.tag_filter_clear)) }
    }
}

/**
 * The quick views of all vaults, the ones last read at once. They are read again when [refreshKey]
 * changes or another app changed them; the returned function does so after a view was saved.
 */
@Composable
fun rememberSavedViews(fileRepository: FileRepository, refreshKey: Any?): Pair<List<SavedView>, () -> Unit> {
    var version by remember { mutableIntStateOf(0) }
    val configVersion by FolderChangeCheck.configVersion.collectAsState()
    val views by produceState(fileRepository.cachedSavedViews() ?: emptyList(), refreshKey, version, configVersion) {
        val read = fileRepository.getSavedViews()
        if (read != value) value = read
    }
    val reload: () -> Unit = { version++ }
    return views to reload
}

/** Shown in place of the tasks when the filter leaves none. */
@Composable
fun FilterEmptyText(modifier: Modifier = Modifier) {
    Text(
        text = stringResource(R.string.tag_filter_empty),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier.padding(vertical = 16.dp),
    )
}

/**
 * Names the chosen filter and adds it to the views note of a vault: the one shown, or with all
 * vaults shown the one picked here. [onSaved] gets the new view's selection.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SaveFilterViewDialog(
    fileRepository: FileRepository,
    alternatives: List<List<String>>,
    views: List<SavedView>,
    shownVault: String?,
    onSaved: (FilterSelection) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val vaults = rememberVaults()
    val title = stringResource(R.string.keyword_editor_views)
    val folderWord = stringResource(R.string.keyword_editor_view_folder_word)
    val failed = stringResource(R.string.keyword_editor_save_failed)
    var name by rememberSaveable { mutableStateOf("") }
    var picked by rememberSaveable { mutableStateOf(shownVault) }
    var saving by remember { mutableStateOf(false) }
    val vault = vaults.firstOrNull { it.uri.toString() == picked } ?: vaults.firstOrNull { it.isDefault } ?: vaults.firstOrNull()
    // `:` ends the name in the note, see SavedViews.line.
    val cleanName = name.replace(":", "").trim()
    val taken = views.any { it.folder == vault?.uri?.toString() && it.name.trim().equals(cleanName, ignoreCase = true) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = stringResource(R.string.filter_save_view)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    singleLine = true,
                    label = { Text(text = stringResource(R.string.filter_save_view_name)) },
                    isError = taken,
                    supportingText = if (taken) {
                        { Text(text = stringResource(R.string.filter_save_view_taken)) }
                    } else {
                        null
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
                if (shownVault == null && vaults.size > 1) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        vaults.forEach { option ->
                            FilterChip(
                                selected = option.uri == vault?.uri,
                                onClick = { picked = option.uri.toString() },
                                label = { Text(text = option.name) },
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = cleanName.isNotEmpty() && !taken && vault != null && !saving,
                onClick = {
                    val target = vault ?: return@TextButton
                    saving = true
                    scope.launch {
                        fileRepository.editViewNote(target.uri, title) { lines ->
                            val note = TagDefinitionParser.parseNote(lines, folderTokens = true)
                            TagNoteEdits.addLine(
                                lines,
                                note,
                                note.editableGroups.lastOrNull(),
                                SavedViews.line(cleanName, alternatives, folderWord = folderWord),
                            )
                        }.onSuccess {
                            onSaved(FilterSelection(viewKey = cleanName.lowercase()))
                        }.onFailure {
                            saving = false
                            Toast.makeText(context, failed, Toast.LENGTH_LONG).show()
                        }
                    }
                },
            ) { Text(text = stringResource(R.string.action_save)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(text = stringResource(R.string.action_cancel)) }
        },
    )
}
