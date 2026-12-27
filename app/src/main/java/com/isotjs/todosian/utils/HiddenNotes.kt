package com.isotjs.todosian.utils

/** For whom a list or folder is left out of the app. */
enum class HiddenLevel {
    VISIBLE,

    /** Only on this device. */
    HERE,

    /** For everyone who uses the vault: it is in the vault's `Todosian/Hidden.md`. */
    EVERYONE,
    ;

    /** The level a tap switches to. */
    fun next(): HiddenLevel = entries[(ordinal + 1) % entries.size]
}

/**
 * The note with the lists and folders hidden for everyone (`Todosian/Hidden.md`), one per list item:
 *
 *     - Archive/
 *     - [[Home/Packing list]]
 *
 * A slash at the end means a folder with everything in it. Lists are links, so that Obsidian can
 * follow a rename. Other text in the note stays as it is.
 *
 * Keys are those of [AlertRules]: `Archive/` for a folder, `Home/Packing list` for a note.
 */
object HiddenNotes {
    private val itemRegex = Regex("""^\s*(?:[-*+]|\d+[.)])\s+(?:\[.]\s+)?(\S.*)$""")
    private val wikiLinkRegex = Regex("""^\[\[([^\[\]|#^]+)(?:[|#^][^\[\]]*)?]]$""")
    private val markdownLinkRegex = Regex("""^\[[^\[\]]*]\(<?([^<>]+?)>?\)$""")
    private val leadingRegex = Regex("""^(?:\.{0,2}/)+""")
    private val linkBreakers = charArrayOf('[', ']', '|', '#', '^')

    /** What one list item names; [isLink] when it can only be a note. */
    private data class Target(val line: Int, val path: String, val isFolder: Boolean, val isLink: Boolean)

    private fun targets(lines: List<String>): List<Target> {
        var inCode = false
        return lines.mapIndexedNotNull { index, line ->
            if (line.trimStart().startsWith("```")) {
                inCode = !inCode
                return@mapIndexedNotNull null
            }
            if (inCode) null else itemRegex.matchEntire(line)?.let { target(index, it.groupValues[1].trim()) }
        }
    }

    private fun target(line: Int, content: String): Target? {
        val link = wikiLinkRegex.matchEntire(content)?.groupValues?.get(1)
            ?: markdownLinkRegex.matchEntire(content)?.groupValues?.get(1)?.let(::decode)
        val raw = (link ?: content.trim('`')).trim().replace('\\', '/').replace(leadingRegex, "")
        val isNote = raw.endsWith(".md", ignoreCase = true)
        val path = raw.trimEnd('/').let { if (isNote) it.dropLast(3) else it }.trim()
        if (path.isEmpty()) return null
        val isFolder = raw.endsWith('/')
        return Target(line, path, isFolder, isLink = !isFolder && (isNote || link != null))
    }

    /** Resolves `%20` and the like; text that is not encoded stays. */
    private fun decode(link: String): String =
        runCatching { java.net.URLDecoder.decode(link.replace("+", "%2B"), "UTF-8") }.getOrDefault(link)

    /**
     * The keys the note hides, spelled like the notes at [paths]. A link may leave out leading
     * folders, as Obsidian writes them. What is not in the vault keeps the spelling of the note.
     */
    fun parse(lines: List<String>, paths: Collection<String>): Set<String> {
        val vault = Vault(paths)
        return targets(lines).flatMapTo(LinkedHashSet()) { vault.keysOf(it) }
    }

    /** [keys] spelled like the notes at [paths], as far as they are there. */
    fun canonical(keys: Collection<String>, paths: Collection<String>): Set<String> {
        val vault = Vault(paths)
        return keys.mapTo(HashSet()) { vault.spelled(it) ?: it }
    }

    private class Vault(paths: Collection<String>) {
        private val keys = paths.flatMapTo(HashSet()) { foldersOf(it) + it }.associateBy(::plain)
        private val notes = paths.sortedWith(compareBy({ path -> path.count { it == '/' } }, { it }))

        fun spelled(key: String): String? = keys[plain(key)]

        fun keysOf(target: Target): List<String> {
            val folder = "${target.path}/"
            return when {
                target.isFolder -> listOf(spelled(folder) ?: folder)
                target.isLink -> listOf(spelled(target.path) ?: linked(target.path) ?: target.path)
                // Without a slash it may be either.
                else -> listOfNotNull(spelled(folder), spelled(target.path)).ifEmpty { listOf(folder) }
            }
        }

        private fun linked(path: String): String? {
            val end = "/${plain(path)}"
            return notes.firstOrNull { plain(it).endsWith(end) }
        }

        /** Ignores case and in which of its two Unicode forms an umlaut is written. */
        private fun plain(key: String): String =
            java.text.Normalizer.normalize(key, java.text.Normalizer.Form.NFC).lowercase()
    }

    /** [lines] with [key] added below the last entry; unchanged when it is there already. */
    fun add(lines: List<String>, key: String, paths: Collection<String>): List<String> {
        val vault = Vault(paths)
        val targets = targets(lines)
        if (targets.any { key in vault.keysOf(it) }) return lines
        val last = targets.lastOrNull() ?: return NoteLines.append(lines, listOf("- ${written(key)}"))
        val item = NoteLines.withItemPrefix(lines[last.line], written(key))
        return lines.take(last.line + 1) + item + lines.drop(last.line + 1)
    }

