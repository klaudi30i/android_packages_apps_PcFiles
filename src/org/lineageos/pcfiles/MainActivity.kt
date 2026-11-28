package org.lineageos.pcfiles

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.lifecycle.ViewModelProvider
import java.io.File
import org.lineageos.pcfiles.core.ExternalStorageDocs
import org.lineageos.pcfiles.core.Location
import org.lineageos.pcfiles.core.Paths
import org.lineageos.pcfiles.core.StorageRoots
import org.lineageos.pcfiles.ui.FilesScreen
import org.lineageos.pcfiles.ui.FilesTheme

/**
 * The main window (one task; folders other apps send arrive as new tabs). Ctrl+N opens more windows
 * as [NewWindowActivity], which keep no session.
 */
open class MainActivity : ComponentActivity() {
    protected open val isMainWindow = true
    private lateinit var viewModel: FilesViewModel

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        viewModel = ViewModelProvider(this)[FilesViewModel::class.java]
        viewModel.isMainWindow = isMainWindow
        val locations = if (savedInstanceState == null) route(intent) else emptyList()
        viewModel.start(locations, restoreSession = isMainWindow)
        if (savedInstanceState == null) revealAsked(intent)
        setContent {
            FilesTheme {
                FilesScreen(viewModel)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        route(intent).forEach { viewModel.openTab(it) }
        revealAsked(intent)
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) viewModel.syncClipboard()
    }

    /** The item an intent asks to show selected: EXTRA_SELECT in EXTRA_PATH, or a file a URI names. */
    private fun revealAsked(intent: Intent) {
        val path = intent.getStringExtra(EXTRA_PATH)?.let { folder ->
            intent.getStringExtra(EXTRA_SELECT)?.let { name -> Paths.child(folder, name) }
        } ?: intent.data?.let(::pathOfContent)?.takeUnless { File(it).isDirectory }
        path?.let(viewModel::revealWhenShown)
    }

    private fun pathOfContent(uri: Uri): String? =
        ContentPaths.read(contentResolver, uri, services.rootPaths())

    override fun onResume() {
        super.onResume()
        viewModel.checkAccess()
    }

    /** The folders an intent asks for; folders of other document providers go on to DocumentsUI. */
    private fun route(intent: Intent): List<Location> {
        intent.getStringExtra(EXTRA_PATH)?.let { return listOf(Location.Folder(it)) }
        val routes: Map<String, (Intent) -> List<Location>> = mapOf(
            Intent.ACTION_VIEW to ::routeView,
            ACTION_VIEW_DOWNLOADS to { _ -> listOfNotNull(homeFolder("Download")) },
        )
        return routes[intent.action]?.invoke(intent).orEmpty()
    }

    private fun routeView(intent: Intent): List<Location> {
        val uri = intent.data ?: return emptyList()
        val roots = services.roots.value
        val primary = StorageRoots.primary(roots)?.path ?: return emptyList()
        val volumes = roots.mapNotNull { root -> root.uuid?.let { it to root.path } }.toMap()
        val path = ExternalStorageDocs.pathForFileUri(uri.toString())
            ?: ExternalStorageDocs.pathForUri(uri.authority, uri.pathSegments, primary, volumes)
            ?: pathOfContent(uri)
        if (path != null) return listOf(Location.Folder(folderOf(path)))
        forwardToDocumentsUi(intent)
        return emptyList()
    }

    private fun folderOf(path: String): String = path.takeIf { File(it).isDirectory } ?: File(path).parent ?: path

    private fun homeFolder(name: String): Location? =
        StorageRoots.primary(services.roots.value)?.let { Location.Folder("${it.path}/$name") }

    private fun forwardToDocumentsUi(intent: Intent) {
        try {
            startActivity(Intent(intent).setPackage(DOCUMENTS_UI).setComponent(null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (_: ActivityNotFoundException) {
            return
        }
        if (viewModel.tabs.tabs.isEmpty()) finish()
    }

    companion object {
        const val EXTRA_PATH = "org.lineageos.pcfiles.extra.PATH"
        /** With [EXTRA_PATH]: the name of the item to select there (the desktop's "Show in Files"). */
        const val EXTRA_SELECT = "org.lineageos.pcfiles.extra.SELECT"
        private const val ACTION_VIEW_DOWNLOADS = "android.intent.action.VIEW_DOWNLOADS"
        private const val DOCUMENTS_UI = "com.android.documentsui"

        fun openWindow(activity: Activity, path: String?) {
            val intent = Intent(activity, NewWindowActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_DOCUMENT or Intent.FLAG_ACTIVITY_MULTIPLE_TASK or Intent.FLAG_ACTIVITY_NEW_TASK)
            path?.let { intent.putExtra(EXTRA_PATH, it) }
            activity.startActivity(intent)
        }
    }
}

/** Another window: same app, its own tabs, no saved session. */
class NewWindowActivity : MainActivity() {
    override val isMainWindow = false
}
