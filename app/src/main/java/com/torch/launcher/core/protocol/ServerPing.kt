package com.torch.launcher.core.protocol

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.net.InetSocketAddress
import java.net.Socket

object ServerPing {

    data class Status(
        val versionName: String = "",
        val protocol: Int = 0,
        val online: Int = 0,
        val max: Int = 0,
        val motd: String = "",
        val favicon: String? = null,
        val latencyMs: Long = 0,
        val players: List<String> = emptyList(),
        val error: String? = null,
    ) {
        val online_: Boolean get() = error == null
    }

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    suspend fun query(host: String, port: Int, timeoutMs: Int = DEFAULT_TIMEOUT): Status =
        withContext(Dispatchers.IO) {
            val started = System.currentTimeMillis()
            var socket: Socket? = null
            try {
                socket = Socket().apply {
                    tcpNoDelay = true
                    connect(InetSocketAddress(host, port), timeoutMs)
                    soTimeout = timeoutMs
                }

                val out = DataOutputStream(socket.getOutputStream())

                val handshake = ByteArrayOutputStream()
                VarInt.write(handshake, 0x00)
                VarInt.write(handshake, PROTOCOL_ANY)
                Wire.writeString(handshake, host)
                Wire.writeUnsignedShort(handshake, port)
                VarInt.write(handshake, NEXT_STATE_STATUS)

                val frame = ByteArrayOutputStream()
                VarInt.write(frame, handshake.size())
                frame.write(handshake.toByteArray())
                out.write(frame.toByteArray())

                out.write(VarInt.encode(0x01))
                out.writeByte(0x00)
                out.flush()

                val din = DataInputStream(socket.getInputStream())
                val packetLen = VarInt.read(din)
                if (packetLen <= 0) return@withContext Status(error = "空响应")

                val packetId = VarInt.read(din)
                if (packetId != 0x00) return@withContext Status(error = "非状态包 $packetId")

                val body = Wire.readString(din, MAX_JSON)
                val root = json.parseToJsonElement(body).jsonObject
                parse(root, System.currentTimeMillis() - started)
            } catch (t: Throwable) {
                Status(error = t.message ?: t.javaClass.simpleName)
            } finally {
                runCatching { socket?.close() }
            }
        }

    private fun parse(root: JsonObject, latency: Long): Status {
        val version = root["version"]?.jsonObject
        val players = root["players"]?.jsonObject
        val sample = players?.get("sample")?.jsonArray

        return Status(
            versionName = version?.get("name")?.jsonPrimitive?.contentOrNull ?: "",
            protocol = version?.get("protocol")?.jsonPrimitive?.intOrNull ?: 0,
            online = players?.get("online")?.jsonPrimitive?.intOrNull ?: 0,
            max = players?.get("max")?.jsonPrimitive?.intOrNull ?: 0,
            motd = flattenMotd(root["description"]),
            favicon = root["favicon"]?.jsonPrimitive?.contentOrNull,
            latencyMs = latency,
            players = sample?.mapNotNull {
                runCatching { it.jsonObject["name"]?.jsonPrimitive?.contentOrNull }.getOrNull()
            } ?: emptyList(),
        )
    }

    private fun flattenMotd(el: kotlinx.serialization.json.JsonElement?): String {
        if (el == null) return ""
        return runCatching {
            when {
                el is kotlinx.serialization.json.JsonPrimitive -> el.content
                el is JsonObject -> {
                    val sb = StringBuilder()
                    el["text"]?.jsonPrimitive?.contentOrNull?.let { sb.append(it) }
                    el["extra"]?.jsonArray?.forEach { sb.append(flattenMotd(it)) }
                    sb.toString()
                }
                else -> ""
            }
        }.getOrDefault("")
    }

    private const val PROTOCOL_ANY = -1
    private const val NEXT_STATE_STATUS = 1
    private const val MAX_JSON = 32767
    private const val DEFAULT_TIMEOUT = 3000
}

private fun ByteArrayOutputStream.size(): Int = this.toByteArray().size
