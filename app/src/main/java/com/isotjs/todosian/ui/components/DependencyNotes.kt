package com.isotjs.todosian.ui.components

import android.content.res.Resources
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.platform.LocalResources
import com.isotjs.todosian.R
import com.isotjs.todosian.data.FileRepository
import com.isotjs.todosian.data.model.Todo
import com.isotjs.todosian.utils.CalendarAgenda
import com.isotjs.todosian.utils.Dependencies
import com.isotjs.todosian.utils.LinkedTask
import java.time.LocalDate
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import com.isotjs.todosian.data.model.linked
import com.isotjs.todosian.data.settings.AppSettings
import com.isotjs.todosian.utils.TaskTree

/** Which tasks of the lists on screen wait for others. */
val LocalDependencies = compositionLocalOf { Dependencies.NONE }

/** What a row says about waiting: what the task waits for, else how many tasks wait for it. */
@Composable
internal fun linkNote(blockers: List<LinkedTask>, waiters: Int): RowNote? {
    val resources = LocalResources.current
    return when {
        blockers.isNotEmpty() -> RowNote(waitsForText(resources, blockers.map { it.todo }))
        waiters > 0 -> RowNote(resources.getQuantityString(R.plurals.link_waiters, waiters, waiters))
        else -> null
    }
}

/** "waits for: Buy the shelf". */
internal fun waitsForText(resources: Resources, blockers: List<Todo>): String =
    resources.getString(R.string.link_waits_for, blockers.joinToString(", ") { shortLabel(it.text) })

/** "holds up: Put up the shelf, due today": why a task without a date of its own is in the daily focus. */
internal fun holdsUpText(resources: Resources, waiter: Todo, today: LocalDate = LocalDate.now()): String {
    val overdue = CalendarAgenda.dateOf(waiter)?.let { it < today } == true
    return resources.getString(if (overdue) R.string.link_holds_up_overdue else R.string.link_holds_up_today, shortLabel(waiter.text))
}

/**
 * The dependencies for a single list: its own tasks as [tree] holds them, those of the other lists
 * from the note index.
 */
@Composable
internal fun rememberDependencies(
    fileRepository: FileRepository,
    settings: AppSettings,
    listUri: Uri,
    vault: String?,
    tree: TaskTree,
): Dependencies {
    val tasksPlugin = settings.enableTasksPluginSupport
    val others by produceState(emptyList<LinkedTask>(), tree, vault, tasksPlugin) {
        value = if (!tasksPlugin || vault == null) emptyList() else {
            fileRepository.getIndexedCategories(settings.toTaskMarkers())
                .filter { it.uri != listUri && it.vault?.toString() == vault }
                .flatMap { category -> category.todos.map { category.linked(it) } }
        }
    }
    return remember(others, tree, vault, tasksPlugin) {
        if (!tasksPlugin) Dependencies.NONE else {
            Dependencies(others + tree.todos.map { LinkedTask(vault.orEmpty(), listUri.toString(), it) })
        }
    }
}
