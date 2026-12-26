package com.xiaoyu.core.data

import com.xiaoyu.core.domain.SnowLumaApiException
import com.xiaoyu.core.domain.SnowLumaConnectionException
import com.xiaoyu.core.domain.SnowLumaTimeoutException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.ConnectException
import java.net.UnknownHostException

class ConnectionErrorsTest {

    @Test
    fun `maps auth handshake failures to token guidance`() {
        val message = ConnectionErrors.describe(
            SnowLumaConnectionException("WebSocket 握手失败（HTTP 401，鉴权失败）"),
        )
        assertTrue(message.contains("访问令牌"))
    }

    @Test
    fun `maps api wording without leaking internals`() {
        assertEquals("SnowLuma 返回错误：群不存在", ConnectionErrors.describe(SnowLumaApiException(100, "群不存在")))
        assertEquals("SnowLuma 返回错误（100）", ConnectionErrors.describe(SnowLumaApiException(100, null)))
    }

    @Test
    fun `maps network failures to actionable Chinese messages`() {
        assertTrue(ConnectionErrors.describe(SnowLumaTimeoutException("timeout")).contains("超时"))
        assertTrue(ConnectionErrors.describe(UnknownHostException("bad-host")).contains("找不到主机"))
        assertTrue(ConnectionErrors.describe(ConnectException("refused")).contains("无法连接到 SnowLuma"))
    }
}
