package org.lineageos.pcfiles.core

import java.io.ByteArrayOutputStream
import java.text.Normalizer
import java.util.Locale

/** Absolute POSIX paths as plain strings: no file system access. */
object Paths {
    private val COMPOUND_EXTENSIONS = setOf("gz", "bz2", "xz", "zst", "lz", "lzma", "z")

    /** Collapses "//", "." and "..", and drops the trailing slash ("/" stays "/"). */
    fun normalize(path: String): String {
        val parts = ArrayDeque<String>()
        path.split('/').forEach { part -> applySegment(parts, part) }
        return "/" + parts.joinToString("/")
    }

    private val SEGMENT_RULES: Map<String, (ArrayDeque<String>) -> Unit> = mapOf(
        "" to {},
        "." to {},
        ".." to { parts -> parts.removeLastOrNull() },
    )

    private fun applySegment(parts: ArrayDeque<String>, part: String) {
        SEGMENT_RULES[part]?.let { return it(parts) }
        parts.addLast(part)
    }

    fun parent(path: String): String? {
        if (path == "/") return null
        val cut = path.lastIndexOf('/')
        return path.substring(0, cut).ifEmpty { "/" }
    }

    fun child(dir: String, name: String): String = if (dir == "/") "/$name" else "$dir/$name"

    fun name(path: String): String = if (path == "/") "/" else path.substringAfterLast('/')

    fun isInside(path: String, ancestor: String): Boolean =
        path == ancestor || ancestor == "/" || path.startsWith("$ancestor/")

    /** ("backup", "tar.gz"), ("photo", "jpg"); a leading dot alone is not an extension. */
    fun splitExtension(name: String): Pair<String, String> {
        val dot = name.lastIndexOf('.')
        if (dot <= 0) return name to ""
        val base = name.substring(0, dot)
        val extension = name.substring(dot + 1)
        val isCompound = extension.lowercase(Locale.ROOT) in COMPOUND_EXTENSIONS &&
            base.lowercase(Locale.ROOT).endsWith(".tar") && base.length > 4
        if (isCompound) return base.dropLast(4) to "tar.$extension"
        return base to extension
    }
}

/** Case and accent folding for comparing and searching names. */
object TextKeys {
    private val MARKS = Regex("\\p{Mn}+")

    fun fold(text: String): String =
        MARKS.replace(Normalizer.normalize(text, Normalizer.Form.NFD), "").lowercase(Locale.ROOT)
}

/** RFC 3986 percent coding of paths (UTF-8); "/" and unreserved characters stay as they are. */
object PercentCoding {
    private const val KEPT = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-._~/"
    private const val HEX_DIGITS = "0123456789abcdefABCDEF"

    fun encode(text: String): String = buildString {
        text.toByteArray(Charsets.UTF_8).forEach { byte -> appendByte(byte.toInt() and 0xFF) }
    }

    private fun StringBuilder.appendByte(value: Int) {
        val char = value.toChar()
        if (value < 0x80 && char in KEPT) {
            append(char)
            return
        }
        append('%').append("%02X".format(value))
    }

    /** Null when a "%" is not followed by two hex digits. */
    fun decode(text: String): String? {
        val out = ByteArrayOutputStream()
        var index = 0
        while (index < text.length) {
            val char = text[index]
            if (char != '%') {
                out.write(char.toString().toByteArray(Charsets.UTF_8))
                index++
                continue
            }
            val hex = text.substring(index + 1, minOf(index + 3, text.length))
            if (hex.length != 2 || !hex.all { it in HEX_DIGITS }) return null
            out.write(hex.toInt(16))
            index += 3
        }
        return out.toString(Charsets.UTF_8.name())
    }
}
