package com.isotjs.todosian.data

import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import android.provider.DocumentsContract
import android.util.Log
import androidx.core.content.edit
import com.isotjs.todosian.data.settings.isInExcludedFolder
import com.isotjs.todosian.data.settings.normalizeFolderPath
import com.isotjs.todosian.utils.AlertRules
import com.isotjs.todosian.utils.CaptureTarget
import com.isotjs.todosian.utils.HiddenNotes
import com.isotjs.todosian.utils.HiddenRules
import com.isotjs.todosian.utils.ListRuleKind
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.time.LocalDate
import java.util.concurrent.ConcurrentHashMap

/** Which notes of a vault the app reads: with or without subfolders, minus [excluded] folders and [excludedNotes]. */
data class VaultScope(val recursive: Boolean, val excluded: Set<String>, val excludedNotes: Set<String> = emptySet()) {
    /** Whether the note [relPath] (relative to the vault, without `.md`) belongs to this scope. */
    fun includes(relPath: String): Boolean {
        val folders = relPath.split('/').dropLast(1)
        return (recursive || folders.isEmpty()) && !hides(relPath)
    }

    /** Whether the note [relPath] is left out on its own or with a folder. */
    fun hides(relPath: String): Boolean =
        isInExcludedFolder(relPath, excluded) || excludedNotes.any { it.equals(relPath, ignoreCase = true) }

    /** Why tasks written to the note [relPath] would not show in the app; null when they do. */
    fun problemWith(relPath: String): CaptureProblem? = when {
        hides(relPath) -> CaptureProblem.HIDDEN
        !includes(relPath) -> CaptureProblem.SUBFOLDERS_OFF
        else -> null
    }
}

/** Why new tasks go to the Inbox instead of the chosen list. */
enum class CaptureProblem { HIDDEN, SUBFOLDERS_OFF }

/**
 * One selected folder as the user sees it. [isDefault] is the vault new tasks go to when no
 * other is chosen (stored as the main folder); [colorIndex] picks one of the app's vault colors.
 */
data class Vault(
    val uri: Uri,
    val name: String,
    val folderName: String,
    val colorIndex: Int,
    val isDefault: Boolean,
)

/**
 * Settings that belong to one vault (a selected folder) and stay on this device: subfolders,
 * hidden folders and the template folder Obsidian uses. Keyed by the folder's tree URI.
 */
class VaultSettings private constructor(context: Context) {
    private val appContext = context.applicationContext
    private val prefs: SharedPreferences = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val lastDetection = ConcurrentHashMap<String, Long>()
    private val _version = MutableStateFlow(0)

    /** Changes whenever a vault setting changes that affects which notes are read. */
    val version: StateFlow<Int> = _version.asStateFlow()

    private val _rulesVersion = MutableStateFlow(0)

    /** Changes whenever the [listRules] of a vault change; the notes read stay the same. */
    val rulesVersion: StateFlow<Int> = _rulesVersion.asStateFlow()

    init {
        migrateGlobalSettings()
    }

    private val _selected = MutableStateFlow(prefs.getString(KEY_SELECTED, null)?.let(Uri::parse))

    /**
     * The vault the app shows (lists, calendar, daily focus); null shows all of them. A vault
     * that was removed in the meantime counts as null.
     */
    val selected: StateFlow<Uri?> = _selected.asStateFlow()

    /** [selected], checked against the current vaults. */
    fun selectedVault(): Uri? = _selected.value?.takeIf { uri -> vaults().any { it.uri == uri } }

    fun select(folder: Uri?) {
        prefs.edit { if (folder == null) remove(KEY_SELECTED) else putString(KEY_SELECTED, folder.toString()) }
        _selected.value = folder
    }

    fun includeSubfolders(folder: Uri): Boolean = prefs.getBoolean(KEY_SUBFOLDERS + folder, true)

    fun setIncludeSubfolders(folder: Uri, enabled: Boolean) = change { putBoolean(KEY_SUBFOLDERS + folder, enabled) }

