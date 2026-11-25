package org.lineageos.pcfiles.core

import java.io.File
import java.io.IOException

/** An operation Ctrl+Z can take back. [touchedPaths]: where its items are now (their folders reload). */
sealed interface UndoStep {
    val touchedPaths: List<String>

    data class Renamed(val from: String, val to: String) : UndoStep {
        override val touchedPaths get() = listOf(to)
    }

    /** Each pair: where the item was, where it went. */
    data class Moved(val pairs: List<Pair<String, String>>) : UndoStep {
        override val touchedPaths get() = pairs.map { it.second }
    }

    /** Copies, new folders, archives: undoing sends them to the trash. */
    data class Created(val paths: List<String>) : UndoStep {
        override val touchedPaths get() = paths
    }

    data class Trashed(val items: List<TrashItem>) : UndoStep {
        override val touchedPaths get() = items.map { it.path }
    }
}

data class UndoHistory(val steps: List<UndoStep>) {
    fun push(step: UndoStep) = UndoHistory((steps + step).takeLast(LIMIT))

    fun pop(): Pair<UndoStep, UndoHistory>? = steps.lastOrNull()?.let { it to UndoHistory(steps.dropLast(1)) }

    companion object {
        const val LIMIT = 20
        val EMPTY = UndoHistory(emptyList())
    }
}

/** [paths]: where the items are now, to select them. */
data class UndoOutcome(val paths: List<String>, val errors: List<TransferError>)

class UndoRunner(private val trash: TrashCans) {
    private val runners: Map<Class<out UndoStep>, (UndoStep) -> UndoOutcome> = mapOf(
        UndoStep.Renamed::class.java to { step -> undoRename(step as UndoStep.Renamed) },
        UndoStep.Moved::class.java to { step -> undoMove(step as UndoStep.Moved) },
        UndoStep.Created::class.java to { step -> undoCreate(step as UndoStep.Created) },
        UndoStep.Trashed::class.java to { step -> undoTrash(step as UndoStep.Trashed) },
    )

    fun undo(step: UndoStep): UndoOutcome = runners.getValue(step.javaClass)(step)

    private fun undoRename(step: UndoStep.Renamed): UndoOutcome = collect(listOf(step.to), { it }) { moveBack(step.to, step.from) }

    private fun undoMove(step: UndoStep.Moved): UndoOutcome =
        collect(step.pairs.map { it.second }, { it }) { now -> moveBack(now, step.pairs.first { it.second == now }.first) }

    private fun undoCreate(step: UndoStep.Created): UndoOutcome = collect(step.paths, { it }) { path ->
        val can = trash.canFor(path) ?: throw IOException("No trash for $path")
        can.trash(path)
        null
    }

    private fun undoTrash(step: UndoStep.Trashed): UndoOutcome = collect(step.items, { it.originalPath }) { item -> trash.canOf(item).restore(item) }

    /** Back to [original]; across volumes it is copied back and removed. */
    private fun moveBack(now: String, original: String): String {
        val target = File(original)
        if (target.exists()) throw IOException("$original exists")
        target.parentFile?.mkdirs()
        if (File(now).renameTo(target)) return original
        val engine = TransferEngine({ ConflictAnswer(ConflictChoice.SKIP) })
        val parent = target.parentFile?.path ?: throw IOException("No folder for $original")
        val result = engine.run(TransferRequest(TransferKind.MOVE, listOf(now), parent))
        val arrived = result.done.singleOrNull()?.second ?: throw IOException("Cannot move $now back")
        if (arrived != original && !File(arrived).renameTo(target)) throw IOException("Cannot rename $arrived")
        return original
    }

    private fun <T> collect(items: List<T>, pathOf: (T) -> String, action: (T) -> String?): UndoOutcome {
        val paths = mutableListOf<String>()
        val errors = mutableListOf<TransferError>()
        items.forEach { item ->
            try {
                action(item)?.let { paths += it }
            } catch (error: IOException) {
                errors += TransferError(pathOf(item), TransferFailure.IO, error.message)
            }
        }
        return UndoOutcome(paths, errors)
    }
}
