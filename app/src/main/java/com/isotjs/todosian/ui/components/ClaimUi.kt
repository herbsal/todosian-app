package com.isotjs.todosian.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.unit.dp
import com.isotjs.todosian.R
import com.isotjs.todosian.utils.BatchEdit
import com.isotjs.todosian.utils.ClaimMode
import com.isotjs.todosian.utils.People
import com.isotjs.todosian.utils.TagDefinitions

/** Others are on the task already: take it instead of them or together? [names] null for several tasks. */
@Composable
internal fun ClaimQuestionDialog(names: String?, onAnswer: (ClaimMode) -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(text = if (names == null) stringResource(R.string.claim_ask_several) else stringResource(R.string.claim_ask_title, names))
        },
        confirmButton = {
            Column(modifier = Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Button(onClick = { onAnswer(ClaimMode.REPLACE) }, modifier = Modifier.fillMaxWidth()) {
                    Text(text = stringResource(R.string.claim_replace))
                }
                OutlinedButton(onClick = { onAnswer(ClaimMode.JOIN) }, modifier = Modifier.fillMaxWidth()) {
                    Text(text = stringResource(R.string.claim_join))
                }
                TextButton(onClick = onDismiss) { Text(text = stringResource(R.string.action_cancel)) }
            }
        },
    )
}

/** "I'll take it" for a task being edited; nothing when it is mine or nobody was chosen as "me". */
@Composable
internal fun ClaimButton(text: String, definitions: TagDefinitions, onTextChange: (String) -> Unit) {
    val me = definitions.me ?: return
    val assigned = remember(text, definitions) { People.assigned(text, definitions) }
    var asking by remember { mutableStateOf(false) }

    fun take(mode: ClaimMode) {
        asking = false
        People.claim(definitions, replace = mode == ClaimMode.REPLACE)?.let { onTextChange(BatchEdit.withTags(text, it)) }
    }

    if (asking) {
        ClaimQuestionDialog(names = assigned.joinToString(", ") { it.label }, onAnswer = { take(it) }, onDismiss = { asking = false })
    }
    if (me in assigned) return
    TextButton(onClick = { if (assigned.isEmpty()) take(ClaimMode.JOIN) else asking = true }) {
        Icon(imageVector = Icons.Filled.PersonAdd, contentDescription = null, modifier = Modifier.size(18.dp))
        Text(text = stringResource(R.string.claim_take), modifier = Modifier.padding(start = 8.dp))
    }
}
