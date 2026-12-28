package com.isotjs.todosian.ui.settings

import android.net.Uri
import android.text.format.DateFormat
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.isotjs.todosian.R
import com.isotjs.todosian.data.CONFIG_FOLDER_NAME
import com.isotjs.todosian.data.CaptureProblem
import com.isotjs.todosian.data.FileRepository
import com.isotjs.todosian.data.VaultPlaces
import com.isotjs.todosian.data.VaultScope
import com.isotjs.todosian.data.VaultSettings
import com.isotjs.todosian.ui.components.TodosianSectionHeader
import com.isotjs.todosian.utils.AlertNode
import com.isotjs.todosian.utils.AlertRules
import com.isotjs.todosian.utils.AlertTree
import com.isotjs.todosian.utils.CaptureTarget
import com.isotjs.todosian.utils.QuickListPattern
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/** One line on where new tasks of the vault [folder] go today. */
@Composable
internal fun captureTargetSummary(folder: Uri): String {
    val vaultSettings = VaultSettings.get(LocalContext.current)
    vaultSettings.version.collectAsState().value
    val today = LocalDate.now()
    vaultSettings.captureProblem(folder, today)?.let { return problemLabel(it) }
    val target = vaultSettings.captureTarget(folder)
    val name = target.pathOn(today)?.substringAfterLast('/').orEmpty()
    return when (target) {
        CaptureTarget.Inbox -> stringResource(R.string.capture_target_inbox)
        is CaptureTarget.Fixed -> target.path
        is CaptureTarget.Monthly -> stringResource(R.string.capture_target_summary_monthly, name)
        is CaptureTarget.Custom -> stringResource(R.string.capture_target_summary_custom, name)
    }
}

@Composable
private fun problemLabel(problem: CaptureProblem): String = stringResource(
    when (problem) {
        CaptureProblem.HIDDEN -> R.string.capture_target_problem_hidden
        CaptureProblem.SUBFOLDERS_OFF -> R.string.capture_target_problem_subfolders
    },
)

private enum class Picker { FOLDER, NOTE, PATTERN }

