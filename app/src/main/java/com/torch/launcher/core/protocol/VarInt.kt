package com.torch.launcher.core.protocol

import java.io.ByteArrayOutputStream
import java.io.IOException

object VarInt {

    fun write(out: ByteArrayOutputStream, value: Int) {
        var v = value
        while (true) {
            if (v and 0x7F.inv() == 0) {
                out.write(v)
                return
            }
            out.write((v and 0x7F) or 0x80)
            v = v ushr 7
        }
    }

    fun read(input: java.io.InputStream): Int {
        var result = 0
        var shift = 0
        while (true) {
            val b = input.read()
            if (b < 0) throw IOException("VarInt 读到结尾")
            result = result or ((b and 0x7F) shl shift)
            if (b and 0x80 == 0) return result
            shift += 7
            if (shift > 35) throw IOException("VarInt 过长")
        }
    }

    fun writeLong(out: ByteArrayOutputStream, value: Long) {
        var v = value
        while (true) {
            if (v and 0x7FL.inv() == 0L) {
                out.write(v.toInt())
                return
            }
            out.write(((v and 0x7F) or 0x80).toInt())
            v = v ushr 7
        }
    }

    fun readLong(input: java.io.InputStream): Long {
        var result = 0L
        var shift = 0
        while (true) {
            val b = input.read()
            if (b < 0) throw IOException("VarLong 读到结尾")
            result = result or ((b and 0x7F).toLong() shl shift)
            if (b and 0x80 == 0) return result
            shift += 7
            if (shift > 70) throw IOException("VarLong 过长")
        }
    }

    fun size(value: Int): Int {
        var v = value
        var n = 1
        while (v and 0x7F.inv() != 0) {
            v = v ushr 7
            n++
        }
        return n
    }

    fun encode(value: Int): ByteArray {
        val out = ByteArrayOutputStream(5)
        write(out, value)
        return out.toByteArray()
    }
}

object Wire {

    fun writeString(out: ByteArrayOutputStream, s: String) {
        val bytes = s.toByteArray(Charsets.UTF_8)
        VarInt.write(out, bytes.size)
        out.write(bytes)
    }

    fun readString(input: java.io.InputStream, maxBytes: Int = MAX_STRING): String {
        val len = VarInt.read(input)
        if (len < 0 || len > maxBytes) throw IOException("字符串长度非法 $len")
        val buf = ByteArray(len)
        var read = 0
        while (read < len) {
            val n = input.read(buf, read, len - read)
            if (n < 0) throw IOException("字符串读到结尾")
            read += n
        }
        return String(buf, Charsets.UTF_8)
    }

    fun readUnsignedShort(input: java.io.InputStream): Int {
        val a = input.read()
        val b = input.read()
        if (a < 0 || b < 0) throw IOException("short 读到结尾")
        return (a shl 8) or b
    }

    fun writeUnsignedShort(out: ByteArrayOutputStream, v: Int) {
        out.write((v ushr 8) and 0xFF)
        out.write(v and 0xFF)
    }

    fun readLong(input: java.io.InputStream): Long {
        var v = 0L
        for (i in 0 until 8) {
            val b = input.read()
            if (b < 0) throw IOException("long 读到结尾")
            v = (v shl 8) or b.toLong()
        }
        return v
    }

    private const val MAX_STRING = 32767
}
