package com.isotjs.todosian.ui.settings

import android.net.Uri
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.isotjs.todosian.R
import com.isotjs.todosian.data.FileRepository
import com.isotjs.todosian.data.PeopleSettings
import com.isotjs.todosian.data.PreferencesManager
import com.isotjs.todosian.data.Vault
import com.isotjs.todosian.notifications.TaskReminderScheduler
import com.isotjs.todosian.ui.components.rememberVaults
import com.isotjs.todosian.utils.Me
import com.isotjs.todosian.utils.People
import com.isotjs.todosian.utils.PersonScope
import com.isotjs.todosian.utils.TagDefinitionParser
import com.isotjs.todosian.utils.TagDefinitions
import com.isotjs.todosian.utils.TagTerm
import kotlinx.coroutines.launch

/** A vault with the people its tasks can be assigned to; without its [ownNote] they are the default vault's. */
internal data class VaultPeople(val vault: Vault, val definitions: TagDefinitions, val ownNote: Boolean)

/** The people of every vault; null until read. [version] reads them again. */
@Composable
internal fun rememberVaultPeople(fileRepository: FileRepository, version: Int = 0): List<VaultPeople>? {
    val vaults = rememberVaults()
    var people by remember { mutableStateOf<List<VaultPeople>?>(null) }
    LaunchedEffect(vaults, version) {
        val default = vaults.firstOrNull { it.isDefault }?.let { TagDefinitionParser.parse(fileRepository.readTagNote(it.uri)) }
        people = vaults.map { vault ->
            // As everywhere: a vault without its own tag note uses the default vault's.
            val lines = fileRepository.readTagNote(vault.uri)
            if (lines.isEmpty()) {
                VaultPeople(vault, default ?: TagDefinitions.EMPTY, ownNote = false)
            } else {
                VaultPeople(vault, TagDefinitionParser.parse(lines), ownNote = true)
            }
        }
    }
    return people
}

/** Everyone in [vaults], each person once. */
private fun everyone(vaults: List<VaultPeople>): List<TagTerm> =
    vaults.flatMap { it.definitions.people }.distinctBy { it.primaryTag.lowercase() }

