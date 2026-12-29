package com.isotjs.todosian.ui.postpone

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.isotjs.todosian.R
import com.isotjs.todosian.TodosianApplication
import com.isotjs.todosian.data.model.Category
import com.isotjs.todosian.data.model.Todo
import com.isotjs.todosian.data.settings.ThemeMode
import com.isotjs.todosian.data.undo.UndoKind
import com.isotjs.todosian.data.undo.recordUndo
import com.isotjs.todosian.notifications.FocusTimer
import com.isotjs.todosian.notifications.PostponeQuestions
import com.isotjs.todosian.notifications.ReminderHealth
import com.isotjs.todosian.notifications.TaskRef
import com.isotjs.todosian.notifications.TaskReminderScheduler
import com.isotjs.todosian.ui.components.LocalVaultColors
import com.isotjs.todosian.ui.components.SubtaskOverviewDialog
import com.isotjs.todosian.ui.components.SubtaskPlanState
import com.isotjs.todosian.ui.components.rememberTaskCanceller
import com.isotjs.todosian.ui.components.rememberVaults
import com.isotjs.todosian.ui.components.vaultColorsOf
import com.isotjs.todosian.ui.theme.TodosianTheme
import com.isotjs.todosian.utils.DecisionTasks
import com.isotjs.todosian.utils.SubtaskPlan
import com.isotjs.todosian.utils.TagDefinitions
import com.isotjs.todosian.utils.TaskDecision
import com.isotjs.todosian.utils.TaskMarkers
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDateTime

/**
 * "What is holding you up?" as a sheet over whatever is on screen, inside the app or from the
 * notification. The task was already moved; an answer changes it once more.
 */
class PostponeActivity : ComponentActivity() {
    private class Loaded(val category: Category, val todo: Todo, val definitions: TagDefinitions)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val task = TaskRef.from(intent)
        if (task == null) {
            finish()
            return
        }
        enableEdgeToEdge()
        val count = intent.getIntExtra(EXTRA_COUNT, 0)
        val app = application as TodosianApplication
        val settingsRepository = app.appSettingsRepository

        setContent {
            val settings by settingsRepository.settings.collectAsStateWithLifecycle(initialValue = remember { settingsRepository.current })
            val darkTheme = when (settings.themeMode) {
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }
            val loaded by produceState<Loaded?>(null) {
                val found = load(app, task)
                if (found == null) {
                    toast(R.string.postpone_task_gone)
                    PostponeQuestions.answered(applicationContext, task)
                    finish()
                }
                value = found
            }
            TodosianTheme(darkTheme = darkTheme, dynamicColor = settings.dynamicColorEnabled) {
                val vaults = rememberVaults()
                CompositionLocalProvider(LocalVaultColors provides remember(vaults) { vaultColorsOf(vaults) }) {
                    val current = loaded ?: return@CompositionLocalProvider
                    val todo = current.todo
                    val canceller = rememberTaskCanceller()
                    var split by remember { mutableStateOf<SubtaskPlanState?>(null) }
                    // Hidden once answered, while the note is written.
                    var answered by remember { mutableStateOf(false) }

                    fun decide(kind: UndoKind, decision: TaskDecision) {
                        if (answered) return
                        answered = true
                        write(app, task, kind) { lines, tasksPlugin, markers ->
                            DecisionTasks.apply(lines, todo, decision, LocalDateTime.now(), tasksPlugin, markers)
                        }
                    }

                    val plan = split
                    if (plan != null) {
                        LaunchedEffect(Unit) { plan.applyDefinitions(current.definitions) }
                        SubtaskOverviewDialog(
                            state = plan,
                            settings = settings,
                            appSettingsRepository = settingsRepository,
                            fileRepository = app.fileRepository,
                            noteUri = current.category.uri,
                            askFirstDay = true,
                            focusNewStep = true,
                            onDismiss = { split = null },
                            onDone = { firstDay ->
                                split = null
                                if (plan.isChanged || firstDay != null) {
                                    answered = true
                                    val edit = plan.edit(firstDay)
                                    write(app, task, UndoKind.EDIT) { lines, tasksPlugin, markers ->
                                        SubtaskPlan.write(lines, todo, edit, tasksPlugin, markers)
                                    }
                                }
                            },
                        )
                    } else if (!answered) {
                        PostponeSheet(
                            title = task.display,
                            count = count,
                            todo = todo,
                            settings = settings,
                            onSplit = {
                                split = SubtaskPlanState(settings).apply { load(todo, current.category.tree, current.definitions) }
                            },
                            onStartTimer = {
                                if (ReminderHealth.notificationsAllowed(applicationContext)) {
                                    PostponeQuestions.answered(applicationContext, task)
                                    FocusTimer.start(applicationContext, task, settings.focusTimerMinutes)
                                } else {
                                    // The timer lives in its notification.
                                    toast(R.string.focus_needs_notifications)
                                }
                                finish()
                            },
                            onDecide = { decide(it.undoKind(), it) },
                            onCancelTask = {
                                canceller.cancel(todo, current.category.tree, settings.enableTasksPluginSupport) {
                                    decide(it.undoKind, TaskDecision.Act(it))
                                }
                            },
                            onKeep = {
                                PostponeQuestions.answered(applicationContext, task)
                                finish()
                            },
                            onDismiss = { finish() },
                        )
                    }
                }
            }
        }
    }

    private suspend fun load(app: TodosianApplication, task: TaskRef): Loaded? = withContext(Dispatchers.IO) {
        val markers = app.appSettingsRepository.current.toTaskMarkers()
        val category = app.fileRepository.getCategories(markers).getOrNull()?.firstOrNull { it.uri.toString() == task.note }
        val todo = category?.let { task.findIn(it.todos) } ?: return@withContext null
        val definitions = category.vault?.let { TaskReminderScheduler.loadTagDefinitions(applicationContext, it) } ?: TagDefinitions.EMPTY
        Loaded(category, todo, definitions)
    }

    private fun write(
        app: TodosianApplication,
        task: TaskRef,
        kind: UndoKind,
        edit: (lines: List<String>, tasksPlugin: Boolean, markers: TaskMarkers) -> List<String>?,
    ) {
        lifecycleScope.launch {
            withContext(NonCancellable) {
                val settings = app.appSettingsRepository.current
                val result = recordUndo(kind, task.text) {
                    app.fileRepository.updateLines(task.note.toUri()) { lines ->
                        edit(lines, settings.enableTasksPluginSupport, settings.toTaskMarkers())
                    }
                }
                when {
                    result.isFailure -> toast(R.string.error_write_failed)
                    result.getOrNull() == null -> toast(R.string.postpone_task_gone)
                    else -> PostponeQuestions.answered(applicationContext, task)
                }
            }
            finish()
        }
    }

    private fun toast(text: Int) = Toast.makeText(applicationContext, text, Toast.LENGTH_LONG).show()

    companion object {
        private const val EXTRA_COUNT = "count"

        fun intent(context: Context, question: PostponeQuestions.Question): Intent =
            question.task.writeTo(Intent(context, PostponeActivity::class.java))
                .putExtra(EXTRA_COUNT, question.count)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
    }
}

private fun TaskDecision.undoKind(): UndoKind = if (this is TaskDecision.Act) action.undoKind else UndoKind.EDIT
