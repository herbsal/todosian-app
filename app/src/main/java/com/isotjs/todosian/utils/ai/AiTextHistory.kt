package com.isotjs.todosian.utils.ai

/**
 * The whole texts of a task before each AI cleanup, tags included, to go back to them. It does not
 * matter whether the text was edited since: what [undo] replaces is kept in [redo], so no words
 * are lost either way.
 */
data class AiTextHistory(val before: List<String> = emptyList(), val redo: String? = null) {
    val canUndo: Boolean get() = before.isNotEmpty()

    /** A cleanup turned [original] into another text. */
    fun cleaned(original: String): AiTextHistory = AiTextHistory(before + original)

    /** The text before the last cleanup and the history after going back to it; [current] is what it replaces. */
    fun undo(current: String): Pair<String, AiTextHistory>? =
        before.lastOrNull()?.let { it to AiTextHistory(before.dropLast(1), redo = current) }

    /** The text the last [undo] replaced and the history after bringing it back. */
    fun redo(current: String): Pair<String, AiTextHistory>? =
        redo?.let { it to AiTextHistory(before + current) }
}
