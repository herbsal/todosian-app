package com.isotjs.todosian.notifications

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.util.Log
import androidx.core.content.edit
import com.isotjs.todosian.data.PeopleSettings
import com.isotjs.todosian.data.PreferencesManager
import com.isotjs.todosian.data.VaultSettings
import com.isotjs.todosian.data.VaultSync
import com.isotjs.todosian.data.findReminderProfiles
import com.isotjs.todosian.data.findTagNote
import com.isotjs.todosian.data.isNoteOf
import com.isotjs.todosian.data.notePathIn
import com.isotjs.todosian.data.model.Todo
import com.isotjs.todosian.data.settings.AppSettings
import com.isotjs.todosian.data.settings.DeletedNoteReminders
import com.isotjs.todosian.data.settings.SharedPrefsAppSettingsRepository
import com.isotjs.todosian.utils.AlertLevel
import com.isotjs.todosian.utils.Dependencies
import com.isotjs.todosian.utils.LinkedTask
import com.isotjs.todosian.utils.ListRuleKind
import com.isotjs.todosian.utils.MarkdownParser
import com.isotjs.todosian.utils.SeenNote
import com.isotjs.todosian.utils.SeenTask
import com.isotjs.todosian.utils.TagDefinitionParser
import com.isotjs.todosian.utils.People
import com.isotjs.todosian.utils.TagDefinitions
import com.isotjs.todosian.utils.TagDisplay
import com.isotjs.todosian.utils.TagDisplaySettings
import com.isotjs.todosian.utils.TagText
import com.isotjs.todosian.utils.TaskTree
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

/**
 * Keeps one exact alarm per open todo with a ⏰ reminder. The notes are the only source of truth:
 * every sync re-reads them, so alarms follow edits made in Todosian, Obsidian or via Syncthing.
 */
object TaskReminderScheduler {
    const val ACTION_FIRE = "com.isotjs.todosian.action.TASK_REMINDER"

    const val EXTRA_FILE_URI = "file_uri"
    const val EXTRA_TEXT = "text"
    const val EXTRA_REMINDER = "reminder"
    const val EXTRA_LINE_INDEX = "line_index"
    const val EXTRA_KEY = "key"
    const val EXTRA_FROM_PROFILE = "from_profile"
    const val EXTRA_DAY_ONLY = "day_only"
    const val EXTRA_DISPLAY_TEXT = "display_text"
    const val EXTRA_TASK_ID = "task_id"
    const val EXTRA_PARENT_TEXT = "parent_text"
    const val EXTRA_STEPS = "steps"
    const val EXTRA_WAITS_FOR = "waits_for"
    /** The day a repeating task moves to when this time is skipped. */
    const val EXTRA_SKIP_TO = "skip_to"

    private const val TAG = "TaskReminderScheduler"
    private const val STATE_PREFS = "task_reminder_state"
    private const val KEY_SCHEDULED = "scheduled"
    private const val KEY_NOTIFIED = "notified"
    private const val KEY_MISSED = "missed"
    const val TEST_DELAY_SECONDS = 10
    private const val KEY_SIGNATURES = "alarm_signatures"
    private const val RECORD_SEPARATOR = '\u001E'
    private const val SYNC_DEBOUNCE_MS = 750L

    private val syncMutex = Mutex()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    private var pendingSync: Job? = null

    /** Debounced [sync], for callers that just wrote a note and should not wait. */
    fun requestSync(context: Context) {
        val appContext = context.applicationContext
        pendingSync?.cancel()
        pendingSync = scope.launch {
            delay(SYNC_DEBOUNCE_MS)
            sync(appContext)
        }
    }

    suspend fun sync(context: Context) {
        val appContext = context.applicationContext
        syncMutex.withLock {
            withContext(Dispatchers.IO) {
                runCatching { syncLocked(appContext) }
                    .onFailure { Log.w(TAG, "Reminder sync failed", it) }
            }
        }
    }

    /** Remembers that [key] was just shown, so it is only repeated as the setting allows. */
    fun markNotified(context: Context, key: String, at: LocalDateTime = LocalDateTime.now()) {
        val prefs = statePrefs(context)
        val notified = readNotified(prefs).toMutableMap().apply { put(key, at) }
        prefs.edit { putStringSet(KEY_NOTIFIED, encode(notified)) }
    }

