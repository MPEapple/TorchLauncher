package com.torch.launcher.feature.lobby

import com.torch.launcher.core.lobby.LinkMode
import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.torch.launcher.core.AppGraph
import com.torch.launcher.core.easytier.EasyTierManager
import com.torch.launcher.core.easytier.NetworkWatchdog
import com.torch.launcher.core.lobby.AgreementState
import com.torch.launcher.core.lobby.BlacklistEntry
import com.torch.launcher.core.lobby.ChatMessage
import com.torch.launcher.core.lobby.CreateRoomReq
import com.torch.launcher.core.lobby.HostGrant
import com.torch.launcher.core.lobby.JoinRoomReq
import com.torch.launcher.core.lobby.LobbyApi
import com.torch.launcher.core.lobby.LobbyErrorKind
import com.torch.launcher.core.lobby.LobbyException
import com.torch.launcher.core.lobby.LobbySession
import com.torch.launcher.core.lobby.LobbySessionStore
import com.torch.launcher.core.lobby.MemberInfo
import com.torch.launcher.core.lobby.PublicRoom
import com.torch.launcher.core.lobby.RoomCode
import com.torch.launcher.core.lobby.RoomDetail
import com.torch.launcher.core.lobby.RoomUpdateReq
import com.torch.launcher.core.lobby.ServerConfig
import com.torch.launcher.core.server.ServerList
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

sealed interface LobbyEvent {
    data class LaunchGame(val hostIp: String, val code: String) : LobbyEvent
    data class Toast(val message: String) : LobbyEvent
    data object NeedVpnPermission : LobbyEvent
}

data class LobbyUiState(
    val loading: Boolean = false,
    val agreement: AgreementState? = null,
    val config: ServerConfig? = null,
    val rooms: List<PublicRoom> = emptyList(),
    val refreshing: Boolean = false,
    val error: String? = null,
    val codeInput: String = "",
    val codeHint: String? = null,
    val passwordInput: String = "",
    val joining: Boolean = false,
    val session: LobbySession? = null,
    val detail: RoomDetail? = null,
    val members: List<MemberInfo> = emptyList(),
    val linkMode: LinkMode = LinkMode.Offline,
    val linkMessage: String = "",
    val relayed: Boolean = false,
    val natHint: String = "",
    val messages: List<ChatMessage> = emptyList(),
    val chatInput: String = "",
    val blacklist: List<BlacklistEntry> = emptyList(),
    val roomBans: List<BlacklistEntry> = emptyList(),
    val showAgreement: Boolean = false,
    val creating: Boolean = false,
)

class LobbyViewModel(app: Application) : AndroidViewModel(app) {
    private val store = LobbySessionStore()
    private val api = LobbyApi(store.serverBase)
    private val watchdog = NetworkWatchdog(app)
    val easyTier = EasyTierManager(app, viewModelScope, watchdog)

    private val _ui = MutableStateFlow(LobbyUiState(session = store.session.value))
    val ui: StateFlow<LobbyUiState> = _ui.asStateFlow()
    private val _events = MutableSharedFlow<LobbyEvent>(extraBufferCapacity = 8)
    val events: SharedFlow<LobbyEvent> = _events

    val clientId: String get() = store.clientId
    val nickname: String get() = store.nickname
    private var discoverJob: Job? = null

    /** 公开房间最近一次被发现的时间戳：房主关闭/掉线后超过 TTL 即从列表移除。 */
    private val roomSeenAt = java.util.concurrent.ConcurrentHashMap<String, Long>()

    private companion object {
        /** 房主心跳 30s 一次，3 个周期未出现视为已关闭。 */
        const val ROOM_TTL_MS = 90_000L
    }
    private var heartbeatJob: Job? = null
    private var chatJob: Job? = null
    private var lastChatId = 0L

    init {
        watchdog.start()
        bootstrap()
    }

    fun setServerBase(base: String) {
        store.setServerBase(base)
        bootstrap()
    }

    private fun bootstrap() {
        viewModelScope.launch {
            runCatching { api.config() }.onSuccess { cfg -> _ui.value = _ui.value.copy(config = cfg) }
            refreshAgreement()
            refresh()
            if (store.session.value != null) enterSession(store.session.value!!, reconnect = true)
            _ui.value = _ui.value.copy(natHint = watchdog.predictNatHint(watchdog.current()))
        }
        viewModelScope.launch {
            easyTier.link.collect { snap ->
                _ui.value = _ui.value.copy(
                    linkMode = snap.mode,
                    linkMessage = snap.message,
                    relayed = snap.relayed,
                )
            }
        }
    }

