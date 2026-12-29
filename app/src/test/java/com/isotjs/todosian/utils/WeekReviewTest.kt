package com.isotjs.todosian.utils

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class WeekReviewTest {
    private val sunday = LocalDate.of(2026, 12, 27)

    private fun review(vararg lines: String): WeekReview<String> {
        val tree = TaskTree(MarkdownParser.parse(lines.toList()))
        val review = WeekReview.of(tree.todos, sunday, { it }, tree::parentOf)
        return WeekReview(
            review.done.map { it.text },
            review.leftOver.map { it.text },
            review.ahead.mapValues { (_, day) -> day.map { it.text } },
        )
    }

    @Test
    fun countsWhatWasFinishedInTheLastSevenDays() {
        val review = review(
            "- [x] A ✅ 2026-12-21",
            "- [x] B ✅ 2026-12-27",
            "- [x] C ✅ 2026-12-20",
            "- [x] D",
            "- [-] E ❌ 2026-12-26",
        )
        assertEquals(listOf("B", "A"), review.done)
    }

    @Test
    fun aTaskAndItsSubtasksCountAsOne() {
        val finished = review("- [x] A ✅ 2026-12-22", "  - [x] A1 ✅ 2026-12-22")
        assertEquals(listOf("A"), finished.done)
        val openParent = review("- [ ] A", "  - [x] A1 ✅ 2026-12-22")
        assertEquals(listOf("A1"), openParent.done)
    }

    @Test
    fun showsWhatWasLeftOverThisWeek() {
        val review = review(
            "- [ ] A 📅 2026-12-26",
            "- [ ] B 📅 2026-12-20",
            "- [ ] C 📅 2026-12-19",
            "- [ ] D 📅 2026-12-27",
            "- [ ] E",
        )
        assertEquals(listOf("B", "A"), review.leftOver)
    }

    @Test
    fun groupsTheNextSevenDays() {
        val review = review(
            "- [ ] A 📅 2027-01-03",
            "- [ ] B ⏳ 2026-12-28",
            "- [ ] C ⏰ 2026-12-28 09:00",
            "- [ ] D 📅 2027-01-04",
        )
        assertEquals(mapOf(LocalDate.of(2026, 12, 28) to listOf("B", "C"), LocalDate.of(2027, 1, 3) to listOf("A")), review.ahead)
        assertEquals(3, review.aheadCount)
    }

    @Test
    fun aWeekWithoutAnythingIsEmpty() {
        assertTrue(review("- [ ] A", "- [x] B ✅ 2026-11-01").isEmpty)
        assertFalse(review("- [ ] A 📅 2026-12-28").isEmpty)
    }
}
