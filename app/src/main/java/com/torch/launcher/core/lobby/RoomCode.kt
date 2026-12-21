package com.torch.launcher.core.lobby

object RoomCode {
    // 去掉 I/O/0/1，手抄和口播房间码时不会认错；normalize 统一大小写和分隔符。
    private const val ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
    const val LENGTH = 4
    private val SEPARATORS = charArrayOf(' ', '-', '_')

    fun normalize(raw: String): String = buildString {
        for (ch in raw) {
            if (ch in SEPARATORS) continue
            append(ch.uppercaseChar())
        }
    }

    fun isValid(code: String): Boolean {
        val c = normalize(code)
        if (c.length != LENGTH) return false
        return c.all { it in ALPHABET }
    }

    fun sanitizeInput(raw: String): String = normalize(raw).filter { it in ALPHABET }.take(LENGTH)

    fun looksValid(raw: String): Boolean = isValid(raw)

    fun display(code: String): String {
        val c = normalize(code)
        return if (c.length == LENGTH) "${c.substring(0, 2)} ${c.substring(2)}" else c
    }

    fun hint(raw: String): String? {
        val c = normalize(raw)
        return when {
            c.isEmpty() -> null
            c.length < LENGTH -> "还需输入 ${LENGTH - c.length} 位"
            !isValid(c) -> "房间码只能包含字母和数字"
            else -> null
        }
    }

    fun mask(code: String): String {
        val c = normalize(code)
        return if (c.length < 2) c else "${c.first()}${"*".repeat(c.length - 2)}${c.last()}"
    }
}
