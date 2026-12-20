package com.torch.launcher.core.terracotta

import android.content.Context
import com.torch.launcher.core.lobby.LinkMode
import com.torch.launcher.core.lobby.LobbySession
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * 陶瓦联机管理器：替代原 EasyTierManager，作为大厅 VM 的连接层门面。
 *
 * 架构（用户定版）：
 * - 自研服务端只做协调（房间码/好友/信令），下发的 4 位房间码经 [TerracottaRoomCode] 派生陶瓦邀请码；
 * - 连接层由陶瓦独立进程 + HTTP IPC 完成；房主 host、访客 join，游戏连陶瓦给出的本地转发 URL。
 *
 * 对外契约保持与原 EasyTierManager 一致（link / hasVpnPermission / connect / disconnect），
 * 上层 LobbyViewModel 改动最小。陶瓦不需要 VPN 权限（端口转发模式，不建虚拟网卡），
 * 故 hasVpnPermission() 恒 true。
 */
class TerracottaManager(
    context: Context,
    private val scope: CoroutineScope,
) {
    private val daemon = TerracottaDaemon(context)
    private var client: TerracottaClient? = null

    private val _link = MutableStateFlow(LinkSnapshot())
    val link: StateFlow<LinkSnapshot> = _link

    /** 游戏应连接的地址（陶瓦 guest-ok 给出的本地转发 URL，如 127.0.0.1:25565）。 */
    @Volatile
    var gameUrl: String? = null
        private set

    data class LinkSnapshot(
        val mode: LinkMode = LinkMode.Offline,
        val message: String = "",
        val relayed: Boolean = false,
    )

    /** 陶瓦端口转发模式不需要 VPN 权限，恒为可用。 */
    fun hasVpnPermission(): Boolean = true

    /** 连接：启动陶瓦进程 → 派生邀请码 → 房主 host / 访客 join → 轮询状态直到 guest-ok/host-ok。 */
    fun connect(session: LobbySession) {
        if (pollJob?.isActive == true) return
        _link.value = LinkSnapshot(LinkMode.Connecting, "正在启动联机")
        pollJob = scope.launch {
            try {
                val base = daemon.start()
                client = TerracottaClient(base)
                val tc = client ?: throw IllegalStateException("陶瓦客户端未初始化")
                val inviteCode = TerracottaRoomCode.derive(session.code)

                if (session.isHost) {
                    tc.host(inviteCode, "torch-${session.code}")
                    _link.value = LinkSnapshot(LinkMode.Connecting, "房主已建房，等待玩家加入")
                    // 房主侧：host-ok 后游戏直接开本地端口（MC 局域网端口由游戏监听）
                    awaitHostReady()
                } else {
                    val ok = tc.join(inviteCode, "torch-${session.code}")
                    if (!ok) {
                        _link.value = LinkSnapshot(LinkMode.Offline, "邀请码无效或房间不存在")
                        return@launch
                    }
                    _link.value = LinkSnapshot(LinkMode.Connecting, "正在连接房主")
                    gameUrl = awaitGuestUrl()
                }
                _link.value = LinkSnapshot(LinkMode.Connected, "联机已就绪")
            } catch (e: Exception) {
                _link.value = LinkSnapshot(LinkMode.Offline, "联机失败：${e.message ?: e.javaClass.simpleName}")
            }
        }
    }

    /** 等待房主侧就绪（host-ok 或 host-starting 之后即为建房成功）。 */
    private suspend fun awaitHostReady() {
        val c = client ?: return
        var ticks = 0
        while (currentCoroutineContext().isActive && ticks++ < 60) {
            when (c.state().state) {
                "host-ok", "host-starting" -> return
                "exception" -> throw IllegalStateException("建房失败（陶瓦异常）")
            }
            delay(500)
        }
        throw IllegalStateException("等待建房就绪超时")
    }

    /** 等待访客侧拿到可连接 URL（guest-ok）。 */
    private suspend fun awaitGuestUrl(): String {
        val c = client ?: throw IllegalStateException("陶瓦未连接")
        var ticks = 0
        while (currentCoroutineContext().isActive && ticks++ < 120) {
            val st = c.state()
            val url = st.url
            if (st.state == "guest-ok" && !url.isNullOrBlank()) return url
            if (st.state == "exception") throw IllegalStateException("加入房间失败（陶瓦异常：${st.type}）")
            delay(500)
        }
        throw IllegalStateException("等待房间连接超时")
    }

    /** 断开并停止陶瓦进程。 */
    fun disconnect() {
        pollJob?.cancel()
        pollJob = null
        client?.runCatching { shutdown() }
        client = null
        daemon.stop()
        gameUrl = null
        _link.value = LinkSnapshot(LinkMode.Offline, "已断开")
    }

    private var pollJob: Job? = null
}
