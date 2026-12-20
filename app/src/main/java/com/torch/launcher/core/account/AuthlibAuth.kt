package com.torch.launcher.core.account

import com.torch.launcher.core.network.TorchHttp
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

class AuthlibAuth(private val http: TorchHttp) {

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    data class ServerInfo(
        val url: String,
        val name: String,
        val skinDomains: List<String>,
    )

    data class LoginResult(
        val account: Account,
        val clientToken: String,
    )

    suspend fun probe(rawUrl: String): ServerInfo {
        val url = normalize(rawUrl)
        val text = http.getString(url)
        val root = json.parseToJsonElement(text).jsonObject

        val meta = (root["meta"] as? JsonObject) ?: root
        val name = meta["serverName"]?.jsonPrimitive?.contentOrNull
            ?: meta["name"]?.jsonPrimitive?.contentOrNull
            ?: url.removePrefix("https://").removePrefix("http://")
        val domains = (root["skinDomains"] as? JsonArray)
            ?.mapNotNull { it.jsonPrimitive.contentOrNull }
            ?: emptyList()
        return ServerInfo(url, name, domains)
    }

    suspend fun login(serverUrl: String, username: String, password: String, clientToken: String): LoginResult {
        val url = normalize(serverUrl)
        val body = buildJsonObject {
            put("username", username)
            put("password", password)
            put("clientToken", clientToken)
            put("agent", buildJsonObject {
                put("name", "Minecraft")
                put("version", 1)
            })
            put("requestUser", false)
        }
        val resp = http.postJson("$url/authserver/authenticate", body.toString())
        val o = json.parseToJsonElement(resp).jsonObject

        val access = o["accessToken"]?.jsonPrimitive?.contentOrNull
            ?: error(o["errorMessage"]?.jsonPrimitive?.contentOrNull ?: "认证失败")
        val newClient = o["clientToken"]?.jsonPrimitive?.contentOrNull ?: clientToken
        val profile = o["selectedProfile"]?.jsonObject
        val uuid = profile?.get("id")?.jsonPrimitive?.contentOrNull ?: error("该账号没有可用角色")
        val name = profile?.get("name")?.jsonPrimitive?.contentOrNull ?: username

        return LoginResult(
            account = Account(
                id = uuid,
                name = name,
                uuid = uuid,
                type = Account.Type.Authlib,
                accessToken = access,
                refreshToken = newClient,

                expiresAt = 0,
                authServer = url,
                avatarUrl = Skins.avatar(uuid),
            ),
            clientToken = newClient,
        )
    }

    suspend fun refresh(account: Account): Account? {
        if (account.authServer.isBlank() || account.accessToken.isBlank()) return null
        val body = buildJsonObject {
            put("accessToken", account.accessToken)
            put("clientToken", account.refreshToken)
        }
        val resp = runCatching {
            http.postJson("${account.authServer}/authserver/refresh", body.toString())
        }.getOrNull() ?: return null

        val o = runCatching { json.parseToJsonElement(resp).jsonObject }.getOrNull() ?: return null
        val access = o["accessToken"]?.jsonPrimitive?.contentOrNull ?: return null
        return account.copy(accessToken = access)
    }

    suspend fun uploadSkin(account: Account, png: ByteArray, slim: Boolean): Boolean {
        if (account.authServer.isBlank()) return false
        val url = "${account.authServer}/api/user/profile/${account.uuidDashed}/skin"
        return runCatching {
            http.postMultipart(url, account.accessToken, png, "skin.png", slim)
            true
        }.getOrDefault(false)
    }

    fun javaAgentArg(injectorJarPath: String, serverUrl: String): String =
        "-javaagent:$injectorJarPath=${normalize(serverUrl)}"

    private fun normalize(raw: String): String {
        var s = raw.trim().trimEnd('/')
        if (!s.startsWith("http://") && !s.startsWith("https://")) s = "https://$s"
        return s
    }
}
