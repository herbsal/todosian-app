package com.isotjs.todosian.notifications

import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.net.toUri
import com.isotjs.todosian.MainActivity
import com.isotjs.todosian.R
import com.isotjs.todosian.TodosianApplication
import com.isotjs.todosian.data.undo.UndoKind
import com.isotjs.todosian.data.undo.recordUndo
import com.isotjs.todosian.utils.TaskCompletion
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/** A short timer to get started with a task; one at a time, shown as a notification. */
object FocusTimer {
    const val DEFAULT_MINUTES = 10
    val MINUTES = 5..30

    internal const val ACTION_END = "com.isotjs.todosian.action.FOCUS_END"
    internal const val ACTION_MORE = "com.isotjs.todosian.action.FOCUS_MORE"
    internal const val ACTION_STOP = "com.isotjs.todosian.action.FOCUS_STOP"
    internal const val ACTION_DONE = "com.isotjs.todosian.action.FOCUS_DONE"

    private const val TAG = "FocusTimer"
    private const val EXTRA_MINUTES = "minutes"
    private const val CHANNEL_ID = "focus_timer"
    private const val NOTIFICATION_ID = 5007
    private const val MINUTE_MILLIS = 60_000L

    /** Starts the timer, or starts it over for another [task]. */
    fun start(context: Context, task: TaskRef, minutes: Int) {
        val end = System.currentTimeMillis() + minutes * MINUTE_MILLIS
        TaskReminderScheduler.wakeAt(
            context.getSystemService(AlarmManager::class.java),
            end,
            broadcast(context, ACTION_END, task, minutes),
        )
        post(
            context,
            builder(context, task)
                .setContentText(context.getString(R.string.focus_running))
                .setWhen(end)
                .setShowWhen(true)
                .setUsesChronometer(true)
                .setChronometerCountDown(true)
                .setOngoing(true)
                // Only the end makes a sound.
                .setSilent(true)
                .addAction(0, context.getString(R.string.notification_task_reminder_done), broadcast(context, ACTION_DONE, task, minutes))
                .addAction(0, context.getString(R.string.focus_enough), broadcast(context, ACTION_STOP, task, minutes)),
        )
    }

    internal suspend fun handle(context: Context, intent: Intent) {
        val task = TaskRef.from(intent) ?: return
        val minutes = intent.getIntExtra(EXTRA_MINUTES, DEFAULT_MINUTES)
        when (intent.action) {
            ACTION_END -> showEnd(context, task, minutes)
            ACTION_MORE -> start(context, task, minutes)
            ACTION_STOP -> stop(context, task, minutes)
            ACTION_DONE -> {
                stop(context, task, minutes)
                complete(context, task)
            }
        }
    }

    private fun stop(context: Context, task: TaskRef, minutes: Int) {
        context.getSystemService(AlarmManager::class.java).cancel(broadcast(context, ACTION_END, task, minutes))
        NotificationManagerCompat.from(context).cancel(NOTIFICATION_ID)
    }

    private fun showEnd(context: Context, task: TaskRef, minutes: Int) {
        // Without a cancel the end would only replace the running timer, without a sound.
        NotificationManagerCompat.from(context).cancel(NOTIFICATION_ID)
        val more = context.resources.getQuantityString(R.plurals.focus_more, minutes, minutes)
        post(
            context,
            builder(context, task)
                .setContentText(context.resources.getQuantityString(R.plurals.focus_over, minutes, minutes))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setAutoCancel(true)
                .addAction(0, context.getString(R.string.notification_task_reminder_done), broadcast(context, ACTION_DONE, task, minutes))
                .addAction(0, more, broadcast(context, ACTION_MORE, task, minutes))
                .addAction(0, context.getString(R.string.focus_enough), broadcast(context, ACTION_STOP, task, minutes)),
        )
    }

    private suspend fun complete(context: Context, task: TaskRef) {
        val app = context.applicationContext as? TodosianApplication ?: return
        val settings = app.appSettingsRepository.current
        val markers = settings.toTaskMarkers()
        recordUndo(UndoKind.CHECK, task.text) {
            app.fileRepository.updateLines(task.note.toUri()) { lines ->
                val index = task.locate(lines, markers) ?: return@updateLines null
                TaskCompletion.toggle(lines, index, settings.enableTasksPluginSupport, markers = markers)
            }
        }
        TaskReminderScheduler.sync(context)
    }

    private fun builder(context: Context, task: TaskRef): NotificationCompat.Builder {
        val open = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            data = "todosian-focus://open".toUri()
            putExtra(MainActivity.EXTRA_EDIT_TASK_CATEGORY, task.note)
            putExtra(MainActivity.EXTRA_EDIT_TASK_TEXT, task.text)
            putExtra(MainActivity.EXTRA_EDIT_TASK_LINE, task.line)
        }
        return NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(task.display)
            .setContentIntent(
                PendingIntent.getActivity(context, 0, open, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE),
            )
            .setCategory(NotificationCompat.CATEGORY_ALARM)
    }

    private fun broadcast(context: Context, action: String, task: TaskRef, minutes: Int): PendingIntent {
        val intent = task.writeTo(Intent(context, FocusTimerReceiver::class.java).setAction(action)).putExtra(EXTRA_MINUTES, minutes)
        return PendingIntent.getBroadcast(context, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    @SuppressLint("MissingPermission")
    private fun post(context: Context, builder: NotificationCompat.Builder) {
        val manager = context.getSystemService(NotificationManager::class.java)
        if (manager.getNotificationChannel(CHANNEL_ID) == null) {
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, context.getString(R.string.settings_focus_timer), NotificationManager.IMPORTANCE_HIGH)
                    .apply { description = context.getString(R.string.focus_channel_description) },
            )
        }
        try {
            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, builder.build())
        } catch (e: SecurityException) {
            Log.w(TAG, "Not allowed to show the timer", e)
        }
    }
}

/** The end of a [FocusTimer] and the buttons of its notification. */
class FocusTimerReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val appContext = context.applicationContext
        val pendingResult = goAsync()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        scope.launch {
            try {
                FocusTimer.handle(appContext, intent)
            } catch (e: Exception) {
                Log.w("FocusTimerReceiver", "Handling ${intent.action} failed", e)
            } finally {
                pendingResult.finish()
                scope.cancel()
            }
        }
    }
}
