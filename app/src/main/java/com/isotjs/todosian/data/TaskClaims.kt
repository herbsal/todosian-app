package com.isotjs.todosian.data

import android.net.Uri
import com.isotjs.todosian.TodosianApplication
import com.isotjs.todosian.data.undo.UndoKind
import com.isotjs.todosian.data.undo.recordUndo
import com.isotjs.todosian.utils.ClaimMode
import com.isotjs.todosian.utils.ClaimOutcome
import com.isotjs.todosian.utils.People

/** Takes tasks over outside the app's own screens: each is looked up again in the note as it is now. */
class TaskClaims(private val app: TodosianApplication) {
    private val fileRepository get() = app.fileRepository
    private val markers get() = app.appSettingsRepository.current.toTaskMarkers()

    /** Null when the note could not be read or written. */
    suspend fun claim(note: Uri, text: String, mode: ClaimMode): ClaimOutcome? {
        val definitions = fileRepository.getTagDefinitions(note)
        var outcome: ClaimOutcome? = null
        val written = recordUndo(UndoKind.EDIT, People.without(text, definitions)) {
            fileRepository.updateLines(note) { lines ->
                People.claimIn(lines, text, definitions, mode, markers).also { outcome = it }
                    .let { (it as? ClaimOutcome.Taken)?.lines }
            }
        }
        return outcome.takeIf { written.isSuccess }
    }

    /** Takes over several tasks of a note as one action; returns how many are mine now. */
    suspend fun claimAll(note: Uri, texts: List<String>, mode: ClaimMode, label: String): Int {
        val definitions = fileRepository.getTagDefinitions(note)
        var done = 0
        val written = recordUndo(UndoKind.EDIT, { label }, isBatch = true) {
            fileRepository.updateLines(note) { lines ->
                done = 0
                texts.fold(lines) { current, text ->
                    when (val outcome = People.claimIn(current, text, definitions, mode, markers)) {
                        is ClaimOutcome.Taken -> outcome.lines.also { done++ }
                        ClaimOutcome.Mine -> current.also { done++ }
                        else -> current
                    }
                }.takeIf { it != lines }
            }
        }
        return if (written.isSuccess) done else 0
    }

    /** Whether the task is as it was before [ClaimOutcome.Taken] again. */
    suspend fun undo(note: Uri, before: String, after: String): Boolean =
        recordUndo(UndoKind.EDIT, before) {
            fileRepository.updateLines(note) { lines -> People.unclaim(lines, before, after, markers) }
        }.getOrNull() != null
}
