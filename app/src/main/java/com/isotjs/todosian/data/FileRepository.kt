package com.isotjs.todosian.data

import android.content.Context
import android.content.Intent
import android.database.ContentObserver
import android.net.Uri
import androidx.core.net.toUri
import android.os.Handler
import android.os.Looper
import android.provider.DocumentsContract
import android.util.Log
import androidx.documentfile.provider.DocumentFile
import com.isotjs.todosian.R
import com.isotjs.todosian.data.model.Category
import com.isotjs.todosian.data.settings.AppSettingsRepository
import com.isotjs.todosian.utils.BatchEdit
import com.isotjs.todosian.utils.MarkdownParser
import com.isotjs.todosian.utils.TaskMarkers
import com.isotjs.todosian.utils.TaskPlace
import com.isotjs.todosian.utils.TaskIds
import com.isotjs.todosian.data.settings.SharedPrefsAppSettingsRepository
import kotlinx.coroutines.CoroutineScope
import com.isotjs.todosian.data.undo.UndoChanges
import com.isotjs.todosian.data.undo.UndoEntry
import com.isotjs.todosian.data.undo.UndoRecorder
import com.isotjs.todosian.data.undo.UndoResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import com.isotjs.todosian.notifications.NewTaskAlerts
import com.isotjs.todosian.notifications.TaskReminderScheduler
import com.isotjs.todosian.sync.FolderChangeCheck
import com.isotjs.todosian.sync.FolderWatchScheduler
import com.isotjs.todosian.utils.TagDefinitionParser
import com.isotjs.todosian.utils.TagDefinitions
import com.isotjs.todosian.utils.HiddenLevel
import com.isotjs.todosian.utils.HiddenNotes
import com.isotjs.todosian.utils.SavedView
import com.isotjs.todosian.utils.SavedViews
import com.isotjs.todosian.utils.SubtaskSources
import com.isotjs.todosian.utils.SubtaskTemplates
import com.isotjs.todosian.ui.widget.WidgetRefresher
import java.io.FileNotFoundException
import java.io.FileOutputStream
import java.io.OutputStream
import java.time.LocalDate
import com.isotjs.todosian.data.model.Todo
import com.isotjs.todosian.notifications.UnblockedTaskAlerts
import com.isotjs.todosian.utils.UnblockedTasks

private const val CONTENT_SCHEME = "content"

/** A note changed since it was shown, so the line to edit or the place chosen in it is no longer certain. */
class NoteChangedException : IllegalStateException("The note changed in the meantime")

internal fun isDocumentWithinFolder(
    folderAuthority: String?,
    candidateScheme: String?,
    candidateAuthority: String?,
    candidateDocumentId: String?,
): Boolean {
    if (candidateScheme != CONTENT_SCHEME) return false
    if (folderAuthority.isNullOrEmpty()) return false
    if (candidateAuthority != folderAuthority) return false
    return !candidateDocumentId.isNullOrEmpty()
}

/** Joins [lines] using the line separator and final-newline style already present in [original]. */
internal fun joinLinesLike(original: String, lines: List<String>): String {
    val separator = if (original.contains("\r\n")) "\r\n" else "\n"
    val finalNewline = if (lines.isNotEmpty() && original.endsWith('\n')) separator else ""
    return lines.joinToString(separator) + finalNewline
}

/**
 * The todo line a change was meant for is no longer in the file, usually because another app
 * (Obsidian, Syncthing) changed it after Todosian last read the file. Nothing was written.
 */
class TodoLineChangedException : IllegalStateException("Todo line changed on disk")

/** A folder the app reads notes from; [prefix] is put in front of its notes' names, empty for the main folder. */
internal data class NoteFolder(val uri: Uri, val prefix: String)

/** Splits `Shared/Groceries` into the extra folder named `Shared` and `Groceries`, if such a folder exists. */
internal fun <T> splitFolderPrefix(name: String, extraFolders: Map<String, T>): Pair<T, String>? {
    val slash = name.indexOf('/')
    if (slash <= 0) return null
    val folderName = name.substring(0, slash).trim()
    val rest = name.substring(slash + 1).trim()
    if (rest.isEmpty()) return null
    val folder = extraFolders.entries.firstOrNull { it.key.equals(folderName, ignoreCase = true) }?.value ?: return null
    return folder to rest
}

interface FileRepository {
    fun getFolderUri(): Uri?

    /** Folders added next to the main folder, in the order they were added. */
    fun getExtraFolderUris(): List<Uri>

    /** Takes a persistent permission for [uri] and adds it as an extra folder. */
    suspend fun addExtraFolder(uri: Uri): Result<Unit>

    /** Forgets the extra folder [uri] and releases its permission. Its files are not touched. */
    suspend fun removeExtraFolder(uri: Uri): Result<Unit>

    /** Makes the vault [uri] the default one (the main folder); the previous default becomes an extra folder. */
    suspend fun setDefaultVault(uri: Uri): Result<Unit> = Result.failure(UnsupportedOperationException())

    fun isCategoryUri(uri: Uri): Boolean

    fun clearFolderUri()

    suspend fun persistFolderUri(uri: Uri): Result<Unit>

    /**
     * All notes with their tasks. Notes unchanged since the last look come from the note index;
     * [fresh] is kept for callers; a normal look already reads every changed note, and the deep
     * check in the settings reads all of them.
     */
    suspend fun getCategories(markers: TaskMarkers = TaskMarkers.Default, fresh: Boolean = false): Result<List<Category>>

    /** The lists as the note index knows them, without looking at the folders; empty if unknown. */
    suspend fun getIndexedCategories(markers: TaskMarkers = TaskMarkers.Default): List<Category> = emptyList()

    suspend fun readLines(uri: Uri): Result<List<String>>

    suspend fun getDisplayName(uri: Uri): Result<String>

    /** The vault's name in the app: the one the user gave it, else the folder's name. */
    suspend fun getFolderDisplayName(folderUri: Uri): Result<String>

    suspend fun writeLines(uri: Uri, lines: List<String>): Result<Unit>

    /** Repairs notes whose save was cut off, e.g. because the app was killed while writing. */
    suspend fun recoverInterruptedWrites() {}
    
    /**
     * Reads the current file, applies [transform] to those lines and writes the result, all while
     * holding the file lock, so changes made by other apps since the last read are not lost.
     * Returns the lines now on disk, or null when [transform] returned null and nothing was written.
     */
    suspend fun updateLines(uri: Uri, transform: (List<String>) -> List<String>?): Result<List<String>?>

    /**
     * Takes back an action ([forward] false: writes each note's state before it) or does it again,
     * but only when every note is still as the action left it; otherwise nothing is written.
     */
    suspend fun applyUndo(entry: UndoEntry, forward: Boolean): UndoResult = UndoResult.FAILED

