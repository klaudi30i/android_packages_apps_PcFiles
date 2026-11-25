package org.lineageos.pcfiles.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FileTypesTest {
    @Test
    fun mimeFromTheExtensionIgnoringCase() {
        assertEquals("image/jpeg", FileTypes.mimeFor("Photo.JPG"))
        assertEquals("application/pdf", FileTypes.mimeFor("a.pdf"))
        assertEquals("application/vnd.android.package-archive", FileTypes.mimeFor("app.apk"))
        assertEquals("application/gzip", FileTypes.mimeFor("backup.tar.gz"))
        assertEquals("application/octet-stream", FileTypes.mimeFor("unknown.xyz123"))
        assertEquals("application/octet-stream", FileTypes.mimeFor("Makefile"))
    }

    @Test
    fun kindsGroupMimeTypes() {
        assertEquals(FileKind.FOLDER, FileTypes.kindFor("x.jpg", isDirectory = true))
        assertEquals(FileKind.IMAGE, FileTypes.kindFor("x.webp", false))
        assertEquals(FileKind.VIDEO, FileTypes.kindFor("x.mkv", false))
        assertEquals(FileKind.AUDIO, FileTypes.kindFor("x.flac", false))
        assertEquals(FileKind.PDF, FileTypes.kindFor("x.pdf", false))
        assertEquals(FileKind.ARCHIVE, FileTypes.kindFor("x.zip", false))
        assertEquals(FileKind.APK, FileTypes.kindFor("x.apk", false))
        assertEquals(FileKind.TEXT, FileTypes.kindFor("notes.txt", false))
        assertEquals(FileKind.CODE, FileTypes.kindFor("main.kt", false))
        assertEquals(FileKind.DOCUMENT, FileTypes.kindFor("x.odt", false))
        assertEquals(FileKind.SPREADSHEET, FileTypes.kindFor("x.xlsx", false))
        assertEquals(FileKind.PRESENTATION, FileTypes.kindFor("x.pptx", false))
        assertEquals(FileKind.OTHER, FileTypes.kindFor("x.bin", false))
    }

    @Test
    fun thumbnailsForImagesVideosAudioPdfAndApps() {
        assertTrue(FileKind.IMAGE.hasThumbnail)
        assertTrue(FileKind.VIDEO.hasThumbnail)
        assertTrue(FileKind.PDF.hasThumbnail)
        assertTrue(FileKind.APK.hasThumbnail)
        assertFalse(FileKind.TEXT.hasThumbnail)
    }

    @Test
    fun onlyZipIsExtractable() {
        assertTrue(FileTypes.isExtractable("a.ZIP"))
        assertFalse(FileTypes.isExtractable("a.rar"))
    }
}

class NameRulesTest {
    private val taken = setOf("Report.pdf", "Fotos")

    @Test
    fun problemsWithNames() {
        assertEquals(NameProblem.EMPTY, NameRules.check("  ", taken::contains))
        assertEquals(NameProblem.HAS_SLASH, NameRules.check("a/b", taken::contains))
        assertEquals(NameProblem.DOT_NAME, NameRules.check("..", taken::contains))
        assertEquals(NameProblem.TOO_LONG, NameRules.check("a".repeat(256), taken::contains))
        assertEquals(NameProblem.EXISTS, NameRules.check("Fotos", taken::contains))
        assertEquals(null, NameRules.check("Novo", taken::contains))
    }

    @Test
    fun keepingTheSameNameWhileRenamingIsFine() {
        assertEquals(null, NameRules.check("Fotos", taken::contains, current = "Fotos"))
    }

    @Test
    fun tooLongCountsBytesNotCharacters() {
        assertEquals(NameProblem.TOO_LONG, NameRules.check("ç".repeat(128), taken::contains))
        assertEquals(null, NameRules.check("ç".repeat(127), taken::contains))
    }

    @Test
    fun renameSelectsTheNameWithoutExtension() {
        assertEquals(0 until 6, NameRules.editRange("Report.pdf", isDirectory = false))
        assertEquals(0 until 6, NameRules.editRange("backup.tar.gz", isDirectory = false))
        assertEquals(0 until 9, NameRules.editRange("Fotos.old", isDirectory = true))
        assertEquals(0 until 7, NameRules.editRange(".bashrc", isDirectory = false))
    }
}

class ConflictNamesTest {
    @Test
    fun keepBothNumbersTheName() {
        val taken = setOf("photo.jpg", "photo (2).jpg")
        assertEquals("photo (3).jpg", ConflictNames.keepBoth("photo.jpg", taken::contains))
        assertEquals("Fotos (2)", ConflictNames.keepBoth("Fotos", setOf("Fotos")::contains))
        assertEquals("backup (2).tar.gz", ConflictNames.keepBoth("backup.tar.gz", setOf("backup.tar.gz")::contains))
    }

    @Test
    fun aNumberedNameCountsOn() {
        assertEquals("photo (3).jpg", ConflictNames.keepBoth("photo (2).jpg", setOf("photo (2).jpg")::contains))
    }

    @Test
    fun copyInTheSameFolder() {
        assertEquals("a (copy).txt", ConflictNames.copyOf("a.txt", "copy", setOf("a.txt")::contains))
        assertEquals("a (copy 2).txt", ConflictNames.copyOf("a.txt", "copy", setOf("a.txt", "a (copy).txt")::contains))
        assertEquals("Fotos (cópia)", ConflictNames.copyOf("Fotos", "cópia", setOf("Fotos")::contains))
    }

    @Test
    fun freeNameIsKept() {
        assertEquals("new.txt", ConflictNames.keepBoth("new.txt") { false })
    }
}
