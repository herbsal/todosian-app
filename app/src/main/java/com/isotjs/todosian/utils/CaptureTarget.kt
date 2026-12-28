package com.isotjs.todosian.utils

import java.time.LocalDate
import java.time.YearMonth

/**
 * Where a new task of a vault goes when no list is named: the Inbox, always the same note, or a
 * note that changes with the date. Paths are relative to the vault and have no `.md` suffix.
 */
sealed interface CaptureTarget {
    data object Inbox : CaptureTarget

    data class Fixed(val path: String) : CaptureTarget

    /** One note a month in a folder per year below [folder] (empty for the vault itself): `2026/2026_12 suffix`. */
    data class Monthly(val folder: String, val suffix: String = "") : CaptureTarget

    /** Any other pattern with date placeholders, see [QuickListPattern]. */
    data class Custom(val template: String) : CaptureTarget

    /** The pattern behind a target that changes with the date; null for the others. */
    val pattern: String?
        get() = when (this) {
            Inbox, is Fixed -> null
            is Monthly -> (if (folder.isEmpty()) "" else "$folder/") + "{YYYY}/{YYYY_MM}" + (if (suffix.isEmpty()) "" else " $suffix")
            is Custom -> template
        }

    /** The note new tasks go to on [date]; null for the Inbox and for a pattern that is not valid. */
    fun pathOn(date: LocalDate): String? = when (this) {
        is Fixed -> path
        else -> pattern?.let { QuickListPattern.resolve(it, date) }
    }

    companion object {
        private val monthlyRegex = Regex("""(?:([^{}]+)/)?\{(?:YYYY|JJJJ)\}/\{(?:YYYY|JJJJ)(?:_|\}_\{)MM\}(?: ([^{}/]+))?""")
        private val monthNoteRegex = Regex("""(\d{4})/(\d{4})_(0[1-9]|1[0-2])(?: ([^/]+))?""")

        /** What the stored or typed [pattern] stands for. */
        fun of(pattern: String): CaptureTarget {
            val normalized = QuickListPattern.normalize(pattern)
            if (normalized.isEmpty()) return Inbox
            if ('{' !in normalized) return Fixed(normalized)
            val match = monthlyRegex.matchEntire(normalized) ?: return Custom(normalized)
            return Monthly(folder = match.groupValues[1], suffix = match.groupValues[2])
        }

        /**
         * How the monthly notes already in [folder] are called after the month (empty for just the
         * month), going by the latest one; null when there are none among the notes at [paths].
         */
        fun existingSuffix(folder: String, paths: Collection<String>): String? {
            val prefix = if (folder.isEmpty()) "" else "$folder/"
            return paths
                .filter { it.startsWith(prefix, ignoreCase = true) }
                .mapNotNull { monthNoteRegex.matchEntire(it.substring(prefix.length)) }
                .filter { it.groupValues[1] == it.groupValues[2] }
                .map { YearMonth.of(it.groupValues[2].toInt(), it.groupValues[3].toInt()) to it.groupValues[4] }
                .filter { (_, suffix) -> isValidSuffix(suffix) }
                .groupBy({ it.second }, { it.first })
                .maxWithOrNull(compareBy({ it.value.max() }, { it.value.size }))
                ?.key
        }

        fun isValidSuffix(suffix: String): Boolean =
            suffix.none { it in "/\\{}" } && QuickListPattern.isValid(Monthly("", suffix.trim()).pattern.orEmpty())

        /** Whether monthly notes can go below [folder]: some characters do not work in links or patterns. */
        fun isValidFolder(folder: String): Boolean =
            folder.none { it in "{}" } && QuickListPattern.isValid(Monthly(folder).pattern.orEmpty())
    }
}