    suspend fun createCategory(folderUri: Uri, name: String): Result<Uri>

    /**
     * Creates a note from what the user typed: `Shared/Groceries` goes into the extra folder
     * `Shared` when there is one, anything else into the main folder.
     */
    suspend fun createCategoryByName(name: String): Result<Uri>

    /** Finds or creates the note [relativePath] (without `.md`, folders included) in the vault [folderUri]. */
    suspend fun ensureNote(folderUri: Uri, relativePath: String): Result<Uri> = Result.failure(UnsupportedOperationException())

    suspend fun renameCategory(categoryUri: Uri, newName: String): Result<Unit>

    suspend fun deleteCategory(categoryUri: Uri): Result<Unit>

    /**
     * Fails with [TodoLineChangedException] when [expectedLine] is no longer in the source file, and with
     * [NoteChangedException] when the target is not as it was when [place] was chosen. Without a
     * [place] the task goes to the end.
     */
    suspend fun moveTodoLine(
        sourceUri: Uri,
        targetUri: Uri,
        lineIndex: Int,
        expectedLine: String,
        place: TaskPlace? = null,
    ): Result<Unit>

    /** The `🆔` of the open [todo], which gets one when it has none; fails when it is no longer there. */
    suspend fun ensureTaskId(uri: Uri, todo: Todo, markers: TaskMarkers): Result<String> = Result.failure(UnsupportedOperationException())

    /**
     * Moves tasks of several notes, each with what is below it, to [place] in [targetUri] or to its
     * end. Those that are there already or changed since they were read stay. Returns how many were
     * moved; fails with [NoteChangedException] when the target is not as it was when [place] was chosen.
     */
    suspend fun moveTodos(
        selected: Map<Uri, List<Todo>>,
        targetUri: Uri,
        markers: TaskMarkers,
        place: TaskPlace? = null,
    ): Result<Int> = Result.failure(UnsupportedOperationException())

    /**
     * Fails with [TodoLineChangedException] when [expectedLine] is no longer in the source file, and with
     * [NoteChangedException] when the target is not as it was when [place] was chosen. Without a
     * [place] the task goes to the end.
     */
    suspend fun copyTodoLine(
        sourceUri: Uri,
        targetUri: Uri,
        lineIndex: Int,
        expectedLine: String,
        place: TaskPlace? = null,
        /** Tasks the copy does not wait for. */
        withoutLinksTo: Set<String> = emptySet(),
    ): Result<Unit>

    fun hasPersistedReadWritePermission(uri: Uri): Boolean

    suspend fun countMarkdownFiles(folderUri: Uri): Result<Int>

    fun observeDocumentChanges(documentUri: Uri): Flow<Unit>

    fun observeMarkdownFilesChanges(folderUri: Uri): Flow<Unit>

    /** Changes to the notes of the main folder and every extra folder. */
    fun observeAllMarkdownFilesChanges(): Flow<Unit>

    /**
     * The keywords defined in `Todosian/Tags.md` of the folder that holds
     * [noteUri]; the main folder's when [noteUri] is null. Empty when there is no such note.
     */
    suspend fun getTagDefinitions(noteUri: Uri?): TagDefinitions

    /**
     * The tags last read for the folder of [noteUri], at once and without touching the folder, so a
     * screen shows tag symbols right away instead of `#tag` first; null when never read.
     */
    fun cachedTagDefinitions(noteUri: Uri?): TagDefinitions? = null

    /** Names of the reminder profiles in `Todosian/Reminders/` of [folderUri]. */
    suspend fun getReminderProfileNames(folderUri: Uri): List<String>

    /** The lines of the keyword note of [folderUri] itself; empty when there is none. */
    suspend fun readTagNote(folderUri: Uri): List<String>

    /**
     * Changes the keyword note of [folderUri] with [edit] on its current lines, creating the note
     * (and `Todosian/`) with [title] when needed. Fails with [NoteChangedException] when [edit]
     * returns null. Returns the lines written.
     */
    suspend fun editTagNote(folderUri: Uri, title: String, edit: (List<String>) -> List<String>?): Result<List<String>>

    /** The lines of the saved views note (`Todosian/Views.md`) of [folderUri]; empty when there is none. */
    suspend fun readViewNote(folderUri: Uri): List<String>

    /** Like [editTagNote] for the saved views note. */
    suspend fun editViewNote(folderUri: Uri, title: String, edit: (List<String>) -> List<String>?): Result<List<String>>

    /** The paths of all notes in the vault [folderUri], hidden ones too. */
    suspend fun listAllNotePaths(folderUri: Uri): Result<List<String>> = Result.success(emptyList())

    /** All notes and folders of the vault [folderUri], hidden ones and those in subfolders too. */
    suspend fun listVaultPlaces(folderUri: Uri): Result<VaultPlaces> = Result.success(VaultPlaces())

    /**
     * Hides the list or folder [key] (see [HiddenNotes]) in the vault [folderUri], or shows it
     * again. For everyone it is written to `Todosian/Hidden.md`.
     */
    suspend fun setHidden(folderUri: Uri, key: String, level: HiddenLevel): Result<Unit> =
        Result.failure(UnsupportedOperationException())

    /** The lines of the templates note (`Todosian/Templates.md`) of [folderUri]; empty when there is none. */
    suspend fun readTemplateNote(folderUri: Uri): List<String>

    /** Like [editTagNote] for the templates note. */
    suspend fun editTemplateNote(folderUri: Uri, title: String, edit: (List<String>) -> List<String>?): Result<List<String>>

    /** The vault of the note [noteUri] and its path in it, without `.md`; null when unknown. */
    fun notePlace(noteUri: Uri): Pair<Uri, String>? = null

    /** The folder that holds [noteUri]; the main folder when it is null or in none. */
    fun folderOf(noteUri: Uri?): Uri?

    /**
     * What subtasks can be suggested from for a task in [noteUri]: tasks of the same folder only, so
     * nothing private gets into a shared one, and its templates, else those of the main folder.
     */
    suspend fun getSubtaskSources(noteUri: Uri?, markers: TaskMarkers): SubtaskSources

    /** The saved views of all folders, in folder order. */
    suspend fun getSavedViews(): List<SavedView>

    /** The saved views last read, at once; null before the first read. */
    fun cachedSavedViews(): List<SavedView>? = null

    /** The lines of the profile note [name]; null when there is none. */
    suspend fun readReminderProfile(folderUri: Uri, name: String): List<String>?

    /** Like [editTagNote] for the profile note `Todosian/Reminders/<name>.md`. */
    suspend fun editReminderProfile(folderUri: Uri, name: String, edit: (List<String>) -> List<String>?): Result<List<String>>