    /** Remembers that Android blocked the reminder [key]. */
    fun recordMissed(context: Context, key: String) {
        val prefs = statePrefs(context)
        prefs.edit { putStringSet(KEY_MISSED, prefs.getStringSet(KEY_MISSED, emptySet()).orEmpty() + key) }
    }

    /** How many reminders Android blocked since notifications last worked. */
    fun missedCount(context: Context): Int = statePrefs(context).getStringSet(KEY_MISSED, emptySet()).orEmpty().size

    /** Whether any reminder is planned, so a problem with them matters. */
    fun hasPlanned(context: Context): Boolean = !statePrefs(context).getStringSet(KEY_SCHEDULED, emptySet()).isNullOrEmpty()

    /**
     * Shows blocked reminders now that notifications work again; the planner leaves out those of
     * finished tasks and those older than [TaskReminderPlanner.CATCH_UP].
     */
    suspend fun showMissed(context: Context) {
        val prefs = statePrefs(context)
        if (missedCount(context) == 0 || !ReminderHealth.canShow(context)) return
        syncMutex.withLock {
            val missed = prefs.getStringSet(KEY_MISSED, emptySet()).orEmpty()
            prefs.edit {
                putStringSet(KEY_NOTIFIED, encode(readNotified(prefs) - missed))
                remove(KEY_MISSED)
            }
        }
        sync(context)
    }

    /** Plans a test reminder in [TEST_DELAY_SECONDS], through the same kind of alarm as real ones. */
    fun scheduleTest(context: Context) {
        val intent = Intent(context, TaskReminderReceiver::class.java).apply { action = TaskReminderReceiver.ACTION_TEST }
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        wakeAt(context.getSystemService(AlarmManager::class.java), System.currentTimeMillis() + TEST_DELAY_SECONDS * 1000L, pendingIntent)
    }

