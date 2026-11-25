package org.lineageos.pcfiles.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PathsTest {
    @Test
    fun normalizeCollapsesSlashesDotsAndParents() {
        assertEquals("/storage/emulated/10/Download", Paths.normalize("/storage//emulated/10/./Download/"))
        assertEquals("/storage/emulated/10", Paths.normalize("/storage/emulated/10/Download/.."))
        assertEquals("/", Paths.normalize("/.."))
        assertEquals("/", Paths.normalize("/"))
    }

    @Test
    fun parentOfRootIsNull() {
        assertEquals("/storage/emulated", Paths.parent("/storage/emulated/10"))
        assertEquals("/", Paths.parent("/storage"))
        assertNull(Paths.parent("/"))
    }

    @Test
    fun childAndName() {
        assertEquals("/a/b", Paths.child("/a", "b"))
        assertEquals("/b", Paths.child("/", "b"))
        assertEquals("b", Paths.name("/a/b"))
        assertEquals("/", Paths.name("/"))
    }

    @Test
    fun insideMeansSameOrBelow() {
        assertTrue(Paths.isInside("/a/b", "/a"))
        assertTrue(Paths.isInside("/a", "/a"))
        assertFalse(Paths.isInside("/ab", "/a"))
        assertTrue(Paths.isInside("/a", "/"))
    }

    @Test
    fun extensionSplit() {
        assertEquals("photo" to "jpg", Paths.splitExtension("photo.jpg"))
        assertEquals("backup" to "tar.gz", Paths.splitExtension("backup.tar.gz"))
        assertEquals(".bashrc" to "", Paths.splitExtension(".bashrc"))
        assertEquals("README" to "", Paths.splitExtension("README"))
        assertEquals("a.b" to "c", Paths.splitExtension("a.b.c"))
    }
}