    suspend fun deleteReminderProfile(folderUri: Uri, name: String): Result<Unit>

    /**
     * Looks whether another app changed the tags, views or reminder profiles; if so, screens,
     * widgets and reminders follow.
     */
    suspend fun checkConfigNotes()
}

class SafFileRepository(
    private val appContext: Context,
    private val preferencesManager: PreferencesManager,
    private val appSettingsRepository: AppSettingsRepository,
) : FileRepository {

    private val widgetUpdateScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val fileMutex = Mutex()
    
    @Volatile
    private var widgetUpdateJob: Job? = null

    /** The set of folders changed: let the watch service observe the new set. */
    private fun onFoldersChanged() {
        vaultSettings.onFoldersChanged()
        widgetUpdateScope.launch {
            runCatching {
                val mode = appSettingsRepository.settings.first().folderWatchMode
                FolderWatchScheduler.apply(appContext, mode)
            }.onFailure { Log.w(TAG, "Folder watch update failed", it) }
        }
    }

    private fun scheduleWidgetUpdate() {
        // Every path that changes notes or folders ends here, so reminders are re-planned too.
        TaskReminderScheduler.requestSync(appContext)
        widgetUpdateJob?.cancel()
        widgetUpdateJob = widgetUpdateScope.launch {
            delay(WIDGET_UPDATE_DEBOUNCE_MS)
            refreshTodosianWidget()
        }
    }


    private fun refreshTodosianWidget() {
        widgetUpdateScope.launch {
            runCatching {
                Log.d(TAG, "Refreshing Todosian widgets")
                WidgetRefresher.refreshWidgets(appContext)
            }.onFailure { Log.e(TAG, "Widget refresh failed", it) }
        }
    }

    companion object {
        private const val WIDGET_UPDATE_DEBOUNCE_MS = 50L
        private const val TAG = "SafFileRepository"
    }

    override fun getFolderUri(): Uri? = preferencesManager.getFolderUri()

    private val vaultSettings by lazy { VaultSettings.get(appContext) }

    override fun getExtraFolderUris(): List<Uri> {
        val main = getFolderUri()
        return preferencesManager.getExtraFolderUris().filter { it != main }
    }

    private fun allFolderUris(): List<Uri> = listOfNotNull(getFolderUri()) + getExtraFolderUris()

    override suspend fun addExtraFolder(uri: Uri): Result<Unit> {
        return withContext(Dispatchers.IO) {
            runCatching {
                require(uri != getFolderUri()) { "Already the main folder" }
                val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                appContext.contentResolver.takePersistableUriPermission(uri, flags)
                preferencesManager.saveExtraFolderUris(preferencesManager.getExtraFolderUris() + uri)
            }.onSuccess {
                scheduleWidgetUpdate()
                onFoldersChanged()
            }
        }
    }

    override suspend fun setDefaultVault(uri: Uri): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val main = getFolderUri() ?: throw IllegalStateException("No folder selected")
            if (uri == main) return@runCatching
            val extras = preferencesManager.getExtraFolderUris()
            require(uri in extras) { "Not a selected folder" }
            preferencesManager.saveExtraFolderUris(extras.map { if (it == uri) main else it })
            preferencesManager.saveFolderUri(uri)
        }.onSuccess {
            scheduleWidgetUpdate()
            onFoldersChanged()
        }
    }

    override suspend fun removeExtraFolder(uri: Uri): Result<Unit> {
        return withContext(Dispatchers.IO) {
            runCatching {
                preferencesManager.saveExtraFolderUris(preferencesManager.getExtraFolderUris() - uri)
                if (uri != getFolderUri()) {
                    val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                    runCatching { appContext.contentResolver.releasePersistableUriPermission(uri, flags) }
                    vaultSettings.forget(uri)
                }
            }.onSuccess {
                scheduleWidgetUpdate()
                onFoldersChanged()
            }
        }
    }

    private fun noteFolders(): List<NoteFolder> {
        val main = getFolderUri()
        return listOfNotNull(main?.let { NoteFolder(it, prefix = "") }) +
            getExtraFolderUris().map { NoteFolder(it, prefix = vaultNameOf(it) + "/") }
    }

    /** The vault's name in the app: the one the user gave it, else the folder's name. */
    private fun vaultNameOf(folderUri: Uri): String = vaultSettings.name(folderUri) ?: documentFolderNameOf(folderUri)

    private fun documentFolderNameOf(folderUri: Uri): String =
        runCatching { DocumentFile.fromTreeUri(appContext, folderUri)?.name }.getOrNull()
            ?: folderUri.lastPathSegment?.substringAfterLast(':')?.substringAfterLast('/')
            ?: folderUri.toString()

    override fun isCategoryUri(uri: Uri): Boolean {
        return allFolderUris().any { folderUri ->
            if (folderUri == uri) return@any false
            val documentId = runCatching { DocumentsContract.getDocumentId(uri) }.getOrNull()
            isDocumentWithinFolder(
                folderAuthority = folderUri.authority,
                candidateScheme = uri.scheme,
                candidateAuthority = uri.authority,
                candidateDocumentId = documentId,
            )
        }
    }

    private fun <T> foreignUriError(): Result<T> =
        Result.failure(IllegalArgumentException("URI is not a note in the selected folder"))

    override fun clearFolderUri() {
        preferencesManager.clearFolderUri()
        scheduleWidgetUpdate()
        onFoldersChanged()
    }

    override suspend fun persistFolderUri(uri: Uri): Result<Unit> {
        return withContext(Dispatchers.IO) {
            runCatching {
                val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                appContext.contentResolver.takePersistableUriPermission(uri, flags)
                preferencesManager.saveFolderUri(uri)
            }.onSuccess {
                scheduleWidgetUpdate()
                onFoldersChanged()
            }
        }
    }

    private val vaultSync by lazy { VaultSync.get(appContext) }

    override suspend fun getCategories(markers: TaskMarkers, fresh: Boolean): Result<List<Category>> {
        if (getFolderUri() == null) return Result.success(emptyList())
        return withContext(Dispatchers.IO) {
            runCatching {
                val folders = noteFolders()
                vaultSync.retainFolders(folders.map { it.uri })
                // Lists come from the note index; only notes that changed were read.
                categoriesOf(folders.flatMap { folder -> syncFolderOrEmpty(folder) }, markers)
            }
        }
    }

    override suspend fun getIndexedCategories(markers: TaskMarkers): List<Category> {
        if (getFolderUri() == null) return emptyList()
        return withContext(Dispatchers.IO) {
            runCatching {
                categoriesOf(noteFolders().flatMap { folder -> vaultSync.indexedNotes(folder.uri).map { folder to it } }, markers)
            }.getOrDefault(emptyList())
        }
    }

    private fun categoriesOf(notes: List<Pair<NoteFolder, SyncedNote>>, markers: TaskMarkers): List<Category> {
        val today = LocalDate.now().toString()
        return notes
            .map { (folder, synced) ->
                val todos = MarkdownParser.parse(synced.lines, markers)
                val activeTodos = todos.filter { !it.isDone }
                Category(
                    displayName = folder.prefix + synced.entry.relativePath,
                    uri = synced.entry.ref,
                    todoCount = todos.size,
                    doneCount = todos.count { it.isDone },
                    dueTodayCount = activeTodos.count { it.dueDate == today },
                    overdueCount = activeTodos.count { todo -> todo.dueDate?.let { it < today } == true },
                    openTodos = activeTodos,
                    todos = todos,
                    vault = folder.uri,
                    pathInVault = synced.entry.relativePath,
                )
            }
            .sortedBy { it.displayName.lowercase() }
    }

    override suspend fun readLines(uri: Uri): Result<List<String>> {
        if (!isCategoryUri(uri)) return foreignUriError()
        return withContext(Dispatchers.IO) {
            runCatching {
                fileMutex.withLock { readLinesInternal(uri) }
            }
        }
    }

    override suspend fun getDisplayName(uri: Uri): Result<String> {
        if (!isCategoryUri(uri)) return foreignUriError()
        return withContext(Dispatchers.IO) {
            runCatching {
                val file = DocumentFile.fromSingleUri(appContext, uri)
                    ?: throw IllegalStateException("Invalid file URI")
                file.name ?: ""
            }
        }
    }

    override suspend fun getFolderDisplayName(folderUri: Uri): Result<String> {
        return withContext(Dispatchers.IO) {
            runCatching {
                vaultSettings.name(folderUri)?.let { return@runCatching it }
                val folder = DocumentFile.fromTreeUri(appContext, folderUri)
                    ?: throw IllegalStateException("Invalid folder URI")
                folder.name
                    ?: folderUri.lastPathSegment
                    ?: folderUri.toString()
            }
        }
    }

    override suspend fun recoverInterruptedWrites() {
        withContext(Dispatchers.IO) {
            fileMutex.withLock {
                writeJournal.pending().forEach { entry ->
                    runCatching {
                        val uri = Uri.parse(entry.uri)
                        val current = runCatching { readBytesInternal(uri) }.getOrNull()
                        if (WriteJournal.recoveryFor(current, entry) == WriteJournal.Recovery.COMPLETE) {
                            Log.w(TAG, "Completing an interrupted save")
                            writeBytesInternal(uri, entry.new)
                            runCatching { appContext.contentResolver.notifyChange(uri, null) }
                        }
                    }.onFailure { Log.w(TAG, "Recovering an interrupted save failed", it) }
                    writeJournal.finish(entry.uri)
                }
            }
        }
    }

    override suspend fun writeLines(uri: Uri, lines: List<String>): Result<Unit> {
        if (!isCategoryUri(uri)) return foreignUriError()
        return withContext(Dispatchers.IO) {
            runCatching {
                fileMutex.withLock { writeLinesInternal(uri, lines) }
                Unit
            }
        }
    }

    override suspend fun updateLines(uri: Uri, transform: (List<String>) -> List<String>?): Result<List<String>?> {
        if (!isCategoryUri(uri)) return foreignUriError()
        val recorder = UndoRecorder.current()
        return withContext(Dispatchers.IO) {
            runCatching {
                fileMutex.withLock {
                    val currentLines = readLinesInternal(uri)
                    val newLines = transform(currentLines) ?: return@withLock null
                    if (newLines != currentLines) {
                        writeLinesInternal(uri, newLines).also { recorder?.add(uri.toString(), currentLines, it) }
                    } else {
                        newLines
                    }
                }
            }
        }
    }

    override suspend fun applyUndo(entry: UndoEntry, forward: Boolean): UndoResult = withContext(Dispatchers.IO) {
        runCatching {
            fileMutex.withLock {
                val uris = entry.changes.map { it.uri.toUri() }
                if (uris.any { !isCategoryUri(it) }) return@withLock UndoResult.FAILED
                val current = uris.map { readLinesInternal(it) }
                val unchanged = entry.changes.indices.all { i ->
                    UndoChanges.same(current[i], if (forward) entry.changes[i].before else entry.changes[i].after)
                }
                if (!unchanged) return@withLock UndoResult.CHANGED
                // A task added back comes first, as when moving: a failure leaves it twice, never lost.
                entry.changes.indices.sortedByDescending { i -> (if (forward) entry.changes[i].after else entry.changes[i].before).size }
                    .forEach { i -> writeLinesInternal(uris[i], if (forward) entry.changes[i].after else entry.changes[i].before) }
                UndoResult.DONE
            }
        }.onFailure { Log.w(TAG, "Undo failed", it) }.getOrDefault(UndoResult.FAILED)
    }

    /** The main folder must be readable; an extra folder that went missing is skipped. */
    private fun syncFolderOrEmpty(folder: NoteFolder): List<Pair<NoteFolder, SyncedNote>> {
        val notes = if (folder.prefix.isEmpty()) {
            vaultSync.notes(folder.uri)
        } else {
            runCatching { vaultSync.notes(folder.uri) }
                .onFailure { Log.w(TAG, "Skipping unreadable extra folder", it) }
                .getOrDefault(emptyList())
        }
        return notes.map { folder to it }
    }

    override suspend fun createCategoryByName(name: String): Result<Uri> {
        val mainFolder = getFolderUri()
            ?: return Result.failure(IllegalStateException("No folder selected"))
        val extras = withContext(Dispatchers.IO) {
            // `Name/List` works with the vault's name and with its folder's name.
            getExtraFolderUris().associateBy { documentFolderNameOf(it) } + getExtraFolderUris().associateBy { vaultNameOf(it) }
        }
        val (folderUri, fileName) = splitFolderPrefix(name.trim(), extras) ?: (mainFolder to name)
        return createCategory(folderUri, fileName)
    }

    override suspend fun ensureNote(folderUri: Uri, relativePath: String): Result<Uri> {
        if (allFolderUris().none { it == folderUri }) return foreignUriError()
        return withContext(Dispatchers.IO) {
            runCatching {
                fileMutex.withLock {
                    val (uri, created) = ensureNoteAtPath(appContext, folderUri, relativePath)
                    if (created) scheduleWidgetUpdate()
                    uri
                }
            }
        }
    }

    override suspend fun createCategory(folderUri: Uri, name: String): Result<Uri> {
        val cleaned = name.trim()
        if (cleaned.isEmpty()) return Result.failure(IllegalArgumentException("Empty name"))

        return withContext(Dispatchers.IO) {
            runCatching {
                val folder = DocumentFile.fromTreeUri(appContext, folderUri)
                    ?: throw IllegalStateException("Invalid folder URI")

                val fileName = if (cleaned.endsWith(".md", ignoreCase = true)) cleaned else "$cleaned.md"
                val created = folder.createFile("text/markdown", fileName)
                    ?: throw IllegalStateException("Unable to create file")

                scheduleWidgetUpdate()
                created.uri
            }
        }
    }

    override suspend fun renameCategory(categoryUri: Uri, newName: String): Result<Unit> {
        val cleaned = newName.trim()
        if (cleaned.isEmpty()) return Result.failure(IllegalArgumentException("Empty name"))

        return withContext(Dispatchers.IO) {
            runCatching {
                val fileName = cleaned
                    .removeSuffix(".md")
                    .removeSuffix(".MD")
                    .removeSuffix(".Md")
                    .removeSuffix(".mD")
                    .trim()
                    .let { base -> if (base.endsWith(".md", ignoreCase = true)) base else "$base.md" }

                val renamed = DocumentsContract.renameDocument(appContext.contentResolver, categoryUri, fileName)
                if (renamed == null) throw IllegalStateException("Unable to rename document")
                vaultSync.recordRename(categoryUri, renamed, fileName.dropLast(3))
                scheduleWidgetUpdate()
            }
        }
    }

    override suspend fun deleteCategory(categoryUri: Uri): Result<Unit> {
        return withContext(Dispatchers.IO) {
            runCatching {
                val file = DocumentFile.fromSingleUri(appContext, categoryUri)
                    ?: throw IllegalStateException("Invalid file URI")
                val ok = file.delete()
                if (!ok) throw IllegalStateException("Unable to delete file")
                vaultSync.recordDelete(categoryUri)
                allFolderUris().firstOrNull { isNoteOf(it, categoryUri.toString()) }?.let { folder ->
                    notePathIn(folder, categoryUri.toString())?.let { vaultSettings.onNoteMoved(folder, it, null) }
                }
                scheduleWidgetUpdate()
            }
        }
    }

    override suspend fun moveTodoLine(
        sourceUri: Uri,
        targetUri: Uri,
        lineIndex: Int,
        expectedLine: String,
        place: TaskPlace?,
    ): Result<Unit> {
        if (!isCategoryUri(sourceUri) || !isCategoryUri(targetUri)) return foreignUriError()
        val recorder = UndoRecorder.current()
        return withContext(Dispatchers.IO) {
            runCatching {
                fileMutex.withLock {
                    val sourceLines = readLinesInternal(sourceUri)
                    val currentIndex = MarkdownParser.locateTodoLine(sourceLines, lineIndex, expectedLine)
                        ?: throw TodoLineChangedException()
                    val targetLines = readLinesInternal(targetUri)
                    if (place != null && place.lines != targetLines) throw NoteChangedException()
                    val updated = MarkdownParser.tryMoveTodoLine(
                        sourceLines = sourceLines,
                        lineIndex = currentIndex,
                        targetLines = targetLines,
                        gap = place?.gap,
                    ) ?: throw TodoLineChangedException()

                    // Target first: if the second write fails the todo exists twice instead of not at all.
                    val writtenTarget = writeLinesInternal(targetUri, updated.second)
                    val writtenSource = writeLinesInternal(sourceUri, updated.first)
                    recorder?.add(targetUri.toString(), targetLines, writtenTarget)
                    recorder?.add(sourceUri.toString(), sourceLines, writtenSource)
                    Unit
                }
            }
        }
    }

    override suspend fun ensureTaskId(uri: Uri, todo: Todo, markers: TaskMarkers): Result<String> {
        if (!isCategoryUri(uri)) return foreignUriError()
        return withContext(Dispatchers.IO) {
            runCatching {
                fileMutex.withLock {
                    val lines = readLinesInternal(uri)
                    val index = MarkdownParser.locateOpenTodo(lines, todo.text, todo.lineIndex, markers) ?: throw TodoLineChangedException()
                    val (withId, id) = TaskIds.ensure(lines, index)
                    if (withId != lines) writeLinesInternal(uri, withId)
                    id
                }
            }
        }
    }

    override suspend fun moveTodos(
        selected: Map<Uri, List<Todo>>,
        targetUri: Uri,
        markers: TaskMarkers,
        place: TaskPlace?,
    ): Result<Int> {
        if (!isCategoryUri(targetUri) || selected.keys.any { !isCategoryUri(it) }) return foreignUriError()
        val recorder = UndoRecorder.current()
        return withContext(Dispatchers.IO) {
            runCatching {
                fileMutex.withLock {
                    val sources = (selected - targetUri).mapNotNull { (uri, todos) ->
                        val lines = readLinesInternal(uri)
                        val taken = BatchEdit.take(lines, todos, markers)
                        if (taken.blocks.isEmpty()) null else Triple(uri, lines, taken)
                    }
                    if (sources.isEmpty()) return@withLock 0
                    // Target first, as for a single task: a failure leaves tasks twice, never lost.
                    val targetLines = readLinesInternal(targetUri)
                    if (place != null && place.lines != targetLines) throw NoteChangedException()
                    val writtenTarget = writeLinesInternal(targetUri, BatchEdit.put(targetLines, sources.flatMap { it.third.blocks }, place?.gap))
                    recorder?.add(targetUri.toString(), targetLines, writtenTarget)
                    sources.sumOf { (uri, lines, taken) ->
                        recorder?.add(uri.toString(), lines, writeLinesInternal(uri, taken.rest))
                        taken.done
                    }
                }
            }
        }
    }

    override suspend fun copyTodoLine(
        sourceUri: Uri,
        targetUri: Uri,
        lineIndex: Int,
        expectedLine: String,
        place: TaskPlace?,
        withoutLinksTo: Set<String>,
    ): Result<Unit> {
        if (!isCategoryUri(sourceUri) || !isCategoryUri(targetUri)) return foreignUriError()
        return withContext(Dispatchers.IO) {
            runCatching {
                fileMutex.withLock {
                    val sourceLines = readLinesInternal(sourceUri)
                    val currentIndex = MarkdownParser.locateTodoLine(sourceLines, lineIndex, expectedLine)
                        ?: throw TodoLineChangedException()
                    val targetLines = readLinesInternal(targetUri)
                    if (place != null && place.lines != targetLines) throw NoteChangedException()
                    val updated = MarkdownParser.tryCopyTodoLine(
                        sourceLines = sourceLines,
                        lineIndex = currentIndex,
                        targetLines = targetLines,
                        gap = place?.gap,
                        withoutLinksTo = withoutLinksTo,
                    ) ?: throw TodoLineChangedException()

                    writeLinesInternal(targetUri, updated.second)
                    Unit
                }
            }
        }
    }

    override fun hasPersistedReadWritePermission(uri: Uri): Boolean {
        val perms = appContext.contentResolver.persistedUriPermissions
        val perm = perms.firstOrNull { it.uri == uri } ?: return false
        return perm.isReadPermission && perm.isWritePermission
    }

    override suspend fun countMarkdownFiles(folderUri: Uri): Result<Int> {
        return withContext(Dispatchers.IO) {
            runCatching {
                val scope = vaultSettings.scope(folderUri)
                scanMarkdownTree(appContext, folderUri, scope.recursive).files.count { scope.includes(it.relativePath) }
            }
        }
    }

    override fun observeDocumentChanges(documentUri: Uri): Flow<Unit> {
        return observeUrisChanges(
            uris = listOf(documentUri),
            notifyDescendants = false,
        )
    }

    override suspend fun getTagDefinitions(noteUri: Uri?): TagDefinitions = withContext(Dispatchers.IO) {
        val folder = tagFolderOf(noteUri) ?: return@withContext TagDefinitions.EMPTY
        runCatching {
            // A folder without its own tag note (e.g. an extra folder) uses the main folder's.
            val note = findTagNote(appContext, folder, getFolderUri())
            val lines = note?.let { readLinesInternal(it) }.orEmpty()
            rememberTagNote(folder, lines)
            peopleSettings.apply(folder, TagDefinitionParser.parse(lines))
        }.onFailure { Log.w(TAG, "Reading the keyword note failed", it) }
            .getOrElse { cachedTagDefinitions(noteUri) ?: TagDefinitions.EMPTY }
    }

    override fun cachedTagDefinitions(noteUri: Uri?): TagDefinitions? {
        val folder = tagFolderOf(noteUri) ?: return null
        val key = folder.toString()
        tagCache[key]?.let { return peopleSettings.apply(folder, it) }
        // After a restart: the copy of the tag note from the last read (a few hundred bytes).
        val lines = runCatching { tagCacheFile(key).takeIf { it.exists() }?.readLines() }.getOrNull() ?: return null
        return peopleSettings.apply(folder, TagDefinitionParser.parse(lines).also { tagCache[key] = it })
    }

    private val peopleSettings by lazy { PeopleSettings.get(appContext) }

    private val tagCache = java.util.concurrent.ConcurrentHashMap<String, TagDefinitions>()

    private fun rememberTagNote(folder: Uri, lines: List<String>) {
        val key = folder.toString()
        tagCache[key] = TagDefinitionParser.parse(lines)
        runCatching {
            val file = tagCacheFile(key)
            val text = lines.joinToString("\n")
            if (!file.exists() || file.readText() != text) {
                file.parentFile?.mkdirs()
                file.writeText(text)
            }
        }
    }

    private fun tagCacheFile(folderKey: String): java.io.File =
        java.io.File(appContext.noBackupFilesDir, "tag-notes/${folderKey.hashCode().toUInt()}.md")

    private fun tagFolderOf(noteUri: Uri?): Uri? {
        val folders = allFolderUris()
        return noteUri
            ?.let { uri -> runCatching { DocumentsContract.getDocumentId(uri) }.getOrNull() }
            ?.let { documentId ->
                val byTreeId = folders.associateBy { runCatching { DocumentsContract.getTreeDocumentId(it) }.getOrNull().orEmpty() }
                treeIdForDocument(documentId, byTreeId.keys.filter { it.isNotEmpty() }.toList())?.let(byTreeId::get)
            }
            ?: getFolderUri()
    }

    override suspend fun getReminderProfileNames(folderUri: Uri): List<String> = withContext(Dispatchers.IO) {
        runCatching { findReminderProfiles(appContext, folderUri).map { it.first } }
            .onFailure { Log.w(TAG, "Listing reminder profiles failed", it) }
            .getOrDefault(emptyList())
    }


    override suspend fun readTagNote(folderUri: Uri): List<String> = withContext(Dispatchers.IO) {
        runCatching { findTagNote(appContext, folderUri)?.let { readLinesInternal(it) } }.getOrNull().orEmpty()
    }

    override suspend fun editTagNote(folderUri: Uri, title: String, edit: (List<String>) -> List<String>?): Result<List<String>> =
        withContext(Dispatchers.IO) {
            runCatching {
                fileMutex.withLock {
                    val existing = findTagNote(appContext, folderUri)
                    val names = TAG_NOTE_NAMES
                    val (uri, created) = existing?.let { it to false }
                        ?: ensureConfigNote(appContext, folderUri, subfolderNames = null, fileNames = names)
                    editConfigNote(uri, created, "# $title", edit)
                }
            }
        }

    override suspend fun readViewNote(folderUri: Uri): List<String> = withContext(Dispatchers.IO) {
        runCatching { findConfigNote(appContext, folderUri, VIEW_NOTE_NAMES)?.let { readLinesInternal(it) } }.getOrNull().orEmpty()
    }

    override suspend fun editViewNote(folderUri: Uri, title: String, edit: (List<String>) -> List<String>?): Result<List<String>> =
        withContext(Dispatchers.IO) {
            runCatching {
                fileMutex.withLock {
                    val existing = findConfigNote(appContext, folderUri, VIEW_NOTE_NAMES)
                    val names = VIEW_NOTE_NAMES
                    val (uri, created) = existing?.let { it to false }
                        ?: ensureConfigNote(appContext, folderUri, subfolderNames = null, fileNames = names)
                    editConfigNote(uri, created, "# $title", edit)
                }
            }
        }

    private fun notePaths(folderUri: Uri): List<String> =
        scanMarkdownTree(appContext, folderUri, vaultSettings.includeSubfolders(folderUri)).files.map { it.relativePath }

    override suspend fun listAllNotePaths(folderUri: Uri): Result<List<String>> =
        withContext(Dispatchers.IO) { runCatching { notePaths(folderUri) } }

    override suspend fun listVaultPlaces(folderUri: Uri): Result<VaultPlaces> = withContext(Dispatchers.IO) {
        runCatching {
            val tree = scanMarkdownTree(appContext, folderUri, recursive = true)
            VaultPlaces(notes = tree.files.map { it.relativePath }, folders = tree.folderPaths)
        }
    }

    override suspend fun setHidden(folderUri: Uri, key: String, level: HiddenLevel): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            fileMutex.withLock {
                val everyone = level == HiddenLevel.EVERYONE
                val note = findConfigNote(appContext, folderUri, HIDDEN_NOTE_NAMES)
                // Without the note there is nothing to take back.
                if (everyone || note != null) {
                    val paths = notePaths(folderUri)
                    val (uri, created) = note?.let { it to false }
                        ?: ensureConfigNote(appContext, folderUri, subfolderNames = null, fileNames = HIDDEN_NOTE_NAMES)
                    val current = if (created) emptyList() else readLinesInternal(uri)
                    val updated = if (everyone) HiddenNotes.add(current, key, paths) else HiddenNotes.remove(current, key, paths)
                    if (updated != current) {
                        val heading = "# ${appContext.getString(R.string.hidden_note_title)}"
                        val intro = appContext.getString(R.string.hidden_note_intro)
                        editConfigNote(uri, created, heading) { lines ->
                            if (everyone) {
                                HiddenNotes.add(if (lines == listOf(heading)) lines + "" + intro else lines, key, paths)
                            } else {
                                HiddenNotes.remove(lines, key, paths)
                            }
                        }.let { vaultSettings.setHiddenForEveryone(folderUri, HiddenNotes.parse(it, paths)) }
                    }
                }
                vaultSettings.setHiddenHere(folderUri, key, hidden = level == HiddenLevel.HERE)
                scheduleWidgetUpdate()
            }
        }.onFailure { Log.w(TAG, "Changing what is hidden failed", it) }
    }

    override suspend fun readTemplateNote(folderUri: Uri): List<String> = withContext(Dispatchers.IO) {
        runCatching { findConfigNote(appContext, folderUri, TEMPLATE_NOTE_NAMES)?.let { readLinesInternal(it) } }.getOrNull().orEmpty()
    }

    override suspend fun editTemplateNote(folderUri: Uri, title: String, edit: (List<String>) -> List<String>?): Result<List<String>> =
        withContext(Dispatchers.IO) {
            runCatching {
                fileMutex.withLock {
                    val (uri, created) = findConfigNote(appContext, folderUri, TEMPLATE_NOTE_NAMES)?.let { it to false }
                        ?: ensureConfigNote(appContext, folderUri, subfolderNames = null, fileNames = TEMPLATE_NOTE_NAMES)
                    editConfigNote(uri, created, "# $title", edit)
                }
            }
        }

    override fun folderOf(noteUri: Uri?): Uri? = tagFolderOf(noteUri)

    // A hidden note is not in the index; its path then comes from its id.
    override fun notePlace(noteUri: Uri): Pair<Uri, String>? = vaultSync.noteInfo(noteUri)
        ?: folderOf(noteUri)?.let { folder -> notePathIn(folder, noteUri.toString())?.let { folder to it } }

    override suspend fun getSubtaskSources(noteUri: Uri?, markers: TaskMarkers): SubtaskSources {
        val folder = folderOf(noteUri) ?: return SubtaskSources()
        val templates = SubtaskTemplates.parse(readTemplateNote(folder)).ifEmpty {
            getFolderUri()?.takeIf { it != folder }?.let { SubtaskTemplates.parse(readTemplateNote(it)) }.orEmpty()
        }
        return SubtaskSources(
            history = getIndexedCategories(markers).filter { it.vault == folder }.map { it.tree },
            templates = templates,
        )
    }

    override suspend fun getSavedViews(): List<SavedView> = withContext(Dispatchers.IO) {
        allFolderUris().flatMap { folder ->
            runCatching {
                val note = findConfigNote(appContext, folder, VIEW_NOTE_NAMES) ?: return@runCatching emptyList()
                val definitions = findTagNote(appContext, folder, getFolderUri())?.let { TagDefinitionParser.parse(readLinesInternal(it)) }
                    ?: TagDefinitions.EMPTY
                SavedViews.parse(readLinesInternal(note), definitions, folder.toString())
            }.getOrDefault(emptyList())
        }.also { savedViewsCache = it }
    }

    @Volatile
    private var savedViewsCache: List<SavedView>? = null

    override fun cachedSavedViews(): List<SavedView>? = savedViewsCache

    override suspend fun readReminderProfile(folderUri: Uri, name: String): List<String>? = withContext(Dispatchers.IO) {
        runCatching {
            findReminderProfiles(appContext, folderUri).firstOrNull { it.first.equals(name, ignoreCase = true) }?.second
                ?.let { readLinesInternal(it) }
        }.getOrNull()
    }

    override suspend fun editReminderProfile(folderUri: Uri, name: String, edit: (List<String>) -> List<String>?): Result<List<String>> =
        withContext(Dispatchers.IO) {
            runCatching {
                fileMutex.withLock {
                    val existing = findReminderProfiles(appContext, folderUri).firstOrNull { it.first.equals(name, ignoreCase = true) }?.second
                    val folders = PROFILE_FOLDER_NAMES
                    val (uri, created) = existing?.let { it to false }
                        ?: ensureConfigNote(appContext, folderUri, folders, listOf("$name.md"))
                    editConfigNote(uri, created, "# $name", edit)
                }
            }
        }

    /** Reads the note again right before the change, so edits made elsewhere in the meantime survive. */
    private fun editConfigNote(uri: Uri, created: Boolean, title: String, edit: (List<String>) -> List<String>?): List<String> {
        val current = if (created) emptyList() else readLinesInternal(uri)
        val base = if (current.all { it.isBlank() }) listOf(title) else current
        val updated = edit(base) ?: throw NoteChangedException()
        // A new file gets a final newline; existing files keep theirs (see writeLinesInternal).
        writeLinesInternal(uri, if (created) updated + "" else updated)
        return updated
    }

    override suspend fun checkConfigNotes() {
        runCatching { FolderChangeCheck.checkConfig(appContext) }
            .onFailure { Log.w(TAG, "Checking the tags, views and profiles failed", it) }
    }

    override suspend fun deleteReminderProfile(folderUri: Uri, name: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val uri = findReminderProfiles(appContext, folderUri).firstOrNull { it.first.equals(name, ignoreCase = true) }?.second
                ?: return@runCatching
            DocumentsContract.deleteDocument(appContext.contentResolver, uri)
            scheduleWidgetUpdate()
        }
    }

    override fun observeAllMarkdownFilesChanges(): Flow<Unit> {
        val folders = allFolderUris()
        if (folders.isEmpty()) return emptyFlow()
        return folders.map { folder ->
            observeMarkdownFilesChanges(folder).catch { Log.w(TAG, "Cannot observe folder", it) }
        }.merge()
    }

    override fun observeMarkdownFilesChanges(folderUri: Uri): Flow<Unit> {
        val treeDocId = DocumentsContract.getTreeDocumentId(folderUri)
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(folderUri, treeDocId)

        return callbackFlow {
            val resolver = appContext.contentResolver

            val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
            var updateJob = scope.launch { }
            updateJob.cancel()

            var observedUris: List<Pair<Uri, Boolean>> = emptyList()

            lateinit var observer: ContentObserver

            suspend fun currentMarkdownUris(): List<Pair<Uri, Boolean>> {
                val tree = scanMarkdownTree(appContext, folderUri, vaultSettings.includeSubfolders(folderUri))

                val uris = mutableListOf<Pair<Uri, Boolean>>()
                // structural changes, in the selected folder and every scanned subfolder
                uris.add(folderUri to true)
                tree.folderIds.forEach { id ->
                    uris.add(DocumentsContract.buildChildDocumentsUriUsingTree(folderUri, id) to true)
                }
                // content changes
                tree.files.forEach { uris.add(it.ref to false) }
                return uris
            }

            fun scheduleUpdate() {
                updateJob.cancel()
                updateJob = scope.launch {
                    delay(200)
                    val next = runCatching { currentMarkdownUris() }.getOrElse { emptyList() }
                    if (next == observedUris) return@launch

                    runCatching { resolver.unregisterContentObserver(observer) }
                    observedUris = next
                    runCatching {
                        observedUris.forEach { (uri, notifyDescendants) ->
                            resolver.registerContentObserver(uri, notifyDescendants, observer)
                        }
                    }.onFailure { t ->
                        close(t)
                    }
                }
            }

            observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
                override fun onChange(selfChange: Boolean, changedUri: Uri?) {
                    trySend(Unit)
                    // Anything but a content change of a known note may add, remove or rename notes.
                    val isKnownNote = observedUris.any { (uri, notifyDescendants) -> !notifyDescendants && uri == changedUri }
                    if (!isKnownNote) scheduleUpdate()
                }
            }

            // initial register
            observedUris = listOf(
                folderUri to true,
                childrenUri to true,
            )
            runCatching {
                observedUris.forEach { (uri, notifyDescendants) ->
                    resolver.registerContentObserver(uri, notifyDescendants, observer)
                }
            }.onFailure { t ->
                close(t)
                return@callbackFlow
            }

            scheduleUpdate()

            awaitClose {
                updateJob.cancel()
                scope.cancel()
                runCatching { resolver.unregisterContentObserver(observer) }
            }
        }.conflate()
    }

    private fun observeUrisChanges(
        uris: List<Uri>,
        notifyDescendants: Boolean,
    ): Flow<Unit> {
        return callbackFlow {
            val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
                override fun onChange(selfChange: Boolean) {
                    trySend(Unit)
                }

                override fun onChange(selfChange: Boolean, changedUri: Uri?) {
                    trySend(Unit)
                }
            }

            val resolver = appContext.contentResolver
            runCatching {
                uris.forEach { uri ->
                    resolver.registerContentObserver(uri, notifyDescendants, observer)
                }
            }.onFailure { t ->
                close(t)
                return@callbackFlow
            }

            awaitClose {
                runCatching { resolver.unregisterContentObserver(observer) }
            }
        }.conflate()
    }

    // SAF offers no atomic replace, so truncate and write in one go. Not every provider knows "wt".
    private fun openTruncatingOutputStream(uri: Uri): OutputStream? {
        val resolver = appContext.contentResolver
        return try {
            resolver.openOutputStream(uri, "wt")
        } catch (e: FileNotFoundException) {
            resolver.openOutputStream(uri, "w")
        } catch (e: IllegalArgumentException) {
            resolver.openOutputStream(uri, "w")
        }
    }

    private fun readLinesInternal(uri: Uri): List<String> {
        appContext.contentResolver.openInputStream(uri)?.bufferedReader()?.use { reader ->
            return reader.readLines()
        } ?: throw IllegalStateException("Unable to open input stream")
    }

    private val writeJournal by lazy { WriteJournal(java.io.File(appContext.filesDir, "write-journal")) }

    private fun readBytesInternal(uri: Uri): ByteArray? =
        appContext.contentResolver.openInputStream(uri)?.use { it.readBytes() }

    private fun writeBytesInternal(uri: Uri, bytes: ByteArray) {
        // Should the write fail half way, the next look reads the note itself.
        vaultSync.invalidate(uri)
        openTruncatingOutputStream(uri)?.use { out ->
            runCatching { (out as? FileOutputStream)?.channel?.truncate(0) }
            out.write(bytes)
            out.flush()
            // Make sure the data reaches the disk before sync tools pick the file up.
            runCatching { (out as? FileOutputStream)?.fd?.sync() }
        } ?: throw IllegalStateException("Unable to open output stream")
        // The index takes over exactly the written bytes, never the other way round.
        runCatching { vaultSync.recordOwnWrite(uri, bytes) }.onFailure { Log.w(TAG, "Index update after write failed", it) }
    }

    /** Writes [requested] and returns the lines as written, which may carry a new `🆔` (step 9). */
    private fun writeLinesInternal(uri: Uri, requested: List<String>): List<String> {
        // Re-read the file so CRLF and the final newline survive the round trip through readLines().
        val originalBytes = readBytesInternal(uri) ?: ByteArray(0)
        val original = originalBytes.toString(Charsets.UTF_8)
        val lines = runCatching {
            TaskIds.assign(original.lines(), requested, SharedPrefsAppSettingsRepository.taskIdMode(appContext))
        }.getOrDefault(requested)
        // Encode everything before opening the file, so a failure cannot leave it half written.
        val bytes = joinLinesLike(original, lines).toByteArray(Charsets.UTF_8)
        // Old and new content go to the journal first, so an interrupted save can be repaired (D2).
        val journaled = runCatching { writeJournal.begin(uri.toString(), originalBytes, bytes) }.isSuccess
        // Lines written here are this device's own, never "new for you" (P1).
        runCatching {
            NewTaskAlerts.recordOwnLines(appContext, lines.toSet() - original.lines().toSet())
            UnblockedTaskAlerts.recordClosed(appContext, UnblockedTasks.closedIds(original.lines(), lines))
        }
        writeBytesInternal(uri, bytes)
        if (journaled) {
            // Read back: some providers report success but keep old bytes at the end of the file.
            if (readBytesInternal(uri)?.contentEquals(bytes) != true) {
                writeBytesInternal(uri, bytes)
                check(readBytesInternal(uri)?.contentEquals(bytes) == true) { "Saved note differs from what was written" }
            }
            writeJournal.finish(uri.toString())
        }

        try {
            appContext.contentResolver.notifyChange(uri, null)
        } catch (e: Exception) {
            // Ignore
        }
        scheduleWidgetUpdate()
        return lines
    }
}
