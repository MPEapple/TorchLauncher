package com.torch.launcher.core.network

import com.torch.launcher.core.CoreMessages
import com.torch.launcher.core.Defaults
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

class TorchHttp(
    private val client: OkHttpClient = defaultClient(),
) {
    suspend fun getString(url: String): String = withContext(Dispatchers.IO) {
        openStream(url).use { it.readBytes().toString(Charsets.UTF_8) }
    }

    suspend fun openStream(url: String): InputStream = withContext(Dispatchers.IO) {
        val req = Request.Builder().url(url).header("User-Agent", UA).build()
        val resp = client.newCall(req).execute()
        if (!resp.isSuccessful) {
            resp.close()
            throw IOException("HTTP ${resp.code} @ $url")
        }
        resp.body?.byteStream() ?: throw IOException(CoreMessages.emptyBody(url))
    }

    suspend fun postForm(url: String, body: String): String = withContext(Dispatchers.IO) {
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", UA)
            .header("Content-Type", "application/x-www-form-urlencoded")
            .post(body.toRequestBody(FORM_MEDIA))
            .build()
        execute(req, url)
    }

    suspend fun postJson(url: String, body: String, bearer: String? = null): String = withContext(Dispatchers.IO) {
        val builder = Request.Builder()
            .url(url)
            .header("User-Agent", UA)
            .header("Content-Type", "application/json")
            .header("Accept", "application/json")
            .post(body.toRequestBody(JSON_MEDIA))
        if (bearer != null) builder.header("Authorization", "Bearer $bearer")
        execute(builder.build(), url)
    }

    suspend fun getWithBearer(url: String, token: String): String = withContext(Dispatchers.IO) {
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", UA)
            .header("Authorization", "Bearer $token")
            .build()
        execute(req, url)
    }

    suspend fun postMultipart(
        url: String,
        bearer: String,
        bytes: ByteArray,
        fileName: String,
        slim: Boolean,
    ): String = withContext(Dispatchers.IO) {
        val body = okhttp3.MultipartBody.Builder()
            .setType(okhttp3.MultipartBody.FORM)
            .addFormDataPart("variant", if (slim) "slim" else "classic")
            .addFormDataPart(
                "file",
                fileName,
                bytes.toRequestBody("image/png".toMediaType()),
            )
            .build()
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", UA)
            .header("Authorization", "Bearer $bearer")
            .post(body)
            .build()
        execute(req, url)
    }

    /**
     * Mojang 官方换肤：PUT /minecraft/profile/skin
     * multipart 字段：model=slim|classic, file=PNG。需正版 accessToken。
     */
    suspend fun uploadSkinToMojang(
        url: String,
        bearer: String,
        png: ByteArray,
        slim: Boolean,
    ): String = withContext(Dispatchers.IO) {
        val body = okhttp3.MultipartBody.Builder()
            .setType(okhttp3.MultipartBody.FORM)
            .addFormDataPart("model", if (slim) "slim" else "classic")
            .addFormDataPart(
                "file",
                "skin.png",
                png.toRequestBody("image/png".toMediaType()),
            )
            .build()
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", UA)
            .header("Authorization", "Bearer $bearer")
            .put(body)
            .build()
        execute(req, url)
    }

    private fun execute(req: Request, url: String): String {
        client.newCall(req).execute().use { resp ->
            val text = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {

                throw IOException("HTTP ${resp.code} @ $url :: $text")
            }
            return text
        }
    }

    suspend fun <T> withMirrorFallback(block: suspend (Mirror) -> T): T {
        var last: Throwable? = null
        for (m in Mirror.fallbackOrder) {
            try {
                return block(m)
            } catch (t: Throwable) {
                last = t
            }
        }
        throw last ?: IOException(CoreMessages.ALL_MIRRORS_FAILED)
    }

    companion object {
        private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()
        private val FORM_MEDIA = "application/x-www-form-urlencoded".toMediaType()
        const val UA = "TorchLauncher/0.2 (Android)"
        fun defaultClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .callTimeout(120, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .build()
    }
}
