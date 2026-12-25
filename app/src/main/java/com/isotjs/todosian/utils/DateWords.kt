package com.isotjs.todosian.utils

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/** A task's text without its date words, and these [date] words in their order ("morgen", "17 Uhr"). */
data class HeldDate(val words: String, val date: List<String>)

/**
 * Takes the date words out of a task's text while it is written, so the date shows only as a chip,
 * like a tag. The words are kept: they still say the date when the task is saved, and they come
 * back into the text when the chip is removed.
 */
object DateWords {
    /** A word that belongs to the date but is not part of it, e.g. "ab Freitag": without the date it would hang loose. */
    val before = Regex("""(?<![\p{L}\p{N}])(?:bis(?:\s+zum)?|ab|vor|nach|seit|für|von|by|until|for|from|after|before)\s+$""", RegexOption.IGNORE_CASE)

    fun join(words: String, date: List<String>): String =
        if (date.isEmpty()) words else (listOf(words.trimEnd()) + date).filter { it.isNotEmpty() }.joinToString(" ")

    /**
     * [text] parted into words and date, or null when the date should stay in it: there is none,
     * there are two ("Dienstag, nein Mittwoch"), or a word before it needs it ("ab Freitag").
     */
    fun hold(text: String, now: LocalDateTime): HeldDate? {
        val match = NaturalDates.find(text, now) ?: return null
        if (NaturalDates.find(match.text, now) != null) return null
        if (match.ranges.any { before.containsMatchIn(text.substring(0, it.first)) }) return null
        val held = HeldDate(match.text, match.ranges.map { text.substring(it).trim() })
        val again = NaturalDates.find(join(held.words, held.date), now)
        return held.takeIf { again?.date == match.date && again.time == match.time && again.text == match.text }
    }

    /**
     * [text] parted into words and date in any case, to put a picked date in place of the words.
     * A word that belongs to the date goes with it ("ab Freitag"). Null when there is no date.
     */
    fun take(text: String, now: LocalDateTime): HeldDate? {
        val match = NaturalDates.find(text, now) ?: return null
        val ranges = match.ranges.map { range ->
            (before.find(text.substring(0, range.first))?.range?.first ?: range.first)..range.last
        }
        val words = ranges.asReversed().fold(text) { acc, range -> acc.replaceRange(range, " ") }
            .replace(Regex("""\s+"""), " ").replace(Regex("""\s+([,.;:!?])"""), "$1").trim().trim(',', ';', ':', '-', ' ')
        return HeldDate(words, ranges.map { text.substring(it).trim() })
    }

    /** Words that say a picked [date] and [time] for certain, in any language. */
    fun of(date: LocalDate, time: LocalTime?): List<String> =
        listOfNotNull(date.toString(), time?.let { "%02d:%02d".format(java.util.Locale.ROOT, it.hour, it.minute) })

    /**
     * The [date] words to keep when the text changes from [earlier] to [words]: a new day in them
     * replaces the held day, a new time the held time.
     */
    fun keep(earlier: String, words: String, date: List<String>, now: LocalDateTime): List<String> {
        if (date.isEmpty()) return date
        val typed = NaturalDates.find("$words x", now) ?: return date
        val known = NaturalDates.find("$earlier x", now)
        if (known != null && known.date == typed.date && known.time == typed.time) return date
        return date.filterNot { phrase ->
            val held = NaturalDates.find("x $phrase", now) ?: return@filterNot true
            typed.hasDay && held.hasDay || typed.time != null && held.time != null
        }
    }

    /** Where the [date] words of [join] are in [text], or null when they are no longer all there. */
    fun rangeIn(text: String, date: List<String>): IntRange? {
        if (date.isEmpty()) return null
        val pattern = date.joinToString("""\s+""") { Regex.escape(it) }
        return Regex("""(?<!\S)$pattern(?!\S)""").findAll(text).lastOrNull()?.range
    }
}
