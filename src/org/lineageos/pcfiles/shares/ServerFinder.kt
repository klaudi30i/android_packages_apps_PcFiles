package org.lineageos.pcfiles.shares

import android.content.Context
import android.net.ConnectivityManager
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import org.lineageos.pcfiles.core.FoundServer
import org.lineageos.pcfiles.core.FoundServers
import org.lineageos.pcfiles.core.NetbiosNames
import org.lineageos.pcfiles.core.ShareProtocol

/**
 * Looks for servers on the local network: the names machines announce with mDNS (SMB, SFTP, FTP, NFS, WebDAV),
 * and a scan of the local subnet for the ports of SMB, NFS, SFTP and FTP, which finds the machines that announce
 * nothing. Windows machines found that way give their name through NetBIOS. [onUpdate] gets the merged list as it grows.
 */
class ServerFinder(private val context: Context, private val onUpdate: (List<FoundServer>) -> Unit) {
    private val found = mutableListOf<FoundServer>()
    private val isStopped = AtomicBoolean(false)
    private val pool = Executors.newFixedThreadPool(SCAN_THREADS)
    private val nsd = context.getSystemService(NsdManager::class.java)
    private val listeners = mutableListOf<NsdManager.DiscoveryListener>()

    fun start() {
        listeners += SERVICE_TYPES.map { (type, protocol) -> discover(type, protocol) }
        pool.execute(::scan)
        pool.execute { runCatching { TimeUnit.SECONDS.sleep(DURATION_SECONDS) }.also { stop() } }
    }

    fun stop() {
        if (!isStopped.compareAndSet(false, true)) return
        listeners.forEach { runCatching { nsd.stopServiceDiscovery(it) } }
        pool.shutdownNow()
    }

    private fun add(server: FoundServer) {
        if (isStopped.get()) return
        val merged = synchronized(found) {
            found += server
            FoundServers.merge(found)
        }
        onUpdate(merged)
    }

    // mDNS.

    private fun discover(type: String, protocol: ShareProtocol): NsdManager.DiscoveryListener {
        val listener = object : NsdManager.DiscoveryListener {
            override fun onServiceFound(info: NsdServiceInfo) = resolve(info, protocol)

            override fun onServiceLost(info: NsdServiceInfo) = Unit

            override fun onDiscoveryStarted(serviceType: String) = Unit

            override fun onDiscoveryStopped(serviceType: String) = Unit

            override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) = Unit

            override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) = Unit
        }
        runCatching { nsd.discoverServices(type, NsdManager.PROTOCOL_DNS_SD, listener) }
        return listener
    }

    /** One resolve at a time: NsdManager refuses a second while the first runs. */
    private fun resolve(info: NsdServiceInfo, protocol: ShareProtocol) = runCatching { pool.execute {
        synchronized(resolveLock) {
            val done = java.util.concurrent.CountDownLatch(1)
            val listener = object : NsdManager.ResolveListener {
                override fun onResolveFailed(serviceInfo: NsdServiceInfo, errorCode: Int) = done.countDown()

                override fun onServiceResolved(serviceInfo: NsdServiceInfo) {
                    val address = serviceInfo.host?.hostAddress?.substringBefore('%')
                    if (address != null) add(FoundServer(address, serviceInfo.serviceName, setOf(protocol)))
                    done.countDown()
                }
            }
            runCatching { nsd.resolveService(info, listener) }.onSuccess { done.await(RESOLVE_SECONDS, TimeUnit.SECONDS) }
        }
    } }.let { Unit }

    // The subnet.

    private fun scan() {
        val hosts = subnetHosts()
        val tasks = hosts.flatMap { host -> PORTS.map { (port, protocol) -> host to (port to protocol) } }
        tasks.forEach { (host, entry) ->
            runCatching {
                pool.execute { if (!isStopped.get() && isOpen(host, entry.first)) onOpenPort(host, entry.second) }
            }
        }
    }

    private fun onOpenPort(host: String, protocol: ShareProtocol) {
        val name = if (protocol == ShareProtocol.SMB) readNetbiosName(host) else null
        add(FoundServer(host, name ?: host, setOf(protocol)))
    }

    private fun isOpen(host: String, port: Int): Boolean = runCatching {
        Socket().use { it.connect(InetSocketAddress(host, port), PROBE_TIMEOUT_MS) }
    }.isSuccess

    private fun readNetbiosName(host: String): String? = runCatching {
        DatagramSocket().use { socket ->
            socket.soTimeout = NETBIOS_TIMEOUT_MS
            val request = NetbiosNames.buildRequest(NETBIOS_ID)
            socket.send(DatagramPacket(request, request.size, InetAddress.getByName(host), NETBIOS_PORT))
            val buffer = ByteArray(NETBIOS_BUFFER)
            val reply = DatagramPacket(buffer, buffer.size)
            socket.receive(reply)
            NetbiosNames.parseName(buffer.copyOf(reply.length))
        }
    }.getOrNull()

    /** The addresses of this machine's subnet, up to a /24, without its own. */
    private fun subnetHosts(): List<String> {
        val link = context.getSystemService(ConnectivityManager::class.java).let { it.getLinkProperties(it.activeNetwork) } ?: return emptyList()
        return link.linkAddresses.filter { it.address is Inet4Address }.flatMap { address ->
            val own = address.address.address.fold(0L) { acc, byte -> acc shl 8 or (byte.toLong() and 0xFF) }
            val bits = address.prefixLength.coerceIn(MIN_PREFIX, MAX_PREFIX)
            val mask = (0xFFFFFFFFL shl (32 - bits)) and 0xFFFFFFFFL
            val first = (own and mask) + 1
            val last = (own and mask) + (mask.inv() and 0xFFFFFFFFL) - 1
            (first..last).filter { it != own }.map(::toAddress)
        }
    }

    private fun toAddress(value: Long): String = (3 downTo 0).joinToString(".") { ((value shr (it * 8)) and 0xFF).toString() }

    private companion object {
        val resolveLock = Any()
        val SERVICE_TYPES: List<Pair<String, ShareProtocol>> = listOf(
            "_smb._tcp" to ShareProtocol.SMB,
            "_sftp-ssh._tcp" to ShareProtocol.SFTP,
            "_ftp._tcp" to ShareProtocol.FTP,
            "_nfs._tcp" to ShareProtocol.NFS,
            "_webdav._tcp" to ShareProtocol.WEBDAV,
            "_webdavs._tcp" to ShareProtocol.WEBDAVS,
        )
        val PORTS: List<Pair<Int, ShareProtocol>> = listOf(
            445 to ShareProtocol.SMB,
            2049 to ShareProtocol.NFS,
            22 to ShareProtocol.SFTP,
            21 to ShareProtocol.FTP,
        )
        const val SCAN_THREADS = 64
        const val DURATION_SECONDS = 15L
        const val RESOLVE_SECONDS = 3L
        const val PROBE_TIMEOUT_MS = 400
        const val NETBIOS_TIMEOUT_MS = 800
        const val NETBIOS_PORT = 137
        const val NETBIOS_ID = 0x5043
        const val NETBIOS_BUFFER = 1024
        const val MIN_PREFIX = 24
        const val MAX_PREFIX = 30
    }
}
