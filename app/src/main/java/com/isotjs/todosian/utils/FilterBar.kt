package com.isotjs.todosian.utils

/** What is chosen in a filter bar: at most one quick view (by [viewKeyOf]) and any number of tags. */
data class FilterSelection(val viewKey: String? = null, val tagKeys: Set<String> = emptySet()) {
    fun toggleView(key: String): FilterSelection = copy(viewKey = key.takeIf { it != viewKey })

    fun toggleTag(key: String): FilterSelection = copy(tagKeys = if (key in tagKeys) tagKeys - key else tagKeys + key)

    /** One string for saved state and navigation; empty when nothing is chosen. */
    fun encode(): String = if (this == NONE) "" else (listOf(viewKey.orEmpty()) + tagKeys).joinToString(SEPARATOR)

    companion object {
        private const val SEPARATOR = "\u001F"
        val NONE = FilterSelection()

        fun decode(raw: String?): FilterSelection {
            if (raw.isNullOrEmpty()) return NONE
            val parts = raw.split(SEPARATOR)
            return FilterSelection(parts.first().ifEmpty { null }, parts.drop(1).filter { it.isNotEmpty() }.toSet())
        }

        /** Views are chosen by name, so a choice survives switching between vaults that both define it. */
        fun viewKeyOf(view: SavedView): String = view.name.trim().lowercase()
    }
}

/**
 * Per-device setup of the filter bar. Quick views are favorites unless listed in [hiddenViews];
 * tags only when listed in [favoriteTags]. [order] holds the chip keys in the chosen order.
 */
data class FilterBarSettings(
    val hiddenViews: Set<String> = emptySet(),
    val favoriteTags: Set<String> = emptySet(),
    val order: List<String> = emptyList(),
) {
    fun toggleView(key: String): FilterBarSettings =
        copy(hiddenViews = if (key in hiddenViews) hiddenViews - key else hiddenViews + key)

    fun toggleTag(key: String): FilterBarSettings =
        copy(favoriteTags = if (key in favoriteTags) favoriteTags - key else favoriteTags + key)

    /** Moves the chip at [index] of [chips] (all chips in their present order) by [by] places. */
    fun move(chips: List<FilterChipItem>, index: Int, by: Int): FilterBarSettings {
        val target = index + by
        if (index !in chips.indices || target !in chips.indices) return this
        val keys = chips.map { it.key }.toMutableList()
        keys.add(target, keys.removeAt(index))
        return copy(order = keys)
    }

    fun encode(): String = listOf(hiddenViews, favoriteTags, order).joinToString("\n") { it.joinToString(SEPARATOR) }

    companion object {
        private const val SEPARATOR = "\u001F"

        fun decode(raw: String?): FilterBarSettings {
            if (raw.isNullOrEmpty()) return FilterBarSettings()
            val parts = raw.split("\n").map { line -> line.split(SEPARATOR).filter { it.isNotEmpty() } }
            return FilterBarSettings(
                hiddenViews = parts.getOrNull(0).orEmpty().toSet(),
                favoriteTags = parts.getOrNull(1).orEmpty().toSet(),
                order = parts.getOrNull(2).orEmpty(),
            )
        }
    }
}

/** A task as the filter sees it; [listPath] is the path of its list inside [vault]. */
data class FilterTask(
    val text: String,
    val definitions: TagDefinitions,
    val vault: String? = null,
    val listPath: String? = null,
)

/** The filter in force: tasks must belong to [view], if any, and match [terms] (see [TagFilter]). */
data class TaskFilter(val view: SavedView? = null, val terms: List<FilterTerm> = emptyList()) {
    val isActive: Boolean get() = view != null || terms.isNotEmpty()

    fun matches(text: String, vault: String?, listPath: String?): Boolean =
        (view == null || view.matches(text, vault, listPath)) && TagFilter.matches(text, terms)

    fun matches(task: FilterTask): Boolean = matches(task.text, task.vault, task.listPath)

    /**
     * This filter as the alternatives of a new quick view, or null when there is nothing new to
     * save or the views note cannot express it: it has no "and" between keywords of one group, and
     * a view limited to folders belongs to its vault.
     */
    fun asViewAlternatives(): List<List<String>>? {
        if (terms.isEmpty()) return null
        val tags = terms.map { it.tags.first() }
        if (view == null) return listOf(tags)
        val views = listOf(view) + view.sameNamed
        if (views.any { it.folders.isNotEmpty() }) return null
        val groups = terms.mapNotNull { it.group?.lowercase() }.toSet()
        if (views.any { v -> v.terms.any { it.group?.lowercase() in groups } }) return null
        return views.flatMap { it.alternatives }.map { alternative -> (alternative.map { it.tags.first() } + tags).distinctBy { it.lowercase() } }.distinct()
    }
}

/** One chip of the filter bar. */
sealed interface FilterChipItem {
    val key: String

    data class View(val view: SavedView) : FilterChipItem {
        val viewKey: String = FilterSelection.viewKeyOf(view)
        override val key: String = "view:$viewKey"
    }

    data class Tag(val term: FilterTerm, val icon: String) : FilterChipItem {
        override val key: String = "tag:${term.key}"
    }

