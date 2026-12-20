package com.torch.launcher.core.lobby

import com.tencent.mmkv.MMKV
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.util.UUID

data class LobbySession(
    val code: String,
    val title: String,
    val isHost: Boolean,
    val hostToken: String,
    val networkName: String,
    val networkSecret: String,
    val peer: String,
    val virtualIp: String,
    val hostVirtualIp: String?,
    val allowRelay: Boolean,
)

class LobbySessionStore {
    private val mm = MMKV.mmkvWithID("torch_lobby")
    private val _session = MutableStateFlow(restore())
    val session: StateFlow<LobbySession?> = _session

    val clientId: String by lazy {
        val existing = mm.decodeString(KEY_CLIENT_ID, null)
        if (existing != null && existing.isNotBlank()) existing
        else UUID.randomUUID().toString().also { mm.encode(KEY_CLIENT_ID, it) }
    }

    val nickname: String
        get() = mm.decodeString(KEY_NICKNAME, null)?.takeIf { it.isNotBlank() } ?: "玩家"

    fun setNickname(name: String) {
        mm.encode(KEY_NICKNAME, name.trim().take(24))
    }

    val agreementAccepted: Boolean
        get() = mm.decodeBool(KEY_AGREEMENT, false)

    fun setAgreementAccepted(accepted: Boolean) {
        mm.encode(KEY_AGREEMENT, accepted)
    }

    val serverBase: String
        get() = mm.decodeString(KEY_SERVER, null)?.takeIf { it.isNotBlank() } ?: LobbyApi.DEFAULT_BASE

    fun setServerBase(base: String) {
        mm.encode(KEY_SERVER, base.trim())
    }

    fun save(session: LobbySession) {
        mm.encode(KEY_CODE, session.code)
        mm.encode(KEY_TITLE, session.title)
        mm.encode(KEY_HOST, session.isHost)
        mm.encode(KEY_TOKEN, session.hostToken)
        mm.encode(KEY_NET, session.networkName)
        mm.encode(KEY_SECRET, session.networkSecret)
        mm.encode(KEY_PEER, session.peer)
        mm.encode(KEY_VIP, session.virtualIp)
        mm.encode(KEY_HOST_VIP, session.hostVirtualIp)
        mm.encode(KEY_RELAY, session.allowRelay)
        _session.value = session
    }

    fun clear() {
        for (key in SESSION_KEYS) mm.removeValueForKey(key)
        _session.value = null
    }

    private fun restore(): LobbySession? {
        val code = mm.decodeString(KEY_CODE, null) ?: return null
        return LobbySession(
            code = code,
            title = mm.decodeString(KEY_TITLE, "") ?: "",
            isHost = mm.decodeBool(KEY_HOST, false),
            hostToken = mm.decodeString(KEY_TOKEN, "") ?: "",
            networkName = mm.decodeString(KEY_NET, "") ?: "",
            networkSecret = mm.decodeString(KEY_SECRET, "") ?: "",
            peer = mm.decodeString(KEY_PEER, "") ?: "",
            virtualIp = mm.decodeString(KEY_VIP, "") ?: "",
            hostVirtualIp = mm.decodeString(KEY_HOST_VIP, null),
            allowRelay = mm.decodeBool(KEY_RELAY, true),
        )
    }

    companion object {
        private const val KEY_CLIENT_ID = "client_id"
        private const val KEY_NICKNAME = "nickname"
        private const val KEY_AGREEMENT = "agreement"
        private const val KEY_SERVER = "server"
        private const val KEY_CODE = "code"
        private const val KEY_TITLE = "title"
        private const val KEY_HOST = "is_host"
        private const val KEY_TOKEN = "host_token"
        private const val KEY_NET = "network_name"
        private const val KEY_SECRET = "network_secret"
        private const val KEY_PEER = "peer"
        private const val KEY_VIP = "virtual_ip"
        private const val KEY_HOST_VIP = "host_vip"
        private const val KEY_RELAY = "allow_relay"
        private val SESSION_KEYS = listOf(
            KEY_CODE, KEY_TITLE, KEY_HOST, KEY_TOKEN, KEY_NET, KEY_SECRET, KEY_PEER, KEY_VIP, KEY_HOST_VIP, KEY_RELAY,
        )
    }
}
