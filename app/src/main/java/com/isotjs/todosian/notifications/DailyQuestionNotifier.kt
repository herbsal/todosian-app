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
import androidx.core.content.edit
import com.isotjs.todosian.MainActivity
import com.isotjs.todosian.R
import com.isotjs.todosian.TodosianApplication
import com.isotjs.todosian.data.VaultSettings
import com.isotjs.todosian.data.settings.AppSettings
import com.isotjs.todosian.data.undo.UndoKind
import com.isotjs.todosian.data.undo.recordUndo
import com.isotjs.todosian.ui.home.DecisionItem
import com.isotjs.todosian.ui.home.decisionItems
import com.isotjs.todosian.utils.CalendarAgenda
import com.isotjs.todosian.utils.DailyQuestion
import com.isotjs.todosian.utils.DecisionReason
import com.isotjs.todosian.utils.DecisionTasks
import com.isotjs.todosian.utils.ListRuleKind
import com.isotjs.todosian.utils.QuestionAnswer
import com.isotjs.todosian.utils.TagDisplay
import com.isotjs.todosian.utils.TagDisplaySettings
import com.isotjs.todosian.utils.TodoDates
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.temporal.ChronoUnit

/**
 * The question of the day: asks about tasks from the "Needs a decision" tab, one at a time. The
 * answer is written into the note right from the notification, then the next question follows.
 * As the evening message it also has the daily overview and, once a week, the weekly review.
 */
object DailyQuestionNotifier {
    const val ACTION_ANSWER = "com.isotjs.todosian.action.DAILY_QUESTION_ANSWER"

    private const val TAG = "DailyQuestionNotifier"
    private const val CHANNEL_ID = "daily_question"
    private const val EVENING_CHANNEL_ID = "evening_message"
    private const val NOTIFICATION_ID = 5002
    private const val EXTRA_KEY = "key"
    private const val EXTRA_ANSWER = "answer"

    private const val PREFS = "daily_question_state"
    private const val KEY_ASKED = "asked"
    private const val KEY_CURRENT = "current"
    private const val KEY_NUMBER = "number"
    private const val KEY_TOTAL = "total"
    /** The other lines of the evening message, and whether the weekly review is one of them. */
    private const val KEY_SUMMARY = "summary"
    private const val KEY_HAS_REVIEW = "has_review"

    // One answer after the other: a second tap on the same question finds it answered.
    private val mutex = Mutex()

    private class Look(val settings: AppSettings, val items: List<DecisionItem>, val mine: MyTasks)

    /** Asks the first question of today. */
    suspend fun start(context: Context) = mutex.withLock {
        // Without a cancel the new question would replace yesterday's silently.
        cancel(context)
        val app = context.applicationContext as? TodosianApplication ?: return@withLock
        val settings = app.appSettingsRepository.settings.first()
        if (!settings.dailyQuestionEnabled || !settings.enableTasksPluginSupport || !ReminderHealth.notificationsAllowed(context)) return@withLock
        val look = look(context, app, settings) ?: return@withLock
        val open = openQuestions(context, look)
        ask(context, settings, look, open.firstOrNull(), number = 1, total = minOf(settings.dailyQuestionCount, open.size))
    }

    /** Shows the evening message: the first question of today with the other news below it. */
    suspend fun startEvening(context: Context) = mutex.withLock {
        cancel(context)
        val app = context.applicationContext as? TodosianApplication ?: return@withLock
        val settings = app.appSettingsRepository.settings.first()
        if (!settings.eveningMessage || !settings.enableTasksPluginSupport || !ReminderHealth.notificationsAllowed(context)) return@withLock
        val overview = if (settings.dailyOverviewEnabled) DueReminderNotifier.summary(context, settings) else null
        val reviewToday = settings.weekReviewEnabled && LocalDate.now().dayOfWeek == settings.weekReviewDay
        val review = if (reviewToday) WeekReviewNotifier.counts(context, app, settings) else null
        prefs(context).edit {
            putString(KEY_SUMMARY, listOfNotNull(overview, review?.let { "${context.getString(R.string.week_review_title)}: $it" }).joinToString("\n"))
            putBoolean(KEY_HAS_REVIEW, review != null)
        }
        val look = if (settings.dailyQuestionEnabled) look(context, app, settings) else null
        val open = look?.let { openQuestions(context, it) }.orEmpty()
        ask(context, settings, look, open.firstOrNull(), number = 1, total = minOf(settings.dailyQuestionCount, open.size))
    }

