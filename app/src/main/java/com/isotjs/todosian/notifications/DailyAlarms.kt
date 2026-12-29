package com.isotjs.todosian.notifications

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.isotjs.todosian.data.settings.AppSettings
import com.isotjs.todosian.data.settings.SharedPrefsAppSettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZonedDateTime
import java.time.temporal.TemporalAdjusters

/** The alarms of the messages under "Keep going" in the settings, each at its own time. */
object DailyAlarms {
    const val ACTION_QUESTION = "com.isotjs.todosian.action.DAILY_QUESTION"
    const val ACTION_EVENING = "com.isotjs.todosian.action.EVENING_MESSAGE"
    const val ACTION_WEEK_REVIEW = "com.isotjs.todosian.action.WEEK_REVIEW"

    /** Sets or cancels the alarms as [settings] ask for. */
    fun apply(context: Context, settings: AppSettings) {
        val question = settings.dailyQuestionEnabled && settings.enableTasksPluginSupport
        val review = settings.weekReviewEnabled && settings.enableTasksPluginSupport
        val evening = settings.eveningMessage && settings.enableTasksPluginSupport && (question || review || settings.dailyOverviewEnabled)
        set(context, ACTION_EVENING, evening, nextTrigger(settings.eveningHour, settings.eveningMinute))
        set(context, ACTION_QUESTION, question && !evening, nextTrigger(settings.dailyQuestionHour, settings.dailyQuestionMinute))
        if (!question && !evening) DailyQuestionNotifier.cancel(context)
        set(context, ACTION_WEEK_REVIEW, review && !evening, nextTrigger(settings.weekReviewHour, settings.weekReviewMinute, settings.weekReviewDay))
        if (!review || evening) WeekReviewNotifier.cancel(context)
    }

    /** The next time it is [hour]:[minute], on a [day] when given. */
    fun nextTrigger(hour: Int, minute: Int, day: DayOfWeek? = null, now: ZonedDateTime = ZonedDateTime.now()): ZonedDateTime {
        val date = if (day == null) now.toLocalDate() else now.toLocalDate().with(TemporalAdjusters.nextOrSame(day))
        fun at(date: LocalDate) = date.atTime(hour, minute).atZone(now.zone)
        return at(date).takeIf { it > now } ?: at(date.plusDays(if (day == null) 1 else 7))
    }

    private fun set(context: Context, action: String, enabled: Boolean, at: ZonedDateTime) {
        val alarmManager = context.getSystemService(AlarmManager::class.java)
        val intent = PendingIntent.getBroadcast(
            context,
            0,
            Intent(context, DailyAlarmReceiver::class.java).setAction(action),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        if (enabled) {
            TaskReminderScheduler.wakeAt(alarmManager, at.toInstant().toEpochMilli(), intent)
        } else {
            alarmManager.cancel(intent)
        }
    }
}

/** Shows the messages of [DailyAlarms], handles their buttons, and sets the alarms again on system events. */
class DailyAlarmReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val appContext = context.applicationContext
        val pendingResult = goAsync()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        scope.launch {
            try {
                when (intent.action) {
                    DailyAlarms.ACTION_QUESTION -> DailyQuestionNotifier.start(appContext)
                    DailyAlarms.ACTION_EVENING -> DailyQuestionNotifier.startEvening(appContext)
                    DailyAlarms.ACTION_WEEK_REVIEW -> WeekReviewNotifier.show(appContext)
                    DailyQuestionNotifier.ACTION_ANSWER -> DailyQuestionNotifier.answer(appContext, intent)
                }
            } catch (e: Exception) {
                Log.w(TAG, "Handling ${intent.action} failed", e)
            } finally {
                if (intent.action != DailyQuestionNotifier.ACTION_ANSWER) {
                    runCatching { DailyAlarms.apply(appContext, SharedPrefsAppSettingsRepository(appContext).settings.first()) }
                        .onFailure { Log.w(TAG, "Setting the daily alarms failed", it) }
                }
                pendingResult.finish()
                scope.cancel()
            }
        }
    }

    private companion object {
        const val TAG = "DailyAlarmReceiver"
    }
}
