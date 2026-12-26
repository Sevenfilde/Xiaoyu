package com.xiaoyu.core.security

import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

data class PasswordDigest(
    val hash: String,
    val salt: String,
    val iterations: Int,
)

interface PasswordHasher {
    fun hash(password: String): PasswordDigest
    fun verify(password: String, digest: PasswordDigest): Boolean
}

/**
 * PBKDF2-HMAC-SHA256，随机盐，常量时间比较。
 * 只使用标准库，因此可以在 JVM 单元测试里直接验证。
 */
class Pbkdf2PasswordHasher(
    private val iterations: Int = DEFAULT_ITERATIONS,
    private val keyLengthBits: Int = 256,
) : PasswordHasher {

    override fun hash(password: String): PasswordDigest {
        val salt = ByteArray(SALT_BYTES).also { SecureRandom().nextBytes(it) }
        val derived = derive(password, salt, iterations, keyLengthBits)
        return PasswordDigest(
            hash = Base64.getEncoder().encodeToString(derived),
            salt = Base64.getEncoder().encodeToString(salt),
            iterations = iterations,
        )
    }

    override fun verify(password: String, digest: PasswordDigest): Boolean {
        val salt = runCatching { Base64.getDecoder().decode(digest.salt) }.getOrNull() ?: return false
        val expected = runCatching { Base64.getDecoder().decode(digest.hash) }.getOrNull() ?: return false
        if (salt.isEmpty() || expected.isEmpty() || digest.iterations <= 0) return false
        val actual = runCatching {
            derive(password, salt, digest.iterations, expected.size * 8)
        }.getOrNull() ?: return false
        return MessageDigest.isEqual(expected, actual)
    }

    private fun derive(password: String, salt: ByteArray, rounds: Int, bits: Int): ByteArray {
        val spec = PBEKeySpec(password.toCharArray(), salt, rounds, bits)
        return try {
            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }

    companion object {
        const val DEFAULT_ITERATIONS = 120_000
        private const val SALT_BYTES = 16
    }
}
