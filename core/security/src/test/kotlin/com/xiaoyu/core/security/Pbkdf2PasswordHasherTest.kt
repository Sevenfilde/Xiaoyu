package com.xiaoyu.core.security

import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class Pbkdf2PasswordHasherTest {

    private val hasher = Pbkdf2PasswordHasher(iterations = 2_000)

    @Test
    fun `hash does not contain the plain password and verifies correctly`() {
        val digest = hasher.hash("correct horse battery staple")

        assertNotEquals("correct horse battery staple", digest.hash)
        assertTrue(hasher.verify("correct horse battery staple", digest))
        assertFalse(hasher.verify("wrong password", digest))
    }

    @Test
    fun `same password produces different hashes because of random salt`() {
        val first = hasher.hash("same-password")
        val second = hasher.hash("same-password")

        assertNotEquals(first.salt, second.salt)
        assertNotEquals(first.hash, second.hash)
        assertTrue(hasher.verify("same-password", first))
        assertTrue(hasher.verify("same-password", second))
    }

    @Test
    fun `rejects tampered or malformed digests`() {
        val digest = hasher.hash("my-password")
        val tampered = digest.copy(hash = digest.hash.dropLast(2) + "AA")

        assertFalse(hasher.verify("my-password", tampered))
        assertFalse(hasher.verify("my-password", digest.copy(salt = "not-base64!!")))
        assertFalse(hasher.verify("my-password", digest.copy(iterations = 0)))
    }
}
