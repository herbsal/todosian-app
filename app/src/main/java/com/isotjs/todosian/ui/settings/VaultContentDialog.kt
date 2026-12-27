package com.isotjs.todosian.ui.settings

import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.isotjs.todosian.R
import com.isotjs.todosian.data.FileRepository
import com.isotjs.todosian.data.VaultSettings
import com.isotjs.todosian.data.model.Category
import com.isotjs.todosian.utils.AlertRules
import com.isotjs.todosian.utils.HiddenLevel
import com.isotjs.todosian.utils.HiddenNode
import com.isotjs.todosian.utils.HiddenNotes
import com.isotjs.todosian.utils.HiddenTree
import com.isotjs.todosian.utils.OpenCount
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** One line on which notes of [folder] are read, e.g. "Subfolders on · hidden: Templates". */
@Composable
internal fun vaultContentSummary(folder: Uri): String {
    val vaultSettings = VaultSettings.get(LocalContext.current)
    vaultSettings.version.collectAsState().value
    val subfolders = stringResource(
        if (vaultSettings.includeSubfolders(folder)) R.string.vault_content_subfolders_on else R.string.vault_content_subfolders_off,
    )
    val hidden = vaultSettings.hiddenRules(folder).all.map(AlertRules::nameOf).sortedBy { it.lowercase() }
    if (hidden.isEmpty()) return subfolders
    val names = hidden.take(SUMMARY_NAMES).joinToString(", ") + if (hidden.size > SUMMARY_NAMES) " …" else ""
    return stringResource(R.string.vault_content_summary_hidden, subfolders, names)
}

/** The open tasks of the list, and how many of them have a reminder. */
internal fun Category.openCount(): OpenCount = OpenCount(openTodos.size, openTodos.count { it.reminder != null })

/** [VaultContentScreen] on top of the vault's settings. */
@Composable
internal fun VaultContentDialog(folder: Uri, fileRepository: FileRepository, onDismiss: () -> Unit) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        VaultContentScreen(folder = folder, fileRepository = fileRepository, onBack = onDismiss)
    }
}

