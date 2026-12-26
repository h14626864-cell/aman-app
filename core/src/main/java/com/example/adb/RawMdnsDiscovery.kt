package com.example.adb

import android.content.Context
import android.net.wifi.WifiManager
import android.util.Log
import java.net.DatagramPacket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.SocketTimeoutException

/**
 * A plain mDNS query, sent by hand.
 *
 * Android's NsdManager does not reliably report a service that the same device is advertising, and
 * wireless debugging advertises its pairing port from the phone itself. So the pairing browse runs
 * twice: once through NsdManager (libadb's AdbMdns) and once through this, which sends a normal
 * multicast DNS query to 224.0.0.251:5353 and reads the SRV record out of the answer. Whichever
 * resolves first wins.
 *
 * Everything runs on a background thread and stops after [timeoutMs]; nothing is guessed.
 */
class RawMdnsDiscovery(
    private val context: Context,
    private val serviceType: String,
    private val timeoutMs: Long = 25_000L,
    private val onFound: (String, Int) -> Unit
) {
    @Volatile private var running = false
    private var socket: java.net.MulticastSocket? = null
    private var multicastLock: WifiManager.MulticastLock? = null
    private var thread: Thread? = null

    fun start() {
        if (running) return
        running = true
        thread = Thread({ run() }, "aman-mdns").apply {
            isDaemon = true
            start()
        }
    }

    fun stop() {
        running = false
        try { socket?.close() } catch (_: Throwable) {}
        socket = null
        try { multicastLock?.release() } catch (_: Throwable) {}
        multicastLock = null
    }

    private fun run() {
        var sock: java.net.MulticastSocket? = null
        try {
            val wifi = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
            multicastLock = wifi?.createMulticastLock("aman-pairing-mdns")?.apply {
                setReferenceCounted(false)
                acquire()
            }

            // 5353 is the mDNS port; reuse lets us share it with the system responder.
            sock = java.net.MulticastSocket(null as java.net.SocketAddress?).apply {
                reuseAddress = true
                bind(InetSocketAddress(5353))
                soTimeout = 1200
            }
            socket = sock

            val group = InetAddress.getByName("224.0.0.251")
            joinGroupEverywhere(sock, group)

            val query = buildPtrQuery("_$serviceType._tcp.local")
            val startedAt = System.currentTimeMillis()
            var lastSent = 0L
            val buffer = ByteArray(4096)

            while (running && System.currentTimeMillis() - startedAt < timeoutMs) {
                if (System.currentTimeMillis() - lastSent > 1500) {
                    try {
                        sock.send(DatagramPacket(query, query.size, group, 5353))
                    } catch (t: Throwable) {
                        Log.w(TAG, "mDNS send failed: ${t.javaClass.simpleName}")
                    }
                    lastSent = System.currentTimeMillis()
                }
                val packet = DatagramPacket(buffer, buffer.size)
                try {
                    sock.receive(packet)
                } catch (_: SocketTimeoutException) {
                    continue
                } catch (t: Throwable) {
                    if (!running) break
                    Log.w(TAG, "mDNS receive failed: ${t.javaClass.simpleName}")
                    break
                }
                val host = packet.address?.hostAddress ?: continue
                val port = parseServicePort(buffer, packet.length, serviceType)
                if (port != null && port > 0) {
                    Log.i(TAG, "mDNS answer: $serviceType on $host:$port")
                    if (running) onFound(host, port)
                    return
                }
            }
            Log.i(TAG, "mDNS browse for $serviceType found nothing in ${timeoutMs}ms")
        } catch (t: Throwable) {
            Log.w(TAG, "mDNS browse failed: ${t.javaClass.simpleName}: ${t.message}")
        } finally {
            stop()
        }
    }

    private fun joinGroupEverywhere(sock: java.net.MulticastSocket, group: InetAddress) {
        try {
            val interfaces = NetworkInterface.getNetworkInterfaces()
            for (nif in interfaces) {
                if (!nif.isUp || nif.isLoopback) continue
                val hasIpv4 = nif.inetAddresses.toList().any { it is java.net.Inet4Address }
                if (!hasIpv4) continue
                try {
                    sock.joinGroup(InetSocketAddress(group, 5353), nif)
                } catch (_: Throwable) {
                    // Not every interface can join; the Wi-Fi one is what matters.
                }
            }
        } catch (_: Throwable) {
        }
    }

    companion object {
        private const val TAG = "AmanMdns"

        /** A PTR question for the service type, with the unicast-response bit set. */
        private fun buildPtrQuery(name: String): ByteArray {
            val out = java.io.ByteArrayOutputStream()
            fun u16(v: Int) {
                out.write((v ushr 8) and 0xFF)
                out.write(v and 0xFF)
            }
            u16(0)          // id
            u16(0)          // flags: standard query
            u16(1)          // qdcount
            u16(0)          // ancount
            u16(0)          // nscount
            u16(0)          // arcount
            for (label in name.split('.')) {
                val bytes = label.toByteArray(Charsets.UTF_8)
                out.write(bytes.size)
                out.write(bytes)
            }
            out.write(0)
            u16(12)         // PTR
            u16(0x8001)     // IN, unicast response requested
            return out.toByteArray()
        }

        /**
         * Pulls the SRV port for our service out of a DNS answer. Returns null when the packet holds
         * no matching record.
         */
        fun parseServicePort(buffer: ByteArray, length: Int, serviceType: String): Int? {
            if (length < 12) return null
            fun u8(i: Int) = buffer[i].toInt() and 0xFF
            fun u16(i: Int) = (u8(i) shl 8) or u8(i + 1)

            val questions = u16(4)
            val answers = u16(6)
            val authorities = u16(8)
            val additionals = u16(10)

            var offset = 12
            // Skip the question section.
            repeat(questions) {
                val skip = skipName(buffer, offset, length) ?: return null
                offset = skip + 4
                if (offset > length) return null
            }

            repeat(answers + authorities + additionals) {
                val nameInfo = readName(buffer, offset, length) ?: return null
                offset = nameInfo.second
                if (offset + 10 > length) return null
                val type = u16(offset)
                val rdLength = u16(offset + 8)
                val rdataStart = offset + 10
                if (rdataStart + rdLength > length) return null
                val owner = nameInfo.first.lowercase()
                if (type == 33 && owner.contains(serviceType)) {
                    // SRV: priority(2) weight(2) port(2) target
                    if (rdLength >= 8) return u16(rdataStart + 4)
                }
                offset = rdataStart + rdLength
            }
            return null
        }

        /** Returns the name at [start] and the offset just past it, following compression pointers. */
        private fun readName(buffer: ByteArray, start: Int, length: Int): Pair<String, Int>? {
            val sb = StringBuilder()
            var offset = start
            var afterPointer = -1
            var hops = 0
            while (offset < length) {
                val b = buffer[offset].toInt() and 0xFF
                if (b == 0) {
                    offset += 1
                    return sb.toString() to (if (afterPointer >= 0) afterPointer else offset)
                }
                if (b and 0xC0 == 0xC0) {
                    if (offset + 1 >= length) return null
                    val pointer = ((b and 0x3F) shl 8) or (buffer[offset + 1].toInt() and 0xFF)
                    if (afterPointer < 0) afterPointer = offset + 2
                    offset = pointer
                    hops += 1
                    if (hops > 8) return null
                    continue
                }
                val len = b
                if (offset + 1 + len > length) return null
                if (sb.isNotEmpty()) sb.append('.')
                sb.append(String(buffer, offset + 1, len, Charsets.UTF_8))
                offset += 1 + len
            }
            return null
        }

        private fun skipName(buffer: ByteArray, start: Int, length: Int): Int? {
            var offset = start
            var hops = 0
            while (offset < length) {
                val b = buffer[offset].toInt() and 0xFF
                if (b == 0) return offset + 1
                if (b and 0xC0 == 0xC0) return offset + 2
                offset += 1 + b
                hops += 1
                if (hops > 128) return null
            }
            return null
        }
    }
}
