package com.torch.launcher.core.lobby

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class ServerConfig(
    val agreement_version: String = "1.0",
    val require_agreement: Boolean = true,
    val code_length: Int = 4,
    val min_password: Int = 5,
    val allow_relay: Boolean = true,
    val peer: String = "",
)

@Serializable
data class PublicRoom(
    val code: String,
    val title: String,
    val host_name: String? = null,
    val players: Int = 1,
    val max_players: Int = 32,
    val game_version: String? = null,
    val created_at: Long = 0,
)

@Serializable
data class PublicListResp(
    val rooms: List<PublicRoom> = emptyList(),
    val total: Int = 0,
    val page: Int = 1,
    val has_more: Boolean = false,
    val server_time: Long = 0,
)

@Serializable
data class CreateRoomReq(
    val title: String,
    val public: Boolean,
    val password: String? = null,
    val host_name: String? = null,
    val client_id: String,
    val max_players: Int = 32,
    val game_version: String? = null,
    val agreement_version: String? = null,
)

@Serializable
data class HostGrant(
    val code: String,
    val public: Boolean,
    val network_name: String,
    val network_secret: String,
    val host_token: String,
    val peer: String,
    val virtual_ip: String,
    val allow_relay: Boolean = true,
)

/** 房主修改房间设置。字段为 null 表示“不修改”，服务端据此只更新传入项。 */
@Serializable
data class RoomUpdateReq(
    val host_token: String,
    val title: String? = null,
    val public: Boolean? = null,
    val password: String? = null,
    val max_players: Int? = null,
)

@Serializable
data class RoomUpdateResp(val ok: Boolean = true, val code: String = "")

@Serializable
data class JoinRoomReq(
    val code: String,
    val password: String? = null,
    val client_id: String,
    val nickname: String? = null,
)

@Serializable
data class JoinGrant(
    val code: String,
    val title: String,
    val network_name: String,
    val network_secret: String,
    val peer: String,
    val virtual_ip: String,
    val allow_relay: Boolean = true,
    val players: Int = 1,
    val started: Boolean = false,
    val host_ip: String? = null,
    val game_port: Int = 25565,
    val host_virtual_ip: String? = null,
)

@Serializable
data class MemberInfo(
    val client_id: String = "",
    val nickname: String? = null,
    val virtual_ip: String? = null,
    val joined_at: Long = 0,
    val ready: Boolean = false,
)

@Serializable
data class RoomDetail(
    val code: String,
    val title: String,
    val public: Boolean = true,
    val started: Boolean = false,
    val host_ip: String? = null,
    val game_port: Int = 25565,
    val host_name: String? = null,
    val game_version: String? = null,
    val players: Int = 1,
    val max_players: Int = 32,
    val created_at: Long = 0,
    val members: List<MemberInfo> = emptyList(),
)

@Serializable
data class ChatMessage(
    val id: Long,
    val room_code: String = "",
    val client_id: String = "",
    val nickname: String? = null,
    val kind: String = "text",
    val content: String = "",
    val created_at: Long = 0,
)

@Serializable
data class ReadyReq(val client_id: String)

@Serializable
data class StartGameReq(
    val host_token: String,
    val host_ip: String,
    val game_port: Int = 25565,
)

@Serializable
data class ChatPostReq(val client_id: String, val nickname: String? = null, val content: String)

@Serializable
data class ChatHistoryResp(val messages: List<ChatMessage> = emptyList())

@Serializable
data class HostActionReq(val host_token: String, val content: String = "")

@Serializable
data class HeartbeatReq(val host_token: String, val players: Int? = null)

@Serializable
data class ClientIdReq(val client_id: String)

@Serializable
data class AgreementReq(val client_id: String, val version: String)

@Serializable
data class AgreementState(
    val version: String,
    val required: Boolean,
    val accepted: Boolean,
)

@Serializable
data class OkResp(val ok: Boolean = true)

@Serializable
data class ApiError(val detail: String)

@Serializable
data class HeartbeatResp(
    val ok: Boolean = true,
    val players: Int = 0,
    val server_time: Long = 0,
)

@Serializable
data class KickReq(val host_token: String, val client_id: String)

@Serializable
data class BlacklistEntryReq(
    val target_client_id: String,
    val nickname: String? = null,
    val reason: String? = null,
)

@Serializable
data class RoomBanReq(val host_token: String, val target_client_id: String, val nickname: String? = null)

@Serializable
data class BlacklistEntry(
    val target_client_id: String,
    val nickname: String? = null,
    val reason: String? = null,
    val created_at: Long = 0,
)

@Serializable
data class BlacklistResp(val entries: List<BlacklistEntry> = emptyList())

enum class LobbyErrorKind { Network, Agreement, NotFound, Password, Full, Banned, Server, Unknown }

class LobbyException(
    val kind: LobbyErrorKind,
    message: String,
    val status: Int = 0,
) : Exception(message)

enum class LinkMode { P2P, Relay, Connected, Connecting, Offline }


// ─────────────────────────────────────────────────────────────
// 好友系统（仅微软正版账号可用；离线用户不支持注册）
// ─────────────────────────────────────────────────────────────

@Serializable
data class SocialProfile(
    val uid: String,
    val nickname: String,
    val avatar_url: String? = null,
    val online: Boolean = false,
)

@Serializable
data class SocialRegisterReq(val nickname: String, val avatar_url: String? = null, val client_id: String = "")

@Serializable
data class FriendAddReq(val uid: String)

@Serializable
data class FriendRespondReq(val code: String = "", val uid: String = "", val accept: Boolean = true)

@Serializable
data class SearchResp(val me: String, val results: List<SocialProfile> = emptyList())

@Serializable
data class FriendsResp(val me: String, val friends: List<SocialProfile> = emptyList())

@Serializable
data class InviteInfo(
    val id: Int,
    val room_code: String,
    val room_title: String,
    val from_uid: String,
    val from_name: String,
)

@Serializable
data class InvitesResp(val invites: List<InviteInfo> = emptyList())

@Serializable
data class FriendRespondResp(val ok: Boolean = true, val room_code: String? = null)
