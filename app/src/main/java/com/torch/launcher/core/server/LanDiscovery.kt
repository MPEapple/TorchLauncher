package com.torch.launcher.core.server

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.DatagramPacket
import java.net.InetAddress
import java.net.MulticastSocket

object LanDiscovery {

    data class World(
        val motd: String,
        val host: String,
        val port: Int,
    ) {
        val address: String get() = "$host:$port"
    }

    suspend fun discover(windowMs: Long = 2500): List<World> = withContext(Dispatchers.IO) {
        val found = LinkedHashMap<String, World>()
        var socket: MulticastSocket? = null

        try {
            socket = MulticastSocket(LAN_PORT).apply {
                reuseAddress = true
                soTimeout = PACKET_TIMEOUT_MS

                val group = java.net.InetSocketAddress(GROUP, LAN_PORT)
                runCatching {
                    val iface = java.net.NetworkInterface.getByInetAddress(
                        InetAddress.getByName(routeLocalAddress())
                    )
                    joinGroup(java.net.InetSocketAddress(GROUP, LAN_PORT), iface)
                }.onFailure {
                    joinGroup(GROUP)
                }
            }

            val deadline = System.currentTimeMillis() + windowMs
            val buf = ByteArray(1024)

            while (System.currentTimeMillis() < deadline) {
                val packet = DatagramPacket(buf, buf.size)
                val ok = runCatching { socket.receive(packet); true }.getOrDefault(false)
                if (!ok) continue

                val text = String(packet.data, 0, packet.length, Charsets.UTF_8)
                val parsed = parse(text, packet.address?.hostAddress ?: continue) ?: continue
                found[parsed.address] = parsed
            }
        } catch (_: Throwable) {

        } finally {
            runCatching { socket?.close() }
        }

        found.values.toList()
    }

    fun parse(message: String, host: String): World? {
        val motd = Regex("""\[MOTD](.*?)\[/MOTD]""").find(message)?.groupValues?.getOrNull(1)?.trim().orEmpty()
        val portText = Regex("""\[AD](\d+)\[/AD]""").find(message)?.groupValues?.getOrNull(1) ?: return null
        val port = portText.toIntOrNull() ?: return null
        if (port !in 1..65535) return null
        return World(motd = motd.ifBlank { host }, host = host, port = port)
    }

    private fun routeLocalAddress(): String {
        return runCatching {
            java.net.NetworkInterface.getNetworkInterfaces()
                .toList()
                .asSequence()
                .filter { it.isUp && !it.isLoopback && it.supportsMulticast() }
                .flatMap { it.inetAddresses.toList().asSequence() }
                .filterIsInstance<java.net.Inet4Address>()
                .firstOrNull { it.isSiteLocalAddress }
                ?.hostAddress
        }.getOrNull() ?: ANY_HOST
    }

    private const val LAN_PORT = 4445
    private const val PACKET_TIMEOUT_MS = 300
    private const val ANY_HOST = "0.0.0.0"
    private val GROUP: InetAddress by lazy { InetAddress.getByName("224.0.2.60") }
}
