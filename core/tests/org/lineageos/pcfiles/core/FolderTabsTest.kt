package org.lineageos.pcfiles.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private fun folder(path: String) = Location.Folder(path)

class HistoryTest {
    @Test
    fun goingSomewhereClearsForward() {
        val history = History.start(folder("/a")).go(folder("/b")).go(folder("/c"))
        val back = history.back()!!
        assertEquals(folder("/b"), back.current)
        assertTrue(back.canGoForward)
        val elsewhere = back.go(folder("/d"))
        assertFalse(elsewhere.canGoForward)
        assertEquals(listOf(folder("/a"), folder("/b")), elsewhere.backStack)
    }

    @Test
    fun goingToTheSamePlaceIsNotRecorded() {
        val history = History.start(folder("/a")).go(folder("/a"))
        assertFalse(history.canGoBack)
    }

    @Test
    fun backAndForwardAtTheEndsAreNull() {
        val history = History.start(folder("/a"))
        assertNull(history.back())
        assertNull(history.forward())
        assertEquals(folder("/a"), history.go(folder("/b")).back()!!.current)
        assertEquals(folder("/b"), history.go(folder("/b")).back()!!.forward()!!.current)
    }
}

class FolderTabsTest {
    private val start = FolderTabs.of(FolderTab.at(1, folder("/a")))
    private val three = start.open(FolderTab.at(2, folder("/b"))).open(FolderTab.at(3, folder("/c")))

    @Test
    fun newTabOpensNextToTheCurrentOneAndIsSelected() {
        val tabs = start.open(FolderTab.at(2, folder("/b"))).select(1).open(FolderTab.at(3, folder("/c")))
        assertEquals(listOf(1L, 3L, 2L), tabs.tabs.map { it.id })
        assertEquals(3L, tabs.selectedId)
    }

    @Test
    fun closingSelectsTheRightNeighbourOrTheLeftAtTheEnd() {
        assertEquals(2L, three.select(1).close(1).selectedId)
        assertEquals(2L, three.close(3).selectedId)
        assertEquals(1L, three.select(1).close(2).selectedId)
    }

    @Test
    fun closingTheLastTabLeavesNothing() {
        assertTrue(start.close(1).tabs.isEmpty())
    }

    @Test
    fun closedTabsCanBeReopened() {
        val tabs = start.open(FolderTab.at(2, folder("/b"))).close(2).reopenClosed(7)!!
        assertEquals(listOf(1L, 7L), tabs.tabs.map { it.id })
        assertEquals(folder("/b"), tabs.selected.history.current)
        assertNull(tabs.reopenClosed(8))
    }

    @Test
    fun moveReorders() {
        assertEquals(listOf(3L, 1L, 2L), three.move(3, 0).tabs.map { it.id })
        assertEquals(listOf(2L, 3L, 1L), three.move(1, 9).tabs.map { it.id })
    }

    @Test
    fun cyclesAndSelectsByPosition() {
        assertEquals(1L, three.selectNext().selectedId)
        assertEquals(2L, three.selectPrevious().selectedId)
        assertEquals(2L, three.selectPosition(1).selectedId)
        assertEquals(3L, three.selectPosition(99).selectedId)
    }

    @Test
    fun navigateKeepsHistoryAndTrail() {
        val tabs = start.navigate(1, folder("/a/b/c")).navigate(1, folder("/a/b"))
        val tab = tabs.selected
        assertEquals(folder("/a/b"), tab.history.current)
        assertEquals("/a/b/c", tab.trail)
        assertEquals(folder("/a/b/c"), tabs.back(1).selected.history.current)
        assertEquals(folder("/a/b"), tabs.back(1).forward(1).selected.history.current)
    }
}

class TabSessionTest {
    @Test
    fun roundTripsTabsAndSelection() {
        val tabs = FolderTabs.of(FolderTab.at(1, folder("/a b"))).open(FolderTab.at(2, Location.Trash))
            .open(FolderTab.at(3, Location.Recent)).select(2)
        val text = TabSession.encode(tabs)
        val restored = TabSession.decode(text, firstId = 10)!!
        assertEquals(listOf(folder("/a b"), Location.Trash, Location.Recent), restored.tabs.map { it.history.current })
        assertEquals(11L, restored.selectedId)
    }

    @Test
    fun brokenTextIsNothing() {
        assertNull(TabSession.decode("", 1))
        assertNull(TabSession.decode("garbage", 1))
    }
}
