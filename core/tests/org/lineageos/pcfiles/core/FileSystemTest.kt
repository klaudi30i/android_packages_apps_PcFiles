package org.lineageos.pcfiles.core

import java.io.File
import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DirectoryListerTest {
    @Test
    fun listsWithSizesDatesAndFolderCounts() = TempTree().use { tree ->
        tree.file("d/a.txt", "AAAA", modified = 1_700_000_000_000)
        tree.file("d/Sub/x")
        tree.file("d/Sub/y")
        tree.file("d/Sub/.z")
        tree.file("d/.hidden")
        val entries = DirectoryLister.list(File(tree.path("d")), includeHidden = false).associateBy { it.name }
        assertEquals(setOf("a.txt", "Sub"), entries.keys)
        assertEquals(4L, entries.getValue("a.txt").size)
        assertEquals(1_700_000_000_000, entries.getValue("a.txt").modified)
        assertEquals(2, entries.getValue("Sub").childCount)
        assertTrue(entries.getValue("Sub").isDirectory)
    }

    @Test
    fun hiddenItemsWhenAsked() = TempTree().use { tree ->
        tree.file("d/.hidden")
        tree.file("d/Sub/.z")
        val entries = DirectoryLister.list(File(tree.path("d")), includeHidden = true).associateBy { it.name }
        assertEquals(setOf(".hidden", "Sub"), entries.keys)
        assertEquals(1, entries.getValue("Sub").childCount)
    }

    @Test(expected = IOException::class)
    fun aMissingFolderIsAnError() {
        TempTree().use { tree -> DirectoryLister.list(File(tree.path("nope")), includeHidden = false) }
    }
}

class DeleterTest {
    @Test
    fun deletesFilesAndFoldersAndCounts() = TempTree().use { tree ->
        tree.file("a.txt")
        tree.file("F/b/c.txt")
        val counts = mutableListOf<Int>()
        val result = Deleter.delete(listOf(tree.path("a.txt"), tree.path("F")), CancelToken()) { done, _ -> counts += done }
        assertTrue(result.errors.isEmpty())
        assertEquals(emptySet<String>(), tree.names())
        assertEquals(4, counts.last())
    }

    @Test
    fun cancelStops() = TempTree().use { tree ->
        tree.file("a.txt")
        val cancel = CancelToken().also { it.cancel() }
        val result = Deleter.delete(listOf(tree.path("a.txt")), cancel) { _, _ -> }
        assertTrue(result.isCancelled)
        assertTrue(tree.exists("a.txt"))
    }
}

class DirectoryStatsTest {
    @Test
    fun countsWhatIsInside() = TempTree().use { tree ->
        tree.file("F/a.txt", "12345")
        tree.file("F/S/b.txt", "123")
        tree.dir("F/S/E")
        tree.file("c.txt", "12")
        val stats = DirectoryStats.measure(listOf(File(tree.path("F")), File(tree.path("c.txt"))), CancelToken())
        assertEquals(DirStats(bytes = 10, files = 3, folders = 2), stats)
    }

    @Test
    fun updatesWhileCounting() = TempTree().use { tree ->
        (1..300).forEach { tree.file("F/f$it") }
        val updates = mutableListOf<DirStats>()
        DirectoryStats.measure(listOf(File(tree.path("F"))), CancelToken()) { updates += it }
        assertTrue(updates.size >= 2)
        assertEquals(300, updates.last().files)
    }
}

class FolderSearchTest {
    @Test
    fun searchesTheFolderOrEverythingBelow() = TempTree().use { tree ->
        tree.file("Relatório 2026.pdf")
        tree.file("Docs/relatorio antigo.txt")
        tree.file("Docs/outro.txt")
        tree.file(".oculto/relatorio.txt")
        tree.file(".Trash/files/relatorio.txt")
        val here = FolderSearch.search(tree.root, "relatorio", recursive = false, includeHidden = false, CancelToken()).toList()
        assertEquals(listOf("Relatório 2026.pdf"), here.map { it.name })
        val below = FolderSearch.search(tree.root, "relatorio", recursive = true, includeHidden = false, CancelToken()).toList()
        assertEquals(setOf("Relatório 2026.pdf", "relatorio antigo.txt"), below.map { it.name }.toSet())
        val hidden = FolderSearch.search(tree.root, "relatorio", recursive = true, includeHidden = true, CancelToken()).toList()
        assertEquals(3, hidden.size)
    }

