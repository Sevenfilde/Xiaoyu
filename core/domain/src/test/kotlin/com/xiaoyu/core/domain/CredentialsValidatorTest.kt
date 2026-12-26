package com.xiaoyu.core.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class CredentialsValidatorTest {

    @Test
    fun `normalizes email by trimming and lowercasing`() {
        assertEquals("someone@example.com", CredentialsValidator.normalizeEmail("  Someone@Example.COM "))
    }

    @Test
    fun `accepts common email shapes`() {
        assertNull(CredentialsValidator.validateEmail("name@example.com"))
        assertNull(CredentialsValidator.validateEmail("first.last+tag@sub.example.cn"))
    }

    @Test
    fun `rejects invalid emails with readable messages`() {
        assertEquals("请输入邮箱地址", CredentialsValidator.validateEmail("   "))
        assertNotNull(CredentialsValidator.validateEmail("not-an-email"))
        assertNotNull(CredentialsValidator.validateEmail("name@example"))
        assertNotNull(CredentialsValidator.validateEmail("name@.com"))
        assertNotNull(CredentialsValidator.validateEmail("name example@mail.com"))
    }

    @Test
    fun `validates password length and blankness`() {
        assertEquals("请输入密码", CredentialsValidator.validatePassword(""))
        assertNotNull(CredentialsValidator.validatePassword("12345"))
        assertNull(CredentialsValidator.validatePassword("123456"))
        assertNull(CredentialsValidator.validatePassword("a long enough password"))
        assertNotNull(CredentialsValidator.validatePassword("      "))
        assertNotNull(CredentialsValidator.validatePassword("x".repeat(65)))
    }
}