/**
 * Where new tasks of the vault [folder] go when no list is named: the Inbox, one list or a note
 * per month, with a preview of the files. Changes take effect right away.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CaptureTargetDialog(folder: Uri, fileRepository: FileRepository, onDismiss: () -> Unit) {
    val vaultSettings = VaultSettings.get(LocalContext.current)
    val version by vaultSettings.version.collectAsState()
    val vault = remember(folder, version) { vaultSettings.vault(folder) }
    if (vault == null) {
        LaunchedEffect(folder) { onDismiss() }
        return
    }
    val target = remember(folder, version) { vaultSettings.captureTarget(folder) }
    val today = remember { LocalDate.now() }
    val problem = remember(folder, version) { vaultSettings.captureProblem(folder, today) }
    val places by produceState<VaultPlaces?>(initialValue = null, folder) {
        value = fileRepository.listVaultPlaces(folder).getOrDefault(VaultPlaces())
    }
    var picker by remember { mutableStateOf<Picker?>(null) }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text(stringResource(R.string.capture_target_vault_title, vault.name)) },
                    navigationIcon = { BackButton(onDismiss) },
                )
            },
        ) { padding ->
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .verticalScroll(rememberScrollState())
                    .padding(start = 16.dp, end = 16.dp, bottom = 24.dp),
            ) {
                PageCard {
                    TargetRow(
                        title = stringResource(R.string.capture_target_inbox),
                        subtitle = null,
                        selected = target is CaptureTarget.Inbox,
                        onClick = { vaultSettings.setCaptureTarget(folder, CaptureTarget.Inbox) },
                    )
                    HorizontalDivider()
                    TargetRow(
                        title = stringResource(R.string.capture_target_fixed),
                        subtitle = (target as? CaptureTarget.Fixed)?.path ?: stringResource(R.string.capture_target_fixed_hint),
                        selected = target is CaptureTarget.Fixed,
                        onClick = { picker = Picker.NOTE },
                    )
                    HorizontalDivider()
                    TargetRow(
                        title = stringResource(R.string.capture_target_monthly),
                        subtitle = stringResource(R.string.capture_target_monthly_hint),
                        selected = target is CaptureTarget.Monthly,
                        onClick = { if (target !is CaptureTarget.Monthly) picker = Picker.FOLDER },
                    )
                    HorizontalDivider()
                    TargetRow(
                        title = stringResource(R.string.capture_target_custom),
                        subtitle = (target as? CaptureTarget.Custom)?.template ?: stringResource(R.string.capture_target_custom_hint),
                        selected = target is CaptureTarget.Custom,
                        onClick = { picker = Picker.PATTERN },
                    )
                }
                if (problem != null) {
                    ProblemCard(problem) { vaultSettings.setIncludeSubfolders(folder, true) }
                }
                if (target is CaptureTarget.Monthly) {
                    MonthlyOptions(
                        target = target,
                        existingSuffix = remember(places, target.folder) {
                            places?.let { CaptureTarget.existingSuffix(target.folder, it.notes) }
                        },
                        today = today,
                        onPickFolder = { picker = Picker.FOLDER },
                        onSuffix = { vaultSettings.setCaptureTarget(folder, target.copy(suffix = it)) },
                    )
                }
                if (target.pattern != null) PreviewCard(target, today)
            }
        }
    }

    when (picker) {
        Picker.FOLDER -> {
            val monthly = target as? CaptureTarget.Monthly
            PlacePickerDialog(
                title = stringResource(R.string.capture_target_pick_folder),
                vaultName = vault.name,
                places = places,
                pickNotes = false,
                current = monthly?.let { folderKey(it.folder) },
                scope = remember(folder, version) { vaultSettings.scope(folder) },
                onPick = { path ->
                    // The same folder again keeps its addition; another one brings the names it already has.
                    if (monthly?.folder != path) {
                        val suffix = CaptureTarget.existingSuffix(path, places?.notes.orEmpty()).orEmpty()
                        vaultSettings.setCaptureTarget(folder, CaptureTarget.Monthly(path, suffix))
                    }
                    picker = null
                },
                onDismiss = { picker = null },
            )
        }
        Picker.NOTE -> PlacePickerDialog(
            title = stringResource(R.string.capture_target_pick_note),
            vaultName = vault.name,
            places = places,
            pickNotes = true,
            current = (target as? CaptureTarget.Fixed)?.path,
            scope = remember(folder, version) { vaultSettings.scope(folder) },
            onPick = { path ->
                vaultSettings.setCaptureTarget(folder, CaptureTarget.Fixed(path))
                picker = null
            },
            onDismiss = { picker = null },
        )
        Picker.PATTERN -> PatternDialog(
            current = target.pattern.orEmpty(),
            onSave = { vaultSettings.setCaptureTarget(folder, CaptureTarget.of(it)) },
            onDismiss = { picker = null },
        )
        null -> Unit
    }
}

@Composable
private fun BackButton(onClick: () -> Unit) {
    IconButton(onClick = onClick) {
        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.vault_details_close))
    }
}

@Composable
private fun PageCard(color: Color = MaterialTheme.colorScheme.surfaceContainer, content: @Composable () -> Unit) {
    Surface(color = color, shape = MaterialTheme.shapes.extraLarge, modifier = Modifier.fillMaxWidth()) {
        Column { content() }
    }
}

@Composable
private fun TargetRow(title: String, subtitle: String?, selected: Boolean, onClick: () -> Unit) {
    ListItem(
        headlineContent = { Text(title) },
        supportingContent = subtitle?.let { { Text(it) } },
        leadingContent = { RadioButton(selected = selected, onClick = null) },
        colors = ListItemDefaults.colors(
            containerColor = if (selected) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent,
        ),
        modifier = Modifier.fillMaxWidth().selectable(selected = selected, role = Role.RadioButton, onClick = onClick),
    )
}

@Composable
private fun ProblemCard(problem: CaptureProblem, onShowSubfolders: () -> Unit) {
    PageCard(color = MaterialTheme.colorScheme.errorContainer) {
        Text(
            text = problemLabel(problem),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onErrorContainer,
            modifier = Modifier.padding(16.dp),
        )
        if (problem == CaptureProblem.SUBFOLDERS_OFF) {
            TextButton(onClick = onShowSubfolders, modifier = Modifier.padding(start = 4.dp, bottom = 4.dp)) {
                Text(stringResource(R.string.capture_target_show_subfolders))
            }
        }
    }
}

@Composable
private fun MonthlyOptions(
    target: CaptureTarget.Monthly,
    existingSuffix: String?,
    today: LocalDate,
    onPickFolder: () -> Unit,
    onSuffix: (String) -> Unit,
) {
    var suffix by remember(target.folder) { mutableStateOf(target.suffix) }
    val valid = CaptureTarget.isValidSuffix(suffix)
    Column {
        TodosianSectionHeader(text = stringResource(R.string.capture_target_month_section))
        PageCard {
            ListItem(
                headlineContent = { Text(stringResource(R.string.capture_target_folder)) },
                supportingContent = {
                    Text(target.folder.replace("/", " / ").ifEmpty { stringResource(R.string.capture_target_vault_root) })
                },
                trailingContent = { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null) },
                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                modifier = Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onPickFolder),
            )
            HorizontalDivider()
            Column(modifier = Modifier.padding(16.dp)) {
                OutlinedTextField(
                    value = suffix,
                    onValueChange = {
                        suffix = it
                        if (CaptureTarget.isValidSuffix(it)) onSuffix(it.trim())
                    },
                    singleLine = true,
                    isError = !valid,
                    label = { Text(stringResource(R.string.capture_target_suffix)) },
                    placeholder = { Text(stringResource(R.string.capture_target_suffix_none)) },
                    supportingText = {
                        Text(stringResource(if (valid) R.string.capture_target_suffix_hint else R.string.capture_target_suffix_invalid))
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
                if (existingSuffix != null && !existingSuffix.equals(target.suffix, ignoreCase = true)) {
                    val existing = CaptureTarget.Monthly(target.folder, existingSuffix).pathOn(today).orEmpty().substringAfterLast('/')
                    Text(
                        text = stringResource(R.string.capture_target_suffix_differs, existing),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
            }
        }
    }
}

/** The folders and notes of this month and the next, as they will lie in the vault. */
@Composable
private fun PreviewCard(target: CaptureTarget, today: LocalDate) {
    val nextMonth = today.withDayOfMonth(1).plusMonths(1)
    val now = target.pathOn(today) ?: return
    val next = target.pathOn(nextMonth)?.takeIf { it != now }
    val locale = LocalConfiguration.current.locales[0]
    val from = remember(nextMonth, locale) {
        nextMonth.format(DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, "dMMMM"), locale))
    }
    PageCard(color = MaterialTheme.colorScheme.secondaryContainer) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth().padding(16.dp)) {
            Text(stringResource(R.string.capture_target_preview), style = MaterialTheme.typography.titleSmall)
            val nowParts = now.split('/')
            nowParts.dropLast(1).forEachIndexed { depth, name -> PreviewLine(Icons.Outlined.Folder, name, depth) }
            PreviewLine(Icons.Outlined.Description, nowParts.last(), nowParts.lastIndex, stringResource(R.string.capture_target_now), bold = true)
            if (next != null) {
                val nextParts = next.split('/')
                // Folders both notes share are not shown twice.
                val shared = nowParts.dropLast(1).zip(nextParts.dropLast(1)).takeWhile { (a, b) -> a == b }.size
                nextParts.dropLast(1).drop(shared).forEachIndexed { index, name -> PreviewLine(Icons.Outlined.Folder, name, shared + index) }
                PreviewLine(Icons.Outlined.Description, nextParts.last(), nextParts.lastIndex, stringResource(R.string.capture_target_from, from))
            }
        }
    }
}