    private fun stored(key: String): Set<String> = prefs.getStringSet(key, emptySet()).orEmpty().toSet()

    private fun SharedPreferences.Editor.store(key: String, values: Set<String>) {
        if (values.isEmpty()) remove(key) else putStringSet(key, values)
    }

    /**
     * What is hidden in this vault, as keys (see [HiddenNotes]). What everyone hides is the state
     * of `Todosian/Hidden.md` at the last look; the rest is only on this device.
     */
    fun hiddenRules(folder: Uri): HiddenRules = HiddenRules(
        everyone = stored(KEY_SHARED_HIDDEN + folder),
        here = stored(KEY_EXCLUDED + folder).mapTo(HashSet()) { "$it/" } + stored(KEY_EXCLUDED_NOTES + folder),
        templates = if (hideTemplates(folder)) templateFolders(folder).mapTo(HashSet()) { "$it/" } else emptySet(),
    )

    /** Hides [key] on this device only, or no longer. */
    @Synchronized
    fun setHiddenHere(folder: Uri, key: String, hidden: Boolean) {
        val isFolder = AlertRules.isFolder(key)
        val prefKey = (if (isFolder) KEY_EXCLUDED else KEY_EXCLUDED_NOTES) + folder
        val path = if (isFolder) normalizeFolderPath(key) else key
        val old = stored(prefKey)
        val others = old.filterTo(HashSet()) { !it.equals(path, ignoreCase = true) }
        val new = if (hidden) others + path else others
        if (path.isNotEmpty() && new != old) change { store(prefKey, new) }
    }

    /** Takes over what `Todosian/Hidden.md` hides. */
    @Synchronized
    fun setHiddenForEveryone(folder: Uri, keys: Set<String>) {
        if (keys != stored(KEY_SHARED_HIDDEN + folder)) change { store(KEY_SHARED_HIDDEN + folder, keys) }
    }

    /**
     * Reads `Todosian/Hidden.md` again; [paths] are all notes of the vault, to resolve its links.
     * When it cannot be read right now, what was known stays.
     */
    fun refreshHidden(folder: Uri, paths: Collection<String>) {
        runCatching<Set<String>> {
            val note = findConfigNote(appContext, folder, HIDDEN_NOTE_NAMES) ?: return@runCatching emptySet()
            val text = appContext.contentResolver.openInputStream(note)?.use { it.readBytes().toString(Charsets.UTF_8) }
                ?: throw java.io.FileNotFoundException(note.toString())
            HiddenNotes.parse(text.lines(), paths)
        }.onSuccess { setHiddenForEveryone(folder, it) }
            .onFailure { Log.w(TAG, "Reading the hidden lists failed", it) }
    }

    /** Whether the template folders found in the vault's Obsidian settings are left out. */
    fun hideTemplates(folder: Uri): Boolean = prefs.getBoolean(KEY_HIDE_TEMPLATES + folder, true)

    fun setHideTemplates(folder: Uri, hide: Boolean) = change { putBoolean(KEY_HIDE_TEMPLATES + folder, hide) }

    /** Template folders from the vault's `.obsidian` settings, as found at the last look. */
    fun templateFolders(folder: Uri): Set<String> = prefs.getStringSet(KEY_TEMPLATES + folder, emptySet()).orEmpty().toSet()

    /** The vaults in their order: the default one first, then the others as they were added. */
    fun vaults(): List<Vault> {
        val preferences = PreferencesManager(appContext)
        val main = preferences.getFolderUri()
        val uris = (listOfNotNull(main) + preferences.getExtraFolderUris()).distinct()
        val taken = mutableSetOf<Int>()
        return uris.map { uri ->
            val stored = prefs.getInt(KEY_COLOR + uri, -1).takeIf { it in 0 until VAULT_COLOR_COUNT && it !in taken }
            val color = stored ?: (0 until VAULT_COLOR_COUNT).firstOrNull { it !in taken } ?: 0
            taken += color
            val folderName = folderNameOf(uri)
            Vault(uri, name(uri) ?: folderName, folderName, color, isDefault = uri == main)
        }
    }