    /** Opens its [terms] or, for [VIEWS_KEY], its [views]. [name] is null for tags without a group. */
    data class Group(
        override val key: String,
        val name: String?,
        val icon: String,
        val terms: List<FilterTerm> = emptyList(),
        val views: List<SavedView> = emptyList(),
    ) : FilterChipItem

    companion object {
        /** Quick views that are not favorites. */
        const val VIEWS_KEY = "views"

        /** Tags without a group and tags that are not in the tag note. */
        const val OTHER_KEY = "other"

        fun groupKey(name: String?): String = if (name == null) OTHER_KEY else "group:${name.lowercase()}"
    }
}

/** The chips of a filter bar, the filter chosen with them, and how many of the tasks it shows. */
data class FilterBarModel(val chips: List<FilterChipItem>, val filter: TaskFilter, val shown: Int, val total: Int)

/** Builds the filter bar shared by daily focus, lists, calendar and an open list. */
object FilterBar {
    private const val OTHER_ICON = "🏷"

    /**
     * [definitions] are the tag notes in reach, so that favorites show even when no task has them;
     * groups list the tags used in [tasks], favorites and chosen ones.
     */
    fun build(
        tasks: List<FilterTask>,
        definitions: Collection<TagDefinitions>,
        views: List<SavedView>,
        settings: FilterBarSettings,
        selection: FilterSelection,
    ): FilterBarModel {
        val used = TagFilter.termsFor(tasks.map { it.text to it.definitions }, definitions) {
            it in settings.favoriteTags || it in selection.tagKeys
        }
        // A chosen tag without a note stays when its last task is done; otherwise the filter would silently end.
        val gone = (selection.tagKeys - used.map { it.key }.toSet()).map { FilterTerm(it, it.removePrefix("#"), null, listOf(it)) }
        val terms = used + gone
        val filter = TaskFilter(
            view = views.firstOrNull { FilterSelection.viewKeyOf(it) == selection.viewKey },
            terms = terms.filter { it.key in selection.tagKeys },
        )
        val chips = chipsOf(terms, tasks.map { it.definitions }.distinct() + definitions, views, settings)
        return FilterBarModel(chips, filter, shown = tasks.count(filter::matches), total = tasks.size)
    }

    /** Every chip there can be, in order, for the settings. */
    fun available(definitions: Collection<TagDefinitions>, views: List<SavedView>, settings: FilterBarSettings): List<FilterChipItem> {
        val chips = chipsOf(TagFilter.termsFor(emptyList(), definitions) { true }, definitions, views, settings)
        if (chips.any { it.key == FilterChipItem.OTHER_KEY }) return chips
        return arrange(chips + FilterChipItem.Group(FilterChipItem.OTHER_KEY, null, OTHER_ICON), settings.order)
    }

    /** How many tasks each tag of [group] would show, given what is chosen in the other groups. */
    fun counts(tasks: List<FilterTask>, filter: TaskFilter, group: FilterChipItem.Group): Map<String, Int> =
        group.terms.associate { term ->
            val rest = filter.terms.filter { if (term.group == null) it.key != term.key else it.group != term.group }
            val single = filter.copy(terms = rest + term)
            term.key to tasks.count(single::matches)
        }

    private fun chipsOf(
        terms: List<FilterTerm>,
        definitions: Collection<TagDefinitions>,
        views: List<SavedView>,
        settings: FilterBarSettings,
    ): List<FilterChipItem> {
        val icons = mutableMapOf<String, String>()
        definitions.distinct().forEach { note ->
            note.groups.forEach { group -> group.name?.let { icons.getOrPut(it.lowercase()) { TagDisplay.iconFor(group) } } }
        }
        fun iconOf(group: String?) = group?.let { icons[it.lowercase()] } ?: OTHER_ICON

        val (favorites, otherViews) = views.distinctBy(FilterSelection::viewKeyOf)
            .partition { FilterSelection.viewKeyOf(it) !in settings.hiddenViews }
        val groups = terms.groupBy { it.group }.map { (name, groupTerms) ->
            FilterChipItem.Group(FilterChipItem.groupKey(name), name, iconOf(name), terms = groupTerms)
        }
        val chips = favorites.map { FilterChipItem.View(it) } +
            terms.filter { it.key in settings.favoriteTags }.map { FilterChipItem.Tag(it, iconOf(it.group)) } +
            listOf(FilterChipItem.Group(FilterChipItem.VIEWS_KEY, null, "", views = otherViews)).filter { otherViews.isNotEmpty() } +
            groups.sortedBy { it.name == null }
        return arrange(chips, settings.order)
    }

    /** [chips] in the chosen [order]; new ones go behind the last chip of their kind. */
    private fun arrange(chips: List<FilterChipItem>, order: List<String>): List<FilterChipItem> {
        val position = order.withIndex().associate { (index, key) -> key to index }
        val (known, new) = chips.partition { it.key in position }
        if (known.isEmpty()) return chips
        val result = known.sortedBy { position.getValue(it.key) }.toMutableList()
        new.forEach { chip ->
            val last = result.indexOfLast { it::class == chip::class }
            result.add(if (last >= 0) last + 1 else if (chip is FilterChipItem.Group) result.size else 0, chip)
        }
        return result
    }
}
