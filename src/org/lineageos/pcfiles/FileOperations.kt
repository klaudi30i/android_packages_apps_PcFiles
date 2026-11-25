package org.lineageos.pcfiles

import android.content.ContentResolver
import android.net.Uri
import android.provider.OpenableColumns
import java.io.File
import java.io.IOException
import org.lineageos.pcfiles.core.ConflictNames
import org.lineageos.pcfiles.core.Deleter
import org.lineageos.pcfiles.core.FileTypes
import org.lineageos.pcfiles.core.Paths
import org.lineageos.pcfiles.core.TransferError
import org.lineageos.pcfiles.core.TransferFailure
import org.lineageos.pcfiles.core.TransferEngine
import org.lineageos.pcfiles.core.TransferKind
import org.lineageos.pcfiles.core.TransferProgress
import org.lineageos.pcfiles.core.TransferRequest
import org.lineageos.pcfiles.core.TrashItem
import org.lineageos.pcfiles.core.UndoStep
import org.lineageos.pcfiles.core.ZipArchives

/** The work of each operation, run by [FileJobs] on its thread. */
class FileOperations(private val services: FilesServices) {
    private val undoKinds: Map<TransferKind, (List<Pair<String, String>>) -> UndoStep> = mapOf(
        TransferKind.COPY to { done -> UndoStep.Created(done.map { it.second }) },
        TransferKind.MOVE to { done -> UndoStep.Moved(done) },
    )

    fun transfer(request: TransferRequest, copyWord: String): (JobContext) -> JobOutcome = { job ->
        val result = TransferEngine(job.resolver, job.progress, job.cancel, copyWord).run(request)
        JobOutcome(
            select = result.done.map { it.second },
            undo = result.done.takeIf { it.isNotEmpty() }?.let(undoKinds.getValue(request.kind)),
            errors = result.errors,
            isCancelled = result.isCancelled,
            changedFolders = parentsOf(request.sources) + request.targetDir,
        )
    }

    fun trash(paths: List<String>): (JobContext) -> JobOutcome = { job ->
        val cans = services.trashCans()
        val items = mutableListOf<TrashItem>()
        val errors = mutableListOf<TransferError>()
        paths.forEachIndexed { index, path ->
            if (job.cancel.isCancelled) return@forEachIndexed
            try {
                val can = cans.canFor(path) ?: throw IOException("No trash for $path")
                items += can.trash(path)
            } catch (error: IOException) {
                errors += TransferError(path, TransferFailure.IO, error.message)
            }
            job.progress.onProgress(TransferProgress(0, 0, index + 1, paths.size, Paths.name(path)))
        }
        JobOutcome(
            undo = items.takeIf { it.isNotEmpty() }?.let { UndoStep.Trashed(it) },
            errors = errors,
            changedFolders = parentsOf(paths),
        )
    }

    /** Permanent deletion; items of the trash also lose their record there. */
    fun delete(paths: List<String>): (JobContext) -> JobOutcome = { job ->
        val cans = services.trashCans()
        val (inTrash, elsewhere) = paths.partition { cans.isInTrash(it) }
        val errors = mutableListOf<TransferError>()
        inTrash.forEach { path ->
            val can = cans.canFor(path)
            val item = can?.find(path)
            runCatchingIo(path, errors) { item?.let { can.delete(it) } ?: Deleter.deleteTree(File(path)) }
        }
        val result = Deleter.delete(elsewhere, job.cancel) { done, total ->
            job.progress.onProgress(TransferProgress(0, 0, done, total, ""))
        }
        JobOutcome(errors = errors + result.errors, isCancelled = result.isCancelled, changedFolders = parentsOf(paths))
    }

    fun restore(paths: List<String>): (JobContext) -> JobOutcome = { _ ->
        val cans = services.trashCans()
        val restored = mutableListOf<String>()
        val errors = mutableListOf<TransferError>()
        paths.forEach { path ->
            val can = cans.canFor(path)
            val item = can?.find(path)
            runCatchingIo(path, errors) {
                item ?: throw IOException("Not in the trash: $path")
                restored += can.restore(item)
            }
        }
        JobOutcome(select = restored, errors = errors, changedFolders = parentsOf(restored) + parentsOf(paths))
    }

