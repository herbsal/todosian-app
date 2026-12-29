package com.isotjs.todosian.utils

import com.isotjs.todosian.data.model.Todo

/** Typical steps for a kind of task, offered for tasks whose text holds [name] or one of [words]. */
data class SubtaskTemplate(val name: String, val words: List<String> = emptyList(), val steps: List<String> = emptyList())

/**
 * The templates note (`Todosian/Templates.md`). Each heading is a template, words behind a colon
 * find it too, and the list below holds its steps:
 *
 *     ## Party: birthday, celebration
 *     - Invite guests
 *     - Order drinks
 */
object SubtaskTemplates {
    private val headingRegex = Regex("""^\s{0,3}#{2,6}\s+(.+?)\s*#*\s*$""")
    private val anyHeadingRegex = Regex("""^\s{0,3}#{1,6}\s.*$""")
    private val itemRegex = Regex("""^\s*(?:[-*+]|\d+[.)])\s+(?:\[.]\s+)?(\S.*)$""")

    private data class Section(val template: SubtaskTemplate, val heading: Int, val items: List<Int>)

    fun parse(lines: List<String>): List<SubtaskTemplate> = sections(lines).map { it.template }

    private fun sections(lines: List<String>): List<Section> {
        val result = mutableListOf<Section>()
        var heading: Int? = null
        var items = mutableListOf<Int>()
        var inCode = false

        fun flush() {
            val at = heading ?: return
            val title = headingRegex.matchEntire(lines[at])?.groupValues?.get(1).orEmpty()
            val words = title.substringAfter(':', "").split(',').map { it.trim() }.filter { it.isNotEmpty() }
            val steps = items.map { itemRegex.matchEntire(lines[it])!!.groupValues[1].trim() }
            result += Section(SubtaskTemplate(title.substringBefore(':').trim(), words, steps), at, items)
        }

        lines.forEachIndexed { index, line ->
            when {
                line.trimStart().startsWith("```") -> inCode = !inCode
                inCode -> Unit
                anyHeadingRegex.matches(line) -> {
                    flush()
                    heading = index.takeIf { headingRegex.matches(line) }
                    items = mutableListOf()
                }
                heading != null && itemRegex.matches(line) -> items += index
            }
        }
        flush()
        return result
    }

    private fun headingOf(template: SubtaskTemplate): String {
        // A colon or line break in the name would be read as the start of the words.
        val name = template.name.replace(Regex("""\s*[:\r\n]+\s*"""), " ").trim()
        return "## $name" + if (template.words.isEmpty()) "" else template.words.joinToString(", ", prefix = ": ")
    }

    /**
     * [lines] with [template] added, or in place of [old]. Free text of the note stays. Null when
     * [old] is no longer there as it was read.
     */
    fun put(lines: List<String>, old: SubtaskTemplate?, template: SubtaskTemplate): List<String>? {
        val items = template.steps.map { "- $it" }
        if (old == null) return NoteLines.append(lines, listOf(headingOf(template)) + items)
        val section = sections(lines).firstOrNull { it.template == old } ?: return null
        val first = section.items.firstOrNull() ?: (section.heading + 1)
        val gone = section.items.toSet()
        return buildList {
            (0..lines.size).forEach { index ->
                if (index == first) addAll(items)
                if (index == lines.size || index in gone) return@forEach
                add(if (index == section.heading) headingOf(template) else lines[index])
            }
        }
    }

    fun remove(lines: List<String>, template: SubtaskTemplate): List<String>? {
        val section = sections(lines).firstOrNull { it.template == template } ?: return null
        val gone = section.items.toSet() + section.heading
        return lines.filterIndexed { index, _ -> index !in gone }
    }
}

/** Where suggestions come from: the tasks of the vault and its templates. */
data class SubtaskSources(val history: List<TaskTree> = emptyList(), val templates: List<SubtaskTemplate> = emptyList())

/** Steps offered together; [source] is the finished task or the template they come from. */
data class SubtaskSuggestion(val source: String, val isTemplate: Boolean, val steps: List<String>)

/** Finds steps for a task without any AI: from finished tasks of the user that read alike, and from templates. */
object SubtaskSuggestions {
    private const val MAX_SOURCES = 3
    private const val MAX_STEPS = 10

    /** How much of the longer title the two must share. */
    private const val MIN_SHARED = 0.5

    /** Letters a word may have more than a template's to still be the same one ("Reise", "Reisen"). */
    private const val MAX_ENDING = 2
    private const val MIN_COMPOUND = 4

