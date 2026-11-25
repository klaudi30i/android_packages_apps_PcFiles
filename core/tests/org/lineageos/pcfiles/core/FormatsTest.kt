package org.lineageos.pcfiles.core

import java.time.LocalDateTime
import java.time.ZoneId
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private val ZONE = ZoneId.of("America/Cuiaba")
private val PT = Locale.forLanguageTag("pt-BR")

private fun at(text: String) = LocalDateTime.parse(text).atZone(ZONE).toInstant().toEpochMilli()

class FileSizesTest {
    @Test
    fun decimalUnitsWithOneDigit() {
        assertEquals("1.2 kB", FileSizes.format(1_234, Locale.US))
        assertEquals("1,2 kB", FileSizes.format(1_234, PT))
        assertEquals("3.4 MB", FileSizes.format(3_400_000, Locale.US))
        assertEquals("1.0 GB", FileSizes.format(1_000_000_000, Locale.US))
        assertEquals("2.5 TB", FileSizes.format(2_500_000_000_000, Locale.US))
    }

    @Test
    fun belowAKilobyteTheAppSaysBytes() {
        assertNull(FileSizes.format(999, Locale.US))
        assertNull(FileSizes.format(0, Locale.US))
    }
}

class DateLabelsTest {
    private val now = at("2026-11-25T15:00")

    @Test
    fun todayShowsTheTime() {
        val label = DateLabels.build(at("2026-11-25T09:05"), now, ZONE, PT)
        assertEquals(DateLabel.Kind.TODAY, label.kind)
        assertEquals("09:05", label.text)
    }

    @Test
    fun yesterdayAndThisYearAndOlder() {
        assertEquals(DateLabel.Kind.YESTERDAY, DateLabels.build(at("2026-11-24T23:59"), now, ZONE, PT).kind)
        val thisYear = DateLabels.build(at("2026-03-02T10:00"), now, ZONE, Locale.US)
        assertEquals(DateLabel.Kind.THIS_YEAR, thisYear.kind)
        assertTrue(thisYear.text, thisYear.text.contains("Mar"))
        assertFalse(thisYear.text.contains("2026"))
        val older = DateLabels.build(at("2024-03-02T10:00"), now, ZONE, Locale.US)
        assertEquals(DateLabel.Kind.OLDER, older.kind)
        assertTrue(older.text, older.text.contains("2024"))
    }

    @Test
    fun futureDatesAreShownAsDates() {
        assertEquals(DateLabel.Kind.THIS_YEAR, DateLabels.build(at("2026-12-01T10:00"), now, ZONE, PT).kind)
    }

    @Test
    fun fullDateForProperties() {
        val text = DateLabels.full(at("2024-03-02T10:00"), ZONE, Locale.US)
        assertTrue(text, text.contains("2024") && text.contains("10:00"))
    }
}

class SearchTextTest {
    @Test
    fun matchesIgnoringCaseAndAccents() {
        assertTrue(SearchText.matches("Relatório Anual.pdf", "relatorio"))
        assertTrue(SearchText.matches("ação.txt", "ACAO"))
        assertTrue(SearchText.matches("Fotos da praia", "praia fotos"))
        assertFalse(SearchText.matches("Fotos da praia", "praia montanha"))
    }

    @Test
    fun blankQueryMatchesNothing() {
        assertFalse(SearchText.matches("a", "   "))
    }
}

class ShareUrisTest {
    private val roots = listOf("/storage/emulated/10", "/storage/USB")

    @Test
    fun pathsRoundTrip() {
        val path = "/storage/emulated/10/My Files/ação #1.txt"
        val encoded = ShareUris.encode(path)
        assertFalse(encoded.contains(" "))
        assertEquals(path, ShareUris.decode(encoded, roots))
    }

    @Test
    fun onlyStoragePathsAreServed() {
        assertNull(ShareUris.decode(ShareUris.encode("/data/system/x"), roots))
        assertNull(ShareUris.decode(ShareUris.encode("/storage/emulated/10/../../../data/x"), roots))
        assertNull(ShareUris.decode("%zz", roots))
    }
}

class ExternalStorageDocsTest {
    private val volumes = mapOf("1A2B-3C4D" to "/storage/1A2B-3C4D")

    @Test
    fun documentIdsBecomePaths() {
        val home = "/storage/emulated/10"
        assertEquals("$home/Download", ExternalStorageDocs.pathFor("primary:Download", home, volumes))
        assertEquals(home, ExternalStorageDocs.pathFor("primary:", home, volumes))
        assertEquals("$home/Documents/a", ExternalStorageDocs.pathFor("home:a", home, volumes))
        assertEquals("/storage/1A2B-3C4D/x/y", ExternalStorageDocs.pathFor("1A2B-3C4D:x/y", home, volumes))
        assertNull(ExternalStorageDocs.pathFor("FFFF-0000:x", home, volumes))
        assertNull(ExternalStorageDocs.pathFor("nocolon", home, volumes))
    }

    @Test
    fun documentUrisOfTheExternalStorageProvider() {
        val home = "/storage/emulated/10"
        val authority = ExternalStorageDocs.AUTHORITY
        assertEquals("$home/Download", ExternalStorageDocs.pathForUri(authority, listOf("document", "primary:Download"), home, volumes))
        assertEquals(home, ExternalStorageDocs.pathForUri(authority, listOf("root", "primary"), home, volumes))
        assertEquals("/storage/1A2B-3C4D/x", ExternalStorageDocs.pathForUri(authority, listOf("tree", "1A2B-3C4D:", "document", "1A2B-3C4D:x"), home, volumes))
        assertEquals("/storage/1A2B-3C4D", ExternalStorageDocs.pathForUri(authority, listOf("tree", "1A2B-3C4D:"), home, volumes))
        assertNull(ExternalStorageDocs.pathForUri("com.android.providers.downloads.documents", listOf("document", "1"), home, volumes))
        assertNull(ExternalStorageDocs.pathForUri(authority, listOf("search"), home, volumes))
    }

    @Test
    fun fileUriPaths() {
        assertEquals("/storage/emulated/10/a b", ExternalStorageDocs.pathForFileUri("file:///storage/emulated/10/a%20b"))
        assertNull(ExternalStorageDocs.pathForFileUri("content://x/y"))
    }
}
