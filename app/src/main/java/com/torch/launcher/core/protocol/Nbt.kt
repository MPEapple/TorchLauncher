package com.torch.launcher.core.protocol

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.IOException
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream

sealed class Tag(val type: Int) {

    object End : Tag(0)

    data class ByteTag(val value: Byte) : Tag(1)
    data class ShortTag(val value: Short) : Tag(2)
    data class IntTag(val value: Int) : Tag(3)
    data class LongTag(val value: Long) : Tag(4)
    data class FloatTag(val value: Float) : Tag(5)
    data class DoubleTag(val value: Double) : Tag(6)
    data class ByteArrayTag(val value: ByteArray) : Tag(7) {
        override fun equals(other: Any?) = other is ByteArrayTag && value.contentEquals(other.value)
        override fun hashCode() = value.contentHashCode()
    }

    data class StringTag(val value: String) : Tag(8)

    data class ListTag(val elementType: Int, val items: MutableList<Tag>) : Tag(9)

    data class CompoundTag(val entries: LinkedHashMap<String, Tag> = LinkedHashMap()) : Tag(10) {
        operator fun get(key: String): Tag? = entries[key]
        operator fun set(key: String, tag: Tag) { entries[key] = tag }

        fun int(key: String, def: Int = 0): Int = (entries[key] as? IntTag)?.value ?: def
        fun long(key: String, def: Long = 0): Long = (entries[key] as? LongTag)?.value ?: def
        fun string(key: String, def: String = ""): String = (entries[key] as? StringTag)?.value ?: def
        fun compound(key: String): CompoundTag? = entries[key] as? CompoundTag
        fun list(key: String): ListTag? = entries[key] as? ListTag
    }

    data class IntArrayTag(val value: IntArray) : Tag(11) {
        override fun equals(other: Any?) = other is IntArrayTag && value.contentEquals(other.value)
        override fun hashCode() = value.contentHashCode()
    }

    data class LongArrayTag(val value: LongArray) : Tag(12) {
        override fun equals(other: Any?) = other is LongArrayTag && value.contentEquals(other.value)
        override fun hashCode() = value.contentHashCode()
    }
}

object Nbt {

    fun readRoot(file: File): Pair<String, Tag.CompoundTag> =
        file.inputStream().use { raw ->

            val peek = raw.read()
            val second = raw.read()
            val stream = if (peek == GZIP_MAGIC_1 && second == GZIP_MAGIC_2) {
                GZIPInputStream(ByteArrayInputStream(byteArrayOf(peek.toByte(), second.toByte()) + raw.readBytes()))
            } else {
                ByteArrayInputStream(byteArrayOf(peek.toByte(), second.toByte()) + raw.readBytes())
            }
            DataInputStream(stream).use { din ->
                val type = din.readByte().toInt()
                if (type != 10) throw IOException("根标签不是 Compound，实际 $type")
                val name = din.readUTFCompat()
                name to readCompoundPayload(din)
            }
        }

    fun read(bytes: ByteArray): Tag.CompoundTag {
        DataInputStream(ByteArrayInputStream(bytes)).use { din ->
            val type = din.readByte().toInt()
            if (type != 10) throw IOException("根标签不是 Compound")
            din.readUTFCompat()
            return readCompoundPayload(din)
        }
    }

    fun write(root: Tag.CompoundTag, name: String = "", gzip: Boolean = true): ByteArray {
        val bos = ByteArrayOutputStream()
        val target = if (gzip) GZIPOutputStream(bos) else bos
        DataOutputStream(target).use { dout ->
            dout.writeByte(10)
            dout.writeUTFCompat(name)
            writeCompoundPayload(dout, root)
        }
        return bos.toByteArray()
    }

    fun writeTo(file: File, root: Tag.CompoundTag, name: String = "", gzip: Boolean = true) {
        file.parentFile?.mkdirs()
        file.writeBytes(write(root, name, gzip))
    }

    private fun readCompoundPayload(din: DataInputStream): Tag.CompoundTag {
        val map = LinkedHashMap<String, Tag>()
        while (true) {
            val type = din.readByte().toInt()
            if (type == 0) break
            val name = din.readUTFCompat()
            map[name] = readPayload(din, type)
        }
        return Tag.CompoundTag(map)
    }

    private fun readPayload(din: DataInputStream, type: Int): Tag = when (type) {
        1 -> Tag.ByteTag(din.readByte())
        2 -> Tag.ShortTag(din.readShort())
        3 -> Tag.IntTag(din.readInt())
        4 -> Tag.LongTag(din.readLong())
        5 -> Tag.FloatTag(din.readFloat())
        6 -> Tag.DoubleTag(din.readDouble())
        7 -> {
            val len = din.readInt()
            val arr = ByteArray(len)
            din.readFully(arr)
            Tag.ByteArrayTag(arr)
        }
        8 -> Tag.StringTag(din.readUTFCompat())
        9 -> {
            val elemType = din.readByte().toInt()
            val len = din.readInt()
            val items = ArrayList<Tag>(len.coerceAtLeast(0))
            for (i in 0 until len) items.add(readPayload(din, elemType))
            Tag.ListTag(elemType, items)
        }
        10 -> readCompoundPayload(din)
        11 -> {
            val len = din.readInt()
            IntArray(len) { din.readInt() }.let { Tag.IntArrayTag(it) }
        }
        12 -> {
            val len = din.readInt()
            LongArray(len) { din.readLong() }.let { Tag.LongArrayTag(it) }
        }
        else -> throw IOException("未知 TAG 类型 $type")
    }

    private fun writeCompoundPayload(dout: DataOutputStream, tag: Tag.CompoundTag) {
        for ((name, value) in tag.entries) {
            dout.writeByte(value.type)
            dout.writeUTFCompat(name)
            writePayload(dout, value)
        }
        dout.writeByte(0)
    }

    private fun writePayload(dout: DataOutputStream, tag: Tag) {
        when (tag) {
            is Tag.ByteTag -> dout.writeByte(tag.value.toInt())
            is Tag.ShortTag -> dout.writeShort(tag.value.toInt())
            is Tag.IntTag -> dout.writeInt(tag.value)
            is Tag.LongTag -> dout.writeLong(tag.value)
            is Tag.FloatTag -> dout.writeFloat(tag.value)
            is Tag.DoubleTag -> dout.writeDouble(tag.value)
            is Tag.ByteArrayTag -> { dout.writeInt(tag.value.size); dout.write(tag.value) }
            is Tag.StringTag -> dout.writeUTFCompat(tag.value)
            is Tag.ListTag -> {
                dout.writeByte(tag.elementType)
                dout.writeInt(tag.items.size)
                tag.items.forEach { writePayload(dout, it) }
            }
            is Tag.CompoundTag -> writeCompoundPayload(dout, tag)
            is Tag.IntArrayTag -> {
                dout.writeInt(tag.value.size)
                tag.value.forEach { dout.writeInt(it) }
            }
            is Tag.LongArrayTag -> {
                dout.writeInt(tag.value.size)
                tag.value.forEach { dout.writeLong(it) }
            }
            Tag.End -> Unit
        }
    }

    private fun DataInputStream.readUTFCompat(): String {
        val len = readUnsignedShort()
        val bytes = ByteArray(len)
        readFully(bytes)
        return String(bytes, Charsets.UTF_8)
    }

    private fun DataOutputStream.writeUTFCompat(s: String) {
        val bytes = s.toByteArray(Charsets.UTF_8)
        writeShort(bytes.size)
        write(bytes)
    }

    private const val GZIP_MAGIC_1 = 0x1f
    private const val GZIP_MAGIC_2 = 0x8b
}
