package com.isotjs.todosian.data

import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import android.provider.DocumentsContract
import android.util.Log
import androidx.core.content.edit
import com.isotjs.todosian.data.settings.isInExcludedFolder
import com.isotjs.todosian.data.settings.normalizeFolderPath
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.ConcurrentHashMap

/** Which notes of a vault the app reads: with or without subfolders, minus [excluded] folders. */
data class VaultScope(val recursive: Boolean, val excluded: Set<String>) {
    /** Whether the note [relPath] (relative to the vault, without `.md`) belongs to this scope. */
    fun includes(relPath: String): Boolean {
        val folders = relPath.split('/').dropLast(1)
        return (recursive || folders.isEmpty()) && !isInExcludedFolder(relPath, excluded)
    }
}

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

    init {
        migrateGlobalSettings()
    }

    fun includeSubfolders(folder: Uri): Boolean = prefs.getBoolean(KEY_SUBFOLDERS + folder, true)

    fun setIncludeSubfolders(folder: Uri, enabled: Boolean) = change { putBoolean(KEY_SUBFOLDERS + folder, enabled) }

    /** Folders the user hid in this vault, relative to it. */
    fun excludedFolders(folder: Uri): Set<String> = prefs.getStringSet(KEY_EXCLUDED + folder, emptySet()).orEmpty().toSet()

    fun setExcludedFolders(folder: Uri, folders: Set<String>) = change {
        val cleaned = folders.map(::normalizeFolderPath).filter { it.isNotEmpty() }.toSet()
        if (cleaned.isEmpty()) remove(KEY_EXCLUDED + folder) else putStringSet(KEY_EXCLUDED + folder, cleaned)
    }

    /** Whether the template folders found in the vault's Obsidian settings are left out. */
    fun hideTemplates(folder: Uri): Boolean = prefs.getBoolean(KEY_HIDE_TEMPLATES + folder, true)

    fun setHideTemplates(folder: Uri, hide: Boolean) = change { putBoolean(KEY_HIDE_TEMPLATES + folder, hide) }

    /** Template folders from the vault's `.obsidian` settings, as found at the last look. */
    fun templateFolders(folder: Uri): Set<String> = prefs.getStringSet(KEY_TEMPLATES + folder, emptySet()).orEmpty().toSet()

    fun scope(folder: Uri): VaultScope {
        val excluded = excludedFolders(folder) + if (hideTemplates(folder)) templateFolders(folder) else emptySet()
        return VaultScope(includeSubfolders(folder), excluded)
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

    /** Drops everything stored for [folder], e.g. when the vault is removed. */
    fun forget(folder: Uri) = change {
        listOf(KEY_SUBFOLDERS, KEY_EXCLUDED, KEY_HIDE_TEMPLATES, KEY_TEMPLATES).forEach { remove(it + folder) }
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
        if (prefs.getBoolean(KEY_MIGRATED, false)) return
        val appPrefs = appContext.getSharedPreferences(APP_PREFS_NAME, Context.MODE_PRIVATE)
        val global = appPrefs.getStringSet(KEY_GLOBAL_EXCLUDED, emptySet()).orEmpty()
        val folders = PreferencesManager(appContext).let { listOfNotNull(it.getFolderUri()) + it.getExtraFolderUris() }
        prefs.edit {
            if (global.isNotEmpty()) folders.forEach { putStringSet(KEY_EXCLUDED + it, global.toSet()) }
            putBoolean(KEY_MIGRATED, true)
        }
        appPrefs.edit { remove(KEY_GLOBAL_EXCLUDED) }
    }

    companion object {
        private const val TAG = "VaultSettings"
        private const val PREFS_NAME = "vault_settings"
        private const val APP_PREFS_NAME = "todosian_settings"
        private const val KEY_GLOBAL_EXCLUDED = "excluded_folders"
        private const val KEY_MIGRATED = "migrated_global_v1"
        private const val KEY_SUBFOLDERS = "subfolders|"
        private const val KEY_EXCLUDED = "excluded|"
        private const val KEY_HIDE_TEMPLATES = "hide_templates|"
        private const val KEY_TEMPLATES = "templates|"
        private const val DETECTION_INTERVAL_MS = 10 * 60 * 1000L

        @Volatile private var instance: VaultSettings? = null

        fun get(context: Context): VaultSettings =
            instance ?: synchronized(this) { instance ?: VaultSettings(context).also { instance = it } }
    }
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
