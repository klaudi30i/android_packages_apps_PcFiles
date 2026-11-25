package org.lineageos.pcfiles.core

/** Where a trashed item came from and when it was trashed (epoch milliseconds). */
data class TrashMark(val originalPath: String, val deletedAt: Long)

/**
 * One item of a listing. [size] is in bytes for files; folders carry [childCount] (null when unreadable).
 * Items of the trash carry a [trash] mark; their [path] is inside the trash.
 */
data class FileEntry(
    val path: String,
    val name: String,
    val isDirectory: Boolean,
    val size: Long,
    val modified: Long,
    val childCount: Int? = null,
    val trash: TrashMark? = null,
) {
    val isHidden: Boolean get() = name.startsWith(".")
    val parent: String get() = Paths.parent(path) ?: "/"
    val kind: FileKind get() = FileTypes.kindFor(name, isDirectory)
    val mime: String get() = if (isDirectory) FileTypes.DIRECTORY_MIME else FileTypes.mimeFor(name)

    /** What the list shows for the item's place: the original folder in the trash, the parent elsewhere. */
    val locationPath: String get() = trash?.originalPath?.let { Paths.parent(it) } ?: parent
}
