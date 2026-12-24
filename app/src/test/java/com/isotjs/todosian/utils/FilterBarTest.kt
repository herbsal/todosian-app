package com.isotjs.todosian.utils

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FilterBarTest {
    private val definitions = TagDefinitionParser.parse(
        listOf(
            "## 👤 Wer",
            "- Michael: #wer/michael",
            "- Kind: #wer/tim",
            "- Kind: #wer/tom",
            "## 📂 Bereich",
            "- Auto: #auto",
            "- Garten: #garten",
            "## ⏱ Aufwand",
            "- 5 Minuten: #5min",
            "- 15 Minuten: #15min",
        ),
    )
    private val views = SavedViews.parse(listOf("# Views", "- Kleinkram: #5min | #15min", "- Lang: #2h"), definitions, "vault")
    private val tasks = listOf(
        "Reifen prüfen #auto #5min",
        "Rasen mähen #garten #wer/tim",
        "Öl nachfüllen #auto #einkauf",
        "Ohne Tag",
    ).map { FilterTask(it, definitions, "vault", "Inbox") }

    private fun build(settings: FilterBarSettings = FilterBarSettings(), selection: FilterSelection = FilterSelection.NONE) =
        FilterBar.build(tasks, listOf(definitions), views, settings, selection)

    @Test
    fun viewsComeFirstThenOneChipPerUsedGroup() {
        val chips = build().chips
        assertEquals(listOf("view:kleinkram", "view:lang", "group:wer", "group:bereich", "group:aufwand", "other"), chips.map { it.key })
        val effort = chips[4] as FilterChipItem.Group
        assertEquals("⏱", effort.icon)
        assertEquals(listOf("5 Minuten"), effort.terms.map { it.label })
    }

    @Test
    fun favoritesShowWithoutMatchingTask() {
        val chips = build(FilterBarSettings(hiddenViews = setOf("lang"), favoriteTags = setOf("#wer/michael", "#gone"))).chips
        assertEquals(listOf("view:kleinkram", "tag:#wer/michael", "views", "group:wer"), chips.take(4).map { it.key })
        assertEquals(listOf("Lang"), (chips[2] as FilterChipItem.Group).views.map { it.name })
    }

    @Test
    fun chosenOrderAppliesAndNewChipsJoinTheirKind() {
        val order = listOf("group:aufwand", "view:lang", "group:bereich")
        val chips = build(FilterBarSettings(favoriteTags = setOf("#auto"), order = order)).chips
        assertEquals(
            listOf("tag:#auto", "group:aufwand", "view:lang", "view:kleinkram", "group:bereich", "group:wer", "other"),
            chips.map { it.key },
        )
    }

    @Test
    fun moveSwapsNeighboursAndIgnoresTheEnds() {
        val settings = FilterBarSettings()
        val chips = FilterBar.available(listOf(definitions), views, settings)
        val moved = settings.move(chips, 2, -1)
        assertEquals(listOf("view:kleinkram", "group:wer", "view:lang"), moved.order.take(3))
        assertEquals(moved.order, FilterBar.available(listOf(definitions), views, moved).map { it.key })
        assertEquals(settings, settings.move(chips, 0, -1))
        assertEquals(settings, settings.move(chips, chips.lastIndex, 1))
    }

    @Test
    fun viewAndTagsMustBothApply() {
        val model = build(selection = FilterSelection("kleinkram", setOf("#auto")))
        assertEquals(1, model.shown)
        assertEquals(4, model.total)
        assertEquals(listOf(listOf("#5min", "#auto"), listOf("#15min", "#auto")), model.filter.asViewAlternatives())
    }

    @Test
    fun filterThatAViewCannotExpressIsNotSaved() {
        assertNull(build(selection = FilterSelection("kleinkram")).filter.asViewAlternatives())
        // "5 or 15 minutes" and "5 minutes" would read as alternatives.
        assertNull(build(selection = FilterSelection("kleinkram", setOf("#5min"))).filter.asViewAlternatives())
        val folderViews = SavedViews.parse(listOf("# Views", "- Notizen: folder \"Notes\""), definitions, "vault")
        val model = FilterBar.build(tasks, listOf(definitions), folderViews, FilterBarSettings(), FilterSelection("notizen", setOf("#auto")))
        assertNull(model.filter.asViewAlternatives())
    }

    @Test
    fun chosenTagStaysWhenItsLastTaskIsGone() {
        val model = build(selection = FilterSelection(tagKeys = setOf("#baumarkt")))
        assertTrue(model.filter.isActive)
        assertEquals(0, model.shown)
        assertEquals(listOf("einkauf", "baumarkt"), (model.chips.last() as FilterChipItem.Group).terms.map { it.label })
    }

    @Test
    fun countsRespectTheOtherGroups() {
        val model = build(selection = FilterSelection(tagKeys = setOf("#5min", "#garten")))
        val area = model.chips.first { it.key == "group:bereich" } as FilterChipItem.Group
        assertEquals(mapOf("#auto" to 1, "#garten" to 0), FilterBar.counts(tasks, model.filter, area))
    }

    @Test
    fun sameLabelsAreToldApartByTheirTag() {
        val labels = TagFilter.termsFor(emptyList(), listOf(definitions)) { it.startsWith("#wer") }.map { it.label }
        assertEquals(listOf("Michael", "Kind (tim)", "Kind (tom)"), labels)
    }

    @Test
    fun groupsAndSynonymsOfSeveralVaultsBecomeOne() {
        val other = TagDefinitionParser.parse(listOf("## bereich", "- Auto: #auto, #kfz"))
        val term = TagFilter.termsFor(listOf("a #kfz" to other, "b #auto" to definitions)).single()
        assertEquals("bereich", term.group)
        assertEquals(listOf("#auto", "#kfz"), term.tags)
    }

    @Test
    fun selectionAndSettingsRoundTrip() {
        val selection = FilterSelection("kleinkram", setOf("#auto", "#wer/tim"))
        assertEquals(selection, FilterSelection.decode(selection.encode()))
        assertEquals(FilterSelection(tagKeys = setOf("#a")), FilterSelection.decode(FilterSelection(tagKeys = setOf("#a")).encode()))
        assertEquals("", FilterSelection.NONE.encode())
        assertEquals(FilterSelection.NONE, FilterSelection.decode(null))
        val settings = FilterBarSettings(setOf("lang"), setOf("#auto"), listOf("other", "group:wer"))
        assertEquals(settings, FilterBarSettings.decode(settings.encode()))
        assertEquals(FilterBarSettings(), FilterBarSettings.decode(FilterBarSettings().encode()))
        assertFalse(FilterSelection.NONE.toggleTag("#a").toggleTag("#a") != FilterSelection.NONE)
    }
}
