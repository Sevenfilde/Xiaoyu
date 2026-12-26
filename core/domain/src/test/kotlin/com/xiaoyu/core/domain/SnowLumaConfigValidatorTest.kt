package com.xiaoyu.core.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class SnowLumaConfigValidatorTest {

    @Test
    fun `normalizes common address shapes`() {
        assertEquals("ws://192.168.1.10:3001", SnowLumaConfigValidator.normalizeWsUrl("192.168.1.10:3001"))
        assertEquals("ws://192.168.1.10:3001/", SnowLumaConfigValidator.normalizeWsUrl(" http://192.168.1.10:3001/ "))
        assertEquals("wss://chat.example.com/ws", SnowLumaConfigValidator.normalizeWsUrl("https://chat.example.com/ws"))
        assertEquals("", SnowLumaConfigValidator.normalizeWsUrl("   "))
    }

    @Test
    fun `accepts valid websocket addresses`() {
        assertNull(SnowLumaConfigValidator.validate("ws://192.168.1.10:3001/"))
        assertNull(SnowLumaConfigValidator.validate("192.168.1.10:3001"))
        assertNull(SnowLumaConfigValidator.validate("wss://bot.example.com/onebot"))
        assertNull(SnowLumaConfigValidator.validate("ws://[::1]:3001/"))
        assertNull(SnowLumaConfigValidator.validate("ws://localhost"))
    }

    @Test
    fun `rejects malformed addresses`() {
        assertEquals("请输入 SnowLuma 的 WebSocket 地址", SnowLumaConfigValidator.validate("  "))
        assertNotNull(SnowLumaConfigValidator.validate("ftp://192.168.1.10:3001"))
        assertNotNull(SnowLumaConfigValidator.validate("ws://"))
        assertNotNull(SnowLumaConfigValidator.validate("ws://:3001"))
        assertNotNull(SnowLumaConfigValidator.validate("ws://host:not-a-port"))
        assertNotNull(SnowLumaConfigValidator.validate("ws://host:70000"))
        assertNotNull(SnowLumaConfigValidator.validate("ws://bad host:3001"))
        assertNotNull(SnowLumaConfigValidator.validate("ws://[::1:3001"))
    }
}