/**
 * Which notes of one vault the app reads: subfolders, the template folder from Obsidian's
 * settings, and a folder tree to hide lists and folders. Takes effect right away. The tree opens
 * at the list [focus] (its path in the vault) and marks it.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun VaultContentScreen(folder: Uri, fileRepository: FileRepository, onBack: () -> Unit, focus: String? = null) {
    val vaultSettings = VaultSettings.get(LocalContext.current)
    val version by vaultSettings.version.collectAsState()
    val folderName = remember(folder, version) { vaultSettings.vault(folder)?.name.orEmpty() }
    LaunchedEffect(folder) { withContext(Dispatchers.IO) { vaultSettings.refreshTemplateFolders(folder, force = true) } }

    val includeSubfolders = vaultSettings.includeSubfolders(folder)
    val paths by produceState<List<String>?>(initialValue = null, folder, includeSubfolders) {
        value = fileRepository.listAllNotePaths(folder).getOrDefault(emptyList())
    }
    // Looks at the vault, so the lists hidden for everyone are up to date as well.
    val counts by produceState(initialValue = emptyMap<String, OpenCount>(), folder, version) {
        value = fileRepository.getCategories().getOrNull().orEmpty()
            .filter { it.vault == folder }
            .associate { it.pathInVault to it.openCount() }
    }
    val rules = remember(folder, version, paths) {
        val stored = vaultSettings.hiddenRules(folder)
        val known = paths.orEmpty()
        stored.copy(
            here = HiddenNotes.canonical(stored.here, known),
            everyone = HiddenNotes.canonical(stored.everyone, known),
            templates = HiddenNotes.canonical(stored.templates, known),
        )
    }
    var expanded by remember(folder) { mutableStateOf(HiddenTree.initiallyExpanded(rules) + focus?.let(HiddenNotes::foldersOf).orEmpty()) }
    var query by remember { mutableStateOf("") }
    var saving by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val rows = remember(paths, rules, expanded, counts, query) {
        paths?.let { HiddenTree.rows(it, rules, expanded, counts, query) }
    }
    val templates = vaultSettings.templateFolders(folder).sortedBy { it.lowercase() }

    val listState = rememberLazyListState()
    val focusIndex = rows?.indexOfFirst { it.key == focus } ?: -1
    var focused by remember(focus) { mutableStateOf(false) }
    LaunchedEffect(focusIndex >= 0) {
        if (focusIndex < 0 || focused) return@LaunchedEffect
        focused = true
        // Two rows above it stay in view, so its folder can be seen.
        listState.scrollToItem((ITEMS_ABOVE_ROWS + focusIndex - 2).coerceAtLeast(0))
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.vault_content_title, folderName)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.vault_details_close))
                    }
                },
            )
        },
    ) { padding ->
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            item(key = "switches") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SwitchLine(
                        title = stringResource(R.string.settings_include_subfolders),
                        subtitle = stringResource(R.string.settings_include_subfolders_subtitle),
                        checked = includeSubfolders,
                        onCheckedChange = { vaultSettings.setIncludeSubfolders(folder, it) },
                    )
                    SwitchLine(
                        title = stringResource(R.string.vault_content_hide_templates),
                        subtitle = if (templates.isEmpty()) {
                            stringResource(R.string.vault_content_templates_none)
                        } else {
                            stringResource(R.string.vault_content_templates_found, templates.joinToString(", "))
                        },
                        checked = vaultSettings.hideTemplates(folder),
                        onCheckedChange = { vaultSettings.setHideTemplates(folder, it) },
                    )
                    HorizontalDivider()
                    Text(text = stringResource(R.string.hidden_lists_title), style = MaterialTheme.typography.titleSmall)
                    Text(
                        text = stringResource(R.string.hidden_lists_hint),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (failed) {
                        Text(
                            text = stringResource(R.string.error_write_failed),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            }
            item(key = "search") { SearchField(query) { query = it } }
            when {
                rows == null -> item(key = "loading") { CircularProgressIndicator(Modifier.padding(16.dp)) }
                rows.isEmpty() -> item(key = "empty") {
                    Text(text = stringResource(R.string.alert_exceptions_nothing_found), modifier = Modifier.padding(16.dp))
                }
            }
            items(rows.orEmpty(), key = { "row|${it.key}" }) { node ->
                HiddenRow(
                    node = node,
                    searching = query.isNotBlank(),
                    isFocus = node.key == focus,
                    enabled = !saving,
                    onToggle = { expanded = if (node.key in expanded) expanded - node.key else expanded + node.key },
                    onLevel = { level ->
                        saving = true
                        scope.launch {
                            failed = fileRepository.setHidden(folder, node.key, level).isFailure
                            saving = false
                        }
                    },
                )
            }
        }
    }
}

@Composable
private fun SearchField(query: String, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = query,
        onValueChange = onChange,
        singleLine = true,
        shape = MaterialTheme.shapes.extraLarge,
        placeholder = { Text(stringResource(R.string.alert_exceptions_search)) },
        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
        trailingIcon = if (query.isEmpty()) {
            null
        } else {
            {
                IconButton(onClick = { onChange("") }) {
                    Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.alert_exceptions_search_clear))
                }
            }
        },
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
    )
}

@Composable
private fun HiddenRow(
    node: HiddenNode,
    searching: Boolean,
    isFocus: Boolean,
    enabled: Boolean,
    onToggle: () -> Unit,
    onLevel: (HiddenLevel) -> Unit,
) {
    val canOpen = node.isFolder && !searching
    val colors = MaterialTheme.colorScheme
    Surface(
        color = colors.surfaceContainer,
        shape = MaterialTheme.shapes.medium,
        border = if (isFocus) BorderStroke(2.dp, colors.primary) else null,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .clickable(
                    enabled = canOpen,
                    onClickLabel = stringResource(if (node.expanded) R.string.alert_exceptions_close else R.string.alert_exceptions_open),
                    onClick = onToggle,
                )
                .heightIn(min = 56.dp)
                // Deep folders stop moving right, so the names stay readable.
                .padding(start = 8.dp + 16.dp * node.depth.coerceAtMost(MAX_INDENT), end = 12.dp),
        ) {
            if (canOpen) {
                Icon(
                    imageVector = if (node.expanded) Icons.Filled.KeyboardArrowDown else Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = colors.primary,
                )
            } else {
                Spacer(Modifier.width(if (searching) 4.dp else 24.dp))
            }
            Icon(
                imageVector = if (node.isFolder) Icons.Outlined.Folder else Icons.Outlined.Description,
                contentDescription = null,
                tint = colors.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 6.dp).size(20.dp),
            )
            Column(modifier = Modifier.weight(1f).padding(vertical = 8.dp)) {
                Text(
                    text = node.name,
                    style = MaterialTheme.typography.bodyLarge,
                    color = if (node.isHidden) colors.onSurfaceVariant else colors.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                hiddenRowDetail(node, searching)?.let { detail ->
                    Text(text = detail, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                }
                if (isFocus && !node.isHidden) {
                    Text(
                        text = stringResource(R.string.hidden_focus_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.primary,
                    )
                }
            }
            // A folder above decides; showing the note again starts there.
            val hiddenBy = node.hiddenBy
            when {
                hiddenBy != null -> StateText(stringResource(R.string.hidden_by_folder, AlertRules.nameOf(hiddenBy)))
                node.isTemplates -> StateText(stringResource(R.string.hidden_as_templates))
                else -> HiddenLevelButton(node, enabled, onLevel)
            }
        }
    }
}

@Composable
private fun StateText(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.padding(start = 8.dp).width(96.dp),
    )
}

@Composable
private fun hiddenRowDetail(node: HiddenNode, searching: Boolean): String? {
    val parts = buildList {
        if (searching) AlertRules.parentOf(node.key).orEmpty().trim('/').takeIf { it.isNotEmpty() }?.let(::add)
        when {
            node.missing -> add(stringResource(R.string.alert_exceptions_missing))
            node.isHidden -> if (node.isFolder && node.hiddenBy == null) add(stringResource(R.string.alert_exceptions_folder_note))
            else -> {
                if (node.count.tasks > 0) add(openCountText(node.count))
                if (node.hiddenBelow > 0) add(pluralStringResource(R.plurals.hidden_below, node.hiddenBelow, node.hiddenBelow))
            }
        }
    }
    return parts.joinToString(" · ").ifEmpty { null }
}

/** For example "12 open · ⏰ 1". */
@Composable
private fun openCountText(count: OpenCount): String {
    val open = pluralStringResource(R.plurals.hidden_open_tasks, count.tasks, count.tasks)
    return if (count.reminders == 0) open else "$open · ⏰ ${count.reminders}"
}