    private suspend fun syncLocked(context: Context) {
        val preferences = PreferencesManager(context)
        val settings = SharedPrefsAppSettingsRepository(context).settings.first()
        val markers = settings.toTaskMarkers()
        val folders = (listOfNotNull(preferences.getFolderUri()) + preferences.getExtraFolderUris()).distinct()
        val vaultSettings = VaultSettings.get(context)
        val tagDisplay = TagDisplaySettings.decode(settings.tagDisplay)

        val sync = VaultSync.get(context)
        sync.retainFolders(folders)
        val looks = folders.associateWith { folder -> runCatching { sync.notes(folder) }.getOrElse { emptyList() } }
        // "Already shown", "already seen" and a list's own alert level stay with a renamed note.
        val renames = sync.takeRenames()
        val deletions = sync.takeDeletions()
        NewTaskAlerts.carryOver(context, renames)
        carryOverListRules(vaultSettings, folders, renames)
        val news = mutableListOf<NewTaskNews>()
        val taken = mutableListOf<TakenNews>()
        val trees = looks.values.flatten().associate { it.entry.ref.toString() to TaskTree(MarkdownParser.parse(it.lines, markers)) }
        val linked = if (!settings.enableTasksPluginSupport) emptyList() else {
            looks.flatMap { (folder, notes) ->
                notes.flatMap { note ->
                    val key = note.entry.ref.toString()
                    trees.getValue(key).todos.map { LinkedTask(folder.toString(), key, it) }
                }
            }
        }
        val links = Dependencies(linked)
        // A note that cannot be read right now must not look as if its tasks were done.
        val allRead = looks.values.all { notes -> notes.isNotEmpty() && notes.all { it.isKnown } }
        val unblocked = if (!allRead) emptyMap() else {
            runCatching { UnblockedTaskAlerts.look(context, linked, links, settings.unblockedAlerts) }
                .onFailure { Log.w(TAG, "Checking for tasks set free failed", it) }
                .getOrDefault(emptyList()).groupBy { it.note }
        }
        // Needs all notes too: a task missing for a moment would lose its count.
        val putOff = if (!allRead || !settings.enableTasksPluginSupport) emptyMap() else {
            runCatching { PostponeQuestions.look(context, linked, settings, renames) }
                .onFailure { Log.w(TAG, "Counting tasks put off failed", it) }
                .getOrDefault(emptyList()).groupBy { it.first.note }
        }
        val possible = mutableListOf<Pair<LinkedTask, String>>()
        val questions = mutableListOf<PostponeQuestions.Question>()
        val candidates = looks.flatMap { (folder, notes) ->
            val rules = vaultSettings.alertRules(folder)
            val watched = mutableListOf<SeenNote>()
            val profile = if (settings.profileRemindersEnabled) loadProfile(context, preferences, folder) else null
            val personScope = preferences.getPersonScope(folder)
            // Always read: notifications show the tags as symbols, as in the app.
            val people = PeopleSettings.get(context)
            val definitions = people.apply(folder, loadTagDefinitions(context, folder))
            val me = definitions.me
            val display = { text: String -> TagDisplay.plainText(text, definitions, tagDisplay) }
            val fromNotes = notes.flatMap { synced ->
                val file = synced.entry
                val fileKey = file.ref.toString()
                // Notes come from the note index; only changed ones were read.
                val readLines = synced.takeIf { it.isKnown }?.lines
                val lines = readLines.orEmpty()
                val tree = trees.getValue(fileKey)
                val allOpen = tree.todos.filter { !it.isDone }
                watched += SeenNote(
                    key = fileKey,
                    open = readLines?.let { allOpen.map { todo -> seenTask(todo, lines, definitions) } },
                )
                if (rules.levelOf(file.relativePath) != AlertLevel.NONE) {
                    possible += unblocked[fileKey].orEmpty().filter { personScope?.allows(it.todo.text, definitions) ?: true }
                        .map { it to display(it.todo.text) }
                }
                questions += putOff[fileKey].orEmpty().filter { (task, _) -> personScope?.allows(task.todo.text, definitions) ?: true }
                    .map { (task, count) ->
                        val ref = TaskRef(fileKey, task.todo.text, task.todo.lineIndex, task.todo.taskId, display(task.todo.text))
                        PostponeQuestions.Question(ref, count, quiet = rules.levelOf(file.relativePath) == AlertLevel.NONE)
                    }
                if (!settings.timedRemindersEnabled || rules.levelOf(file.relativePath) == AlertLevel.NONE) return@flatMap emptyList()
                // Only tasks of the people chosen on this device remind, also those with ⏰.
                val open = allOpen.filter { todo -> personScope?.allows(todo.text, definitions) ?: true }
                val direct = open.mapNotNull { todo ->
                    val reminder = MarkdownParser.parseReminder(todo.reminder) ?: return@mapNotNull null
                    // The user set this time, so it rings all the same and says what comes first.
                    val waitsFor = links.blockersOf(folder.toString(), todo).takeIf { it.isNotEmpty() }?.joinToString(", ") { display(it.todo.text) }
                    ReminderCandidate(fileKey, todo.text, reminder, todo.lineIndex, taskId = todo.taskId, waitsFor = waitsFor)
                }
                // Reminders the app adds by itself wait along with the task.
                val free = open.filterNot { links.isWaiting(folder.toString(), it) }
                val fromProfile = profile?.let {
                    ProfileReminderPlanner.candidates(
                        fileKey = fileKey,
                        todos = free.map { todo ->
                            ProfileTodo(
                                text = todo.text,
                                lineIndex = todo.lineIndex,
                                tags = TagText.tagsIn(todo.text),
                                date = (todo.dueDate ?: todo.scheduledDate ?: todo.startDate)
                                    ?.let { raw -> runCatching { LocalDate.parse(raw) }.getOrNull() },
                                hasOwnReminder = MarkdownParser.parseReminder(todo.reminder) != null,
                                taskId = todo.taskId,
                            )
                        },
                        profile = it,
                        definitions = definitions,
                    )
                }.orEmpty()
                val onTheDay = if (settings.enableTasksPluginSupport && settings.untimedRemindersEnabled) {
                    free.mapNotNull { todo -> dayCandidate(fileKey, todo, settings, fromProfile) }
                } else {
                    emptyList()
                }
                val shown = (direct + fromProfile + onTheDay).map { candidate ->
                    val parent = tree.at(candidate.lineIndex)?.let(tree::parentOf)
                    candidate.copy(displayText = display(candidate.text), parentText = parent?.let { display(it.text) })
                }
                DayReminderPlanner.merge(shown) { line -> tree.at(line)?.let(tree::ancestorsOf).orEmpty().map { it.lineIndex } }
            }
            // Every note is looked at, also a quiet one, so allowing it later tells nothing old.
            runCatching {
                val paths = notes.associate { it.entry.ref.toString() to it.entry.relativePath }
                val told = { path: String -> settings.newTaskAlertsEnabled && rules.levelOf(path) == AlertLevel.ALL }
                val newsOf = { fileKey: String, path: String, tasks: List<SeenTask> ->
                    NewTaskNews(
                        fileKey = fileKey,
                        listName = path.substringAfterLast('/'),
                        tasks = tasks.map { NewTask(it, display(it.text)) },
                        canClaim = me != null && people.claimInAlerts,
                    )
                }
                val looked = NewTaskAlerts.look(context, folder, vaultSettings.scope(folder), watched, definitions)
                // Before the new ones are told: taking over is about what was told earlier.
                NewTaskAlerts.takenByOthers(context, watched, me?.primaryTag?.lowercase()).forEach { (fileKey, change) ->
                    val path = paths[fileKey]?.takeIf(told) ?: return@forEach
                    taken += TakenNews(
                        remaining = newsOf(fileKey, path, change.remaining),
                        taken = change.taken.map { task ->
                            val names = definitions.people.filter { it.primaryTag.lowercase() in task.by }.joinToString(", ") { it.label }
                            names to display(task.task.base)
                        },
                        aloud = people.tellWhenTaken,
                    )
                }
                looked.forEach { (fileKey, tasks) ->
                    val path = paths.getValue(fileKey)
                    val mine = tasks.filter { personScope?.allows(it.text, definitions) ?: true }
                    if (mine.isNotEmpty() && told(path)) news += newsOf(fileKey, path, mine)
                }
            }.onFailure { Log.w(TAG, "Checking for new tasks failed", it) }
            fromNotes
        }

        NewTaskAlerts.retainFolders(context, folders)
        NewTaskAlerts.showTaken(context, taken)
        NewTaskAlerts.announce(context, news)
        UnblockedTaskAlerts.announce(context, possible)
        PostponeQuestions.ask(context, questions)
        val prefs = statePrefs(context)
        // "Already shown" also stays with a task whose text was fixed.
        val notified = TaskReminderPlanner.carryOverNotified(readNotified(prefs), candidates, renames)
        val previous = prefs.getStringSet(KEY_SCHEDULED, emptySet()).orEmpty()
        val plan = TaskReminderPlanner.plan(candidates, LocalDateTime.now(), notified, settings.reminderRepeat, previous)

        val alarmManager = context.getSystemService(AlarmManager::class.java)
        val previousSignatures = decodeSignatures(prefs.getStringSet(KEY_SIGNATURES, emptySet()).orEmpty())
        val planned = plan.map { it.key }.toSet()
        val cancelled = previous - planned
        cancelled.forEach { key -> cancelAlarm(context, alarmManager, key) }
        if (settings.deletedNoteReminders == DeletedNoteReminders.NOTIFY) {
            // Reminders that went away with a note deleted outside the app, by the note's path.
            val byNote = cancelled.mapNotNull { key -> deletions[TaskReminderPlanner.fileKeyOf(key)] }
                .groupingBy { it }.eachCount()
            runCatching { DeletedNoteNotice.show(context, byNote) }.onFailure { Log.w(TAG, "Deleted note notice failed", it) }
        }
        // Only alarms that are new or changed are set again; the others stay as they are. An alarm
        // the system dropped (restart, app stopped) has no pending intent any more and is set too.
        val signatures = plan.associate { it.key to TaskReminderPlanner.signatureOf(it) }
        val changed = plan.filter {
            previousSignatures[it.key] != signatures[it.key] || it.key !in previous || !alarmExists(context, it.key)
        }
        changed.forEach { setAlarm(context, alarmManager, it) }

        prefs.edit {
            putStringSet(KEY_SCHEDULED, planned)
            putStringSet(KEY_SIGNATURES, encodeSignatures(signatures))
            putStringSet(KEY_NOTIFIED, encode(notified))
        }
        Log.d(TAG, "Planned ${plan.size} reminder(s), set ${changed.size}, cancelled ${cancelled.size}")
    }

