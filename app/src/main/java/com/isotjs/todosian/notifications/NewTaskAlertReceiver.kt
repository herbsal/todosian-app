package com.isotjs.todosian.notifications

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import com.isotjs.todosian.data.VaultSettings
import com.isotjs.todosian.data.isNoteOf
import com.isotjs.todosian.data.notePathIn
import com.isotjs.todosian.utils.AlertLevel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/** Makes a list quiet from its "new task" notification, and takes that back. */
class NewTaskAlertReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val fileKey = intent.getStringExtra(EXTRA_FILE) ?: return
        val listName = intent.getStringExtra(EXTRA_LIST_NAME).orEmpty()
        val pendingResult = goAsync()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        scope.launch {
            try {
                handle(context, intent, fileKey, listName)
            } catch (e: Exception) {
                Log.w(TAG, "Handling ${intent.action} failed", e)
            } finally {
                pendingResult.finish()
                scope.cancel()
            }
        }
    }

    private suspend fun handle(context: Context, intent: Intent, fileKey: String, listName: String) {
        val settings = VaultSettings.get(context)
        val folder = settings.vaults().firstOrNull { isNoteOf(it.uri, fileKey) }?.uri ?: return
        val path = notePathIn(folder, fileKey) ?: return
        val before = intent.getStringExtra(EXTRA_PREVIOUS)?.let { name -> AlertLevel.entries.firstOrNull { it.name == name } }
            ?: settings.alertRules(folder).levelOf(path)
        val level = when (intent.action) {
            ACTION_MUTE -> AlertLevel.REMINDERS
            ACTION_MUTE_ALL -> AlertLevel.NONE
            ACTION_UNDO -> before
            else -> return
        }
        settings.changeAlertRules(folder) { it.with(path, level) }
        if (intent.action == ACTION_UNDO) {
            NewTaskAlerts.cancel(context, fileKey)
        } else {
            NewTaskAlerts.showMuted(context, fileKey, listName, level, before)
        }
        TaskReminderScheduler.sync(context)
    }

    companion object {
        private const val TAG = "NewTaskAlertReceiver"
        private const val EXTRA_FILE = "file_uri"
        private const val EXTRA_LIST_NAME = "list_name"
        private const val EXTRA_PREVIOUS = "previous_level"
        const val ACTION_MUTE = "com.isotjs.todosian.action.NEW_TASK_MUTE"
        const val ACTION_MUTE_ALL = "com.isotjs.todosian.action.NEW_TASK_MUTE_ALL"
        const val ACTION_UNDO = "com.isotjs.todosian.action.NEW_TASK_MUTE_UNDO"

        fun listUri(what: String, fileKey: String): Uri = Uri.parse("todosian-new-task://$what/" + Uri.encode(fileKey))

        /** [previous] is the level to go back to; null takes the current one. */
        fun intent(context: Context, action: String, fileKey: String, listName: String, previous: AlertLevel? = null): PendingIntent {
            val intent = Intent(context, NewTaskAlertReceiver::class.java).apply {
                this.action = action
                data = listUri("list", fileKey)
                putExtra(EXTRA_FILE, fileKey)
                putExtra(EXTRA_LIST_NAME, listName)
                putExtra(EXTRA_PREVIOUS, previous?.name)
            }
            return PendingIntent.getBroadcast(context, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        }
    }
}
