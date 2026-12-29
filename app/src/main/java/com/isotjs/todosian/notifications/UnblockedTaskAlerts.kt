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
import com.isotjs.todosian.data.settings.UnblockedAlerts
import com.isotjs.todosian.utils.Dependencies
import com.isotjs.todosian.utils.LinkedTask
import com.isotjs.todosian.utils.UnblockedTasks

/** "Now possible": the task a waiting one waited for is done. Runs as part of every reminder sync. */
object UnblockedTaskAlerts {
    private const val TAG = "UnblockedTaskAlerts"
    private const val PREFS = "unblocked_task_state"
    private const val KEY_WAITING = "waiting"
    private const val KEY_OWN = "own_closed"
    private const val OWN_KEEP_MILLIS = 60L * 60 * 1000
    private const val CHANNEL_ID = "unblocked_tasks"
    private const val NOTIFICATION_ID_BASE = 0x30000000

    private fun prefs(context: Context) = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** Remembers the ids of tasks this device just finished or deleted. */
    @Synchronized
    fun recordClosed(context: Context, ids: Set<String>) {
        if (ids.isEmpty()) return
        val now = System.currentTimeMillis()
        val kept = ownEntries(context).filterKeys { it !in ids }.filterValues { now - it <= OWN_KEEP_MILLIS }
        prefs(context).edit { putStringSet(KEY_OWN, (kept + ids.associateWith { now }).map { (id, at) -> "$id|$at" }.toSet()) }
    }

    private fun ownEntries(context: Context): Map<String, Long> =
        prefs(context).getStringSet(KEY_OWN, emptySet()).orEmpty().mapNotNull { entry ->
            entry.substringAfterLast('|').toLongOrNull()?.let { entry.substringBeforeLast('|') to it }
        }.toMap()

    /**
     * The tasks that can be done since the last look. Those set free by this device itself are only
     * among them with [UnblockedAlerts.ALWAYS].
     */
    @Synchronized
    internal fun look(context: Context, tasks: List<LinkedTask>, links: Dependencies, mode: UnblockedAlerts): List<LinkedTask> {
        val prefs = prefs(context)
        val before = prefs.getStringSet(KEY_WAITING, null)?.toSet()
        val look = UnblockedTasks.look(tasks, links, before)
        if (look.waiting != before) prefs.edit { putStringSet(KEY_WAITING, look.waiting) }
        if (mode == UnblockedAlerts.ALWAYS) return look.freed
        val now = System.currentTimeMillis()
        val own = ownEntries(context).filterValues { now - it <= OWN_KEEP_MILLIS }.keys
        return look.freed.filter { task -> task.todo.dependsOn.none { it in own } }
    }

    /** One notification for each of [tasks]; the texts are as the notification shows them. */
    fun announce(context: Context, tasks: List<Pair<LinkedTask, String>>) {
        val appContext = context.applicationContext
        if (tasks.isEmpty() || !canPostNotifications(appContext)) return
        createChannelIfNeeded(appContext)
        tasks.forEach { (task, text) ->
            val key = UnblockedTasks.keyOf(task)
            val open = PendingIntent.getActivity(
                appContext,
                0,
                Intent(appContext, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                    // The data URI keeps the intents of several tasks apart; extras alone would not.
                    data = Uri.parse("todosian-unblocked://task/" + Uri.encode(key))
                    putExtra(MainActivity.EXTRA_EDIT_TASK_CATEGORY, task.note)
                    putExtra(MainActivity.EXTRA_EDIT_TASK_TEXT, task.todo.text)
                    putExtra(MainActivity.EXTRA_EDIT_TASK_LINE, task.todo.lineIndex)
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            post(
                appContext,
                NOTIFICATION_ID_BASE + (key.hashCode() and 0x0FFFFFFF),
                NotificationCompat.Builder(appContext, CHANNEL_ID)
                    .setSmallIcon(R.drawable.ic_notification)
                    .setContentTitle(appContext.getString(R.string.link_channel_name))
                    .setContentText(text)
                    .setStyle(NotificationCompat.BigTextStyle().bigText(text))
                    .setContentIntent(open)
                    .setAutoCancel(true)
                    .setCategory(NotificationCompat.CATEGORY_REMINDER)
                    .setPriority(NotificationCompat.PRIORITY_DEFAULT),
            )
        }
    }

    @SuppressLint("MissingPermission")
    private fun post(context: Context, id: Int, builder: NotificationCompat.Builder) {
        try {
            NotificationManagerCompat.from(context).notify(id, builder.build())
        } catch (e: SecurityException) {
            Log.w(TAG, "Not allowed to show a task that is possible now", e)
        }
    }

    private fun createChannelIfNeeded(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java)
        if (manager.getNotificationChannel(CHANNEL_ID) != null) return
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, context.getString(R.string.link_channel_name), NotificationManager.IMPORTANCE_DEFAULT)
                .apply { description = context.getString(R.string.link_channel_description) },
        )
    }

    private fun canPostNotifications(context: Context): Boolean {
        if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) return false
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
        return ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
    }
}
