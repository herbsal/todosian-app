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
import java.time.ZonedDateTime

/** The alarms of the messages under "Keep going" in the settings, each at its own time. */
object DailyAlarms {
    const val ACTION_QUESTION = "com.isotjs.todosian.action.DAILY_QUESTION"

    /** Sets or cancels the alarms as [settings] ask for. */
    fun apply(context: Context, settings: AppSettings) {
        val question = settings.dailyQuestionEnabled && settings.enableTasksPluginSupport
        set(context, ACTION_QUESTION, question, settings.dailyQuestionHour, settings.dailyQuestionMinute)
        if (!question) DailyQuestionNotifier.cancel(context)
    }

    private fun set(context: Context, action: String, enabled: Boolean, hour: Int, minute: Int) {
        val alarmManager = context.getSystemService(AlarmManager::class.java)
        val intent = PendingIntent.getBroadcast(
            context,
            0,
            Intent(context, DailyAlarmReceiver::class.java).setAction(action),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        if (enabled) {
            TaskReminderScheduler.wakeAt(alarmManager, DueReminderScheduler.nextTriggerMillis(hour, minute, ZonedDateTime.now()), intent)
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
