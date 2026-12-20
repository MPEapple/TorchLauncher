package com.torch.launcher.core.easytier

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.net.Inet6Address
import java.net.NetworkInterface

object EasyTierStateBus {
    private val _state = MutableStateFlow(EasyTierState.Idle to "")
    val state: StateFlow<Pair<EasyTierState, String>> = _state

    fun push(state: EasyTierState, message: String = "") {
        _state.value = state to message
    }
}

data class NetworkSnapshot(
    val online: Boolean,
    val wifi: Boolean,
    val cellular: Boolean,
    val ipv6: Boolean,
    val validated: Boolean,
)

class NetworkWatchdog(context: Context) {
    private val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
    private val _snapshot = MutableStateFlow(current())
    val snapshot: StateFlow<NetworkSnapshot> = _snapshot
    private var registered = false

    private val callback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            _snapshot.value = current()
        }

        override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
            _snapshot.value = snapshotFrom(caps)
        }

        override fun onLost(network: Network) {
            _snapshot.value = current()
        }
    }

    fun start() {
        if (registered) return
        runCatching {
            cm.registerNetworkCallback(NetworkRequest.Builder().addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET).build(), callback)
            registered = true
        }
    }

    fun stop() {
        if (!registered) return
        runCatching { cm.unregisterNetworkCallback(callback) }
        registered = false
    }

    fun refresh(): NetworkSnapshot {
        val s = current()
        _snapshot.value = s
        return s
    }

    fun current(): NetworkSnapshot {
        val caps = cm.activeNetwork?.let { cm.getNetworkCapabilities(it) }
        return if (caps != null) snapshotFrom(caps) else NetworkSnapshot(false, false, false, hasIpv6(), false)
    }

    private fun snapshotFrom(caps: NetworkCapabilities): NetworkSnapshot = NetworkSnapshot(
        online = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET),
        wifi = caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) || caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET),
        cellular = caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR),
        ipv6 = hasIpv6(),
        validated = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED),
    )

    private fun hasIpv6(): Boolean = runCatching {
        NetworkInterface.getNetworkInterfaces().asSequence().any { nic ->
            nic.isUp && !nic.isLoopback && nic.inetAddresses.asSequence().any { it is Inet6Address && !it.isLinkLocalAddress }
        }
    }.getOrDefault(false)

    fun predictNatHint(snapshot: NetworkSnapshot): String = when {
        !snapshot.online -> "当前无网络"
        snapshot.ipv6 -> "检测到 IPv6，可直连概率高"
        snapshot.wifi -> "Wi-Fi 网络，若路由器为对称 NAT 将自动走中继"
        else -> "移动网络，直连失败时将自动走中继"
    }
}
