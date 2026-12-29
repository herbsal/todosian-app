package com.isotjs.todosian.notifications

import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.isotjs.todosian.MainActivity
import com.isotjs.todosian.R
import com.isotjs.todosian.TodosianApplication
import com.isotjs.todosian.data.model.Category
import com.isotjs.todosian.data.model.Todo
import com.isotjs.todosian.data.settings.AppSettings
import com.isotjs.todosian.utils.WeekReview
import kotlinx.coroutines.flow.first
import java.time.LocalDate

/** Once a week: what was finished, left over and comes next, in three numbers. */
object WeekReviewNotifier {
    private const val TAG = "WeekReviewNotifier"
    private const val CHANNEL_ID = "week_review"
    private const val NOTIFICATION_ID = 5005

    /** The review of the tasks of [categories] that count as [mine]. */
    fun reviewOf(categories: List<Category>, mine: MyTasks, today: LocalDate = LocalDate.now()): WeekReview<Pair<Category, Todo>> =
        WeekReview.of(
            items = categories.flatMap { category -> category.todos.filter { mine.has(category, it) }.map { category to it } },
            today = today,
            todoOf = { it.second },
            parentOf = { (category, todo) -> category.tree.parentOf(todo) },
        )

    suspend fun show(context: Context) {
        val app = context.applicationContext as? TodosianApplication ?: return
        val settings = app.appSettingsRepository.settings.first()
        if (!settings.weekReviewEnabled || !settings.enableTasksPluginSupport || !ReminderHealth.notificationsAllowed(context)) return
        post(context, counts(context, app, settings) ?: return)
    }

    /** The three numbers; null when all are zero. */
    suspend fun counts(context: Context, app: TodosianApplication, settings: AppSettings): String? {
        val categories = app.fileRepository.getCategories(settings.toTaskMarkers()).getOrNull() ?: return null
        val review = reviewOf(categories, MyTasks.load(context, app.preferencesManager, categories))
        if (review.isEmpty) return null
        return context.getString(R.string.week_review_counts, review.done.size, review.leftOver.size, review.aheadCount)
    }

    fun cancel(context: Context) = NotificationManagerCompat.from(context).cancel(NOTIFICATION_ID)

    @SuppressLint("MissingPermission")
    private fun post(context: Context, text: String) {
        createChannelIfNeeded(context)
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(context.getString(R.string.week_review_title))
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(openIntent(context))
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .build()
        try {
            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
        } catch (e: SecurityException) {
            Log.w(TAG, "Not allowed to show the weekly review", e)
        }
    }

    /** Opens the page of the review. */
    fun openIntent(context: Context): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            data = Uri.parse("todosian-week://open")
            putExtra(MainActivity.EXTRA_WEEK_REVIEW, true)
        }
        return PendingIntent.getActivity(context, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    private fun createChannelIfNeeded(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java)
        if (manager.getNotificationChannel(CHANNEL_ID) != null) return
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, context.getString(R.string.week_review_title), NotificationManager.IMPORTANCE_DEFAULT)
                .apply { description = context.getString(R.string.settings_week_review_info) },
        )
    }
}
