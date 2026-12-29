package com.isotjs.todosian.ui.components

import kotlinx.coroutines.withContext
import kotlinx.coroutines.NonCancellable
import com.isotjs.todosian.utils.TaskCompletion
import com.isotjs.todosian.utils.MarkdownParser
import com.isotjs.todosian.data.undo.recordUndo
import com.isotjs.todosian.data.settings.AppSettings
import com.isotjs.todosian.TodosianApplication
import androidx.core.net.toUri
import androidx.compose.ui.platform.LocalContext
import android.content.res.Resources
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalResources
import com.isotjs.todosian.R
import com.isotjs.todosian.data.FileRepository
import com.isotjs.todosian.data.undo.UndoEntry
import com.isotjs.todosian.data.undo.UndoHistory
import com.isotjs.todosian.data.undo.UndoKind
import com.isotjs.todosian.data.undo.UndoOutcome
import com.isotjs.todosian.data.undo.UndoResult
import com.isotjs.todosian.data.undo.undoWhatFits
import kotlinx.coroutines.flow.collectLatest
import com.isotjs.todosian.utils.UnblockedTasks
import com.isotjs.todosian.data.model.dependencies
import com.isotjs.todosian.data.model.linked

/**
 * After each action on a task (check, edit, delete, move) a message with "Undo" for about ten
 * seconds; after undoing, one with "Redo". Only one screen at a time shows it: the one whose
 * snackbar host is passed. [onApplied] runs after the notes were written back.
 */
@Composable
fun UndoSnackbarEffect(snackbarHostState: SnackbarHostState, fileRepository: FileRepository, onApplied: () -> Unit) {
    val resources = LocalResources.current
    val app = LocalContext.current.applicationContext as TodosianApplication
    val currentOnApplied by rememberUpdatedState(onApplied)
    LaunchedEffect(snackbarHostState, fileRepository) {
        // A newer action replaces the message of the one before.
        UndoHistory.recorded.collectLatest { entry ->
            offerTaskUndo(entry, snackbarHostState, fileRepository, app.appSettingsRepository.current, resources) { currentOnApplied() }
        }
    }
}

/** Shows "Undo" for [entry], and "Redo" once it was taken back. */
private suspend fun offerTaskUndo(
    entry: UndoEntry,
    snackbarHostState: SnackbarHostState,
    fileRepository: FileRepository,
    settings: AppSettings,
    resources: Resources,
    onApplied: () -> Unit,
) {
    if (entry.kind == UndoKind.CHECK && !entry.isBatch && offerParent(entry, snackbarHostState, fileRepository, settings, resources, onApplied)) return
    val label = shortLabel(entry.label)
    val undo = snackbarHostState.showSnackbar(
        message = listOfNotNull(
            resources.getString(undoMessage(entry.kind), label),
            if (entry.kind == UndoKind.MOVE) {
                resources.getString(R.string.link_other_vault).takeIf { cutsLinks(entry, fileRepository, settings) }
            } else {
                nowPossible(entry, fileRepository, settings)?.let { resources.getString(R.string.link_now_possible, it) }
            },
        ).joinToString("\n"),
        actionLabel = resources.getString(R.string.undo_action),
        duration = SnackbarDuration.Long,
    )
    if (undo != SnackbarResult.ActionPerformed) return
    val undone = undoWhatFits(entry) { fileRepository.applyUndo(it, forward = false) }
    val taken = undone.applied
    if (!report(undone.result, snackbarHostState, resources) || taken == null) return
    UndoHistory.undone(taken)
    onApplied()
    val redo = snackbarHostState.showSnackbar(
        message = undone.leftNames(fileRepository)?.let { resources.getString(R.string.undo_partly, it) }
            ?: resources.getString(R.string.undo_done, label),
        actionLabel = resources.getString(R.string.redo_action),
        duration = SnackbarDuration.Long,
    )
    if (redo != SnackbarResult.ActionPerformed) return
    val redone = undoWhatFits(taken) { fileRepository.applyUndo(it, forward = true) }
    if (!report(redone.result, snackbarHostState, resources)) return
    redone.applied?.let(UndoHistory::redone)
    onApplied()
}

/** Whether [entry] took a task that waits for others, or that others wait for, to another vault. */
private suspend fun cutsLinks(entry: UndoEntry, fileRepository: FileRepository, settings: AppSettings): Boolean {
    if (!settings.enableTasksPluginSupport) return false
    val markers = settings.toTaskMarkers()
    val categories = fileRepository.getIndexedCategories(markers)
    val vaultOf = categories.associate { it.uri.toString() to it.vault }
    if (entry.changes.mapNotNull { vaultOf[it.uri] }.distinct().size < 2) return false
    val before = entry.changes.flatMap { it.before }.toSet()
    return entry.changes.any { change ->
        val arrived = MarkdownParser.parse(change.after, markers).filter { !it.isDone && change.after[it.lineIndex] !in change.before }
        // Only lines that were in one of the notes before; others are not what was moved.
        arrived.filter { change.after[it.lineIndex].trimStart() in before.map(String::trimStart) }.any { moved ->
            moved.dependsOn.isNotEmpty() || categories.any { list ->
                list.vault != vaultOf[change.uri] && list.openTodos.any { moved.taskId != null && moved.taskId in it.dependsOn }
            }
        }
    }
}

