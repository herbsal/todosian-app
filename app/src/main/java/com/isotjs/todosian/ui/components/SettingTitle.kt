package com.isotjs.todosian.ui.components

import androidx.annotation.ArrayRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.isotjs.todosian.R

/**
 * The name of a setting. With [info], short points on what the setting does, a small info button
 * follows the name and shows them; meant for settings whose name and subtitle do not say enough.
 */
@Composable
fun SettingTitle(title: String, @ArrayRes info: Int? = null, color: Color = Color.Unspecified) {
    if (info == null) {
        Text(text = title, color = color)
        return
    }
    var showInfo by rememberSaveable { mutableStateOf(false) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(text = title, color = color, modifier = Modifier.weight(1f, fill = false))
        IconButton(onClick = { showInfo = true }, modifier = Modifier.size(width = 40.dp, height = 32.dp)) {
            Icon(
                imageVector = Icons.Outlined.Info,
                contentDescription = stringResource(R.string.cd_setting_info, title),
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp),
            )
        }
    }
    if (showInfo) SettingInfoSheet(title = title, info = info, onDismiss = { showInfo = false })
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SettingInfoSheet(title: String, @ArrayRes info: Int, onDismiss: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(start = 24.dp, end = 24.dp, bottom = 24.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.semantics { heading() },
            )
            stringArrayResource(info).forEach { point ->
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(text = "•", style = MaterialTheme.typography.bodyLarge)
                    Text(text = point, style = MaterialTheme.typography.bodyLarge)
                }
            }
        }
    }
}
