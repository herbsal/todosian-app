package com.isotjs.todosian.sync

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.core.content.edit
import com.isotjs.todosian.data.PreferencesManager
import com.isotjs.todosian.data.VaultSync
import com.isotjs.todosian.data.VaultSettings
import com.isotjs.todosian.data.configNotesHash
import com.isotjs.todosian.notifications.TaskReminderScheduler
import com.isotjs.todosian.ui.widget.WidgetRefresher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Notices notes that other apps changed (Obsidian, Syncthing). It brings the note index up to
 * date and compares a fingerprint of the index with the last one seen. When it changed, ⏰ alarms
 * are re-planned and widgets refreshed. Only notes whose time or size changed are read.
 *
 * Todosian's own notes (tags, views, hidden lists, reminder profiles) are not in the index, as they hold no
 * tasks; every check compares them on their own.
 */
object FolderChangeCheck {
    private const val TAG = "FolderChangeCheck"
    private const val PREFS = "folder_watch_state"
    private const val KEY_FINGERPRINT = "index_fingerprint"
    private const val KEY_CONFIG = "config_notes:"

    /** More reported files than this are checked with one look at the whole folder. */
    private const val MAX_SINGLE_FILES = 50

    private val mutex = Mutex()

    private val _configVersion = MutableStateFlow(0)

    /** Goes up when the tags, views or reminder profiles of a vault changed; screens then read them again. */
    val configVersion: StateFlow<Int> = _configVersion.asStateFlow()

    /** Lists every folder; returns true when the notes changed since the last check. */
    suspend fun run(context: Context): Boolean = check(context.applicationContext) { sync, folders ->
        folders.forEach { folder ->
            runCatching { sync.notes(folder) }.onFailure { Log.w(TAG, "Folder check failed", it) }
        }
    }

    /**
     * Checks only the files the folder watch reported, as paths relative to their folder with
     * `.md`. Falls back to [run] for many files or a Syncthing conflict copy.
     */
    suspend fun runForFiles(context: Context, files: Map<Uri, Set<String>>): Boolean {
        if (files.values.sumOf { it.size } > MAX_SINGLE_FILES) return run(context)
        var needsFullLook = false
        val changed = check(context.applicationContext) { sync, folders ->
            files.filterKeys { it in folders }.forEach { (folder, paths) ->
                val result = runCatching { sync.checkFiles(folder, paths) }
                    .onFailure { Log.w(TAG, "File check failed", it) }
                    .getOrNull()
                if (result == null) needsFullLook = true
            }
        }
        return if (needsFullLook) run(context) || changed else changed
    }

    /** Looks only at Todosian's own notes, without listing the vaults: cheap enough for every return to the app. */
    suspend fun checkConfig(context: Context): Boolean = check(context.applicationContext) { _, _ -> }

    /** Reads every note again; returns how many the index had wrong. */
    suspend fun deepCheck(context: Context): Int {
        var fixed = 0
        check(context.applicationContext) { sync, folders -> fixed = sync.deepCheck(folders) }
        Log.d(TAG, "Deep check: $fixed note(s) corrected")
        return fixed
    }

    /** Throws the index away and builds it again from the vault. */
    suspend fun rebuild(context: Context): Boolean {
        VaultSync.get(context.applicationContext).rebuild()
        return run(context)
    }

    private suspend fun check(
        appContext: Context,
        update: (sync: VaultSync, folders: List<Uri>) -> Unit,
    ): Boolean = mutex.withLock {
        withContext(Dispatchers.IO) {
            val preferences = PreferencesManager(appContext)
            val vaultSettings = VaultSettings.get(appContext)
            val folders = (listOfNotNull(preferences.getFolderUri()) + preferences.getExtraFolderUris()).distinct()
            val sync = VaultSync.get(appContext)
            update(sync, folders)
            val prefs = appContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            val config = configHashes(appContext, folders)
            val changedConfig = config.filter { (key, hash) -> !prefs.contains(key) || prefs.getLong(key, 0L) != hash }.keys
            val configChanged = changedConfig.isNotEmpty()
            // Other lists may be hidden now, or shown again: those are not in the index yet.
            folders.filter { KEY_CONFIG + it in changedConfig }.forEach { folder ->
                runCatching { sync.notes(folder) }.onFailure { Log.w(TAG, "Folder check failed", it) }
            }
            // The app may have read the changes already (lists); the fingerprint still tells.
            val fingerprint = sync.fingerprint(folders) * 31 + folders.map { vaultSettings.scope(it) }.hashCode()
            // Open screens do not have to wait for the reminders.
            if (configChanged) _configVersion.update { it + 1 }
            val notesChanged = !prefs.contains(KEY_FINGERPRINT) || prefs.getLong(KEY_FINGERPRINT, 0L) != fingerprint
            val changed = notesChanged || configChanged
            if (changed) {
                Log.d(TAG, "Notes changed: $notesChanged, tags, views or profiles changed: $configChanged")
                TaskReminderScheduler.sync(appContext)
                runCatching { WidgetRefresher.refreshWidgets(appContext) }
                    .onFailure { Log.w(TAG, "Widget refresh failed", it) }
                prefs.edit {
                    putLong(KEY_FINGERPRINT, fingerprint)
                    config.forEach { (key, hash) -> putLong(key, hash) }
                }
            }
            changed
        }
    }

    /** Preference key to hash per folder. A folder that cannot be read now is left out and counts as unchanged. */
    private fun configHashes(appContext: Context, folders: List<Uri>): Map<String, Long> =
        folders.mapNotNull { folder ->
            runCatching { KEY_CONFIG + folder to configNotesHash(appContext, folder) }
                .onFailure { Log.w(TAG, "Checking Todosian's own notes failed", it) }
                .getOrNull()
        }.toMap()
}
