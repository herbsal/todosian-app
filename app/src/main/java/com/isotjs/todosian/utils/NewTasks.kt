package com.isotjs.todosian.utils

/** An open task as seen by the check for new tasks; [line] is the raw line in the note. */
data class SeenTask(val text: String, val line: String) {
    val key: String get() = NewTasks.keyOf(text)
}

/** A note in one look for new tasks; [open] is null when it could not be read. */
data class SeenNote(val key: String, val open: List<SeenTask>?)

/** What a look found: the task keys to remember per note, notes still [unread], and new tasks per note. */
data class NewTaskLook(
    val seen: Map<String, Set<String>>,
    val unread: Set<String>,
    val fresh: Map<String, List<SeenTask>>,
)

/**
 * Finds tasks that are new in a note since the last look, for the "New for you" notification.
 * A task counts by its text, so moving or rewording a date does not make it new. Lines that this
 * device wrote itself are never new: adding a task in the app does not notify its own author.
 */
object NewTasks {
    fun keyOf(text: String): String = hash(text.trim().lowercase())

    fun lineKey(line: String): String = hash(line.trim())

    /**
     * The tasks of [current] that were not in [previous]. [previous] null means the note is
     * looked at for the first time, so nothing is new yet. [ownLines] holds [lineKey]s.
     */
    fun detect(previous: Set<String>?, current: List<SeenTask>, ownLines: Set<String>): List<SeenTask> {
        if (previous == null) return emptyList()
        return current
            .filter { it.key !in previous && lineKey(it.line) !in ownLines }
            .distinctBy { it.key }
    }

    /**
     * Compares the notes of a vault with the last look. A note without [seen] tasks is a new note,
     * so all its tasks are new, unless the vault itself is looked at for the first time ([known]
     * false) or the note could not be read until now ([unread]). A task that left another note of
     * the vault in the same look was moved, not added.
     */
    fun look(
        notes: List<SeenNote>,
        seen: Map<String, Set<String>>,
        unread: Set<String>,
        known: Boolean,
        ownLines: Set<String>,
    ): NewTaskLook {
        val current = notes.mapNotNull { note -> note.open?.let { open -> note.key to open.mapTo(HashSet()) { it.key } } }.toMap()
        val moved = current.flatMapTo(HashSet()) { (key, tasks) -> seen[key].orEmpty() - tasks }
        val fresh = LinkedHashMap<String, List<SeenTask>>()
        notes.forEach { note ->
            val open = note.open ?: return@forEach
            val previous = seen[note.key] ?: if (known && note.key !in unread) emptySet() else null
            val added = detect(previous, open, ownLines).filter { it.key !in moved }
            if (added.isNotEmpty()) fresh[note.key] = added
        }
        val stillUnread = if (known) {
            unread - current.keys
        } else {
            notes.filter { it.open == null && it.key !in seen }.mapTo(HashSet()) { it.key }
        }
        return NewTaskLook(current, stillUnread, fresh)
    }

    private fun hash(value: String): String {
        var h = -0x340d631b7bdddcdbL
        for (ch in value) h = (h xor ch.code.toLong()) * 0x100000001b3L
        return java.lang.Long.toHexString(h)
    }
}
