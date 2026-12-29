package com.isotjs.todosian.notifications

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import androidx.core.net.toUri
import com.isotjs.todosian.MainActivity
import com.isotjs.todosian.R
import com.isotjs.todosian.TodosianApplication
import com.isotjs.todosian.data.TaskClaims
import com.isotjs.todosian.utils.ClaimMode
import com.isotjs.todosian.utils.ClaimOutcome
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/** A task in a notification that can be taken over: its note, its text there and as shown. */
data class ClaimRequest(val fileKey: String, val listName: String, val text: String, val display: String)

/** "I'll take it" in the notification of a new task: sets this person's tag without opening the app. */
class TaskClaimReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val request = ClaimRequest(
            fileKey = intent.getStringExtra(EXTRA_FILE) ?: return,
            listName = intent.getStringExtra(EXTRA_LIST_NAME).orEmpty(),
            text = intent.getStringExtra(EXTRA_TEXT) ?: return,
            display = intent.getStringExtra(EXTRA_DISPLAY).orEmpty(),
        )
        val app = context.applicationContext as TodosianApplication
        val pendingResult = goAsync()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        scope.launch {
            try {
                if (intent.action == ACTION_UNDO) {
                    undo(app, request, intent.getStringExtra(EXTRA_AFTER).orEmpty())
                } else {
                    val mode = ClaimMode.entries.firstOrNull { it.name == intent.getStringExtra(EXTRA_MODE) } ?: ClaimMode.ASK
                    claim(app, request, mode)
                }
                TaskReminderScheduler.sync(app)
            } catch (e: Exception) {
                Log.w(TAG, "Handling ${intent.action} failed", e)
            } finally {
                pendingResult.finish()
                scope.cancel()
            }
        }
    }

    private suspend fun claim(app: TodosianApplication, request: ClaimRequest, mode: ClaimMode) {
        fun show(title: String, actions: List<Pair<Int, PendingIntent>>, stays: Boolean = false) =
            NewTaskAlerts.showClaim(app, request.fileKey, title, request.display, actions, stays)

        when (val outcome = TaskClaims(app).claim(request.fileKey.toUri(), request.text, mode)) {
            is ClaimOutcome.Taken -> show(
                app.getString(R.string.claim_done_title),
                listOf(
                    R.string.undo_action to undoIntent(app, request.copy(text = outcome.before), outcome.after),
                    R.string.notification_new_task_open to openIntent(app, request.fileKey, outcome.after),
                ),
            )
            is ClaimOutcome.Ask -> show(
                app.getString(R.string.claim_ask_title, outcome.others.joinToString(", ") { it.label }),
                listOf(
                    R.string.claim_replace to claimIntent(app, request, ClaimMode.REPLACE),
                    R.string.claim_join to claimIntent(app, request, ClaimMode.JOIN),
                ),
                stays = true,
            )
            ClaimOutcome.Mine -> show(app.getString(R.string.claim_done_title), emptyList())
            ClaimOutcome.Gone -> show(app.getString(R.string.claim_gone_title), emptyList(), stays = true)
            null -> show(
                app.getString(R.string.claim_failed_title),
                listOf(R.string.claim_retry to claimIntent(app, request, mode)),
                stays = true,
            )
        }
    }

    private suspend fun undo(app: TodosianApplication, request: ClaimRequest, after: String) {
        if (TaskClaims(app).undo(request.fileKey.toUri(), before = request.text, after = after)) {
            NewTaskAlerts.cancel(app, request.fileKey)
        } else {
            NewTaskAlerts.showClaim(app, request.fileKey, app.getString(R.string.claim_gone_title), request.display, emptyList(), stays = true)
        }
    }

    companion object {
        private const val TAG = "TaskClaimReceiver"
        private const val ACTION_CLAIM = "com.isotjs.todosian.action.TASK_CLAIM"
        private const val ACTION_UNDO = "com.isotjs.todosian.action.TASK_CLAIM_UNDO"
        private const val EXTRA_FILE = "file_uri"
        private const val EXTRA_LIST_NAME = "list_name"
        private const val EXTRA_TEXT = "text"
        private const val EXTRA_DISPLAY = "display"
        private const val EXTRA_AFTER = "after"
        private const val EXTRA_MODE = "mode"

        fun claimIntent(context: Context, request: ClaimRequest, mode: ClaimMode): PendingIntent =
            broadcast(context, ACTION_CLAIM, mode.name, request) { putExtra(EXTRA_MODE, mode.name) }

        /** [request] holds the text to go back to, [after] the one the task has now. */
        private fun undoIntent(context: Context, request: ClaimRequest, after: String): PendingIntent =
            broadcast(context, ACTION_UNDO, "undo", request) { putExtra(EXTRA_AFTER, after) }

        private fun broadcast(context: Context, action: String, what: String, request: ClaimRequest, extras: Intent.() -> Unit): PendingIntent {
            val intent = Intent(context, TaskClaimReceiver::class.java).apply {
                this.action = action
                // The data URI keeps the buttons of several lists apart; extras alone would not.
                data = Uri.parse("todosian-claim://$what/" + Uri.encode(request.fileKey))
                putExtra(EXTRA_FILE, request.fileKey)
                putExtra(EXTRA_LIST_NAME, request.listName)
                putExtra(EXTRA_TEXT, request.text)
                putExtra(EXTRA_DISPLAY, request.display)
                extras()
            }
            return PendingIntent.getBroadcast(context, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        }

        private fun openIntent(context: Context, fileKey: String, text: String): PendingIntent {
            val intent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                data = Uri.parse("todosian-claim://open/" + Uri.encode(fileKey))
                putExtra(MainActivity.EXTRA_EDIT_TASK_CATEGORY, fileKey)
                putExtra(MainActivity.EXTRA_EDIT_TASK_TEXT, text)
            }
            return PendingIntent.getActivity(context, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        }
    }
}
