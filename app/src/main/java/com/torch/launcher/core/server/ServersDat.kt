package com.torch.launcher.core.server

import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.io.File
import java.util.zip.GZIPOutputStream

/**
 * Minecraft 原版 servers.dat 写入器（NBT 格式）。
 *
 * <1.20 没有 --quickPlayMultiplayer，启动后自动进联机房间只能靠 servers.dat：
 * 把房主地址写成列表第一项，游戏进多人游戏时默认选中它。
 *
 * 采用覆盖式写入（只放联机房间一项），不解析旧文件——
 * 手写 NBT 解析器容易出错，宁可少保留旧服务器也不写坏游戏文件。
 */
object ServersDat {
    private const val TAG_END = 0
    private const val TAG_STRING = 8
    private const val TAG_LIST = 9
    private const val TAG_COMPOUND = 10

    /** 把单个房间写进 [gameDir]/servers.dat（覆盖为唯一一项，排第一）。 */
    fun writeMultiplayer(gameDir: File, name: String, host: String, port: Int) {
        val file = File(gameDir, "servers.dat")
        file.parentFile?.mkdirs()
        val address = if (port == 25565) host else "$host:$port"
        val bytes = ByteArrayOutputStream().use { bos ->
            DataOutputStream(bos).use { out ->
                // 根 compound
                out.writeByte(TAG_COMPOUND); out.writeUTF("")
                // servers list（1 项）
                out.writeByte(TAG_LIST); out.writeUTF("servers")
                out.writeByte(TAG_COMPOUND); out.writeInt(1)
                // 单个 server compound
                out.writeByte(TAG_COMPOUND); out.writeShort(0)
                writeString(out, "name", name)
                writeString(out, "ip", address)
                writeString(out, "icon", "")
                out.writeByte(TAG_END) // server compound end
                out.writeByte(TAG_END) // list end
                out.writeByte(TAG_END) // root end
            }
            bos.toByteArray()
        }
        val gz = ByteArrayOutputStream().use { bos ->
            GZIPOutputStream(bos).use { it.write(bytes) }
            bos.toByteArray()
        }
        file.writeBytes(gz)
    }

    private fun writeString(out: DataOutputStream, name: String, value: String) {
        out.writeByte(TAG_STRING)
        out.writeUTF(name)
        out.writeUTF(value)
    }
}