    private val wordRegex = Regex("""[\p{L}\p{N}]+""")
    private val tagRegex = Regex("""(?<![\p{L}\p{N}_])#[\p{L}\p{N}_/\-]+""")
    private val blockIdRegex = Regex("""\s\^[A-Za-z0-9-]+\s*$""")

    // Words that say nothing about what kind of task it is.
    private val fillers = setOf(
        "der", "die", "das", "den", "dem", "des", "ein", "eine", "einen", "einem", "einer", "und", "oder", "für", "mit", "von", "vom",
        "zum", "zur", "bei", "beim", "auf", "aus", "nach", "vor", "bis", "ins", "im", "in", "am", "an", "zu", "neu", "neue", "neuen", "neues",
        "machen", "planen", "vorbereiten", "organisieren", "erledigen", "kaufen", "besorgen", "bestellen", "suchen", "holen",
        "the", "a", "an", "and", "or", "for", "with", "from", "to", "of", "on", "at", "in", "new", "my",
        "make", "plan", "prepare", "organize", "organise", "do", "get", "buy", "order", "find",
    )

    fun find(title: String, sources: SubtaskSources, existing: List<String>): List<SubtaskSuggestion> {
        val words = wordsOf(title)
        if (words.isEmpty()) return emptyList()
        val seen = (existing + title).mapTo(HashSet(), ::keyOf)
        val templates = sources.templates
            .filter { template -> (template.words + template.name).any { isAbout(words, it) } }
            .map { SubtaskSuggestion(it.name, isTemplate = true, steps = it.steps) }
        return (fromHistory(words, sources.history) + templates).mapNotNull { suggestion ->
            val steps = suggestion.steps.filter { plain(it).isNotEmpty() && seen.add(keyOf(it)) }.take(MAX_STEPS)
            suggestion.copy(steps = steps).takeIf { steps.isNotEmpty() }
        }.take(MAX_SOURCES)
    }

    private fun fromHistory(words: List<String>, history: List<TaskTree>): List<SubtaskSuggestion> =
        history.flatMap { tree -> tree.todos.filter { it.isDone && !it.isCancelled && tree.childrenOf(it).size > 1 }.map { tree to it } }
            .mapNotNull { (tree, todo) ->
                val other = wordsOf(todo.text)
                val shared = words.count { word -> other.any { sameWord(word, it) } }
                val part = shared.toDouble() / maxOf(words.size, other.size)
                if (part < MIN_SHARED) null else Triple(part, todo, tree)
            }
            .sortedWith(
                compareByDescending<Triple<Double, Todo, TaskTree>> { (part) -> part }
                    .thenByDescending { (_, todo) -> todo.completionDate.orEmpty() },
            )
            // A repeated task was done many times with the same steps.
            .distinctBy { keyOf(it.second.text) }
            .map { (_, todo, tree) ->
                SubtaskSuggestion(plain(todo.text), isTemplate = false, steps = tree.childrenOf(todo).map { plain(it.text) })
            }

    private fun wordsOf(text: String): List<String> {
        val all = wordRegex.findAll(plain(text).lowercase()).map { it.value }.filter { word -> word.any { it.isLetter() } }.distinct().toList()
        return all.filter { it !in fillers && it.length > 2 }
    }

    /** One of [words] is [phrase], or all of its words are among them. */
    private fun isAbout(words: List<String>, phrase: String): Boolean {
        val wanted = wordRegex.findAll(phrase.lowercase()).map { it.value }.toList()
        return wanted.isNotEmpty() && wanted.all { want ->
            words.any { word -> sameWord(word, want) || isKindOf(word, want) }
        }
    }

    /** "gartenfest" is about "fest": in German the last part of a compound says what it is. */
    private fun isKindOf(word: String, want: String): Boolean = want.length >= MIN_COMPOUND && word.endsWith(want)

    private fun sameWord(a: String, b: String): Boolean {
        val (short, long) = if (a.length <= b.length) a to b else b to a
        return short == long || (short.length >= MIN_COMPOUND && long.startsWith(short) && long.length - short.length <= MAX_ENDING)
    }

    /** The words of a task alone: its tags belong to the time and the people of back then. */
    private fun plain(text: String): String =
        text.replace(blockIdRegex, "").replace(tagRegex, "").replace(Regex("""\s{2,}"""), " ").trim()

    private fun keyOf(text: String): String = plain(text).lowercase().trimEnd('.', '!')
}
