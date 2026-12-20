package com.torch.launcher.core.easytier

import java.net.Inet4Address
import java.net.InetAddress

data class EasyTierConfig(
    val networkName: String,
    val networkSecret: String,
    val peers: List<String>,
    val virtualIp: String,
    val hostname: String,
    val allowRelay: Boolean,
    val mtu: Int = 1380,
) {
    fun toToml(): String = buildString {
        appendLine("instance_name = \"torch-lan\"")
        appendLine("[network_identity]")
        appendLine("network_name = \"$networkName\"")
        appendLine("network_secret = \"$networkSecret\"")
        appendLine()
        appendLine("[peer]")
        for (p in peers) appendLine("uri = \"$p\"")
        appendLine()
        appendLine("[flags]")
        appendLine("default_protocol = \"tcp\"")
        appendLine("latency_first = true")
        appendLine("enable_encryption = true")
        appendLine("mtu = $mtu")
        appendLine("relay = ${if (allowRelay) "\"fallback\"" else "\"none\""}")
        appendLine()
        appendLine("[hosts]")
        appendLine("hostname = \"$hostname\"")
        appendLine()
        appendLine("[ipv4]")
        appendLine("addr = \"$virtualIp\"")
        appendLine("dhcp = false")
    }

    fun prefixLength(): Int {
        val addr = runCatching { InetAddress.getByName(virtualIp) }.getOrNull() ?: return 24
        return if (addr is Inet4Address) 24 else 64
    }

    fun companion(): Inet4Address? = runCatching {
        InetAddress.getByName(virtualIp) as? Inet4Address
    }.getOrNull()

    fun route(): String = if (prefixLength() == 24) "10.144.0.0/16" else "::/0"

    companion object {
        fun fromSession(
            networkName: String,
            networkSecret: String,
            peer: String,
            virtualIp: String,
            hostname: String,
            allowRelay: Boolean,
        ) = EasyTierConfig(
            networkName = networkName,
            networkSecret = networkSecret,
            peers = listOf(peer).filter { it.isNotBlank() },
            virtualIp = virtualIp,
            hostname = hostname,
            allowRelay = allowRelay,
        )
    }
}