    private fun dayCandidate(fileKey: String, todo: Todo, settings: AppSettings, fromProfile: List<ReminderCandidate>) =
        DayReminderPlanner.candidate(
            fileKey = fileKey,
            text = todo.text,
            lineIndex = todo.lineIndex,
            taskId = todo.taskId,
            date = (todo.dueDate ?: todo.scheduledDate)?.let { raw -> runCatching { LocalDate.parse(raw) }.getOrNull() },
            time = LocalTime.of(settings.untimedReminderHour, settings.untimedReminderMinute),
            hasOwnReminder = MarkdownParser.parseReminder(todo.reminder) != null,
            fromProfile = fromProfile,
        )

    /** Whether [todo], a task without a time, was already announced for its day, alone or with a task above it in [tree]. */
    internal fun wasRemindedOnItsDay(context: Context, fileKey: String, todo: Todo, tree: TaskTree, settings: AppSettings): Boolean {
        val candidate = dayCandidate(fileKey, todo, settings, emptyList()) ?: return false
        val notified = readNotified(statePrefs(context))
        return (listOf(candidate) + tree.ancestorsOf(todo).mapNotNull { dayCandidate(fileKey, it, settings, emptyList()) })
            .any { it.reminder == candidate.reminder && TaskReminderPlanner.keyOf(it) in notified }
    }

