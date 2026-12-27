package com.isotjs.todosian.utils.ai

import com.isotjs.todosian.utils.PassOn
import com.isotjs.todosian.utils.TaskMarkers
import com.isotjs.todosian.utils.TaskText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AiTitlePromptTest {
    private fun clearer(answer: String, text: String): String? =
        AiTitlePrompt.textOf(answer, text, AiTitlePrompt.mask(text, TaskMarkers.Default))

    @Test
    fun keepsTagsAndBlockIdWhereTheyWere() {
        assertEquals("Have the leaking tap repaired #home ^tap1", clearer("Klarer: Have the leaking tap repaired ⟦1⟧ ⟦2⟧", "Leaking tap #home ^tap1"))
        assertEquals("Water the plants on the balcony", clearer("Water the plants on the balcony", "Plants"))
    }

    @Test
    fun dropsAnswersThatLoseOrInventSomething() {
        assertNull(clearer("Repair the tap", "Leaking tap #home"))
        assertNull(clearer("Buy lamps", "Buy 3 lamps"))
        assertNull(clearer("Buy lamps for 20 euros", "Lamps"))
        assertNull(clearer("Buy lamps #shopping", "Lamps"))
        assertNull(clearer("Buy lamps", "Buy lamps"))
        assertNull(clearer("", "Lamps"))
    }

    @Test
    fun addsTagsBeforeTheBlockId() {
        assertEquals("Lamps #home ^a1", TaskText.withTag("Lamps ^a1", PassOn("#home")))
        assertEquals("Lamps #home", TaskText.withTag("Lamps #home", PassOn("#home")))
        assertEquals("Buy lamps #home #soon", TaskText.withTagsSince("Buy lamps #home", "Lamps #home", "Lamps #home #soon"))
        assertTrue(TaskText.keepsTags("Lamps #home", "Lamps #soon #home"))
        assertFalse(TaskText.keepsTags("Lamps #home", "Lamps"))
    }
}
