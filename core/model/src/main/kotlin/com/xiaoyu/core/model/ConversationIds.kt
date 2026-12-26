package com.xiaoyu.core.model

/** 会话 ID 是稳定的字符串：private:QQ号 / group:群号。 */
object ConversationIds {
    fun of(type: ConversationType, targetId: Long): String = when (type) {
        ConversationType.PRIVATE -> "private:$targetId"
        ConversationType.GROUP -> "group:$targetId"
    }

    fun parse(id: String): ParsedConversationId? {
        val separator = id.indexOf(':')
        if (separator <= 0) return null
        val type = when (id.substring(0, separator)) {
            "private" -> ConversationType.PRIVATE
            "group" -> ConversationType.GROUP
            else -> return null
        }
        val targetId = id.substring(separator + 1).toLongOrNull() ?: return null
        if (targetId <= 0) return null
        return ParsedConversationId(type, targetId)
    }
}

data class ParsedConversationId(
    val type: ConversationType,
    val targetId: Long,
)