    private fun carryOverListRules(vaultSettings: VaultSettings, folders: List<Uri>, renames: Map<String, String>) {
        renames.forEach { (old, new) ->
            val folder = folders.firstOrNull { isNoteOf(it, old) && isNoteOf(it, new) } ?: return@forEach
            val oldPath = notePathIn(folder, old) ?: return@forEach
            val newPath = notePathIn(folder, new) ?: return@forEach
            ListRuleKind.entries.forEach { kind -> vaultSettings.changeListRules(kind, folder) { it.renamed(oldPath, newPath) } }
            vaultSettings.onNoteMoved(folder, oldPath, newPath)
        }
    }

    private fun seenTask(todo: Todo, lines: List<String>, definitions: TagDefinitions): SeenTask {
        val people = People.assigned(todo.text, definitions)
        return SeenTask(
            text = todo.text,
            line = lines.getOrElse(todo.lineIndex) { todo.text },
            base = People.without(todo.text, definitions),
            people = people.mapTo(HashSet()) { it.primaryTag.lowercase() },
            mine = definitions.me in people,
        )
    }

    /** The reminder profile chosen on this device for [folder], or null. */
    private fun loadProfile(context: Context, preferences: PreferencesManager, folder: Uri): ReminderProfile? {
        val name = preferences.getReminderProfile(folder) ?: return null
        return runCatching {
            val uri = findReminderProfiles(context, folder).firstOrNull { it.first.equals(name, ignoreCase = true) }?.second
                ?: return@runCatching null
            val lines = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readLines() }.orEmpty()
            ReminderProfileParser.parse(name, lines)
        }.onFailure { Log.w(TAG, "Reading reminder profile failed", it) }.getOrNull()
    }

    /** The tags that count for [folder]; without its own tags note those of the default vault, as in the app. */
    internal fun loadTagDefinitions(context: Context, folder: Uri): TagDefinitions = runCatching {
        val note = findTagNote(context, folder, PreferencesManager(context).getFolderUri()) ?: return@runCatching TagDefinitions.EMPTY
        val lines = context.contentResolver.openInputStream(note)?.bufferedReader()?.use { it.readLines() }.orEmpty()
        TagDefinitionParser.parse(lines)
    }.getOrDefault(TagDefinitions.EMPTY)

    private fun setAlarm(context: Context, alarmManager: AlarmManager, planned: PlannedReminder) {
        val triggerMillis = planned.triggerAt.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        wakeAt(alarmManager, triggerMillis, firePendingIntent(context, planned.key, planned.candidate))
    }

    /** An alarm on time where Android allows it, else as close as it gets. */
    internal fun wakeAt(alarmManager: AlarmManager, triggerMillis: Long, pendingIntent: PendingIntent) {
        val canBeExact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarmManager.canScheduleExactAlarms()
        try {
            if (canBeExact) {
                alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerMillis, pendingIntent)
            } else {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerMillis, pendingIntent)
            }
        } catch (e: SecurityException) {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerMillis, pendingIntent)
        }
    }

    /** An alarm went off: its pending intent is dropped, so the next sync sets it again if still due. */
    fun onAlarmFired(context: Context, key: String) {
        val intent = Intent(context, TaskReminderReceiver::class.java).apply {
            action = ACTION_FIRE
            data = alarmUri(key)
        }
        PendingIntent.getBroadcast(context, 0, intent, PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE)?.cancel()
    }

    private fun alarmExists(context: Context, key: String): Boolean {
        val intent = Intent(context, TaskReminderReceiver::class.java).apply {
            action = ACTION_FIRE
            data = alarmUri(key)
        }
        return PendingIntent.getBroadcast(context, 0, intent, PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE) != null
    }

    private fun cancelAlarm(context: Context, alarmManager: AlarmManager, key: String) {
        val intent = Intent(context, TaskReminderReceiver::class.java).apply {
            action = ACTION_FIRE
            data = alarmUri(key)
        }
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            0,
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE,
        ) ?: return
        alarmManager.cancel(pendingIntent)
        pendingIntent.cancel()
    }

    private fun firePendingIntent(context: Context, key: String, candidate: ReminderCandidate): PendingIntent {
        val intent = Intent(context, TaskReminderReceiver::class.java).apply {
            action = ACTION_FIRE
            // The data URI makes each reminder's PendingIntent distinct; extras alone would not.
            data = alarmUri(key)
            putExtras(reminderExtras(key, candidate.fileKey, candidate.text, candidate.reminder, candidate.lineIndex))
            putExtra(EXTRA_FROM_PROFILE, candidate.fromProfile)
            putExtra(EXTRA_DAY_ONLY, candidate.dayOnly)
            putExtra(EXTRA_DISPLAY_TEXT, candidate.displayText)
            putExtra(EXTRA_TASK_ID, candidate.taskId)
            putExtra(EXTRA_PARENT_TEXT, candidate.parentText)
            putExtra(EXTRA_STEPS, candidate.steps.toTypedArray())
            putExtra(EXTRA_WAITS_FOR, candidate.waitsFor)
        }
        return PendingIntent.getBroadcast(
            context,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    fun reminderExtras(
        key: String,
        fileUri: String,
        text: String,
        reminder: LocalDateTime,
        lineIndex: Int,
    ) = android.os.Bundle().apply {
        putString(EXTRA_KEY, key)
        putString(EXTRA_FILE_URI, fileUri)
        putString(EXTRA_TEXT, text)
        putString(EXTRA_REMINDER, MarkdownParser.formatReminder(reminder))
        putInt(EXTRA_LINE_INDEX, lineIndex)
    }

    fun alarmUri(key: String): Uri = Uri.parse("todosian-reminder://alarm/" + Uri.encode(key))

    private fun statePrefs(context: Context) =
        context.applicationContext.getSharedPreferences(STATE_PREFS, Context.MODE_PRIVATE)

    private fun readNotified(prefs: android.content.SharedPreferences): Map<String, LocalDateTime> =
        prefs.getStringSet(KEY_NOTIFIED, emptySet()).orEmpty().mapNotNull { record ->
            val separator = record.lastIndexOf(RECORD_SEPARATOR)
            if (separator <= 0) return@mapNotNull null
            val at = runCatching { LocalDateTime.parse(record.substring(separator + 1)) }.getOrNull()
                ?: return@mapNotNull null
            record.substring(0, separator) to at
        }.toMap()

    private fun encodeSignatures(signatures: Map<String, String>): Set<String> =
        signatures.map { (key, signature) -> "$key$RECORD_SEPARATOR$signature" }.toSet()

    private fun decodeSignatures(records: Set<String>): Map<String, String> =
        records.mapNotNull { record ->
            // The key never holds the record separator; the signature comes after the first one.
            val separator = record.indexOf(RECORD_SEPARATOR)
            if (separator <= 0) null else record.substring(0, separator) to record.substring(separator + 1)
        }.toMap()

    private fun encode(notified: Map<String, LocalDateTime>): Set<String> =
        notified.map { (key, at) -> "$key$RECORD_SEPARATOR$at" }.toSet()
}