    fun refreshAgreement() {
        viewModelScope.launch {
            runCatching { api.agreementState(clientId) }.onSuccess { st ->
                _ui.value = _ui.value.copy(agreement = st, showAgreement = st.required && !st.accepted)
            }
        }
    }

    fun acceptAgreement() {
        val version = _ui.value.agreement?.version ?: return
        viewModelScope.launch {
            runCatching { api.acceptAgreement(clientId, version) }
                .onSuccess {
                    store.setAgreementAccepted(true)
                    _ui.value = _ui.value.copy(showAgreement = false)
                    refreshAgreement()
                }
                .onFailure { fail(it) }
        }
    }

    fun refresh() {
        viewModelScope.launch {
            _ui.value = _ui.value.copy(refreshing = true)
            runCatching { api.listPublic() }
                .onSuccess { r -> _ui.value = _ui.value.copy(rooms = r.rooms, refreshing = false, error = null) }
                .onFailure { e -> _ui.value = _ui.value.copy(refreshing = false); fail(e) }
        }
    }

    fun startDiscovery() {
        discoverJob?.cancel()
        discoverJob = viewModelScope.launch {
            var since = 0L
            while (isActive) {
                delay(5000)
                runCatching { api.discover(since) }.onSuccess { r ->
                    since = r.server_time
                    val now = System.currentTimeMillis()
                    r.rooms.forEach { roomSeenAt[it.code] = now }
                    if (r.rooms.isNotEmpty() || roomSeenAt.isNotEmpty()) {
                        val merged = (r.rooms + _ui.value.rooms)
                            .distinctBy { it.code }
                            .filter { now - (roomSeenAt[it.code] ?: now) < ROOM_TTL_MS }
                        _ui.value = _ui.value.copy(rooms = merged)
                    }
                }
            }
        }
    }

    fun stopDiscovery() {
        discoverJob?.cancel()
        discoverJob = null
    }

    fun onCodeInput(raw: String) {
        val clean = RoomCode.sanitizeInput(raw)
        _ui.value = _ui.value.copy(codeInput = clean, codeHint = RoomCode.hint(clean))
    }

    fun onPasswordInput(raw: String) {
        _ui.value = _ui.value.copy(passwordInput = raw.take(32))
    }

    fun onNickname(raw: String) {
        store.setNickname(raw)
    }

    fun joinPublic(room: PublicRoom) {
        join(RoomCode.normalize(room.code), null)
    }

    fun joinByCode() {
        val code = _ui.value.codeInput
        if (!RoomCode.isValid(code)) {
            _ui.value = _ui.value.copy(codeHint = "房间码应为 4 位字母或数字")
            return
        }
        join(code, _ui.value.passwordInput)
    }

    private fun join(code: String, password: String?) {
        viewModelScope.launch {
            _ui.value = _ui.value.copy(joining = true, error = null)
            runCatching { api.joinRoom(JoinRoomReq(code, password, clientId, nickname)) }
                .onSuccess { grant ->
                    store.save(
                        LobbySession(
                            code = grant.code,
                            title = grant.title,
                            isHost = false,
                            hostToken = "",
                            networkName = grant.network_name,
                            networkSecret = grant.network_secret,
                            peer = grant.peer,
                            virtualIp = grant.virtual_ip,
                            hostVirtualIp = grant.host_virtual_ip,
                            allowRelay = grant.allow_relay,
                        ),
                    )
                    enterSession(store.session.value!!, reconnect = false)
                }
                .onFailure { e -> _ui.value = _ui.value.copy(joining = false); fail(e) }
        }
    }

    fun createRoom(title: String, public: Boolean, password: String, maxPlayers: Int) {
        if (!public && password.length < (_ui.value.config?.min_password ?: 5)) {
            toast("私密房密码至少 ${_ui.value.config?.min_password ?: 5} 位")
            return
        }
        viewModelScope.launch {
            _ui.value = _ui.value.copy(creating = true)
            runCatching {
                api.createRoom(CreateRoomReq(title.ifBlank { "$nickname 的房间" }, public, password.ifBlank { null }, nickname, clientId, maxPlayers))
            }.onSuccess { grant -> onHosted(grant) }
                .onFailure { fail(it) }
        }
    }

