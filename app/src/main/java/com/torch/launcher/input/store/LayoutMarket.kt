package com.torch.launcher.input.store

import com.torch.launcher.core.network.TorchHttp
import com.torch.launcher.input.model.Layout
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

class LayoutMarket(private val http: TorchHttp) {

    enum class Source(val base: String) {
        GitHub("https://raw.githubusercontent.com/FCL-Team/FCL-Controllers-Slim/main/"),
        Mirror("https://cnb.cool/fcl-mirror/FCL-Controllers/-/git/raw/main/"),
    }

    data class Index(
        val id: String,
        val name: String,
        val introduction: String,
        val lang: String,
        val device: List<Int>,
        val categories: List<Int>,
    )

    data class Category(val id: Int, val texts: List<Pair<String, String>>) {
        fun text(locale: String): String =
            texts.firstOrNull { it.first.contains(locale, true) }?.second
                ?: texts.firstOrNull()?.second
                ?: "未分类"
    }

    data class Release(val versionCode: Int, val versionName: String)

    data class Version(
        val author: String,
        val description: String,
        val screenshot: Int,
        val latest: Release?,
        val history: List<Release>,
    )

    suspend fun indexes(source: Source): List<Index> = withContext(Dispatchers.IO) {
        val arr = arr(source.base + "index.json") ?: return@withContext emptyList()
        arr.mapNotNull { el ->
            val o = obj(el) ?: return@mapNotNull null
            Index(
                id = o.str("id").orEmpty(),
                name = o.str("name").orEmpty(),
                introduction = o.str("introduction").orEmpty(),
                lang = o.str("lang").orEmpty(),
                device = o.ints("device"),
                categories = o.ints("categories"),
            )
        }.filter { it.id.isNotBlank() }
    }

    suspend fun categories(source: Source): List<Category> = withContext(Dispatchers.IO) {
        val arr = arr(source.base + "category.json") ?: return@withContext emptyList()
        arr.mapNotNull { el ->
            val o = obj(el) ?: return@mapNotNull null
            val texts = (o["lang"] as? JsonArray)?.mapNotNull { l ->
                val lo = obj(l) ?: return@mapNotNull null
                val text = lo.str("text").orEmpty()
                if (text.isBlank()) null else lo.str("locale").orEmpty() to text
            } ?: emptyList()
            Category(o.str("id")?.toIntOrNull() ?: 0, texts)
        }.filter { it.id != 0 }
    }

    suspend fun version(source: Source, indexId: String): Version? = withContext(Dispatchers.IO) {
        val o = one(source.base + "repo_json/$indexId/version.json") ?: return@withContext null
        Version(
            author = o.str("author").orEmpty(),
            description = o.str("description").orEmpty(),
            screenshot = o.str("screenshot")?.toIntOrNull() ?: 0,
            latest = (o["latest"] as? JsonObject)?.let { release(it) },
            history = (o["history"] as? JsonArray)?.mapNotNull { (it as? JsonObject)?.let(::release) } ?: emptyList(),
        )
    }

    suspend fun fetch(source: Source, indexId: String, versionCode: Int, name: String): Layout? =
        withContext(Dispatchers.IO) {
            val root = one(source.base + "repo_json/$indexId/versions/$versionCode.json")
                ?: return@withContext null
            if (!FclLayout.looksLikeFcl(root)) return@withContext null
            runCatching { FclLayout.read(name, root) }.getOrNull()
        }

    private suspend fun arr(url: String): JsonArray? {
        val text = runCatching { http.getString(url) }.getOrNull() ?: return null
        return runCatching { json.parseToJsonElement(text) as JsonArray }.getOrNull()
    }

    private suspend fun one(url: String): JsonObject? {
        val text = runCatching { http.getString(url) }.getOrNull() ?: return null
        return runCatching { json.parseToJsonElement(text).jsonObject }.getOrNull()
    }

    private fun obj(el: kotlinx.serialization.json.JsonElement): JsonObject? =
        runCatching { el.jsonObject }.getOrNull()

    private fun release(o: JsonObject) = Release(
        versionCode = o.str("versionCode")?.toIntOrNull() ?: 0,
        versionName = o.str("versionName").orEmpty(),
    )

    private fun JsonObject.str(key: String): String? =
        (this[key] as? kotlinx.serialization.json.JsonPrimitive)?.contentOrNull

    private fun JsonObject.ints(key: String): List<Int> =
        (this[key] as? JsonArray)?.mapNotNull { it.jsonPrimitive.intOrNull } ?: emptyList()

    companion object {
        private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    }
}
