package com.torch.launcher.feature.lobby

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.torch.launcher.core.AppGraph
import com.torch.launcher.core.lobby.FriendAddReq
import com.torch.launcher.core.lobby.FriendRespondReq
import com.torch.launcher.core.lobby.InviteInfo
import com.torch.launcher.core.lobby.LobbyApi
import com.torch.launcher.core.lobby.LobbySessionStore
import com.torch.launcher.core.lobby.SocialProfile
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * 好友系统状态机（仅微软正版账号可用）。
 *
 * 职责：
 * - 正版账号自动注册（拿不到强身份时静默降级，不打扰离线用户）；
 * - 好友列表 / 搜索 / 添加 / 删除；
 * - 邀请轮询（3 秒），收到邀请经 [incomingInvite] 发 UI 层弹全屏窗；
 * - 房主邀请好友进当前房间（必须正版 + 在房内，服务端也会校验）。
 */
data class SocialUiState(
    val me: SocialProfile? = null,
    val registered: Boolean = false,
    val friends: List<SocialProfile> = emptyList(),
    val searchResults: List<SocialProfile> = emptyList(),
    val error: String? = null,
    val busy: Boolean = false,
)

sealed interface SocialEvent {
    data class InviteReceived(val invite: InviteInfo) : SocialEvent
    data class JoinRoom(val code: String) : SocialEvent
    data class Toast(val message: String) : SocialEvent
}

class SocialViewModel(app: Application) : AndroidViewModel(app) {
    private val store = LobbySessionStore()
    private val api = LobbyApi(store.serverBase)

    private val _ui = MutableStateFlow(SocialUiState())
    val ui: StateFlow<SocialUiState> = _ui.asStateFlow()
    private val _events = MutableSharedFlow<SocialEvent>(extraBufferCapacity = 8)
    val events: SharedFlow<SocialEvent> = _events

    private var pollJob: Job? = null
    private val seenInvites = mutableSetOf<Int>()

    val isPremium: Boolean
        get() = AppGraph.accounts.selected()?.accessToken?.isNotBlank() == true

    /** 启动：正版账号自动注册 + 开始邀请轮询。 */
    fun start() {
        if (pollJob?.isActive == true) return
        viewModelScope.launch {
            if (isPremium) {
                runCatching {
                    val account = AppGraph.accounts.selected() ?: error("未选择账号")
                    val avatar = "https://mc-heads.net/avatar/${account.uuid}/64"
                    api.socialRegister(account.name, avatar, store.clientId)
                }.onSuccess { me ->
                    _ui.value = _ui.value.copy(me = me, registered = true)
                    refreshFriends()
                }.onFailure { e ->
                    // 网络异常不打断，等下次轮询或用户主动重试
                    android.util.Log.w("SocialVM", "注册失败: ${e.message}")
                }
            }
        }
        pollJob = viewModelScope.launch {
            while (isActive) {
                if (isPremium) {
                    runCatching { api.socialTouch() }
                    runCatching { api.socialInvites() }.onSuccess { r ->
                        r.invites.filter { it.id !in seenInvites }.forEach { inv ->
                            seenInvites.add(inv.id)
                            _events.tryEmit(SocialEvent.InviteReceived(inv))
                        }
                    }
                }
                delay(3000)
            }
        }
    }

    fun stop() {
        pollJob?.cancel()
        pollJob = null
    }

    fun refreshFriends() {
        if (!isPremium) return
        viewModelScope.launch {
            runCatching { api.socialFriends() }.onSuccess { r ->
                _ui.value = _ui.value.copy(
                    me = SocialProfile(r.me, _ui.value.me?.nickname ?: ""),
                    friends = r.friends,
                    registered = true,
                )
            }
        }
    }

    fun search(q: String) {
        if (!isPremium || q.isBlank()) {
            _ui.value = _ui.value.copy(searchResults = emptyList())
            return
        }
        viewModelScope.launch {
            _ui.value = _ui.value.copy(busy = true)
            runCatching { api.socialSearch(q.trim()) }
                .onSuccess { r -> _ui.value = _ui.value.copy(searchResults = r.results, busy = false, error = null) }
                .onFailure { e -> _ui.value = _ui.value.copy(busy = false, error = e.message) }
        }
    }

    fun addFriend(uid: String) {
        if (!isPremium) return
        viewModelScope.launch {
            runCatching { api.socialAdd(uid) }
                .onSuccess { _events.tryEmit(SocialEvent.Toast("已添加好友")); refreshFriends() }
                .onFailure { e -> _ui.value = _ui.value.copy(error = e.message) }
        }
    }

    fun removeFriend(uid: String) {
        if (!isPremium) return
        viewModelScope.launch {
            runCatching { api.socialRemove(uid) }
                .onSuccess { refreshFriends() }
                .onFailure { e -> _ui.value = _ui.value.copy(error = e.message) }
        }
    }

    /** 房主邀请好友进当前房间（服务端校验：必须房主 + 在房内 + 好友 + 正版）。 */
    fun inviteToMyRoom(friendUid: String) {
        val session = store.session.value ?: run {
            _events.tryEmit(SocialEvent.Toast("请先进入一个房间"))
            return
        }
        viewModelScope.launch {
            runCatching { api.socialInvite(session.code, friendUid) }
                .onSuccess { _events.tryEmit(SocialEvent.Toast("已邀请好友")) }
                .onFailure { e -> _events.tryEmit(SocialEvent.Toast(e.message ?: "邀请失败")) }
        }
    }

    /** 响应邀请：接受则发 JoinRoom 事件（走房间码加入，离线用户也可用房间码，但邀请本身仅正版）。 */
    fun respond(invite: InviteInfo, accept: Boolean) {
        viewModelScope.launch {
            runCatching { api.socialRespond(invite.id, accept) }
                .onSuccess { resp ->
                    if (accept && resp.room_code != null) {
                        _events.tryEmit(SocialEvent.JoinRoom(resp.room_code))
                    }
                }
                .onFailure { e -> _events.tryEmit(SocialEvent.Toast(e.message ?: "操作失败")) }
        }
    }

    fun clearError() {
        _ui.value = _ui.value.copy(error = null)
    }

    override fun onCleared() {
        stop()
        super.onCleared()
    }
}
