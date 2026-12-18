package com.isotjs.todosian.utils

import org.junit.Assert.assertEquals
import org.junit.Test

class ListFoldersTest {
    private val paths = listOf(
        "Inbox",
        "Kinder/Robin",
        "Kinder/Arzt/Robin",
        "kinder/Arzt/Finlay",
        "Haushalt/Einkauf",
        "Altlasten",
    )

    @Test
    fun vaultLevelShowsFoldersWithCountsThenLists() {
        val level = ListFolders.levelOf(paths, "", showAllUpTo = 0) { it }
        assertEquals(listOf("Haushalt" to 1, "Kinder" to 3), level.folders.map { it.name to it.listCount })
        assertEquals(listOf("Altlasten", "Inbox"), level.lists)
    }

    @Test
    fun subfolderLevelIgnoresCase() {
        val level = ListFolders.levelOf(paths, "Kinder", showAllUpTo = 0) { it }
        assertEquals(listOf("Kinder/Arzt"), level.folders.map { it.path })
        assertEquals(2, level.folders.single().listCount)
        assertEquals(listOf("Kinder/Robin"), level.lists)
        assertEquals(listOf("kinder/Arzt/Finlay", "Kinder/Arzt/Robin"), ListFolders.levelOf(paths, "Kinder/Arzt", showAllUpTo = 0) { it }.lists)
    }

    @Test
    fun fewListsBelowAFolderAreShownAtOnce() {
        val level = ListFolders.levelOf(paths, "Kinder", showAllUpTo = 3) { it }
        assertEquals(emptyList<ListFolders.Folder>(), level.folders)
        assertEquals(listOf("Kinder/Arzt/Robin", "kinder/Arzt/Finlay", "Kinder/Robin").sortedBy { it.lowercase() }, level.lists)
        assertEquals("Arzt/Robin", ListFolders.nameIn("Kinder/Arzt/Robin", "Kinder"))
        assertEquals("Inbox", ListFolders.nameIn("Inbox", ""))
        assertEquals(2, ListFolders.levelOf(paths, "", showAllUpTo = 5) { it }.folders.size)
    }

    @Test
    fun parentAndTrail() {
        assertEquals("Kinder/Arzt", ListFolders.parentOf("Kinder/Arzt/Robin"))
        assertEquals("", ListFolders.parentOf("Inbox"))
        assertEquals(listOf("A", "A/B", "A/B/C"), ListFolders.trail("A/B/C"))
        assertEquals(emptyList<String>(), ListFolders.trail(""))
    }
}
