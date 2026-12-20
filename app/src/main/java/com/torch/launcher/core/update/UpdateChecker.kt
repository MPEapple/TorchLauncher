package com.torch.launcher.core.update

import com.torch.launcher.core.network.TorchHttp
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

class UpdateChecker(private val http: TorchHttp) {

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    data class Release(
        val version: String,
        val title: String,
        val notes: String,
        val downloadUrl: String?,
        val size: Long,
        val publishedAt: String,
    )

    data class Notice(
        val id: String,
        val title: String,
        val body: String,
        val level: String = "info",
        val url: String? = null,
    )

    suspend fun check(currentVersion: String, channel: String = "stable"): Release? {
        val text = runCatching { http.getString("$RELEASES?per_page=10") }.getOrNull() ?: return null
        val arr = runCatching { json.parseToJsonElement(text).jsonArray }.getOrNull() ?: return null

        val candidates = arr.mapNotNull { el ->
            val o = runCatching { el.jsonObject }.getOrNull() ?: return@mapNotNull null
            val tag = o["tag_name"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
            val pre = o["prerelease"]?.jsonPrimitive?.contentOrNull == "true"
            if (channel == "stable" && pre) return@mapNotNull null

            val asset = o["assets"]?.jsonArray?.firstOrNull {
                it.jsonObject["name"]?.jsonPrimitive?.contentOrNull?.endsWith(".apk") == true
            }?.jsonObject

            Release(
                version = tag.removePrefix("v"),
                title = o["name"]?.jsonPrimitive?.contentOrNull ?: tag,
                notes = o["body"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                downloadUrl = asset?.get("browser_download_url")?.jsonPrimitive?.contentOrNull,
                size = asset?.get("size")?.jsonPrimitive?.contentOrNull?.toLongOrNull() ?: 0,
                publishedAt = o["published_at"]?.jsonPrimitive?.contentOrNull.orEmpty(),
            )
        }

        return candidates.firstOrNull { compare(it.version, currentVersion) > 0 }
    }

    suspend fun notices(): List<Notice> {
        val text = runCatching { http.getString(NOTICE_URL) }.getOrNull() ?: return emptyList()
        val arr = runCatching { json.parseToJsonElement(text).jsonArray }.getOrNull() ?: return emptyList()
        return arr.mapNotNull { el ->
            val o = runCatching { el.jsonObject }.getOrNull() ?: return@mapNotNull null
            Notice(
                id = o["id"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null,
                title = o["title"]?.jsonPrimitive?.contentOrNull ?: "",
                body = o["body"]?.jsonPrimitive?.contentOrNull ?: "",
                level = o["level"]?.jsonPrimitive?.contentOrNull ?: "info",
                url = o["url"]?.jsonPrimitive?.contentOrNull,
            )
        }
    }

    fun compare(a: String, b: String): Int {
        fun parts(s: String) = s.removePrefix("v").split(Regex("[^0-9]+"))
            .filter { it.isNotEmpty() }.mapNotNull { it.toIntOrNull() }
        val x = parts(a)
        val y = parts(b)
        for (i in 0 until maxOf(x.size, y.size)) {
            val xi = x.getOrNull(i) ?: 0
            val yi = y.getOrNull(i) ?: 0
            if (xi != yi) return xi.compareTo(yi)
        }
        return 0
    }

    companion object {

        private const val RELEASES = "https://api.github.com/repos/57678989/TorchLauncher/releases"
        private const val NOTICE_URL =
            "https://raw.githubusercontent.com/57678989/TorchLauncher/main/notice.json"
    }
}
