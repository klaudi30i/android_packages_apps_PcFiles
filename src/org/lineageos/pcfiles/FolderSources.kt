package org.lineageos.pcfiles

import android.content.ContentResolver
import android.content.Context
import android.os.Bundle
import android.os.FileObserver
import android.provider.MediaStore
import java.io.File
import org.lineageos.pcfiles.core.DirectoryLister
import org.lineageos.pcfiles.core.FileEntry
import org.lineageos.pcfiles.core.RecentFiles
import org.lineageos.pcfiles.core.RecentUses

/** Tells when something in a folder changes (inotify), so the tab reloads. */
class FolderWatcher(path: String, private val onChange: () -> Unit) : FileObserver(File(path), MASK) {
    override fun onEvent(event: Int, path: String?) = onChange()

    private companion object {
        const val MASK = CREATE or DELETE or MOVED_FROM or MOVED_TO or CLOSE_WRITE or ATTRIB or DELETE_SELF or MOVE_SELF
    }
}

/** Recent: files that changed lately (media store) and files opened from the app. */
class RecentSource(private val context: Context) {
    fun read(uses: RecentUses): List<FileEntry> {
        val opened = uses.items.map { File(it.path) }.filter { it.isFile }.map { DirectoryLister.entryFor(it) }
        return RecentFiles.merge(readChanged(), opened, uses, LIMIT)
    }

    private fun readChanged(): List<FileEntry> {
        val args = Bundle().apply {
            putString(ContentResolver.QUERY_ARG_SQL_SELECTION, "${MediaStore.MediaColumns.MIME_TYPE} IS NOT NULL")
            putStringArray(ContentResolver.QUERY_ARG_SORT_COLUMNS, arrayOf(MediaStore.MediaColumns.DATE_MODIFIED))
            putInt(ContentResolver.QUERY_ARG_SORT_DIRECTION, ContentResolver.QUERY_SORT_DIRECTION_DESCENDING)
            putInt(ContentResolver.QUERY_ARG_LIMIT, LIMIT * 2)
        }
        val uri = MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL)
        val projection = arrayOf(MediaStore.MediaColumns.DATA)
        val paths = runCatching {
            context.contentResolver.query(uri, projection, args, null)?.use { cursor ->
                generateSequence { cursor.takeIf { it.moveToNext() }?.getString(0) }.filterNotNull().toList()
            }
        }.getOrNull().orEmpty()
        return paths.map(::File).filter { it.isFile }.map { DirectoryLister.entryFor(it) }
    }

    private companion object {
        const val LIMIT = 200
    }
}
