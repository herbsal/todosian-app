package com.isotjs.todosian.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Icon
import androidx.compose.material3.InputChip
import androidx.compose.material3.InputChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/** Width of the names in front of a row of choices ("Dauer", "Fällig"), so the rows line up. */
internal val MetaLabelWidth = 72.dp

/** A name in front of a row of choices that scrolls sideways when it doesn't fit. */
@Composable
internal fun MetaRow(label: String?, content: @Composable () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        if (label != null) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.width(MetaLabelWidth),
            )
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.weight(1f).horizontalScroll(rememberScrollState()),
        ) { content() }
    }
}

/** The symbol of a field: its emoji from the note, or the app's own icon. */
@Composable
internal fun MetaSymbol(emoji: String?, icon: ImageVector?, useEmoji: Boolean) {
    when {
        useEmoji && emoji != null -> Text(text = emoji, style = MaterialTheme.typography.bodyMedium)
        icon != null -> Icon(imageVector = icon, contentDescription = null, modifier = Modifier.size(InputChipDefaults.IconSize))
        emoji != null -> Text(text = emoji, style = MaterialTheme.typography.bodyMedium)
    }
}

/** A set value: filled, a tap changes it, ✕ removes it. */
@Composable
internal fun SetMetaChip(
    label: String,
    emoji: String?,
    icon: ImageVector?,
    useEmoji: Boolean,
    clearDescription: String,
    onClick: () -> Unit,
    onClear: () -> Unit,
) {
    InputChip(
        selected = true,
        onClick = onClick,
        label = { Text(text = label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        leadingIcon = { MetaSymbol(emoji, icon, useEmoji) },
        trailingIcon = {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(24.dp)
                    .clickable(role = Role.Button, onClickLabel = clearDescription, onClick = onClear),
            ) {
                Icon(Icons.Filled.Close, contentDescription = clearDescription, modifier = Modifier.size(InputChipDefaults.IconSize))
            }
        },
    )
}

/** A value not set yet: an outlined chip that opens its picker. */
@Composable
internal fun AddMetaChip(
    label: String,
    emoji: String? = null,
    icon: ImageVector? = null,
    useEmoji: Boolean = true,
    onClick: () -> Unit,
) {
    AssistChip(
        onClick = onClick,
        label = { if (label.isNotEmpty()) Text(text = label, maxLines = 1) },
        leadingIcon = if (emoji == null && icon == null) null else {
            { MetaSymbol(emoji, icon, useEmoji) }
        },
    )
}
