package org.lineageos.pcfiles

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import org.lineageos.pcfiles.core.FileEntry

/** An app that opens a file type. */
data class AppChoice(val label: String, val icon: Drawable, val component: ComponentName)

/** Opening, "Open with" and sharing, through content URIs of [FileShareProvider]. */
class FileLauncher(private val context: Context) {
    private val packages = context.packageManager

    fun viewIntent(entry: FileEntry): Intent =
        Intent(Intent.ACTION_VIEW)
            .setDataAndType(FileShareProvider.uriFor(entry.path), entry.mime)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)

    /** The apps that open [entry], the default one first. */
    fun apps(entry: FileEntry): List<AppChoice> {
        val default = defaultApp(entry)?.component
        return packages.queryIntentActivities(viewIntent(entry), PackageManager.MATCH_DEFAULT_ONLY)
            .filter { it.activityInfo.packageName != context.packageName }
            .map { info ->
                AppChoice(
                    info.loadLabel(packages).toString(),
                    info.loadIcon(packages),
                    ComponentName(info.activityInfo.packageName, info.activityInfo.name),
                )
            }
            .distinctBy { it.component }
            .sortedWith(compareBy<AppChoice> { it.component != default }.thenBy { it.label.lowercase() })
    }

    /** The app chosen as default for the type, or null when Android would ask. */
    fun defaultApp(entry: FileEntry): AppChoice? {
        val info = packages.resolveActivity(viewIntent(entry), PackageManager.MATCH_DEFAULT_ONLY) ?: return null
        val activity = info.activityInfo
        if (activity.packageName == ANDROID_PACKAGE || activity.packageName == context.packageName) return null
        return AppChoice(info.loadLabel(packages).toString(), info.loadIcon(packages), ComponentName(activity.packageName, activity.name))
    }

    /** False when no app opens it. */
    fun open(activity: Activity, entry: FileEntry, component: ComponentName? = null): Boolean = try {
        activity.startActivity(viewIntent(entry).apply { component?.let(::setComponent) })
        true
    } catch (_: ActivityNotFoundException) {
        false
    } catch (_: SecurityException) {
        false
    }

    fun share(activity: Activity, entries: List<FileEntry>, title: String) {
        val uris = entries.map { FileShareProvider.uriFor(it.path) }
        val type = entries.map { it.mime }.distinct().singleOrNull() ?: "*/*"
        val clip = ClipData.newRawUri(null, uris.first()).apply { uris.drop(1).forEach { addItem(ClipData.Item(it)) } }
        val send = if (uris.size == 1) {
            Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_STREAM, uris.first())
        } else {
            Intent(Intent.ACTION_SEND_MULTIPLE).putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(uris))
        }
        send.setType(type).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        send.clipData = clip
        activity.startActivity(Intent.createChooser(send, title))
    }

    private companion object {
        const val ANDROID_PACKAGE = "android"
    }
}
