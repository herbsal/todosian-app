package com.isotjs.todosian.utils

/**
 * The person using this device, as chosen in the settings. Kept with all tags and the name, so the
 * same person is found in every vault, also where the first tag or only the name is the same.
 */
data class Me(val label: String, val tags: List<String>) {
    fun termIn(definitions: TagDefinitions): TagTerm? =
        definitions.people.firstOrNull { person -> tags.any(person::matches) }
            ?: definitions.people.firstOrNull { it.label.equals(label, ignoreCase = true) }

    fun encode(): String = (listOf(label) + tags).joinToString(SEPARATOR)

    companion object {
        private const val SEPARATOR = "\u001F"

        fun of(term: TagTerm): Me = Me(term.label, term.tags)

        fun decode(value: String?): Me? {
            val parts = value?.split(SEPARATOR)?.filter { it.isNotEmpty() } ?: return null
            return if (parts.size < 2) null else Me(parts[0], parts.drop(1))
        }
    }
}

/** What "I'll take it" does about people already set on the task. */
enum class ClaimMode { ASK, REPLACE, JOIN }

/** What became of "I'll take it" for one task. */
sealed interface ClaimOutcome {
    /** [lines] with the task taken over; its text was [before] and is [after] now. */
    data class Taken(val lines: List<String>, val before: String, val after: String) : ClaimOutcome

    /** Others are on the task already: replace them or join them? */
    data class Ask(val others: List<TagTerm>) : ClaimOutcome

    /** The task is mine already. */
    data object Mine : ClaimOutcome

    /** The task was reworded, done or removed since. */
    data object Gone : ClaimOutcome
}

/** Who tasks belong to: people are the tags of the tag note's person groups ([TagGroup.isPerson]). */
object People {
    /**
     * [definitions] knowing who uses this device. With [recognize] "wer ich" (the group's name and
     * "ich" or "me") sets that person's tag, like "wer Michael" does.
     */
    fun withMe(definitions: TagDefinitions, me: Me?, recognize: Boolean): TagDefinitions {
        val term = me?.termIn(definitions) ?: return definitions
        if (!recognize) return definitions.copy(me = term)
        var known = term
        val groups = definitions.groups.map { group ->
            if (!group.isPerson || term !in group.terms) return@map group
            val names = listOfNotNull(group.name?.trim()?.takeIf { it.isNotEmpty() }, "wer", "who").distinctBy { it.lowercase() }
            known = term.copy(words = (term.words + names.flatMap { listOf("$it ich", "$it me") }).distinctBy { it.lowercase() })
            group.copy(terms = group.terms.map { if (it == term) known else it })
        }
        return TagDefinitions(groups, known)
    }

    /** The people set in [text]. */
    fun assigned(text: String, definitions: TagDefinitions): List<TagTerm> {
        val tags = TagText.tagsIn(text)
        return if (tags.isEmpty()) emptyList() else definitions.people.filter { person -> tags.any(person::matches) }
    }

    /** [text] without its people, so assigning a task does not make it another one. */
    fun without(text: String, definitions: TagDefinitions): String =
        assigned(text, definitions).fold(text) { acc, person -> TagText.toggle(acc, TagGroup(null, listOf(person)), person) }
            .replace(Regex("""\s+"""), " ").trim()

    /** The change that puts me on a task, in place of everyone else with [replace]; null without a "me". */
    fun claim(definitions: TagDefinitions, replace: Boolean): BatchChange.Tags? {
        val me = definitions.me ?: return null
        val group = definitions.groups.firstOrNull { it.isPerson && me in it.terms } ?: return null
        return BatchChange.Tags(add = listOf(group to me), remove = if (replace) definitions.people - me else emptyList())
    }

    /**
     * Puts me on the open task [text]. It is also found when only its people were changed since,
     * e.g. because someone else was quicker.
     */
    fun claimIn(
        lines: List<String>,
        text: String,
        definitions: TagDefinitions,
        mode: ClaimMode,
        markers: TaskMarkers = TaskMarkers.Default,
    ): ClaimOutcome {
        val change = claim(definitions, replace = mode == ClaimMode.REPLACE) ?: return ClaimOutcome.Gone
        val open = MarkdownParser.parse(lines, markers).filter { !it.isDone }
        val todo = open.firstOrNull { it.text == text }
            ?: without(text, definitions).let { wanted -> open.firstOrNull { without(it.text, definitions) == wanted } }
            ?: return ClaimOutcome.Gone
        val (mine, others) = assigned(todo.text, definitions).partition { it == definitions.me }
        if (mine.isNotEmpty() && (others.isEmpty() || mode != ClaimMode.REPLACE)) return ClaimOutcome.Mine
        if (others.isNotEmpty() && mode == ClaimMode.ASK) return ClaimOutcome.Ask(others)
        val after = BatchEdit.withTags(todo.text, change)
        val written = MarkdownParser.tryEditTodoText(lines, todo.lineIndex, after, markers) ?: return ClaimOutcome.Gone
        return ClaimOutcome.Taken(written, todo.text, after)
    }

    /** Takes [ClaimOutcome.Taken] back; null when the task was changed since. */
    fun unclaim(lines: List<String>, before: String, after: String, markers: TaskMarkers = TaskMarkers.Default): List<String>? {
        val line = MarkdownParser.locateOpenTodo(lines, after, markers = markers) ?: return null
        return MarkdownParser.tryEditTodoText(lines, line, before, markers)
    }

    /** The tag for a new person called [name], in the style of the group's other tags. */
    fun tagFor(name: String, group: TagGroup?): String? {
        val slug = name.trim().lowercase()
            .replace("ä", "ae").replace("ö", "oe").replace("ü", "ue").replace("ß", "ss")
            .replace(Regex("""\s+"""), "-").replace(Regex("""[^\p{L}\p{N}_\-]"""), "").trim('-')
        if (slug.none { it.isLetter() }) return null
        val sample = group?.terms?.firstOrNull()?.primaryTag
        val prefix = when {
            sample == null -> "#person/"
            '/' in sample -> sample.substringBeforeLast('/') + "/"
            else -> "#"
        }
        return prefix + slug
    }

    /**
     * Adds a person to the tag note's [lines], in its person group or a new one called [groupName].
     * Returns the lines and the person; null when the name gives no tag or is taken.
     */
    fun add(lines: List<String>, name: String, groupName: String): Pair<List<String>, TagTerm>? {
        val definitions = TagDefinitionParser.parse(lines)
        val label = name.trim().replace(Regex("""[:"#\n]"""), "")
        if (definitions.people.any { it.label.equals(label, ignoreCase = true) }) return null
        fun personGroup(note: TagNote) = note.groups.firstOrNull { TagGroup.fromHeading(it.name, emptyList()).isPerson }
        var current = lines
        var note = TagDefinitionParser.parseNote(current)
        if (personGroup(note) == null) {
            current = TagNoteEdits.addGroup(current, "${TagGroup.PERSON_ICON} $groupName")
            note = TagDefinitionParser.parseNote(current)
        }
        val group = personGroup(note) ?: return null
        val tag = tagFor(label, TagGroup(group.name, group.terms.map { it.term })) ?: return null
        if (definitions.termFor(tag) != null) return null
        val term = TagTerm(label, listOf(tag))
        return TagNoteEdits.addTerm(current, note, group, term)?.let { it to term }
    }
}
