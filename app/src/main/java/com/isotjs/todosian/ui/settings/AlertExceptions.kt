package com.isotjs.todosian.ui.settings

import android.net.Uri
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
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
import com.isotjs.todosian.R
import com.isotjs.todosian.data.FileRepository
import com.isotjs.todosian.data.Vault
import com.isotjs.todosian.data.VaultSettings
import com.isotjs.todosian.data.model.Category
import com.isotjs.todosian.notifications.TaskReminderScheduler
import com.isotjs.todosian.ui.components.VaultDot
import com.isotjs.todosian.ui.components.rememberVaults
import com.isotjs.todosian.utils.AlertLevel
import com.isotjs.todosian.utils.AlertNode
import com.isotjs.todosian.utils.AlertRules
import com.isotjs.todosian.utils.AlertTree
import com.isotjs.todosian.utils.ListRuleKind

/** A row of the tree: a vault, folder or list of [vault]. */
internal data class AlertRow(val vault: Vault, val node: AlertNode)

/** What the page with the exceptions shows; [rows] is null while the lists load. */
internal class AlertExceptionsState(
    val kind: ListRuleKind,
    val rows: List<AlertRow>?,
    val query: MutableState<String>,
    val onToggle: (AlertRow) -> Unit,
    val onLevel: (AlertRow, AlertLevel) -> Unit,
)

/** How many folders and lists have a level of their own, over all vaults. */
@Composable
internal fun alertExceptionCount(kind: ListRuleKind): Int {
    val vaultSettings = VaultSettings.get(LocalContext.current)
    val version by vaultSettings.rulesVersion.collectAsState()
    val vaults = rememberVaults()
    return remember(kind, version, vaults) { vaults.sumOf { vaultSettings.listRules(kind, it.uri).levels.size } }
}

@Composable
internal fun rememberAlertExceptionsState(kind: ListRuleKind, fileRepository: FileRepository): AlertExceptionsState {
    val context = LocalContext.current
    val vaultSettings = VaultSettings.get(context)
    val version by vaultSettings.rulesVersion.collectAsState()
    val vaults = rememberVaults()
    val lists by produceState<List<Category>?>(initialValue = null) {
        // What the index knows shows at once; the look at the folders follows.
        value = fileRepository.getIndexedCategories().ifEmpty { null }
        value = fileRepository.getCategories().getOrNull() ?: value.orEmpty()
    }
    val query = remember { mutableStateOf("") }
    var expanded by remember {
        mutableStateOf(vaults.associate { it.uri to AlertTree.initiallyExpanded(vaultSettings.listRules(kind, it.uri)) })
    }
    val rows = remember(lists, version, vaults, query.value, expanded) {
        lists?.let { loaded ->
            val paths = loaded.groupBy({ it.vault }, { it.pathInVault })
            vaults.flatMap { vault ->
                AlertTree.rows(
                    paths = paths[vault.uri].orEmpty(),
                    rules = vaultSettings.listRules(kind, vault.uri),
                    expanded = expanded[vault.uri].orEmpty(),
                    query = query.value,
                ).map { AlertRow(vault, it) }
            }
        }
    }
    return AlertExceptionsState(
        kind = kind,
        rows = rows,
        query = query,
        onToggle = { row -> expanded = expanded.toggled(row.vault.uri, row.node.key) },
        onLevel = { row, level ->
            vaultSettings.changeListRules(kind, row.vault.uri) { it.with(row.node.key, level) }
            if (kind == ListRuleKind.ALERTS) TaskReminderScheduler.requestSync(context)
        },
    )
}

private fun Map<Uri, Set<String>>.toggled(vault: Uri, key: String): Map<Uri, Set<String>> {
    val open = this[vault].orEmpty()
    return this + (vault to if (key in open) open - key else open + key)
}

/** The folder tree with a level for each vault, folder and list; only visible rows are composed. */
internal fun LazyListScope.alertExceptionItems(state: AlertExceptionsState) {
    item(key = "hint") {
        Text(
            text = stringResource(if (state.kind == ListRuleKind.ALERTS) R.string.alert_exceptions_hint else R.string.settings_decision_lists_hint),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
        )
    }
    item(key = "search") {
        var query by state.query
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            singleLine = true,
            shape = MaterialTheme.shapes.extraLarge,
            placeholder = { Text(stringResource(R.string.alert_exceptions_search)) },
            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
            trailingIcon = if (query.isEmpty()) {
                null
            } else {
                {
                    IconButton(onClick = { query = "" }) {
                        Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.alert_exceptions_search_clear))
                    }
                }
            },
            modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
        )
    }
    val rows = state.rows
    if (rows == null) {
        item(key = "loading") { CircularProgressIndicator(modifier = Modifier.padding(16.dp).size(24.dp)) }
        return
    }
    if (rows.isEmpty()) {
        item(key = "empty") {
            Text(text = stringResource(R.string.alert_exceptions_nothing_found), modifier = Modifier.padding(16.dp))
        }
    }
    val searching = state.query.value.isNotBlank()
    items(rows, key = { "${it.vault.uri}|${it.node.key}" }) { row ->
        AlertRowItem(
            kind = state.kind,
            row = row,
            searching = searching,
            onToggle = { state.onToggle(row) },
            onLevel = { state.onLevel(row, it) },
        )
    }
}

