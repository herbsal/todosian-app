package com.isotjs.todosian.utils

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ObsidianMarkdownTest {
    private val files = mapOf("Bild.png" to "content://vault/Bild.png", "Anhang/Röntgen.jpg" to "content://vault/R.jpg")
    private fun prepare(text: String) = ObsidianMarkdown.prepare(text) { files[it] }

    @Test
    fun embedsImagesFromTheVaultAndNeverFromTheWeb() {
        assertEquals("![Bild.png](content://vault/Bild.png)", prepare("![[Bild.png|300]]"))
        assertEquals("![Arzt](content://vault/R.jpg)", prepare("![Arzt](Anhang/R%C3%B6ntgen.jpg)"))
        assertEquals("*Fehlt.png*", prepare("![[Fehlt.png]]"))
        assertEquals("*Logo*", prepare("![Logo](https://example.org/logo.png)"))
    }

    @Test
    fun wikilinksBecomeNoteLinks() {
        assertEquals("Siehe [Kinder](todosian-note:Familie%2FKinder).", prepare("Siehe [[Familie/Kinder|Kinder]]."))
        assertEquals("[Arzt › Termine](todosian-note:Arzt)", prepare("[[Arzt#Termine]]"))
        assertEquals("[Notiz](todosian-note:Notiz)", prepare("![[Notiz]]"))
        assertEquals("Familie/Kinder", ObsidianMarkdown.noteOfLink("todosian-note:Familie%2FKinder"))
        assertNull(ObsidianMarkdown.noteOfLink("https://example.org"))
    }

    @Test
    fun calloutsBecomeQuotesAndFrontMatterAndCommentsGo() {
        val text = "---\ntags: [a]\n---\n# Titel\n> [!tip]- Merken\n> Inhalt\n> [!note]\nText %%geheim%% weiter"
        assertEquals("# Titel\n> **Merken**  \n> Inhalt  \n> **Note**  \nText  weiter", prepare(text))
    }

    @Test
    fun leavesTasksAlone() {
        val text = "- [ ] Müll 📅 2026-11-21"
        assertEquals(text, prepare(text))
    }

    @Test
    fun aLineAfterATaskIsItsOwnParagraphAndLineBreaksStay() {
        val text = "Bla\nVhjjd\nNnko\n\n- [ ] Impfpass #30min #person/partner 📅 2026-11-25\nHhkbgjm\n  - [ ] Unteraufgabe\n- [ ] Zweite"
        assertEquals(
            "Bla  \nVhjjd  \nNnko\n\n- [ ] Impfpass `#30min` `#person/partner` 📅 2026-11-25\n\nHhkbgjm  \n  - [ ] Unteraufgabe  \n- [ ] Zweite",
            prepare(text),
        )
    }

    @Test
    fun codeHeadingsAndLinksKeepTheirHash() {
        val text = "# Titel\n```\n#nichtTag\n```\nSiehe [x](#abschnitt) und `#code` und #2026"
        assertEquals("# Titel\n```\n#nichtTag\n```\nSiehe [x](#abschnitt) und `#code` und #2026", prepare(text))
    }

    /** The prepared text up to the end of the line that was asked for. */
    private fun shownUpTo(text: String, line: Int): String? =
        ObsidianMarkdown.prepareAt(text, line) { null }.let { p -> p.offset?.let { p.markdown.substring(0, it + 1) } }

    @Test
    fun followsALineThroughFrontMatterCommentsAndAddedLines() {
        val text = "---\ntags: x\n---\nIntro %%a\nb%% end\n- [ ] One\nNote\n- [ ] Two #home  \nLast"
        assertEquals("Intro  end  \n- [ ] One", shownUpTo(text, 5))
        assertEquals("Intro  end  \n- [ ] One\n\nNote  \n- [ ] Two `#home`", shownUpTo(text, 7))
        assertEquals(shownUpTo(text, 7), shownUpTo(text.replace("\n", "\r\n"), 7))
    }

    @Test
    fun aLineThatIsNotShownHasNoPlace() {
        val text = "---\ntags: x\n---\nA %%\n- [ ] Hidden\n%%\n"
        assertNull(shownUpTo(text, 1))
        assertNull(shownUpTo(text, 4))
        assertNull(shownUpTo(text, 99))
        assertNull(ObsidianMarkdown.prepareAt("- [ ] One", null) { null }.offset)
    }

    private fun anchor(text: String): String? = text.lines().let { lines -> ObsidianMarkdown.anchorOf(lines, lines.indexOfFirst { "Task" in it }) }

    @Test
    fun obsidianOpensAtTheBlockIdOrTheHeadingAbove() {
        assertEquals("Shower", anchor("# Bathroom\n## Shower ##\nText\n- [ ] Task\n## Light"))
        assertEquals("^door-1", anchor("## Shower\n- [ ] Task ^door-1"))
        assertEquals("Shower new, 2 parts", anchor("## Shower: new, 2 #parts\n- [ ] Task"))
        assertNull(anchor("Text\n- [ ] Task\n# Later"))
    }

    @Test
    fun headingsInCodeAndFrontMatterDoNotCount() {
        assertEquals("Real", anchor("# Real\n```\n# code\n```\n- [ ] Task"))
        assertNull(anchor("---\n# yaml comment\n---\n- [ ] Task"))
    }

    @Test
    fun aRepeatedHeadingIsNamedWithItsParents() {
        assertEquals("Kitchen#Open", anchor("# Bathroom\n## Open\n# Kitchen\n## Open\n- [ ] Task"))
    }
}
