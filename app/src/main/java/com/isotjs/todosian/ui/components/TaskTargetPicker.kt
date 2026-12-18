package com.isotjs.todosian.ui.components

import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.ArrowDropUp
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.TextFormat
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.isotjs.todosian.R
import com.isotjs.todosian.data.Vault
import com.isotjs.todosian.data.model.Category
import com.isotjs.todosian.utils.ListFolders

/** Height of the open vault or list panel; with the keyboard open the sheet still fits on screen. */
private val PanelMaxHeight = 220.dp

private sealed interface TargetPanel {
    data object Vaults : TargetPanel
    data class Lists(val folder: String) : TargetPanel
}

/**
 * Where a new task goes: the vault (only with several vaults) and the list, side by side as chips.
 * Tapping a chip opens a panel right below them in the sheet, not a menu over it, so the text
 * field keeps the focus and the keyboard stays open. The lists are shown folder by folder.
 *
 * [lists] are the lists of the chosen vault. [target] is the list the task goes to now, null for
 * one not created yet ([fallbackLabel], else the Inbox). With a list named in the words
 * ([recognized]) or chosen ([chosen]), the panel also offers to ignore that.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TaskTargetPicker(
    vaults: List<Vault>,
    vault: Uri?,
    onVaultChange: (Uri) -> Unit,
    lists: List<Category>,
    target: Category?,
    recognized: Boolean,
    chosen: Boolean,
    onChoose: (Category) -> Unit,
    onIgnore: () -> Unit,
    fallbackLabel: String? = null,
) {
    var panel by remember { mutableStateOf<TargetPanel?>(null) }
    // The panel last opened, still shown while it closes.
    var lastPanel by remember { mutableStateOf<TargetPanel>(TargetPanel.Vaults) }
    fun show(next: TargetPanel?) {
        panel = next
        if (next != null) lastPanel = next
    }
    val showVault = vaults.size > 1
    val currentVault = vaults.firstOrNull { it.uri == vault } ?: vaults.firstOrNull { it.isDefault }
    val listLabel = target?.pathInVault?.substringAfterLast('/') ?: fallbackLabel ?: INBOX_LIST_NAME

    Column(modifier = Modifier.fillMaxWidth()) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            if (showVault && currentVault != null) {
                val open = panel == TargetPanel.Vaults
                FilterChip(
                    selected = open,
                    onClick = { show(if (open) null else TargetPanel.Vaults) },
                    label = { Text(currentVault.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    leadingIcon = { VaultDot(currentVault.colorIndex) },
                    trailingIcon = { OpenArrow(open) },
                )
            }
            val open = panel is TargetPanel.Lists
            FilterChip(
                selected = open,
                onClick = {
                    show(if (open) null else TargetPanel.Lists(target?.pathInVault?.let(ListFolders::parentOf).orEmpty()))
                },
                label = { Text(stringResource(R.string.quick_add_list_chip, listLabel), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                trailingIcon = { OpenArrow(open) },
                colors = FilterChipDefaults.filterChipColors(
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    labelColor = MaterialTheme.colorScheme.onSecondaryContainer,
                ),
            )
        }
        AnimatedVisibility(
            visible = panel != null,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut(),
        ) {
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
            ) {
                when (val p = lastPanel) {
                    TargetPanel.Vaults -> VaultPanel(
                        vaults = vaults,
                        selected = currentVault?.uri,
                        onSelect = { picked ->
                            show(null)
                            if (picked != currentVault?.uri) onVaultChange(picked)
                        },
                        onClose = { show(null) },
                    )
                    is TargetPanel.Lists -> ListPanel(
                        rootName = currentVault?.name.takeIf { showVault },
                        lists = lists,
                        folder = p.folder,
                        target = target,
                        canIgnore = recognized || chosen,
                        onOpenFolder = { show(TargetPanel.Lists(it)) },
                        onChoose = { category ->
                            show(null)
                            onChoose(category)
                        },
                        onIgnore = {
                            show(null)
                            onIgnore()
                        },
                        onClose = { show(null) },
                    )
                }
            }
        }
    }
}

@Composable
private fun OpenArrow(open: Boolean) {
    Icon(
        imageVector = if (open) Icons.Filled.ArrowDropUp else Icons.Filled.ArrowDropDown,
        contentDescription = null,
        modifier = Modifier.size(FilterChipDefaults.IconSize),
    )
}

@Composable
private fun PanelHeader(onClose: () -> Unit, content: @Composable () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(start = 4.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.weight(1f).horizontalScroll(rememberScrollState(), reverseScrolling = true),
        ) { content() }
        IconButton(onClick = onClose) {
            Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.target_picker_close))
        }
    }
}

@Composable
private fun VaultPanel(vaults: List<Vault>, selected: Uri?, onSelect: (Uri) -> Unit, onClose: () -> Unit) {
    Column {
        PanelHeader(onClose = onClose) {
            Text(
                text = stringResource(R.string.target_picker_vaults),
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.padding(start = 12.dp),
            )
        }
        LazyColumn(modifier = Modifier.heightIn(max = PanelMaxHeight)) {
            items(vaults, key = { it.uri.toString() }) { vault ->
                PanelRow(
                    leading = { VaultDot(vault.colorIndex) },
                    text = vault.name,
                    trailing = if (vault.uri == selected) {
                        { Icon(Icons.Filled.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary) }
                    } else {
                        null
                    },
                    onClick = { onSelect(vault.uri) },
                )
            }
        }
    }
}

@Composable
private fun ListPanel(
    rootName: String?,
    lists: List<Category>,
    folder: String,
    target: Category?,
    canIgnore: Boolean,
    onOpenFolder: (String) -> Unit,
    onChoose: (Category) -> Unit,
    onIgnore: () -> Unit,
    onClose: () -> Unit,
) {
    val level = remember(lists, folder) { ListFolders.levelOf(lists, folder) { it.pathInVault } }
    Column {
        // Where the panel is: the vault (or "Lists"), then each folder; tapping one goes back up to it.
        PanelHeader(onClose = onClose) {
            Crumb(text = rootName ?: stringResource(R.string.target_picker_lists), current = folder.isEmpty()) { onOpenFolder("") }
            FolderCrumbs(folder, onOpenFolder)
        }
        LazyColumn(modifier = Modifier.heightIn(max = PanelMaxHeight)) {
            if (canIgnore && folder.isEmpty()) {
                item(key = "ignore") {
                    PanelRow(
                        leading = { Icon(Icons.Outlined.TextFormat, contentDescription = null) },
                        text = stringResource(R.string.quick_add_list_not_recognized),
                        onClick = onIgnore,
                    )
                }
            }
            levelItems(level, folder, target, onOpenFolder, onChoose)
        }
    }
}

@Composable
private fun Crumb(text: String, current: Boolean, onClick: () -> Unit) {
    TextButton(onClick = onClick, enabled = !current) {
        Text(
            text = text,
            style = MaterialTheme.typography.titleSmall,
            color = if (current) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.primary,
            maxLines = 1,
        )
    }
}

@Composable
private fun PanelRow(
    leading: @Composable () -> Unit,
    text: String,
    onClick: () -> Unit,
    trailing: (@Composable () -> Unit)? = null,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
    ) {
        leading()
        Text(text = text, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        trailing?.invoke()
    }
}

@Composable
private fun CrumbArrow() {
    Icon(
        Icons.AutoMirrored.Filled.KeyboardArrowRight,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.size(16.dp),
    )
}

@Composable
private fun FolderCrumbs(folder: String, onOpenFolder: (String) -> Unit) {
    ListFolders.trail(folder).forEach { path ->
        CrumbArrow()
        Crumb(text = path.substringAfterLast('/'), current = path == folder) { onOpenFolder(path) }
    }
}

/** The subfolders and lists of one level: a folder opens, a list is chosen; [target] gets a check. */
private fun LazyListScope.levelItems(
    level: ListFolders.Level<Category>,
    folder: String,
    target: Category?,
    onOpenFolder: (String) -> Unit,
    onChoose: (Category) -> Unit,
) {
    items(level.folders, key = { "folder:" + it.path }) { sub ->
        PanelRow(
            leading = { Icon(Icons.Outlined.Folder, contentDescription = null) },
            text = sub.name,
            trailing = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = sub.listCount.toString(),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null)
                }
            },
            onClick = { onOpenFolder(sub.path) },
        )
    }
    items(level.lists, key = { "list:" + it.uri.toString() }) { category ->
        PanelRow(
            leading = { Icon(Icons.Outlined.Description, contentDescription = null) },
            text = ListFolders.nameIn(category.pathInVault, folder),
            trailing = if (category.uri == target?.uri) {
                { Icon(Icons.Filled.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary) }
            } else {
                null
            },
            onClick = { onChoose(category) },
        )
    }
    if (level.folders.isEmpty() && level.lists.isEmpty()) {
        item(key = "empty") {
            Text(
                text = stringResource(R.string.target_picker_empty),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            )
        }
    }
}