    /** Writes the answer of a button and asks the next question. */
    suspend fun answer(context: Context, intent: Intent) = mutex.withLock {
        val prefs = prefs(context)
        val key = intent.getStringExtra(EXTRA_KEY) ?: return@withLock
        val answer = QuestionAnswer.entries.firstOrNull { it.name == intent.getStringExtra(EXTRA_ANSWER) } ?: return@withLock
        if (prefs.getString(KEY_CURRENT, null) != key) return@withLock
        val app = context.applicationContext as? TodosianApplication ?: return@withLock
        val settings = app.appSettingsRepository.settings.first()
        val before = look(context, app, settings) ?: return@withLock
        // Decided on elsewhere in the meantime: nothing to write, the next question follows.
        before.items.firstOrNull { keyOf(it) == key }?.let { item ->
            val now = LocalDateTime.now()
            val decision = DailyQuestion.decisionFor(answer, now.toLocalDate(), settings.somedayMonths)
            val kind = if (answer == QuestionAnswer.SKIP) UndoKind.SKIP else UndoKind.EDIT
            val written = recordUndo(kind, item.todo.text) {
                app.fileRepository.updateLines(item.category.uri) { lines ->
                    DecisionTasks.apply(lines, item.todo, decision, now, settings.enableTasksPluginSupport, settings.toTaskMarkers())
                }
            }
            if (written.isFailure) {
                // The question stays, so the task can be decided on again.
                Log.w(TAG, "Writing the answer failed", written.exceptionOrNull())
                return@withLock
            }
        }
        val number = prefs.getInt(KEY_NUMBER, 1)
        val total = prefs.getInt(KEY_TOTAL, 1)
        val after = if (number < total) look(context, app, settings) else null
        ask(context, settings, after, after?.let { openQuestions(context, it).firstOrNull() }, number + 1, total)
        TaskReminderScheduler.sync(context)
    }

    fun cancel(context: Context) {
        prefs(context).edit {
            remove(KEY_CURRENT)
            remove(KEY_SUMMARY)
            remove(KEY_HAS_REVIEW)
        }
        NotificationManagerCompat.from(context).cancel(NOTIFICATION_ID)
    }

    /** The tasks to decide on, as in the app, but only those of the people this device reminds about. */
    private suspend fun look(context: Context, app: TodosianApplication, settings: AppSettings): Look? {
        val categories = app.fileRepository.getCategories(settings.toTaskMarkers()).getOrNull() ?: return null
        val vaultSettings = VaultSettings.get(context)
        val mine = MyTasks.load(context, app.preferencesManager, categories)
        val items = decisionItems(categories, settings, rulesOf = { vaultSettings.listRules(ListRuleKind.DECISIONS, it) })
        return Look(settings, items.filter { mine.has(it.category, it.todo) }, mine)
    }

    private fun openQuestions(context: Context, look: Look): List<DecisionItem> =
        DailyQuestion.open(look.items, ::keyOf, readAsked(context), LocalDate.now())

    private fun keyOf(item: DecisionItem): String = DailyQuestion.keyOf(item.category.uri.toString(), item.todo.text)