    private fun onHosted(grant: HostGrant) {
        store.save(
            LobbySession(
                code = grant.code,
                title = _ui.value.rooms.firstOrNull { it.code == grant.code }?.title ?: "$nickname 的房间",
                isHost = true,
                hostToken = grant.host_token,
                networkName = grant.network_name,
                networkSecret = grant.network_secret,
                peer = grant.peer,
                virtualIp = grant.virtual_ip,
                hostVirtualIp = grant.virtual_ip,
                allowRelay = grant.allow_relay,
            ),
        )
        _ui.value = _ui.value.copy(creating = false)
        enterSession(store.session.value!!, reconnect = false)
        viewModelScope.launch { announceHostIp() }
    }

    private suspend fun announceHostIp() {
        val s = store.session.value ?: return
        runCatching { api.announce(s.code, s.hostToken, "房主地址：${s.virtualIp}") }
    }

    private fun enterSession(session: LobbySession, reconnect: Boolean) {
        _ui.value = _ui.value.copy(session = session, joining = false)
        if (!easyTier.hasVpnPermission()) {
            _events.tryEmit(LobbyEvent.NeedVpnPermission)
            return
        }
        easyTier.connect(session)
        startSessionTasks(session)
    }

    /** 会话的全部后台任务：心跳、聊天轮询、房间详情、房主/封禁列表。 */
    private fun startSessionTasks(session: LobbySession) {
        startHeartbeat()
        startChatPolling()
        loadDetail()
        if (session.isHost) loadBlacklist() else loadRoomBans()
    }

    /** VPN 授权完成：组网连接 + 补齐会话后台任务（首次授权路径）。 */
    fun onVpnGranted() {
        val session = store.session.value ?: return
        easyTier.connect(session)
        startSessionTasks(session)
    }

    private fun startHeartbeat() {
        heartbeatJob?.cancel()
        heartbeatJob = viewModelScope.launch {
            while (isActive) {
                delay(30_000)
                val s = store.session.value ?: break
                if (s.isHost) runCatching { api.heartbeat(s.code, com.torch.launcher.core.lobby.HeartbeatReq(s.hostToken)) }
            }
        }
    }

    /** 成员切换准备状态（仅未开局房间）。 */
    fun markReady() {
        val s = store.session.value ?: return
        viewModelScope.launch {
            runCatching { api.markReady(s.code, clientId) }.onSuccess { refreshDetail() }
        }
    }

    /** 房主开局：全员准备校验由服务端执行，成功后写入 started 与连接信息。 */
    fun startGame(hostIp: String, gamePort: Int) {
        val s = store.session.value ?: return
        viewModelScope.launch {
            runCatching { api.startGame(s.code, s.hostToken, hostIp, gamePort) }
                .onSuccess { refreshDetail() }
                .onFailure { fail(it) }
        }
    }

    /** 拉取房间详情（含 started / 成员准备状态）。 */
    private fun refreshDetail() {
        val s = store.session.value ?: return
        viewModelScope.launch {
            runCatching { api.roomDetail(s.code) }.onSuccess { d ->
                _ui.value = _ui.value.copy(detail = d, members = d.members)
            }
        }
    }

    /** 房主修改房间设置：成功后同步本地会话房名并刷新详情。 */
    fun updateRoom(title: String?, public: Boolean?, password: String?, maxPlayers: Int?) {
        val s = store.session.value ?: return
        if (!s.isHost) return
        viewModelScope.launch {
            runCatching {
                api.updateRoom(s.code, RoomUpdateReq(s.hostToken, title, public, password, maxPlayers))
            }.onSuccess {
                if (title != null) store.save(s.copy(title = title))
                refreshDetail()
                toast("房间设置已保存")
            }.onFailure { fail(it) }
        }
    }

    private fun startChatPolling() {
        chatJob?.cancel()
        chatJob = viewModelScope.launch {
            while (isActive) {
                delay(3000)
                val s = store.session.value ?: break
                refreshDetail()
                runCatching { api.chatHistory(s.code, lastChatId) }.onSuccess { r ->
                    if (r.messages.isNotEmpty()) {
                        lastChatId = r.messages.last().id
                        _ui.value = _ui.value.copy(messages = (_ui.value.messages + r.messages).takeLast(100))
                    }
                }
            }
        }
    }

    fun sendChat(text: String) {
        // 房间开局后局外聊天整体关闭：状态取自当前房间详情（轮询刷新），
        // 不落本地存储——同一房主另开新房间时 detail 随之更新，聊天自动恢复。
        if (_ui.value.detail?.started == true) return
        val s = store.session.value ?: return
        val content = text.trim()
        if (content.isEmpty()) return
        viewModelScope.launch {
            runCatching { api.postChat(s.code, com.torch.launcher.core.lobby.ChatPostReq(clientId, nickname, content)) }
                .onSuccess {
                    _ui.value = _ui.value.copy(chatInput = "")
                }
                .onFailure { e ->
                    // 发送失败保留输入内容，避免用户重打；错误只记录不上抛。
                    android.util.Log.w("LobbyViewModel", "发送聊天失败: ${e.message}")
                }
        }
    }

