package com.torch.launcher.core.lobby

import com.torch.launcher.core.AppJson
import com.torch.launcher.core.AppGraph
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.util.concurrent.TimeUnit

class LobbyApi(
    private val baseUrl: String,
    private val client: OkHttpClient = defaultClient(),
) {
    private val json = AppJson

    val normalizedBase: String
        get() = baseUrl.trim().trimEnd('/').let { if (it.startsWith("http")) it else "https://$it" }

    suspend fun config(): ServerConfig = get("/api/config")

    suspend fun agreementState(clientId: String): AgreementState =
        get("/api/v1/agreement/current?client_id=$clientId")

    suspend fun acceptAgreement(clientId: String, version: String): OkResp =
        post("/api/v1/agreement/accept", json.encodeToString(AgreementReq(clientId, version)), clientId)

    suspend fun createRoom(req: CreateRoomReq): HostGrant =
        post("/api/v1/rooms", json.encodeToString(req), req.client_id)

    suspend fun listPublic(page: Int = 1): PublicListResp = get("/api/v1/rooms/public?page=$page")

    suspend fun discover(since: Long): PublicListResp = get("/api/v1/rooms/discover?since=$since")

    suspend fun roomDetail(code: String): RoomDetail = get("/api/v1/rooms/$code")

    /** 房主修改房间设置（公开/私密、密码、房名、人数）。 */
    suspend fun updateRoom(code: String, req: RoomUpdateReq): RoomUpdateResp =
        patch("/api/v1/rooms/$code", json.encodeToString(req), null)

    suspend fun joinRoom(req: JoinRoomReq): JoinGrant =
        post("/api/v1/rooms/join", json.encodeToString(req), req.client_id)

    suspend fun heartbeat(code: String, req: HeartbeatReq): HeartbeatResp =
        post("/api/v1/rooms/$code/heartbeat", json.encodeToString(req), null)

    suspend fun closeRoom(code: String, hostToken: String): OkResp =
        post("/api/v1/rooms/$code/close", json.encodeToString(HeartbeatReq(hostToken)), null)

    suspend fun markReady(code: String, clientId: String): OkResp =
        post("/api/v1/rooms/$code/ready", json.encodeToString(ReadyReq(clientId)), null)

    suspend fun startGame(code: String, hostToken: String, hostIp: String, gamePort: Int): OkResp =
        post("/api/v1/rooms/$code/start", json.encodeToString(StartGameReq(hostToken, hostIp, gamePort)), null)

    suspend fun leaveRoom(code: String, clientId: String): OkResp =
        post("/api/v1/rooms/$code/leave", json.encodeToString(ClientIdReq(clientId)), clientId)

    suspend fun kick(code: String, hostToken: String, clientId: String): OkResp =
        post("/api/v1/rooms/$code/kick", json.encodeToString(KickReq(hostToken, clientId)), null)

    suspend fun chatHistory(code: String, afterId: Long): ChatHistoryResp =
        get("/api/v1/rooms/$code/chat?after_id=$afterId")

    suspend fun postChat(code: String, req: ChatPostReq): ChatMessage =
        post("/api/v1/rooms/$code/chat", json.encodeToString(req), req.client_id)

    suspend fun announce(code: String, hostToken: String, content: String): OkResp =
        post("/api/v1/rooms/$code/chat/announce", json.encodeToString(HostActionReq(hostToken, content)), null)

    suspend fun blacklist(clientId: String): BlacklistResp = getWithHeader("/api/v1/blacklist", clientId)

    suspend fun blacklistAdd(clientId: String, target: String, nickname: String? = null, reason: String? = null): OkResp =
        post("/api/v1/blacklist", json.encodeToString(BlacklistEntryReq(target, nickname, reason)), clientId)

    suspend fun blacklistRemove(clientId: String, target: String): OkResp =
        delete("/api/v1/blacklist/$target", clientId)

    suspend fun roomBan(code: String, hostToken: String, target: String, nickname: String? = null): OkResp =
        post("/api/v1/rooms/$code/ban", json.encodeToString(RoomBanReq(hostToken, target, nickname)), null)

    suspend fun roomUnban(code: String, hostToken: String, target: String): OkResp =
        delete("/api/v1/rooms/$code/ban/$target?host_token=$hostToken", null)

    suspend fun roomBans(code: String, hostToken: String): BlacklistResp =
        getWithHeader("/api/v1/rooms/$code/bans?host_token=$hostToken", null)

    // ── 好友系统（仅正版账号；自动携带 X-Identity-Token） ──
    suspend fun socialRegister(nickname: String, avatar: String?, clientId: String): SocialProfile =
        post("/api/v1/social/register", json.encodeToString(SocialRegisterReq(nickname, avatar, clientId)), null)

    suspend fun socialMe(): SocialProfile = get("/api/v1/social/me")

    suspend fun socialTouch(): OkResp = post("/api/v1/social/touch", "{}", null)

    suspend fun socialSearch(q: String): SearchResp = get("/api/v1/social/search?q=$q")

    suspend fun socialFriends(): FriendsResp = get("/api/v1/social/friends")

    suspend fun socialAdd(uid: String): OkResp =
        post("/api/v1/social/friends", json.encodeToString(FriendAddReq(uid)), null)

    suspend fun socialRemove(uid: String): OkResp = delete("/api/v1/social/friends/$uid", null)

    suspend fun socialInvite(code: String, uid: String): OkResp =
        post("/api/v1/social/invite", json.encodeToString(FriendRespondReq(code = code, uid = uid)), null)

    suspend fun socialInvites(): InvitesResp = get("/api/v1/social/invites")

    suspend fun socialRespond(id: Int, accept: Boolean): FriendRespondResp =
        post("/api/v1/social/invites/$id/respond", json.encodeToString(FriendRespondReq(accept = accept)), null)

    suspend fun health(): Map<String, String> = get("/api/health")

    private suspend inline fun <reified T> get(path: String): T = json.decodeFromString<T>(getText(path))

    private suspend inline fun <reified T> getWithHeader(path: String, clientId: String?): T =
        json.decodeFromString<T>(execute(withHeader(Request.Builder().url(base() + path).header("User-Agent", UA), clientId)))

    private suspend inline fun <reified T> delete(path: String, clientId: String?): T =
        json.decodeFromString(execute(withHeader(Request.Builder().url(base() + path).header("User-Agent", UA).delete(), clientId)))

    private suspend inline fun <reified T> patch(path: String, body: String, clientId: String?): T =
        json.decodeFromString(patchRaw(path, body, clientId))

    private suspend fun patchRaw(path: String, body: String, clientId: String?): String =
        withContext(Dispatchers.IO) {
            val builder = Request.Builder()
                .url(base() + path)
                .header("User-Agent", UA)
                .header("Content-Type", "application/json")
                .header("Accept", "application/json")
                .method("PATCH", body.toRequestBody(JSON))
            authenticate(builder, clientId)
            execute(builder.build())
        }

    /** 当前账号的 Minecraft 服务令牌：服务端据此向微软校验出不可伪造的身份。
     *  离线账号无 token，返回 null（服务端降级为低信任身份）。 */
    private fun identityToken(): String? =
        AppGraph.accounts.selected()?.accessToken?.takeIf { it.isNotBlank() }

    /** 给请求注入设备标识 + 身份凭证（天然防破解：身份由服务端校验，客户端无法伪造）。 */
    private fun authenticate(builder: Request.Builder, clientId: String?): Request.Builder {
        if (clientId != null) builder.header("X-Client-Id", clientId)
        identityToken()?.let { builder.header("X-Identity-Token", it) }
        return builder
    }

    private fun withHeader(builder: Request.Builder, clientId: String?): Request =
        authenticate(builder, clientId).build()

    private suspend fun getText(path: String): String = withContext(Dispatchers.IO) {
        val req = authenticate(Request.Builder().url(base() + path).header("User-Agent", UA), null).build()
        execute(req)
    }

    private suspend inline fun <reified T> post(path: String, body: String, clientId: String?): T =
        json.decodeFromString(postRaw(path, body, clientId))

    private suspend fun postRaw(path: String, body: String, clientId: String?): String =
        withContext(Dispatchers.IO) {
            val builder = Request.Builder()
                .url(base() + path)
                .header("User-Agent", UA)
                .header("Content-Type", "application/json")
                .header("Accept", "application/json")
                .post(body.toRequestBody(JSON))
            authenticate(builder, clientId)
            execute(builder.build())
        }

    /** 未配置服务地址时立刻给出可读错误，而不是把请求发到 https:// 。 */
    private fun base(): String {
        val b = normalizedBase
        if (b.isBlank() || b == "https://") {
            throw LobbyException(LobbyErrorKind.Network, "联机服务地址未配置：请在设置里填写大厅服务地址")
        }
        return b
    }

    private fun execute(req: Request): String {
        try {
            client.newCall(req).execute().use { resp ->
                val text = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) throw mapError(resp.code, text)
                return text
            }
        } catch (e: IOException) {
            throw LobbyException(LobbyErrorKind.Network, "无法连接联机服务器：${e.message}")
        }
    }

    private fun mapError(status: Int, text: String): LobbyException {
        val detail = runCatching { json.decodeFromString<ApiError>(text).detail }.getOrNull() ?: text
        val kind = when (status) {
            451 -> LobbyErrorKind.Agreement
            403 -> if (detail.contains("密码")) LobbyErrorKind.Password else LobbyErrorKind.Banned
            404 -> LobbyErrorKind.NotFound
            409 -> LobbyErrorKind.Full
            in 500..599 -> LobbyErrorKind.Server
            else -> LobbyErrorKind.Unknown
        }
        return LobbyException(kind, detail, status)
    }

    companion object {
        private val JSON = "application/json; charset=utf-8".toMediaType()
        private const val UA = "TorchLauncher/0.3 (Lobby)"
        /**
         * 联机协调服务地址。开源包不附带官方服务，默认留空：
         * 之前写的是 https://lobby.torchlauncher.example 这种占位域名，
         * 会把请求真的发到 DNS 上并且永远失败，报错还是“无法连接服务器”，排查成本极高。
         * 需要联机的用户/分支自己填。
         */
        const val DEFAULT_BASE: String = ""

        fun defaultClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .callTimeout(30, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .build()
    }
}
