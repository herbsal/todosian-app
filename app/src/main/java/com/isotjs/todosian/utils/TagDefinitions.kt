package com.isotjs.todosian.utils

/**
 * One keyword with its synonyms, e.g. "Low energy" = `#energy/low`, `#energie/niedrig`.
 * The app writes [primaryTag]; every tag in [tags] counts as the same keyword when reading.
 * [words] are the user's own phrases that also set this keyword when a task is entered,
 * e.g. "dreißig Minuten" for `#30min`; they are written in quotes in the note.
 */
data class TagTerm(val label: String, val tags: List<String>, val words: List<String> = emptyList()) {
    val primaryTag: String get() = tags.first()

    fun matches(tag: String): Boolean = tags.any { it.equals(tag, ignoreCase = true) }
}

/**
 * Keywords under one heading of the keyword note. Only one keyword of a named group is set at a time,
 * except in person groups (see [isPerson]).
 * [icon] is a symbol written before the name in the heading, e.g. `## ⏱ Effort`; [name] is without it.
 */
data class TagGroup(val name: String?, val terms: List<TagTerm>, val icon: String? = null) {
    /**
     * A group of people (icon 👤 or a name like "Person"/"Wer"). A task may be assigned to several
     * people at once, so person groups are not exclusive.
     */
    val isPerson: Boolean
        get() = icon == PERSON_ICON || name?.lowercase()?.let { n -> PERSON_NAMES.any { n.contains(it) } } == true

    val exclusive: Boolean get() = name != null && !isPerson

    companion object {
        const val PERSON_ICON = "👤"
        val PERSON_NAMES = listOf("person", "wer", "who", "people", "leute", "zuständig")
        private val iconRegex = Regex("""^([^\p{L}\p{N}\s#][^\p{L}\p{N}\s]*)\s+(\S.*)$""")

        /** Splits a heading like `⏱ Aufwand` into name and icon. */
        fun fromHeading(heading: String?, terms: List<TagTerm>): TagGroup {
            val match = heading?.let { iconRegex.matchEntire(it.trim()) }
            return if (match != null) TagGroup(match.groupValues[2].trim(), terms, match.groupValues[1])
            else TagGroup(heading, terms)
        }
    }
}

/** The keywords a folder defines in its keyword note; [me] is the person using this device, if chosen. */
data class TagDefinitions(val groups: List<TagGroup>, val me: TagTerm? = null) {
    val isEmpty: Boolean get() = groups.all { it.terms.isEmpty() }

    /** Everyone a task can be assigned to. */
    val people: List<TagTerm> by lazy { groups.filter { it.isPerson }.flatMap { it.terms }.distinctBy { it.primaryTag.lowercase() } }

    fun termFor(tag: String): TagTerm? = groups.firstNotNullOfOrNull { group -> group.terms.firstOrNull { it.matches(tag) } }

    companion object {
        val EMPTY = TagDefinitions(emptyList())
    }
}

/**
 * Reads a keyword note:
 *
 * ```
 * ## Effort
 * - 5 minutes: #5min, #kurz
 * - 2 hours: #2h
 *
 * ## Energy
 * - Low: #energy/low, #energie/niedrig
 * ```
 *
 * A heading of level 2 or deeper starts a group; the `#` title does not. Each list item is one keyword: the text before `:` is its label, the
 * tags after it are synonyms, the first one is written by the app. Without a label the first tag
 * is used as label. Words in quotes after the tags are own recognition words:
 * `- 30 minutes: #30min "dreißig Minuten", "halbe Stunde"`. Lines without tags and code blocks are ignored.
 */
