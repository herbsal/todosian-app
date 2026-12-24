package com.isotjs.todosian.utils

import java.net.URLEncoder

/**
 * Turns Obsidian Markdown into plain CommonMark for the note preview. Only the preview uses it;
 * the note itself is never changed.
 *
 * - `![[Bild.png|300]]` and `![](Bilder/Bild.png)` become images, when [resolveFile] finds the file
 * - `[[Notiz]]`, `[[Notiz|Name]]` and `[[Notiz#Abschnitt]]` become links to [NOTE_LINK_SCHEME]
 * - callouts (`> [!tip] Titel`) become quotes with a bold title
 * - front matter and `%%comments%%` are left out
 * - a single line break stays a line break, and a line right after a list item starts its own
 *   paragraph instead of joining the item (Obsidian has no "lazy" list lines)
 * - tags (`#30min`) are shown as code, so they stand out like in Obsidian
 */
object ObsidianMarkdown {
    /** Links to other notes: `todosian-note:<name>`, the name URL-encoded. */
    const val NOTE_LINK_SCHEME = "todosian-note"

    private val IMAGE_EXTENSIONS = setOf("png", "jpg", "jpeg", "gif", "webp", "bmp", "svg", "avif", "heic")
    private val EMBED = Regex("""!\[\[([^\]|#]+)(?:#[^\]|]*)?(?:\|([^\]]*))?]]""")
    private val WIKILINK = Regex("""(?<!!)\[\[([^\]|#]+)?(#[^\]|]*)?(?:\|([^\]]*))?]]""")
    private val MARKDOWN_IMAGE = Regex("""!\[([^\]]*)]\(\s*<?([^)\s>]+)>?(?:\s+"[^"]*")?\s*\)""")
    private val CALLOUT = Regex("""^(\s*(?:>\s*)+)\[!([\w-]+)][+-]?\s*(.*)$""")
    private val COMMENT = Regex("""%%.*?%%""", RegexOption.DOT_MATCHES_ALL)
    private val FENCE = Regex("""^\s*(```|~~~)""")
    private val LIST_ITEM = Regex("""^\s*([-*+]|\d+[.)])\s""")
    private val HEADING = Regex("""^\s{0,3}#{1,6}(\s|$)""")
    private val HEADING_TEXT = Regex("""^\s{0,3}(#{1,6})\s+(.*?)(?:\s+#+)?\s*$""")
    private val BLOCK_ID = Regex("""\s\^([A-Za-z0-9-]+)\s*$""")
    private val LINK_CHARACTERS = Regex("""[#|^:\\]|%%|\[\[|]]""")
    private val TAG = Regex("""(^|\s)(#[\p{L}\p{N}_/-]*[\p{L}_/-][\p{L}\p{N}_/-]*)""")

    /**
     * [resolveFile] gets a file name or path as written in the note and returns a URI the image
     * loader can open, or null.
     */
    fun prepare(text: String, resolveFile: (String) -> String?): String = prepareAt(text, null, resolveFile).markdown

    /** The note for the preview, and where in [markdown] the wanted line ended up; null when it is not shown. */
    data class Prepared(val markdown: String, val offset: Int?)

    /**
     * Like [prepare], and follows line [lineIndex] of the note: [Prepared.offset] points at its last
     * visible character, which is always inside the line's own text and never its list marker.
     */
    fun prepareAt(text: String, lineIndex: Int?, resolveFile: (String) -> String?): Prepared {
        val source = text.removePrefix("\uFEFF").lines()
        val dropped = frontMatterLines(source)
        val shown = source.drop(dropped)
        val raw = shown.joinToString("\n")
        val body = COMMENT.replace(raw, "")
        val wantedLine = lineIndex?.let { it - dropped }?.takeIf { it in shown.indices }?.let { lineWithoutComments(shown, raw, it) }
        var wantedOut: Int? = null
        val lines = body.lines()
        val out = ArrayList<String>(lines.size + 8)
        var inFence = false
        lines.forEachIndexed { index, line ->
            if (index == wantedLine) wantedOut = out.size
            if (FENCE.containsMatchIn(line)) {
                inFence = !inFence
                out.add(line)
                return@forEachIndexed
            }
            if (inFence) {
                out.add(line)
                return@forEachIndexed
            }
            val previous = lines.getOrNull(index - 1)
            if (previous != null && LIST_ITEM.containsMatchIn(previous) && line.isNotBlank() && !continuesList(line)) {
                out.add("")
                if (index == wantedLine) wantedOut = out.size
            }
            var prepared = markTags(prepareLine(line, resolveFile))
            val next = lines.getOrNull(index + 1)
            if (next != null && next.isNotBlank() && line.isNotBlank() && !HEADING.containsMatchIn(line) &&
                !line.trimStart().startsWith("|") && !FENCE.containsMatchIn(next) &&
                !(LIST_ITEM.containsMatchIn(line) && !continuesList(next))
            ) {
                // Two spaces: a hard line break, as Obsidian shows a single line break.
                prepared = prepared.trimEnd() + "  "
            }
            out.add(prepared)
        }
        val offset = wantedOut?.let { at ->
            val visible = out[at].trimEnd().length
            if (visible == 0) null else out.take(at).sumOf { it.length + 1 } + visible - 1
        }
        return Prepared(out.joinToString("\n"), offset)
    }

    /** Where line [index] of [lines] is once the comments are cut out of [raw]; null when it lies inside one. */
    private fun lineWithoutComments(lines: List<String>, raw: String, index: Int): Int? {
        val start = lines.take(index).sumOf { it.length + 1 }
        var removedBreaks = 0
        for (comment in COMMENT.findAll(raw)) {
            if (comment.range.first >= start) break
            if (comment.range.last >= start) return null
            removedBreaks += comment.value.count { it == '\n' }
        }
        return index - removedBreaks
    }