@Composable
private fun PreviewLine(icon: ImageVector, name: String, depth: Int, note: String? = null, bold: Boolean = false) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.padding(start = 16.dp * depth.coerceAtMost(MAX_INDENT)),
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp))
        Text(
            text = name,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = if (bold) FontWeight.Bold else null,
            modifier = Modifier.weight(1f, fill = false),
        )
        if (note != null) Text(note, style = MaterialTheme.typography.bodySmall)
    }
}

private fun folderKey(path: String): String = if (path.isEmpty()) AlertRules.ROOT else "$path/"

private fun folderPath(key: String): String = key.removeSuffix("/")

/**
 * The folders of a vault to choose one from, step by step; with [pickNotes] its lists instead.
 * [current] is the key (see [AlertRules]) chosen so far. What is hidden can't be chosen.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PlacePickerDialog(
    title: String,
    vaultName: String,
    places: VaultPlaces?,
    pickNotes: Boolean,
    current: String?,
    scope: VaultScope,
    onPick: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var selected by remember { mutableStateOf(current) }
    // A folder named here is created with the first task; until then it is only in this tree.
    var added by remember { mutableStateOf(listOfNotNull(current?.takeIf { !pickNotes && it != AlertRules.ROOT })) }
    var expanded by remember { mutableStateOf(setOf(AlertRules.ROOT) + ancestorsOf(current)) }
    var query by remember { mutableStateOf("") }
    var naming by remember { mutableStateOf(false) }
    val rows = remember(places, added, expanded, query) {
        places?.let { known ->
            val keys = (known.folders.map(::folderKey) + added).distinct() + if (pickNotes) known.notes else emptyList()
            AlertTree.rows(keys, AlertRules(), expanded, query)
        }
    }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Scaffold(
            topBar = { TopAppBar(title = { Text(title) }, navigationIcon = { BackButton(onDismiss) }) },
            bottomBar = {
                if (!pickNotes) {
                    Button(
                        enabled = selected != null,
                        onClick = { selected?.let { onPick(folderPath(it)) } },
                        modifier = Modifier.fillMaxWidth().padding(16.dp),
                    ) { Text(stringResource(R.string.capture_target_use_folder)) }
                }
            },
        ) { padding ->
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(padding),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                item(key = "search") {
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        singleLine = true,
                        shape = MaterialTheme.shapes.extraLarge,
                        placeholder = {
                            Text(stringResource(if (pickNotes) R.string.alert_exceptions_search else R.string.capture_target_search_folder))
                        },
                        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                    )
                }
                when {
                    rows == null -> item(key = "loading") { CircularProgressIndicator(Modifier.padding(16.dp)) }
                    rows.isEmpty() -> item(key = "empty") {
                        Text(stringResource(R.string.alert_exceptions_nothing_found), modifier = Modifier.padding(16.dp))
                    }
                }
                items(rows.orEmpty(), key = { "row|${it.key}" }) { node ->
                    val detail = placeDetail(node, pickNotes, scope, places)
                    PlaceRow(
                        node = node,
                        name = if (node.key == AlertRules.ROOT) vaultName else node.name,
                        parent = AlertRules.parentOf(node.key)?.trim('/')?.takeIf { query.isNotBlank() && it.isNotEmpty() },
                        detail = detail,
                        canOpen = node.isFolder && query.isBlank(),
                        canChoose = (node.isFolder != pickNotes) && detail?.blocks != true,
                        selected = node.key == selected,
                        onToggle = { expanded = if (node.key in expanded) expanded - node.key else expanded + node.key },
                        onChoose = { if (pickNotes) onPick(node.key) else selected = node.key },
                    )
                }
                if (!pickNotes && rows != null) {
                    item(key = "new") {
                        TextButton(onClick = { naming = true }) {
                            Icon(Icons.Filled.Add, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.capture_target_new_folder))
                        }
                    }
                }
            }
        }
    }

    if (naming) {
        val parent = selected ?: AlertRules.ROOT
        NewFolderDialog(
            parentName = if (parent == AlertRules.ROOT) vaultName else AlertRules.nameOf(parent),
            isValid = { name ->
                val path = folderPath(if (parent == AlertRules.ROOT) name else parent + name)
                name.isNotEmpty() && '/' !in name && !name.startsWith('.') &&
                    !path.equals(CONFIG_FOLDER_NAME, ignoreCase = true) &&
                    CaptureTarget.isValidFolder(path) && !scope.hides("$path/$PROBE_NOTE")
            },
            onCreate = { name ->
                val wanted = if (parent == AlertRules.ROOT) "$name/" else "$parent$name/"
                // A folder of that name may be there already, written a little differently.
                val key = (places?.folders.orEmpty().map(::folderKey) + added).firstOrNull { it.equals(wanted, ignoreCase = true) } ?: wanted
                added = (added + key).distinct()
                expanded = expanded + ancestorsOf(key)
                query = ""
                selected = key
            },
            onDismiss = { naming = false },
        )
    }
}

private fun ancestorsOf(key: String?): Set<String> =
    generateSequence(key?.let(AlertRules::parentOf)) { AlertRules.parentOf(it) }.toSet()

/** What to say about a row, and whether it [blocks] choosing it. */
private data class PlaceDetail(val text: String, val blocks: Boolean)

