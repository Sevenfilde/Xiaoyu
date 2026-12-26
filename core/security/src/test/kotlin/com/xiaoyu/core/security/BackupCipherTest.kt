package com.xiaoyu.core.security

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupCipherTest {

    private val cipher = AesGcmBackupCipher(iterations = 1_000)

    @Test
    fun `encrypts and decrypts with fresh salt and iv every time`() {
        val plain = """{"text":"你好，小鱼","count":2}"""
        val first = cipher.encrypt(plain, "backup-pass-1")
        val second = cipher.encrypt(plain, "backup-pass-1")

        assertEquals(1_000, first.iterations)
        assertTrue(first.ciphertext.isNotBlank())
        assertNotEquals(plain, first.ciphertext)
        assertNotEquals(first.salt, second.salt)
        assertNotEquals(first.iv, second.iv)
        assertNotEquals(first.ciphertext, second.ciphertext)

        assertEquals(plain, cipher.decrypt(first, "backup-pass-1"))
        assertEquals(plain, cipher.decrypt(second, "backup-pass-1"))
    }

    @Test
    fun `rejects wrong backup password`() {
        val payload = cipher.encrypt("secret message", "backup-pass-1")
        val error = assertThrows(BackupCipherException::class.java) {
            cipher.decrypt(payload, "backup-pass-2")
        }
        assertTrue(error.message.orEmpty().contains("备份密码"))
    }

    @Test
    fun `rejects tampered ciphertext`() {
        val payload = cipher.encrypt("secret message", "backup-pass-1")
        val tampered = payload.copy(
            ciphertext = flipFirstChar(payload.ciphertext),
        )
        assertThrows(BackupCipherException::class.java) {
            cipher.decrypt(tampered, "backup-pass-1")
        }
    }

    @Test
    fun `rejects malformed payload and empty password`() {
        assertThrows(BackupCipherException::class.java) {
            cipher.encrypt("secret", "")
        }
        assertThrows(BackupCipherException::class.java) {
            cipher.decrypt(EncryptedPayload(0, "c2FsdA==", "aXY=", "Y2lwaGVy"), "backup-pass-1")
        }
        assertThrows(BackupCipherException::class.java) {
            cipher.decrypt(EncryptedPayload(1_000, "not-base64!!", "aXY=", "Y2lwaGVy"), "backup-pass-1")
        }
    }

    private fun flipFirstChar(value: String): String {
        if (value.isEmpty()) return "A"
        val replacement = if (value[0] == 'A') 'B' else 'A'
        return replacement + value.substring(1)
    }
}
