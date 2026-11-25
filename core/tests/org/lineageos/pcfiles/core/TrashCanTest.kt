package org.lineageos.pcfiles.core

import java.io.File
import java.time.LocalDateTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private val ZONE = ZoneId.of("America/Cuiaba")
private val NOW = LocalDateTime.parse("2026-11-25T09:30:00").atZone(ZONE).toInstant().toEpochMilli()

class TrashInfoTest {
    @Test
    fun writesAndReadsTheFreedesktopFormat() {
        val text = TrashInfo.format("/storage/emulated/10/Meus Docs/ação.txt", NOW, ZONE)
        assertEquals(
            "[Trash Info]\nPath=/storage/emulated/10/Meus%20Docs/a%C3%A7%C3%A3o.txt\nDeletionDate=2026-11-25T09:30:00\n",
            text,
        )
        assertEquals("/storage/emulated/10/Meus Docs/ação.txt" to NOW, TrashInfo.parse(text, ZONE))
    }

    @Test
    fun brokenInfoIsNothing() {
        assertNull(TrashInfo.parse("[Trash Info]\nDeletionDate=2026-11-25T09:30:00\n", ZONE))
        assertNull(TrashInfo.parse("Path=/a\nDeletionDate=nope", ZONE))
    }
}

class TrashCanTest {
    private fun can(tree: TempTree) = TrashCan(tree.root.path, ZONE) { NOW }

    @Test
    fun trashMovesTheItemAndRecordsWhereItCameFrom() = TempTree().use { tree ->
        tree.file("Docs/a.txt", "A")
        val item = can(tree).trash(tree.path("Docs/a.txt"))
        assertFalse(tree.exists("Docs/a.txt"))
        assertEquals("A", tree.read(".Trash/files/a.txt"))
        assertTrue(tree.exists(".Trash/info/a.txt.trashinfo"))
        assertEquals(tree.path("Docs/a.txt"), item.originalPath)
        assertEquals(NOW, item.deletedAt)
        assertEquals(listOf(item), can(tree).list())
    }

    @Test
    fun sameNameTwiceGetsAnotherName() = TempTree().use { tree ->
        tree.file("a/x.txt", "1")
        tree.file("b/x.txt", "2")
        val first = can(tree).trash(tree.path("a/x.txt"))
        val second = can(tree).trash(tree.path("b/x.txt"))
        assertEquals("x.txt", first.name)
        assertEquals("x (2).txt", second.name)
        assertEquals(2, can(tree).list().size)
    }

    @Test
    fun restorePutsItBackAndRecreatesTheFolder() = TempTree().use { tree ->
        tree.file("Docs/sub/a.txt", "A")
        val item = can(tree).trash(tree.path("Docs/sub/a.txt"))
        File(tree.path("Docs")).deleteRecursively()
        val restored = can(tree).restore(item)
        assertEquals(tree.path("Docs/sub/a.txt"), restored)
        assertEquals("A", tree.read("Docs/sub/a.txt"))
        assertTrue(can(tree).list().isEmpty())
        assertFalse(tree.exists(".Trash/info/a.txt.trashinfo"))
    }

    @Test
    fun restoreOverAnExistingNameKeepsBoth() = TempTree().use { tree ->
        tree.file("a.txt", "old")
        val item = can(tree).trash(tree.path("a.txt"))
        tree.file("a.txt", "new")
        assertEquals(tree.path("a (2).txt"), can(tree).restore(item))
        assertEquals("old", tree.read("a (2).txt"))
    }

    @Test
    fun deleteAndEmpty() = TempTree().use { tree ->
        tree.file("a.txt")
        tree.file("F/b.txt")
        val a = can(tree).trash(tree.path("a.txt"))
        can(tree).trash(tree.path("F"))
        can(tree).delete(a)
        assertEquals(listOf("F"), can(tree).list().map { it.name })
        can(tree).empty()
        assertTrue(can(tree).list().isEmpty())
        assertEquals(emptySet<String>(), tree.names(".Trash/files"))
    }

    @Test
    fun itemsWithoutInfoAreNotListed() = TempTree().use { tree ->
        tree.file(".Trash/files/stray.txt")
        tree.file(".Trash/info/ghost.txt.trashinfo", TrashInfo.format("/x/ghost.txt", NOW, ZONE))
        assertTrue(can(tree).list().isEmpty())
    }

    @Test
    fun entriesCarryTheTrashMark() = TempTree().use { tree ->
        tree.file("a.txt", "AAA")
        val entry = can(tree).trash(tree.path("a.txt")).toEntry()
        assertEquals(tree.path(".Trash/files/a.txt"), entry.path)
        assertEquals(3L, entry.size)
        assertEquals(TrashMark(tree.path("a.txt"), NOW), entry.trash)
        assertEquals(tree.root.path, entry.locationPath)
    }

    @Test
    fun aTrashedPathIsFoundAgain() = TempTree().use { tree ->
        tree.file("a.txt")
        val item = can(tree).trash(tree.path("a.txt"))
        assertEquals(item, can(tree).find(tree.path(".Trash/files/a.txt")))
        assertNull(can(tree).find(tree.path("a.txt")))
    }
}

class TrashCansTest {
    @Test
    fun eachVolumeHasItsOwnTrash() = TempTree().use { tree ->
        tree.file("home/a.txt")
        tree.file("usb/b.txt")
        val cans = TrashCans(listOf(tree.path("home"), tree.path("usb")), ZONE) { NOW }
        cans.canFor(tree.path("home/a.txt"))!!.trash(tree.path("home/a.txt"))
        cans.canFor(tree.path("usb/b.txt"))!!.trash(tree.path("usb/b.txt"))
        assertTrue(tree.exists("usb/.Trash/files/b.txt"))
        assertEquals(setOf("a.txt", "b.txt"), cans.listAll().map { it.name }.toSet())
        assertNull(cans.canFor("/elsewhere/c.txt"))
        assertEquals(tree.path("usb"), cans.canFor(tree.path("usb/.Trash/files/b.txt"))!!.root)
    }

    @Test
    fun theTrashFolderIsNotTrashable() = TempTree().use { tree ->
        val cans = TrashCans(listOf(tree.root.path), ZONE) { NOW }
        assertTrue(cans.isInTrash(tree.path(".Trash/files/x")))
        assertFalse(cans.isInTrash(tree.path("x")))
    }
}
