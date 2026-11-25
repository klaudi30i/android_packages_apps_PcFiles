package org.lineageos.pcfiles.core

/** Names as people read them: "file2" before "file10", case and accents ignored. */
object NaturalOrder : Comparator<String> {
    private val CHUNKS = Regex("\\d+|\\D+")

    override fun compare(a: String, b: String): Int {
        val left = CHUNKS.findAll(TextKeys.fold(a)).map { it.value }.toList()
        val right = CHUNKS.findAll(TextKeys.fold(b)).map { it.value }.toList()
        left.zip(right).forEach { (x, y) ->
            val order = compareChunks(x, y)
            if (order != 0) return order
        }
        return compareValues(left.size, right.size).takeIf { it != 0 } ?: a.compareTo(b)
    }

    private fun compareChunks(x: String, y: String): Int {
        if (!x[0].isDigit() || !y[0].isDigit()) return x.compareTo(y)
        val a = x.trimStart('0')
        val b = y.trimStart('0')
        return compareValues(a.length, b.length).takeIf { it != 0 } ?: a.compareTo(b)
    }
}

/** A column; [defaultDescending] is the direction of the first click on its header. */
enum class SortField(val defaultDescending: Boolean) {
    NAME(false),
    SIZE(false),
    TYPE(false),
    MODIFIED(true),
    LOCATION(false),
    ORIGINAL_LOCATION(false),
    TRASHED_ON(true),
}

data class SortOrder(val field: SortField, val descending: Boolean) {
    /** The same header again flips the direction; another header starts in its own direction. */
    fun toggle(next: SortField): SortOrder =
        if (next == field) copy(descending = !descending) else SortOrder(next, next.defaultDescending)

    fun encode(): String = "${field.name}:$descending"

    companion object {
        val DEFAULT = SortOrder(SortField.NAME, descending = false)

        fun parse(text: String): SortOrder {
            val field = SortField.entries.firstOrNull { it.name == text.substringBefore(':') } ?: return DEFAULT
            return SortOrder(field, text.substringAfter(':') == "true")
        }
    }
}

object FileSorter {
    private val BY_NAME: Comparator<FileEntry> = Comparator { a, b -> NaturalOrder.compare(a.name, b.name) }

    private val COMPARATORS: Map<SortField, Comparator<FileEntry>> = mapOf(
        SortField.NAME to BY_NAME,
        SortField.SIZE to compareBy { if (it.isDirectory) (it.childCount ?: 0).toLong() else it.size },
        SortField.TYPE to compareBy<FileEntry> { it.kind.ordinal }.thenBy { FileTypes.extensionOf(it.name) },
        SortField.MODIFIED to compareBy { it.modified },
        SortField.LOCATION to Comparator { a, b -> NaturalOrder.compare(a.locationPath, b.locationPath) },
        SortField.ORIGINAL_LOCATION to Comparator { a, b -> NaturalOrder.compare(a.locationPath, b.locationPath) },
        SortField.TRASHED_ON to compareBy { it.trash?.deletedAt ?: 0L },
    )

    /** Folders always come first; ties are broken by name. */
    fun sort(entries: List<FileEntry>, order: SortOrder): List<FileEntry> {
        val within = COMPARATORS.getValue(order.field).then(BY_NAME)
        val directed = if (order.descending) within.reversed() else within
        return entries.sortedWith(compareBy<FileEntry> { !it.isDirectory }.then(directed))
    }
}

/** What a listing is: it decides the columns. */
enum class ListingKind { FOLDER, SEARCH, RECENT, TRASH }

object Columns {
    private val BY_KIND = mapOf(
        ListingKind.FOLDER to listOf(SortField.NAME, SortField.SIZE, SortField.TYPE, SortField.MODIFIED),
        ListingKind.SEARCH to listOf(SortField.NAME, SortField.SIZE, SortField.LOCATION, SortField.MODIFIED),
        ListingKind.RECENT to listOf(SortField.NAME, SortField.SIZE, SortField.LOCATION, SortField.MODIFIED),
        ListingKind.TRASH to listOf(SortField.NAME, SortField.SIZE, SortField.ORIGINAL_LOCATION, SortField.TRASHED_ON),
    )

    fun forView(kind: ListingKind): List<SortField> = BY_KIND.getValue(kind)

    /** A sort order on a column the view does not have falls back to the name. */
    fun fit(order: SortOrder, kind: ListingKind): SortOrder =
        order.takeIf { it.field in forView(kind) } ?: SortOrder.DEFAULT
}
