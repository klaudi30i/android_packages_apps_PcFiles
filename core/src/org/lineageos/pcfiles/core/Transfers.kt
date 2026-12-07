package org.lineageos.pcfiles.core

enum class TransferKind { COPY, MOVE }

/** Copy or move [sources] into [targetDir]. */
data class TransferRequest(val kind: TransferKind, val sources: List<String>, val targetDir: String)

enum class ClipMode { COPY, CUT }

/** What Ctrl+C or Ctrl+X put aside; shared by every tab and window. */
data class FileClipboard(val mode: ClipMode, val paths: List<String>) {
    fun isCut(path: String): Boolean = mode == ClipMode.CUT && path in paths

    fun toRequest(targetDir: String): TransferRequest = TransferRequest(KINDS.getValue(mode), paths, targetDir)

    private companion object {
        val KINDS = mapOf(ClipMode.COPY to TransferKind.COPY, ClipMode.CUT to TransferKind.MOVE)
    }
}

enum class TransferCheck { OK, INTO_ITSELF, NOTHING_TO_DO }

object TransferRules {
    fun check(request: TransferRequest): TransferCheck {
        if (request.sources.isEmpty()) return TransferCheck.NOTHING_TO_DO
        if (request.sources.any { Paths.isInside(request.targetDir, it) }) return TransferCheck.INTO_ITSELF
        val isMoveInPlace = request.kind == TransferKind.MOVE && request.sources.all { Paths.parent(it) == request.targetDir }
        if (isMoveInPlace) return TransferCheck.NOTHING_TO_DO
        return TransferCheck.OK
    }
}

/** Drag and drop: within a volume items move, to another volume they are copied; Ctrl copies, Shift moves. */
object DropPolicy {
    fun kindFor(
        sources: List<String>,
        targetDir: String,
        roots: List<StorageRoot>,
        ctrl: Boolean = false,
        shift: Boolean = false,
    ): TransferKind? {
        val kind = when {
            ctrl -> TransferKind.COPY
            shift -> TransferKind.MOVE
            isSameVolume(sources, targetDir, roots) -> TransferKind.MOVE
            else -> TransferKind.COPY
        }
        return kind.takeIf { TransferRules.check(TransferRequest(it, sources, targetDir)) == TransferCheck.OK }
    }

    private fun isSameVolume(sources: List<String>, targetDir: String, roots: List<StorageRoot>): Boolean {
        val target = volumeOf(targetDir, roots)
        return sources.all { volumeOf(it, roots) == target }
    }

    /** A network share is a volume of its own (a mount under ~/mnt): dragging into or out of it copies. */
    private fun volumeOf(path: String, roots: List<StorageRoot>): String? {
        val root = StorageRoots.rootFor(path, roots) ?: return null
        return ShareMounts.shareFolderOf(path, root.path) ?: root.path
    }
}

/** Names for a second item with the same name. */
object ConflictNames {
    private val NUMBERED = Regex("^(.*) \\((\\d+)\\)$")

    /** "photo.jpg" becomes "photo (2).jpg", "photo (2).jpg" becomes "photo (3).jpg". A free name is kept. */
    fun keepBoth(name: String, isDirectory: Boolean, exists: (String) -> Boolean): String {
        if (!exists(name)) return name
        val (base, extension) = split(name, isDirectory)
        val match = NUMBERED.find(base)
        val stem = match?.groupValues?.get(1) ?: base
        val first = match?.groupValues?.get(2)?.toIntOrNull()?.plus(1) ?: 2
        return generateSequence(first) { it + 1 }.map { join("$stem ($it)", extension) }.first { !exists(it) }
    }

    fun keepBoth(name: String, exists: (String) -> Boolean): String = keepBoth(name, false, exists)

    /** Pasting into the same folder: "a (copy).txt", then "a (copy 2).txt". [word] is the user's language. */
    fun copyOf(name: String, word: String, exists: (String) -> Boolean, isDirectory: Boolean = false): String {
        val (base, extension) = split(name, isDirectory)
        return generateSequence(1) { it + 1 }
            .map { n -> join("$base (" + (word.takeIf { n == 1 } ?: "$word $n") + ")", extension) }
            .first { !exists(it) }
    }

    private fun split(name: String, isDirectory: Boolean): Pair<String, String> =
        if (isDirectory) name to "" else Paths.splitExtension(name)

    private fun join(base: String, extension: String) = if (extension.isEmpty()) base else "$base.$extension"
}
