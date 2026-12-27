package com.isotjs.todosian.utils.ai

import com.isotjs.todosian.utils.TagText
import com.isotjs.todosian.utils.TaskMarkers
import com.isotjs.todosian.utils.TaskText

/** The instruction for Gemini Nano to word a task more clearly, and reading its answer. */
object AiTitlePrompt {
    // Clearer can mean longer: "Leaking tap" → "Have the leaking tap repaired".
    private const val MORE_LETTERS = 40

    private val numbers = Regex("""\d+""")

    private val examples = listOf(
        "Das mit dem tropfenden Hahn ⟦1⟧" to "Tropfenden Wasserhahn reparieren ⟦1⟧",
        "Fahrrad kaputt" to "Fahrrad reparieren",
        "Hecke schneiden ⟦1⟧ ⟦2⟧" to "Hecke schneiden ⟦1⟧ ⟦2⟧",
        "garage sale" to "Organize the garage sale",
    )

    fun mask(text: String, markers: TaskMarkers): AiTextGuard.Masked {
        val blockId = TaskText.blockIdOf(text)
        return AiTextGuard.mask(text, markers, listOf(text.length - blockId.length until text.length))
    }

    fun build(masked: AiTextGuard.Masked): String = buildString {
        appendLine("Du formulierst eine Aufgabe für eine Aufgabenliste klarer.")
        appendLine("Regeln:")
        appendLine("- Sage kurz, was zu tun ist: Gegenstand und Tätigkeit, höchstens 8 Wörter.")
        appendLine("- Erfinde nichts. Namen, Zahlen, Datum und Uhrzeit bleiben genau so stehen.")
        appendLine("- Jeder Platzhalter wie ⟦1⟧ kommt genau einmal und unverändert in die Antwort.")
        appendLine("- Ist die Aufgabe schon klar, gib sie unverändert zurück.")
        appendLine("- Antworte in der Sprache der Aufgabe, nur mit der Aufgabe in einer Zeile.")
        appendLine()
        examples.forEach { (task, clearer) ->
            appendLine("Aufgabe: $task")
            appendLine("Klarer: $clearer")
            appendLine()
        }
        appendLine("Aufgabe: ${masked.text}")
        append("Klarer:")
    }

    /** The whole task [text] in the words of [answer]; null when they are the same or can't be trusted. */
    fun textOf(answer: String, text: String, masked: AiTextGuard.Masked): String? {
        val line = answer.lineSequence().map { it.trim().removePrefix("Klarer:").trim() }.firstOrNull { it.isNotEmpty() } ?: return null
        val clearer = (AiTextGuard.check(line, masked, moreLetters = MORE_LETTERS) as? AiTextGuard.Restored.Ok)?.text ?: return null
        fun Regex.allIn(value: String) = findAll(value).map { it.value }.sorted().toList()
        return clearer.takeIf {
            !AiTextGuard.isUnchanged(text, it) &&
                numbers.allIn(it) == numbers.allIn(text) &&
                TagText.tagsIn(it).sorted() == TagText.tagsIn(text).sorted()
        }
    }
}