/**
 * Choosing a list on its own, e.g. where a task is moved: folder by folder like [TaskTargetPicker],
 * starting in the folder of [startFrom]. With several vaults the path starts with "Vaults", where
 * another vault can be opened.
 */
@Composable
internal fun ListBrowser(
    vaults: List<Vault>,
    lists: List<Category>,
    startFrom: Category?,
    onChoose: (Category) -> Unit,
    modifier: Modifier = Modifier,
) {
    val severalVaults = vaults.size > 1
    var vault by remember { mutableStateOf(startFrom?.vault ?: vaults.firstOrNull { it.isDefault }?.uri) }
    var folder by remember { mutableStateOf(startFrom?.pathInVault?.let(ListFolders::parentOf).orEmpty()) }
    var atVaults by remember { mutableStateOf(false) }
    val currentVault = vaults.firstOrNull { it.uri == vault }
    val vaultLists = remember(lists, vault, severalVaults) {
        if (!severalVaults || vault == null) lists else lists.filter { it.vault == vault }
    }
    val level = remember(vaultLists, folder) { ListFolders.levelOf(vaultLists, folder) { it.pathInVault } }
    Column(modifier = modifier) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState(), reverseScrolling = true),
        ) {
            if (severalVaults) {
                Crumb(text = stringResource(R.string.target_picker_vaults), current = atVaults) { atVaults = true }
                if (!atVaults) CrumbArrow()
            }
            if (!atVaults) {
                Crumb(
                    text = currentVault?.name?.takeIf { severalVaults } ?: stringResource(R.string.target_picker_lists),
                    current = folder.isEmpty(),
                ) { folder = "" }
                FolderCrumbs(folder) { folder = it }
            }
        }
        LazyColumn(modifier = Modifier.weight(1f, fill = false)) {
            if (atVaults) {
                items(vaults, key = { "vault:" + it.uri }) { item ->
                    PanelRow(
                        leading = { VaultDot(item.colorIndex) },
                        text = item.name,
                        trailing = if (item.uri == vault) {
                            { Icon(Icons.Filled.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary) }
                        } else {
                            null
                        },
                        onClick = {
                            if (item.uri != vault) {
                                vault = item.uri
                                folder = ""
                            }
                            atVaults = false
                        },
                    )
                }
            } else {
                levelItems(level, folder, target = null, onOpenFolder = { folder = it }, onChoose = onChoose)
            }
        }
    }
}
