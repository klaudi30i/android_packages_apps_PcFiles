package org.lineageos.pcfiles

import android.app.Activity
import android.app.AppOpsManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Environment
import android.os.Process
import android.os.StatFs
import android.os.storage.StorageManager
import android.os.storage.StorageVolume
import android.provider.Settings
import android.system.ErrnoException
import android.system.Os
import android.system.OsConstants
import android.system.StructPollfd
import android.util.Log
import java.io.File
import java.io.FileDescriptor
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread
import org.lineageos.pcfiles.core.DiskMounts
import org.lineageos.pcfiles.core.StorageRoot
import org.lineageos.pcfiles.ui.formatSize

private const val TAG = "PcFiles"
private const val MOUNTINFO = "/proc/self/mountinfo"
private const val DISKS_PACKAGE = "org.lineageos.pcdisks"
private const val ACTION_DISKS_UNMOUNT = "org.lineageos.pcdisks.action.UNMOUNT"
private const val EXTRA_DISKS_PATH = "path"
private const val DISKS_EJECT_SECONDS = 20L
private const val MOUNTS_SETTLE_MS = 300L

/** Free and total bytes of a volume. */
data class SpaceInfo(val free: Long, val total: Long)

/**
 * The user's volumes (the primary one is /storage/emulated/<user>, then SD cards, USB drives and other
 * partitions vold mounts, then the partitions Disks mounts) and the all files access the app needs to browse
 * them with java.io.
 */
class StorageAccess(private val context: Context) {
    private val manager = context.getSystemService(StorageManager::class.java)
    private val mountedStates = setOf(Environment.MEDIA_MOUNTED, Environment.MEDIA_MOUNTED_READ_ONLY)

    fun readRoots(): List<StorageRoot> = (manager.storageVolumes.filter { it.state in mountedStates }.mapNotNull(::toRoot) + readDiskRoots())
        .sortedBy { !it.isPrimary }

    /** Partitions Disks mounted under /mnt/pcdisks, from this app's own mountinfo. */
    private fun readDiskRoots(): List<StorageRoot> {
        val text = runCatching { File(MOUNTINFO).readText() }.getOrDefault("")
        return DiskMounts.parse(text).map { path -> StorageRoot(path, diskLabel(path), false, true, isDiskMount = true) }
    }

    /** The folder is named after the label; an unlabeled partition is named by its size. */
    private fun diskLabel(path: String): String {
        val name = File(path).name
        if (!DiskMounts.isUnlabeled(name)) return name
        val size = space(path)?.total ?: return name
        return context.getString(R.string.volume_unnamed, formatSize(context, size, context.resources.configuration.locales[0]))
    }

    private fun toRoot(volume: StorageVolume): StorageRoot? {
        val dir = volume.directory ?: return null
        return StorageRoot(dir.path, volume.getDescription(context), volume.isPrimary, volume.isRemovable, volume.id, volume.uuid)
    }

    fun watch(onChange: () -> Unit) {
        manager.registerStorageVolumeCallback(context.mainExecutor, object : StorageManager.StorageVolumeCallback() {
            override fun onStateChanged(volume: StorageVolume) = onChange()
        })
        watchMounts { context.mainExecutor.execute(onChange) }
    }

    /** The kernel flags mountinfo (POLLPRI) when a mount comes or goes; reading it again clears the flag. */
    private fun watchMounts(onChange: () -> Unit) = thread(isDaemon = true, name = "pcfiles-mounts") {
        val fd = try {
            Os.open(MOUNTINFO, OsConstants.O_RDONLY, 0)
        } catch (error: ErrnoException) {
            Log.w(TAG, "Cannot watch the mounts", error)
            return@thread
        }
        val poll = StructPollfd().apply {
            this.fd = fd
            events = (OsConstants.POLLPRI or OsConstants.POLLERR).toShort()
        }
        drain(fd)
        while (true) {
            val isChanged = runCatching { Os.poll(arrayOf(poll), -1) > 0 }.getOrDefault(false)
            if (!isChanged) continue
            drain(fd)
            onChange()
            Thread.sleep(MOUNTS_SETTLE_MS) // one refresh for a burst of mounts
        }
    }

    private fun drain(fd: FileDescriptor) {
        val buffer = ByteArray(64 * 1024)
        runCatching {
            Os.lseek(fd, 0, OsConstants.SEEK_SET)
            while (Os.read(fd, buffer, 0, buffer.size) > 0) Unit
        }
    }

    /** Unmounts a removable volume so it can be unplugged. */
    fun eject(root: StorageRoot): Boolean {
        if (root.isDiskMount) return ejectDiskMount(root)
        val id = root.id ?: return false
        return try {
            manager.unmount(id)
            true
        } catch (error: RuntimeException) {
            Log.w(TAG, "Cannot eject $id", error)
            false
        }
    }

    /** Disks (org.lineageos.pcdisks) unmounts its own mounts; its receiver answers in the result code. */
    private fun ejectDiskMount(root: StorageRoot): Boolean {
        val answer = CountDownLatch(1)
        var isDone = false
        val intent = Intent(ACTION_DISKS_UNMOUNT).setPackage(DISKS_PACKAGE).putExtra(EXTRA_DISKS_PATH, root.path)
        val onResult = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                isDone = resultCode == Activity.RESULT_OK
                answer.countDown()
            }
        }
        context.sendOrderedBroadcast(intent, null, onResult, null, Activity.RESULT_CANCELED, null, null)
        return answer.await(DISKS_EJECT_SECONDS, TimeUnit.SECONDS) && isDone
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
