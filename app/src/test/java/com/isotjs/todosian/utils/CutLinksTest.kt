package com.isotjs.todosian.utils

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CutLinksTest {
    private val lines = listOf(
        "- [ ] Regal kaufen 🆔 k1",
        "- [ ] Regal bauen 📅 2026-12-30 🆔 b1 ⛔ k1,s1",
        "- [ ] Schrauben kaufen 🆔 s1",
        "- [ ] Regal einräumen ⛔ b1",
        "- [ ] Regal streichen ⛔ f1",
        "- [x] Farbe kaufen 🆔 f1",
    )
    private val tasks = MarkdownParser.parse(lines).map { LinkedTask("one", "note", it) }

    private fun moving(vararg index: Int) = index.map { TaskKey("note", it) }.toSet()

    @Test
    fun linksInBothDirectionsEndInAnotherVault() {
        val cut = CutLinks.of(tasks, moving(1), "two")
        assertEquals(listOf(setOf("k1", "s1")), cut.moved.map { it.ids })
        assertEquals(listOf("Regal kaufen", "Schrauben kaufen"), cut.moved.single().blockers.map { it.todo.text })
        assertEquals(listOf("Regal einräumen"), cut.left.map { it.waiter.todo.text })
        val unlinked = CutLinks.removed(lines, cut.moved + cut.left)
        assertEquals("- [ ] Regal bauen 📅 2026-12-30 🆔 b1", unlinked[1])
        assertEquals("- [ ] Regal einräumen", unlinked[3])
        assertEquals(lines[0], unlinked[0])
    }

    @Test
    fun linksBetweenTasksThatMoveTogetherStay() {
        val cut = CutLinks.of(tasks, moving(0, 1, 3), "two")
        assertEquals(setOf("s1"), cut.moved.single().ids)
        assertTrue(cut.left.isEmpty())
        assertEquals("- [ ] Regal bauen 📅 2026-12-30 🆔 b1 ⛔ k1", CutLinks.removed(lines, cut.moved)[1])
    }

    @Test
    fun nothingToAskWithinAVaultOrForFinishedTasks() {
        assertTrue(CutLinks.of(tasks, moving(1), "one").isEmpty)
        assertTrue(CutLinks.of(tasks, moving(4), "two").isEmpty)
        assertTrue(CutLinks.of(tasks, moving(5), "two").isEmpty)
    }

    @Test
    fun aCopyOnlyLosesItsOwnLinks() {
        val cut = CutLinks.of(tasks, moving(1), "two", copy = true)
        assertEquals(setOf("k1", "s1"), cut.moved.single().ids)
        assertTrue(cut.left.isEmpty())
        val copied = MarkdownParser.tryCopyTodoLine(lines, 1, emptyList(), withoutLinksTo = cut.moved.single().ids)!!.second
        assertEquals(listOf("- [ ] Regal bauen 📅 2026-12-30"), copied.filter { it.isNotBlank() })
    }

    @Test
    fun deletingAListFreesOnlyTasksOfOtherLists() {
        val other = MarkdownParser.parse(listOf("- [ ] Lampe aufhängen ⛔ k1", "- [ ] Lampe putzen ⛔ f1")).map { LinkedTask("one", "other", it) }
        val freed = CutLinks.whenDeleting("note", tasks + other)
        assertEquals(listOf("Lampe aufhängen"), freed.map { it.waiter.todo.text })
        assertTrue(CutLinks.whenDeleting("other", tasks + other).isEmpty())
    }
}