object TagDefinitionParser {
    private val headingRegex = Regex("""^\s{0,3}(#{1,6})\s+(.+?)\s*#*\s*$""")
    private val itemRegex = Regex("""^\s*(?:[-*+]|\d+[.)])\s+(.*)$""")
    private val tagRegex = Regex("""(?<![\p{L}\p{N}_])#([\p{L}\p{N}_/\-]*[\p{L}_/\-][\p{L}\p{N}_/\-]*)""")
    // `|` and "oder"/"or" separate the alternatives of a saved view.
    private val separatorRegex = Regex("""[,;\s|]|(?<![\p{L}])(?:oder|or)(?![\p{L}])""", RegexOption.IGNORE_CASE)
    private val wordRegex = Regex(""""([^"]*)"|„([^“”"]*)[“”"]|“([^”"]*)”""")

    fun parse(lines: List<String>): TagDefinitions = parseNote(lines).definitions

    /**
     * Reads the note with the line of every heading and keyword, and the lines it did not understand.
     * With [folderTokens] (the views note) `folder "Path"` counts too, so a line may have no tag.
     */
    fun parseNote(lines: List<String>, folderTokens: Boolean = false): TagNote {
        val groups = mutableListOf<TagNoteGroup>()
        val problems = mutableListOf<NoteProblem>()
        var currentName: String? = null
        var headingLine: Int? = null
        var currentTerms = mutableListOf<TagNoteTerm>()
        var inCode = false

        fun flush() {
            if (headingLine != null || currentTerms.isNotEmpty()) {
                groups.add(TagNoteGroup(currentName, headingLine, currentTerms.toList()))
            }
            currentTerms = mutableListOf()
        }

        lines.forEachIndexed { index, raw ->
            val line = raw.trimEnd()
            if (line.trimStart().startsWith("```") || line.trimStart().startsWith("~~~")) {
                inCode = !inCode
                return@forEachIndexed
            }
            if (inCode) return@forEachIndexed

            val heading = headingRegex.matchEntire(line)
            if (heading != null) {
                flush()
                // The note's title (`# ...`) is not a group; keywords below it stay ungrouped.
                currentName = if (heading.groupValues[1].length == 1) null else heading.groupValues[2].trim().ifEmpty { null }
                headingLine = index
                return@forEachIndexed
            }

            val item = itemRegex.matchEntire(line)?.groupValues?.get(1) ?: return@forEachIndexed
            if (item.startsWith("[")) return@forEachIndexed // a task, not a keyword
            val colon = item.indexOf(':')
            val labelPart = if (colon >= 0) item.substring(0, colon).trim() else ""
            val fullRest = if (colon >= 0) item.substring(colon + 1) else item
            val hasFolder = folderTokens && SavedViews.foldersOf(fullRest).isNotEmpty()
            val rest = if (folderTokens) SavedViews.folderTokenRegex.replace(fullRest, " ") else fullRest
            val words = TagWords.clean(wordRegex.findAll(rest).map { m -> m.groupValues.drop(1).firstOrNull { it.isNotEmpty() }.orEmpty() }.toList())
            val tagPart = wordRegex.replace(rest, " ")
            val tags = tagRegex.findAll(tagPart).map { "#" + it.groupValues[1].trimEnd('/') }.distinctBy { it.lowercase() }.toList()
            if (tags.isEmpty() && !hasFolder) {
                problems.add(NoteProblem(index, raw, NoteProblemKind.NO_TAG))
                return@forEachIndexed
            }
            if (tagRegex.replace(tagPart, "").replace(separatorRegex, "").isNotEmpty()) {
                problems.add(NoteProblem(index, raw, NoteProblemKind.UNKNOWN_TEXT))
            }
            val label = labelPart.takeIf { it.isNotEmpty() && !it.startsWith("#") }
                ?: tags.firstOrNull()?.removePrefix("#")
                ?: SavedViews.foldersOf(fullRest).first().substringAfterLast('/')
            currentTerms.add(TagNoteTerm(TagTerm(label, tags, words), index))
        }
        flush()
        return TagNote(lines, groups, problems)
    }
}

/** A keyword and the index of its line in the note. */
data class TagNoteTerm(val term: TagTerm, val line: Int)

