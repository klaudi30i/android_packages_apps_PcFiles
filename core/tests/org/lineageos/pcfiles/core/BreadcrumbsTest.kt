package org.lineageos.pcfiles.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

private const val HOME = "/storage/emulated/10"
private val ROOTS = listOf(
    StorageRoot(HOME, "Internal storage", isPrimary = true, isRemovable = false),
    StorageRoot("/storage/1A2B-3C4D", "USB", isPrimary = false, isRemovable = true),
)

class BreadcrumbsTest {
    @Test
    fun homeIsTheFirstCrumbInsidePrimaryStorage() {
        val crumbs = Breadcrumbs.build("$HOME/Documents/Work", "$HOME/Documents/Work", ROOTS)
        assertEquals(listOf(CrumbKind.HOME, CrumbKind.FOLDER, CrumbKind.FOLDER), crumbs.map { it.kind })
        assertEquals(listOf(HOME, "$HOME/Documents", "$HOME/Documents/Work"), crumbs.map { it.path })
        assertEquals("Work", crumbs.last().label)
        assertEquals(listOf(false, false, true), crumbs.map { it.isCurrent })
    }

    @Test
    fun volumeCrumbUsesTheVolumeLabel() {
        val crumbs = Breadcrumbs.build("/storage/1A2B-3C4D/fotos", "/storage/1A2B-3C4D/fotos", ROOTS)
        assertEquals(CrumbKind.VOLUME, crumbs.first().kind)
        assertEquals("USB", crumbs.first().label)
        assertEquals(2, crumbs.size)
    }

    @Test
    fun pathsOutsideStorageStartAtTheFileSystemRoot() {
        val crumbs = Breadcrumbs.build("/system/etc", "/system/etc", ROOTS)
        assertEquals(listOf(CrumbKind.FILE_SYSTEM, CrumbKind.FOLDER, CrumbKind.FOLDER), crumbs.map { it.kind })
        assertEquals("/", crumbs.first().path)
    }

    @Test
    fun deeperCrumbsStayAfterGoingUp() {
        val crumbs = Breadcrumbs.build("$HOME/Documents", "$HOME/Documents/Work/2026", ROOTS)
        assertEquals(4, crumbs.size)
        assertEquals(listOf(false, true, false, false), crumbs.map { it.isCurrent })
        assertEquals(listOf(false, false, true, true), crumbs.map { it.isBeyond })
    }

    @Test
    fun trailFollowsNavigation() {
        assertEquals("$HOME/a/b", Breadcrumbs.nextTrail("$HOME/a/b", "$HOME/a"))
        assertEquals("$HOME/c", Breadcrumbs.nextTrail("$HOME/a/b", "$HOME/c"))
        assertEquals("$HOME/a/b/c", Breadcrumbs.nextTrail("$HOME/a/b", "$HOME/a/b/c"))
        assertEquals("$HOME/a", Breadcrumbs.nextTrail(null, "$HOME/a"))
    }
}

class LocationInputTest {
    @Test
    fun absoluteRelativeHomeAndFileUris() {
        assertEquals("/system/etc", LocationInput.parse("/system//etc/", "$HOME/Download", HOME))
        assertEquals("$HOME/Download/sub", LocationInput.parse("sub", "$HOME/Download", HOME))
        assertEquals(HOME, LocationInput.parse("..", "$HOME/Download", HOME))
        assertEquals(HOME, LocationInput.parse("~", "/system", HOME))
        assertEquals("$HOME/Music", LocationInput.parse("~/Music", "/system", HOME))
        assertEquals("$HOME/My Files", LocationInput.parse("file://$HOME/My%20Files", "/", HOME))
    }

    @Test
    fun blankIsNothing() {
        assertNull(LocationInput.parse("   ", HOME, HOME))
    }

    @Test
    fun textShownForAFolder() {
        assertEquals("~/Music", LocationInput.display("$HOME/Music", HOME))
        assertEquals("~", LocationInput.display(HOME, HOME))
        assertEquals("/storage/1A2B-3C4D", LocationInput.display("/storage/1A2B-3C4D", HOME))
    }
}
