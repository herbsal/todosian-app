package com.isotjs.todosian.utils

import com.isotjs.todosian.data.undo.UndoKind
import java.time.LocalDate

/** What can be done with an open task as a whole, other than ticking it off. */
sealed interface TaskAction {
    val undoKind: UndoKind

    /** Not needed any more, see [TaskCompletion.cancel]. */
    data class Cancel(val withSubtasks: Boolean) : TaskAction {
        override val undoKind get() = UndoKind.CANCEL
    }

    /** One time of a repeating task is left out, see [SkipRepetition]. */
    data object Skip : TaskAction {
        override val undoKind get() = UndoKind.SKIP
    }

    /** The lines after this action on the task at [lineIndex]; null when it does not apply there. */
    fun apply(
        lines: List<String>,
        lineIndex: Int,
        enableTasksPlugin: Boolean,
        markers: TaskMarkers = TaskMarkers.Default,
        today: LocalDate = LocalDate.now(),
    ): List<String>? = when (this) {
        is Cancel -> TaskCompletion.cancel(lines, lineIndex, enableTasksPlugin, withSubtasks, today, markers)
        Skip -> if (enableTasksPlugin) SkipRepetition.apply(lines, lineIndex, today, markers) else null
    }
}
