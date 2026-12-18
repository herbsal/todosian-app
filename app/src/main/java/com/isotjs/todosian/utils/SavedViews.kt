package com.isotjs.todosian.utils

/**
 * A saved view: a named keyword filter, e.g. "Small tasks" = `#5min`. [folder] is the folder
 * (vault) whose views note defines it; its tasks come from all folders.
 *
 * A task matches when it matches any of the [alternatives] ("or"); within one alternative all
 * selected keywords must apply ("and"), except that keywords of the same group are alternatives.
 * With [folders] the task must also sit in a list below one of them, inside the vault [folder],
 * e.g. `ToDos/Schnelle Notizen` for all monthly quick lists.
 */
data class SavedView(
    val name: String,
    val alternatives: List<List<FilterTerm>>,
    val folder: String,
    val folders: List<String> = emptyList(),
    /** Views of the same name from other vaults, shown as one chip with this one: a task matching any of them belongs. */
    val sameNamed: List<SavedView> = emptyList(),
) {
    /** All keywords of the view. */
    val terms: List<FilterTerm> get() = alternatives.flatten().distinctBy { it.key }

    /** Whether a task with [text] belongs to this view, the list unknown: a view limited to folders matches nothing. */
    fun matches(text: String): Boolean = matches(text, listVault = null, listPath = null)

    /**
     * Whether a task with [text] in the list [listPath] (relative to its vault [listVault], as
     * `Category.pathInVault`) belongs to this view.
     */
    fun matches(text: String, listVault: String?, listPath: String?): Boolean =
        matchesOwn(text, listVault, listPath) || sameNamed.any { it.matchesOwn(text, listVault, listPath) }

    private fun matchesOwn(text: String, listVault: String?, listPath: String?): Boolean {
        val inFolder = folders.isEmpty() ||
            (listPath != null && listVault == folder && folders.any { SavedViews.isInFolder(listPath, it) })
        return inFolder && (alternatives.isEmpty() || alternatives.any { TagFilter.matches(text, it) })
    }
}

/**
 * Reads the views note (`Todosian/Views.md`). Each list item is one view, in
 * the same syntax as a keyword: `- Small and tired: #5min, #energy/low`. Its tags are resolved
 * with the folder's keyword note, so synonyms count; keywords of one group are alternatives,
 * keywords of different groups must all apply. `|` (or the word "oder"/"or") separates
 * alternatives: `- Quick: #5min, #energy/low | #15min`. `folder "Path"` (or `Ordner "Pfad"`)
 * limits a view to the lists below that folder of the vault: `- Small stuff: folder "Notes/Quick"`.
 */
object SavedViews {
    private val alternativeSeparator = Regex("""\s*\|\s*|\s+(?:oder|or)\s+""", RegexOption.IGNORE_CASE)

    /** `folder "Path"`, `Ordner "Pfad"`, also with `:` or typographic quotes. */
    val folderTokenRegex = Regex(
        """(?<![\p{L}\p{N}_])(?:folder|ordner)\s*:?\s*(?:"([^"]*)"|„([^“”"]*)[“”"]|“([^”"]*)”)""",
        RegexOption.IGNORE_CASE,
    )

    /**
     * The views to offer for the vault [shownVault] (its own), or for all vaults (null): views of the
     * same name from several vaults become one, e.g. "Small stuff" in both the family and the private vault.
     */
    fun forVault(views: List<SavedView>, shownVault: String?): List<SavedView> {
        if (shownVault != null) return views.filter { it.folder == shownVault }
        return views.groupBy { it.name.trim().lowercase() }.values.map { same ->
            if (same.size == 1) same.first() else same.first().copy(sameNamed = same.drop(1))
        }
    }

    fun parse(lines: List<String>, definitions: TagDefinitions, folder: String): List<SavedView> {
        val note = TagDefinitionParser.parseNote(lines, folderTokens = true)
        return note.groups.flatMap { it.terms }.map { entry ->
            val line = note.lines[entry.line]
            val folders = foldersOf(line)
            val alternatives = alternativesOf(line).ifEmpty { if (folders.isEmpty()) listOf(entry.term.tags) else emptyList() }
            SavedView(entry.term.label, alternatives.map { TagFilter.termsForTags(it, definitions) }, folder, folders)
        }
    }

    /** The tags of each alternative of a view line, e.g. `[[#5min, #energy/low], [#15min]]`. */
    fun alternativesOf(line: String): List<List<String>> {
        val item = folderTokenRegex.replace(line.substringAfter(':', line), " ")
        return item.split(alternativeSeparator)
            .map { part -> TagText.tagsIn(part).map { it.trimEnd('/') }.distinctBy { it.lowercase() } }
            .filter { it.isNotEmpty() }
    }

    /** The folders of a view line, e.g. `["ToDos/Schnelle Notizen"]`, normalized and without duplicates. */
    fun foldersOf(line: String): List<String> =
        folderTokenRegex.findAll(line)
            .map { match -> normalizeFolder(match.groupValues.drop(1).firstOrNull { it.isNotEmpty() }.orEmpty()) }
            .filter { it.isNotEmpty() }
            .distinctBy { it.lowercase() }
            .toList()

    /** The line of a view: `- Quick: folder "Notes", #5min, #energy/low | #15min`; [folderWord] as the note's language has it. */
    fun line(name: String, alternatives: List<List<String>>, folders: List<String> = emptyList(), folderWord: String = "folder"): String {
        val folderPart = folders.map(::normalizeFolder).filter { it.isNotEmpty() }.joinToString(", ") { "$folderWord \"$it\"" }
        val tagPart = alternatives.filter { it.isNotEmpty() }.joinToString(" | ") { it.joinToString(", ") }
        return "- ${name.replace(":", "").trim()}: " + listOf(folderPart, tagPart).filter { it.isNotEmpty() }.joinToString(", ")
    }

    /** Whether the list [path] is [folder] itself or sits anywhere below it, ignoring case. */
    fun isInFolder(path: String, folder: String): Boolean =
        path.equals(folder, ignoreCase = true) || path.startsWith("$folder/", ignoreCase = true)

    fun normalizeFolder(folder: String): String =
        folder.trim().replace('\\', '/').trim('/').split('/').map { it.trim() }.filter { it.isNotEmpty() }.joinToString("/")
}