    fun vault(folder: Uri): Vault? = vaults().firstOrNull { it.uri == folder }

    /** The name the user gave the vault in the app; null shows the folder's name. */
    fun name(folder: Uri): String? = prefs.getString(KEY_NAME + folder, null)?.takeIf { it.isNotBlank() }

    fun setName(folder: Uri, name: String) = change {
        if (name.isBlank()) remove(KEY_NAME + folder) else putString(KEY_NAME + folder, name.trim())
    }

    fun setColor(folder: Uri, colorIndex: Int) = change { putInt(KEY_COLOR + folder, colorIndex) }

    /** The vault name Obsidian knows this folder by; null means the folder's name. */
    fun obsidianName(folder: Uri): String? = prefs.getString(KEY_OBSIDIAN + folder, null)?.takeIf { it.isNotBlank() }

    /** Where ⚡ quick capture, the widget and shared text put new tasks in this vault when no list is named. */
    fun captureTarget(folder: Uri): CaptureTarget =
        prefs.getString(KEY_FIXED_LIST + folder, null)?.let { CaptureTarget.Fixed(it) }
            ?: CaptureTarget.of(prefs.getString(KEY_QUICK_LIST + folder, null).orEmpty())

    fun setCaptureTarget(folder: Uri, target: CaptureTarget) = change {
        // A note's path is kept apart from the patterns, since its name may have any character.
        remove(KEY_FIXED_LIST + folder)
        remove(KEY_QUICK_LIST + folder)
        if (target is CaptureTarget.Fixed) putString(KEY_FIXED_LIST + folder, target.path)
        target.pattern?.let { putString(KEY_QUICK_LIST + folder, it) }
    }

    /**
     * The path of the note new tasks go to on [date]; null for the Inbox. Also null when the note
     * would not be shown (see [captureProblem]), since a task in it would not be seen again.
     */
    fun capturePath(folder: Uri, date: LocalDate): String? =
        captureTarget(folder).pathOn(date)?.takeIf { scope(folder).includes(it) }

    fun captureProblem(folder: Uri, date: LocalDate): CaptureProblem? =
        captureTarget(folder).pathOn(date)?.let { scope(folder).problemWith(it) }

    /** The note [old] is now called [new], or was deleted when [new] is null: a fixed list goes with it. */
    fun onNoteMoved(folder: Uri, old: String, new: String?) {
        val fixed = captureTarget(folder) as? CaptureTarget.Fixed ?: return
        if (!fixed.path.equals(old, ignoreCase = true)) return
        setCaptureTarget(folder, new?.let { CaptureTarget.Fixed(it) } ?: CaptureTarget.Inbox)
    }

    fun setObsidianName(folder: Uri, name: String) = change {
        if (name.isBlank()) remove(KEY_OBSIDIAN + folder) else putString(KEY_OBSIDIAN + folder, name.trim())
    }

    /** Which lists and folders of this vault stay quiet on this device. */
    fun alertRules(folder: Uri): AlertRules = listRules(ListRuleKind.ALERTS, folder)

    fun changeAlertRules(folder: Uri, change: (AlertRules) -> AlertRules) = changeListRules(ListRuleKind.ALERTS, folder, change)

    /** The levels of lists and folders of this vault for [kind], on this device. */
    fun listRules(kind: ListRuleKind, folder: Uri): AlertRules = AlertRules.decode(stored(rulesKey(kind) + folder))

    @Synchronized
    fun changeListRules(kind: ListRuleKind, folder: Uri, change: (AlertRules) -> AlertRules) {
        val old = listRules(kind, folder)
        val new = change(old)
        if (new == old) return
        prefs.edit { store(rulesKey(kind) + folder, new.encode()) }
        _rulesVersion.value++
    }

