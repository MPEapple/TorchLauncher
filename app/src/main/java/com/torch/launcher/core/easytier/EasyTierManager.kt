package com.torch.launcher.core.easytier

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.VpnService
import com.torch.launcher.core.lobby.LobbySession
import com.torch.launcher.core.lobby.LinkMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class EasyTierManager(
    private val context: Context,
    private val scope: CoroutineScope,
    private val watchdog: NetworkWatchdog,
) {
    private val _link = MutableStateFlow(LinkSnapshot())
    val link: StateFlow<LinkSnapshot> = _link
    private var pollJob: Job? = null

    data class LinkSnapshot(
        val mode: LinkMode = LinkMode.Offline,
        val message: String = "",
        val peers: List<PeerInfo> = emptyList(),
        val relayed: Boolean = false,
        val rxBytes: Long = 0,
        val txBytes: Long = 0,
    )

    init {
        EasyTierBridge.setListener(object : EasyTierBridge.Listener {
            override fun onState(state: Int, message: String) {
                val mode = when (state) {
                    STATE_RELAY -> LinkMode.Relay
                    STATE_CONNECTED -> LinkMode.Connected
                    STATE_CONNECTING -> LinkMode.Connecting
                    STATE_FAILED -> LinkMode.Offline
                    else -> LinkMode.P2P
                }
                _link.value = _link.value.copy(mode = mode, message = message)
            }

            override fun onPeerChange(connected: Int) {
                _link.value = _link.value.copy(peers = EasyTierBridge.peers())
            }
        })
    }

    fun hasVpnPermission(): Boolean = VpnService.prepare(context) == null

    fun requestVpnPermission(activity: Activity, requestCode: Int = REQ_VPN): Boolean {
        val intent = VpnService.prepare(context) ?: return true
        activity.startActivityForResult(intent, requestCode)
        return false
    }

    fun connect(session: LobbySession) {
        if (!hasVpnPermission()) {
            _link.value = LinkSnapshot(mode = LinkMode.Offline, message = "需要 VPN 权限才能组网")
            return
        }
        val config = EasyTierConfig.fromSession(
            networkName = session.networkName,
            networkSecret = session.networkSecret,
            peer = session.peer,
            virtualIp = session.virtualIp,
            hostname = "torch-${session.code}",
            allowRelay = session.allowRelay,
        )
        _link.value = LinkSnapshot(mode = LinkMode.Connecting, message = "正在加入组网")
        context.startService(EasyTierVpnService.startIntent(context, config))
        startPolling()
    }

    fun disconnect() {
        context.startService(EasyTierVpnService.stopIntent(context))
        stopPolling()
        _link.value = LinkSnapshot(mode = LinkMode.Offline, message = "已断开")
    }

    fun refreshPeers() {
        EasyTierBridge.poll()
        val stats = EasyTierBridge.stats()
        _link.value = _link.value.copy(
            peers = EasyTierBridge.peers(),
            relayed = stats?.relayed ?: false,
            rxBytes = stats?.rxBytes ?: 0,
            txBytes = stats?.txBytes ?: 0,
        )
    }

    val hostAddress: String?
        get() {
            val host = _link.value.peers.firstOrNull { it.host } ?: return null
            return host.virtualIp
        }

    private fun startPolling() {
        stopPolling()
        pollJob = scope.launch {
            var ticks = 0
            while (isActive) {
                delay(1000)
                ticks++
                refreshPeers()
                val snap = watchdog.refresh()
                if (!snap.online && ticks % 5 == 0) {
                    _link.value = _link.value.copy(message = "网络已断开，等待恢复")
                }
                if (ticks % 15 == 0 && _link.value.mode == LinkMode.Connecting) {
                    _link.value = _link.value.copy(message = "仍在尝试直连，若失败将自动走中继")
                }
            }
        }
    }

    private fun stopPolling() {
        pollJob?.cancel()
        pollJob = null
    }

    companion object {
        const val REQ_VPN = 7301
        const val STATE_CONNECTING = 1
        const val STATE_CONNECTED = 2
        const val STATE_RELAY = 3
        const val STATE_FAILED = 4
    }
}
