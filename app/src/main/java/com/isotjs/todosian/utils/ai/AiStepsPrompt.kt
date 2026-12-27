package com.isotjs.todosian.utils.ai

import com.isotjs.todosian.utils.SubtaskWords

/** The instruction for Gemini Nano to split one task into steps, and reading its answer. */
object AiStepsPrompt {
    const val MAX_STEPS = 6
    private const val MAX_STEP_LENGTH = 70
    private const val MAX_TITLE_LENGTH = 300

    // Everything a step could smuggle into a task line: tags, links and the signs of the Tasks format.
    private val notWords = Regex("""[#⟦⟧\[\]<>`*_|]|https?://\S*|[\p{So}\p{Cs}\uFE0F]""")
    private val spaces = Regex("""\s+""")
    private val marked = Regex("""^\s*(?:[-*+•]|\d+[.)])\s+""")

    private val examples = listOf(
        "Fahrrad reparieren" to listOf("Schaden ansehen", "Ersatzteile besorgen", "Fahrrad reparieren und testen"),
        "Organize the garage sale" to listOf("Pick a date", "Sort and price the items", "Put up signs", "Set up the tables"),
    )

    /** [existing] are the steps already there, which should not come again. */
    fun build(title: String, existing: List<String>): String = buildString {
        appendLine("Du teilst eine Aufgabe in kleine Schritte für eine Aufgabenliste auf.")
        appendLine("Regeln:")
        appendLine("- 3 bis $MAX_STEPS Schritte in der Reihenfolge, in der man sie erledigt.")
        appendLine("- Jeder Schritt ist eine konkrete Handlung in höchstens 6 Wörtern.")
        appendLine("- Erfinde keine Namen, Daten, Uhrzeiten, Orte oder Preise.")
        appendLine("- Antworte in der Sprache der Aufgabe.")
        appendLine("- Antworte nur mit den Schritten, einer pro Zeile, jeder beginnt mit \"- \".")
        if (existing.isNotEmpty()) appendLine("- Wiederhole keinen Schritt, der schon vorhanden ist.")
        appendLine()
        examples.forEach { (task, steps) ->
            appendLine("Aufgabe: $task")
            appendLine("Schritte:")
            steps.forEach { appendLine("- $it") }
            appendLine()
        }
        appendLine("Aufgabe: ${title.replace(spaces, " ").trim().take(MAX_TITLE_LENGTH)}")
        if (existing.isNotEmpty()) appendLine("Schon vorhanden: ${existing.joinToString("; ") { it.replace(spaces, " ").trim() }.take(MAX_TITLE_LENGTH)}")
        append("Schritte:")
    }

    /** The steps in [answer]; what is no list line, too long, or repeats [title] or [existing] is left out. */
    fun stepsOf(answer: String, title: String, existing: List<String>): List<String> {
        val seen = (existing + title).mapTo(HashSet(), ::key)
        val lines = answer.lines().filter { it.isNotBlank() }
        // Without any list marker each line counts, as small models forget them.
        val listed = lines.filter { marked.containsMatchIn(it) }.ifEmpty { lines }
        return SubtaskWords.lines(listed.joinToString("\n"))
            .map { it.replace(notWords, " ").replace(spaces, " ").trim().trimEnd('.', ',', ';').trim() }
            .filter { step -> step.any { it.isLetter() } && step.length <= MAX_STEP_LENGTH && !step.endsWith(":") }
            .filter { seen.add(key(it)) }
            .take(MAX_STEPS)
    }

    private fun key(text: String): String = text.lowercase().filter { it.isLetterOrDigit() }
}
