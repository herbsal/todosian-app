package com.isotjs.todosian.ui.settings

import android.net.Uri
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.isotjs.todosian.R
import com.isotjs.todosian.data.FileRepository
import com.isotjs.todosian.data.VaultSettings
import com.isotjs.todosian.ui.components.VaultDot
import com.isotjs.todosian.utils.QuickListPattern
import java.time.LocalDate

/**
 * Everything about one vault on one page: name, color, Obsidian name, default, which notes are
 * shown, and removing it. Changes take effect right away.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun VaultDetailsDialog(
    folder: Uri,
    fileRepository: FileRepository,
    vaultCount: Int,
    hasPermission: Boolean,
    onSetDefault: (Uri) -> Unit,
    onRemove: (Uri) -> Unit,
    onDismiss: () -> Unit,
) {
    val vaultSettings = VaultSettings.get(LocalContext.current)
    vaultSettings.version.collectAsState().value
    val vault = vaultSettings.vault(folder)
    if (vault == null) {
        LaunchedEffect(folder) { onDismiss() }
        return
    }
    var editName by remember { mutableStateOf(false) }
    var editObsidianName by remember { mutableStateOf(false) }
    var editQuickList by remember { mutableStateOf(false) }
    var showContent by remember { mutableStateOf(false) }
    var confirmRemove by remember { mutableStateOf(false) }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
            Column(modifier = Modifier.fillMaxSize()) {
                TopAppBar(
                    title = {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            VaultDot(vault.colorIndex, size = 14.dp)
                            Text(vault.name)
                        }
                    },
                    navigationIcon = {
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.vault_details_close))
                        }
                    },
                )
                Column(modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
                    DetailRow(
                        title = stringResource(R.string.vault_name),
                        subtitle = vault.name,
                        onClick = { editName = true },
                    )
                    ListItem(
                        headlineContent = { Text(stringResource(R.string.vault_color)) },
                        supportingContent = {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.padding(top = 8.dp),
                            ) {
                                repeat(VaultSettings.VAULT_COLOR_COUNT) { index ->
                                    val selected = index == vault.colorIndex
                                    val description = stringResource(R.string.vault_color_option, index + 1)
                                    VaultDot(
                                        colorIndex = index,
                                        size = 28.dp,
                                        modifier = Modifier
                                            .border(
                                                width = if (selected) 3.dp else 0.dp,
                                                color = if (selected) MaterialTheme.colorScheme.onSurface else Color.Transparent,
                                                shape = CircleShape,
                                            )
                                            .clickable(role = Role.RadioButton) { vaultSettings.setColor(folder, index) }
                                            .semantics {
                                                this.selected = selected
                                                contentDescription = description
                                            },
                                    )
                                }
                            }
                        },
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    )
                    DetailRow(
                        title = stringResource(R.string.settings_obsidian_vault),
                        subtitle = vaultSettings.obsidianName(folder) ?: vault.folderName,
                        onClick = { editObsidianName = true },
                    )
                    DetailRow(
                        title = stringResource(R.string.vault_default),
                        subtitle = stringResource(R.string.vault_default_subtitle),
                        trailing = {
                            Switch(
                                checked = vault.isDefault,
                                enabled = !vault.isDefault,
                                onCheckedChange = { if (it) onSetDefault(folder) },
                            )
                        },
                    )
                    DetailRow(
                        title = stringResource(R.string.vault_quick_list),
                        subtitle = vaultSettings.quickListPattern(folder) ?: stringResource(R.string.vault_quick_list_none),
                        onClick = { editQuickList = true },
                    )
                    HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                    DetailRow(
                        title = stringResource(R.string.vault_content),
                        subtitle = vaultContentSummary(folder),
                        onClick = { showContent = true },
                    )
                    DetailRow(
                        title = stringResource(R.string.vault_folder),
                        subtitle = if (hasPermission) vault.folderName else stringResource(R.string.settings_status_permission_lost),
                    )
                    HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                    DetailRow(
                        title = stringResource(R.string.vault_remove),
                        subtitle = stringResource(if (vaultCount > 1) R.string.vault_remove_subtitle else R.string.vault_remove_only_one),
                        titleColor = if (vaultCount > 1) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                        onClick = if (vaultCount > 1) ({ confirmRemove = true }) else null,
                    )
                }
            }
        }
    }

    if (editName) {
        VaultTextDialog(
            title = stringResource(R.string.vault_name),
            hint = stringResource(R.string.vault_name_hint),
            current = vaultSettings.name(folder).orEmpty(),
            placeholder = vault.folderName,
            onSave = { vaultSettings.setName(folder, it) },
            onDismiss = { editName = false },
        )
    }
    if (editObsidianName) {
        VaultTextDialog(
            title = stringResource(R.string.settings_obsidian_vault),
            hint = stringResource(R.string.settings_obsidian_vault_hint),
            current = vaultSettings.obsidianName(folder).orEmpty(),
            placeholder = vault.folderName,
            onSave = { vaultSettings.setObsidianName(folder, it) },
            onDismiss = { editObsidianName = false },
        )
    }
    if (editQuickList) {
        QuickListDialog(
            current = vaultSettings.quickListPattern(folder).orEmpty(),
            onSave = { vaultSettings.setQuickListPattern(folder, it) },
            onDismiss = { editQuickList = false },
        )
    }
    if (showContent) {
        VaultContentDialog(folder = folder, folderName = vault.name, fileRepository = fileRepository, onDismiss = { showContent = false })
    }
    if (confirmRemove) {
        AlertDialog(
            onDismissRequest = { confirmRemove = false },
            title = { Text(stringResource(R.string.settings_extra_folder_remove_title, vault.name)) },
            text = {
                Text(
                    stringResource(
                        if (vault.isDefault) R.string.vault_remove_default_body else R.string.settings_extra_folder_remove_body,
                    ),
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmRemove = false
                    onRemove(folder)
                    onDismiss()
                }) { Text(stringResource(R.string.settings_extra_folder_remove)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmRemove = false }) { Text(stringResource(R.string.action_cancel)) }
            },
        )
    }
}

@Composable
private fun DetailRow(
    title: String,
    subtitle: String? = null,
    titleColor: Color = Color.Unspecified,
    onClick: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    ListItem(
        headlineContent = { Text(title, color = titleColor) },
        supportingContent = subtitle?.let { { Text(it) } },
        trailingContent = trailing,
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        modifier = if (onClick != null) Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick) else Modifier.fillMaxWidth(),
    )
}

/** One line of text for a vault setting; empty falls back to [placeholder]. */
@Composable
private fun VaultTextDialog(
    title: String,
    hint: String,
    current: String,
    placeholder: String,
    onSave: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var text by remember { mutableStateOf(current) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(hint, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    singleLine = true,
                    placeholder = { Text(placeholder) },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = {
                onSave(text.trim())
                onDismiss()
            }) { Text(stringResource(R.string.action_ok)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}

/** The quick-capture list of a vault: a path with date placeholders and, below it, the list it gives today. */
@Composable
private fun QuickListDialog(
    current: String,
    onSave: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var text by remember { mutableStateOf(current) }
    val today = remember { LocalDate.now() }
    val blank = text.isBlank()
    val resolved = if (blank) null else QuickListPattern.resolve(text, today)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.vault_quick_list)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    stringResource(R.string.vault_quick_list_hint),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    singleLine = true,
                    isError = !blank && resolved == null,
                    placeholder = { Text(stringResource(R.string.vault_quick_list_placeholder)) },
                    supportingText = {
                        Text(
                            when {
                                blank -> stringResource(R.string.vault_quick_list_none)
                                resolved == null -> stringResource(R.string.vault_quick_list_invalid)
                                else -> stringResource(R.string.vault_quick_list_preview, "$resolved.md")
                            },
                        )
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = blank || resolved != null,
                onClick = {
                    onSave(text.trim())
                    onDismiss()
                },
            ) { Text(stringResource(R.string.action_ok)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}
