package org.lineageos.pcfiles.core

import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException

/** The ".trashinfo" text of the freedesktop.org trash: the original path and the local deletion time. */
object TrashInfo {
    private const val HEADER = "[Trash Info]"
    private val DATE = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss")

    fun format(originalPath: String, deletedAt: Long, zone: ZoneId): String {
        val date = Instant.ofEpochMilli(deletedAt).atZone(zone).toLocalDateTime().format(DATE)
        return "$HEADER\nPath=${PercentCoding.encode(originalPath)}\nDeletionDate=$date\n"
    }

    fun parse(text: String, zone: ZoneId): Pair<String, Long>? {
        val values = text.lines().filter { '=' in it }.associate { it.substringBefore('=') to it.substringAfter('=') }
        val path = values["Path"]?.let(PercentCoding::decode) ?: return null
        val date = values["DeletionDate"]?.let(::parseDate) ?: return null
        return path to date.atZone(zone).toInstant().toEpochMilli()
    }

    private fun parseDate(text: String): LocalDateTime? = try {
        LocalDateTime.parse(text)
    } catch (_: DateTimeParseException) {
        null
    }
}

/** An item in a trash: [name] is its name in "files/", which may differ from the original one. */
data class TrashItem(
    val trashDir: String,
    val name: String,
    val originalPath: String,
    val deletedAt: Long,
    val isDirectory: Boolean,
    val size: Long,
    val modified: Long,
    val childCount: Int?,
) {
    val path: String get() = "$trashDir/${TrashCan.FILES}/$name"

    /** The list shows the original name; the path stays the one inside the trash. */
    fun toEntry() = FileEntry(
        path, Paths.name(originalPath), isDirectory, size, modified, childCount, TrashMark(originalPath, deletedAt),
    )
}

/**
 * The trash of one volume, in the freedesktop.org layout at its root: ".Trash/files" holds the items,
 * ".Trash/info" one ".trashinfo" each. Trashing is a rename, so it stays on the volume.
 */
class TrashCan(val root: String, private val zone: ZoneId, private val clock: () -> Long) {
    val dir: String = Paths.child(root, FOLDER)
    private val files = File(dir, FILES)
    private val info = File(dir, INFO)

    fun trash(path: String): TrashItem {
        val source = File(path)
        if (!source.exists() && !source.isSymlink()) throw FileNotFoundException(path)
        if (!(files.isDirectory || files.mkdirs()) || !(info.isDirectory || info.mkdirs())) {
            throw IOException("Cannot create $dir")
        }
        val name = ConflictNames.keepBoth(source.name, source.isDirectory) { isTaken(it) }
        val infoFile = infoFor(name)
        infoFile.writeText(TrashInfo.format(Paths.normalize(path), clock(), zone))
        if (!source.renameTo(File(files, name))) {
            infoFile.delete()
            throw IOException("Cannot move $path to the trash")
        }
        return readItem(name) ?: throw IOException("Cannot read the trash entry of $path")
    }

    fun list(): List<TrashItem> =
        info.listFiles().orEmpty().filter { it.name.endsWith(INFO_SUFFIX) }
            .mapNotNull { readItem(it.name.removeSuffix(INFO_SUFFIX)) }

    fun find(pathInTrash: String): TrashItem? {
        if (Paths.parent(pathInTrash) != files.path) return null
        return readItem(Paths.name(pathInTrash))
    }

    /** Back where it was (the folders on the way are made again); a taken name gets a number. */
    fun restore(item: TrashItem): String {
        val original = File(item.originalPath)
        val parent = original.parentFile ?: throw IOException("No folder for ${item.originalPath}")
        if (!parent.isDirectory && !parent.mkdirs()) throw IOException("Cannot create ${parent.path}")
        val target = File(parent, ConflictNames.keepBoth(original.name, item.isDirectory) { File(parent, it).exists() })
        if (!File(item.path).renameTo(target)) throw IOException("Cannot restore ${item.path}")
        infoFor(item.name).delete()
        return target.path
    }

    fun delete(item: TrashItem) {
        Deleter.deleteTree(File(item.path))
        infoFor(item.name).delete()
    }

    fun empty() {
        listOf(files, info).forEach { folder -> folder.listFiles().orEmpty().forEach { Deleter.deleteTree(it) } }
    }

    private fun isTaken(name: String) = File(files, name).exists() || infoFor(name).exists()

    private fun infoFor(name: String) = File(info, name + INFO_SUFFIX)

    private fun readItem(name: String): TrashItem? {
        val file = File(files, name)
        val infoFile = infoFor(name)
        if (!file.exists() || !infoFile.isFile) return null
        val (original, deletedAt) = TrashInfo.parse(infoFile.readText(), zone) ?: return null
        val entry = DirectoryLister.entryFor(file, includeHidden = true)
        return TrashItem(dir, name, original, deletedAt, entry.isDirectory, entry.size, entry.modified, entry.childCount)
    }

    companion object {
        const val FOLDER = ".Trash"
        const val FILES = "files"
        const val INFO = "info"
        private const val INFO_SUFFIX = ".trashinfo"
    }
}

/** The trash cans of every volume; the sidebar's Trash shows them together. */
class TrashCans(private val roots: List<String>, private val zone: ZoneId, private val clock: () -> Long) {
    fun canFor(path: String): TrashCan? =
        roots.filter { Paths.isInside(path, it) }.maxByOrNull { it.length }?.let(::canAt)

    fun canAt(root: String) = TrashCan(root, zone, clock)

    fun listAll(): List<TrashItem> = roots.flatMap { canAt(it).list() }

    fun isInTrash(path: String): Boolean = roots.any { Paths.isInside(path, Paths.child(it, TrashCan.FOLDER)) }

    /** The can an item of the trash belongs to. */
    fun canOf(item: TrashItem): TrashCan = canAt(Paths.parent(item.trashDir) ?: "/")
}