    @Test
    fun foldersMatchToo() = TempTree().use { tree ->
        tree.dir("Fotos/Praia")
        val found = FolderSearch.search(tree.root, "praia", recursive = true, includeHidden = false, CancelToken()).toList()
        assertEquals(tree.path("Fotos/Praia"), found.single().path)
        assertTrue(found.single().isDirectory)
    }

    @Test
    fun cancelEndsTheSearch() = TempTree().use { tree ->
        tree.file("a1")
        tree.file("a2")
        val cancel = CancelToken()
        val found = FolderSearch.search(tree.root, "a", recursive = true, includeHidden = false, cancel)
            .onEach { cancel.cancel() }.toList()
        assertEquals(1, found.size)
    }
}

class RecentFilesTest {
    @Test
    fun newestFilesOutsideHiddenFolders() {
        fun entry(path: String, modified: Long, dir: Boolean = false) =
            FileEntry(path, Paths.name(path), dir, 1, modified)
        val entries = listOf(
            entry("/h/a.txt", 1),
            entry("/h/b.txt", 3),
            entry("/h/.Trash/files/c.txt", 9),
            entry("/h/.cache/d", 8),
            entry("/h/Dir", 7, dir = true),
            entry("/h/e.jpg", 2),
        )
        assertEquals(listOf("b.txt", "e.jpg"), RecentFiles.pick(entries, limit = 2).map { it.name })
    }
}

class ZipArchivesTest {
    @Test
    fun compressAndExtractRoundTrip() = TempTree().use { tree ->
        tree.file("src/Fotos/a.jpg", "A")
        tree.dir("src/Fotos/empty")
        tree.file("src/nota.txt", "N")
        val zip = File(tree.path("out/arquivo.zip"))
        zip.parentFile.mkdirs()
        ZipArchives.compress(listOf(File(tree.path("src/Fotos")), File(tree.path("src/nota.txt"))), zip, CancelToken())
        assertTrue(zip.length() > 0)
        val made = ZipArchives.extract(zip, File(tree.path("out")), CancelToken())
        assertEquals(tree.path("out/arquivo"), made?.path)
        assertEquals("A", tree.read("out/arquivo/Fotos/a.jpg"))
        assertEquals("N", tree.read("out/arquivo/nota.txt"))
        assertTrue(File(tree.path("out/arquivo/Fotos/empty")).isDirectory)
    }

    @Test
    fun aSingleTopFolderIsExtractedAsItIs() = TempTree().use { tree ->
        tree.file("src/Fotos/a.jpg", "A")
        val zip = File(tree.path("Fotos.zip"))
        ZipArchives.compress(listOf(File(tree.path("src/Fotos"))), zip, CancelToken())
        tree.dir("out/Fotos")
        val made = ZipArchives.extract(zip, File(tree.path("out")), CancelToken())
        assertEquals(tree.path("out/Fotos (2)"), made?.path)
        assertEquals("A", tree.read("out/Fotos (2)/a.jpg"))
    }

    @Test
    fun entriesOutsideTheFolderAreRefused() = TempTree().use { tree ->
        val zip = File(tree.path("evil.zip"))
        java.util.zip.ZipOutputStream(zip.outputStream()).use { out ->
            out.putNextEntry(java.util.zip.ZipEntry("../escape.txt"))
            out.write("x".toByteArray())
            out.closeEntry()
            out.putNextEntry(java.util.zip.ZipEntry("ok.txt"))
            out.write("y".toByteArray())
            out.closeEntry()
        }
        tree.dir("out")
        ZipArchives.extract(zip, File(tree.path("out")), CancelToken())
        assertFalse(tree.exists("escape.txt"))
        assertFalse(tree.exists("out/escape.txt"))
    }

    @Test
    fun cancelledCompressLeavesNoArchive() = TempTree().use { tree ->
        tree.file("a.txt")
        val zip = File(tree.path("a.zip"))
        val cancel = CancelToken().also { it.cancel() }
        ZipArchives.compress(listOf(File(tree.path("a.txt"))), zip, cancel)
        assertFalse(zip.exists())
        assertFalse(tree.names().any { it.endsWith(".part") })
    }

    @Test
    fun archiveNames() {
        assertEquals("Fotos.zip", ZipArchives.archiveName(listOf("/a/Fotos"), "Archive"))
        assertEquals("foto.zip", ZipArchives.archiveName(listOf("/a/foto.jpg"), "Archive"))
        assertEquals("Archive.zip", ZipArchives.archiveName(listOf("/a/x", "/a/y"), "Archive"))
    }
}