    fun emptyTrash(): (JobContext) -> JobOutcome = { _ ->
        val errors = mutableListOf<TransferError>()
        services.rootPaths().forEach { root ->
            runCatchingIo(root, errors) { services.trashCans().canAt(root).empty() }
        }
        JobOutcome(errors = errors)
    }

    fun compress(paths: List<String>, target: String): (JobContext) -> JobOutcome = { job ->
        val errors = mutableListOf<TransferError>()
        var isDone = false
        runCatchingIo(target, errors) {
            isDone = ZipArchives.compress(paths.map(::File), File(target), job.cancel) { done, total ->
                job.progress.onProgress(TransferProgress(done, total, 0, 0, Paths.name(target)))
            }
        }
        JobOutcome(
            select = listOf(target).filter { isDone },
            undo = UndoStep.Created(listOf(target)).takeIf { isDone },
            errors = errors,
            isCancelled = !isDone && errors.isEmpty(),
            changedFolders = parentsOf(listOf(target)),
        )
    }

    fun extract(archive: String): (JobContext) -> JobOutcome = { job ->
        val errors = mutableListOf<TransferError>()
        var made: File? = null
        val dir = File(archive).parentFile ?: File("/")
        runCatchingIo(archive, errors) {
            made = ZipArchives.extract(File(archive), dir, job.cancel) { done, total ->
                job.progress.onProgress(TransferProgress(done, total, 0, 0, Paths.name(archive)))
            }
        }
        val path = made?.path
        JobOutcome(
            select = listOfNotNull(path),
            undo = path?.let { UndoStep.Created(listOf(it)) },
            errors = errors,
            isCancelled = path == null && errors.isEmpty(),
            changedFolders = setOf(dir.path),
        )
    }

    /** Items dropped from other apps: their content is copied in, a taken name gets a number. */
    fun import(resolver: ContentResolver, uris: List<Uri>, targetDir: String): (JobContext) -> JobOutcome = { job ->
        val made = mutableListOf<String>()
        val errors = mutableListOf<TransferError>()
        uris.forEachIndexed { index, uri ->
            if (job.cancel.isCancelled) return@forEachIndexed
            runCatchingIo(uri.toString(), errors) {
                val name = displayName(resolver, uri)
                val dir = File(targetDir)
                val target = File(dir, ConflictNames.keepBoth(name, false) { File(dir, it).exists() })
                val input = resolver.openInputStream(uri) ?: throw IOException("Cannot read $uri")
                input.use { source -> target.outputStream().use { source.copyTo(it) } }
                made += target.path
            }
            job.progress.onProgress(TransferProgress(0, 0, index + 1, uris.size, ""))
        }
        JobOutcome(select = made, undo = made.takeIf { it.isNotEmpty() }?.let { UndoStep.Created(it) }, errors = errors,
            changedFolders = setOf(targetDir))
    }

    private fun displayName(resolver: ContentResolver, uri: Uri): String {
        val fromProvider = resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            cursor.takeIf { it.moveToFirst() }?.getString(0)
        }
        val name = fromProvider ?: uri.lastPathSegment ?: "file"
        val clean = name.substringAfterLast('/').ifBlank { "file" }
        val extension = FileTypes.extensionOf(clean)
        return clean.takeIf { extension.isNotEmpty() } ?: withExtensionFromType(resolver, uri, clean)
    }

    private fun withExtensionFromType(resolver: ContentResolver, uri: Uri, name: String): String {
        val extension = resolver.getType(uri)?.let { android.webkit.MimeTypeMap.getSingleton().getExtensionFromMimeType(it) }
        return extension?.let { "$name.$it" } ?: name
    }

    private fun parentsOf(paths: List<String>): Set<String> = paths.mapNotNull(Paths::parent).toSet()

    private inline fun runCatchingIo(path: String, errors: MutableList<TransferError>, action: () -> Unit) {
        try {
            action()
        } catch (error: IOException) {
            errors += TransferError(path, TransferFailure.IO, error.message)
        } catch (error: SecurityException) {
            errors += TransferError(path, TransferFailure.IO, error.message)
        }
    }
}
