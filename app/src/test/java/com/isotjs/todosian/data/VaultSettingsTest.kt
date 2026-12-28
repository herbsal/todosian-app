package com.isotjs.todosian.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VaultSettingsTest {

    @Test
    fun templaterFolderIsRead() {
        val json = """{"data_version": 2, "templates_folder": "Templates", "user_scripts_folder": "Templates/Scripts"}"""
        assertEquals("Templates", jsonStringValue(json, "templates_folder"))
    }

    @Test
    fun corePluginFolderIsReadWithEscapes() {
        assertEquals("Meta/Templates", jsonStringValue("""{ "folder" : "Meta\/Templates" }""", "folder"))
        assertEquals("A \"quoted\" name", jsonStringValue("""{"folder":"A \"quoted\" name"}""", "folder"))
    }

    @Test
    fun missingOrNonStringValueGivesNull() {
        assertNull(jsonStringValue("""{"other": "x"}""", "folder"))
        assertNull(jsonStringValue("""{"folder": 3}""", "folder"))
    }

    @Test
    fun keyIsNotMatchedInsideAnotherKey() {
        assertNull(jsonStringValue("""{"subfolder": "x"}""", "folder"))
    }

    @Test
    fun scopeWithSubfoldersLeavesOutExcludedFolders() {
        val scope = VaultScope(recursive = true, excluded = setOf("Templates", "Archive/2024"))
        assertTrue(scope.includes("Inbox"))
        assertTrue(scope.includes("Kids/Doctor"))
        assertTrue(scope.includes("Archive/Old"))
        assertFalse(scope.includes("Templates/Doctor visit"))
        assertFalse(scope.includes("templates/Doctor visit"))
        assertFalse(scope.includes("Archive/2024/March"))
    }

    @Test
    fun scopeLeavesOutSingleNotes() {
        val scope = VaultScope(recursive = true, excluded = emptySet(), excludedNotes = setOf("Home/Packing"))
        assertFalse(scope.includes("Home/Packing"))
        assertFalse(scope.includes("home/packing"))
        assertTrue(scope.includes("Home/Packing list"))
        assertTrue(scope.includes("Packing"))
    }

    @Test
    fun scopeWithoutSubfoldersKeepsOnlyTopLevelNotes() {
        val scope = VaultScope(recursive = false, excluded = emptySet())
        assertTrue(scope.includes("Inbox"))
        assertFalse(scope.includes("Kids/Doctor"))
    }

    @Test
    fun folderNameComesFromTheTreeId() {
        assertEquals("Family", folderNameFromTreeId("primary:Notes/Family"))
        assertEquals("Family", folderNameFromTreeId("primary:Notes/Family/"))
        assertEquals("Notes", folderNameFromTreeId("1234-ABCD:Notes"))
        assertEquals("primary", folderNameFromTreeId("primary:"))
    }

    @Test
    fun notePathComesFromTheIds() {
        assertEquals("Home/Shopping", notePathFromIds("primary:Notes", "primary:Notes/Home/Shopping.md"))
        assertEquals("Inbox", notePathFromIds("primary:", "primary:Inbox.md"))
        assertNull(notePathFromIds("primary:Notes", "primary:Other/Inbox.md"))
        assertNull(notePathFromIds("primary:Notes", "primary:Notes/Picture.png"))
    }

    @Test
    fun problemsWithTheListForNewTasksAreNamed() {
        val flat = VaultScope(recursive = false, excluded = setOf("Archive"))
        assertNull(flat.problemWith("Inbox"))
        assertEquals(CaptureProblem.SUBFOLDERS_OFF, flat.problemWith("Notes/2026/2026_12"))
        assertEquals(CaptureProblem.HIDDEN, flat.problemWith("Archive/2026/2026_12"))
        assertNull(flat.copy(recursive = true).problemWith("Notes/2026/2026_12"))
    }
}