@Composable
private fun placeDetail(node: AlertNode, pickNotes: Boolean, scope: VaultScope, places: VaultPlaces?): PlaceDetail? {
    if (pickNotes) {
        return if (!node.isFolder && scope.hides(node.key)) PlaceDetail(stringResource(R.string.capture_target_not_hidden), true) else null
    }
    val path = folderPath(node.key)
    val hasMonths = remember(path, places) { CaptureTarget.existingSuffix(path, places?.notes.orEmpty()) != null }
    return when {
        path.isNotEmpty() && scope.hides("$path/$PROBE_NOTE") -> PlaceDetail(stringResource(R.string.capture_target_not_hidden), true)
        !CaptureTarget.isValidFolder(path) -> PlaceDetail(stringResource(R.string.capture_target_bad_name), true)
        hasMonths -> PlaceDetail(stringResource(R.string.capture_target_has_months), false)
        else -> null
    }
}

@Composable
private fun PlaceRow(
    node: AlertNode,
    name: String,
    parent: String?,
    detail: PlaceDetail?,
    canOpen: Boolean,
    canChoose: Boolean,
    selected: Boolean,
    onToggle: () -> Unit,
    onChoose: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Surface(color = if (selected) colors.secondaryContainer else colors.surfaceContainer, shape = MaterialTheme.shapes.medium) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .then(
                    when {
                        canChoose -> Modifier.selectable(selected = selected, role = Role.RadioButton, onClick = onChoose)
                        canOpen -> Modifier.clickable(onClick = onToggle)
                        else -> Modifier
                    },
                )
                .heightIn(min = 56.dp)
                .padding(start = 16.dp * node.depth.coerceAtMost(MAX_INDENT), end = 16.dp),
        ) {
            if (canOpen) {
                IconButton(onClick = onToggle) {
                    Icon(
                        imageVector = if (node.expanded) Icons.Filled.KeyboardArrowDown else Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = stringResource(if (node.expanded) R.string.alert_exceptions_close else R.string.alert_exceptions_open),
                        tint = colors.primary,
                    )
                }
            } else {
                Spacer(Modifier.width(if (parent != null) 12.dp else 48.dp))
            }
            Icon(
                imageVector = if (node.isFolder) Icons.Outlined.Folder else Icons.Outlined.Description,
                contentDescription = null,
                tint = colors.onSurfaceVariant,
                modifier = Modifier.padding(end = 8.dp).size(20.dp),
            )
            Column(modifier = Modifier.weight(1f).padding(vertical = 8.dp)) {
                Text(
                    text = name,
                    style = MaterialTheme.typography.bodyLarge,
                    color = if (detail?.blocks == true) colors.onSurfaceVariant else colors.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                listOfNotNull(parent, detail?.text).forEach {
                    Text(text = it, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                }
            }
            if (canChoose) RadioButton(selected = selected, onClick = null)
        }
    }
}

