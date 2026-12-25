package com.isotjs.todosian.utils.ai

/**
 * What a task was before each AI cleanup (its whole text, with tags and date), to go back to it. It does not
 * matter whether the text was edited since: what [undo] replaces is kept in [redo], so no words
 * are lost either way.
 */
data class AiTextHistory<T : Any>(val before: List<T> = emptyList(), val redo: T? = null) {
    val canUndo: Boolean get() = before.isNotEmpty()

    /** A cleanup turned [original] into another text. */
    fun cleaned(original: T): AiTextHistory<T> = AiTextHistory(before + original)

    /** The text before the last cleanup and the history after going back to it; [current] is what it replaces. */
    fun undo(current: T): Pair<T, AiTextHistory<T>>? =
        before.lastOrNull()?.let { it to AiTextHistory(before.dropLast(1), redo = current) }

    /** The text the last [undo] replaced and the history after bringing it back. */
    fun redo(current: T): Pair<T, AiTextHistory<T>>? =
        redo?.let { it to AiTextHistory(before + current) }
}
