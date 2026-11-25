package org.lineageos.pcfiles.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private fun command(key: String, ctrl: Boolean = false, shift: Boolean = false, alt: Boolean = false, typing: Boolean = false) =
    Shortcuts.commandFor(KeyChord(key, ctrl = ctrl, shift = shift, alt = alt), typing)

class ShortcutsTest {
    @Test
    fun tabs() {
        assertEquals(FilesCommand.NEW_TAB, command("T", ctrl = true))
        assertEquals(FilesCommand.CLOSE_TAB, command("W", ctrl = true))
        assertEquals(FilesCommand.REOPEN_TAB, command("T", ctrl = true, shift = true))
        assertEquals(FilesCommand.NEXT_TAB, command("Tab", ctrl = true))
        assertEquals(FilesCommand.PREVIOUS_TAB, command("Tab", ctrl = true, shift = true))
        assertEquals(FilesCommand.NEXT_TAB, command("PageDown", ctrl = true))
        assertEquals(FilesCommand.PREVIOUS_TAB, command("PageUp", ctrl = true))
        assertEquals(FilesCommand.NEW_WINDOW, command("N", ctrl = true))
    }

    @Test
    fun navigation() {
        assertEquals(FilesCommand.BACK, command("Left", alt = true))
        assertEquals(FilesCommand.FORWARD, command("Right", alt = true))
        assertEquals(FilesCommand.UP, command("Up", alt = true))
        assertEquals(FilesCommand.BACK, command("Backspace"))
        assertEquals(FilesCommand.HOME, command("Home", alt = true))
        assertEquals(FilesCommand.LOCATION, command("L", ctrl = true))
        assertEquals(FilesCommand.SEARCH, command("F", ctrl = true))
        assertEquals(FilesCommand.RELOAD, command("F5"))
        assertEquals(FilesCommand.RELOAD, command("R", ctrl = true))
    }

    @Test
    fun fileOperations() {
        assertEquals(FilesCommand.COPY, command("C", ctrl = true))
        assertEquals(FilesCommand.CUT, command("X", ctrl = true))
        assertEquals(FilesCommand.PASTE, command("V", ctrl = true))
        assertEquals(FilesCommand.SELECT_ALL, command("A", ctrl = true))
        assertEquals(FilesCommand.RENAME, command("F2"))
        assertEquals(FilesCommand.NEW_FOLDER, command("N", ctrl = true, shift = true))
        assertEquals(FilesCommand.TRASH, command("Delete"))
        assertEquals(FilesCommand.DELETE_FOREVER, command("Delete", shift = true))
        assertEquals(FilesCommand.PROPERTIES, command("Enter", alt = true))
        assertEquals(FilesCommand.PROPERTIES, command("I", ctrl = true))
        assertEquals(FilesCommand.OPEN, command("Enter"))
        assertEquals(FilesCommand.OPEN_IN_NEW_TAB, command("Enter", ctrl = true))
        assertEquals(FilesCommand.UNDO, command("Z", ctrl = true))
        assertEquals(FilesCommand.BOOKMARK, command("D", ctrl = true))
    }

    @Test
    fun view() {
        assertEquals(FilesCommand.SHOW_HIDDEN, command("H", ctrl = true))
        assertEquals(FilesCommand.ZOOM_IN, command("Plus", ctrl = true))
        assertEquals(FilesCommand.ZOOM_IN, command("Equals", ctrl = true))
        assertEquals(FilesCommand.ZOOM_OUT, command("Minus", ctrl = true))
        assertEquals(FilesCommand.ZOOM_RESET, command("0", ctrl = true))
        assertEquals(FilesCommand.LIST_VIEW, command("1", ctrl = true))
        assertEquals(FilesCommand.GRID_VIEW, command("2", ctrl = true))
        assertEquals(FilesCommand.ESCAPE, command("Escape"))
        assertEquals(FilesCommand.TOGGLE_SIDEBAR, command("F9"))
    }

    @Test
    fun altNumberSelectsATab() {
        assertEquals(FilesCommand.TAB_1, command("1", alt = true))
        assertEquals(FilesCommand.TAB_9, command("9", alt = true))
        assertEquals(0, FilesCommand.TAB_1.tabPosition)
        assertEquals(8, FilesCommand.TAB_9.tabPosition)
        assertNull(FilesCommand.COPY.tabPosition)
    }

    @Test
    fun whileTypingTheTextFieldKeepsEditingKeys() {
        assertNull(command("C", ctrl = true, typing = true))
        assertNull(command("A", ctrl = true, typing = true))
        assertNull(command("Backspace", typing = true))
        assertNull(command("Delete", typing = true))
        assertNull(command("Enter", typing = true))
        assertNull(command("Z", ctrl = true, typing = true))
        assertEquals(FilesCommand.BACK, command("Left", alt = true, typing = true))
        assertEquals(FilesCommand.NEW_TAB, command("T", ctrl = true, typing = true))
        assertEquals(FilesCommand.CLOSE_TAB, command("W", ctrl = true, typing = true))
        assertEquals(FilesCommand.ESCAPE, command("Escape", typing = true))
        assertEquals(FilesCommand.LOCATION, command("L", ctrl = true, typing = true))
    }
}

class TypeToSearchTest {
    @Test
    fun printableKeysStartASearch() {
        assertTrue(TypeToSearch.startsSearch('a'.code, ctrl = false, alt = false))
        assertTrue(TypeToSearch.startsSearch('Ç'.code, ctrl = false, alt = false))
        assertTrue(TypeToSearch.startsSearch('7'.code, ctrl = false, alt = false))
    }

    @Test
    fun controlKeysSpacesAndChordsDoNot() {
        assertFalse(TypeToSearch.startsSearch(' '.code, ctrl = false, alt = false))
        assertFalse(TypeToSearch.startsSearch('\n'.code, ctrl = false, alt = false))
        assertFalse(TypeToSearch.startsSearch(0, ctrl = false, alt = false))
        assertFalse(TypeToSearch.startsSearch('a'.code, ctrl = true, alt = false))
        assertFalse(TypeToSearch.startsSearch('a'.code, ctrl = false, alt = true))
    }
}

class ZoomTest {
    @Test
    fun zoomStepsWithinEachView() {
        val list = ZoomLevel(ViewMode.LIST, ViewMode.LIST.defaultLevel)
        assertEquals(list.level + 1, list.zoomIn().level)
        assertEquals(list.level - 1, list.zoomOut().level)
        val top = ZoomLevel(ViewMode.GRID, ViewMode.GRID.iconSizes.lastIndex)
        assertEquals(top, top.zoomIn())
        val bottom = ZoomLevel(ViewMode.GRID, 0)
        assertEquals(bottom, bottom.zoomOut())
        assertEquals(ViewMode.GRID.defaultLevel, bottom.reset().level)
    }

    @Test
    fun iconSizeGrowsWithTheLevel() {
        val sizes = ViewMode.GRID.iconSizes
        assertEquals(sizes.sorted(), sizes)
        assertTrue(ZoomLevel(ViewMode.GRID, 2).iconSize > ZoomLevel(ViewMode.GRID, 1).iconSize)
    }

    @Test
    fun outOfRangeLevelsAreClamped() {
        assertEquals(ViewMode.LIST.iconSizes.lastIndex, ZoomLevel.of(ViewMode.LIST, 99).level)
        assertEquals(0, ZoomLevel.of(ViewMode.LIST, -3).level)
    }
}