/** A heading of the note (or the part before the first heading) with its keywords. */
data class TagNoteGroup(val name: String?, val headingLine: Int?, val terms: List<TagNoteTerm>) {
    /** The line after which a new keyword of this group goes, or null when there is none. */
    val lastLine: Int? get() = terms.lastOrNull()?.line ?: headingLine
}

/** A keyword note as read: its lines, groups with line numbers, and lines with wrong syntax. */
data class TagNote(val lines: List<String>, val groups: List<TagNoteGroup>, val problems: List<NoteProblem>) {
    val definitions: TagDefinitions
        get() = TagDefinitions(groups.filter { it.terms.isNotEmpty() }.map { group -> TagGroup.fromHeading(group.name, group.terms.map { it.term }) })

    /** Groups the editor shows: named groups, and ungrouped keywords when there are any. */
    val editableGroups: List<TagNoteGroup> get() = groups.filter { it.name != null || it.terms.isNotEmpty() }
}

/** A task's text parted by [TagText.split]. */
data class TagSplit(val words: String, val tags: List<String>, val cursor: Int)

/** Reading and setting keywords in a todo's text. */
object TagText {
    private val tagRegex = Regex("""(?<![\p{L}\p{N}_])#[\p{L}\p{N}_/\-]+""")

    fun tagsIn(text: String): List<String> = tagRegex.findAll(text).map { it.value }.toList()

    fun hasTerm(text: String, term: TagTerm): Boolean = tagsIn(text).any { term.matches(it) }

    /**
     * Sets or clears [term] in [text]. Setting appends its primary tag and, in a named group,
     * removes the group's other keywords. Clearing removes every synonym of [term].
     */
    fun toggle(text: String, group: TagGroup, term: TagTerm): String {
        if (hasTerm(text, term)) return tidy(removeTags(text, term.tags))
        var result = text
        if (group.exclusive) {
            group.terms.filter { it != term }.forEach { other -> result = removeTags(result, other.tags) }
        }
        result = tidy(result)
        return if (result.isEmpty()) term.primaryTag else "$result ${term.primaryTag}"
    }

    /**
     * [text] parted into its words and the keywords of [definitions] set in it, so a task's tags
     * can show as chips beside its words: "Zahnarzt #5min anrufen" is "Zahnarzt anrufen" and
     * `#5min`. Other tags stay in the words. [cursor] in [text] is moved along into the words.
     */
    fun split(text: String, cursor: Int, definitions: TagDefinitions): TagSplit {
        var words = text
        var c = cursor.coerceIn(0, text.length)
        val found = tagRegex.findAll(text).filter { definitions.termFor(it.value) != null }.toList()
        found.asReversed().forEach { m ->
            var start = m.range.first
            var end = m.range.last + 1
            // One space goes with the tag: the one before it, else the one after it.
            if (start > 0 && words[start - 1] == ' ') start-- else if (end < words.length && words[end] == ' ') end++
            words = words.removeRange(start, end)
            if (c >= end) c -= end - start else if (c > start) c = start
        }
        return TagSplit(words, found.map { it.value }, c.coerceIn(0, words.length))
    }

    /** The task text of [words] with [tags] after them; a cursor in [words] stays valid in it. */
    fun join(words: String, tags: List<String>): String {
        if (tags.isEmpty()) return words
        val gap = if (words.isEmpty() || words.endsWith(' ')) "" else " "
        return words + gap + tags.joinToString(" ")
    }

