package com.isotjs.todosian.ui.settings

import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.isotjs.todosian.R
import com.isotjs.todosian.data.VaultSettings
import com.isotjs.todosian.data.settings.normalizeFolderPath
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** One line on which notes of [folder] are read, e.g. "Subfolders on · hidden: Templates". */
@Composable
internal fun vaultContentSummary(folder: Uri): String {
    val vaultSettings = VaultSettings.get(LocalContext.current)
    vaultSettings.version.collectAsState().value
    val subfolders = stringResource(
        if (vaultSettings.includeSubfolders(folder)) R.string.vault_content_subfolders_on else R.string.vault_content_subfolders_off,
    )
    val hidden = vaultSettings.scope(folder).excluded.sortedBy { it.lowercase() }
    return if (hidden.isEmpty()) subfolders else stringResource(R.string.vault_content_summary_hidden, subfolders, hidden.joinToString(", "))
}

/**
 * Which notes of one vault the app reads: subfolders, the template folder from Obsidian's
 * settings and folders the user hides. Takes effect right away.
 */
@Composable
internal fun VaultContentDialog(folder: Uri, folderName: String, onDismiss: () -> Unit) {
    val vaultSettings = VaultSettings.get(LocalContext.current)
    vaultSettings.version.collectAsState().value
    LaunchedEffect(folder) { withContext(Dispatchers.IO) { vaultSettings.refreshTemplateFolders(folder, force = true) } }

    val templates = vaultSettings.templateFolders(folder).sortedBy { it.lowercase() }
    val excluded = vaultSettings.excludedFolders(folder)
    var input by remember { mutableStateOf("") }
    fun add() {
        val path = normalizeFolderPath(input)
        if (path.isNotEmpty()) vaultSettings.setExcludedFolders(folder, excluded + path)
        input = ""
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.vault_content_title, folderName)) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                SwitchLine(
                    title = stringResource(R.string.settings_include_subfolders),
                    subtitle = stringResource(R.string.settings_include_subfolders_subtitle),
                    checked = vaultSettings.includeSubfolders(folder),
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
                Text(text = stringResource(R.string.settings_excluded_folders), style = MaterialTheme.typography.titleSmall)
                Text(
                    text = stringResource(R.string.settings_excluded_folders_hint),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                excluded.sortedBy { it.lowercase() }.forEach { path ->
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Text(text = path, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                        IconButton(onClick = { vaultSettings.setExcludedFolders(folder, excluded - path) }) {
                            Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.settings_excluded_folders_remove, path))
                        }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = input,
                        onValueChange = { input = it },
                        singleLine = true,
                        placeholder = { Text(stringResource(R.string.settings_excluded_folders_placeholder)) },
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { add() }),
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(onClick = { add() }, enabled = normalizeFolderPath(input).isNotEmpty()) {
                        Icon(Icons.Filled.Add, contentDescription = stringResource(R.string.settings_excluded_folders_add))
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                add()
                onDismiss()
            }) { Text(stringResource(R.string.action_ok)) }
        },
    )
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