    private fun rulesKey(kind: ListRuleKind): String = when (kind) {
        ListRuleKind.ALERTS -> KEY_ALERTS
        ListRuleKind.DECISIONS -> KEY_DECISIONS
    }

    fun scope(folder: Uri): VaultScope {
        val (folders, notes) = hiddenRules(folder).all.partition(AlertRules::isFolder)
        return VaultScope(includeSubfolders(folder), folders.mapTo(HashSet()) { it.dropLast(1) }, notes.toSet())
    }

    /**
     * Looks up the template folders in the vault's Obsidian settings, at most every few minutes.
     * Cheap: a handful of small files below `.obsidian`.
     */
    fun refreshTemplateFolders(folder: Uri, force: Boolean = false) {
        val key = folder.toString()
        val now = System.currentTimeMillis()
        if (!force && now - (lastDetection[key] ?: 0L) < DETECTION_INTERVAL_MS) return
        lastDetection[key] = now
        val found = runCatching { detectTemplateFolders(appContext, folder) }
            .onFailure { Log.w(TAG, "Looking for template folders failed", it) }
            .getOrNull() ?: return
        if (found != templateFolders(folder)) {
            change { if (found.isEmpty()) remove(KEY_TEMPLATES + key) else putStringSet(KEY_TEMPLATES + key, found) }
        }
    }

    /** A vault was added, removed or made the default: whoever shows vaults reads them again. */
    fun onFoldersChanged() {
        if (_selected.value != null && selectedVault() == null) select(null)
        _version.value++
    }

    /** Drops everything stored for [folder], e.g. when the vault is removed. */
    fun forget(folder: Uri) {
        if (_selected.value == folder) select(null)
        forgetSettings(folder)
        PeopleSettings.get(appContext).forget(folder)
    }

    private fun forgetSettings(folder: Uri) = change {
        listOf(KEY_SUBFOLDERS, KEY_EXCLUDED, KEY_HIDE_TEMPLATES, KEY_TEMPLATES, KEY_NAME, KEY_COLOR, KEY_OBSIDIAN, KEY_QUICK_LIST, KEY_FIXED_LIST, KEY_ALERTS, KEY_DECISIONS, KEY_EXCLUDED_NOTES, KEY_SHARED_HIDDEN)
            .forEach { remove(it + folder) }
    }

    private fun change(block: SharedPreferences.Editor.() -> Unit) {
        prefs.edit(action = block)
        _version.value++
    }

