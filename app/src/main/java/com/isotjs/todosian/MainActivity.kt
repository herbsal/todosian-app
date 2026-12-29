package com.isotjs.todosian

import android.content.Intent
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.remember
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.isotjs.todosian.ui.theme.TodosianTheme
import com.isotjs.todosian.ui.components.LocalVaultColors
import com.isotjs.todosian.ui.components.rememberVaults
import com.isotjs.todosian.ui.components.vaultColorsOf
import androidx.compose.runtime.CompositionLocalProvider
import com.isotjs.todosian.data.settings.ThemeMode
import com.isotjs.todosian.ui.widget.WidgetRefresher
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.isotjs.todosian.notifications.PostponeQuestions
import com.isotjs.todosian.notifications.TaskReminderScheduler
import com.isotjs.todosian.ui.postpone.PostponeActivity
import com.isotjs.todosian.utils.SharedText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

/**
 * Request to open the add-task flow; [categoryUri] non-null routes straight into that note.
 * [text] pre-fills the new task, e.g. text shared from another app. [quick] opens ⚡ quick capture
 * instead, which puts the task into the vault's quick-capture list.
 */
data class AddTaskRequest(val tick: Long, val categoryUri: String?, val text: String? = null, val quick: Boolean = false)

/** A task tapped in the widget, to open for editing in its list; [tick] makes each tap a new request. */
data class EditTaskRequest(val tick: Long, val categoryUri: String, val text: String, val lineIndex: Int)

class MainActivity : ComponentActivity() {

    private val addTaskSignal = MutableStateFlow(AddTaskRequest(0L, null))
    private val editTaskSignal = MutableStateFlow<EditTaskRequest?>(null)
    /** A tapped question of the day, to decide on in its tab; null once it is shown. */
    private val decideSignal = MutableStateFlow<EditTaskRequest?>(null)

    /** The tapped weekly review, until it is shown. */
    private val weekReviewSignal = MutableStateFlow(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        handleIntent(intent)
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.RESUMED) {
                PostponeQuestions.requests.collect { startActivity(PostponeActivity.intent(this@MainActivity, it)) }
            }
        }

        val preferencesManager = (application as TodosianApplication).preferencesManager
        val fileRepository = (application as TodosianApplication).fileRepository
        val appSettingsRepository = (application as TodosianApplication).appSettingsRepository
        val initialAddTaskRequest = addTaskSignal.value
        setContent {
            val settings = appSettingsRepository.settings.collectAsStateWithLifecycle(
                initialValue = remember { appSettingsRepository.current },
            ).value

            val systemDark = isSystemInDarkTheme()
            val darkTheme = when (settings.themeMode) {
                ThemeMode.SYSTEM -> systemDark
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }

            TodosianTheme(
                darkTheme = darkTheme,
                dynamicColor = settings.dynamicColorEnabled,
            ) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background,
                ) {
                    val vaults = rememberVaults()
                    CompositionLocalProvider(LocalVaultColors provides remember(vaults) { vaultColorsOf(vaults) }) {
                        TodosianApp(
                            fileRepository = fileRepository,
                            appSettingsRepository = appSettingsRepository,
                            preferencesManager = preferencesManager,
                            addTaskSignal = addTaskSignal,
                            initialAddTaskRequest = initialAddTaskRequest,
                            editTaskSignal = editTaskSignal,
                            decideSignal = decideSignal,
                            weekReviewSignal = weekReviewSignal,
                        )
                    }
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        // The app shows notes changed by other apps right away; the widget should not lag behind.
        lifecycleScope.launch(Dispatchers.IO) {
            runCatching { WidgetRefresher.refreshWidgets(applicationContext) }
                .onFailure { Log.w(TAG, "Widget refresh failed", it) }
            // Notifications may have been allowed since: reminders that were blocked show now.
            TaskReminderScheduler.showMissed(applicationContext)
        }
        // Tags, views and reminder profiles may have been edited in Obsidian or synced meanwhile.
        lifecycleScope.launch { (application as TodosianApplication).fileRepository.checkConfigNotes() }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent?) {
        if (intent == null) return
        if (intent.getBooleanExtra(EXTRA_WEEK_REVIEW, false)) {
            weekReviewSignal.value = true
            intent.removeExtra(EXTRA_WEEK_REVIEW)
            return
        }
        val editCategory = intent.getStringExtra(EXTRA_EDIT_TASK_CATEGORY)?.takeIf { it.isNotBlank() }
        val editText = intent.getStringExtra(EXTRA_EDIT_TASK_TEXT)
        if (editCategory != null && editText != null) {
            val line = intent.getIntExtra(EXTRA_EDIT_TASK_LINE, -1)
            val signal = if (intent.getBooleanExtra(EXTRA_DECIDE, false)) decideSignal else editTaskSignal
            signal.value = EditTaskRequest((signal.value?.tick ?: 0L) + 1L, editCategory, editText, line)
            intent.removeExtra(EXTRA_EDIT_TASK_CATEGORY)
            intent.removeExtra(EXTRA_EDIT_TASK_TEXT)
            intent.removeExtra(EXTRA_EDIT_TASK_LINE)
            intent.removeExtra(EXTRA_DECIDE)
            return
        }
        val sharedText = if (intent.action == Intent.ACTION_SEND && intent.type?.startsWith("text/") == true) {
            SharedText.toTaskText(
                subject = intent.getStringExtra(Intent.EXTRA_SUBJECT),
                text = intent.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString(),
            )
        } else {
            null
        }
        // Shared text goes to ⚡ quick capture, like the widget button.
        val wantsGlobalAdd = intent.getBooleanExtra(EXTRA_OPEN_ADD_TASK, false) || sharedText != null
        val app = application as TodosianApplication
        val fileRepository = app.fileRepository
        val boundCategory = intent.getStringExtra(EXTRA_OPEN_ADD_TASK_CATEGORY)?.takeIf { it.isNotBlank() }?.toUri()
        // Every add from outside (widget, shared text) opens ⚡ quick capture; a widget showing one list chooses it.
        val categoryUri = boundCategory?.takeIf { fileRepository.isCategoryUri(it) }?.toString()
        val quick = wantsGlobalAdd || boundCategory != null
        if (quick) {
            addTaskSignal.value = AddTaskRequest(addTaskSignal.value.tick + 1L, categoryUri, sharedText, quick)
            intent.removeExtra(EXTRA_OPEN_ADD_TASK)
            intent.removeExtra(EXTRA_OPEN_ADD_TASK_CATEGORY)
        }
    }

    companion object {
        private const val TAG = "MainActivity"
        const val EXTRA_OPEN_ADD_TASK = "open_add_task"
        const val EXTRA_OPEN_ADD_TASK_CATEGORY = "open_add_task_category"
        const val EXTRA_EDIT_TASK_CATEGORY = "edit_task_category"
        const val EXTRA_EDIT_TASK_TEXT = "edit_task_text"
        const val EXTRA_EDIT_TASK_LINE = "edit_task_line"

        /** With the EXTRA_EDIT_TASK extras: show the task in the tab "Needs a decision" instead. */
        const val EXTRA_DECIDE = "decide"
        const val EXTRA_WEEK_REVIEW = "week_review"
    }
}
