package com.isotjs.todosian.utils.ai

import com.isotjs.todosian.utils.DecisionTasks
import com.isotjs.todosian.utils.PassOn
import com.isotjs.todosian.utils.SubtaskPlan
import com.isotjs.todosian.utils.SubtaskStep
import com.isotjs.todosian.utils.MarkdownParser
import com.isotjs.todosian.utils.TagDefinitions
import com.isotjs.todosian.utils.TagDisplay
import com.isotjs.todosian.utils.TagDisplaySettings
import com.isotjs.todosian.utils.TagGroup
import com.isotjs.todosian.utils.TagTerm

/**
 * The instruction for Gemini Nano to pick tags for tasks, and reading its answer. Only tags of the
 * tag note count; whatever else the model comes up with is dropped.
 */
object AiTagsPrompt {
    /** Tasks per question: more make a small model mix them up. */
    const val MAX_TASKS = 6
    private const val MAX_TERMS = 80
    private const val MAX_TITLE_LENGTH = 200
    private const val MAX_PER_OPEN_GROUP = 2

    private val spaces = Regex("""\s+""")
    private val numbered = Regex("""^\W*(\d+)\s*[:.)\-]\s*(.*)$""")
    private val separators = Regex("""[\s,;|]+""")

    /**
     * What can be picked for the tasks [texts] (words and tags): groups in which all of them have
     * their tag already are left out, and people unless they are named, as guessing them only disturbs.
     */
    fun groupsFor(texts: List<String>, definitions: TagDefinitions): List<TagGroup> {
        var room = MAX_TERMS
        return definitions.groups.mapNotNull { group ->
            val terms = group.terms.filter { term ->
                !term.matches(DecisionTasks.SOMEDAY_TAG) && texts.any { fits(it, PassOn(term.primaryTag, group, term), definitions) }
            }.take(room)
            room -= terms.size
            if (terms.isEmpty()) null else group.copy(terms = terms)
        }
    }

    fun build(texts: List<String>, groups: List<TagGroup>, definitions: TagDefinitions): String = buildString {
        appendLine("Du ordnest Aufgaben passende Tags zu.")
        appendLine("Regeln:")
        appendLine("- Nimm nur Tags aus der Liste, genau so geschrieben.")
        appendLine("- Höchstens ein Tag pro Gruppe, und nur, wenn er wirklich passt.")
        appendLine("- Dauer und Energie darfst du schätzen: Wie lange dauert die Aufgabe, wie anstrengend ist sie?")
        appendLine("- Antworte mit einer Zeile pro Aufgabe: Nummer, Doppelpunkt, Tags. Passt nichts, schreibe \"-\".")
        appendLine()
        appendLine("Tags:")
        appendLine("Dauer: #kurz = Kurz, #lang = Lang")
        appendLine("Ort: #drinnen = Drinnen, #draussen = Draußen")
        appendLine("Aufgaben:")
        appendLine("1: Glühbirne wechseln")
        appendLine("2: Hecke schneiden")
        appendLine("Antwort:")
        appendLine("1: #kurz #drinnen")
        appendLine("2: #lang #draussen")
        appendLine()
        appendLine("Tags:")
        groups.forEach { group ->
            appendLine("${group.name ?: "Weitere"}: ${group.terms.joinToString(", ") { "${it.primaryTag} = ${it.label}" }}")
        }
        appendLine("Aufgaben:")
        texts.forEachIndexed { index, text -> appendLine("${index + 1}: ${titleOf(text, definitions)}") }
        append("Antwort:")
    }

    /** The tags of [answer] for each of [texts], as far as they are among [groups] and still fit. */
    fun tagsOf(answer: String, texts: List<String>, groups: List<TagGroup>, definitions: TagDefinitions): List<List<PassOn>> {
        val lines = answer.lines().filter { it.isNotBlank() }
        val byNumber = lines.mapNotNull { numbered.find(it) }.groupBy({ it.groupValues[1].toIntOrNull() }, { it.groupValues[2] })
        return texts.mapIndexed { index, text ->
            val line = byNumber[index + 1]?.first() ?: if (texts.size == 1 && byNumber.isEmpty()) lines.joinToString(" ") else ""
            val words = line.split(separators).map { "#" + it.trim('"', '.', '`', '*').removePrefix("#") }
            words.mapNotNull { find(it, groups) }
                .filter { fits(text, it, definitions) }
                .distinctBy { it.key }
                .groupBy { it.group?.name }
                .flatMap { (_, items) -> items.take(if (items.first().group?.exclusive == true) 1 else MAX_PER_OPEN_GROUP) }
        }
    }

    private fun find(tag: String, groups: List<TagGroup>): PassOn? = groups.firstNotNullOfOrNull { group ->
        group.terms.firstOrNull { it.matches(tag) }?.let { PassOn(it.primaryTag, group, it) }
    }

    /** [item] can be offered for the task [text]: nothing of its own is in its place. */
    fun fits(text: String, item: PassOn, definitions: TagDefinitions): Boolean {
        val term = item.term
        if (item.group?.isPerson == true && (term == null || !isNamed(text, term))) return false
        return SubtaskPlan.lacks(SubtaskStep.of(0, text, MarkdownParser.TasksMeta(), definitions), item, emptyList())
    }

    private fun isNamed(text: String, term: TagTerm): Boolean = (term.words + term.label).any { name ->
        name.isNotBlank() && Regex("""(?<![\p{L}\p{N}#/])${Regex.escape(name)}(?![\p{L}\p{N}])""", RegexOption.IGNORE_CASE).containsMatchIn(text)
    }

    private fun titleOf(text: String, definitions: TagDefinitions): String =
        TagDisplay.split(text, definitions, TagDisplaySettings()).title.replace(spaces, " ").trim().take(MAX_TITLE_LENGTH)
}
