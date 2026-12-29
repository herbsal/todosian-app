package com.isotjs.todosian.notifications

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import com.isotjs.todosian.MainActivity
import com.isotjs.todosian.R
import com.isotjs.todosian.data.VaultScope
import com.isotjs.todosian.data.isNoteOf
import com.isotjs.todosian.utils.AlertLevel
import com.isotjs.todosian.utils.ClaimMode
import com.isotjs.todosian.utils.NewTasks
import com.isotjs.todosian.utils.SeenNote
import com.isotjs.todosian.utils.SeenTask
import com.isotjs.todosian.utils.TagDefinitions
import com.isotjs.todosian.utils.TakenTask
import com.isotjs.todosian.utils.ToldTask

/** A new task and its text as shown, with tags as symbols. */
data class NewTask(val task: SeenTask, val display: String)

/** New tasks of one list; with [canClaim] they can be taken from the notification. */
data class NewTaskNews(val fileKey: String, val listName: String, val tasks: List<NewTask>, val canClaim: Boolean = false)

/** Tasks of a list that others took since they were told about, and those of the last notification still open to all. */
data class TakenChange(val taken: List<TakenTask>, val remaining: List<SeenTask>)

/** What others took from a list, as names and task, for its notification; [aloud] tells it even when that is gone. */
data class TakenNews(val remaining: NewTaskNews, val taken: List<Pair<String, String>>, val aloud: Boolean)

/**
 * "New for you": a notification when someone else adds a task, also without ⏰, unless the list or
 * its folder was made quiet on this device ([com.isotjs.todosian.utils.AlertRules]). Runs as part of every reminder sync, so it follows the folder watch.
 */
object NewTaskAlerts {
    private const val TAG = "NewTaskAlerts"
    private const val PREFS = "new_task_state"
    private const val KEY_SEEN_PREFIX = "seen:"
    private const val KEY_SCOPE_PREFIX = "scope:"
    private const val KEY_UNREAD_PREFIX = "unread:"
    private const val KEY_OWN = "own_lines"

    /** Goes up when the parser reads tasks it left out before. */
    private const val READS = "r3"
    private const val KEY_TOLD_PREFIX = "told:"
    private const val TOLD_KEEP_MILLIS = 3L * 24 * 60 * 60 * 1000
    private const val EXTRA_IS_NEWS = "todosian.new_tasks"
    private const val OWN_KEEP_MILLIS = 3L * 24 * 60 * 60 * 1000
    private const val OWN_MAX = 500
    private const val CHANNEL_ID = "new_tasks"
    private const val NOTIFICATION_ID_BASE = 0x20000000
    private const val SUMMARY_NOTIFICATION_ID = 5003

    /** With new tasks in more lists than this at once, one notification tells about all. */
    private const val MAX_SINGLE_LISTS = 3
    private const val MUTED_TIMEOUT_MILLIS = 60_000L

    private fun prefs(context: Context) = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** Remembers lines this device just wrote, so they never count as someone else's new task. */
    @Synchronized
    fun recordOwnLines(context: Context, lines: Collection<String>) {
        if (lines.isEmpty()) return
        val now = System.currentTimeMillis()
        val prefs = prefs(context)
        val kept = prefs.getStringSet(KEY_OWN, emptySet()).orEmpty()
            .mapNotNull { entry ->
                val (key, at) = entry.split('|').takeIf { it.size == 2 } ?: return@mapNotNull null
                val time = at.toLongOrNull() ?: return@mapNotNull null
                if (now - time > OWN_KEEP_MILLIS) null else key to time
            }
        val added = lines.filter { it.isNotBlank() }.map { NewTasks.lineKey(it) to now }
        val all = (kept + added).sortedByDescending { it.second }.distinctBy { it.first }.take(OWN_MAX)
        prefs.edit { putStringSet(KEY_OWN, all.map { "${it.first}|${it.second}" }.toSet()) }
    }

    private fun ownLines(context: Context): Set<String> =
        prefs(context).getStringSet(KEY_OWN, emptySet()).orEmpty().map { it.substringBefore('|') }.toSet()

