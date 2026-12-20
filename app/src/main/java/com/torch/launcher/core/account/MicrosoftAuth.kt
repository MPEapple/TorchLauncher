package com.torch.launcher.core.account

import com.torch.launcher.core.network.TorchHttp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.util.concurrent.TimeUnit

class MicrosoftAuth(private val http: TorchHttp) {

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    data class DeviceCode(
        val deviceCode: String,
        val userCode: String,
        val verificationUri: String,
        val expiresIn: Int,
        val interval: Int,
    )

    sealed interface Progress {

        data class AwaitingUser(val code: DeviceCode) : Progress

        data class Polling(val attempt: Int) : Progress
        data class Done(val account: Account) : Progress
        data class Failed(val stage: Stage, val reason: String) : Progress
    }

    enum class Stage { DeviceCode, Token, XboxLive, Xsts, Minecraft, Profile }

    fun login(): Flow<Progress> = flow {
        val code = runCatching { requestDeviceCode() }.getOrElse {
            emit(Progress.Failed(Stage.DeviceCode, it.message ?: "设备码申请失败"))
            return@flow
        }
        emit(Progress.AwaitingUser(code))

        val deadline = System.currentTimeMillis() + code.expiresIn * 1000L
        var attempt = 0
        var interval = code.interval.coerceAtLeast(MIN_INTERVAL)

        while (System.currentTimeMillis() < deadline) {
            delay(interval * 1000L)
            attempt++
            emit(Progress.Polling(attempt))

            val token = pollToken(code.deviceCode)
            when (token.state) {
                TokenState.Pending -> continue
                TokenState.SlowDown -> { interval += SLOW_STEP; continue }
                TokenState.Expired -> {
                    emit(Progress.Failed(Stage.Token, "设备码已过期，请重试"))
                    return@flow
                }
                TokenState.Denied -> {
                    emit(Progress.Failed(Stage.Token, "用户取消授权"))
                    return@flow
                }
                TokenState.Ok -> {
                    val access = token.accessToken
                    if (access.isNullOrBlank()) {
                        emit(Progress.Failed(Stage.Token, "令牌为空，请重新登录"))
                        return@flow
                    }
                    val account = chain(access, token.refreshToken ?: "")
                    if (account == null) {
                        emit(Progress.Failed(Stage.Profile, "换取 Minecraft 档案失败"))
                    } else {
                        emit(Progress.Done(account))
                    }
                    return@flow
                }
            }
        }
        emit(Progress.Failed(Stage.Token, "授权超时"))
    }.flowOn(Dispatchers.IO)

    suspend fun refresh(refreshToken: String): Account? {
        if (refreshToken.isBlank()) return null
        val body = form(
            "client_id" to CLIENT_ID,
            "grant_type" to "refresh_token",
            "refresh_token" to refreshToken,
            "scope" to SCOPE,
        )
        val resp = runCatching {
            http.postForm(TOKEN_URL, body)
        }.getOrNull() ?: return null

        val obj = runCatching { json.parseToJsonElement(resp).jsonObject }.getOrNull() ?: return null
        val access = obj["access_token"]?.jsonPrimitive?.contentOrNull ?: return null
        val newRefresh = obj["refresh_token"]?.jsonPrimitive?.contentOrNull ?: refreshToken
        return chain(access, newRefresh)
    }

    private suspend fun requestDeviceCode(): DeviceCode {
        val body = form("client_id" to CLIENT_ID, "scope" to SCOPE)
        val resp = http.postForm(DEVICE_CODE_URL, body)
        val o = json.parseToJsonElement(resp).jsonObject
        return DeviceCode(
            deviceCode = o["device_code"]?.jsonPrimitive?.contentOrNull ?: error("无 device_code"),
            userCode = o["user_code"]?.jsonPrimitive?.contentOrNull ?: error("无 user_code"),
            verificationUri = o["verification_uri"]?.jsonPrimitive?.contentOrNull ?: VERIFY_FALLBACK,
            expiresIn = o["expires_in"]?.jsonPrimitive?.contentOrNull?.toIntOrNull() ?: 900,
            interval = o["interval"]?.jsonPrimitive?.contentOrNull?.toIntOrNull() ?: 5,
        )
    }

    private enum class TokenState { Ok, Pending, SlowDown, Expired, Denied }

    private data class TokenResult(
        val state: TokenState,
        val accessToken: String? = null,
        val refreshToken: String? = null,
    )

    private suspend fun pollToken(deviceCode: String): TokenResult {
        val body = form(
            "client_id" to CLIENT_ID,
            "grant_type" to "urn:ietf:params:oauth:grant-type:device_code",
            "device_code" to deviceCode,
        )
        val resp = runCatching { http.postForm(TOKEN_URL, body) }.getOrNull()
            ?: return TokenResult(TokenState.Pending)

        val o = runCatching { json.parseToJsonElement(resp).jsonObject }.getOrNull()
            ?: return TokenResult(TokenState.Pending)

        val access = o["access_token"]?.jsonPrimitive?.contentOrNull
        if (access != null) {
            return TokenResult(
                TokenState.Ok,
                access,
                o["refresh_token"]?.jsonPrimitive?.contentOrNull,
            )
        }
        return when (o["error"]?.jsonPrimitive?.contentOrNull) {
            "authorization_pending" -> TokenResult(TokenState.Pending)
            "slow_down" -> TokenResult(TokenState.SlowDown)
            "expired_token" -> TokenResult(TokenState.Expired)
            "authorization_declined" -> TokenResult(TokenState.Denied)
            else -> TokenResult(TokenState.Pending)
        }
    }

