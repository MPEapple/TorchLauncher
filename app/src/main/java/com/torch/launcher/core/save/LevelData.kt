package com.torch.launcher.core.save

import com.torch.launcher.core.protocol.Nbt
import com.torch.launcher.core.protocol.Tag
import java.io.File

object LevelData {

    data class Info(
        val levelName: String,
        val versionName: String,
        val gameModeText: String,
        val hardcore: Boolean,
        val seed: Long,
        val lastPlayed: Long,
    )

    fun read(worldDir: File): Info? {
        val file = File(worldDir, "level.dat")
        if (!file.isFile) return null
        return runCatching {
            val (_, root) = Nbt.readRoot(file)
            val data = root.entries["Data"] as? Tag.CompoundTag ?: return null
            val version = data.entries["Version"] as? Tag.CompoundTag
            Info(
                levelName = data.string("LevelName"),
                versionName = version?.string("Name").orEmpty().ifBlank { "?" },
                gameModeText = modeText(data.int("GameType")),
                hardcore = (data.entries["hardcore"] as? Tag.ByteTag)?.value == 1.toByte(),
                seed = data.long("RandomSeed"),
                lastPlayed = data.long("LastPlayed"),
            )
        }.getOrNull()
    }

    private fun modeText(type: Int): String = when (type) {
        0 -> "生存"
        1 -> "创造"
        2 -> "冒险"
        3 -> "旁观"
        else -> "未知"
    }

    private fun Tag.CompoundTag.string(key: String): String =
        (entries[key] as? Tag.StringTag)?.value.orEmpty()

    private fun Tag.CompoundTag.int(key: String): Int =
        when (val t = entries[key]) {
            is Tag.IntTag -> t.value
            is Tag.ByteTag -> t.value.toInt()
            is Tag.ShortTag -> t.value.toInt()
            is Tag.LongTag -> t.value.toInt()
            else -> 0
        }

    private fun Tag.CompoundTag.long(key: String): Long =
        when (val t = entries[key]) {
            is Tag.LongTag -> t.value
            is Tag.IntTag -> t.value.toLong()
            is Tag.ByteTag -> t.value.toLong()
            else -> 0L
        }
}