    /**
     * Compares the notes of the vault [folder] with the last look and returns the new tasks by note.
     * A vault seen for the first time, or read with another [scope] (say, with subfolders from now
     * on), has no new tasks yet. The same goes for another "me" or other people in [definitions]:
     * tasks are remembered without their people, so all with a person would seem new.
     */
    @Synchronized
    fun look(
        context: Context,
        folder: Uri,
        scope: VaultScope,
        notes: List<SeenNote>,
        definitions: TagDefinitions,
    ): Map<String, List<SeenTask>> {
        // An empty listing is more likely a folder that is not available than one without notes.
        if (notes.isEmpty()) return emptyMap()
        val prefs = prefs(context)
        val hidden = scope.excluded.sorted() + scope.excludedNotes.sorted().map { "$it.md" }
        val people = definitions.people.flatMap { it.tags }.map { it.lowercase() }.sorted()
        val reads = "$READS:${NewTasks.keyOf("${definitions.me?.primaryTag?.lowercase()} $people")}"
        val scopeId = "$reads|${scope.recursive}|${hidden.joinToString("|")}"
        val lastScope = prefs.getString(KEY_SCOPE_PREFIX + folder, null)
        // Seen by a version that read fewer kinds of tasks, or with other people: what differs is not new.
        val comparable = lastScope?.startsWith("$reads|") == true
        val seen = if (!comparable) emptyMap() else {
            notes.mapNotNull { note -> prefs.getStringSet(KEY_SEEN_PREFIX + note.key, null)?.let { note.key to it.toSet() } }.toMap()
        }
        val unread = prefs.getStringSet(KEY_UNREAD_PREFIX + folder, emptySet()).orEmpty().toSet()
        val look = NewTasks.look(notes, seen, unread, known = lastScope == scopeId, ownLines = ownLines(context))
        prefs.edit {
            look.seen.forEach { (key, tasks) -> if (seen[key] != tasks) putStringSet(KEY_SEEN_PREFIX + key, tasks) }
            if (look.unread != unread) putStringSet(KEY_UNREAD_PREFIX + folder, look.unread)
            if (lastScope != scopeId) putString(KEY_SCOPE_PREFIX + folder, scopeId)
        }
        return look.fresh
    }

    /**
     * What others took since it was told here, by note. Each task is told as taken only once; when
     * all of them were known before, a note is left out.
     */
    @Synchronized
    fun takenByOthers(context: Context, notes: List<SeenNote>, me: String?): Map<String, TakenChange> {
        val prefs = prefs(context)
        val own = ownLines(context)
        val oldest = System.currentTimeMillis() - TOLD_KEEP_MILLIS
        val result = LinkedHashMap<String, TakenChange>()
        notes.forEach { note ->
            val open = note.open ?: return@forEach
            val stored = prefs.getStringSet(KEY_TOLD_PREFIX + note.key, null) ?: return@forEach
            val told = stored.mapNotNull(ToldTask::decode).filter { it.at >= oldest }
            val taken = NewTasks.takenByOthers(told, open, me, own)
            val left = told - taken.mapTo(HashSet()) { it.told }
            if (left.size != stored.size) {
                prefs.edit {
                    if (left.isEmpty()) remove(KEY_TOLD_PREFIX + note.key)
                    else putStringSet(KEY_TOLD_PREFIX + note.key, left.mapTo(HashSet()) { it.encode() })
                }
            }
            if (taken.isEmpty()) return@forEach
            val latest = told.maxOf { it.at }
            val waiting = left.filter { it.at == latest }.mapTo(HashSet()) { it.key }
            result[note.key] = TakenChange(taken, open.filter { it.key in waiting && !it.mine }.distinctBy { it.key })
        }
        return result
    }

    @Synchronized
    private fun rememberTold(context: Context, news: List<NewTaskNews>) {
        val now = System.currentTimeMillis()
        prefs(context).edit {
            news.forEach { list ->
                val before = prefs(context).getStringSet(KEY_TOLD_PREFIX + list.fileKey, emptySet()).orEmpty().mapNotNull(ToldTask::decode)
                val added = list.tasks.map { ToldTask(it.task.key, now, it.task.people) }
                val all = added + before.filter { old -> now - old.at < TOLD_KEEP_MILLIS && added.none { it.key == old.key } }
                putStringSet(KEY_TOLD_PREFIX + list.fileKey, all.mapTo(HashSet()) { it.encode() })
            }
        }
    }

    /** What was seen in a note stays with it when it is renamed ([renames]: old to new URI). */
    @Synchronized
    fun carryOver(context: Context, renames: Map<String, String>) {
        val prefs = prefs(context)
        renames.forEach { (old, new) ->
            val seen = prefs.getStringSet(KEY_SEEN_PREFIX + old, null)?.toSet() ?: return@forEach
            prefs.edit {
                if (!prefs.contains(KEY_SEEN_PREFIX + new)) putStringSet(KEY_SEEN_PREFIX + new, seen)
                remove(KEY_SEEN_PREFIX + old)
            }
        }
    }

