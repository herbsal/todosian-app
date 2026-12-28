package com.isotjs.todosian.utils

/** What a list or folder may announce on this device; other [ListRuleKind]s use some of the levels. */
enum class AlertLevel {
    /** New tasks and reminders. */
    ALL,

    /** Only reminders, no word on new tasks. */
    REMINDERS,

    /** Nothing at all. */
    NONE,
}

/** What the levels of lists and folders are about, and which levels there are. */
enum class ListRuleKind(val levels: List<AlertLevel>) {
    /** What may announce itself on this device. */
    ALERTS(AlertLevel.entries),

    /** What the "Needs a decision" tab asks about: all of it or nothing. */
    DECISIONS(listOf(AlertLevel.ALL, AlertLevel.NONE)),
    ;

    /** The level a tap switches to. */
    fun next(level: AlertLevel): AlertLevel = levels[(levels.indexOf(level) + 1) % levels.size]
}

/**
 * Exceptions from "everything may announce itself" for one vault. A level set on a folder counts
 * for all below it, also for notes added later, unless a folder or note further down has its own.
 *
 * Keys are paths in the vault: [ROOT] for the vault, `Home/` for a folder, `Home/Shopping` for a
 * note (no `.md`). The slash at the end keeps a folder apart from a note of the same name.
 */
data class AlertRules(val levels: Map<String, AlertLevel> = emptyMap()) {

    fun levelOf(key: String): AlertLevel =
        generateSequence(key, ::parentOf).firstNotNullOfOrNull { levels[it] } ?: AlertLevel.ALL

    /** The keys below [folder] with a level that differs from what they would inherit. */
    fun exceptionsBelow(folder: String): Set<String> = levels.keys.filterTo(HashSet()) { isBelow(folder, it) }

    /** Sets [level] for [key]. For a folder it counts for everything in it, so levels below go away. */
    fun with(key: String, level: AlertLevel): AlertRules {
        val others = AlertRules(levels.filterKeys { it != key && !isBelow(key, it) })
        return if (others.levelOf(key) == level) others else AlertRules(others.levels + (key to level))
    }

    /** The note [old] is now called [new]: its own level goes with it. */
    fun renamed(old: String, new: String): AlertRules {
        val level = levels[old] ?: return this
        return AlertRules(levels - old).with(new, level)
    }

    fun encode(): Set<String> = levels.map { (key, level) -> "${level.name}|$key" }.toSet()

    companion object {
        const val ROOT = "/"

        /** Rules that leave out just the [notes]. */
        fun without(notes: Collection<String>): AlertRules =
            notes.fold(AlertRules()) { rules, note -> rules.with(note, AlertLevel.NONE) }

        fun isFolder(key: String): Boolean = key.endsWith("/")

        /** The folder [key] lies in; null for [ROOT]. */
        fun parentOf(key: String): String? {
            if (key == ROOT) return null
            val parent = key.removeSuffix("/").substringBeforeLast('/', missingDelimiterValue = "")
            return "$parent/"
        }

        fun nameOf(key: String): String = key.removeSuffix("/").substringAfterLast('/')

        fun isBelow(folder: String, key: String): Boolean =
            isFolder(folder) && key != folder && (folder == ROOT || key.startsWith(folder))

        fun decode(records: Set<String>): AlertRules = AlertRules(
            records.mapNotNull { record ->
                val level = AlertLevel.entries.firstOrNull { it.name == record.substringBefore('|') } ?: return@mapNotNull null
                record.substringAfter('|', "").takeIf { it.isNotEmpty() }?.let { it to level }
            }.toMap(),
        )
    }
}

/** One row of the folder tree with the levels of a vault. */
data class AlertNode(
    val key: String,
    val name: String,
    val depth: Int,
    val level: AlertLevel,
    /** How many folders and lists below have a level of their own. */
    val exceptions: Int,
    val expanded: Boolean,
    /** It has a level but is not in the vault (any more). */
    val missing: Boolean,
) {
    val isFolder: Boolean get() = AlertRules.isFolder(key)
}

object AlertTree {
    /** The folders to open at first: the vault, and what leads to an exception. */
    fun initiallyExpanded(rules: AlertRules): Set<String> =
        rules.levels.keys.flatMapTo(hashSetOf(AlertRules.ROOT)) { key -> ancestors(key).toList() }

    /**
     * The visible rows for the notes at [paths], folders first. With a [query] all folders and
     * notes whose name has it, without the tree.
     */
    fun rows(paths: Collection<String>, rules: AlertRules, expanded: Set<String>, query: String = ""): List<AlertNode> {
        // Keys that only have a level stay visible, so that it can be taken back.
        val present = paths.flatMapTo(hashSetOf(AlertRules.ROOT)) { path -> ancestors(path) + path }
        val all = rules.levels.keys.flatMapTo(HashSet(present)) { key -> ancestors(key) + key }
        val order = compareBy<String>({ !AlertRules.isFolder(it) }, { AlertRules.nameOf(it).lowercase() }, { it })

        fun node(key: String, depth: Int) = AlertNode(
            key = key,
            name = AlertRules.nameOf(key),
            depth = depth,
            level = rules.levelOf(key),
            exceptions = if (AlertRules.isFolder(key)) rules.exceptionsBelow(key).size else 0,
            expanded = key in expanded,
            missing = key !in present,
        )

        if (query.isNotBlank()) {
            return all
                .filter { it != AlertRules.ROOT && AlertRules.nameOf(it).contains(query.trim(), ignoreCase = true) }
                .sortedWith(order)
                .map { node(it, 0) }
        }
        val children = all.filter { it != AlertRules.ROOT }.groupBy { AlertRules.parentOf(it) }
        val rows = mutableListOf<AlertNode>()
        fun add(key: String, depth: Int) {
            rows += node(key, depth)
            if (key in expanded) children[key].orEmpty().sortedWith(order).forEach { add(it, depth + 1) }
        }
        add(AlertRules.ROOT, 0)
        return rows
    }

    private fun ancestors(key: String): Sequence<String> =
        generateSequence(AlertRules.parentOf(key)) { AlertRules.parentOf(it) }
}