/** Settings → People: who uses this device, and what the app does with it. */
@Composable
internal fun PeopleSection(fileRepository: FileRepository, preferencesManager: PreferencesManager, onEditPeople: () -> Unit, editorOpen: Boolean) {
    val context = LocalContext.current
    val people = remember { PeopleSettings.get(context) }
    val version by people.version.collectAsState()
    var added by remember { mutableIntStateOf(0) }
    // Read again after the tag editor was open or a person was added.
    val vaults = rememberVaultPeople(fileRepository, added * 2 + if (editorOpen) 1 else 0).orEmpty()
    val several = vaults.size > 1
    val me = remember(version) { people.me }
    var choosing by remember { mutableStateOf(false) }
    var choosingFor by remember { mutableStateOf<VaultPeople?>(null) }
    var scopeFor by remember { mutableStateOf<VaultPeople?>(null) }
    var scopes by remember { mutableIntStateOf(0) }

    if (choosing) WhoAmIDialog(fileRepository, vaults, onAdded = { added++ }, onDismiss = { choosing = false })
    choosingFor?.let { chosen ->
        PersonChoiceDialog(
            title = stringResource(R.string.people_me_in, chosen.vault.name),
            persons = chosen.definitions.people,
            selected = people.meIn(chosen.vault.uri)?.termIn(chosen.definitions),
            onChoose = {
                people.setMeIn(chosen.vault.uri, Me.of(it))
                TaskReminderScheduler.requestSync(context)
                choosingFor = null
            },
            onDismiss = { choosingFor = null },
        )
    }
    scopeFor?.let { chosen ->
        PersonScopeDialog(
            definitions = chosen.definitions,
            me = people.meIn(chosen.vault.uri)?.termIn(chosen.definitions),
            initial = preferencesManager.getPersonScope(chosen.vault.uri),
            onDismiss = { scopeFor = null },
            onSave = { scope ->
                preferencesManager.savePersonScope(chosen.vault.uri, scope)
                scopes++
                scopeFor = null
                TaskReminderScheduler.requestSync(context)
            },
        )
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SettingsGroup(title = null) {
            SettingsNavRow(
                icon = Icons.Filled.Person,
                title = stringResource(R.string.people_me),
                info = R.array.info_people_me,
                subtitle = me?.label ?: stringResource(R.string.people_me_none),
                onClick = { choosing = true },
            )
            if (me != null && several) {
                // Where the person goes by another name, or was set to one.
                vaults.filter { it.definitions.people.isNotEmpty() }
                    .filter { me.termIn(it.definitions) == null || people.meIn(it.vault.uri) != me }
                    .forEach { entry ->
                        SettingsDivider()
                        SettingsNavRow(
                            icon = Icons.Filled.Person,
                            title = stringResource(R.string.people_me_in, entry.vault.name),
                            subtitle = people.meIn(entry.vault.uri)?.termIn(entry.definitions)?.label ?: stringResource(R.string.people_me_none),
                            onClick = { choosingFor = entry },
                        )
                    }
            }
            SettingsDivider()
            SettingsNavRow(
                icon = Icons.Filled.People,
                title = stringResource(R.string.people_edit),
                subtitle = everyone(vaults).joinToString(", ") { it.label }.ifEmpty { stringResource(R.string.people_none_yet) },
                onClick = onEditPeople,
            )
        }

        SettingsGroup(title = stringResource(R.string.people_capture)) {
            SettingsSwitchRow(
                icon = Icons.Filled.AutoAwesome,
                title = stringResource(R.string.people_recognize_me),
                info = R.array.info_people_recognize,
                subtitle = stringResource(R.string.people_recognize_me_subtitle),
                checked = remember(version) { people.recognizeMe },
                enabled = me != null,
                onCheckedChange = { people.recognizeMe = it },
            )
        }

        SettingsGroup(title = stringResource(R.string.people_assign_me), info = R.array.info_people_assign) {
            vaults.forEachIndexed { index, entry ->
                if (index > 0) SettingsDivider()
                val term = people.meIn(entry.vault.uri)?.termIn(entry.definitions)
                SettingsSwitchRow(
                    icon = Icons.Filled.PersonAdd,
                    title = entry.vault.name,
                    subtitle = if (term == null) stringResource(R.string.people_assign_me_nobody) else null,
                    checked = term != null && remember(version, entry) { people.assignsMe(entry.vault.uri) },
                    enabled = term != null,
                    onCheckedChange = { people.setAssignsMe(entry.vault.uri, it) },
                )
            }
        }

        SettingsGroup(title = stringResource(R.string.people_others)) {
            SettingsSwitchRow(
                icon = Icons.Filled.NotificationsActive,
                title = stringResource(R.string.people_claim_in_alerts),
                info = R.array.info_people_claim,
                subtitle = stringResource(R.string.people_claim_in_alerts_subtitle),
                checked = remember(version) { people.claimInAlerts },
                enabled = me != null,
                onCheckedChange = { people.claimInAlerts = it },
            )
            SettingsDivider()
            SettingsSwitchRow(
                icon = Icons.Filled.Campaign,
                title = stringResource(R.string.people_tell_taken),
                info = R.array.info_people_tell_taken,
                subtitle = stringResource(R.string.people_tell_taken_subtitle),
                checked = remember(version) { people.tellWhenTaken },
                onCheckedChange = { people.tellWhenTaken = it },
            )
        }

        SettingsGroup(title = stringResource(R.string.settings_person_scope), info = R.array.info_people_scope) {
            vaults.forEachIndexed { index, entry ->
                if (index > 0) SettingsDivider()
                val scope = remember(scopes, entry) { preferencesManager.getPersonScope(entry.vault.uri) }
                SettingsNavRow(
                    icon = Icons.Filled.NotificationsActive,
                    title = entry.vault.name,
                    subtitle = personScopeSummary(scope, entry.definitions),
                    onClick = { scopeFor = entry },
                )
            }
        }
    }
}

/** "Who are you?" with everyone in the vaults, and a way to add someone. */
@Composable
internal fun WhoAmIDialog(fileRepository: FileRepository, vaults: List<VaultPeople>, onAdded: () -> Unit, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val people = remember { PeopleSettings.get(context) }
    var adding by remember { mutableStateOf(false) }

    fun choose(term: TagTerm?) {
        people.me = term?.let(Me::of)
        // What counts as new for me, and the buttons in notifications, follow from it.
        TaskReminderScheduler.requestSync(context)
        onDismiss()
    }

    if (adding) {
        AddPersonDialog(
            fileRepository = fileRepository,
            // A new tag note in the other vaults would end their use of the default vault's tags.
            vaults = vaults.filter { it.ownNote || it.vault.isDefault },
            onAdded = { term ->
                onAdded()
                choose(term)
            },
            onDismiss = { adding = false },
        )
        return
    }
    val persons = remember(vaults) { everyone(vaults) }
    PersonChoiceDialog(
        title = stringResource(R.string.people_who_title),
        persons = persons,
        selected = people.me?.termIn(TagDefinitions(vaults.flatMap { it.definitions.groups })),
        onChoose = { choose(it) },
        onDismiss = onDismiss,
        onNobody = { choose(null) },
        onAdd = { adding = true },
    )
}

