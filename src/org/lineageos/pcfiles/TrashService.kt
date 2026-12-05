package org.lineageos.pcfiles

import android.app.Service
import android.content.Intent
import android.net.Uri
import android.os.IBinder
import android.widget.Toast
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Moves the items of the intent's ClipData to the Trash, as Move to Trash does: the desktop's Trash icon
 * starts it with what was dropped on it. Only the platform's apps may (the TRASH_ITEMS permission). It stays up
 * until the operation is done, so the process is not stopped half way.
 */
class TrashService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        scope.launch {
            runCatching { trash(readUris(intent)) }
            stopSelf(startId)
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private fun readUris(intent: Intent?): List<Uri> {
        val clip = intent?.clipData ?: return emptyList()
        return (0 until clip.itemCount).mapNotNull { clip.getItemAt(it).uri }
    }

    private suspend fun trash(uris: List<Uri>) {
        val paths = withContext(Dispatchers.IO) { uris.mapNotNull(services::pathOfUri).distinct() }
        if (paths.isEmpty()) return
        // A window id of its own tells this job's end apart from the others; no real window has a negative one.
        val window = -WINDOWS.incrementAndGet()
        val outcome = CompletableDeferred<JobOutcome>()
        val watching = scope.launch(start = CoroutineStart.UNDISPATCHED) {
            outcome.complete(services.jobs.finished.first { it.window == window }.outcome)
        }
        services.jobs.start(JobKind.TRASH, paths.size, null, window, FileOperations(services).trash(paths))
        val errors = outcome.await().errors
        watching.cancel()
        if (errors.isEmpty()) return
        val text = resources.getQuantityString(R.plurals.dialog_trash_failed, errors.size, errors.size)
        Toast.makeText(this, text, Toast.LENGTH_LONG).show()
    }

    private companion object {
        val WINDOWS = AtomicInteger()
    }
}
