package com.isotjs.todosian.utils

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AlertRulesTest {
    private val none = AlertRules()

    @Test
    fun everythingAnnouncesItselfByDefault() {
        assertEquals(AlertLevel.ALL, none.levelOf("Home/Shopping"))
        assertEquals(AlertLevel.ALL, none.levelOf(AlertRules.ROOT))
    }

    @Test
    fun folderCountsForAllBelowAndLaterNotes() {
        val rules = none.with("Home/", AlertLevel.NONE)
        assertEquals(AlertLevel.NONE, rules.levelOf("Home/Shopping"))
        assertEquals(AlertLevel.NONE, rules.levelOf("Home/Deep/Added later"))
        assertEquals(AlertLevel.ALL, rules.levelOf("Homework"))
        assertEquals(AlertLevel.ALL, rules.levelOf("Home"))
    }

    @Test
    fun vaultLevelCountsForAll() {
        val rules = none.with(AlertRules.ROOT, AlertLevel.REMINDERS)
        assertEquals(AlertLevel.REMINDERS, rules.levelOf("Inbox"))
        assertEquals(AlertLevel.REMINDERS, rules.levelOf("Home/Shopping"))
    }

    @Test
    fun closestLevelWins() {
        val rules = none.with("Home/", AlertLevel.NONE).with("Home/Repairs", AlertLevel.ALL)
        assertEquals(AlertLevel.ALL, rules.levelOf("Home/Repairs"))
        assertEquals(AlertLevel.NONE, rules.levelOf("Home/Shopping"))
    }

    @Test
    fun settingAFolderReplacesLevelsBelow() {
        val rules = none.with("Home/Shopping", AlertLevel.NONE).with("Home/", AlertLevel.REMINDERS)
        assertEquals(mapOf("Home/" to AlertLevel.REMINDERS), rules.levels)
    }

    @Test
    fun inheritedLevelIsNotStored() {
        val rules = none.with("Home/Shopping", AlertLevel.NONE).with("Home/Shopping", AlertLevel.ALL)
        assertTrue(rules.levels.isEmpty())
    }

    @Test
    fun renamedNoteKeepsItsLevel() {
        val rules = none.with("Shopping", AlertLevel.NONE).renamed("Shopping", "Home/Groceries")
        assertEquals(mapOf("Home/Groceries" to AlertLevel.NONE), rules.levels)
        assertEquals(rules, rules.renamed("Other", "Else"))
    }

    @Test
    fun survivesStorage() {
        val rules = none.with("A|B/", AlertLevel.NONE).with("Inbox", AlertLevel.REMINDERS)
        assertEquals(rules, AlertRules.decode(rules.encode()))
        assertEquals(none, AlertRules.decode(setOf("WRONG|x", "NONE")))
    }

    @Test
    fun tapGoesRoundTheLevels() {
        assertEquals(AlertLevel.REMINDERS, ListRuleKind.ALERTS.next(AlertLevel.ALL))
        assertEquals(AlertLevel.ALL, ListRuleKind.ALERTS.next(AlertLevel.NONE))
    }

    @Test
    fun decisionsAreOnlyAskedAboutOrNot() {
        assertEquals(AlertLevel.NONE, ListRuleKind.DECISIONS.next(AlertLevel.ALL))
        assertEquals(AlertLevel.ALL, ListRuleKind.DECISIONS.next(AlertLevel.NONE))
    }

    @Test
    fun listsSwitchedOffBeforeStayOffAndTheirNeighboursOn() {
        val rules = AlertRules.without(listOf("Home/Shopping", "Inbox"))
        assertEquals(AlertLevel.NONE, rules.levelOf("Home/Shopping"))
        assertEquals(AlertLevel.NONE, rules.levelOf("Inbox"))
        assertEquals(AlertLevel.ALL, rules.levelOf("Home/Repairs"))
        assertEquals(none, AlertRules.without(emptyList()))
    }

    private val paths = listOf("Inbox", "Home/Shopping", "Home/Deep/Plan", "Garden/Plants")

    @Test
    fun treeShowsFoldersFirstAndOnlyOpenOnes() {
        val rows = AlertTree.rows(paths, none, setOf(AlertRules.ROOT, "Home/"))
        assertEquals(listOf("/", "Garden/", "Home/", "Home/Deep/", "Home/Shopping", "Inbox"), rows.map { it.key })
        assertEquals(listOf(0, 1, 1, 2, 2, 1), rows.map { it.depth })
    }

    @Test
    fun treeOpensTheWayToExceptions() {
        val rules = none.with("Home/Deep/Plan", AlertLevel.NONE)
        assertEquals(setOf("/", "Home/", "Home/Deep/"), AlertTree.initiallyExpanded(rules))
        val home = AlertTree.rows(paths, rules, emptySet<String>() + AlertRules.ROOT).first { it.key == "Home/" }
        assertEquals(1, home.exceptions)
        assertEquals(AlertLevel.ALL, home.level)
    }

    @Test
    fun levelOfAMissingNoteStaysVisible() {
        val rows = AlertTree.rows(paths, none.with("Gone", AlertLevel.NONE), setOf(AlertRules.ROOT))
        assertTrue(rows.first { it.key == "Gone" }.missing)
        assertFalse(rows.first { it.key == "Inbox" }.missing)
    }

    @Test
    fun searchFindsNamesAnywhere() {
        assertEquals(listOf("Garden/", "Home/Deep/Plan", "Garden/Plants").sorted(),
            (AlertTree.rows(paths, none, emptySet(), "plan") + AlertTree.rows(paths, none, emptySet(), "GARD")).map { it.key }.sorted())
    }
}
