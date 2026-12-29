package com.isotjs.todosian.utils

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DependenciesTest {
    private fun tasks(vararg notes: Pair<String, List<String>>, vault: String = "v"): List<LinkedTask> =
        notes.flatMap { (note, lines) -> MarkdownParser.parse(lines).map { LinkedTask(vault, note, it) } }

    private fun List<LinkedTask>.named(text: String) = single { it.todo.text == text }

    private fun Dependencies.blockers(task: LinkedTask) = blockersOf(task.vault, task.todo).map { it.todo.text }

    @Test
    fun waitsUntilAllAreDone() {
        val open = tasks("a" to listOf("- [ ] Buy 🆔 buy", "- [x] Measure 🆔 mea"), "b" to listOf("- [ ] Build ⛔ buy,mea"))
        val links = Dependencies(open)
        assertEquals(listOf("Buy"), links.blockers(open.named("Build")))
        assertEquals(listOf("Build"), links.waitersOf(open.named("Buy").key).map { it.todo.text })
        assertTrue(links.waitersOf(open.named("Measure").key).isEmpty())
        val done = tasks("a" to listOf("- [-] Buy 🆔 buy", "- [x] Measure 🆔 mea"), "b" to listOf("- [ ] Build ⛔ buy,mea"))
        assertFalse(Dependencies(done).isWaiting(done.named("Build")))
    }

    @Test
    fun unknownIdsAndOtherVaultsHoldNothingUp() {
        val here = tasks("a" to listOf("- [ ] Build ⛔ buy,gone"))
        val links = Dependencies(here + tasks("b" to listOf("- [ ] Buy 🆔 buy"), vault = "other"))
        assertFalse(links.isWaiting(here.single()))
    }

    @Test
    fun tasksInACircleAreFree() {
        val all = tasks("a" to listOf("- [ ] A 🆔 a ⛔ b", "- [ ] B 🆔 b ⛔ a", "- [ ] C ⛔ a", "- [ ] Self 🆔 s ⛔ s"))
        val links = Dependencies(all)
        assertEquals(listOf("C"), links.waiting().map { it.todo.text })
        assertTrue(links.waitersOf(all.named("B").key).isEmpty())
    }

    @Test
    fun subtasksDoNotWaitAlong() {
        val all = tasks("a" to listOf("- [ ] Buy 🆔 buy", "- [ ] Build ⛔ buy", "\t- [ ] Read the manual"))
        assertEquals(listOf("Build"), Dependencies(all).waiting().map { it.todo.text })
    }

    @Test
    fun showsTheFirstOfAChainForWhatIsDue() {
        val all = tasks(
            "a" to listOf("- [ ] Order 🆔 ord", "- [ ] Fetch 🆔 fet ⛔ ord", "- [ ] Build ⛔ fet 📅 2026-03-10", "- [ ] Paint ⛔ ord 📅 2026-03-09", "- [ ] Later ⛔ fet 📅 2026-05-01"),
        )
        val held = Dependencies(all).holdingUp { task -> DailyFocusFilter.dayOf(task.todo)?.let { it <= "2026-03-10" } == true }
        assertEquals(listOf("Order" to "Paint"), held.values.map { it.blocker.todo.text to it.waiter.todo.text })
    }

    @Test
    fun noCirclesCanBeSetUp() {
        val all = tasks("a" to listOf("- [ ] A 🆔 a", "- [ ] B 🆔 b ⛔ a", "- [ ] C 🆔 c ⛔ b", "- [ ] D"))
        val links = Dependencies(all)
        assertFalse(links.canWaitFor(all.named("A"), all.named("C")))
        assertFalse(links.canWaitFor(all.named("A"), all.named("A")))
        assertTrue(links.canWaitFor(all.named("C"), all.named("A")))
        assertTrue(links.canWaitFor(all.named("D"), all.named("C")))
        assertTrue(links.canWaitFor(all.named("A"), all.named("D")))
    }

    @Test
    fun choicesAreOpenTasksThatWouldNotWaitForTheTaskInTurn() {
        fun of(note: String, vararg lines: String) = MarkdownParser.parse(lines.toList()).map { LinkedTask("vault", note, it) }
        val here = of("b", "- [ ] Regal bauen 🆔 r1", "- [ ] Regal kaufen 🆔 k1", "- [ ] Regal einräumen ⛔ r1", "- [x] Regal messen")
        val there = of("a", "- [ ] Schrauben für Regal", "- [ ] Lampe") + MarkdownParser.parse(listOf("- [ ] Regal fremd")).map { LinkedTask("other", "c", it) }
        val links = Dependencies(there + here)
        assertEquals(listOf("Regal kaufen", "Schrauben für Regal"), links.choicesFor(here[0], "regal").map { it.todo.text })
        assertEquals(listOf("Schrauben für Regal"), links.choicesFor(here[0], "regal", setOf(here[1].key)).map { it.todo.text })
        val waiting = here[2]
        assertEquals(listOf("Regal kaufen"), links.choicesFor(waiting, "Regal k").map { it.todo.text })
    }

    @Test
    fun aNewTaskCanWaitFromTheStart() {
        val lines = listOf("- [ ] Regal kaufen 🆔 k1")
        val meta = MarkdownParser.TasksMeta(dueDate = "2026-12-30", dependsOn = listOf("k1"))
        val added = MarkdownParser.addTodo(lines, "Regal bauen", meta = meta, enableTasksPlugin = true)
        val tasks = MarkdownParser.parse(added).map { LinkedTask("vault", "note", it) }
        val waiting = Dependencies(tasks).waiting().single()
        assertEquals("Regal bauen", waiting.todo.text)
        assertEquals("2026-12-30", waiting.todo.dueDate)
    }
}
