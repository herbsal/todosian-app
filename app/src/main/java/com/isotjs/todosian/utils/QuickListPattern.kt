package com.isotjs.todosian.utils

import java.time.LocalDate
import java.util.Locale

/**
 * The quick-capture list of a vault, as a path with date placeholders, e.g.
 * `ToDos/Schnelle Notizen/{YYYY}/{YYYY_MM} schnelle Notizen`. Inside braces `YYYY` (or `JJJJ`)
 * is the year, `YY` (or `JJ`) its last two digits and `MM` the month; other characters inside
 * braces are kept as written, so `{YYYY_MM}` gives `2026_12`. Paths are relative to the vault and
 * have no `.md` suffix, like [com.isotjs.todosian.data.model.Category.pathInVault].
 */
object QuickListPattern {
    private val placeholderRegex = Regex("""\{([^{}]*)\}""")
    private val tokenRegex = Regex("""YYYY|JJJJ|YY|JJ|MM""")
    private val separatorRegex = Regex("""[^A-Za-z0-9]*""")
    private val forbiddenChars = Regex("""[\\:*?"<>|#^\[\]]""")

    /** The pattern as stored: trimmed, `/` as separator, no leading or trailing `/` and no `.md`. */
    fun normalize(pattern: String): String =
        pattern.trim()
            .replace('\\', '/')
            .trim('/')
            .let { if (it.endsWith(".md", ignoreCase = true)) it.dropLast(3) else it }
            .split('/')
            .joinToString("/") { it.trim() }

    /** Whether [pattern] gives a usable path: placeholders known, no empty or `..` parts, no forbidden characters. */
    fun isValid(pattern: String): Boolean {
        val normalized = normalize(pattern)
        if (normalized.isEmpty()) return false
        val placeholders = placeholderRegex.findAll(normalized).map { it.groupValues[1] }.toList()
        if (placeholders.any { !isPlaceholder(it) }) return false
        val literal = placeholderRegex.replace(normalized, "0")
        if (literal.contains('{') || literal.contains('}')) return false
        if (forbiddenChars.containsMatchIn(literal)) return false
        return literal.split('/').none { it.isBlank() || it == "." || it == ".." }
    }

    /** The path of the list for [date], or null when [pattern] is not valid. */
    fun resolve(pattern: String, date: LocalDate): String? {
        if (!isValid(pattern)) return null
        val year = String.format(Locale.ROOT, "%04d", date.year)
        val month = String.format(Locale.ROOT, "%02d", date.monthValue)
        return placeholderRegex.replace(normalize(pattern)) { match ->
            tokenRegex.replace(match.groupValues[1]) { token ->
                when (token.value) {
                    "YYYY", "JJJJ" -> year
                    "YY", "JJ" -> year.takeLast(2)
                    else -> month
                }
            }
        }
    }

    /** Matches the paths [pattern] gives for any month, ignoring case; null when it is not valid. */
    fun matcher(pattern: String): Regex? {
        if (!isValid(pattern)) return null
        val normalized = normalize(pattern)
        val regex = StringBuilder()
        var last = 0
        placeholderRegex.findAll(normalized).forEach { match ->
            regex.append(Regex.escape(normalized.substring(last, match.range.first)))
            var inner = 0
            tokenRegex.findAll(match.groupValues[1]).forEach { token ->
                regex.append(Regex.escape(match.groupValues[1].substring(inner, token.range.first)))
                regex.append(
                    when (token.value) {
                        "YYYY", "JJJJ" -> """\d{4}"""
                        else -> """\d{2}"""
                    },
                )
                inner = token.range.last + 1
            }
            regex.append(Regex.escape(match.groupValues[1].substring(inner)))
            last = match.range.last + 1
        }
        regex.append(Regex.escape(normalized.substring(last)))
        return Regex(regex.toString(), RegexOption.IGNORE_CASE)
    }

    /** Whether [path] is one of the lists [pattern] gives, for any month. */
    fun matches(pattern: String, path: String): Boolean = matcher(pattern)?.matches(path) == true

    /**
     * Whether the list [path] is a past list of [pattern] (not the one for [today]) with no open
     * task left; the list overview hides those, the note stays.
     */
    fun isFinishedPastList(pattern: String?, path: String, hasOpenTasks: Boolean, today: LocalDate): Boolean {
        if (pattern == null || hasOpenTasks || !matches(pattern, path)) return false
        return !path.equals(resolve(pattern, today), ignoreCase = true)
    }

    private fun isPlaceholder(inner: String): Boolean =
        tokenRegex.containsMatchIn(inner) && separatorRegex.matches(tokenRegex.replace(inner, ""))
}
