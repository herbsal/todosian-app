package com.isotjs.todosian.ui.components

import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.isotjs.todosian.R
import com.isotjs.todosian.data.FileRepository
import com.isotjs.todosian.data.NoteChangedException
import com.isotjs.todosian.utils.NoteLines
import com.isotjs.todosian.utils.SubtaskTemplate
import com.isotjs.todosian.utils.SubtaskTemplates
import com.isotjs.todosian.utils.SubtaskWords
import kotlinx.coroutines.launch

/** A template being edited; [old] is the one of the note it replaces, null for a new one. */
private data class TemplateEdit(val old: SubtaskTemplate?, val template: SubtaskTemplate)

/** The templates note of a vault: each template can be changed here as well as in Obsidian. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun SubtaskTemplatesDialog(
    fileRepository: FileRepository,
    onDismiss: () -> Unit,
    /** The vault shown at first; null: the main one. */
    initialFolder: Uri? = null,
    /** Opens with this one to be added. */
    newTemplate: SubtaskTemplate? = null,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val noteTitle = stringResource(R.string.subtask_templates_title)
    val saveFailed = stringResource(R.string.keyword_editor_save_failed)
    val noteChanged = stringResource(R.string.keyword_editor_note_changed)
    val exampleLines = stringArrayResource(R.array.subtask_templates_example_lines)

    val folders by produceState(emptyList<Pair<Uri, String>>()) {
        value = (listOfNotNull(fileRepository.getFolderUri()) + fileRepository.getExtraFolderUris()).distinct()
            .map { it to (fileRepository.getFolderDisplayName(it).getOrNull() ?: it.toString()) }
    }
    var folder by remember { mutableStateOf(initialFolder ?: fileRepository.getFolderUri()) }
    // Null until the note is read.
    var lines by remember { mutableStateOf<List<String>?>(null) }
    var edit by remember { mutableStateOf(newTemplate?.let { TemplateEdit(null, it) }) }
    LaunchedEffect(folder) {
        lines = null
        lines = folder?.let { fileRepository.readTemplateNote(it) }
    }

    fun change(update: (List<String>) -> List<String>?) {
        val uri = folder ?: return
        scope.launch {
            fileRepository.editTemplateNote(uri, noteTitle, update)
                .onSuccess {
                    lines = it
                    edit = null
                    // Only this template was to be saved.
                    if (newTemplate != null) onDismiss()
                }
                .onFailure { error ->
                    Toast.makeText(context, if (error is NoteChangedException) noteChanged else saveFailed, Toast.LENGTH_LONG).show()
                    lines = fileRepository.readTemplateNote(uri)
                }
        }
    }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text(text = noteTitle) },
                    navigationIcon = {
                        IconButton(onClick = onDismiss) { Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.keyword_editor_close)) }
                    },
                )
            },
            modifier = Modifier.fillMaxSize(),
        ) { padding ->
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .padding(padding)
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 8.dp),
            ) {
                if (folders.size > 1) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        folders.forEach { (uri, name) ->
                            FilterChip(selected = uri == folder, onClick = { folder = uri }, label = { Text(text = name) })
                        }
                    }
                }
                val templates = remember(lines) { lines?.let(SubtaskTemplates::parse) } ?: return@Column
                if (templates.isEmpty()) {
                    Text(text = stringResource(R.string.subtask_templates_empty))
                    TextButton(onClick = { change { NoteLines.append(it, exampleLines.toList()) } }) {
                        Text(text = stringResource(R.string.subtask_templates_examples))
                    }
                }
                templates.forEach { template ->
                    Card(onClick = { edit = TemplateEdit(template, template) }, modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text(text = template.name, style = MaterialTheme.typography.titleMedium)
                            if (template.words.isNotEmpty()) {
                                Text(
                                    text = template.words.joinToString(),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Text(
                                text = template.steps.joinToString(" · "),
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
                TextButton(onClick = { edit = TemplateEdit(null, SubtaskTemplate("")) }) {
                    Icon(Icons.Filled.Add, contentDescription = null)
                    Text(text = stringResource(R.string.subtask_templates_new), modifier = Modifier.padding(start = 8.dp))
                }
            }
        }
    }

    edit?.let { current ->
        TemplateEditDialog(
            edit = current,
            onSave = { template -> change { SubtaskTemplates.put(it, current.old, template) } },
            onDelete = current.old?.let { old -> { change { SubtaskTemplates.remove(it, old) } } },
            onDismiss = { if (newTemplate != null) onDismiss() else edit = null },
        )
    }
}

@Composable
private fun TemplateEditDialog(edit: TemplateEdit, onSave: (SubtaskTemplate) -> Unit, onDelete: (() -> Unit)?, onDismiss: () -> Unit) {
    var name by remember(edit) { mutableStateOf(edit.template.name) }
    var words by remember(edit) { mutableStateOf(edit.template.words.joinToString()) }
    var steps by remember(edit) { mutableStateOf(edit.template.steps.joinToString("\n")) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = stringResource(if (edit.old == null) R.string.subtask_templates_new else R.string.subtask_templates_edit)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.verticalScroll(rememberScrollState())) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = TaskTextField.oneLine(it) },
                    label = { Text(text = stringResource(R.string.subtask_templates_name)) },
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = words,
                    onValueChange = { words = TaskTextField.oneLine(it) },
                    label = { Text(text = stringResource(R.string.subtask_templates_words)) },
                    supportingText = { Text(text = stringResource(R.string.subtask_templates_words_hint)) },
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = steps,
                    onValueChange = { steps = it },
                    label = { Text(text = stringResource(R.string.subtask_templates_steps)) },
                    minLines = 3,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val wordList = words.split(',').map { it.trim() }.filter { it.isNotEmpty() }
                    onSave(SubtaskTemplate(name.trim(), wordList, SubtaskWords.lines(steps)))
                },
                enabled = name.isNotBlank() && steps.isNotBlank(),
            ) { Text(text = stringResource(R.string.action_save)) }
        },
        dismissButton = {
            if (onDelete != null) TextButton(onClick = onDelete) { Text(text = stringResource(R.string.subtask_templates_delete)) }
            TextButton(onClick = onDismiss) { Text(text = stringResource(R.string.action_cancel)) }
        },
    )
}
