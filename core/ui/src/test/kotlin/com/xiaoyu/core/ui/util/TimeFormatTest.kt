package com.xiaoyu.core.ui.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

class TimeFormatTest {

    private val zone = ZoneId.of("Asia/Shanghai")
    private val now = ZonedDateTime.of(2026, 12, 25, 15, 30, 0, 0, zone).toInstant().toEpochMilli()

    private fun at(year: Int, month: Int, day: Int, hour: Int, minute: Int): Long =
        ZonedDateTime.of(year, month, day, hour, minute, 0, 0, zone).toInstant().toEpochMilli()

    @Test
    fun `conversation time shows clock for today and label for yesterday`() {
        assertEquals("09:05", TimeFormat.conversationTime(at(2026, 12, 25, 9, 5), now, zone))
        assertEquals("昨天", TimeFormat.conversationTime(at(2026, 12, 24, 23, 59), now, zone))
    }

    @Test
    fun `conversation time shows weekday within a week and date for older messages`() {
        assertEquals("周二", TimeFormat.conversationTime(at(2026, 12, 22, 10, 0), now, zone))
        assertEquals("3月8日", TimeFormat.conversationTime(at(2026, 3, 8, 10, 0), now, zone))
        assertEquals("2025/12/31", TimeFormat.conversationTime(at(2025, 12, 31, 10, 0), now, zone))
        assertEquals("", TimeFormat.conversationTime(0L, now, zone))
    }

    @Test
    fun `message time includes day context when needed`() {
        assertEquals("15:29", TimeFormat.messageTime(at(2026, 12, 25, 15, 29), now, zone))
        assertEquals("昨天 23:59", TimeFormat.messageTime(at(2026, 12, 24, 23, 59), now, zone))
        assertEquals("12月20日 08:00", TimeFormat.messageTime(at(2026, 12, 20, 8, 0), now, zone))
        assertEquals("2025年12月31日 10:00", TimeFormat.messageTime(at(2025, 12, 31, 10, 0), now, zone))
    }

    @Test
    fun `separator appears for first message and gaps of five minutes or more`() {
        assertTrue(TimeFormat.shouldShowSeparator(null, now))
        assertFalse(TimeFormat.shouldShowSeparator(now, now + 4 * 60 * 1000L))
        assertTrue(TimeFormat.shouldShowSeparator(now, now + 5 * 60 * 1000L))
        assertTrue(TimeFormat.shouldShowSeparator(now, now - 1000L))
    }

    @Test
    fun `unread label caps at ninety nine plus`() {
        assertEquals("1", TimeFormat.unreadLabel(1))
        assertEquals("99", TimeFormat.unreadLabel(99))
        assertEquals("99+", TimeFormat.unreadLabel(100))
    }
}
