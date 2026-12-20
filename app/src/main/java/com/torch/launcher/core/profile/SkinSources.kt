package com.torch.launcher.core.profile

import com.torch.launcher.core.AppJson
import com.torch.launcher.core.network.TorchHttp
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.io.IOException

object SkinSources {

    data class Site(val id: String, val label: String, val baseUrl: String)

    data class Result(val skinUrl: String, val siteLabel: String)

    val sites: List<Site> = listOf(
        Site("littleskin", "LittleSkin", "https://littleskin.cn"),
        Site("blessing", "BlessingSkin", "https://skin.prinzeugen.net"),
        Site("celestia", "Celestia", "https://skin.mcstaralliance.com"),
        Site("jingqing", "繁星若尘", "https://skin.jingqingg.com"),
    )

    private val json = AppJson

    suspend fun resolve(http: TorchHttp, site: Site, name: String): Result {
        val clean = validate(name)
        val text = http.getString("${site.baseUrl}/csl/$clean.json")
        val obj = runCatching { json.parseToJsonElement(text) as? JsonObject }
            .getOrNull() ?: throw IOException("${site.label} 返回异常")
        val skins = obj["skins"] as? JsonObject
        val hash = (skins?.get("default") as? JsonPrimitive)?.content
        if (hash.isNullOrBlank()) throw IOException("${site.label} 没有找到玩家 $clean 的皮肤")
        return Result("${site.baseUrl}/skin/$clean.png", site.label)
    }

    suspend fun resolveAny(http: TorchHttp, name: String): Result {
        var last: Throwable? = null
        for (site in sites) {
            val attempt = runCatching { resolve(http, site, name) }
            if (attempt.isSuccess) return attempt.getOrThrow()
            last = attempt.exceptionOrNull()
        }
        throw last ?: IOException("未找到皮肤")
    }

    private fun validate(name: String): String {
        val clean = name.trim()
        if (clean.isEmpty()) throw IOException("请输入玩家名")
        if (!clean.matches(Regex("[A-Za-z0-9_]{1,16}"))) throw IOException("玩家名只能包含字母、数字和下划线（1-16 位）")
        return clean
    }
}
