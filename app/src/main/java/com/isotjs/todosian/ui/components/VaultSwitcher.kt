package com.isotjs.todosian.ui.components

import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AssistChip
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.isotjs.todosian.R
import com.isotjs.todosian.data.Vault

/**
 * The chip at the top of the home screen that picks which vault the app shows: all of them or
 * one. Hidden while there is only one vault.
 */
@Composable
fun VaultSwitcher(
    vaults: List<Vault>,
    selected: Uri?,
    openCounts: Map<Uri?, Int>,
    onSelect: (Uri?) -> Unit,
    onManage: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (vaults.size < 2) return
    var expanded by remember { mutableStateOf(false) }
    val current = vaults.firstOrNull { it.uri == selected }
    val allColors = vaults.map { it.colorIndex }
    Box(modifier = modifier) {
        AssistChip(
            onClick = { expanded = true },
            label = {
                Text(
                    text = current?.name ?: stringResource(R.string.vault_all),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.widthIn(max = 120.dp),
                )
            },
            leadingIcon = { VaultDot(current?.colorIndex, allColors = allColors) },
            trailingIcon = { Icon(Icons.Filled.ArrowDropDown, contentDescription = null) },
        )
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            VaultMenuItem(
                dot = { VaultDot(null, allColors = allColors) },
                name = stringResource(R.string.vault_all),
                detail = openLabel(openCounts.values.sum()),
                checked = current == null,
                onClick = {
                    expanded = false
                    onSelect(null)
                },
            )
            HorizontalDivider()
            vaults.forEach { vault ->
                VaultMenuItem(
                    dot = { VaultDot(vault.colorIndex) },
                    name = vault.name,
                    detail = openLabel(openCounts[vault.uri] ?: 0) +
                        if (vault.isDefault) " · " + stringResource(R.string.vault_default_short) else "",
                    checked = current?.uri == vault.uri,
                    onClick = {
                        expanded = false
                        onSelect(vault.uri)
                    },
                )
            }
            HorizontalDivider()
            DropdownMenuItem(
                text = { Text(stringResource(R.string.vault_manage)) },
                leadingIcon = { Icon(Icons.Filled.Settings, contentDescription = null) },
                onClick = {
                    expanded = false
                    onManage()
                },
            )
        }
    }
}

@Composable
private fun openLabel(count: Int): String = pluralStringResource(R.plurals.vault_open_count, count, count)

@Composable
private fun VaultMenuItem(dot: @Composable () -> Unit, name: String, detail: String, checked: Boolean, onClick: () -> Unit) {
    DropdownMenuItem(
        text = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                dot()
                Column {
                    Text(name)
                    Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        },
        trailingIcon = if (checked) {
            { Icon(Icons.Filled.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary) }
        } else {
            null
        },
        onClick = onClick,
        modifier = Modifier.padding(end = 4.dp),
    )
}

/** The vault a new task goes to, as a chip with the vault's dot; tapping it picks another vault. */
@Composable
fun VaultPickerChip(vaults: List<Vault>, selected: Uri?, onSelect: (Uri) -> Unit, modifier: Modifier = Modifier) {
    var expanded by remember { mutableStateOf(false) }
    val current = vaults.firstOrNull { it.uri == selected } ?: vaults.firstOrNull { it.isDefault }
    Box(modifier = modifier) {
        AssistChip(
            onClick = { expanded = true },
            label = { Text(stringResource(R.string.vault_chip, current?.name.orEmpty())) },
            leadingIcon = { VaultDot(current?.colorIndex) },
            trailingIcon = { Icon(Icons.Filled.ArrowDropDown, contentDescription = null) },
        )
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            vaults.forEach { vault ->
                DropdownMenuItem(
                    text = { Text(vault.name) },
                    leadingIcon = { VaultDot(vault.colorIndex) },
                    trailingIcon = if (vault.uri == current?.uri) {
                        { Icon(Icons.Filled.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary) }
                    } else {
                        null
                    },
                    onClick = {
                        expanded = false
                        onSelect(vault.uri)
                    },
                )
            }
        }
    }
}
