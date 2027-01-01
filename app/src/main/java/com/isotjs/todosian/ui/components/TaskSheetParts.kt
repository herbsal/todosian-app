package com.isotjs.todosian.ui.components

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.isotjs.todosian.R

/** The heading of a sheet to add or edit a task, with ✕ to close it. */
@Composable
internal fun TaskSheetTitle(text: String, onClose: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        // The symbol, not the space around it, lines up with the field below.
        IconButton(onClick = onClose, modifier = Modifier.offset(x = (-8).dp).size(40.dp)) {
            Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.target_picker_close))
        }
        // Beside up to three round buttons: smaller rather than cut off.
        BasicText(
            text = text,
            style = MaterialTheme.typography.titleLarge.copy(color = MaterialTheme.colorScheme.onSurface),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            autoSize = TextAutoSize.StepBased(minFontSize = 14.sp, maxFontSize = 22.sp, stepSize = 1.sp),
        )
    }
}

/** The last row of such a sheet: [start] on the left, "Save" on the right. */
@Composable
internal fun TaskSheetFooter(saveEnabled: Boolean, onSave: () -> Unit, start: @Composable () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(top = 16.dp)) {
        Row(modifier = Modifier.weight(1f)) { start() }
        Button(onClick = onSave, enabled = saveEnabled, modifier = Modifier.padding(start = 8.dp)) {
            Text(text = stringResource(R.string.action_save))
        }
    }
}

/** Asks before a changed task is closed without saving. */
@Composable
internal fun DiscardDraftDialog(onDiscard: () -> Unit, onKeep: () -> Unit) {
    AlertDialog(
        onDismissRequest = onKeep,
        title = { Text(text = stringResource(R.string.category_discard_draft_title)) },
        text = { Text(text = stringResource(R.string.category_discard_draft_message)) },
        confirmButton = {
            TextButton(onClick = onDiscard) { Text(text = stringResource(R.string.category_discard_draft_discard)) }
        },
        dismissButton = {
            TextButton(onClick = onKeep) { Text(text = stringResource(R.string.category_discard_draft_keep)) }
        },
    )
}
