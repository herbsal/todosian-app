package com.isotjs.todosian.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.isotjs.todosian.R
import com.isotjs.todosian.notifications.ReminderHealth
import com.isotjs.todosian.notifications.ReminderIssue
import com.isotjs.todosian.notifications.TaskReminderScheduler

/** What keeps reminders from working, checked again whenever the app comes back to the front. */
@Composable
fun rememberReminderIssues(): List<ReminderIssue> {
    val context = LocalContext.current
    var issues by remember { mutableStateOf(ReminderHealth.issues(context)) }
    LifecycleResumeEffect(context) {
        issues = ReminderHealth.issues(context)
        onPauseOrDispose { }
    }
    return issues
}

/** On the home screen: reminders are planned but would not show, or not on time. */
@Composable
fun ReminderWarningCard(onClick: () -> Unit, onDismiss: () -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val missed = remember { TaskReminderScheduler.missedCount(context) }
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
        modifier = modifier.fillMaxWidth().clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier.padding(start = 16.dp, top = 8.dp, bottom = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(
                imageVector = Icons.Filled.NotificationsOff,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier.padding(top = 8.dp),
            )
            Column(modifier = Modifier.weight(1f).padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = stringResource(R.string.reminder_warning_title),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                )
                Text(
                    text = if (missed > 0) {
                        pluralStringResource(R.plurals.reminder_warning_missed, missed, missed)
                    } else {
                        stringResource(R.string.reminder_warning_text)
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                )
            }
            IconButton(onClick = onDismiss) {
                Icon(
                    imageVector = Icons.Filled.Close,
                    contentDescription = stringResource(R.string.reminder_warning_hide),
                    tint = MaterialTheme.colorScheme.onErrorContainer,
                )
            }
        }
    }
}

/** The reminder check: each problem with the way to its system setting, and a test reminder. */
@Composable
fun ReminderHealthDialog(issues: List<ReminderIssue>, onDismiss: () -> Unit) {
    val context = LocalContext.current
    var testPlanned by remember { mutableStateOf(false) }
    val canShow = issues.none { it == ReminderIssue.NOTIFICATIONS_OFF || it == ReminderIssue.CHANNEL_OFF }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = stringResource(R.string.reminder_health_title)) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                if (issues.isEmpty()) Text(text = stringResource(R.string.reminder_health_ok_text))
                issues.forEach { issue ->
                    Text(text = stringResource(issueText(issue)))
                    TextButton(onClick = {
                        runCatching { context.startActivity(ReminderHealth.settingsIntent(context, issue)) }
                    }) { Text(text = stringResource(R.string.reminder_health_open_settings)) }
                }
                if (testPlanned) {
                    Text(
                        text = stringResource(R.string.reminder_test_planned, TaskReminderScheduler.TEST_DELAY_SECONDS),
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(top = 12.dp),
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(text = stringResource(R.string.action_ok)) }
        },
        dismissButton = {
            TextButton(
                enabled = canShow,
                onClick = {
                    TaskReminderScheduler.scheduleTest(context)
                    testPlanned = true
                },
            ) { Text(text = stringResource(R.string.reminder_test_send)) }
        },
    )
}

private fun issueText(issue: ReminderIssue): Int = when (issue) {
    ReminderIssue.NOTIFICATIONS_OFF -> R.string.reminder_issue_notifications
    ReminderIssue.CHANNEL_OFF -> R.string.reminder_issue_channel
    ReminderIssue.EXACT_ALARMS_OFF -> R.string.reminder_issue_exact
    ReminderIssue.BACKGROUND_RESTRICTED -> R.string.reminder_issue_background
}
