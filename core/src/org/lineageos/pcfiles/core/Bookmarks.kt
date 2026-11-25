package org.lineageos.pcfiles.core

/** A folder in the sidebar; without [customLabel] it shows the folder's name. */
data class Bookmark(val path: String, val customLabel: String? = null) {
    val label: String get() = customLabel ?: Paths.name(path)
}

data class Bookmarks(val items: List<Bookmark>) {
    fun has(path: String): Boolean = items.any { it.path == path }

    fun add(path: String): Bookmarks = if (has(path)) this else Bookmarks(items + Bookmark(path))

    fun remove(path: String): Bookmarks = Bookmarks(items.filterNot { it.path == path })

    /** A blank label goes back to the folder's name. */
    fun rename(path: String, label: String): Bookmarks = Bookmarks(
        items.map { mark -> mark.takeUnless { it.path == path } ?: mark.copy(customLabel = label.trim().ifEmpty { null }) },
    )

    fun move(path: String, toIndex: Int): Bookmarks {
        val mark = items.firstOrNull { it.path == path } ?: return this
        val rest = items.filterNot { it.path == path }
        val at = toIndex.coerceIn(0, rest.size)
        return Bookmarks(rest.take(at) + mark + rest.drop(at))
    }

    /** One line per bookmark: path and label, percent-coded, separated by a tab. */
    fun encode(): String = items.joinToString("\n") { mark ->
        PercentCoding.encode(mark.path) + "\t" + mark.customLabel?.let(PercentCoding::encode).orEmpty()
    }

    companion object {
        val EMPTY = Bookmarks(emptyList())

        fun parse(text: String): Bookmarks = Bookmarks(
            text.lines().filter { it.isNotBlank() }.mapNotNull { line ->
                val path = PercentCoding.decode(line.substringBefore('\t')) ?: return@mapNotNull null
                val label = line.substringAfter('\t', "").takeIf { it.isNotEmpty() }?.let(PercentCoding::decode)
                Bookmark(path, label)
            },
        )
    }
}