@Composable
private fun NewFolderDialog(parentName: String, isValid: (String) -> Boolean, onCreate: (String) -> Unit, onDismiss: () -> Unit) {
    var text by remember { mutableStateOf("") }
    val name = text.trim()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.capture_target_folder)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.capture_target_new_folder_hint, parentName))
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    singleLine = true,
                    isError = name.isNotEmpty() && !isValid(name),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = isValid(name),
                onClick = {
                    onCreate(name)
                    onDismiss()
                },
            ) { Text(stringResource(R.string.action_ok)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}

/** A path with date placeholders and, below it, the note it gives this month. */
@Composable
private fun PatternDialog(current: String, onSave: (String) -> Unit, onDismiss: () -> Unit) {
    var text by remember { mutableStateOf(current) }
    val today = remember { LocalDate.now() }
    val resolved = QuickListPattern.resolve(text, today)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.capture_target_custom)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    stringResource(R.string.capture_target_pattern_hint),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    singleLine = true,
                    isError = text.isNotBlank() && resolved == null,
                    placeholder = { Text(stringResource(R.string.capture_target_pattern_placeholder)) },
                    supportingText = {
                        when {
                            resolved != null -> Text(stringResource(R.string.vault_quick_list_preview, "$resolved.md"))
                            text.isNotBlank() -> Text(stringResource(R.string.vault_quick_list_invalid))
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = resolved != null,
                onClick = {
                    onSave(text)
                    onDismiss()
                },
            ) { Text(stringResource(R.string.action_ok)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}

/** Stands for any note in a folder, to ask whether the folder is hidden. */
private const val PROBE_NOTE = "x"
private const val MAX_INDENT = 6
