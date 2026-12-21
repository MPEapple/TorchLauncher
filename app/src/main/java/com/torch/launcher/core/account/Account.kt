package com.torch.launcher.core.account

import java.security.MessageDigest
import kotlinx.serialization.Serializable

@Serializable
data class Account(
    val id: String,
    val name: String,
    val uuid: String,
    val type: Type,

    val accessToken: String = "",
    val refreshToken: String = "",

    val expiresAt: Long = 0,

    val authServer: String = "",

    val skinModel: String = "classic",
    val avatarUrl: String = "",
) {
    enum class Type { Microsoft, Authlib, Offline }

    val isExpired: Boolean get() = expiresAt in 1 until System.currentTimeMillis()
    val isOnline: Boolean get() = type != Type.Offline
    val needsRefresh: Boolean get() = isOnline && (accessToken.isBlank() || isExpired)

    val uuidDashed: String get() = if (uuid.contains('-')) uuid else insertDashes(uuid)

    private fun insertDashes(s: String): String {
        if (s.length != 32) return s
        return buildString(36) {
            append(s, 0, 8).append('-')
            append(s, 8, 12).append('-')
            append(s, 12, 16).append('-')
            append(s, 16, 20).append('-')
            append(s, 20, 32)
        }
    }
}

object OfflineUuid {

    fun of(name: String): String {
        val md = MessageDigest.getInstance("MD5")
        val digest = md.digest("$PREFIX$name".toByteArray(Charsets.UTF_8))
        digest[6] = ((digest[6].toInt() and 0x0F) or 0x30).toByte()
        digest[8] = ((digest[8].toInt() and 0x3F) or 0x80).toByte()
        return buildString(36) {
            digest.forEachIndexed { i, b ->
                if (i == 4 || i == 6 || i == 8 || i == 10) append('-')
                append("%02x".format(b))
            }
        }
    }

    private const val PREFIX = "OfflinePlayer:"
}

object Skins {

    fun avatar(uuid: String, size: Int = 64): String =
        "https://crafatar.com/avatars/$uuid?size=$size&overlay"

    fun isSlim(skinUrl: String?): Boolean =
        skinUrl?.contains("slim", true) == true
}
