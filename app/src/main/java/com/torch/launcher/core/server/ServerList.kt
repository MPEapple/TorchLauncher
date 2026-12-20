package com.torch.launcher.core.server

import com.torch.launcher.core.protocol.ServerPing
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.util.UUID

class ServerList(private val file: File) {

    private val json = Json { ignoreUnknownKeys = true; isLenient = true; prettyPrint = true }

    @Serializable
    data class Entry(
        val id: String = UUID.randomUUID().toString(),
        val name: String,
        val host: String,
        val port: Int = 25565,
        val iconBase64: String? = null,
        val favorite: Boolean = false,
    ) {
        val address: String get() = if (port == 25565) host else "$host:$port"
    }

    data class Live(
        val entry: Entry,
        val status: ServerPing.Status,
    )

    private var cache: MutableList<Entry>? = null

    fun all(): List<Entry> {
        cache?.let { return it.toList() }
        val list = if (file.isFile) {
            runCatching { json.decodeFromString<List<Entry>>(file.readText()) }.getOrDefault(emptyList())
        } else emptyList()
        return list.toMutableList().also { cache = it }
    }

    fun add(entry: Entry) {
        val list = all().toMutableList()
        list.add(entry)
        save(list)
    }

    fun update(entry: Entry) {
        val list = all().toMutableList()
        val i = list.indexOfFirst { it.id == entry.id }
        if (i >= 0) list[i] = entry else list.add(entry)
        save(list)
    }

    fun remove(id: String) {
        save(all().filterNot { it.id == id }.toMutableList())
    }

    fun sorted(): List<Entry> = all().sortedByDescending { it.favorite }

    private fun save(list: MutableList<Entry>) {
        cache = list
        file.parentFile?.mkdirs()
        val tmp = File(file.absolutePath + ".tmp")
        tmp.writeText(json.encodeToString(kotlinx.serialization.builtins.ListSerializer(Entry.serializer()), list))
        if (file.exists()) file.delete()
        tmp.renameTo(file)
    }

    suspend fun refreshAll(
        onOne: (Live) -> Unit = {},
    ): List<Live> = withContext(Dispatchers.IO) {
        val entries = sorted()
        val gate = Semaphore(PING_CONCURRENCY)
        coroutineScope {
            entries.map { entry ->
                async {
                    gate.withPermit {
                        val status = ServerPing.query(entry.host, entry.port, PING_TIMEOUT)
                        Live(entry, status).also { onOne(it) }
                    }
                }
            }.awaitAll()
        }
    }

    fun parseAddress(raw: String, fallbackName: String): Entry? {
        val text = raw.trim()
        if (text.isEmpty()) return null
        val host: String
        val port: Int
        if (text.count { it == ':' } == 1) {
            host = text.substringBefore(':')
            port = text.substringAfter(':').toIntOrNull() ?: return null
        } else {
            host = text
            port = 25565
        }
        if (host.isBlank() || port !in 1..65535) return null
        return Entry(name = fallbackName.ifBlank { host }, host = host, port = port)
    }

    companion object {
        private const val PING_CONCURRENCY = 6
        private const val PING_TIMEOUT = 3000
    }
}
