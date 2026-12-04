package org.lineageos.pcfiles

import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import android.os.PersistableBundle
import android.provider.MediaStore
import org.lineageos.pcfiles.core.ClipMode
import org.lineageos.pcfiles.core.FileClipboard
import org.lineageos.pcfiles.core.FileTypes
import org.lineageos.pcfiles.core.Paths

/**
 * Copy and Cut through Android's clipboard, so that files go between this app and the desktop
 * (Launcher3 of LineageOS for PCs, its DesktopClipboard): the files' URIs, and the mode in the clip's
 * extras. A clip of file URIs without the mode (another app's) pastes as a copy.
 */
class SystemClipboard(private val context: Context, private val rootPaths: () -> List<String>) {
    private val manager: ClipboardManager? = context.getSystemService(ClipboardManager::class.java)

    /** What the system clipboard held the last time this app wrote or read it. */
    private var lastSeen: FileClipboard? = null

    fun publish(clip: FileClipboard?) {
        if (clip == lastSeen) return
        lastSeen = clip
        runCatching { clip?.let { manager?.setPrimaryClip(buildClip(it)) } ?: manager?.clearPrimaryClip() }
    }

    /** Plain text (a path) replaces whatever the clipboard held, files included, as text copied anywhere does. */
    fun publishText(text: String) {
        lastSeen = null
        runCatching { manager?.setPrimaryClip(ClipData.newPlainText(TEXT_LABEL, text)) }
    }

    /**
     * The clipboard to use once a window has the focus: the system clipboard's files when another app
     * changed it since this app looked, else [current]. Text copied elsewhere ends the files' turn.
     */
    fun sync(current: FileClipboard?): FileClipboard? {
        val read = runCatching { readFiles() }.getOrNull()
        if (read == lastSeen) return current
        lastSeen = read
        return read
    }

    private fun buildClip(clip: FileClipboard): ClipData {
        val uris = clip.paths.map(FileShareProvider::uriFor)
        val types = clip.paths.map { FileTypes.mimeFor(Paths.name(it)) }.distinct().toTypedArray()
        val description = ClipDescription(CLIP_LABEL, types).apply {
            extras = PersistableBundle().apply { putString(EXTRA_CLIP_MODE, MODE_NAMES.getValue(clip.mode)) }
        }
        return ClipData(description, ClipData.Item(uris.first())).apply {
            uris.drop(1).forEach { addItem(ClipData.Item(it)) }
        }
    }

    private fun readFiles(): FileClipboard? {
        val clip = manager?.primaryClip ?: return null
        val paths = (0 until clip.itemCount).mapNotNull { clip.getItemAt(it).uri }.mapNotNull(::pathOf)
        if (paths.isEmpty()) return null
        val mode = MODES[clip.description.extras?.getString(EXTRA_CLIP_MODE)] ?: ClipMode.COPY
        return FileClipboard(mode, paths)
    }

    private fun pathOf(uri: Uri): String? =
        FileShareProvider.pathOf(uri, rootPaths()) ?: ContentPaths.read(context.contentResolver, uri, rootPaths())

    companion object {
        /** Keep in sync with Launcher3's DesktopClipboard. */
        const val EXTRA_CLIP_MODE = "org.lineageos.pcfiles.extra.CLIP_MODE"
        private const val CLIP_LABEL = "pcfiles"
        private const val TEXT_LABEL = "path"
        private val MODE_NAMES = mapOf(ClipMode.COPY to "copy", ClipMode.CUT to "cut")
        private val MODES = MODE_NAMES.entries.associate { (mode, name) -> name to mode }
    }
}

/** The path a content URI of another app names (the media store's, a file manager's), within [roots]. */
object ContentPaths {
    fun read(resolver: ContentResolver, uri: Uri, roots: List<String>): String? {
        if (uri.scheme != ContentResolver.SCHEME_CONTENT) return null
        val path = runCatching {
            resolver.query(uri, arrayOf(MediaStore.MediaColumns.DATA), null, null, null)?.use { cursor ->
                cursor.takeIf { it.moveToFirst() }?.getString(0)
            }
        }.getOrNull() ?: return null
        val normalized = Paths.normalize(path)
        return normalized.takeIf { roots.any { root -> Paths.isInside(normalized, root) } }
    }
}
