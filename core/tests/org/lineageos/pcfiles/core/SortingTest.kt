package org.lineageos.pcfiles.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

private fun file(name: String, size: Long = 0, modified: Long = 0) =
    FileEntry("/d/$name", name, isDirectory = false, size = size, modified = modified)

private fun dir(name: String, items: Int = 0, modified: Long = 0) =
    FileEntry("/d/$name", name, isDirectory = true, size = 0, modified = modified, childCount = items)

class NaturalOrderTest {
    @Test
    fun numbersCompareByValueAndCaseIsIgnored() {
        val names = listOf("file10", "File2", "file1", "apple", "Banana")
        assertEquals(listOf("apple", "Banana", "file1", "File2", "file10"), names.sortedWith(NaturalOrder))
    }

    @Test
    fun accentsSortWithTheirLetter() {
        val names = listOf("zebra", "Ágata", "abacaxi", "Bola")
        assertEquals(listOf("abacaxi", "Ágata", "Bola", "zebra"), names.sortedWith(NaturalOrder))
    }

    @Test
    fun longNumbersDoNotOverflow() {
        val names = listOf("x99999999999999999999", "x100000000000000000000")
        assertEquals(names, names.sortedWith(NaturalOrder))
    }
}

class SortingTest {
    private val entries = listOf(
        file("b.txt", size = 30, modified = 3),
        dir("Zeta", items = 5, modified = 1),
        file("a.jpg", size = 10, modified = 9),
        dir("alpha", items = 1, modified = 7),
        file("c.mp3", size = 20, modified = 5),
    )

    @Test
    fun foldersComeFirstByName() {
        val sorted = FileSorter.sort(entries, SortOrder(SortField.NAME, descending = false))
        assertEquals(listOf("alpha", "Zeta", "a.jpg", "b.txt", "c.mp3"), sorted.map { it.name })
    }

    @Test
    fun descendingKeepsFoldersFirst() {
        val sorted = FileSorter.sort(entries, SortOrder(SortField.NAME, descending = true))
        assertEquals(listOf("Zeta", "alpha", "c.mp3", "b.txt", "a.jpg"), sorted.map { it.name })
    }

    @Test
    fun sizeSortsFoldersByItemCount() {
        val sorted = FileSorter.sort(entries, SortOrder(SortField.SIZE, descending = false))
        assertEquals(listOf("alpha", "Zeta", "a.jpg", "c.mp3", "b.txt"), sorted.map { it.name })
    }

    @Test
    fun modifiedAndType() {
        val byDate = FileSorter.sort(entries, SortOrder(SortField.MODIFIED, descending = true))
        assertEquals(listOf("alpha", "Zeta", "a.jpg", "c.mp3", "b.txt"), byDate.map { it.name })
        val byType = FileSorter.sort(entries, SortOrder(SortField.TYPE, descending = false))
        assertEquals(listOf("alpha", "Zeta", "a.jpg", "c.mp3", "b.txt"), byType.map { it.name })
    }

    @Test
    fun trashColumnsSortByTheirValues() {
        val old = file("x").copy(trash = TrashMark("/d/old/x", deletedAt = 1))
        val new = file("y").copy(trash = TrashMark("/d/a/y", deletedAt = 2))
        assertEquals(listOf("y", "x"), FileSorter.sort(listOf(old, new), SortOrder(SortField.TRASHED_ON, true)).map { it.name })
        assertEquals(listOf("y", "x"), FileSorter.sort(listOf(old, new), SortOrder(SortField.ORIGINAL_LOCATION, false)).map { it.name })
    }

    @Test
    fun clickingTheSameHeaderFlipsTheDirection() {
        val byName = SortOrder(SortField.NAME, descending = false)
        assertEquals(SortOrder(SortField.NAME, descending = true), byName.toggle(SortField.NAME))
        assertEquals(SortOrder(SortField.MODIFIED, descending = true), byName.toggle(SortField.MODIFIED))
        assertEquals(SortOrder(SortField.SIZE, descending = false), byName.toggle(SortField.SIZE))
    }

    @Test
    fun orderSurvivesTextRoundTrip() {
        val order = SortOrder(SortField.MODIFIED, descending = true)
        assertEquals(order, SortOrder.parse(order.encode()))
        assertEquals(SortOrder.DEFAULT, SortOrder.parse("nonsense"))
    }
}

class ColumnsTest {
    @Test
    fun eachViewHasItsColumns() {
        assertEquals(listOf(SortField.NAME, SortField.SIZE, SortField.TYPE, SortField.MODIFIED), Columns.forView(ListingKind.FOLDER))
        assertEquals(listOf(SortField.NAME, SortField.SIZE, SortField.LOCATION, SortField.MODIFIED), Columns.forView(ListingKind.SEARCH))
        assertEquals(listOf(SortField.NAME, SortField.SIZE, SortField.LOCATION, SortField.MODIFIED), Columns.forView(ListingKind.RECENT))
        assertTrue(SortField.TRASHED_ON in Columns.forView(ListingKind.TRASH))
        assertTrue(SortField.ORIGINAL_LOCATION in Columns.forView(ListingKind.TRASH))
    }

    @Test
    fun anOrderTheViewLacksFallsBackToName() {
        val order = SortOrder(SortField.TRASHED_ON, descending = true)
        assertEquals(SortField.NAME, Columns.fit(order, ListingKind.FOLDER).field)
        assertEquals(order, Columns.fit(order, ListingKind.TRASH))
    }
}
