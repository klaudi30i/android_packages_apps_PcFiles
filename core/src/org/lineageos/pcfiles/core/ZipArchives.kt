package org.lineageos.pcfiles.core

import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.nio.charset.Charset
import java.util.zip.ZipEntry
import java.util.zip.ZipException
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

/** "Compress" and "Extract here" for zip archives (java.util.zip). */
object ZipArchives {
    private const val EXTENSION = "zip"
    private const val BUFFER_BYTES = 256 * 1024

    /** Names tried for archives written by other systems, after UTF-8. */
    private val FALLBACK_CHARSETS = listOf("IBM437", "ISO-8859-1")

    /** "Fotos.zip" for one item (without its extension), "<word>.zip" for several. */
    fun archiveName(sources: List<String>, word: String): String {
        val base = sources.singleOrNull()?.let { Paths.splitExtension(Paths.name(it)).first } ?: word
        return "$base.$EXTENSION"
    }

    /** Writes [target]; false when cancelled (nothing is left behind). */
    fun compress(sources: List<File>, target: File, cancel: CancelToken, onProgress: (Long, Long) -> Unit = { _, _ -> }): Boolean {
        val total = DirectoryStats.measure(sources, cancel).bytes
        val part = File(target.parentFile, ".${target.name}.part")
        var done = 0L
        try {
            ZipOutputStream(part.outputStream().buffered()).use { zip ->
                sources.forEach { source ->
                    addTree(zip, source, source.name, cancel) { count ->
                        done += count
                        onProgress(done, total)
                    }
                }
            }
            if (!part.renameTo(target)) throw IOException("Cannot write ${target.path}")
            return true
        } catch (_: CancelledException) {
            part.delete()
            return false
        } catch (error: Throwable) {
            part.delete()
            throw error
        }
    }

    private fun addTree(zip: ZipOutputStream, file: File, name: String, cancel: CancelToken, onBytes: (Int) -> Unit) {
        cancel.check()
        val entry = ZipEntry(if (file.isDirectory) "$name/" else name).apply { time = file.lastModified() }
        zip.putNextEntry(entry)
        if (!file.isDirectory) file.inputStream().use { copy(it, zip, cancel, onBytes) }
        zip.closeEntry()
        if (file.isDirectory) file.readChildren().forEach { addTree(zip, it, "$name/${it.name}", cancel, onBytes) }
    }

    /**
     * Extracts next to the archive: one top folder comes out as it is, several items go into a folder
     * named after the archive (a taken name gets a number). Returns what was made, or null when cancelled.
     * Entries that would land outside it ("../") are skipped.
     */
    fun extract(archive: File, intoDir: File, cancel: CancelToken, onProgress: (Long, Long) -> Unit = { _, _ -> }): File? {
        val (zip, entries) = openZip(archive)
        zip.use {
            val top = singleTopFolder(entries)
            val baseName = top ?: Paths.splitExtension(archive.name).first
            val destination = File(intoDir, ConflictNames.keepBoth(baseName, true) { File(intoDir, it).exists() })
            val prefix = top?.let { "$it/" }.orEmpty()
            val total = entries.sumOf { it.size.coerceAtLeast(0) }
            var done = 0L
            try {
                if (!destination.mkdirs()) throw IOException("Cannot create ${destination.path}")
                entries.forEach { entry ->
                    writeEntry(zip, entry, destination, entry.name.trimStart('/').removePrefix(prefix), cancel) { count ->
                        done += count
                        onProgress(done, total)
                    }
                }
            } catch (_: CancelledException) {
                destination.deleteRecursively()
                return null
            }
            return destination
        }
    }

    private fun writeEntry(zip: ZipFile, entry: ZipEntry, destination: File, relative: String, cancel: CancelToken, onBytes: (Int) -> Unit) {
        cancel.check()
        if (relative.isEmpty()) return
        val target = File(destination, relative)
        if (!target.canonicalPath.startsWith(destination.canonicalPath + File.separator)) return
        if (entry.isDirectory) {
            target.mkdirs()
            return
        }
        target.parentFile?.mkdirs()
        zip.getInputStream(entry).use { input -> target.outputStream().use { copy(input, it, cancel, onBytes) } }
        if (entry.time > 0) target.setLastModified(entry.time)
    }

    private fun singleTopFolder(entries: List<ZipEntry>): String? {
        val names = entries.map { it.name.trimStart('/') }.filter { it.isNotEmpty() }
        val top = names.map { it.substringBefore('/') }.distinct().singleOrNull() ?: return null
        return top.takeIf { names.all { it.startsWith("$top/") } }
    }

    /** UTF-8 first; archives from other systems may use an older code page for names. */
    private fun openZip(archive: File): Pair<ZipFile, List<ZipEntry>> {
        val charsets = listOf(Charsets.UTF_8) + FALLBACK_CHARSETS.filter { Charset.isSupported(it) }.map { Charset.forName(it) }
        charsets.forEach { charset ->
            val zip = ZipFile(archive, charset)
            try {
                return zip to zip.entries().toList()
            } catch (_: IllegalArgumentException) {
                zip.close()
            } catch (_: ZipException) {
                zip.close()
            }
        }
        throw ZipException("Cannot read the names in ${archive.path}")
    }

    private fun copy(input: InputStream, output: OutputStream, cancel: CancelToken, onBytes: (Int) -> Unit) {
        val buffer = ByteArray(BUFFER_BYTES)
        while (true) {
            cancel.check()
            val count = input.read(buffer)
            if (count < 0) return
            output.write(buffer, 0, count)
            onBytes(count)
        }
    }
}
