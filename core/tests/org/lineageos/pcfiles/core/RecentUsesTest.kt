package org.lineageos.pcfiles.core

import org.junit.Assert.assertEquals
import org.junit.Test

class RecentUsesTest {
    @Test
    fun theLatestUseComesFirstOnce() {
        val uses = RecentUses.EMPTY.add("/a", 1).add("/b", 2).add("/a", 3)
        assertEquals(listOf("/a", "/b"), uses.items.map { it.path })
        assertEquals(3L, uses.items.first().usedAt)
    }

    @Test
    fun theListIsBoundedAndForgets() {
        val uses = (1..150).fold(RecentUses.EMPTY) { list, n -> list.add("/$n", n.toLong()) }
        assertEquals(RecentUses.LIMIT, uses.items.size)
        assertEquals("/150", uses.items.first().path)
        assertEquals(RecentUses.LIMIT - 1, uses.remove("/150").items.size)
    }

    @Test
    fun survivesTextRoundTrip() {
        val uses = RecentUses.EMPTY.add("/a b/ç.txt", 5).add("/c", 6)
        assertEquals(uses, RecentUses.parse(uses.encode()))
        assertEquals(RecentUses.EMPTY, RecentUses.parse("junk"))
    }

    @Test
    fun mergeSortsByTheLaterOfUseAndChange() {
        fun entry(path: String, modified: Long) = FileEntry(path, Paths.name(path), false, 1, modified)
        val changed = listOf(entry("/x", 10), entry("/y", 4))
        val opened = listOf(entry("/z", 1), entry("/x", 10))
        val uses = RecentUses.EMPTY.add("/z", 20).add("/x", 2)
        assertEquals(listOf("/z", "/x", "/y"), RecentFiles.merge(changed, opened, uses, limit = 10).map { it.path })
    }
}
