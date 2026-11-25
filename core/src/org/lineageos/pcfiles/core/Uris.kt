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
    const val AUTHORITY = "com.android.externalstorage.documents"
    private const val FILE_SCHEME = "file://"

    /** The document id a URI's path names: the document of a tree, the document itself, or a root. */
    private val DOCUMENT_IDS: Map<String, (List<String>) -> String?> = mapOf(
        "document" to { segments -> segments.getOrNull(1) },
        "root" to { segments -> segments.getOrNull(1)?.let { "$it:" } },
        "tree" to { segments -> segments.getOrNull(3) ?: segments.getOrNull(1) },
    )

    /** The folder of a content URI of Android's external storage provider; null for other providers. */
    fun pathForUri(authority: String?, segments: List<String>, primaryPath: String, volumesByUuid: Map<String, String>): String? {
        if (authority != AUTHORITY) return null
        val documentId = DOCUMENT_IDS[segments.firstOrNull()]?.invoke(segments) ?: return null
        return pathFor(documentId, primaryPath, volumesByUuid)
    }

    /** "primary:Download", "home:Work" (the Documents folder) or "<volume uuid>:dir". */
    fun pathFor(documentId: String, primaryPath: String, volumesByUuid: Map<String, String>): String? {
        if (':' !in documentId) return null
        val base = baseFor(documentId.substringBefore(':'), primaryPath, volumesByUuid) ?: return null
        val relative = documentId.substringAfter(':')
        if (relative.isEmpty()) return base
        return Paths.normalize("$base/$relative")
    }

    /** The provider's own roots; other root ids are volume uuids. */
    private val NAMED_ROOTS: Map<String, (String) -> String> = mapOf(
        "primary" to { primary -> primary },
        "home" to { primary -> Paths.child(primary, "Documents") },
    )

    private fun baseFor(rootId: String, primaryPath: String, volumesByUuid: Map<String, String>): String? =
        NAMED_ROOTS[rootId]?.invoke(primaryPath) ?: volumesByUuid[rootId]

    fun pathForFileUri(uri: String): String? {
        if (!uri.startsWith(FILE_SCHEME)) return null
        return PercentCoding.decode(uri.removePrefix(FILE_SCHEME))?.let(Paths::normalize)
    }
}