    /**
     * What to put behind the note's name in a link so Obsidian opens it at line [lineIndex]: the
     * block id at the end of the line (`^id`), else the nearest heading above. Obsidian has no
     * links to lines, so a note without headings gives null. A heading that occurs more than once
     * is named with the headings it belongs to (`Parent#Child`).
     */
    fun anchorOf(lines: List<String>, lineIndex: Int): String? {
        lines.getOrNull(lineIndex)?.let { BLOCK_ID.find(it) }?.let { return "^" + it.groupValues[1] }
        val first = frontMatterLines(lines)
        val names = ArrayList<String>()
        // The headings the current line is in, outermost first, with their level.
        val open = ArrayList<Pair<Int, String>>()
        var path: List<String> = emptyList()
        var inFence = false
        lines.forEachIndexed { index, line ->
            if (index < first) return@forEachIndexed
            if (index == lineIndex) path = open.map { it.second }
            if (FENCE.containsMatchIn(line)) inFence = !inFence
            if (inFence) return@forEachIndexed
            val match = HEADING_TEXT.find(line) ?: return@forEachIndexed
            val name = headingName(match.groupValues[2])
            val level = match.groupValues[1].length
            while (open.isNotEmpty() && open.last().first >= level) open.removeAt(open.lastIndex)
            if (name.isEmpty()) return@forEachIndexed
            open.add(level to name)
            names.add(name)
        }
        val nearest = path.lastOrNull() ?: return null
        return if (names.count { it.equals(nearest, ignoreCase = true) } > 1) path.joinToString("#") else nearest
    }

    /** Obsidian writes the characters with a meaning in links as a space. */
    private fun headingName(text: String): String =
        text.replace(LINK_CHARACTERS, " ").replace(Regex("""\s+"""), " ").trim()

    /** A line that still belongs to the list above it: indented, another item, or a quote/table/heading of its own. */
    private fun continuesList(line: String): Boolean =
        line.first().isWhitespace() || LIST_ITEM.containsMatchIn(line) || line.startsWith(">") ||
            line.startsWith("|") || HEADING.containsMatchIn(line)

    /** Tags outside code become code spans; links and headings are left alone. */
    private fun markTags(line: String): String {
        if (!line.contains('#')) return line
        return line.split('`').mapIndexed { i, part ->
            if (i % 2 == 1) part else TAG.replace(part) { "${it.groupValues[1]}`${it.groupValues[2]}`" }
        }.joinToString("`")
    }

    private fun prepareLine(line: String, resolveFile: (String) -> String?): String {
        var result = CALLOUT.find(line)?.let { match ->
            val (quote, type, title) = match.destructured
            val heading = title.ifBlank { type.replaceFirstChar { it.uppercase() } }
            "$quote**${heading.trim()}**"
        } ?: line
        // Markdown images first: the images made from embeds below carry content:// URIs.
        result = MARKDOWN_IMAGE.replace(result) { match ->
            val target = match.groupValues[2]
            if (target.contains("://") || target.startsWith("data:")) {
                // Web images are never loaded: the app has no network access.
                "*${escape(match.groupValues[1].ifBlank { target })}*"
            } else {
                val decoded = runCatching { java.net.URLDecoder.decode(target, "UTF-8") }.getOrDefault(target)
                resolveFile(decoded)?.let { "![${match.groupValues[1]}]($it)" } ?: "*${escape(match.groupValues[1].ifBlank { decoded })}*"
            }
        }
        result = EMBED.replace(result) { match ->
            val target = match.groupValues[1].trim()
            if (isImage(target)) {
                resolveFile(target)?.let { "![${escape(target)}]($it)" } ?: "*${escape(target)}*"
            } else {
                // An embedded note: shown as a link, the preview does not nest notes.
                noteLink(target, match.groupValues[2].ifBlank { target })
            }
        }
        result = WIKILINK.replace(result) { match ->
            val target = match.groupValues[1].trim()
            val heading = match.groupValues[2].removePrefix("#").trim()
            val alias = match.groupValues[3].trim()
            val label = alias.ifEmpty { if (target.isEmpty()) heading else if (heading.isEmpty()) target else "$target › $heading" }
            if (target.isEmpty()) escape(label) else noteLink(target, label)
        }
        return result
    }

    private fun noteLink(target: String, label: String): String =
        "[${escape(label)}]($NOTE_LINK_SCHEME:${URLEncoder.encode(target, "UTF-8").replace("+", "%20")})"

    /** The note name of a link made by [prepare], or null for any other link. */
    fun noteOfLink(link: String): String? =
        link.takeIf { it.startsWith("$NOTE_LINK_SCHEME:") }
            ?.removePrefix("$NOTE_LINK_SCHEME:")
            ?.let { runCatching { java.net.URLDecoder.decode(it, "UTF-8") }.getOrNull() }

    fun isImage(name: String): Boolean = name.substringAfterLast('.', "").lowercase() in IMAGE_EXTENSIONS

    private fun escape(text: String): String = text.replace("[", "\\[").replace("]", "\\]")

    /** How many lines at the start of the note are front matter. */
    private fun frontMatterLines(lines: List<String>): Int {
        val first = lines.firstOrNull()?.removePrefix("\uFEFF") ?: return 0
        if (!first.startsWith("---") || first.trim() != "---") return 0
        val end = lines.drop(1).indexOfFirst { it.trim() == "---" || it.trim() == "..." }
        return if (end < 0) 0 else end + 2
    }
}