    /**
     * Forgets vaults that are no longer selected. Notes that are gone from a selected vault are
     * kept: a storage that is briefly not available must not make all its tasks new.
     */
    @Synchronized
    fun retainFolders(context: Context, folders: Collection<Uri>) {
        val prefs = prefs(context)
        val kept = folders.map { it.toString() }.toSet()
        val stale = prefs.all.keys.filter { key ->
            when {
                key.startsWith(KEY_SEEN_PREFIX) -> folders.none { isNoteOf(it, key.removePrefix(KEY_SEEN_PREFIX)) }
                key.startsWith(KEY_TOLD_PREFIX) -> folders.none { isNoteOf(it, key.removePrefix(KEY_TOLD_PREFIX)) }
                key.startsWith(KEY_SCOPE_PREFIX) -> key.removePrefix(KEY_SCOPE_PREFIX) !in kept
                key.startsWith(KEY_UNREAD_PREFIX) -> key.removePrefix(KEY_UNREAD_PREFIX) !in kept
                else -> false
            }
        }
        if (stale.isNotEmpty()) prefs.edit { stale.forEach { remove(it) } }
    }

    /** One notification per list, or a single one when many lists have new tasks at once. */
    fun announce(context: Context, news: List<NewTaskNews>) {
        val appContext = context.applicationContext
        if (news.isEmpty() || !canPostNotifications(appContext)) return
        createChannelIfNeeded(appContext)
        rememberTold(appContext, news)
        if (news.size > MAX_SINGLE_LISTS) announceTogether(appContext, news) else news.forEach { announceList(appContext, it) }
    }

    /**
     * Others took tasks: the notification of their list says so without a sound while it still
     * shows. One of its own comes only when that was asked for ([TakenNews.aloud]).
     */
    fun showTaken(context: Context, news: List<TakenNews>) {
        val appContext = context.applicationContext
        if (news.isEmpty() || !canPostNotifications(appContext)) return
        createChannelIfNeeded(appContext)
        val shown = runCatching { appContext.getSystemService(NotificationManager::class.java).activeNotifications.toList() }
            .getOrDefault(emptyList())
            .filter { it.notification.extras.getBoolean(EXTRA_IS_NEWS) }
            .mapTo(HashSet()) { it.id }
        news.forEach { change ->
            val list = change.remaining
            val isShown = notificationId(list.fileKey) in shown
            if (!isShown && !change.aloud) return@forEach
            val lines = change.taken.map { (names, task) -> appContext.getString(R.string.notification_taken_line, names, task) }
            if (isShown && list.tasks.isNotEmpty()) {
                announceList(appContext, list, lines, silent = !change.aloud)
                return@forEach
            }
            val single = change.taken.singleOrNull()
            val title = single?.let { appContext.getString(R.string.notification_taken_title, it.first) }
                ?: appContext.getString(R.string.notification_taken_many_title, list.listName)
            post(
                appContext,
                notificationId(list.fileKey),
                builder(appContext, title, single?.let { listOf(it.second) } ?: lines)
                    .setContentIntent(openIntent(appContext, null))
                    .setSilent(!change.aloud),
            )
        }
    }

    /** With [taken], what others took of the tasks told before; those are no longer among [news]. */
    private fun announceList(context: Context, news: NewTaskNews, taken: List<String> = emptyList(), silent: Boolean = false) {
        val texts = news.tasks.map { it.display }
        val title = if (texts.size == 1) {
            context.getString(R.string.notification_new_task_title, news.listName)
        } else {
            context.resources.getQuantityString(R.plurals.notification_new_tasks_title, texts.size, texts.size, news.listName)
        }
        val open = openIntent(context, news)
        post(
            context,
            notificationId(news.fileKey),
            builder(context, title, texts + taken)
                .setContentIntent(open)
                .setSilent(silent)
                .addExtras(Bundle().apply { putBoolean(EXTRA_IS_NEWS, true) })
                .apply { claimAction(context, news)?.let(::addAction) }
                .addAction(0, context.getString(R.string.notification_new_task_open), open)
                .addAction(
                    0,
                    context.getString(R.string.notification_new_task_mute),
                    NewTaskAlertReceiver.intent(context, NewTaskAlertReceiver.ACTION_MUTE, news.fileKey, news.listName),
                ),
        )
    }

    /** "I'll take it", or a choice when the list has several new tasks; null when all of them are mine. */
    private fun claimAction(context: Context, news: NewTaskNews): NotificationCompat.Action? {
        val free = news.tasks.filterNot { it.task.mine }
        if (!news.canClaim || free.isEmpty()) return null
        return if (news.tasks.size == 1) {
            val request = ClaimRequest(news.fileKey, news.listName, free.first().task.text, free.first().display)
            NotificationCompat.Action(0, context.getString(R.string.claim_take), TaskClaimReceiver.claimIntent(context, request, ClaimMode.ASK))
        } else {
            NotificationCompat.Action(0, context.getString(R.string.claim_choose), ClaimActivity.pendingIntent(context, news.fileKey, free))
        }
    }

