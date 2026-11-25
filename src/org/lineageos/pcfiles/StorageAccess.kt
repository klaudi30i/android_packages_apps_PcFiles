package org.lineageos.pcfiles

import android.app.AppOpsManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Environment
import android.os.Process
import android.os.StatFs
import android.os.storage.StorageManager
import android.os.storage.StorageVolume
import android.provider.Settings
import android.util.Log
import org.lineageos.pcfiles.core.StorageRoot

private const val TAG = "PcFiles"

/** Free and total bytes of a volume. */
data class SpaceInfo(val free: Long, val total: Long)

/**
 * The user's volumes (the primary one is /storage/emulated/<user>, then SD cards, USB drives and other
 * partitions vold mounts) and the all files access the app needs to browse them with java.io.
 */
class StorageAccess(private val context: Context) {
    private val manager = context.getSystemService(StorageManager::class.java)
    private val mountedStates = setOf(Environment.MEDIA_MOUNTED, Environment.MEDIA_MOUNTED_READ_ONLY)

    fun readRoots(): List<StorageRoot> = manager.storageVolumes
        .filter { it.state in mountedStates }
        .mapNotNull(::toRoot)
        .sortedBy { !it.isPrimary }

    private fun toRoot(volume: StorageVolume): StorageRoot? {
        val dir = volume.directory ?: return null
        return StorageRoot(dir.path, volume.getDescription(context), volume.isPrimary, volume.isRemovable, volume.id, volume.uuid)
    }

    fun watch(onChange: () -> Unit) {
        manager.registerStorageVolumeCallback(context.mainExecutor, object : StorageManager.StorageVolumeCallback() {
            override fun onStateChanged(volume: StorageVolume) = onChange()
        })
    }

    /** Unmounts a removable volume so it can be unplugged. */
    fun eject(root: StorageRoot): Boolean {
        val id = root.id ?: return false
        return try {
            manager.unmount(id)
            true
        } catch (error: RuntimeException) {
            Log.w(TAG, "Cannot eject $id", error)
            false
        }
    }

    fun space(path: String): SpaceInfo? = try {
        val stat = StatFs(path)
        SpaceInfo(stat.availableBytes, stat.totalBytes)
    } catch (_: IllegalArgumentException) {
        null
    }

    val hasAllFilesAccess: Boolean get() = Environment.isExternalStorageManager()

    /** The app is platform signed: it may switch its own all files access on. */
    fun requestAllFilesAccess(): Boolean {
        if (hasAllFilesAccess) return true
        try {
            context.getSystemService(AppOpsManager::class.java).setMode(
                AppOpsManager.OPSTR_MANAGE_EXTERNAL_STORAGE, Process.myUid(), context.packageName, AppOpsManager.MODE_ALLOWED,
            )
        } catch (error: SecurityException) {
            Log.w(TAG, "Cannot grant all files access", error)
        }
        return hasAllFilesAccess
    }

    fun allFilesAccessSettings(): Intent =
        Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:${context.packageName}"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
}
