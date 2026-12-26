package com.xiaoyu.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ConversationIdsTest {

    @Test
    fun `builds stable ids for private and group conversations`() {
        assertEquals("private:10001", ConversationIds.of(ConversationType.PRIVATE, 10001L))
        assertEquals("group:90001", ConversationIds.of(ConversationType.GROUP, 90001L))
    }

    @Test
    fun `parses valid ids back to type and target`() {
        val private = ConversationIds.parse("private:10001")
        assertEquals(ConversationType.PRIVATE, private?.type)
        assertEquals(10001L, private?.targetId)

        val group = ConversationIds.parse("group:90001")
        assertEquals(ConversationType.GROUP, group?.type)
        assertEquals(90001L, group?.targetId)
    }

    @Test
    fun `rejects malformed ids`() {
        assertNull(ConversationIds.parse(""))
        assertNull(ConversationIds.parse("private"))
        assertNull(ConversationIds.parse("channel:1"))
        assertNull(ConversationIds.parse("private:abc"))
        assertNull(ConversationIds.parse("group:0"))
        assertNull(ConversationIds.parse("group:-5"))
    }
}
