package com.isotjs.todosian.utils

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime

class DailyQuestionTest {
    private val wednesday = LocalDate.of(2026, 12, 23)
    private val friday = LocalDate.of(2026, 12, 25)
    private val morning = LocalTime.of(9, 0)
    private val evening = LocalTime.of(20, 0)

    private fun answers(line: String, day: LocalDate, time: LocalTime) =
        DailyQuestion.answersFor(MarkdownParser.parse(listOf(line)).single(), day, time)

    private fun dayOf(answer: QuestionAnswer, today: LocalDate) =
        (DailyQuestion.decisionFor(answer, today, somedayMonths = 3) as TaskDecision.MoveTo).day

    @Test
    fun todayIsOfferedUntilTheAfternoon() {
        assertEquals(QuestionAnswer.TODAY, answers("- [ ] Task", wednesday, morning).first())
        assertEquals(QuestionAnswer.TOMORROW, answers("- [ ] Task", wednesday, LocalTime.of(15, 0)).first())
    }

    @Test
    fun theSecondAnswerIsNeverTheFirstDayAgain() {
        assertEquals(QuestionAnswer.THIS_WEEK, answers("- [ ] Task", wednesday, evening)[1])
        assertEquals(QuestionAnswer.THIS_WEEK, answers("- [ ] Task", friday, morning)[1])
        assertEquals(QuestionAnswer.NEXT_WEEK, answers("- [ ] Task", friday, evening)[1])
        assertEquals(QuestionAnswer.THIS_WEEK, answers("- [ ] Task", friday.plusDays(1), morning)[1])
        assertEquals(QuestionAnswer.NEXT_WEEK, answers("- [ ] Task", friday.plusDays(1), evening)[1])
        assertEquals(QuestionAnswer.NEXT_WEEK, answers("- [ ] Task", friday.plusDays(2), evening)[1])
    }

    @Test
    fun repeatingTasksAreSkippedInsteadOfPutOff() {
        assertEquals(QuestionAnswer.SOMEDAY, answers("- [ ] Task 📅 2026-12-01", wednesday, evening).last())
        assertEquals(QuestionAnswer.SKIP, answers("- [ ] Task 🔁 every week 📅 2026-12-01", wednesday, evening).last())
        assertEquals(2, answers("- [ ] Task 🔁 now and then 📅 2026-12-01", wednesday, evening).size)
    }

    @Test
    fun answersAreResolvedOnTheDayTheyAreGiven() {
        assertEquals(LocalDate.of(2026, 12, 24), dayOf(QuestionAnswer.TOMORROW, wednesday))
        assertEquals(LocalDate.of(2026, 12, 26), dayOf(QuestionAnswer.THIS_WEEK, wednesday))
        assertEquals(LocalDate.of(2027, 1, 2), dayOf(QuestionAnswer.NEXT_WEEK, wednesday))
        assertEquals(LocalDate.of(2027, 1, 2), dayOf(QuestionAnswer.NEXT_WEEK, friday.plusDays(2)))
        assertEquals(TaskDecision.Someday(LocalDate.of(2027, 3, 23)), DailyQuestion.decisionFor(QuestionAnswer.SOMEDAY, wednesday, 3))
    }

    @Test
    fun anAskedTaskRestsForSevenDays() {
        val asked = mapOf("a" to wednesday.minusDays(6), "b" to wednesday.minusDays(7))
        assertEquals(listOf("b", "c"), DailyQuestion.open(listOf("a", "b", "c", "c"), { it }, asked, wednesday))
        assertEquals(setOf("a"), DailyQuestion.stillResting(asked, wednesday).keys)
    }

    @Test
    fun theSameTaskInAnotherNoteIsAnotherQuestion() {
        assertNotEquals(DailyQuestion.keyOf("list-1", "Task"), DailyQuestion.keyOf("list-2", "Task"))
    }
}
