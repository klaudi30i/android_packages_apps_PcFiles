package org.lineageos.pcfiles.core

import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UndoHistoryTest {
    @Test
    fun lastStepComesFirstAndTheListIsBounded() {
        val history = (1..30).fold(UndoHistory.EMPTY) { h, n -> h.push(UndoStep.Created(listOf("/$n"))) }
        val (step, rest) = history.pop()!!
        assertEquals(UndoStep.Created(listOf("/30")), step)
        assertEquals(UndoHistory.LIMIT - 1, rest.steps.size)
        assertNull(UndoHistory.EMPTY.pop())
    }
}

class UndoStepTest {
    @Test
    fun eachStepNamesWhereItsItemsAreNow() {
        assertEquals(listOf("/b/new"), UndoStep.Renamed("/b/old", "/b/new").touchedPaths)
        assertEquals(listOf("/d/x"), UndoStep.Moved(listOf("/s/x" to "/d/x")).touchedPaths)
        assertEquals(listOf("/c/copy"), UndoStep.Created(listOf("/c/copy")).touchedPaths)
        val item = TrashItem("/v/.Trash", "x", "/v/a/x", 0, false, 0, 0, null)
        assertEquals(listOf(item.path), UndoStep.Trashed(listOf(item)).touchedPaths)
    }
}

class UndoRunnerTest {
    private fun runner(tree: TempTree) = UndoRunner(TrashCans(listOf(tree.root.path), ZoneId.of("UTC")) { 0L })

    @Test
    fun undoRename() = TempTree().use { tree ->
        tree.file("new.txt", "A")
        val outcome = runner(tree).undo(UndoStep.Renamed(tree.path("old.txt"), tree.path("new.txt")))
        assertEquals("A", tree.read("old.txt"))
        assertEquals(listOf(tree.path("old.txt")), outcome.paths)
        assertTrue(outcome.errors.isEmpty())
    }

    @Test
    fun undoMoveSendsItemsBack() = TempTree().use { tree ->
        tree.file("dst/a.txt", "A")
        tree.dir("src")
        runner(tree).undo(UndoStep.Moved(listOf(tree.path("src/a.txt") to tree.path("dst/a.txt"))))
        assertEquals("A", tree.read("src/a.txt"))
        assertFalse(tree.exists("dst/a.txt"))
    }

    @Test
    fun undoCreateTrashesWhatWasMade() = TempTree().use { tree ->
        tree.file("copy.txt")
        runner(tree).undo(UndoStep.Created(listOf(tree.path("copy.txt"))))
        assertFalse(tree.exists("copy.txt"))
        assertTrue(tree.exists(".Trash/files/copy.txt"))
    }

    @Test
    fun undoTrashRestores() = TempTree().use { tree ->
        tree.file("a.txt", "A")
        val cans = TrashCans(listOf(tree.root.path), ZoneId.of("UTC")) { 0L }
        val item = cans.canFor(tree.path("a.txt"))!!.trash(tree.path("a.txt"))
        val outcome = UndoRunner(cans).undo(UndoStep.Trashed(listOf(item)))
        assertEquals("A", tree.read("a.txt"))
        assertEquals(listOf(tree.path("a.txt")), outcome.paths)
    }

    @Test
    fun aRenameThatCannotBeUndoneIsReported() = TempTree().use { tree ->
        tree.file("old.txt")
        tree.file("new.txt")
        val outcome = runner(tree).undo(UndoStep.Renamed(tree.path("old.txt"), tree.path("new.txt")))
        assertEquals(1, outcome.errors.size)
        assertTrue(tree.exists("new.txt"))
    }
}
