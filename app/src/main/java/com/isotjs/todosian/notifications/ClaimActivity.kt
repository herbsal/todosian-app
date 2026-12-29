package com.isotjs.todosian.notifications

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.lifecycleScope
import com.isotjs.todosian.R
import com.isotjs.todosian.TodosianApplication
import com.isotjs.todosian.data.TaskClaims
import com.isotjs.todosian.data.settings.ThemeMode
import com.isotjs.todosian.ui.components.ClaimQuestionDialog
import com.isotjs.todosian.ui.theme.TodosianTheme
import com.isotjs.todosian.utils.ClaimMode
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** "Take …" in a notification with several new tasks: which of them do I take? Over whatever is on screen. */
class ClaimActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val fileKey = intent.getStringExtra(EXTRA_FILE)
        val texts = intent.getStringArrayListExtra(EXTRA_TEXTS).orEmpty()
        val displays = intent.getStringArrayListExtra(EXTRA_DISPLAYS).orEmpty()
        val taken = intent.getBooleanArrayExtra(EXTRA_TAKEN) ?: BooleanArray(0)
        if (fileKey == null || texts.isEmpty() || displays.size != texts.size || taken.size != texts.size) {
            finish()
            return
        }
        enableEdgeToEdge()
        val settings = (application as TodosianApplication).appSettingsRepository.current
        setContent {
            val darkTheme = when (settings.themeMode) {
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }
            TodosianTheme(darkTheme = darkTheme, dynamicColor = settings.dynamicColorEnabled) {
                ClaimSheet(
                    displays = displays,
                    hasOthers = { index -> taken[index] },
                    onClaim = { chosen, mode -> claim(fileKey, chosen.map { texts[it] }, mode) },
                    onDismiss = { finish() },
                )
            }
        }
    }

    private fun claim(fileKey: String, texts: List<String>, mode: ClaimMode) {
        val app = application as TodosianApplication
        lifecycleScope.launch {
            // Closing the sheet must not stop the write.
            withContext(NonCancellable) {
                val label = resources.getQuantityString(R.plurals.tasks_count, texts.size, texts.size)
                val done = TaskClaims(app).claimAll(fileKey.toUri(), texts, mode, label)
                val message = if (done == 0) getString(R.string.error_todo_changed_externally) else {
                    resources.getQuantityString(R.plurals.claim_done_count, done, done)
                }
                Toast.makeText(app, message, Toast.LENGTH_SHORT).show()
                if (done > 0) NewTaskAlerts.cancel(app, fileKey)
                TaskReminderScheduler.requestSync(app)
            }
            finish()
        }
    }

    companion object {
        private const val EXTRA_FILE = "file_uri"
        private const val EXTRA_TEXTS = "texts"
        private const val EXTRA_DISPLAYS = "displays"
        private const val EXTRA_TAKEN = "taken"

        fun pendingIntent(context: Context, fileKey: String, tasks: List<NewTask>): PendingIntent {
            val intent = Intent(context, ClaimActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
                data = Uri.parse("todosian-claim://choose/" + Uri.encode(fileKey))
                putExtra(EXTRA_FILE, fileKey)
                putStringArrayListExtra(EXTRA_TEXTS, ArrayList(tasks.map { it.task.text }))
                putStringArrayListExtra(EXTRA_DISPLAYS, ArrayList(tasks.map { it.display }))
                putExtra(EXTRA_TAKEN, BooleanArray(tasks.size) { tasks[it].task.people.isNotEmpty() })
            }
            return PendingIntent.getActivity(context, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ClaimSheet(
    displays: List<String>,
    hasOthers: (Int) -> Boolean,
    onClaim: (List<Int>, ClaimMode) -> Unit,
    onDismiss: () -> Unit,
) {
    var chosen by rememberSaveable { mutableStateOf(emptyList<Int>()) }
    var asking by rememberSaveable { mutableStateOf(false) }
    var sent by rememberSaveable { mutableStateOf(false) }

    fun send(mode: ClaimMode) {
        asking = false
        sent = true
        onClaim(chosen, mode)
    }

    if (asking) {
        ClaimQuestionDialog(names = null, onAnswer = { send(it) }, onDismiss = { asking = false })
    }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 16.dp)) {
            Text(text = stringResource(R.string.claim_choose_title), style = MaterialTheme.typography.titleLarge)
            Column(modifier = Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(vertical = 8.dp)) {
                displays.forEachIndexed { index, text ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .toggleable(value = index in chosen, role = Role.Checkbox) { on ->
                                chosen = if (on) chosen + index else chosen - index
                            }
                            .heightIn(min = 48.dp),
                    ) {
                        Checkbox(checked = index in chosen, onCheckedChange = null)
                        Text(text = text, modifier = Modifier.padding(start = 12.dp))
                    }
                }
            }
            Button(
                onClick = { if (chosen.any(hasOthers)) asking = true else send(ClaimMode.ASK) },
                enabled = chosen.isNotEmpty() && !sent,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = if (chosen.isEmpty()) stringResource(R.string.claim_take) else {
                        pluralStringResource(R.plurals.claim_take_count, chosen.size, chosen.size)
                    },
                )
            }
        }
    }
}
