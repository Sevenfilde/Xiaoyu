package com.xiaoyu.core.security

import java.security.GeneralSecurityException
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/** 加密后的备份载荷；四个字段都可以安全地放进备份文件外层 JSON。 */
data class EncryptedPayload(
    val iterations: Int,
    val salt: String,
    val iv: String,
    val ciphertext: String,
)

/** 云端备份的加解密边界：密钥只由用户记住的备份密码派生，不落盘、不上传。 */
interface BackupCipher {
    fun encrypt(plainText: String, password: String): EncryptedPayload
    fun decrypt(payload: EncryptedPayload, password: String): String
}

class BackupCipherException(message: String, cause: Throwable? = null) : Exception(message, cause)

/**
 * PBKDF2-HMAC-SHA256（120,000 次、16 字节随机盐）派生 AES-256 密钥，
 * 再用 AES-GCM（12 字节随机 IV、128 位认证标签）加密。
 * 每次加密都换新的盐与 IV；密码错误或密文被改动都会在解密时失败。
 */
class AesGcmBackupCipher(
    private val iterations: Int = DEFAULT_ITERATIONS,
) : BackupCipher {

    override fun encrypt(plainText: String, password: String): EncryptedPayload {
        if (password.isEmpty()) throw BackupCipherException("请输入备份密码")
        val random = SecureRandom()
        val salt = ByteArray(SALT_BYTES).also(random::nextBytes)
        val iv = ByteArray(IV_BYTES).also(random::nextBytes)
        return try {
            val key = deriveKey(password, salt, iterations)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(TAG_BITS, iv))
            val encrypted = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))
            val encoder = Base64.getEncoder()
            EncryptedPayload(
                iterations = iterations,
                salt = encoder.encodeToString(salt),
                iv = encoder.encodeToString(iv),
                ciphertext = encoder.encodeToString(encrypted),
            )
        } catch (error: GeneralSecurityException) {
            throw BackupCipherException("无法加密备份数据", error)
        }
    }

    override fun decrypt(payload: EncryptedPayload, password: String): String {
        if (password.isEmpty()) throw BackupCipherException("请输入备份密码")
        if (payload.iterations !in 1..MAX_ITERATIONS) {
            throw BackupCipherException("备份文件格式不正确")
        }
        return try {
            val decoder = Base64.getDecoder()
            val salt = decoder.decode(payload.salt)
            val iv = decoder.decode(payload.iv)
            val ciphertext = decoder.decode(payload.ciphertext)
            if (salt.isEmpty() || iv.size != IV_BYTES || ciphertext.isEmpty()) {
                throw BackupCipherException("备份文件格式不正确")
            }
            val key = deriveKey(password, salt, payload.iterations)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(TAG_BITS, iv))
            String(cipher.doFinal(ciphertext), Charsets.UTF_8)
        } catch (error: BackupCipherException) {
            throw error
        } catch (error: IllegalArgumentException) {
            throw BackupCipherException("备份文件格式不正确", error)
        } catch (error: GeneralSecurityException) {
            throw BackupCipherException("备份密码不正确，或备份文件已损坏", error)
        }
    }

    private fun deriveKey(password: String, salt: ByteArray, rounds: Int): SecretKeySpec {
        val spec = PBEKeySpec(password.toCharArray(), salt, rounds, KEY_BITS)
        return try {
            val encoded = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
                .generateSecret(spec)
                .encoded
            SecretKeySpec(encoded, "AES")
        } finally {
            spec.clearPassword()
        }
    }

    companion object {
        const val DEFAULT_ITERATIONS = 120_000
        private const val SALT_BYTES = 16
        private const val IV_BYTES = 12
        private const val TAG_BITS = 128
        private const val KEY_BITS = 256
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val MAX_ITERATIONS = 2_000_000
    }
}