    /** [lines] without the entries for [key]. */
    fun remove(lines: List<String>, key: String, paths: Collection<String>): List<String> {
        val vault = Vault(paths)
        val gone = targets(lines).filter { key in vault.keysOf(it) }.mapTo(HashSet()) { it.line }
        return lines.filterIndexed { index, _ -> index !in gone }
    }

    private fun written(key: String): String = when {
        AlertRules.isFolder(key) -> key
        key.indexOfAny(linkBreakers) >= 0 -> "$key.md"
        else -> "[[$key]]"
    }

    /** The folders [key] lies in, innermost first, without the vault itself. */
    internal fun foldersOf(key: String): List<String> =
        generateSequence(AlertRules.parentOf(key)) { AlertRules.parentOf(it) }.filter { it != AlertRules.ROOT }.toList()
}

/** What is hidden in one vault, as keys (see [HiddenNotes]). */
data class HiddenRules(
    val everyone: Set<String> = emptySet(),
    val here: Set<String> = emptySet(),
    /** Template folders, hidden by their own switch. */
    val templates: Set<String> = emptySet(),
) {
    val all: Set<String> get() = everyone + here + templates

    fun levelOf(key: String): HiddenLevel = when (key) {
        in everyone -> HiddenLevel.EVERYONE
        in here -> HiddenLevel.HERE
        else -> HiddenLevel.VISIBLE
    }
}

/** Open tasks of a list or folder, and how many of them have a reminder. */
data class OpenCount(val tasks: Int = 0, val reminders: Int = 0) {
    operator fun plus(other: OpenCount) = OpenCount(tasks + other.tasks, reminders + other.reminders)
}

/** One row of the folder tree with what is hidden. */
data class HiddenNode(
    val key: String,
    val name: String,
    val depth: Int,
    /** Its own level; it may be hidden by a folder above as well, see [hiddenBy]. */
    val level: HiddenLevel,
    /** The outermost hidden folder above it, or null. */
    val hiddenBy: String?,
    /** A template folder, hidden by its own switch. */
    val isTemplates: Boolean,
    /** How many folders and lists below are hidden on their own. */
    val hiddenBelow: Int,
    val count: OpenCount,
    val expanded: Boolean,
    /** It is hidden but not in the vault (any more). */
    val missing: Boolean,
) {
    val isFolder: Boolean get() = AlertRules.isFolder(key)
    val isHidden: Boolean get() = level != HiddenLevel.VISIBLE || hiddenBy != null || isTemplates
}

object HiddenTree {
    /** The folders that lead to something hidden. */
    fun initiallyExpanded(rules: HiddenRules): Set<String> = rules.all.flatMapTo(HashSet(), HiddenNotes::foldersOf)

    /**
     * The visible rows for the notes at [paths], folders first. With a [query] all folders and
     * notes whose name has it, without the tree. [counts] holds the open tasks by note.
     */
    fun rows(
        paths: Collection<String>,
        rules: HiddenRules,
        expanded: Set<String>,
        counts: Map<String, OpenCount> = emptyMap(),
        query: String = "",
    ): List<HiddenNode> {
        val present = paths.flatMapTo(HashSet()) { HiddenNotes.foldersOf(it) + it }
        // What is hidden but gone stays in the tree, so that it can be taken back.
        val all = rules.all.flatMapTo(HashSet(present)) { HiddenNotes.foldersOf(it) + it }
        val order = compareBy<String>({ !AlertRules.isFolder(it) }, { AlertRules.nameOf(it).lowercase() }, { it })
        val sums = HashMap<String, OpenCount>()
        counts.forEach { (path, count) ->
            (HiddenNotes.foldersOf(path) + path).forEach { sums[it] = (sums[it] ?: OpenCount()) + count }
        }

        fun node(key: String, depth: Int) = HiddenNode(
            key = key,
            name = AlertRules.nameOf(key),
            depth = depth,
            level = rules.levelOf(key),
            hiddenBy = HiddenNotes.foldersOf(key).lastOrNull { it in rules.all },
            isTemplates = key in rules.templates,
            hiddenBelow = rules.all.count { AlertRules.isBelow(key, it) },
            count = sums[key] ?: OpenCount(),
            expanded = key in expanded,
            missing = key !in present,
        )

        if (query.isNotBlank()) {
            return all.filter { AlertRules.nameOf(it).contains(query.trim(), ignoreCase = true) }.sortedWith(order).map { node(it, 0) }
        }
        val children = all.groupBy { AlertRules.parentOf(it) }
        val rows = mutableListOf<HiddenNode>()
        fun addBelow(folder: String, depth: Int) {
            children[folder].orEmpty().sortedWith(order).forEach { key ->
                rows += node(key, depth)
                if (key in expanded) addBelow(key, depth + 1)
            }
        }
        addBelow(AlertRules.ROOT, 0)
        return rows
    }
}