    private fun ask(context: Context, settings: AppSettings, look: Look?, item: DecisionItem?, number: Int, total: Int) {
        if (look == null || item == null || number > total) {
            showSummary(context, settings)
            return
        }
        val today = LocalDate.now()
        val key = keyOf(item)
        val asked = DailyQuestion.stillResting(readAsked(context), today) + (key to today)
        prefs(context).edit {
            putStringSet(KEY_ASKED, asked.map { (task, day) -> "$task|$day" }.toSet())
            putString(KEY_CURRENT, key)
            putInt(KEY_NUMBER, number)
            putInt(KEY_TOTAL, total)
        }

        val title = TagDisplay.plainText(item.todo.text, look.mine.definitionsOf(item.category), TagDisplaySettings.decode(look.settings.tagDisplay))
        val body = "${age(context, item, today)} · ${item.category.pathInVault.substringAfterLast('/')}"
        val summary = prefs(context).getString(KEY_SUMMARY, null).orEmpty()
        val builder = NotificationCompat.Builder(context, channel(context, settings))
            .setSmallIcon(R.drawable.ic_notification)
            .setSubText(context.getString(R.string.question_progress, number, total))
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().setBigContentTitle(title).bigText(if (summary.isEmpty()) body else "$body\n\n$summary"))
            .setContentIntent(openIntent(context, look.settings, item))
            // Only the first question makes a sound.
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
        DailyQuestion.answersFor(item.todo, today, LocalTime.now()).forEach { answer ->
            builder.addAction(0, context.getString(labelOf(answer)), answerIntent(context, key, answer))
        }
        post(context, builder)
    }

    /** What is left of the evening message without a question; otherwise the notification goes. */
    private fun showSummary(context: Context, settings: AppSettings) {
        val summary = prefs(context).getString(KEY_SUMMARY, null).orEmpty()
        if (summary.isEmpty()) {
            cancel(context)
            return
        }
        prefs(context).edit { remove(KEY_CURRENT) }
        val open = if (prefs(context).getBoolean(KEY_HAS_REVIEW, false)) WeekReviewNotifier.openIntent(context) else {
            PendingIntent.getActivity(
                context,
                0,
                Intent(context, MainActivity::class.java).setFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        }
        val builder = NotificationCompat.Builder(context, channel(context, settings))
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(context.getString(R.string.evening_message_title))
            .setContentText(summary.lineSequence().last())
            .setStyle(NotificationCompat.BigTextStyle().bigText(summary))
            .setContentIntent(open)
            .setOnlyAlertOnce(true)
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
        post(context, builder)
    }

    private fun age(context: Context, item: DecisionItem, today: LocalDate): String {
        fun daysSince(day: LocalDate) = ChronoUnit.DAYS.between(day, today).toInt()
        val resources = context.resources
        return when (item.reason) {
            DecisionReason.OVERDUE -> {
                val days = CalendarAgenda.dateOf(item.todo)?.let(::daysSince) ?: 0
                resources.getQuantityString(R.plurals.decision_overdue, days, days)
            }
            DecisionReason.SOMEDAY_BACK -> context.getString(R.string.decision_someday_back)
            DecisionReason.UNDATED -> TodoDates.parseDate(item.todo.createdDate)?.let(::daysSince)
                ?.let { resources.getQuantityString(R.plurals.decision_undated_since, it, it) }
                ?: context.getString(R.string.decision_undated)
        }
    }

    private fun labelOf(answer: QuestionAnswer): Int = when (answer) {
        QuestionAnswer.TODAY -> R.string.date_today
        QuestionAnswer.TOMORROW -> R.string.date_tomorrow
        QuestionAnswer.THIS_WEEK -> R.string.decision_this_week
        QuestionAnswer.NEXT_WEEK -> R.string.select_next_week
        QuestionAnswer.SOMEDAY -> R.string.decision_someday
        QuestionAnswer.SKIP -> R.string.decision_skip
    }

    /** A tap opens the task in the tab with all choices, or for editing when that tab is off. */
    private fun openIntent(context: Context, settings: AppSettings, item: DecisionItem): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            data = Uri.parse("todosian-question://open")
            putExtra(MainActivity.EXTRA_EDIT_TASK_CATEGORY, item.category.uri.toString())
            putExtra(MainActivity.EXTRA_EDIT_TASK_TEXT, item.todo.text)
            putExtra(MainActivity.EXTRA_EDIT_TASK_LINE, item.todo.lineIndex)
            putExtra(MainActivity.EXTRA_DECIDE, settings.showDecisions)
        }
        return PendingIntent.getActivity(context, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    private fun answerIntent(context: Context, key: String, answer: QuestionAnswer): PendingIntent {
        val intent = Intent(context, DailyAlarmReceiver::class.java).apply {
            action = ACTION_ANSWER
            // The data URI keeps the intents of the buttons apart; extras alone would not.
            data = Uri.parse("todosian-question://answer/$key/${answer.name}")
            putExtra(EXTRA_KEY, key)
            putExtra(EXTRA_ANSWER, answer.name)
        }
        return PendingIntent.getBroadcast(context, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    private fun readAsked(context: Context): Map<String, LocalDate> =
        prefs(context).getStringSet(KEY_ASKED, emptySet()).orEmpty().mapNotNull { entry ->
            TodoDates.parseDate(entry.substringAfterLast('|'))?.let { entry.substringBeforeLast('|') to it }
        }.toMap()

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    @SuppressLint("MissingPermission")
    private fun post(context: Context, builder: NotificationCompat.Builder) {
        try {
            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, builder.build())
        } catch (e: SecurityException) {
            Log.w(TAG, "Not allowed to show the question of the day", e)
        }
    }

    /** The category in the Android settings, created when it is first needed. */
    private fun channel(context: Context, settings: AppSettings): String {
        val (id, name, description) = if (settings.eveningMessage) {
            Triple(EVENING_CHANNEL_ID, R.string.evening_message_title, R.string.evening_message_channel_description)
        } else {
            Triple(CHANNEL_ID, R.string.question_title, R.string.question_channel_description)
        }
        val manager = context.getSystemService(NotificationManager::class.java)
        if (manager.getNotificationChannel(id) == null) {
            manager.createNotificationChannel(
                NotificationChannel(id, context.getString(name), NotificationManager.IMPORTANCE_DEFAULT)
                    .apply { this.description = context.getString(description) },
            )
        }
        return id
    }
}