@Composable
private fun AlertRowItem(kind: ListRuleKind, row: AlertRow, searching: Boolean, onToggle: () -> Unit, onLevel: (AlertLevel) -> Unit) {
    val node = row.node
    val isVault = node.key == AlertRules.ROOT
    val name = if (isVault) row.vault.name else node.name
    val canOpen = node.isFolder && !searching
    Surface(color = MaterialTheme.colorScheme.surfaceContainer, shape = MaterialTheme.shapes.medium) {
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
                    tint = MaterialTheme.colorScheme.primary,
                )
            } else {
                Spacer(Modifier.width(if (searching) 4.dp else 24.dp))
            }
            Box(modifier = Modifier.padding(horizontal = 6.dp).size(20.dp), contentAlignment = Alignment.Center) {
                if (isVault) {
                    VaultDot(row.vault.colorIndex)
                } else {
                    Icon(
                        imageVector = if (node.isFolder) Icons.Outlined.Folder else Icons.Outlined.Description,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Column(modifier = Modifier.weight(1f).padding(vertical = 8.dp)) {
                Text(
                    text = name,
                    style = MaterialTheme.typography.bodyLarge,
                    color = if (node.level == AlertLevel.NONE) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                alertRowDetail(row, searching)?.let { detail ->
                    Text(
                        text = detail,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            LevelButton(kind = kind, name = name, node = node, onLevel = onLevel)
        }
    }
}

@Composable
private fun alertRowDetail(row: AlertRow, searching: Boolean): String? {
    val node = row.node
    return when {
        node.missing -> stringResource(R.string.alert_exceptions_missing)
        node.exceptions > 0 -> pluralStringResource(R.plurals.alert_exceptions_count, node.exceptions, node.exceptions)
        node.isFolder && node.level != AlertLevel.ALL -> stringResource(R.string.alert_exceptions_folder_note)
        searching -> listOf(row.vault.name, AlertRules.parentOf(node.key).orEmpty().trim('/')).filter { it.isNotEmpty() }.joinToString(" › ")
        else -> null
    }
}

/**
 * Shows the level; a tap switches to the next one. A folder with exceptions asks first, because
 * the choice replaces them.
 */
@Composable
private fun LevelButton(kind: ListRuleKind, name: String, node: AlertNode, onLevel: (AlertLevel) -> Unit) {
    var choosing by remember { mutableStateOf(false) }
    val mixed = node.exceptions > 0
    val label = if (mixed) stringResource(R.string.alert_level_mixed) else alertLevelLabel(kind, node.level)
    val colors = MaterialTheme.colorScheme
    val (container, content) = when {
        mixed -> colors.surfaceContainerHighest to colors.onSurface
        node.level == AlertLevel.ALL -> colors.secondaryContainer to colors.onSecondaryContainer
        node.level == AlertLevel.REMINDERS -> colors.tertiaryContainer to colors.onTertiaryContainer
        else -> colors.surfaceContainerHighest to colors.onSurfaceVariant
    }
    Box {
        Surface(
            onClick = { if (mixed) choosing = true else onLevel(kind.next(node.level)) },
            shape = MaterialTheme.shapes.large,
            color = container,
            contentColor = content,
            modifier = Modifier.semantics { contentDescription = "$name: $label" },
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            )
        }
        DropdownMenu(expanded = choosing, onDismissRequest = { choosing = false }) {
            Text(
                text = stringResource(R.string.alert_exceptions_for_all_in, name),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            )
            kind.levels.forEach { level ->
                DropdownMenuItem(
                    text = { Text(alertLevelLabel(kind, level)) },
                    onClick = {
                        choosing = false
                        onLevel(level)
                    },
                )
            }
        }
    }
}

@Composable
private fun alertLevelLabel(kind: ListRuleKind, level: AlertLevel): String = stringResource(
    when {
        kind == ListRuleKind.DECISIONS -> if (level == AlertLevel.NONE) R.string.decision_lists_skip else R.string.decision_lists_ask
        level == AlertLevel.ALL -> R.string.alert_level_all
        level == AlertLevel.REMINDERS -> R.string.alert_level_reminders
        else -> R.string.alert_level_none
    },
)

private const val MAX_INDENT = 6
