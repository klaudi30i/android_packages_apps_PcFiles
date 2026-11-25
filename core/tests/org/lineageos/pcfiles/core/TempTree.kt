package org.lineageos.pcfiles.core

import java.io.File
import java.nio.file.Files

/** A throwaway folder for file system tests; paths are relative to [root]. */
class TempTree : AutoCloseable {
    val root: File = Files.createTempDirectory("pcfiles").toFile().canonicalFile

    fun file(relative: String, text: String = relative, modified: Long? = null): File {
        val file = File(root, relative)
        file.parentFile.mkdirs()
        file.writeText(text)
        modified?.let { file.setLastModified(it) }
        return file
    }

    fun dir(relative: String): File = File(root, relative).also { it.mkdirs() }

    fun path(relative: String): String = File(root, relative).path

    fun read(relative: String): String = File(root, relative).readText()

    fun exists(relative: String): Boolean = File(root, relative).exists()

    fun names(relative: String = ""): Set<String> = File(root, relative).list().orEmpty().toSet()

    override fun close() {
        root.deleteRecursively()
    }
}

/** Answers every conflict the same way and remembers what it was asked. */
class FixedResolver(private val answer: ConflictAnswer) : ConflictResolver {
    val asked = mutableListOf<Conflict>()

    override fun resolve(conflict: Conflict): ConflictAnswer {
        asked += conflict
        return answer
    }
}
