package com.isotjs.todosian.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import java.io.IOException

class ConfigNotesHashTest {

    private val tree = mutableMapOf(
        "root" to listOf(file("inbox", "Inbox.md"), folder("config", "Todosian")),
        "config" to listOf(file("tags", "Tags.md"), file("views", "Views.md"), file("hidden", "Hidden.md"), folder("reminders", "Reminders")),
        "reminders" to listOf(file("standard", "Standard.md")),
    )
    private val contents = mutableMapOf(
        "inbox" to "- [ ] Water the plants",
        "tags" to "## Energy\n- Low: #low",
        "views" to "- Quick: #low",
        "hidden" to "- Archive/",
        "standard" to "## #low\n- 09:00",
    )

    private fun file(id: String, name: String) = DocumentEntry(id, name, isDirectory = false)

    private fun folder(id: String, name: String) = DocumentEntry(id, name, isDirectory = true)

    private fun hash() = configNotesHash("root", { tree[it].orEmpty() }) { contents.getValue(it).toByteArray() }

    @Test
    fun `unchanged notes keep the hash, whatever the order of the listing`() {
        val before = hash()
        tree["config"] = tree.getValue("config").reversed()

        assertEquals(before, hash())
    }

    @Test
    fun `tags, views, hidden lists and profiles each change the hash`() {
        listOf("tags", "views", "hidden", "standard").forEach { id ->
            val before = hash()
            contents[id] = contents.getValue(id) + "\n- More: #more"

            assertNotEquals(id, before, hash())
        }
    }

    @Test
    fun `a new or removed profile changes the hash`() {
        val before = hash()
        contents["quiet"] = ""
        tree["reminders"] = listOf(file("standard", "Standard.md"), file("quiet", "Quiet.md"))
        val added = hash()
        tree["reminders"] = listOf(file("quiet", "Quiet.md"))
        val removed = hash()

        assertEquals(3, setOf(before, added, removed).size)
    }

    @Test
    fun `task notes, conflict copies and other files do not count`() {
        val before = hash()
        contents["inbox"] = "- [x] Water the plants"
        tree["config"] = tree.getValue("config") + file("copy", "Tags.sync-conflict-1.md") + file("other", "Readme.md")
        tree["reminders"] = tree.getValue("reminders") + file("copy", "Standard.sync-conflict-1.md")

        assertEquals(before, hash())
    }

    @Test
    fun `a vault without Todosian folder differs from one with it`() {
        val before = hash()
        tree["root"] = listOf(file("inbox", "Inbox.md"))

        assertNotEquals(before, hash())
    }

    @Test
    fun `an unreadable note is reported instead of looking like a change`() {
        assertThrows(IOException::class.java) {
            configNotesHash("root", { tree[it].orEmpty() }) { throw IOException(it) }
        }
    }
}
