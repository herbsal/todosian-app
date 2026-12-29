package com.isotjs.todosian.utils

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class PostponeCountTest {
    private val monday = LocalDate.of(2026, 3, 9)

    private fun look(before: List<PostponeCount.Entry>, today: LocalDate, vararg lines: String) =
        PostponeCount.look(MarkdownParser.parse(lines.toList()).map { LinkedTask("vault", "note", it) }, before, today)

    private fun day(offset: Long) = monday.plusDays(offset)

    @Test
    fun countsEachDayATaskIsPutOff() {
        var entries = look(emptyList(), monday, "- [ ] Paint fence 📅 ${day(0)}").entries
        for (n in 1..3) {
            val look = look(entries, day(n - 1L), "- [ ] Paint fence 📅 ${day(n.toLong())}")
            assertEquals(listOf(n), look.postponed.map { it.second })
            entries = PostponeCount.decode(PostponeCount.encode(look.entries))
        }
    }

    @Test
    fun countsOncePerDay() {
        val first = look(emptyList(), monday, "- [ ] Paint fence 📅 ${day(-2)}").entries
        val second = look(first, monday, "- [ ] Paint fence 📅 ${day(0)}")
        assertEquals(1, second.postponed.single().second)
        val third = look(second.entries, monday, "- [ ] Paint fence 📅 ${day(1)}")
        assertTrue(third.postponed.isEmpty())
        assertEquals(1, third.entries.single().count)
    }

    @Test
    fun earlierSameDayAndFutureTasksDoNotCount() {
        fun postponed(from: String, to: String) =
            look(look(emptyList(), monday, "- [ ] Paint fence $from").entries, monday, "- [ ] Paint fence $to").postponed
        assertTrue(postponed("📅 ${day(5)}", "📅 ${day(1)}").isEmpty())
        assertTrue(postponed("📅 ${day(5)}", "📅 ${day(9)}").isEmpty())
        assertTrue(postponed("⏰ ${day(0)} 09:00", "⏰ ${day(0)} 10:00").isEmpty())
        assertEquals(1, postponed("⏰ ${day(0)} 09:00", "⏰ ${day(1)} 09:00").size)
        assertEquals(1, postponed("⏳ ${day(0)}", "⏳ ${day(1)}").size)
    }

    @Test
    fun skippingOrFinishingARepetitionDoesNotCount() {
        val before = look(emptyList(), monday, "- [ ] Water plants 🔁 every week 📅 ${day(0)}").entries
            .map { it.copy(count = 2, countedOn = day(-1)) }
        val skipped = look(before, monday, "- [ ] Water plants 🔁 every week 📅 ${day(7)}")
        assertTrue(skipped.postponed.isEmpty())
        assertEquals(2, skipped.entries.single().count)
        val done = look(
            before,
            monday,
            "- [ ] Water plants 🔁 every week 📅 ${day(7)}",
            "- [x] Water plants 🔁 every week 📅 ${day(0)} ✅ ${day(0)}",
        )
        assertTrue(done.postponed.isEmpty())
        assertEquals(0, done.entries.single().count)
        assertEquals(1, look(before, monday, "- [ ] Water plants 🔁 every week 📅 ${day(1)}").postponed.size)
    }

    @Test
    fun keepsTheCountWhenAnIdIsAdded() {
        val before = look(emptyList(), monday, "- [ ] Paint fence 📅 ${day(0)}").entries
        val withId = look(before, monday, "- [ ] Paint fence 🆔 ab12 📅 ${day(1)}")
        assertEquals(1, withId.postponed.single().second)
        // The id then finds the task again even with another text.
        val renamed = look(withId.entries, day(1), "- [ ] Paint the fence 🆔 ab12 📅 ${day(2)}")
        assertEquals(2, renamed.postponed.single().second)
    }

    @Test
    fun tasksThatCannotBeToldApartAreLeftOut() {
        val before = look(emptyList(), monday, "- [ ] Call 📅 ${day(0)}", "- [ ] Call 📅 ${day(3)}")
        assertTrue(before.entries.isEmpty())
    }

    @Test
    fun startsAgainAfterAnAnswerAndForSomeday() {
        val before = look(emptyList(), monday, "- [ ] Paint fence 📅 ${day(0)}").entries.map { it.copy(count = 3) }
        val reset = PostponeCount.reset(before, "note", "Paint fence", monday)
        assertEquals(0, reset.single().count)
        assertTrue(look(reset, monday, "- [ ] Paint fence 📅 ${day(1)}").postponed.isEmpty())
        assertTrue(look(before, monday, "- [ ] Paint fence #someday ⏳ ${day(60)}").entries.isEmpty())
    }
}
