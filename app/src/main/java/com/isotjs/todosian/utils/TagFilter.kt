package com.isotjs.todosian.utils

/**
 * One chip of the keyword filter: a keyword from the keyword note (with all its synonyms), or a
 * tag that only appears in the tasks. [group] is the keyword's named group, if any.
 */
data class FilterTerm(val key: String, val label: String, val group: String?, val tags: List<String>) {
    fun matches(tagsInText: List<String>): Boolean = tagsInText.any { tag -> tags.any { it.equals(tag, ignoreCase = true) } }
}

/**
 * Filtering tasks by keyword. Selected keywords of the same group are alternatives (Effort: 5 min
 * or 30 min), keywords of different groups must all apply (5 min and low energy).
 */
object TagFilter {
    /**
     * The keywords to offer for [texts], each with the keyword definitions of its folder: defined
     * keywords in the order of the keyword note, then other tags A–Z. Listed are the keywords used
     * in a task and those of [definitions] that [keep] wants anyway, e.g. favorites.
     *
     * Several folders may define the same keyword or group: they become one, with the synonyms of
     * all. Keywords of one group with the same label are told apart by their tag, "Child (tim)".
     */
    fun termsFor(
        texts: List<Pair<String, TagDefinitions>>,
        definitions: Collection<TagDefinitions> = emptyList(),
        keep: (String) -> Boolean = { false },
    ): List<FilterTerm> {
        val defined = LinkedHashMap<String, FilterTerm>()
        val others = sortedMapOf<String, FilterTerm>(String.CASE_INSENSITIVE_ORDER)
        val groupNames = mutableMapOf<String, String>()
        // Defined keywords first, in note order, so the chips look the same every time.
        val usedTags = texts.flatMap { (text, _) -> TagText.tagsIn(text) }.map { it.lowercase() }.toSet()
        (texts.map { it.second } + definitions).distinct().forEach { note ->
            note.groups.forEach { group ->
                val groupName = group.name?.let { name -> groupNames.getOrPut(name.lowercase()) { name } }
                group.terms.forEach { term ->
                    val key = term.primaryTag.lowercase()
                    if (term.tags.none { it.lowercase() in usedTags } && !keep(key)) return@forEach
                    val known = defined[key]
                    defined[key] = known?.copy(tags = (known.tags + term.tags).distinctBy { it.lowercase() })
                        ?: FilterTerm(key, term.label, groupName, term.tags)
                }
            }
        }
        texts.forEach { (text, note) ->
            TagText.tagsIn(text).forEach { tag ->
                if (note.termFor(tag) != null) return@forEach
                val key = tag.lowercase()
                if (key in defined || defined.values.any { it.matches(listOf(tag)) }) return@forEach
                others.getOrPut(key) { FilterTerm(key, tag.removePrefix("#"), null, listOf(tag)) }
            }
        }
        val sameLabel = defined.values.groupingBy { it.group to it.label.lowercase() }.eachCount()
        return defined.values.map { term ->
            if (sameLabel.getValue(term.group to term.label.lowercase()) == 1) {
                term
            } else {
                term.copy(label = "${term.label} (${term.tags.first().removePrefix("#").substringAfterLast('/')})")
            }
        } + others.values
    }

    /** Filter terms for [tags] as written in a saved view, with synonyms and groups from [definitions]. */
    fun termsForTags(tags: List<String>, definitions: TagDefinitions): List<FilterTerm> =
        tags.map { tag ->
            val group = definitions.groups.firstOrNull { g -> g.terms.any { it.matches(tag) } }
            val term = group?.terms?.first { it.matches(tag) }
            if (term != null) {
                FilterTerm(term.primaryTag.lowercase(), term.label, group.name, term.tags)
            } else {
                FilterTerm(tag.lowercase(), tag.removePrefix("#"), null, listOf(tag))
            }
        }.distinctBy { it.key }

    fun matches(text: String, selected: List<FilterTerm>): Boolean {
        if (selected.isEmpty()) return true
        val tags = TagText.tagsIn(text)
        return selected.groupBy { it.group ?: it.key }.values.all { alternatives -> alternatives.any { it.matches(tags) } }
    }
}
