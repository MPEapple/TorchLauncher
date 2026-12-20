package com.torch.launcher.core.account

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.util.UUID

class AccountStore(
    private val file: File,
    private val vault: TokenVault,
    private val microsoft: MicrosoftAuth,
    private val authlib: AuthlibAuth,
) {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true; prettyPrint = true }

    @Serializable
    private data class Payload(
        val accounts: List<Account> = emptyList(),
        val selectedId: String? = null,
    )

    private var cache: Payload? = null

    private fun load(): Payload {
        cache?.let { return it }
        val bytes = vault.read(file)
        val p = if (bytes != null) {
            runCatching { json.decodeFromString<Payload>(bytes.toString(Charsets.UTF_8)) }.getOrNull()
        } else null
        return (p ?: Payload()).also { cache = it }
    }

    private fun save(p: Payload) {
        cache = p
        vault.write(file, json.encodeToString(Payload.serializer(), p).toByteArray())
    }

    fun accounts(): List<Account> = load().accounts

    fun selected(): Account? {
        val p = load()
        return p.accounts.firstOrNull { it.id == p.selectedId } ?: p.accounts.firstOrNull()
    }

    fun select(id: String) {
        val p = load()
        if (p.accounts.none { it.id == id }) return
        save(p.copy(selectedId = id))
    }

    fun upsert(account: Account) {
        val p = load()
        val list = p.accounts.toMutableList()
        val index = list.indexOfFirst { it.id == account.id && it.type == account.type }
        if (index >= 0) list[index] = account else list.add(account)
        save(p.copy(accounts = list, selectedId = p.selectedId ?: account.id))
    }

    fun remove(id: String) {
        val p = load()
        val list = p.accounts.filterNot { it.id == id }
        val nextSel = if (p.selectedId == id) list.firstOrNull()?.id else p.selectedId
        save(Payload(list, nextSel))
    }

    fun addOffline(name: String): Account {
        val uuid = OfflineUuid.of(name)
        val account = Account(
            id = uuid,
            name = name,
            uuid = uuid,
            type = Account.Type.Offline,
            avatarUrl = Skins.avatar(uuid),
        )
        upsert(account)
        return account
    }

    suspend fun ensureFresh(account: Account): Account? = withContext(Dispatchers.IO) {
        if (!account.isOnline || !account.needsRefresh) return@withContext account
        val refreshed = when (account.type) {
            Account.Type.Microsoft -> microsoft.refresh(account.refreshToken)
            Account.Type.Authlib -> authlib.refresh(account)
            Account.Type.Offline -> account
        }
        if (refreshed != null) upsert(refreshed)
        refreshed
    }

    fun newClientToken(): String = UUID.randomUUID().toString()
}
