package org.lineageos.pcfiles

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.MediaStore
import android.provider.OpenableColumns
import java.io.File
import java.io.FileNotFoundException
import org.lineageos.pcfiles.core.FileTypes
import org.lineageos.pcfiles.core.ShareUris

/**
 * content:// URIs for the files the app opens, shares or drags to other apps. Not exported: other apps
 * read only what they were granted. Only paths on the user's volumes are served.
 */
class FileShareProvider : ContentProvider() {
    override fun onCreate(): Boolean = true

    private fun fileFor(uri: Uri): File {
        val roots = context?.services?.rootPaths().orEmpty()
        val path = uri.encodedPath?.let { ShareUris.decode(it, roots) } ?: throw FileNotFoundException(uri.toString())
        return File(path)
    }

    override fun query(uri: Uri, projection: Array<String>?, selection: String?, args: Array<String>?, sort: String?): Cursor {
        val file = fileFor(uri)
        val columns = projection ?: DEFAULT_COLUMNS
        val values: Map<String, Any?> = mapOf(
            OpenableColumns.DISPLAY_NAME to file.name,
            OpenableColumns.SIZE to file.length(),
            MediaStore.MediaColumns.DATA to file.path,
            MediaStore.MediaColumns.MIME_TYPE to typeOf(file),
            MediaStore.MediaColumns.DATE_MODIFIED to file.lastModified() / 1000,
        )
        val known = columns.filter { it in values }.toTypedArray()
        return MatrixCursor(known, 1).apply { addRow(known.map { values[it] }) }
    }

    override fun getType(uri: Uri): String = typeOf(fileFor(uri))

    private fun typeOf(file: File): String = if (file.isDirectory) FileTypes.DIRECTORY_MIME else FileTypes.mimeFor(file.name)

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor =
        ParcelFileDescriptor.open(fileFor(uri), ParcelFileDescriptor.parseMode(mode))

    override fun insert(uri: Uri, values: ContentValues?): Uri? = throw UnsupportedOperationException()

    override fun delete(uri: Uri, selection: String?, args: Array<String>?): Int = throw UnsupportedOperationException()

    override fun update(uri: Uri, values: ContentValues?, selection: String?, args: Array<String>?): Int =
        throw UnsupportedOperationException()

    companion object {
        const val AUTHORITY = "org.lineageos.pcfiles.files"
        private val DEFAULT_COLUMNS = arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE)

        fun uriFor(path: String): Uri =
            Uri.Builder().scheme("content").authority(AUTHORITY).encodedPath(ShareUris.encode(path)).build()

        /** The path of one of our URIs (drag and drop between windows), or null for other apps' URIs. */
        fun pathOf(uri: Uri, roots: List<String>): String? =
            uri.takeIf { it.authority == AUTHORITY }?.encodedPath?.let { ShareUris.decode(it, roots) }
    }
}
