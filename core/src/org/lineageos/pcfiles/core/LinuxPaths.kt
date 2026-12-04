package org.lineageos.pcfiles.core

/**
 * A path as the Linux containers see it: the user's storage is the container's home (`~`) and the volumes vold
 * mounts are under `/media/<uuid>`. A path the containers do not see stays as Android names it.
 */
object LinuxPaths {
    private const val HOME = "~"
    private const val MEDIA = "/media"

    private val VIEWS: List<(StorageRoot) -> String?> = listOf(
        { root -> HOME.takeIf { root.isPrimary } },
        { root -> root.uuid?.takeUnless { root.isDiskMount }?.let { "$MEDIA/$it" } },
    )

    fun of(path: String, roots: List<StorageRoot>): String {
        val root = StorageRoots.rootFor(path, roots) ?: return path
        val base = VIEWS.firstNotNullOfOrNull { view -> view(root) } ?: return path
        return base + path.removePrefix(root.path)
    }

    /** One path per line. */
    fun ofAll(paths: List<String>, roots: List<StorageRoot>): String = paths.joinToString("\n") { of(it, roots) }
}
