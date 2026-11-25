package org.lineageos.pcfiles.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BookmarksTest {
    @Test
    fun addIgnoresDuplicatesAndRemoveForgets() {
        val bookmarks = Bookmarks.EMPTY.add("/a").add("/b").add("/a")
        assertEquals(listOf("/a", "/b"), bookmarks.items.map { it.path })
        assertTrue(bookmarks.has("/b"))
        assertFalse(bookmarks.remove("/b").has("/b"))
    }

    @Test
    fun labelDefaultsToTheFolderName() {
        val bookmarks = Bookmarks.EMPTY.add("/x/Projetos")
        assertEquals("Projetos", bookmarks.items.single().label)
        assertEquals("Trabalho", bookmarks.rename("/x/Projetos", "Trabalho").items.single().label)
        assertEquals("Projetos", bookmarks.rename("/x/Projetos", " ").items.single().label)
    }

    @Test
    fun moveReorders() {
        val bookmarks = Bookmarks.EMPTY.add("/a").add("/b").add("/c").move("/c", 0)
        assertEquals(listOf("/c", "/a", "/b"), bookmarks.items.map { it.path })
    }

    @Test
    fun survivesTextRoundTripWithTabsAndNewlinesInNames() {
        val bookmarks = Bookmarks.EMPTY.add("/a b/c").add("/d").rename("/d", "Meu\tlugar")
        assertEquals(bookmarks, Bookmarks.parse(bookmarks.encode()))
        assertEquals(Bookmarks.EMPTY, Bookmarks.parse(""))
    }
}

class ClipboardTest {
    @Test
    fun cutMarksItsItems() {
        val clip = FileClipboard(ClipMode.CUT, listOf("/a/x", "/a/y"))
        assertTrue(clip.isCut("/a/x"))
        assertFalse(clip.isCut("/a/z"))
        assertFalse(FileClipboard(ClipMode.COPY, listOf("/a/x")).isCut("/a/x"))
    }

    @Test
    fun clipboardBecomesATransfer() {
        val copy = FileClipboard(ClipMode.COPY, listOf("/a/x")).toRequest("/b")
        assertEquals(TransferRequest(TransferKind.COPY, listOf("/a/x"), "/b"), copy)
        assertEquals(TransferKind.MOVE, FileClipboard(ClipMode.CUT, listOf("/a/x")).toRequest("/b").kind)
    }
}

class TransferRulesTest {
    @Test
    fun aFolderCannotGoIntoItself() {
        val request = TransferRequest(TransferKind.COPY, listOf("/a/folder"), "/a/folder/sub")
        assertEquals(TransferCheck.INTO_ITSELF, TransferRules.check(request))
        assertEquals(TransferCheck.INTO_ITSELF, TransferRules.check(request.copy(targetDir = "/a/folder")))
    }

    @Test
    fun movingIntoTheSameFolderDoesNothing() {
        assertEquals(TransferCheck.NOTHING_TO_DO, TransferRules.check(TransferRequest(TransferKind.MOVE, listOf("/a/x"), "/a")))
        assertEquals(TransferCheck.OK, TransferRules.check(TransferRequest(TransferKind.COPY, listOf("/a/x"), "/a")))
        assertEquals(TransferCheck.NOTHING_TO_DO, TransferRules.check(TransferRequest(TransferKind.COPY, emptyList(), "/a")))
    }
}

class DropPolicyTest {
    private val roots = listOf(
        StorageRoot("/storage/emulated/10", "Internal", isPrimary = true, isRemovable = false),
        StorageRoot("/storage/USB", "USB", isPrimary = false, isRemovable = true),
    )

    @Test
    fun sameVolumeMovesOtherVolumeCopies() {
        assertEquals(TransferKind.MOVE, DropPolicy.kindFor(listOf("/storage/emulated/10/a"), "/storage/emulated/10/b", roots))
        assertEquals(TransferKind.COPY, DropPolicy.kindFor(listOf("/storage/emulated/10/a"), "/storage/USB", roots))
    }

    @Test
    fun ctrlCopiesShiftMoves() {
        assertEquals(TransferKind.COPY, DropPolicy.kindFor(listOf("/storage/emulated/10/a"), "/storage/emulated/10/b", roots, ctrl = true))
        assertEquals(TransferKind.MOVE, DropPolicy.kindFor(listOf("/storage/emulated/10/a"), "/storage/USB", roots, shift = true))
    }

    @Test
    fun droppingOnItselfOrItsOwnFolderDoesNothing() {
        assertEquals(null, DropPolicy.kindFor(listOf("/storage/USB/a"), "/storage/USB/a", roots))
        assertEquals(null, DropPolicy.kindFor(listOf("/storage/USB/a"), "/storage/USB", roots))
        assertEquals(TransferKind.COPY, DropPolicy.kindFor(listOf("/storage/USB/a"), "/storage/USB", roots, ctrl = true))
    }
}
