package org.lineageos.pcfiles.core

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TransferEngineTest {
    private fun engine(answer: ConflictChoice = ConflictChoice.CANCEL, all: Boolean = false, cancel: CancelToken = CancelToken()) =
        TransferEngine(FixedResolver(ConflictAnswer(answer, all)), cancel = cancel, copyWord = "copy")

    @Test
    fun copiesFilesAndFoldersKeepingTheirDates() = TempTree().use { tree ->
        tree.file("src/a.txt", "A", modified = 1_600_000_000_000)
        tree.file("src/Fotos/b.jpg", "B")
        tree.dir("src/Fotos/empty")
        tree.dir("dst")
        val result = engine().run(TransferRequest(TransferKind.COPY, listOf(tree.path("src/a.txt"), tree.path("src/Fotos")), tree.path("dst")))
        assertTrue(result.errors.isEmpty())
        assertEquals("A", tree.read("dst/a.txt"))
        assertEquals("B", tree.read("dst/Fotos/b.jpg"))
        assertTrue(File(tree.path("dst/Fotos/empty")).isDirectory)
        assertEquals(1_600_000_000_000, File(tree.path("dst/a.txt")).lastModified())
        assertTrue(tree.exists("src/a.txt"))
        assertEquals(listOf(tree.path("dst/a.txt"), tree.path("dst/Fotos")), result.done.map { it.second })
        assertFalse(tree.names("dst").any { it.endsWith(".part") })
    }

    @Test
    fun moveRemovesTheSource() = TempTree().use { tree ->
        tree.file("src/Fotos/b.jpg", "B")
        tree.dir("dst")
        engine().run(TransferRequest(TransferKind.MOVE, listOf(tree.path("src/Fotos")), tree.path("dst")))
        assertEquals("B", tree.read("dst/Fotos/b.jpg"))
        assertFalse(tree.exists("src/Fotos"))
    }

    @Test
    fun copyIntoTheSameFolderMakesACopyName() = TempTree().use { tree ->
        tree.file("a.txt", "A")
        val result = engine().run(TransferRequest(TransferKind.COPY, listOf(tree.path("a.txt")), tree.root.path))
        assertEquals("A", tree.read("a (copy).txt"))
        assertEquals(tree.path("a (copy).txt"), result.done.single().second)
    }

    @Test
    fun conflictsAreAskedAndAnswered() = TempTree().use { tree ->
        tree.file("src/a.txt", "new")
        tree.file("dst/a.txt", "old")
        val request = TransferRequest(TransferKind.COPY, listOf(tree.path("src/a.txt")), tree.path("dst"))

        val resolver = FixedResolver(ConflictAnswer(ConflictChoice.SKIP))
        TransferEngine(resolver).run(request)
        assertEquals("old", tree.read("dst/a.txt"))
        assertEquals(tree.path("dst/a.txt"), resolver.asked.single().target.path)

        engine(ConflictChoice.KEEP_BOTH).run(request)
        assertEquals("new", tree.read("dst/a (2).txt"))
        assertEquals("old", tree.read("dst/a.txt"))

        engine(ConflictChoice.REPLACE).run(request)
        assertEquals("new", tree.read("dst/a.txt"))
    }

    @Test
    fun replacingAFolderMergesIt() = TempTree().use { tree ->
        tree.file("src/F/new.txt", "N")
        tree.file("src/F/both.txt", "src")
        tree.file("dst/F/old.txt", "O")
        tree.file("dst/F/both.txt", "dst")
        val resolver = FixedResolver(ConflictAnswer(ConflictChoice.REPLACE))
        TransferEngine(resolver).run(TransferRequest(TransferKind.MOVE, listOf(tree.path("src/F")), tree.path("dst")))
        assertEquals(setOf("new.txt", "both.txt", "old.txt"), tree.names("dst/F"))
        assertEquals("src", tree.read("dst/F/both.txt"))
        assertFalse(tree.exists("src/F"))
        assertEquals(2, resolver.asked.size)
        assertTrue(resolver.asked.first().isFolderMerge)
    }

    @Test
    fun applyToAllAsksOnce() = TempTree().use { tree ->
        tree.file("src/a.txt", "1")
        tree.file("src/b.txt", "2")
        tree.file("dst/a.txt", "x")
        tree.file("dst/b.txt", "y")
        val resolver = FixedResolver(ConflictAnswer(ConflictChoice.SKIP, applyToAll = true))
        TransferEngine(resolver).run(TransferRequest(TransferKind.COPY, listOf(tree.path("src/a.txt"), tree.path("src/b.txt")), tree.path("dst")))
        assertEquals(1, resolver.asked.size)
    }

    @Test
    fun cancelStopsAndLeavesNoPartialFile() = TempTree().use { tree ->
        tree.file("src/a.txt", "A")
        tree.file("src/b.txt", "B")
        tree.dir("dst")
        val cancel = CancelToken()
        val engine = TransferEngine(FixedResolver(ConflictAnswer(ConflictChoice.CANCEL)), listener = { progress ->
            if (progress.itemsDone >= 1) cancel.cancel()
        }, cancel = cancel)
        val result = engine.run(TransferRequest(TransferKind.COPY, listOf(tree.path("src/a.txt"), tree.path("src/b.txt")), tree.path("dst")))
        assertTrue(result.isCancelled)
        assertFalse(tree.exists("dst/b.txt"))
        assertFalse(tree.names("dst").any { it.endsWith(".part") })
    }

    @Test
    fun cancelOnAConflictStops() = TempTree().use { tree ->
        tree.file("src/a.txt", "1")
        tree.file("dst/a.txt", "x")
        val result = engine(ConflictChoice.CANCEL).run(TransferRequest(TransferKind.COPY, listOf(tree.path("src/a.txt")), tree.path("dst")))
        assertTrue(result.isCancelled)
        assertEquals("x", tree.read("dst/a.txt"))
    }

    @Test
    fun progressCountsBytes() = TempTree().use { tree ->
        tree.file("src/a.txt", "x".repeat(3000))
        tree.dir("dst")
        val seen = mutableListOf<TransferProgress>()
        TransferEngine(FixedResolver(ConflictAnswer(ConflictChoice.SKIP)), listener = { seen += it })
            .run(TransferRequest(TransferKind.COPY, listOf(tree.path("src/a.txt")), tree.path("dst")))
        assertEquals(3000L, seen.last().bytesTotal)
        assertEquals(3000L, seen.last().bytesDone)
        assertEquals(1, seen.last().itemsTotal)
    }

    @Test
    fun aFolderIntoItselfIsAnError() = TempTree().use { tree ->
        tree.dir("F/sub")
        val result = engine().run(TransferRequest(TransferKind.COPY, listOf(tree.path("F")), tree.path("F/sub")))
        assertEquals(1, result.errors.size)
        assertEquals(emptySet<String>(), tree.names("F/sub"))
    }

    @Test
    fun missingSourceIsReportedAndTheRestGoesOn() = TempTree().use { tree ->
        tree.file("src/b.txt", "B")
        tree.dir("dst")
        val result = engine().run(TransferRequest(TransferKind.COPY, listOf(tree.path("src/gone.txt"), tree.path("src/b.txt")), tree.path("dst")))
        assertEquals(tree.path("src/gone.txt"), result.errors.single().path)
        assertEquals("B", tree.read("dst/b.txt"))
    }
}
