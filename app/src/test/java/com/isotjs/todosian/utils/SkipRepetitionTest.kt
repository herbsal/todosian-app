package com.isotjs.todosian.utils

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

class SkipRepetitionTest {
    private val today = LocalDate.of(2026, 3, 10)

    private fun skip(vararg lines: String) = SkipRepetition.apply(lines.toList(), 0, today)

    @Test
    fun movesTheLineItselfAndKeepsItOpen() {
        assertEquals(
            listOf("- [ ] Water ⏰ 2026-03-17 08:00 ➕ 2026-01-02 📅 2026-03-17 🔁 every week 🆔 abc ⛔ xyz", "- [ ] Mow"),
            skip("- [ ] Water ⏰ 2026-03-10 08:00 ➕ 2026-01-02 📅 2026-03-10 🔁 every week 🆔 abc ⛔ xyz", "- [ ] Mow"),
        )
        assertEquals(listOf("- [ ] Water 📅 2026-03-17 🔁 every week"), skip("- [/] Water 📅 2026-03-10 🔁 every week"))
    }

    @Test
    fun theTargetIsTheNextDateThatIsNotPast() {
        fun target(line: String) = SkipRepetition.target(MarkdownParser.parse(listOf(line)).single(), today)?.toString()
        // Long overdue: not one of the dates that were missed too.
        assertEquals("2026-03-12", target("- [ ] Water 📅 2026-02-26 🔁 every week"))
        assertEquals("2026-03-10", target("- [ ] Water 📅 2026-03-03 🔁 every week"))
        // Still ahead: the one after it.
        assertEquals("2026-03-21", target("- [ ] Water 📅 2026-03-14 🔁 every week"))
        assertEquals("2026-03-18", target("- [ ] Water 📅 2026-03-15 🔁 every 3 days when done"))
        assertEquals("2026-03-13", target("- [ ] Water 📅 2026-03-01 🔁 every 3 days when done"))
        assertEquals("2026-03-17", target("- [ ] Water ⏳ 2026-03-10 🔁 every week"))
        assertNull(target("- [ ] Water 📅 2026-03-10 🔁 now and then"))
        assertNull(target("- [ ] Water 📅 2026-03-10"))
        assertNull(target("- [x] Water 📅 2026-03-10 🔁 every week"))
    }

    @Test
    fun subtasksGoAlongAndAreOpenAgain() {
        assertEquals(
            listOf(
                "- [ ] Clean 📅 2026-03-17 🔁 every week",
                "  About the task",
                "  - [ ] Bath 📅 2026-03-16 🆔 b1",
                "    - [ ] Mirror",
                "  - [ ] Filter 📅 2026-03-12 🔁 every month",
                "  - [-] Attic ❌ 2026-03-02",
            ),
            skip(
                "- [ ] Clean 📅 2026-03-10 🔁 every week",
                "  About the task",
                "  - [x] Bath 📅 2026-03-09 🆔 b1 ✅ 2026-03-09",
                "    - [ ] Mirror",
                "  - [ ] Filter 📅 2026-03-12 🔁 every month",
                "  - [-] Attic ❌ 2026-03-02",
            ),
        )
    }
}
