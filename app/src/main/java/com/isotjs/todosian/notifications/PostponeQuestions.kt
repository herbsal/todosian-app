package com.isotjs.todosian.notifications

import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.edit
import com.isotjs.todosian.R
import com.isotjs.todosian.data.settings.AppSettings
import com.isotjs.todosian.ui.postpone.PostponeActivity
import com.isotjs.todosian.utils.LinkedTask
import com.isotjs.todosian.utils.PostponeCount
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import java.time.LocalDate

/**
 * "What is holding you up?": asks about a task that was put off several times. Counts as part of
 * every reminder sync, so moves made in Obsidian count too; the numbers stay on this device.
 */
object PostponeQuestions {
    private const val TAG = "PostponeQuestions"
    private const val PREFS = "postpone_state"
    private const val KEY_ENTRIES = "entries"
    private const val CHANNEL_ID = "postpone_question"
    private const val NOTIFICATION_ID = 5006

    /** A task put off [count] times; one of a [quiet] list is only asked about inside the app. */
    data class Question(val task: TaskRef, val count: Int, val quiet: Boolean)

    private val _requests = MutableSharedFlow<Question>(extraBufferCapacity = 1)

    /** Questions to show right away; collected while the app is in front. */
    val requests: SharedFlow<Question> = _requests.asSharedFlow()

    private fun prefs(context: Context) = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** Counts what was put off since the last look; returns the tasks to ask about with their count. */
    @Synchronized
    internal fun look(context: Context, tasks: List<LinkedTask>, settings: AppSettings, renames: Map<String, String>): List<Pair<LinkedTask, Int>> {
        val prefs = prefs(context)
        val stored = prefs.getString(KEY_ENTRIES, null)
        if (!settings.postponeQuestionEnabled) {
            if (stored != null) prefs.edit { remove(KEY_ENTRIES) }
            return emptyList()
        }
        val before = PostponeCount.decode(stored.orEmpty()).map { entry -> renames[entry.note]?.let { entry.copy(note = it) } ?: entry }
        val look = PostponeCount.look(tasks, before, LocalDate.now())
        val encoded = PostponeCount.encode(look.entries)
        if (encoded != stored) prefs.edit { putString(KEY_ENTRIES, encoded) }
        return look.postponed.filter { it.second >= settings.postponeThreshold }
    }

    /** The question about [task] was answered: its count starts again. */
    @Synchronized
    fun answered(context: Context, task: TaskRef) {
        NotificationManagerCompat.from(context).cancel(NOTIFICATION_ID)
        val prefs = prefs(context)
        val entries = PostponeCount.decode(prefs.getString(KEY_ENTRIES, null).orEmpty())
        prefs.edit { putString(KEY_ENTRIES, PostponeCount.encode(PostponeCount.reset(entries, task.note, task.text, LocalDate.now()))) }
    }

    /**
     * Asks about the task put off most often. The others, when several were moved at once, are
     * asked about the next time they are put off.
     */
    suspend fun ask(context: Context, questions: List<Question>) {
        if (_requests.subscriptionCount.value > 0) {
            questions.maxByOrNull { it.count }?.let { _requests.emit(it) }
            return
        }
        val question = questions.filterNot { it.quiet }.maxByOrNull { it.count } ?: return
        if (ReminderHealth.notificationsAllowed(context)) notify(context, question)
    }

    @SuppressLint("MissingPermission")
    private fun notify(context: Context, question: Question) {
        createChannelIfNeeded(context)
        val open = PendingIntent.getActivity(
            context,
            0,
            PostponeActivity.intent(context, question),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val body = context.resources.getQuantityString(R.plurals.postpone_count, question.count, question.count)
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(context.getString(R.string.postpone_title))
            .setContentText("${question.task.display} · $body")
            .setStyle(NotificationCompat.BigTextStyle().bigText("${question.task.display}\n$body"))
            .setContentIntent(open)
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .build()
        try {
            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
        } catch (e: SecurityException) {
            Log.w(TAG, "Not allowed to ask about a task put off", e)
        }
    }

    private fun createChannelIfNeeded(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java)
        if (manager.getNotificationChannel(CHANNEL_ID) != null) return
        // Quiet: it follows something the user just did.
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, context.getString(R.string.postpone_title), NotificationManager.IMPORTANCE_LOW)
                .apply { description = context.getString(R.string.postpone_channel_description) },
        )
    }
}
