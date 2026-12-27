package com.isotjs.todosian.utils

/** Changes to a whole task text that keep an Obsidian `^block-id` at its very end. */
object TaskText {
    private val blockId = Regex("""\s\^[A-Za-z0-9-]+\s*$""")

    /** The block id with the space before it, or "". */
    fun blockIdOf(text: String): String = blockId.find(text)?.value.orEmpty()

    /** [text] with the tag [item], unless it is there already. */
    fun withTag(text: String, item: PassOn): String {
        if (item.isIn(text)) return text
        val id = blockIdOf(text)
        return TagText.join(text.removeSuffix(id).trimEnd(), listOf(item.tag)) + id.trimEnd()
    }

    /** [clearer] is another wording of [asked]; tags that [current] got since then are kept. */
    fun withTagsSince(clearer: String, asked: String, current: String): String {
        val before = TagText.tagsIn(asked).map { it.lowercase() }
        return TagText.tagsIn(current).filter { it.lowercase() !in before }.fold(clearer) { acc, tag -> withTag(acc, PassOn(tag)) }
    }

    /** No tag of [asked] was taken off [current]. */
    fun keepsTags(asked: String, current: String): Boolean {
        val now = TagText.tagsIn(current).map { it.lowercase() }
        return TagText.tagsIn(asked).all { it.lowercase() in now }
    }
}
