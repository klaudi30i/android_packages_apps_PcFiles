package org.lineageos.pcfiles.core

/** Paths in the app's content URIs (open, open with, share, drag to other apps). */
object ShareUris {
    fun encode(path: String): String = PercentCoding.encode(path)

    /** The path of a URI's path part, or null when it is malformed or outside the storage [roots]. */
    fun decode(encoded: String, roots: List<String>): String? {
        val decoded = PercentCoding.decode(encoded)?.takeIf { it.startsWith("/") } ?: return null
        val path = Paths.normalize(decoded)
        return path.takeIf { roots.any { root -> Paths.isInside(path, root) } }
    }
}

/** Folders other apps ask to show: document ids of Android's external storage provider, and file URIs. */
object ExternalStorageDocs {
    private const val FILE_SCHEME = "file://"

    /** "primary:Download", "home:Work" (the Documents folder) or "<volume uuid>:dir". */
    fun pathFor(documentId: String, primaryPath: String, volumesByUuid: Map<String, String>): String? {
        if (':' !in documentId) return null
        val base = baseFor(documentId.substringBefore(':'), primaryPath, volumesByUuid) ?: return null
        val relative = documentId.substringAfter(':')
        if (relative.isEmpty()) return base
        return Paths.normalize("$base/$relative")
    }

    private fun baseFor(rootId: String, primaryPath: String, volumesByUuid: Map<String, String>): String? = when (rootId) {
        "primary" -> primaryPath
        "home" -> Paths.child(primaryPath, "Documents")
        else -> volumesByUuid[rootId]
    }

    fun pathForFileUri(uri: String): String? {
        if (!uri.startsWith(FILE_SCHEME)) return null
        return PercentCoding.decode(uri.removePrefix(FILE_SCHEME))?.let(Paths::normalize)
    }
}
