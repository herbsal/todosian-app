package com.isotjs.todosian.ui.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import com.isotjs.todosian.notifications.DueReminderScheduler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.time.ZonedDateTime

/**
 * Plans the widget refresh shortly after midnight. The daily focus depends on today's date, but no
 * note changes at midnight, so nothing else would refresh the widget then.
 */
object WidgetDayChange {
    const val ACTION_NEW_DAY = "com.isotjs.todosian.action.WIDGET_NEW_DAY"

    private const val TAG = "WidgetDayChange"
    private const val REQUEST_CODE = 7101

    /** Sets the alarm for the next midnight; an alarm already planned is replaced. */
    fun schedule(context: Context) {
        val appContext = context.applicationContext
        val alarmManager = appContext.getSystemService(AlarmManager::class.java)
        val triggerMillis = DueReminderScheduler.nextTriggerMillis(hour = 0, minute = 1, now = ZonedDateTime.now())
        val pendingIntent = PendingIntent.getBroadcast(
            appContext,
            REQUEST_CODE,
            Intent(appContext, WidgetDayChangeReceiver::class.java).setAction(ACTION_NEW_DAY),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val canBeExact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarmManager.canScheduleExactAlarms()
        try {
            // RTC without wakeup: a sleeping phone is left alone, the alarm comes once it wakes up.
            if (canBeExact) {
                alarmManager.setExact(AlarmManager.RTC, triggerMillis, pendingIntent)
            } else {
                alarmManager.set(AlarmManager.RTC, triggerMillis, pendingIntent)
            }
        } catch (e: SecurityException) {
            Log.w(TAG, "Exact alarm refused, using an inexact one", e)
            alarmManager.set(AlarmManager.RTC, triggerMillis, pendingIntent)
        }
    }
}

/** Refreshes the widget when the day may have changed: at midnight, after a restart, on clock changes. */
class WidgetDayChangeReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val pendingResult = goAsync()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        scope.launch {
            try {
                WidgetDayChange.schedule(context)
                WidgetRefresher.refreshWidgets(context, fromIndex = true)
            } catch (e: Exception) {
                Log.w(TAG, "Handling ${intent.action} failed", e)
            } finally {
                pendingResult.finish()
                scope.cancel()
            }
        }
    }

    private companion object {
        const val TAG = "WidgetDayChangeReceiver"
    }
}
