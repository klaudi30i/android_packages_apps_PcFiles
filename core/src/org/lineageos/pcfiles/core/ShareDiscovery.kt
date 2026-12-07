package org.lineageos.pcfiles.core

import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.IOException
import java.net.InetSocketAddress
import java.net.Socket

/** A server found on the network. [kinds] are the protocols it answered for. */
data class FoundServer(val address: String, val name: String, val kinds: Set<ShareProtocol>)

object FoundServers {
    /** Same address, one entry: the names and protocols of every find merge, the longest name wins. */
    fun merge(found: List<FoundServer>): List<FoundServer> = found.groupBy { it.address }.map { (address, group) ->
        FoundServer(address, group.map { it.name }.maxByOrNull { it.length } ?: address, group.flatMap { it.kinds }.toSet())
    }.sortedWith(compareBy({ it.name.lowercase() }, { it.address }))
}

/** The NetBIOS node status request (UDP 137) that gives a Windows or Samba machine's name. */
object NetbiosNames {
    private const val QUESTION_NAME = "CKAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA"
    private const val HEADER_BYTES = 12
    private const val NAME_BYTES = 18
    private const val GROUP_FLAG = 0x80
    private const val SERVER_SUFFIX = 0x20

    fun buildRequest(transactionId: Int): ByteArray = ByteArrayOutputStream().also { out ->
        DataOutputStream(out).apply {
            writeShort(transactionId)
            writeShort(0) // flags: a query
            writeShort(1) // one question
            repeat(3) { writeShort(0) }
            writeByte(QUESTION_NAME.length)
            writeBytes(QUESTION_NAME)
            writeByte(0)
            writeShort(0x21) // NBSTAT
            writeShort(1) // IN
        }
    }.toByteArray()

    /** The machine's name (the server entry, suffix 0x20, or else the first unique one); null for a reply that is not a node status. */
    fun parseName(response: ByteArray): String? {
        val first = skipToNames(response)
        if (first < 0) return null
        val count = response[first - 1].toInt() and 0xFF
        val names = (0 until count).mapNotNull { index ->
            val at = first + index * NAME_BYTES
            if (at + NAME_BYTES > response.size) return@mapNotNull null
            val text = String(response, at, 15, Charsets.US_ASCII).trim()
            Triple(text, response[at + 15].toInt() and 0xFF, response[at + 16].toInt() and GROUP_FLAG != 0)
        }
        val unique = names.filterNot { it.third }
        return (unique.firstOrNull { it.second == SERVER_SUFFIX } ?: unique.firstOrNull())?.first?.takeIf { it.isNotBlank() }
    }

    /** Past the header, the echoed questions and the answer's name, type, class, ttl and length: the first name entry, or -1. */
    private fun skipToNames(response: ByteArray): Int {
        if (response.size < HEADER_BYTES) return -1
        val questions = ((response[4].toInt() and 0xFF) shl 8) or (response[5].toInt() and 0xFF)
        val answers = ((response[6].toInt() and 0xFF) shl 8) or (response[7].toInt() and 0xFF)
        if (answers < 1) return -1
        var at = HEADER_BYTES
        repeat(questions) { at = skipName(response, at) + 4 }
        at = skipName(response, at) + ANSWER_FIELDS_BYTES + 1
        return at.takeIf { it <= response.size } ?: -1
    }

    /** A name is labels ending in a zero byte, or a two byte pointer. */
    private fun skipName(response: ByteArray, from: Int): Int {
        var at = from
        while (at < response.size) {
            val length = response[at].toInt() and 0xFF
            if (length and POINTER_FLAG == POINTER_FLAG) return at + 2
            at += length + 1
            if (length == 0) return at
        }
        return response.size
    }

    private const val ANSWER_FIELDS_BYTES = 10
    private const val POINTER_FLAG = 0xC0
}

/** NFS exports of a server, asked of its mount daemon like showmount does (RPC over TCP, RFC 1813 and 5531). */
object NfsExports {
    private const val PORTMAPPER_PORT = 111
    private const val PORTMAPPER = 100000
    private const val MOUNTD = 100005
    private const val PROC_GETPORT = 3
    private const val PROC_EXPORT = 5
    private const val TCP = 6
    private const val TIMEOUT_MS = 3000

    /** The exported folders ("/srv/files"), or an empty list when the server does not answer. */
    fun list(host: String): List<String> = try {
        val port = findPort(host)
        if (port <= 0) emptyList() else parseExports(call(host, port, MOUNTD, 3, PROC_EXPORT, ByteArray(0)))
    } catch (_: IOException) {
        emptyList()
    }

    private fun findPort(host: String): Int {
        val args = ByteArrayOutputStream().also { out ->
            DataOutputStream(out).apply {
                writeInt(MOUNTD)
                writeInt(3)
                writeInt(TCP)
                writeInt(0)
            }
        }.toByteArray()
        return DataInputStream(call(host, PORTMAPPER_PORT, PORTMAPPER, 2, PROC_GETPORT, args).inputStream()).readInt()
    }

    /** One call with AUTH_NONE; the bytes after the reply header (the procedure's result). */
    private fun call(host: String, port: Int, program: Int, version: Int, procedure: Int, args: ByteArray): ByteArray =
        Socket().use { socket ->
            socket.soTimeout = TIMEOUT_MS
            socket.connect(InetSocketAddress(host, port), TIMEOUT_MS)
            val message = ByteArrayOutputStream().also { out ->
                DataOutputStream(out).apply {
                    writeInt(XID)
                    writeInt(0) // call
                    writeInt(2) // RPC version
                    writeInt(program)
                    writeInt(version)
                    writeInt(procedure)
                    repeat(4) { writeInt(0) } // AUTH_NONE credentials and verifier
                    write(args)
                }
            }.toByteArray()
            DataOutputStream(socket.getOutputStream()).apply {
                writeInt(LAST_FRAGMENT or message.size)
                write(message)
                flush()
            }
            readReply(DataInputStream(socket.getInputStream()))
        }

    private fun readReply(input: DataInputStream): ByteArray {
        val out = ByteArrayOutputStream()
        do {
            val header = input.readInt()
            val piece = ByteArray(header and LAST_FRAGMENT.inv())
            input.readFully(piece)
            out.write(piece)
        } while (header and LAST_FRAGMENT == 0)
        val reply = DataInputStream(out.toByteArray().inputStream())
        reply.readInt() // xid
        if (reply.readInt() != 1 || reply.readInt() != 0) throw IOException("The server refused the call")
        reply.readInt() // verifier flavor
        reply.skipBytes((reply.readInt() + 3) / 4 * 4)
        if (reply.readInt() != 0) throw IOException("The server cannot answer")
        return reply.readBytes()
    }

    /** The export list: each entry "follows" flag, the folder, then its groups the same way. */
    fun parseExports(bytes: ByteArray): List<String> {
        val input = DataInputStream(bytes.inputStream())
        val folders = mutableListOf<String>()
        try {
            while (input.readInt() == 1) {
                folders += readString(input)
                while (input.readInt() == 1) readString(input)
            }
        } catch (_: IOException) {
            // a short reply ends the list
        }
        return folders
    }

    private fun readString(input: DataInputStream): String {
        val bytes = ByteArray(input.readInt())
        input.readFully(bytes)
        input.skipBytes((4 - bytes.size % 4) % 4)
        return String(bytes, Charsets.UTF_8)
    }

    private const val XID = 0x70636673
    private const val LAST_FRAGMENT = 0x80000000.toInt()
}