@Composable
private fun PersonChoiceDialog(
    title: String,
    persons: List<TagTerm>,
    selected: TagTerm?,
    onChoose: (TagTerm) -> Unit,
    onDismiss: () -> Unit,
    onNobody: (() -> Unit)? = null,
    onAdd: (() -> Unit)? = null,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = title) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                if (persons.isEmpty()) Text(text = stringResource(R.string.people_who_empty))
                persons.forEach { person ->
                    PersonRow(person.label, person.primaryTag, selected = selected?.matches(person.primaryTag) == true) { onChoose(person) }
                }
                if (onNobody != null && persons.isNotEmpty()) {
                    PersonRow(stringResource(R.string.people_me_none), detail = null, selected = selected == null, onClick = onNobody)
                }
                if (onAdd != null) TextButton(onClick = onAdd) { Text(text = stringResource(R.string.people_add)) }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(text = stringResource(R.string.action_cancel)) }
        },
    )
}

@Composable
private fun PersonRow(label: String, detail: String?, selected: Boolean, onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .heightIn(min = 52.dp),
    ) {
        RadioButton(selected = selected, onClick = null)
        Column(modifier = Modifier.padding(start = 12.dp)) {
            Text(text = label)
            if (detail != null) {
                Text(text = detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/** Adds a person to the tag note of the chosen vaults, so the other devices know them too. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AddPersonDialog(
    fileRepository: FileRepository,
    vaults: List<VaultPeople>,
    onAdded: (TagTerm) -> Unit,
    onDismiss: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val noteTitle = stringResource(R.string.keyword_editor_note_title)
    val groupName = stringResource(R.string.people_group_name)
    var name by remember { mutableStateOf("") }
    var failed by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var chosen by remember {
        val known = vaults.filter { it.definitions.people.isNotEmpty() }.ifEmpty { vaults.filter { it.vault.isDefault } }
        mutableStateOf<Set<Uri>>(known.mapTo(HashSet()) { it.vault.uri })
    }

    fun save() {
        saving = true
        scope.launch {
            var person: TagTerm? = null
            var allWritten = true
            vaults.filter { it.vault.uri in chosen }.forEach { entry ->
                val result = fileRepository.editTagNote(entry.vault.uri, noteTitle) { lines ->
                    People.add(lines, name, groupName)?.let { (written, term) ->
                        if (person == null) person = term
                        written
                    }
                }
                if (result.isFailure) allWritten = false
            }
            saving = false
            val term = person
            // Added in one vault but not in another: there they were known already, or it can be done again.
            if (term == null || (!allWritten && chosen.size == 1)) failed = true else onAdded(term)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = stringResource(R.string.people_add)) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                OutlinedTextField(
                    value = name,
                    onValueChange = {
                        name = it
                        failed = false
                    },
                    singleLine = true,
                    isError = failed,
                    label = { Text(text = stringResource(R.string.people_add_name)) },
                    supportingText = if (failed) {
                        { Text(text = stringResource(R.string.people_add_failed)) }
                    } else {
                        null
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
                if (vaults.size > 1) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
                        vaults.forEach { entry ->
                            val uri = entry.vault.uri
                            FilterChip(
                                selected = uri in chosen,
                                onClick = { chosen = if (uri in chosen) chosen - uri else chosen + uri },
                                label = { Text(text = entry.vault.name) },
                            )
                        }
                    }
                }
                Text(
                    text = stringResource(R.string.people_add_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { save() }, enabled = name.isNotBlank() && chosen.isNotEmpty() && !saving) {
                Text(text = stringResource(R.string.action_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(text = stringResource(R.string.action_cancel)) }
        },
    )
}

/** On the home screen, once: the vaults know people, but not which of them uses this device. */
@Composable
internal fun WhoAreYouHint(fileRepository: FileRepository, modifier: Modifier = Modifier) {
    val people = PeopleSettings.get(LocalContext.current)
    val version by people.version.collectAsState()
    if (remember(version) { people.askedWho || people.me != null }) return
    val vaults = rememberVaultPeople(fileRepository).orEmpty()
    if (vaults.none { it.definitions.people.isNotEmpty() }) return
    var choosing by remember { mutableStateOf(false) }
    if (choosing) {
        WhoAmIDialog(
            fileRepository = fileRepository,
            vaults = vaults,
            onAdded = {},
            onDismiss = {
                choosing = false
                if (people.me != null) people.askedWho = true
            },
        )
    }
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(start = 16.dp, top = 12.dp, end = 8.dp, bottom = 4.dp)) {
            Text(text = stringResource(R.string.people_who_title), style = MaterialTheme.typography.titleSmall)
            Text(text = stringResource(R.string.people_who_text), style = MaterialTheme.typography.bodyMedium)
            Row(modifier = Modifier.align(Alignment.End)) {
                TextButton(onClick = { people.askedWho = true }) { Text(text = stringResource(R.string.people_who_later)) }
                TextButton(onClick = { choosing = true }) { Text(text = stringResource(R.string.people_who_choose)) }
            }
        }
    }
}