    private suspend fun chain(msAccess: String, refresh: String): Account? {

        val xblBody = buildJsonObject {
            put("Properties", buildJsonObject {
                put("AuthMethod", "RPS")
                put("SiteName", "user.auth.xboxlive.com")
                put("RpsTicket", "d=$msAccess")
            })
            put("RelyingParty", "http://auth.xboxlive.com")
            put("TokenType", "JWT")
        }
        val xblResp = http.postJson(XBL_URL, xblBody.toString())
        val xbl = json.parseToJsonElement(xblResp).jsonObject
        val xblToken = xbl["Token"]?.jsonPrimitive?.contentOrNull ?: return null
        val uhs = xbl["DisplayClaims"]?.jsonObject
            ?.get("xui")?.jsonArray?.firstOrNull()?.jsonObject
            ?.get("uhs")?.jsonPrimitive?.contentOrNull ?: return null

        val xstsBody = buildJsonObject {
            put("Properties", buildJsonObject {
                put("SandboxId", "RETAIL")
                put("UserTokens", kotlinx.serialization.json.JsonArray(
                    listOf(kotlinx.serialization.json.JsonPrimitive(xblToken))
                ))
            })
            put("RelyingParty", "rp://api.minecraftservices.com/")
            put("TokenType", "JWT")
        }
        val xstsResp = http.postJson(XSTS_URL, xstsBody.toString())
        val xsts = json.parseToJsonElement(xstsResp).jsonObject
        val xstsToken = xsts["Token"]?.jsonPrimitive?.contentOrNull ?: return null

        val mcBody = buildJsonObject {
            put("identityToken", "XBL3.0 x=$uhs;$xstsToken")
        }
        val mcResp = http.postJson(MC_LOGIN_URL, mcBody.toString())
        val mc = json.parseToJsonElement(mcResp).jsonObject
        val mcToken = mc["access_token"]?.jsonPrimitive?.contentOrNull ?: return null
        val expiresIn = mc["expires_in"]?.jsonPrimitive?.contentOrNull?.toLongOrNull() ?: 86400L

        val profileResp = runCatching { http.getWithBearer(PROFILE_URL, mcToken) }.getOrNull() ?: return null
        val profile = json.parseToJsonElement(profileResp).jsonObject
        val uuid = profile["id"]?.jsonPrimitive?.contentOrNull ?: return null
        val name = profile["name"]?.jsonPrimitive?.contentOrNull ?: return null

        val skinUrl = runCatching {
            profile["skins"]?.jsonArray?.firstOrNull()?.jsonObject
                ?.get("url")?.jsonPrimitive?.contentOrNull
        }.getOrNull()

        return Account(
            id = uuid,
            name = name,
            uuid = uuid,
            type = Account.Type.Microsoft,
            accessToken = mcToken,
            refreshToken = refresh,

            expiresAt = System.currentTimeMillis() + TimeUnit.SECONDS.toMillis(expiresIn) - EARLY_REFRESH,
            skinModel = if (Skins.isSlim(skinUrl)) "slim" else "classic",
            avatarUrl = Skins.avatar(uuid),
        )
    }

    /** 正版账号换肤：把 PNG 上传到 Mojang 官方 profile。返回是否成功。 */
    suspend fun uploadSkin(accessToken: String, png: ByteArray, slim: Boolean): Boolean {
        if (accessToken.isBlank()) return false
        return try {
            http.uploadSkinToMojang("$PROFILE_URL/skin", accessToken, png, slim)
            true
        } catch (t: Throwable) {
            false
        }
    }

    private fun form(vararg pairs: Pair<String, String>): String =
        pairs.joinToString("&") { (k, v) ->
            "$k=${java.net.URLEncoder.encode(v, "UTF-8")}"
        }

    companion object {

        private const val CLIENT_ID = "00000000402b5328"
        private const val SCOPE = "XboxLive.signin offline_access"
        private const val DEVICE_CODE_URL =
            "https://login.microsoftonline.com/consumers/oauth2/v2.0/devicecode"
        private const val TOKEN_URL =
            "https://login.microsoftonline.com/consumers/oauth2/v2.0/token"
        private const val XBL_URL = "https://user.auth.xboxlive.com/user/authenticate"
        private const val XSTS_URL = "https://xsts.auth.xboxlive.com/xsts/authorize"
        private const val MC_LOGIN_URL =
            "https://api.minecraftservices.com/authentication/login_with_xbox"
        private const val PROFILE_URL = "https://api.minecraftservices.com/minecraft/profile"
        private const val VERIFY_FALLBACK = "https://microsoft.com/link"
        private const val MIN_INTERVAL = 5
        private const val SLOW_STEP = 5
        private const val EARLY_REFRESH = 10 * 60 * 1000L
    }
}