    /** What became of "I'll take it", in place of the list's notification; [actions] are at most three. */
    fun showClaim(context: Context, fileKey: String, title: String, text: String, actions: List<Pair<Int, PendingIntent>>, stays: Boolean) {
        val appContext = context.applicationContext
        if (!canPostNotifications(appContext)) return
        createChannelIfNeeded(appContext)
        val builder = builder(appContext, title, listOf(text))
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(openIntent(appContext, null))
            .setSilent(true)
        if (!stays) builder.setTimeoutAfter(MUTED_TIMEOUT_MILLIS)
        actions.forEach { (label, intent) -> builder.addAction(0, appContext.getString(label), intent) }
        post(appContext, notificationId(fileKey), builder)
    }

    private fun announceTogether(context: Context, news: List<NewTaskNews>) {
        val count = news.sumOf { it.tasks.size }
        val lines = news.map { "${it.listName}: ${it.tasks.joinToString(", ") { task -> task.display }}" }
        post(
            context,
            SUMMARY_NOTIFICATION_ID,
            builder(context, context.getString(R.string.notification_new_tasks_many, count, news.size), lines)
                .setContentIntent(openIntent(context, null)),
        )
    }

    /** After a list was muted from its notification: says what still comes, with a way back. */
    fun showMuted(context: Context, fileKey: String, listName: String, level: AlertLevel, previous: AlertLevel) {
        val appContext = context.applicationContext
        if (!canPostNotifications(appContext)) return
        createChannelIfNeeded(appContext)
        val text = appContext.getString(
            if (level == AlertLevel.NONE) R.string.notification_muted_all_text else R.string.notification_muted_new_text,
        )
        fun action(name: String) = NewTaskAlertReceiver.intent(appContext, name, fileKey, listName, previous)
        val builder = NotificationCompat.Builder(appContext, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(appContext.getString(R.string.notification_muted_title, listName))
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(openIntent(appContext, null))
            .setAutoCancel(true)
            .setSilent(true)
            .setTimeoutAfter(MUTED_TIMEOUT_MILLIS)
            .addAction(0, appContext.getString(R.string.notification_muted_undo), action(NewTaskAlertReceiver.ACTION_UNDO))
        if (level != AlertLevel.NONE) {
            builder.addAction(0, appContext.getString(R.string.notification_muted_all), action(NewTaskAlertReceiver.ACTION_MUTE_ALL))
        }
        post(appContext, notificationId(fileKey), builder)
    }

    fun cancel(context: Context, fileKey: String) {
        NotificationManagerCompat.from(context.applicationContext).cancel(notificationId(fileKey))
    }

    private fun notificationId(fileKey: String): Int = NOTIFICATION_ID_BASE + (fileKey.hashCode() and 0x0FFFFFFF)

    private fun builder(context: Context, title: String, lines: List<String>): NotificationCompat.Builder {
        val style = NotificationCompat.InboxStyle().also { inbox -> lines.take(6).forEach { inbox.addLine(it) } }
        return NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(lines.joinToString(", "))
            .setStyle(style)
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
    }

    /** Opens the first new task of [news] for editing; without one, the app. */
    private fun openIntent(context: Context, news: NewTaskNews?): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            if (news != null) {
                // The data URI keeps the intents of several lists apart; extras alone would not.
                data = NewTaskAlertReceiver.listUri("open", news.fileKey)
                putExtra(MainActivity.EXTRA_EDIT_TASK_CATEGORY, news.fileKey)
                putExtra(MainActivity.EXTRA_EDIT_TASK_TEXT, news.tasks.first().task.text)
            }
        }
        return PendingIntent.getActivity(context, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    @SuppressLint("MissingPermission")
    private fun post(context: Context, id: Int, builder: NotificationCompat.Builder) {
        try {
            NotificationManagerCompat.from(context).notify(id, builder.build())
        } catch (e: SecurityException) {
            Log.w(TAG, "Not allowed to show new tasks", e)
        }
    }

    private fun createChannelIfNeeded(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java)
        if (manager.getNotificationChannel(CHANNEL_ID) != null) return
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.notification_new_task_channel_name),
                NotificationManager.IMPORTANCE_HIGH,
            ).apply { description = context.getString(R.string.notification_new_task_channel_description) },
        )
    }

    private fun canPostNotifications(context: Context): Boolean {
        if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) return false
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
        return ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
    }
}
