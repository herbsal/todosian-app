package com.isotjs.todosian.utils

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Collections

class NotePlacesTest {
    private val party = """
        ## Before
        It starts at three.
        - [ ] Invite
          - [ ] Collect addresses
        - [ ] Drinks
        ## On the day
        - [ ] Tables
        - [ ] Grill
          - [ ] Coal
          From ten
    """.trimIndent().lines()

    private val difficult = """
        ---
        title: x
        ---
        Intro
        second line
        - [ ] One #a 📅 2027-01-01
        	- [ ] Below
        	  its note

        	  one more note
        - [x] Two
        Text right after
        1. Item
           - [ ] Task in the item
        - plain
          - [ ] below a plain item
        | a | b |
        |---|---|
        | 1 | 2 |
        %%
        - [ ] in a comment

        still in it
        %%
        ```tasks
        not done

        - [ ] in code
        ```
        - [ ] With code
          ```
        not indented
          ```
        > [!tip] Hint
        > quoted
        ## Empty

        ## End

            - [ ] indented below nothing
        - [ ] Last
        closing words

    """.trimIndent().lines()

    private fun kinds(lines: List<String>) = NotePlaces(lines).blocks.map { it.kind }

    private fun lineOf(lines: List<String>, text: String) = lines.indexOfFirst { it.contains(text) }

    @Test
    fun a_task_moves_with_its_subtasks_and_notes() {
        val places = NotePlaces(party, lineOf(party, "Grill"))
        val drinks = places.blocks.indexOfFirst { party[it.from].contains("Drinks") }

        assertEquals(
            """
            ## Before
            It starts at three.
            - [ ] Invite
              - [ ] Collect addresses
            - [ ] Drinks
            - [ ] Grill
              - [ ] Coal
              From ten
            ## On the day
            - [ ] Tables
            """.trimIndent().lines(),
            places.moved(places.below(drinks)),
        )
    }

    @Test
    fun a_task_moves_down() {
        val places = NotePlaces(party, lineOf(party, "Invite"))

        assertEquals(party.filterIndexed { i, _ -> i !in 2..3 } + party.subList(2, 4), places.moved(places.blocks.size))
    }

    @Test
    fun its_own_place_changes_nothing() {
        val places = NotePlaces(party, lineOf(party, "Drinks"))

        assertEquals(party, places.moved(places.current!!))
    }

    @Test
    fun a_subtask_has_no_places() {
        assertNull(NotePlaces(party, lineOf(party, "Coal")).taken)
    }

    @Test
    fun blocks_stay_whole() {
        assertEquals(
            listOf(
                NoteBlockKind.PROPERTIES, NoteBlockKind.TEXT, NoteBlockKind.TASK, NoteBlockKind.TASK, NoteBlockKind.TEXT,
                NoteBlockKind.LIST_ITEM, NoteBlockKind.LIST_ITEM, NoteBlockKind.TABLE, NoteBlockKind.COMMENT, NoteBlockKind.CODE,
                NoteBlockKind.TASK, NoteBlockKind.QUOTE, NoteBlockKind.HEADING, NoteBlockKind.HEADING, NoteBlockKind.TASK,
                NoteBlockKind.TASK, NoteBlockKind.TEXT,
            ),
            kinds(difficult),
        )
    }

    @Test
    fun a_new_first_task_joins_the_list_below_the_blank_line() {
        val note = listOf("Text", "", "- [ ] A", "- [ ] B")

        assertEquals(listOf("Text", "", "- [ ] B", "- [ ] A"), NotePlaces(note, 3).moved(1))
    }

    @Test
    fun text_below_a_task_is_kept_apart() {
        val note = listOf("First", "- [ ] A", "Second", "Third", "# End")

        assertEquals(listOf("First", "", "Second", "Third", "# End", "- [ ] A"), NotePlaces(note, 1).moved(3))
        assertEquals(listOf("- [ ] New", "", "First"), NotePlaces(listOf("First")).inserted(0, listOf("- [ ] New")))
    }

    @Test
    fun an_empty_note_has_one_place() {
        val places = NotePlaces(emptyList())

        assertEquals(listOf(0), places.gaps)
        assertEquals(listOf("- [ ] New"), places.inserted(0, listOf("- [ ] New")))
    }

    @Test
    fun a_task_never_goes_above_the_properties() {
        assertTrue(0 !in NotePlaces(difficult).gaps)
    }

    /** Every task at every place: all other tasks, texts and their order stay as they were. */
    @Test
    fun no_place_changes_anything_else() {
        for (note in listOf(party, difficult)) {
            val tasks = NotePlaces(note).blocks.filter { it.kind == NoteBlockKind.TASK && !note[it.from].first().isWhitespace() }
            assertTrue(tasks.isNotEmpty())
            for (task in tasks) {
                val places = NotePlaces(note, task.from)
                val own = note.subList(task.from, task.to)
                val others = withoutBlanks(note.filterIndexed { i, _ -> i !in task.from until task.to })
                for (gap in places.gaps) {
                    val moved = places.moved(gap)
                    val name = "${own.first()} in gap $gap"
                    val at = Collections.indexOfSubList(moved, own)
                    assertTrue(name, at >= 0)
                    assertEquals(name, others, withoutBlanks(moved.filterIndexed { i, _ -> i !in at until at + own.size }))
                    assertEquals(name, relations(note), relations(moved))
                    for (block in places.blocks) {
                        assertTrue("$name keeps $block", Collections.indexOfSubList(moved, note.subList(block.from, block.to)) >= 0)
                    }
                    // It can go back and forth from there.
                    assertEquals(name, places.blocks.size, NotePlaces(moved, at).blocks.size)
                    assertEquals(name, gap, NotePlaces(moved, at).current)
                }
            }
        }
    }

    private fun withoutBlanks(lines: List<String>) = lines.filter { it.isNotBlank() }

    /** Each task with the one it is below, whatever their order. */
    private fun relations(lines: List<String>) =
        MarkdownParser.parse(lines).map { todo -> lines[todo.lineIndex] to todo.parentLine?.let { lines[it] } }.toSet()
}