    /**
     * Before vaults had their own settings, "include subfolders" (off by default) and the hidden
     * folders were the same for every folder. The hidden folders move to each vault once;
     * subfolders start out on, since most vaults keep their notes in subfolders.
     */
    private fun migrateGlobalSettings() {
        val appPrefs = appContext.getSharedPreferences(APP_PREFS_NAME, Context.MODE_PRIVATE)
        val preferences = PreferencesManager(appContext)
        if (!prefs.getBoolean(KEY_MIGRATED, false)) {
            val global = appPrefs.getStringSet(KEY_GLOBAL_EXCLUDED, emptySet()).orEmpty()
            val folders = listOfNotNull(preferences.getFolderUri()) + preferences.getExtraFolderUris()
            prefs.edit {
                if (global.isNotEmpty()) folders.forEach { putStringSet(KEY_EXCLUDED + it, global.toSet()) }
                putBoolean(KEY_MIGRATED, true)
            }
            appPrefs.edit { remove(KEY_GLOBAL_EXCLUDED) }
        }
        // The Obsidian vault name used to be one setting for the main folder only.
        if (!prefs.getBoolean(KEY_MIGRATED_OBSIDIAN, false)) {
            val global = appPrefs.getString(KEY_GLOBAL_OBSIDIAN, null)?.trim().orEmpty()
            val main = preferences.getFolderUri()
            prefs.edit {
                if (global.isNotEmpty() && main != null) putString(KEY_OBSIDIAN + main, global)
                putBoolean(KEY_MIGRATED_OBSIDIAN, true)
            }
            appPrefs.edit { remove(KEY_GLOBAL_OBSIDIAN) }
        }
        // Lists left out of "Needs a decision" used to be one set of note URIs for all vaults.
        if (!prefs.getBoolean(KEY_MIGRATED_DECISIONS, false)) {
            val notes = appPrefs.getStringSet(KEY_GLOBAL_DECISIONS, emptySet()).orEmpty()
            val folders = listOfNotNull(preferences.getFolderUri()) + preferences.getExtraFolderUris()
            prefs.edit {
                folders.forEach { folder ->
                    val paths = notes.filter { isNoteOf(folder, it) }.mapNotNull { notePathIn(folder, it) }
                    store(KEY_DECISIONS + folder, AlertRules.without(paths).encode())
                }
                putBoolean(KEY_MIGRATED_DECISIONS, true)
            }
            appPrefs.edit { remove(KEY_GLOBAL_DECISIONS) }
        }
        // The fallback list used to be one note for all vaults; it only counted in its own vault,
        // and only when that had no list for quick capture.
        preferences.getDefaultAddTaskFileUri()?.toString()?.let { note ->
            val folders = listOfNotNull(preferences.getFolderUri()) + preferences.getExtraFolderUris()
            val folder = folders.firstOrNull { isNoteOf(it, note) }
            val path = folder?.let { notePathIn(it, note) }
            if (path != null && prefs.getString(KEY_QUICK_LIST + folder, null).isNullOrBlank()) {
                prefs.edit { putString(KEY_FIXED_LIST + folder, path) }
            }
            preferences.clearDefaultAddTaskFileUri()
        }
    }

    companion object {
        private const val TAG = "VaultSettings"
        private const val PREFS_NAME = "vault_settings"
        private const val APP_PREFS_NAME = "todosian_settings"
        private const val KEY_GLOBAL_EXCLUDED = "excluded_folders"
        private const val KEY_MIGRATED = "migrated_global_v1"
        private const val KEY_MIGRATED_OBSIDIAN = "migrated_obsidian_v1"
        private const val KEY_GLOBAL_OBSIDIAN = "obsidian_vault_name"
        private const val KEY_NAME = "name|"
        private const val KEY_SELECTED = "selected_vault"
        private const val KEY_COLOR = "color|"
        private const val KEY_OBSIDIAN = "obsidian|"
        private const val KEY_QUICK_LIST = "quick_list|"
        private const val KEY_FIXED_LIST = "fixed_list|"
        private const val KEY_ALERTS = "alerts|"
        private const val KEY_DECISIONS = "decisions|"
        private const val KEY_MIGRATED_DECISIONS = "migrated_decisions_v1"
        private const val KEY_GLOBAL_DECISIONS = "decision_excluded_lists"
        private const val KEY_SUBFOLDERS = "subfolders|"
        private const val KEY_EXCLUDED = "excluded|"
        private const val KEY_EXCLUDED_NOTES = "excluded_notes|"
        private const val KEY_SHARED_HIDDEN = "shared_hidden|"
        private const val KEY_HIDE_TEMPLATES = "hide_templates|"
        private const val KEY_TEMPLATES = "templates|"
        private const val DETECTION_INTERVAL_MS = 10 * 60 * 1000L

        /** How many vault colors the app offers; the UI holds the colors themselves. */
        const val VAULT_COLOR_COUNT = 8

        @Volatile private var instance: VaultSettings? = null

        fun get(context: Context): VaultSettings =
            instance ?: synchronized(this) { instance ?: VaultSettings(context).also { instance = it } }
    }
}

