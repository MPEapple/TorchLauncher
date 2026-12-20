package com.torch.launcher.core.terracotta

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * 陶瓦 HTTP IPC 客户端：经 localhost HTTP 与独立陶瓦进程交互（AGPL 例外条款条件②）。
 *
 * 端点（读自 burningtnt/Terracotta src/server/states.rs + api.rs）：
 * - GET /state/          → 当前状态 JSON
 * - GET /state/ide       → 重置为等待
 * - GET /state/scanning?room=&player=  → 房主建房（room 传派生的陶瓦邀请码）
 * - GET /state/guesting?room=&player=  → 访客加入（200=接受，400=码非法）
 * - GET /meta            → 元数据
 *
 * 不吞异常：网络/HTTP 错误抛 [IOException]，由上层决定提示。
 */
class TerracottaClient(
    private val baseUrl: String,
    private val http: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(3, TimeUnit.SECONDS)
        .readTimeout(5, TimeUnit.SECONDS)
        .build(),
) {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    /** 陶瓦状态（只解析本应用关心的字段）。 */
    data class State(
        val state: String,
        val index: Long = 0,
        val room: String? = null,
        val url: String? = null,
        val difficulty: String? = null,
        val type: Int? = null,
    )

    @Serializable
    private data class StateJson(
        val state: String,
        val index: Long = 0,
        val room: String? = null,
        val url: String? = null,
        val difficulty: String? = null,
        val type: Int? = null,
    )

    /** 查询当前状态。 */
    fun state(): State {
        val text = get("/state/")
        val j = json.decodeFromString<StateJson>(text)
        return State(j.state, j.index, j.room, j.url, j.difficulty, j.type)
    }

    /** 房主建房：room 为派生出的陶瓦邀请码。 */
    fun host(roomCode: String, player: String? = null) {
        val q = buildList {
            add("room=${enc(roomCode)}")
            player?.let { add("player=${enc(it)}") }
        }.joinToString("&")
        get("/state/scanning?$q")
    }

    /** 访客加入：room 为派生出的陶瓦邀请码。返回是否成功加入（true=200）。 */
    fun join(roomCode: String, player: String? = null): Boolean {
        val q = buildList {
            add("room=${enc(roomCode)}")
            player?.let { add("player=${enc(it)}") }
        }.joinToString("&")
        return try {
            get("/state/guesting?$q")
            true
        } catch (e: HttpError) {
            if (e.code == 400) false else throw e
        }
    }

    /** 重置为等待状态。 */
    fun reset() { get("/state/ide") }

    /** 元数据。 */
    fun meta(): String = get("/meta")

    /** 触发和平退出（清理进程）。 */
    fun shutdown() { runCatching { get("/panic?peaceful=true") } }

    private fun get(path: String): String {
        val req = Request.Builder().url(baseUrl.trimEnd('/') + path).get().build()
        http.newCall(req).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) throw HttpError(resp.code, body)
            return body
        }
    }

    private fun enc(s: String): String = java.net.URLEncoder.encode(s, "UTF-8")

    class HttpError(val code: Int, body: String) : IOException("陶瓦 HTTP $code: $body")
}
