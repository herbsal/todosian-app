package com.isotjs.todosian.utils

/**
 * A task's text after its tag chips were changed. [replaced] maps tags to the words they came
 * from, [ignored] are tags not to be found in the words again.
 */
data class TagChipEdit(val text: String, val replaced: Map<String, String>, val ignored: Set<String>)

/** Changes made on a tag's chip: another value of its group, or ✕. */
object TagChips {
    /**
     * Puts [new] in place of [old], e.g. "30 Min" for "5 Min". [phrase] are the words in [text]
     * that say [old] as long as it is no tag yet. The words stay known, so ✕ brings them back.
     */
    fun swap(
        text: String,
        group: TagGroup,
        old: TagTerm,
        new: TagTerm,
        definitions: TagDefinitions,
        replaced: Map<String, String>,
        ignored: Set<String>,
        phrase: String? = null,
    ): TagChipEdit {
        if (old == new) return TagChipEdit(text, replaced, ignored)
        val oldTag = tagIn(text, old)
        val words = phrase ?: replaced[oldTag]
        val cleared = if (phrase != null) removePhrase(text, phrase) else TagText.toggle(text, group, old)
        val result = if (TagText.hasTerm(cleared, new)) cleared else TagText.toggle(cleared, group, new)
        // Words that stay in the text (a setting) must not set the old tag again.
        val stillFound = TagRecognition.find(result, definitions)
            .filter { it.term == old || group.exclusive && it.group == group }
            .map { it.term.primaryTag }
        return TagChipEdit(
            text = result,
            replaced = (replaced - oldTag).let { if (words == null) it else it + (new.primaryTag to words) },
            ignored = ignored - new.primaryTag + stillFound,
        )
    }

    /** ✕ on the chip of [term]: the tag goes, the words it came from come back as plain words. */
    fun remove(
        text: String,
        term: TagTerm,
        definitions: TagDefinitions,
        replaced: Map<String, String>,
        ignored: Set<String>,
    ): TagChipEdit {
        val tag = tagIn(text, term)
        val words = replaced[tag]
        // After a swap the words say another tag than the one removed: that one stays out too.
        val said = words?.let { TagRecognition.find(it, definitions) }.orEmpty().map { it.term.primaryTag }
        return TagChipEdit(TagRecognition.unsettle(text, tag, words), replaced - tag, ignored + term.primaryTag + said)
    }

    private fun tagIn(text: String, term: TagTerm): String =
        TagText.tagsIn(text).firstOrNull { term.matches(it) }?.let { found -> term.tags.first { it.equals(found, ignoreCase = true) } }
            ?: term.primaryTag

    private fun removePhrase(text: String, phrase: String): String {
        val match = Regex("""(?<![\p{L}\p{N}_#/])${Regex.escape(phrase)}(?![\p{L}\p{N}_])""").find(text) ?: return text
        return text.removeRange(match.range).replace(Regex("""[ \t]{2,}"""), " ").trim()
    }
}
