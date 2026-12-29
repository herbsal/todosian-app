package com.isotjs.todosian.utils

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class UnblockedTasksTest {
    private fun tasks(vararg lines: String) = MarkdownParser.parse(lines.toList()).map { LinkedTask("vault", "note", it) }

    private fun look(tasks: List<LinkedTask>, before: Set<String>?) = UnblockedTasks.look(tasks, Dependencies(tasks), before)

    @Test
    fun aTaskIsReportedOnceWhenTheLastOneBeforeItIsDone() {
        val first = look(tasks("- [ ] A 🆔 a1", "- [ ] B 🆔 b1", "- [ ] C ⛔ a1,b1"), null)
        assertEquals(1, first.waiting.size)
        assertTrue(first.freed.isEmpty())
        val second = look(tasks("- [x] A 🆔 a1", "- [ ] B 🆔 b1", "- [ ] C ⛔ a1,b1"), first.waiting)
        assertTrue(second.freed.isEmpty())
        val done = tasks("- [x] A 🆔 a1", "- [-] B 🆔 b1", "- [ ] C ⛔ a1,b1")
        val third = look(done, second.waiting)
        assertEquals(listOf("C"), third.freed.map { it.todo.text })
        assertTrue(look(done, third.waiting).freed.isEmpty())
    }

    @Test
    fun noNewsWhenTheWaitingTaskItselfWasDoneOrNoLongerDepends() {
        val before = look(tasks("- [ ] A 🆔 a1", "- [ ] C ⛔ a1"), null).waiting
        assertTrue(look(tasks("- [ ] A 🆔 a1", "- [x] C ⛔ a1"), before).freed.isEmpty())
        assertTrue(look(tasks("- [ ] A 🆔 a1", "- [ ] C"), before).freed.isEmpty())
    }

    @Test
    fun closedIdsAreThoseOfTasksDoneOrDeleted() {
        val before = listOf("- [ ] A 🆔 a1", "- [ ] B 🆔 b1", "- [ ] C 🆔 c1", "- [x] D 🆔 d1")
        assertEquals(setOf("a1", "b1"), UnblockedTasks.closedIds(before, listOf("- [x] A 🆔 a1", "- [ ] Neu", "- [ ] C 🆔 c1")))
    }
}