    /**
     * [text] with its words changed from [from] to [to], while its [tags] of [definitions] stay where
     * they are. Where that is not possible, e.g. as the words around a tag are gone, they go to the end.
     */
    fun withWords(text: String, from: String, to: String, tags: List<String>, definitions: TagDefinitions): String {
        if (from == to) return text
        val atEnd = join(to, tags)
        // The places of the words' characters in the text; a tag and its space belong to no word.
        val split = split(text, 0, definitions)
        if (split.words != from || split.tags != tags) return atEnd
        val places = placesOfWords(text, definitions)
        val start = from.commonPrefixWith(to).length
        val end = from.commonSuffixWith(to).length.coerceAtMost(minOf(from.length, to.length) - start)
        val removed = places.subList(start, from.length - end).toSet()
        val at = when {
            start > 0 -> places[start - 1] + 1
            from.isNotEmpty() -> places[0]
            else -> return atEnd
        }
        val result = buildString {
            text.forEachIndexed { index, char ->
                if (index == at) append(to, start, to.length - end)
                if (index !in removed) append(char)
            }
            if (at == text.length) append(to, start, to.length - end)
        }
        val check = split(result, 0, definitions)
        return if (check.words == to && check.tags == tags) result else atEnd
    }

    /** For each character of the words [split] gives, its index in [text]. */
    private fun placesOfWords(text: String, definitions: TagDefinitions): List<Int> {
        val places = text.indices.toMutableList()
        tagRegex.findAll(text).filter { definitions.termFor(it.value) != null }.toList().asReversed().forEach { m ->
            var start = m.range.first
            var end = m.range.last + 1
            if (start > 0 && text[places[start - 1]] == ' ') start-- else if (end < places.size && text[places[end]] == ' ') end++
            places.subList(start, end).clear()
        }
        return places
    }

    private fun removeTags(text: String, tags: List<String>): String =
        tags.fold(text) { acc, tag ->
            Regex("""(^|\s)${Regex.escape(tag)}(?=\s|$)""", RegexOption.IGNORE_CASE).replace(acc, "$1")
        }

    private fun tidy(text: String): String = text.replace(Regex("""[ \t]{2,}"""), " ").trim()
}

/**
 * Line edits on a keyword note for the in-app editor. Each returns the new lines, or null when
 * the line to change is no longer in the note; everything else in the note stays unchanged.
 */
object TagNoteEdits {
    private val headingHashesRegex = Regex("""^(\s{0,3}#{1,6})\s""")
    private val titleRegex = Regex("""^\s{0,3}#\s+\S.*$""")

    fun termLine(term: TagTerm): String {
        val words = TagWords.clean(term.words)
        val suffix = if (words.isEmpty()) "" else " " + words.joinToString(", ") { "\"$it\"" }
        return "- ${term.label}: ${term.tags.joinToString(", ")}$suffix"
    }

    fun addTerm(lines: List<String>, note: TagNote, group: TagNoteGroup?, term: TagTerm): List<String>? =
        addLine(lines, note, group, termLine(term))

    /** Adds [line] (a list item) after the last keyword of [group], or below the note's title. */
    fun addLine(lines: List<String>, note: TagNote, group: TagNoteGroup?, line: String): List<String>? {
        val anchor = group?.lastLine
        if (anchor != null) return NoteLines.insertAfter(lines, anchor, note.lines[anchor], listOf(line))
        // No ungrouped keywords yet: put the first one right below the title, or at the top.
        val title = lines.indexOfFirst { titleRegex.matches(it) }
        if (title >= 0) return lines.take(title + 1) + line + lines.drop(title + 1)
        return listOf(line) + lines
    }

    fun replaceTerm(lines: List<String>, note: TagNote, term: TagNoteTerm, updated: TagTerm): List<String>? =
        replaceLine(lines, note, term, termLine(updated))

    /** Replaces the line of [term] with [line], keeping its indentation and list marker. */
    fun replaceLine(lines: List<String>, note: TagNote, term: TagNoteTerm, line: String): List<String>? {
        val original = note.lines[term.line]
        return NoteLines.replace(lines, term.line, original, NoteLines.withItemPrefix(original, line.removePrefix("- ")))
    }

    /**
     * A copy of [group] with all its keywords, added at the end of the note under [name].
     * The copy keeps the tags, so the user changes them after.
     */
    fun duplicateGroup(lines: List<String>, group: TagNoteGroup, name: String): List<String> =
        NoteLines.append(lines, listOf("## $name") + group.terms.map { termLine(it.term) })

