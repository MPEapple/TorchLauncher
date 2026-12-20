package com.torch.launcher.core.account

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.io.File
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

class TokenVault(private val keyAlias: String = DEFAULT_ALIAS) {

    private fun existingKey(alias: String): SecretKey? {
        val store = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        return (store.getEntry(alias, null) as? KeyStore.SecretKeyEntry)?.secretKey
    }

    private fun secretKey(): SecretKey {
        existingKey(keyAlias)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            keyAlias,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)

            .setUserAuthenticationRequired(false)
            .build()
        generator.init(spec)
        return generator.generateKey()
    }

    fun encrypt(plain: ByteArray): ByteArray {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, secretKey())
        val iv = cipher.iv
        val body = cipher.doFinal(plain)

        return byteArrayOf(iv.size.toByte()) + iv + body
    }

    fun decrypt(data: ByteArray): ByteArray? {
        if (data.size < 2) return null
        val ivLen = data[0].toInt()
        if (data.size < 1 + ivLen) return null
        val iv = data.copyOfRange(1, 1 + ivLen)
        val body = data.copyOfRange(1 + ivLen, data.size)
        return tryDecrypt(iv, body, secretKey())
    }

    fun rekey(file: File, oldAlias: String) {
        if (!file.isFile) return
        val oldKey = existingKey(oldAlias) ?: return
        val data = file.readBytes()
        val ivLen = if (data.isEmpty()) return else data[0].toInt()
        if (data.size < 1 + ivLen) return
        val plain = tryDecrypt(data.copyOfRange(1, 1 + ivLen), data.copyOfRange(1 + ivLen, data.size), oldKey)
            ?: return
        write(file, plain)
        runCatching {
            KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }.deleteEntry(oldAlias)
        }
    }

    private fun tryDecrypt(iv: ByteArray, body: ByteArray, key: SecretKey): ByteArray? =
        runCatching {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
            cipher.doFinal(body)
        }.getOrNull()

    fun write(file: File, plain: ByteArray) {
        file.parentFile?.mkdirs()
        val tmp = File(file.absolutePath + ".tmp")
        tmp.writeBytes(encrypt(plain))
        if (file.exists()) file.delete()
        tmp.renameTo(file)
    }

    fun read(file: File): ByteArray? {
        if (!file.isFile) return null
        return decrypt(file.readBytes())
    }

    companion object {
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val DEFAULT_ALIAS = "torch_token_vault"
    }
}
