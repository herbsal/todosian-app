package com.isotjs.todosian.notifications

import android.Manifest
import android.annotation.SuppressLint
import android.app.ActivityManager
import android.app.AlarmManager
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat

/** What on this device keeps ⏰ reminders from showing, or from showing on time. */
enum class ReminderIssue {
    /** Notifications of the app are off, or never allowed. */
    NOTIFICATIONS_OFF,

    /** Only the category "task reminders" is off. */
    CHANNEL_OFF,

    /** Alarms may come late. */
    EXACT_ALARMS_OFF,

    /** Battery use is set to "Restricted": alarms do not start the app in the background. */
    BACKGROUND_RESTRICTED,
}

object ReminderHealth {
    fun issues(context: Context): List<ReminderIssue> = buildList {
        if (!notificationsAllowed(context)) {
            add(ReminderIssue.NOTIFICATIONS_OFF)
        } else if (channelOff(context)) {
            add(ReminderIssue.CHANNEL_OFF)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            !context.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()
        ) {
            add(ReminderIssue.EXACT_ALARMS_OFF)
        }
        if (context.getSystemService(ActivityManager::class.java).isBackgroundRestricted) {
            add(ReminderIssue.BACKGROUND_RESTRICTED)
        }
    }

    /** Whether a ⏰ reminder posted now would be seen. */
    fun canShow(context: Context): Boolean = notificationsAllowed(context) && !channelOff(context)

    /** The system settings page where [issue] is solved. */
    @SuppressLint("InlinedApi")
    fun settingsIntent(context: Context, issue: ReminderIssue): Intent = when (issue) {
        ReminderIssue.NOTIFICATIONS_OFF ->
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
        ReminderIssue.CHANNEL_OFF ->
            Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                .putExtra(Settings.EXTRA_CHANNEL_ID, TaskReminderReceiver.CHANNEL_ID)
        ReminderIssue.EXACT_ALARMS_OFF ->
            Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, packageUri(context))
        ReminderIssue.BACKGROUND_RESTRICTED ->
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, packageUri(context))
    }

    private fun packageUri(context: Context): Uri = Uri.fromParts("package", context.packageName, null)

    /** Whether the app may show notifications at all. */
    fun notificationsAllowed(context: Context): Boolean {
        if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) return false
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
        return ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
    }

    /** The category does not exist before the first reminder; then nothing is switched off. */
    private fun channelOff(context: Context): Boolean =
        context.getSystemService(NotificationManager::class.java)
            .getNotificationChannel(TaskReminderReceiver.CHANNEL_ID)
            ?.importance == NotificationManager.IMPORTANCE_NONE
}
