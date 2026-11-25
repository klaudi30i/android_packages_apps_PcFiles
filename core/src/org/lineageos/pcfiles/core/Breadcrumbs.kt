package org.lineageos.pcfiles.core

enum class CrumbKind { HOME, VOLUME, FILE_SYSTEM, FOLDER }

/** One button of the path bar. Crumbs [isBeyond] the current folder stay after going up, dimmed. */
data class Crumb(
    val path: String,
    val label: String,
    val kind: CrumbKind,
    val isCurrent: Boolean,
    val isBeyond: Boolean,
)

object Breadcrumbs {
    /** Crumbs from the storage root (or "/") down to [trail], which is [current] or a folder below it. */
    fun build(current: String, trail: String?, roots: List<StorageRoot>): List<Crumb> {
        val end = trail?.takeIf { Paths.isInside(it, current) } ?: current
        val root = StorageRoots.rootFor(current, roots)
        val base = root?.path ?: "/"
        val first = Crumb(base, root?.label ?: "/", kindOf(root), base == current, isBeyond = false)
        val names = end.removePrefix(base).split('/').filter { it.isNotEmpty() }
        val folders = names.runningFold(base) { path, name -> Paths.child(path, name) }.drop(1)
        return listOf(first) + folders.map { path ->
            Crumb(path, Paths.name(path), CrumbKind.FOLDER, path == current, isBeyond = path.length > current.length)
        }
    }

    private val ROOT_KINDS = mapOf(true to CrumbKind.HOME, false to CrumbKind.VOLUME)

    private fun kindOf(root: StorageRoot?): CrumbKind = root?.let { ROOT_KINDS.getValue(it.isPrimary) } ?: CrumbKind.FILE_SYSTEM

    /** The trail stays while the new folder is on it; elsewhere the trail starts again. */
    fun nextTrail(trail: String?, path: String): String =
        trail?.takeIf { Paths.isInside(it, path) } ?: path
}
