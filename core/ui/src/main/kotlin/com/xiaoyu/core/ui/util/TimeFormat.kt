package com.xiaoyu.core.ui.util

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** 聊天软件里的时间只需要“够用”：今天看时分，昨天写昨天，更早看日期。 */
object TimeFormat {
    private val HOUR_MINUTE = DateTimeFormatter.ofPattern("HH:mm")
    private val WEEKDAYS = arrayOf("周一", "周二", "周三", "周四", "周五", "周六", "周日")

    fun conversationTime(
        timestampMs: Long,
        nowMs: Long = System.currentTimeMillis(),
        zone: ZoneId = ZoneId.systemDefault(),
    ): String {
        if (timestampMs <= 0L) return ""
        val dateTime = Instant.ofEpochMilli(timestampMs).atZone(zone)
        val date = dateTime.toLocalDate()
        val today = Instant.ofEpochMilli(nowMs).atZone(zone).toLocalDate()
        return when {
            date == today -> dateTime.format(HOUR_MINUTE)
            date == today.minusDays(1) -> "昨天"
            date.isAfter(today.minusDays(7)) -> WEEKDAYS[date.dayOfWeek.value - 1]
            date.year == today.year -> "${date.monthValue}月${date.dayOfMonth}日"
            else -> "${date.year}/${date.monthValue}/${date.dayOfMonth}"
        }
    }

    fun messageTime(
        timestampMs: Long,
        nowMs: Long = System.currentTimeMillis(),
        zone: ZoneId = ZoneId.systemDefault(),
    ): String {
        if (timestampMs <= 0L) return ""
        val dateTime = Instant.ofEpochMilli(timestampMs).atZone(zone)
        val date = dateTime.toLocalDate()
        val today = Instant.ofEpochMilli(nowMs).atZone(zone).toLocalDate()
        val hourMinute = dateTime.format(HOUR_MINUTE)
        return when {
            date == today -> hourMinute
            date == today.minusDays(1) -> "昨天 $hourMinute"
            date.year == today.year -> "${date.monthValue}月${date.dayOfMonth}日 $hourMinute"
            else -> "${date.year}年${date.monthValue}月${date.dayOfMonth}日 $hourMinute"
        }
    }

    fun shouldShowSeparator(
        previousTimestampMs: Long?,
        currentTimestampMs: Long,
        gapMs: Long = 5 * 60 * 1000L,
    ): Boolean {
        if (previousTimestampMs == null) return true
        if (currentTimestampMs < previousTimestampMs) return true
        return currentTimestampMs - previousTimestampMs >= gapMs
    }

    fun unreadLabel(count: Int): String = if (count > 99) "99+" else count.toString()
}