/** Whether the note [noteUri] was reached through the vault [folder]. */
internal fun isNoteOf(folder: Uri, noteUri: String): Boolean {
    if (noteUri.startsWith("$folder/document/")) return true
    // The same folder may be escaped in another way than the app does it.
    return runCatching {
        val note = Uri.parse(noteUri)
        note.authority == folder.authority &&
            DocumentsContract.getTreeDocumentId(note) == DocumentsContract.getTreeDocumentId(folder)
    }.getOrDefault(false)
}

/** The path of the note [noteUri] inside [folder], without `.md`, from the ids alone (no query). */
internal fun notePathIn(folder: Uri, noteUri: String): String? = runCatching {
    notePathFromIds(DocumentsContract.getTreeDocumentId(folder), DocumentsContract.getDocumentId(Uri.parse(noteUri)))
}.getOrNull()

internal fun notePathFromIds(treeId: String, documentId: String): String? {
    if (!documentId.startsWith(treeId)) return null
    val path = documentId.removePrefix(treeId).trimStart('/')
    return path.takeIf { it.endsWith(".md", ignoreCase = true) }?.dropLast(3)
}

/** The last part of a folder's path, from its tree id alone (no query): `primary:Notes/Family` → `Family`. */
internal fun folderNameOf(folder: Uri): String =
    runCatching { DocumentsContract.getTreeDocumentId(folder) }.getOrNull()
        ?.let { folderNameFromTreeId(it) }
        ?: folder.lastPathSegment.orEmpty()

internal fun folderNameFromTreeId(treeId: String): String {
    val path = treeId.substringAfter(':', treeId).trimEnd('/')
    return path.substringAfterLast('/').ifEmpty { treeId.substringBefore(':') }
}

/**
 * The template folders a vault's Obsidian settings name: the core Templates plugin
 * (`.obsidian/templates.json`, key `folder`) and Templater (`templates_folder`).
 */
internal fun detectTemplateFolders(context: Context, treeUri: Uri): Set<String> {
    val rootId = DocumentsContract.getTreeDocumentId(treeUri)
    val obsidian = listChildren(context, treeUri, rootId).firstOrNull { it.isDirectory && it.name == ".obsidian" }
        ?: return emptySet()
    val children = listChildren(context, treeUri, obsidian.id)
    val found = mutableSetOf<String>()
    children.firstOrNull { !it.isDirectory && it.name == "templates.json" }
        ?.let { readSmallText(context, treeUri, it.id) }
        ?.let { jsonStringValue(it, "folder") }
        ?.let(found::add)
    children.firstOrNull { it.isDirectory && it.name == "plugins" }
        ?.let { plugins -> listChildren(context, treeUri, plugins.id).firstOrNull { it.isDirectory && it.name == "templater-obsidian" } }
        ?.let { templater -> listChildren(context, treeUri, templater.id).firstOrNull { !it.isDirectory && it.name == "data.json" } }
        ?.let { readSmallText(context, treeUri, it.id) }
        ?.let { jsonStringValue(it, "templates_folder") }
        ?.let(found::add)
    return found.map(::normalizeFolderPath).filter { it.isNotEmpty() }.toSet()
}

private fun readSmallText(context: Context, treeUri: Uri, documentId: String): String? {
    val uri = DocumentsContract.buildDocumentUriUsingTree(treeUri, documentId)
    return context.contentResolver.openInputStream(uri)?.use { stream ->
        stream.readBytes().takeIf { it.size <= MAX_SETTINGS_BYTES }?.toString(Charsets.UTF_8)
    }
}

private const val MAX_SETTINGS_BYTES = 256 * 1024

/** The string value of the top-level-looking key [key] in a JSON text; null when missing or not a string. */
internal fun jsonStringValue(json: String, key: String): String? {
    val match = Regex("\"" + Regex.escape(key) + "\"\\s*:\\s*\"((?:[^\"\\\\]|\\\\.)*)\"").find(json) ?: return null
    return match.groupValues[1]
        .replace("\\/", "/")
        .replace("\\\\", "\\")
        .replace("\\\"", "\"")
}