/** The tasks that no longer have to wait after [entry]; null when there are none. */
private suspend fun nowPossible(entry: UndoEntry, fileRepository: FileRepository, settings: AppSettings): String? {
    if (!settings.enableTasksPluginSupport) return null
    val closed = entry.changes.flatMapTo(HashSet()) { UnblockedTasks.closedIds(it.before, it.after) }
    if (closed.isEmpty()) return null
    val categories = fileRepository.getIndexedCategories(settings.toTaskMarkers())
    val links = categories.dependencies(tasksPlugin = true)
    val vaults = categories.filter { category -> entry.changes.any { it.uri == category.uri.toString() } }.map { it.vault }
    return categories.filter { it.vault in vaults }
        .flatMap { category ->
            category.openTodos.filter { todo -> todo.dependsOn.any { it in closed } && !links.isWaiting(category.linked(todo)) }
        }
        .takeIf { it.isNotEmpty() }
        ?.joinToString(", ") { shortLabel(it.text) }
}

/**
 * After the last open subtask: offers to tick off its task too, instead of "Undo" (which stays in
 * the history). False when there is no such task.
 */
private suspend fun offerParent(
    entry: UndoEntry,
    snackbarHostState: SnackbarHostState,
    fileRepository: FileRepository,
    settings: AppSettings,
    resources: Resources,
    onApplied: () -> Unit,
): Boolean {
    val change = entry.changes.singleOrNull() ?: return false
    val markers = settings.toTaskMarkers()
    val parent = TaskCompletion.parentToOffer(change.before, change.after, markers) ?: return false
    val answer = snackbarHostState.showSnackbar(
        message = resources.getString(R.string.subtasks_all_done, shortLabel(parent.text)),
        actionLabel = resources.getString(R.string.subtasks_all_done_action),
        duration = SnackbarDuration.Long,
    )
    if (answer != SnackbarResult.ActionPerformed) return true
    // Recording this tick starts the next message, which ends this one; the note still has to be shown anew.
    withContext(NonCancellable) {
        val result = recordUndo(UndoKind.CHECK, parent.text) {
            fileRepository.updateLines(change.uri.toUri()) { lines ->
                val index = MarkdownParser.locateOpenTodo(lines, parent.text, parent.lineIndex, markers) ?: return@updateLines null
                TaskCompletion.toggle(lines, index, settings.enableTasksPluginSupport, markers = markers)
            }
        }
        if (result.getOrNull() != null) onApplied()
    }
    return true
}

/** The notes that kept a change because they were changed since; null when there are none. */
internal suspend fun UndoOutcome.leftNames(fileRepository: FileRepository): String? = left.takeIf { it.isNotEmpty() }
    ?.map { fileRepository.getDisplayName(it.toUri()).getOrNull()?.removeSuffix(".md") ?: "?" }
    ?.joinToString(", ")

/** True when it worked; otherwise says why nothing was written. */
private suspend fun report(result: UndoResult, snackbarHostState: SnackbarHostState, resources: Resources): Boolean {
    if (result == UndoResult.DONE) return true
    snackbarHostState.showSnackbar(
        resources.getString(if (result == UndoResult.CHANGED) R.string.undo_changed else R.string.undo_failed),
    )
    return false
}

fun undoMessage(kind: UndoKind): Int = when (kind) {
    UndoKind.CHECK -> R.string.undo_checked
    UndoKind.UNCHECK -> R.string.undo_unchecked
    UndoKind.EDIT -> R.string.undo_edited
    UndoKind.DELETE -> R.string.undo_deleted
    UndoKind.MOVE -> R.string.undo_moved
    UndoKind.SNOOZE -> R.string.undo_snoozed
    UndoKind.CANCEL -> R.string.undo_cancelled
    UndoKind.SKIP -> R.string.undo_skipped
}

/** The task's text without tags, short enough for one line. */
fun shortLabel(text: String): String {
    val plain = text.replace(Regex("""(?<![\p{L}\p{N}_])#[\p{L}\p{N}_/\-]+"""), "").replace(Regex("""\s+"""), " ").trim()
        .ifEmpty { text.trim() }
    return if (plain.length > 40) plain.take(39).trimEnd() + "…" else plain
}