    fun onChatInput(raw: String) {
        _ui.value = _ui.value.copy(chatInput = raw.take(200))
    }

    fun loadDetail() {
        val s = store.session.value ?: return
        viewModelScope.launch {
            runCatching { api.roomDetail(s.code) }.onSuccess { d ->
                _ui.value = _ui.value.copy(detail = d, members = d.members)
            }
        }
    }

    fun loadBlacklist() {
        viewModelScope.launch {
            runCatching { api.blacklist(clientId) }.onSuccess { r -> _ui.value = _ui.value.copy(blacklist = r.entries) }
        }
    }

    fun loadRoomBans() {
        val s = store.session.value ?: return
        viewModelScope.launch {
            runCatching { api.roomBans(s.code, s.hostToken) }.onSuccess { r -> _ui.value = _ui.value.copy(roomBans = r.entries) }
        }
    }

    fun blacklist(target: String, nick: String?) {
        viewModelScope.launch {
            runCatching { api.blacklistAdd(clientId, target, nick) }
                .onSuccess { toast("已加入黑名单"); loadBlacklist() }
                .onFailure { fail(it) }
        }
    }

    fun unblacklist(target: String) {
        viewModelScope.launch {
            runCatching { api.blacklistRemove(clientId, target) }
                .onSuccess { loadBlacklist() }
                .onFailure { fail(it) }
        }
    }

    fun banInRoom(target: String, nick: String?) {
        val s = store.session.value ?: return
        if (!s.isHost) return
        viewModelScope.launch {
            runCatching { api.roomBan(s.code, s.hostToken, target, nick) }
                .onSuccess { toast("已在本房间封禁"); loadRoomBans(); loadDetail() }
                .onFailure { fail(it) }
        }
    }

    fun unbanInRoom(target: String) {
        val s = store.session.value ?: return
        viewModelScope.launch {
            runCatching { api.roomUnban(s.code, s.hostToken, target) }
                .onSuccess { loadRoomBans() }
                .onFailure { fail(it) }
        }
    }

    fun launchGame() {
        val s = store.session.value ?: return
        val hostIp = if (s.isHost) s.virtualIp else s.hostVirtualIp
        if (hostIp.isNullOrBlank()) {
            toast("尚未获取房主地址")
            return
        }
        viewModelScope.launch {
            val entry = ServerList.Entry(name = "联机房间 ${RoomCode.display(s.code)}", host = hostIp, port = 25565)
            AppGraph.servers.add(entry)
            _events.emit(LobbyEvent.LaunchGame(hostIp, s.code))
        }
    }

    fun leave() {
        val s = store.session.value
        heartbeatJob?.cancel()
        chatJob?.cancel()
        easyTier.disconnect()
        if (s != null) viewModelScope.launch { runCatching { api.leaveRoom(s.code, clientId) } }
        store.clear()
        lastChatId = 0
        _ui.value = LobbyUiState(config = _ui.value.config, agreement = _ui.value.agreement, rooms = _ui.value.rooms)
    }

    fun closeRoom() {
        val s = store.session.value ?: return
        if (!s.isHost) return
        viewModelScope.launch {
            runCatching { api.closeRoom(s.code, s.hostToken) }
            leave()
            refresh()
        }
    }

    fun dismissError() {
        _ui.value = _ui.value.copy(error = null)
    }

    fun dismissAgreement() {
        _ui.value = _ui.value.copy(showAgreement = false)
    }

    private fun toast(message: String) {
        _events.tryEmit(LobbyEvent.Toast(message))
    }

    private fun fail(e: Throwable) {
        val message = when (e) {
            is LobbyException -> e.message ?: "请求失败"
            else -> "网络异常：${e.message}"
        }
        _ui.value = _ui.value.copy(error = message, loading = false, joining = false, creating = false)
        if (e is LobbyException && e.kind == LobbyErrorKind.Agreement) {
            _ui.value = _ui.value.copy(showAgreement = true)
        }
    }

    override fun onCleared() {
        discoverJob?.cancel()
        heartbeatJob?.cancel()
        chatJob?.cancel()
        watchdog.stop()
        super.onCleared()
    }
}
