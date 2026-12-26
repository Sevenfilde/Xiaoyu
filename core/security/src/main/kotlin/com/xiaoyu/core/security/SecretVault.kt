package com.xiaoyu.core.security

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.security.KeyStore
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** 敏感文本（SnowLuma 访问令牌）落盘前的加解密边界。 */
interface SecretVault {
    fun encrypt(plainText: String): String
    fun decrypt(cipherText: String): String
}

/**
 * 使用 Android Keystore 中的 AES-256-GCM 密钥加密令牌。
 * 密文格式：v1.<base64(iv)>.<base64(ciphertext)>；密钥永不离开 Keystore。
 */
class KeystoreSecretVault(
    private val alias: String = DEFAULT_ALIAS,
) : SecretVault {

    override fun encrypt(plainText: String): String {
        if (plainText.isEmpty()) return ""
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        val encrypted = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))
        val encoder = Base64.getEncoder()
        return "$VERSION.${encoder.encodeToString(cipher.iv)}.${encoder.encodeToString(encrypted)}"
    }

    override fun decrypt(cipherText: String): String {
        if (cipherText.isEmpty()) return ""
        val parts = cipherText.split('.')
        if (parts.size != 3 || parts[0] != VERSION) {
            throw SecurityException("无法识别的密文格式")
        }
        val decoder = Base64.getDecoder()
        val iv = decoder.decode(parts[1])
        val payload = decoder.decode(parts[2])
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(TAG_BITS, iv))
        return String(cipher.doFinal(payload), Charsets.UTF_8)
    }

    private fun getOrCreateKey(): SecretKey {
        synchronized(lock) {
            val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
            (keyStore.getKey(alias, null) as? SecretKey)?.let { return it }
            val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
            val spec = KeyGenParameterSpec.Builder(
                alias,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .setRandomizedEncryptionRequired(true)
                .build()
            generator.init(spec)
            return generator.generateKey()
        }
    }

    companion object {
        const val DEFAULT_ALIAS = "xiaoyu_secrets"
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val VERSION = "v1"
        private const val TAG_BITS = 128
        private val lock = Any()
    }
}