    fun removeTerm(lines: List<String>, note: TagNote, term: TagNoteTerm): List<String>? =
        NoteLines.remove(lines, listOf(term.line to note.lines[term.line]))

    fun addGroup(lines: List<String>, name: String): List<String> = NoteLines.append(lines, listOf("## $name"))

    fun renameGroup(lines: List<String>, note: TagNote, group: TagNoteGroup, name: String): List<String>? {
        val line = group.headingLine ?: return null
        val original = note.lines[line]
        val hashes = headingHashesRegex.find(original)?.groupValues?.get(1) ?: "##"
        return NoteLines.replace(lines, line, original, "$hashes $name")
    }

    /** Removes the group's heading and its keyword lines; other text below the heading stays. */
    fun removeGroup(lines: List<String>, note: TagNote, group: TagNoteGroup): List<String>? {
        val targets = listOfNotNull(group.headingLine) + group.terms.map { it.line }
        return NoteLines.remove(lines, targets.map { it to note.lines[it] })
    }

    /**
     * Moves [group] with everything below its heading past the next group, or the one before with
     * [down] false. Null when there is none, or when the note is no longer as it was read: then the
     * place of the group is not sure.
     */
    fun moveGroup(lines: List<String>, note: TagNote, group: TagNoteGroup, down: Boolean): List<String>? {
        if (lines != note.lines) return null
        val index = note.groups.indexOf(group)
        val first = note.groups.getOrNull(if (down) index else index - 1)?.takeIf { it.name != null }?.headingLine ?: return null
        val second = note.groups.getOrNull(if (down) index + 1 else index)?.takeIf { it.name != null }?.headingLine ?: return null
        val end = note.groups.mapNotNull { it.headingLine }.filter { it > second }.minOrNull() ?: lines.size
        val (upper, upperGap) = withoutBlankEnd(lines.subList(first, second))
        val (lower, lowerGap) = withoutBlankEnd(lines.subList(second, end))
        // The blank lines stay where they are, so the last group of the note does not get stuck to the next.
        return lines.take(first) + lower + upperGap + upper + lowerGap + lines.drop(end)
    }

    /** Moves [term] past the next keyword of its [group], or the one before; null as for [moveGroup]. */
    fun moveTerm(lines: List<String>, note: TagNote, group: TagNoteGroup, term: TagNoteTerm, down: Boolean): List<String>? {
        if (lines != note.lines) return null
        val index = group.terms.indexOf(term)
        if (index < 0) return null
        val other = group.terms.getOrNull(if (down) index + 1 else index - 1) ?: return null
        return lines.toMutableList().apply {
            set(term.line, lines[other.line])
            set(other.line, lines[term.line])
        }
    }

    private fun withoutBlankEnd(block: List<String>): Pair<List<String>, List<String>> {
        val size = block.indexOfLast { it.isNotBlank() } + 1
        return block.take(size) to block.drop(size)
    }

    /** Normalizes user input like `kurz, #5min  quick` to `#kurz`, `#5min`, `#quick`. */
    fun parseTagInput(input: String): List<String> =
        input.split(',', ' ', ';', '\n')
            .map { it.trim().trimStart('#') }
            .filter { it.isNotEmpty() }
            .map { "#" + it.replace(Regex("""[^\p{L}\p{N}_/\-]"""), "") }
            .filter { it.length > 1 && it.drop(1).any { c -> !c.isDigit() } }
            .distinctBy { it.lowercase() }
}

/** Own recognition words of a keyword, as typed in the editor: "dreißig Minuten, halbe Stunde". */
object TagWords {
    fun parseInput(input: String): List<String> = clean(input.split(',', ';', '\n'))

    fun clean(words: List<String>): List<String> =
        words.map { it.replace(Regex("""["„“”]"""), "").replace(Regex("""\s+"""), " ").trim() }
            .filter { it.length >= 2 }
            .distinctBy { it.lowercase() }
}
