package com.torch.launcher.core.lobby

import com.tencent.mmkv.MMKV
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.util.UUID

/**
 * 大厅会话。陶瓦架构下服务端只做协调，连接由陶瓦按 4 位房间码建立，
 * 故不再保存 EasyTier 时代的 network_name/secret/peer/virtual_ip 等组网字段。
 */
data class LobbySession(
    val code: String,
    val title: String,
    val isHost: Boolean,
    val hostToken: String,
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
        // 清理 EasyTier 时代遗留字段（陶瓦模式不再使用）。
        for (key in LEGACY_KEYS) mm.removeValueForKey(key)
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
        private val SESSION_KEYS = listOf(KEY_CODE, KEY_TITLE, KEY_HOST, KEY_TOKEN)
        /** EasyTier 时代遗留键，save 时清理，避免残留。 */
        private val LEGACY_KEYS = listOf(
            "network_name", "network_secret", "peer", "virtual_ip", "host_vip", "allow_relay",
        )
    }
}