/** Shows for whom the list or folder is hidden; a tap switches to the next level. */
@Composable
private fun HiddenLevelButton(node: HiddenNode, enabled: Boolean, onLevel: (HiddenLevel) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val (label, container, content) = when (node.level) {
        HiddenLevel.VISIBLE -> Triple(R.string.hidden_level_visible, colors.secondaryContainer, colors.onSecondaryContainer)
        HiddenLevel.HERE -> Triple(R.string.hidden_level_here, colors.tertiaryContainer, colors.onTertiaryContainer)
        HiddenLevel.EVERYONE -> Triple(R.string.hidden_level_everyone, colors.surfaceContainerHighest, colors.onSurfaceVariant)
    }
    val text = stringResource(label)
    Surface(
        onClick = { onLevel(node.level.next()) },
        enabled = enabled,
        shape = MaterialTheme.shapes.large,
        color = container,
        contentColor = content,
        modifier = Modifier.semantics { contentDescription = "${node.name}: $text" },
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
        )
    }
}

@Composable
private fun SwitchLine(title: String, subtitle: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.bodyLarge)
            Text(text = subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

private const val MAX_INDENT = 6

/** The switches and the search field. */
private const val ITEMS_ABOVE_ROWS = 2
private const val SUMMARY_NAMES = 3
