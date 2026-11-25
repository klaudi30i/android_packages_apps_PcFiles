package org.lineageos.pcfiles

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.graphics.pdf.PdfRenderer
import android.media.ThumbnailUtils
import android.os.ParcelFileDescriptor
import android.util.LruCache
import android.util.Size
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.lineageos.pcfiles.core.FileEntry
import org.lineageos.pcfiles.core.FileKind

/** Previews for the grid: images, videos, album art, the first PDF page and app icons, kept in memory. */
class Thumbnails(private val context: Context) {
    private val cache = object : LruCache<String, Bitmap>(CACHE_BYTES) {
        override fun sizeOf(key: String, value: Bitmap) = value.allocationByteCount
    }
    private val gate = Semaphore(PARALLEL)

    private val makers: Map<FileKind, (File, Size) -> Bitmap?> = mapOf(
        FileKind.IMAGE to { file, size -> ThumbnailUtils.createImageThumbnail(file, size, null) },
        FileKind.VIDEO to { file, size -> ThumbnailUtils.createVideoThumbnail(file, size, null) },
        FileKind.AUDIO to { file, size -> ThumbnailUtils.createAudioThumbnail(file, size, null) },
        FileKind.PDF to ::renderPdf,
        FileKind.APK to ::loadApkIcon,
    )

    fun cached(entry: FileEntry, sizePx: Int): Bitmap? = cache.get(keyOf(entry, sizePx))

    /** Null when the kind has no preview or it cannot be read. */
    suspend fun load(entry: FileEntry, sizePx: Int): Bitmap? {
        val maker = makers[entry.kind] ?: return null
        val key = keyOf(entry, sizePx)
        cache.get(key)?.let { return it }
        return withContext(Dispatchers.IO) {
            gate.withPermit {
                val bitmap = runCatching { maker(File(entry.path), Size(sizePx, sizePx)) }.getOrNull()
                bitmap?.also { cache.put(key, it) }
            }
        }
    }

    private fun keyOf(entry: FileEntry, sizePx: Int) = "${entry.path}|${entry.modified}|${entry.size}|${bucketOf(sizePx)}"

    /** Sizes are rounded up to a few steps so zooming reuses previews. */
    private fun bucketOf(sizePx: Int) = BUCKETS.firstOrNull { it >= sizePx } ?: BUCKETS.last()

    private fun renderPdf(file: File, size: Size): Bitmap? {
        ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { descriptor ->
            PdfRenderer(descriptor).use { renderer ->
                if (renderer.pageCount == 0) return null
                renderer.openPage(0).use { page ->
                    val scale = minOf(size.width.toFloat() / page.width, size.height.toFloat() / page.height)
                    val bitmap = Bitmap.createBitmap(
                        (page.width * scale).toInt().coerceAtLeast(1),
                        (page.height * scale).toInt().coerceAtLeast(1),
                        Bitmap.Config.ARGB_8888,
                    )
                    bitmap.eraseColor(Color.WHITE)
                    page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    return bitmap
                }
            }
        }
    }

    private fun loadApkIcon(file: File, size: Size): Bitmap? {
        val info = context.packageManager.getPackageArchiveInfo(file.path, 0)?.applicationInfo ?: return null
        info.sourceDir = file.path
        info.publicSourceDir = file.path
        return drawableToBitmap(info.loadIcon(context.packageManager), size.width)
    }

    private companion object {
        const val CACHE_BYTES = 48 * 1024 * 1024
        const val PARALLEL = 3
        val BUCKETS = listOf(64, 128, 256, 512)
    }
}

fun drawableToBitmap(drawable: Drawable, sizePx: Int): Bitmap {
    if (drawable is BitmapDrawable && drawable.bitmap != null) return drawable.bitmap
    val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
    drawable.setBounds(0, 0, sizePx, sizePx)
    drawable.draw(Canvas(bitmap))
    return bitmap
}
