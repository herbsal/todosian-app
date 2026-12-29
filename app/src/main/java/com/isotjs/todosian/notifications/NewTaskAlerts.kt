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
import com.isotjs.todosian.utils.NewTasks
import com.isotjs.todosian.utils.SeenNote
import com.isotjs.todosian.utils.SeenTask

/** New tasks of one list: each task's text in the note and as shown, with tags as symbols. */
data class NewTaskNews(val fileKey: String, val listName: String, val tasks: List<Pair<String, String>>)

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
    private const val READS = "r2"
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
     * on), has no new tasks yet.
     */
    @Synchronized
    fun look(context: Context, folder: Uri, scope: VaultScope, notes: List<SeenNote>): Map<String, List<SeenTask>> {
        // An empty listing is more likely a folder that is not available than one without notes.
        if (notes.isEmpty()) return emptyMap()
        val prefs = prefs(context)
        val hidden = scope.excluded.sorted() + scope.excludedNotes.sorted().map { "$it.md" }
        val scopeId = "$READS|${scope.recursive}|${hidden.joinToString("|")}"
        val lastScope = prefs.getString(KEY_SCOPE_PREFIX + folder, null)
        // Seen by a version that read fewer kinds of tasks: what it missed is not new.
        val comparable = lastScope?.startsWith("$READS|") == true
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
        if (news.size > MAX_SINGLE_LISTS) announceTogether(appContext, news) else news.forEach { announceList(appContext, it) }
    }

    private fun announceList(context: Context, news: NewTaskNews) {
        val texts = news.tasks.map { it.second }
        val title = if (texts.size == 1) {
            context.getString(R.string.notification_new_task_title, news.listName)
        } else {
            context.resources.getQuantityString(R.plurals.notification_new_tasks_title, texts.size, texts.size, news.listName)
        }
        val open = openIntent(context, news)
        post(
            context,
            notificationId(news.fileKey),
            builder(context, title, texts)
                .setContentIntent(open)
                .addAction(0, context.getString(R.string.notification_new_task_open), open)
                .addAction(
                    0,
                    context.getString(R.string.notification_new_task_mute),
                    NewTaskAlertReceiver.intent(context, NewTaskAlertReceiver.ACTION_MUTE, news.fileKey, news.listName),
                ),
        )
    }

    private fun announceTogether(context: Context, news: List<NewTaskNews>) {
        val count = news.sumOf { it.tasks.size }
        val lines = news.map { "${it.listName}: ${it.tasks.joinToString(", ") { task -> task.second }}" }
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
                putExtra(MainActivity.EXTRA_EDIT_TASK_TEXT, news.tasks.first().first)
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
