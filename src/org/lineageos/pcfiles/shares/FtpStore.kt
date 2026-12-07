package org.lineageos.pcfiles.shares

import java.io.File
import java.io.FileInputStream
import java.io.FileNotFoundException
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import javax.net.ssl.SSLException
import org.apache.commons.net.ftp.FTP
import org.apache.commons.net.ftp.FTPClient
import org.apache.commons.net.ftp.FTPFile
import org.apache.commons.net.ftp.FTPReply
import org.apache.commons.net.ftp.FTPSClient
import org.lineageos.pcfiles.core.RemoteItem
import org.lineageos.pcfiles.core.ShareConnection
import org.lineageos.pcfiles.core.ShareException
import org.lineageos.pcfiles.core.ShareFailure
import org.lineageos.pcfiles.core.ShareProtocol
import org.lineageos.pcfiles.core.ShareStore

/**
 * FTP and FTPS (explicit TLS, or implicit on port 990) with Apache Commons Net. Passive mode, binary transfers,
 * one control connection that is opened again when the server hung up while idle.
 */
class FtpStore private constructor(private val connection: ShareConnection, private val password: String) : ShareStore {
    private val lock = Any()
    private var client: FTPClient = connect()
    private val base = connection.path.trim().trimEnd('/').let { if (it.isEmpty() || it.startsWith("/")) it else "/$it" }

    override fun stat(path: String): RemoteItem? = synchronized(lock) {
        val ftp = ready()
        if (path == "/") return@synchronized RemoteItem("/", true, 0, 0)
        val parent = path.substringBeforeLast('/').ifEmpty { "/" }
        ftp.listFiles(remote(parent)).filterNotNull().firstOrNull { it.name == path.substringAfterLast('/') }?.let(::toItem)
    }

    override fun list(path: String): List<RemoteItem> = synchronized(lock) {
        val ftp = ready()
        val files = ftp.listFiles(remote(path))
        if (files.isEmpty() && !FTPReply.isPositiveCompletion(ftp.replyCode)) throw FileNotFoundException(path)
        files.filterNotNull().filterNot { it.name == "." || it.name == ".." }.map(::toItem)
    }

    override fun makeDirectory(path: String) = run(path) { it.makeDirectory(remote(path)) }

    override fun delete(path: String, isDirectory: Boolean) =
        run(path) { if (isDirectory) it.removeDirectory(remote(path)) else it.deleteFile(remote(path)) }

    override fun rename(from: String, to: String) = run(from) { it.rename(remote(from), remote(to)) }

    override fun read(path: String, offset: Long, length: Int): ByteArray = synchronized(lock) {
        val ftp = ready()
        ftp.restartOffset = offset
        val stream = ftp.retrieveFileStream(remote(path)) ?: throw FileNotFoundException(path)
        val buffer = ByteArray(length)
        var done = 0
        try {
            while (done < length) {
                val count = stream.read(buffer, done, length - done)
                if (count < 0) break
                done += count
            }
        } finally {
            stream.close()
            runCatching { ftp.completePendingCommand() }
        }
        buffer.copyOf(done)
    }

    override fun write(path: String, source: File) = run(path) { ftp ->
        FileInputStream(source).use { ftp.storeFile(remote(path), it) }
    }

    override fun close() {
        runCatching { client.logout() }
        runCatching { client.disconnect() }
    }

    /** Runs a command that answers true or false; false is a failure of the server. */
    private fun run(path: String, command: (FTPClient) -> Boolean) = synchronized(lock) {
        val ftp = ready()
        if (!command(ftp)) throw if (ftp.replyCode == FTPReply.FILE_UNAVAILABLE) FileNotFoundException(path) else IOException(ftp.replyString)
    }

    private fun remote(path: String): String = (base + path).ifEmpty { "/" }

    private fun toItem(file: FTPFile) = RemoteItem(file.name, file.isDirectory, file.size.coerceAtLeast(0), file.timestamp?.timeInMillis ?: 0)

    /** The control connection, opened again when the server dropped it. */
    private fun ready(): FTPClient {
        val alive = client.isConnected && runCatching { client.sendNoOp() }.getOrDefault(false)
        if (!alive) {
            runCatching { client.disconnect() }
            client = connect()
        }
        return client
    }

    private fun connect(): FTPClient {
        val isSecure = connection.protocol == ShareProtocol.FTPS
        val ftp = if (isSecure) FTPSClient(connection.effectivePort == IMPLICIT_PORT) else FTPClient()
        ftp.connectTimeout = TIMEOUT_MS
        ftp.defaultTimeout = TIMEOUT_MS
        ftp.controlEncoding = "UTF-8"
        try {
            ftp.connect(connection.host, connection.effectivePort)
            ftp.soTimeout = TIMEOUT_MS
            val user = connection.user.takeUnless { connection.isGuest || it.isEmpty() } ?: "anonymous"
            val secret = password.takeUnless { connection.isGuest } ?: "pcfiles@"
            if (!ftp.login(user, secret)) throw ShareException(ShareFailure.DENIED)
            if (ftp is FTPSClient) {
                ftp.execPBSZ(0)
                ftp.execPROT("P")
            }
            ftp.enterLocalPassiveMode()
            ftp.setFileType(FTP.BINARY_FILE_TYPE)
            return ftp
        } catch (error: ShareException) {
            runCatching { ftp.disconnect() }
            throw error
        } catch (error: IOException) {
            runCatching { ftp.disconnect() }
            throw ShareException(failureOf(error), cause = error)
        }
    }

    private fun failureOf(error: IOException): ShareFailure = when (error) {
        is UnknownHostException, is ConnectException, is SocketTimeoutException -> ShareFailure.UNREACHABLE
        is SSLException -> ShareFailure.DENIED
        else -> ShareFailure.FAILED
    }

    companion object {
        private const val TIMEOUT_MS = 20_000
        private const val IMPLICIT_PORT = 990

        fun open(connection: ShareConnection, password: String): FtpStore = FtpStore(connection, password)
    }
}
