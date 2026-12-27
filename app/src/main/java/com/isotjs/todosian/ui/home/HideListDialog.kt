package com.isotjs.todosian.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.isotjs.todosian.R
import com.isotjs.todosian.data.model.Category
import com.isotjs.todosian.ui.settings.openCount
import com.isotjs.todosian.utils.HiddenLevel

/** Asks for whom [category] is hidden, and says what will no longer be seen. */
@Composable
internal fun HideListDialog(category: Category, onHide: (HiddenLevel) -> Unit, onDismiss: () -> Unit) {
    val count = category.openCount()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.hide_list_title, category.pathInVault.substringAfterLast('/'))) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    listOfNotNull(
                        stringResource(R.string.hide_list_body),
                        if (count.tasks > 0) pluralStringResource(R.plurals.hide_list_tasks, count.tasks, count.tasks) else null,
                        if (count.reminders > 0) pluralStringResource(R.plurals.hide_list_reminders, count.reminders, count.reminders) else null,
                    ).joinToString(" "),
                )
                Choice(R.string.hide_list_here, R.string.hide_list_here_detail) { onHide(HiddenLevel.HERE) }
                Choice(R.string.hide_list_everyone, R.string.hide_list_everyone_detail) { onHide(HiddenLevel.EVERYONE) }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}

@Composable
private fun Choice(title: Int, detail: Int, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
            Text(text = stringResource(title), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
            Text(
                text = stringResource(detail),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
