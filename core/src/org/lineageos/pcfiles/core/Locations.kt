package org.lineageos.pcfiles.core

/** What a tab shows: a folder, the recent files or the trash. */
sealed interface Location {
    data class Folder(val path: String) : Location

    data object Recent : Location

    data object Trash : Location
}

val Location.folderPath: String? get() = (this as? Location.Folder)?.path

/** Back and forward of one tab. */
data class History(val backStack: List<Location>, val current: Location, val forwardStack: List<Location>) {
    val canGoBack: Boolean get() = backStack.isNotEmpty()
    val canGoForward: Boolean get() = forwardStack.isNotEmpty()

    fun go(to: Location): History {
        if (to == current) return this
        return History((backStack + current).takeLast(MAX_STEPS), to, emptyList())
    }

    fun back(): History? =
        backStack.lastOrNull()?.let { History(backStack.dropLast(1), it, listOf(current) + forwardStack) }

    fun forward(): History? =
        forwardStack.firstOrNull()?.let { History(backStack + current, it, forwardStack.drop(1)) }

    companion object {
        private const val MAX_STEPS = 50

        fun start(location: Location) = History(emptyList(), location, emptyList())
    }
}

object Navigation {
    /** The folder above, or null at a storage root (the folder above it is not readable) and outside folders. */
    fun parentOf(location: Location, roots: List<StorageRoot>): Location? {
        val path = location.folderPath ?: return null
        if (roots.any { it.path == path }) return null
        return Paths.parent(path)?.let { Location.Folder(it) }
    }
}

/** The location field: what the user types, and what it shows for a folder. */
object LocationInput {
    private const val FILE_SCHEME = "file://"

    fun parse(text: String, current: String, home: String): String? {
        val typed = text.trim()
        if (typed.isEmpty()) return null
        val absolute = when {
            typed.startsWith(FILE_SCHEME) -> PercentCoding.decode(typed.removePrefix(FILE_SCHEME)) ?: return null
            typed == "~" || typed.startsWith("~/") -> home + typed.removePrefix("~")
            typed.startsWith("/") -> typed
            else -> "$current/$typed"
        }
        return Paths.normalize(absolute)
    }

    fun display(path: String, home: String): String {
        if (path == home) return "~"
        if (Paths.isInside(path, home)) return "~" + path.removePrefix(home)
        return path
    }
}
