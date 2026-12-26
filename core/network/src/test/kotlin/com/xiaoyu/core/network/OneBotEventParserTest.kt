package com.xiaoyu.core.network

import com.xiaoyu.core.model.ConversationType
import com.xiaoyu.core.model.MessageKind
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OneBotEventParserTest {

    private val json = Json { isLenient = true }

    private fun obj(text: String): JsonObject = json.parseToJsonElement(text).jsonObject

    @Test
    fun `parses private message array and renders text segments`() {
        val event = obj(
            """
            {
              "time": 1798200000,
              "self_id": 10001,
              "post_type": "message",
              "message_type": "private",
              "sub_type": "friend",
              "message_id": -42,
              "user_id": 20002,
              "message": [
                {"type": "text", "data": {"text": "你好 "}},
                {"type": "at", "data": {"qq": "10001", "name": "小鱼"}},
                {"type": "face", "data": {"id": "1"}},
                {"type": "image", "data": {"summary": "[动画表情]"}},
                {"type": "reply", "data": {"id": "99"}}
              ],
              "raw_message": "你好 [CQ:at,qq=10001]",
              "sender": {"user_id": 20002, "nickname": "小渔", "card": ""}
            }
            """.trimIndent(),
        )

        val message = OneBotEventParser.parseLiveEvent(event)
        assertNotNull(message)
        assertEquals(ConversationType.PRIVATE, message!!.type)
        assertEquals(20002L, message.peerId)
        assertEquals(-42L, message.remoteId)
        assertEquals(20002L, message.senderId)
        assertEquals("小渔", message.senderName)
        assertEquals("你好 @小鱼 [表情][动画表情]", message.text)
        assertEquals(1798200000_000L, message.timestamp)
        assertFalse(message.isSelf)
        assertEquals(10001L, message.selfId)
    }

    @Test
    fun `uses group card as sender name and marks message_sent as self`() {
        val incoming = obj(
            """
            {
              "time": 1798200100,
              "self_id": 10001,
              "post_type": "message",
              "message_type": "group",
              "message_id": 100,
              "group_id": 90001,
              "user_id": 20003,
              "message": [{"type": "text", "data": {"text": "收到"}}],
              "sender": {"user_id": 20003, "nickname": "pm", "card": "产品经理"}
            }
            """.trimIndent(),
        )
        val fromOther = OneBotEventParser.parseLiveEvent(incoming)!!
        assertEquals(ConversationType.GROUP, fromOther.type)
        assertEquals(90001L, fromOther.peerId)
        assertEquals("产品经理", fromOther.senderName)
        assertFalse(fromOther.isSelf)

        val sent = obj(
            """
            {
              "time": 1798200200,
              "self_id": 10001,
              "post_type": "message_sent",
              "message_type": "group",
              "message_id": 101,
              "group_id": 90001,
              "user_id": 10001,
              "message": [{"type": "text", "data": {"text": "已发送"}}],
              "sender": {"user_id": 10001, "nickname": "小鱼机器人"}
            }
            """.trimIndent(),
        )
        val fromSelf = OneBotEventParser.parseLiveEvent(sent)!!
        assertTrue(fromSelf.isSelf)
        assertEquals("我", fromSelf.senderName)
        assertEquals(90001L, fromSelf.peerId)
        assertEquals("已发送", fromSelf.text)
    }

    @Test
    fun `private message_sent needs a known peer`() {
        val withTarget = obj(
            """
            {
              "time": 1798200200, "self_id": 10001, "post_type": "message_sent",
              "message_type": "private", "message_id": 201, "user_id": 10001,
              "target_id": 20002, "message": [{"type": "text", "data": {"text": "手机发的"}}]
            }
            """.trimIndent(),
        )
        val parsed = OneBotEventParser.parseLiveEvent(withTarget)!!
        assertEquals(20002L, parsed.peerId)
        assertTrue(parsed.isSelf)

        val withoutTarget = obj(
            """
            {
              "time": 1798200200, "self_id": 10001, "post_type": "message_sent",
              "message_type": "private", "message_id": 202, "user_id": 10001,
              "message": [{"type": "text", "data": {"text": "未知对端"}}]
            }
            """.trimIndent(),
        )
        assertNull(OneBotEventParser.parseLiveEvent(withoutTarget))
    }

    @Test
    fun `ignores non message events and malformed messages`() {
        assertNull(
            OneBotEventParser.parseLiveEvent(
                obj("""{"post_type":"meta_event","meta_event_type":"heartbeat","self_id":10001}"""),
            ),
        )
        assertNull(
            OneBotEventParser.parseLiveEvent(
                obj("""{"post_type":"message","message_type":"group","message_id":1,"user_id":2}"""),
            ),
        )
        assertNull(
            OneBotEventParser.parseLiveEvent(
                obj("""{"post_type":"message","message_type":"private","user_id":0,"message_id":1}"""),
            ),
        )
    }

    @Test
    fun `renders string CQ codes when server uses string message format`() {
        val event = obj(
            """
            {
              "time": 1798200000, "self_id": 10001, "post_type": "message",
              "message_type": "private", "message_id": 7, "user_id": 20002,
              "message": "你好[CQ:at,qq=all] [CQ:image,file=abc]&#91;test&#93;",
              "raw_message": "fallback"
            }
            """.trimIndent(),
        )
        val parsed = OneBotEventParser.parseLiveEvent(event)!!
        assertEquals("你好@全体成员  [图片][test]", parsed.text)
    }

    @Test
    fun `falls back to raw message when segments are empty or unknown`() {
        assertEquals("原消息", OneBotEventParser.renderMessage(null, " 原消息 "))
        assertEquals("[消息]", OneBotEventParser.renderMessage(null, "  "))
        assertEquals(
            "[消息]",
            OneBotEventParser.renderMessage(
                obj("""{"message":[{"type":"unknown_segment","data":{}}]}""")["message"],
                "",
            ),
        )
    }

    @Test
    fun `parses history objects that lack post_type and infers self messages`() {
        val other = obj(
            """
            {
              "message_id": 501, "user_id": 20002, "time": 1798200100,
              "sender": {"user_id": 20002, "nickname": "小渔"},
              "message": [{"type": "text", "data": {"text": "历史消息"}}]
            }
            """.trimIndent(),
        )
        val parsedOther = OneBotEventParser.parseHistory(other, ConversationType.PRIVATE, 20002L, 10001L)!!
        assertEquals(501L, parsedOther.remoteId)
        assertEquals(20002L, parsedOther.peerId)
        assertEquals("小渔", parsedOther.senderName)
        assertEquals("历史消息", parsedOther.text)
        assertFalse(parsedOther.isSelf)
        assertEquals(1798200100_000L, parsedOther.timestamp)

        val self = obj(
            """
            {
              "message_id": 502, "user_id": 10001, "time": 1798200200,
              "sender": {"user_id": 10001, "nickname": "小鱼机器人"},
              "message": [{"type": "text", "data": {"text": "我发的"}}]
            }
            """.trimIndent(),
        )
        val parsedSelf = OneBotEventParser.parseHistory(self, ConversationType.PRIVATE, 20002L, 10001L)!!
        assertTrue(parsedSelf.isSelf)
        assertEquals("我", parsedSelf.senderName)
        assertEquals(20002L, parsedSelf.peerId)
    }

    @Test
    fun `parses image segment into media metadata`() {
        val event = obj(
            """
            {
              "time": 1798200300, "self_id": 10001, "post_type": "message",
              "message_type": "private", "message_id": 601, "user_id": 20002,
              "message": [
                {"type": "image", "data": {
                  "file": "abc.jpg",
                  "url": "https://example.test/pic.jpg",
                  "file_size": 1234
                }}
              ],
              "sender": {"user_id": 20002, "nickname": "小渔"}
            }
            """.trimIndent(),
        )
        val parsed = OneBotEventParser.parseLiveEvent(event)!!
        assertEquals(MessageKind.IMAGE, parsed.kind)
        assertEquals("[图片]", parsed.text)
        val media = parsed.media!!
        assertEquals("https://example.test/pic.jpg", media.remoteUrl)
        assertEquals("abc.jpg", media.fileName)
        assertEquals("image/jpeg", media.mimeType)
        assertEquals(1234L, media.sizeBytes)
        assertEquals("abc.jpg", media.serverFile)
    }

    @Test
    fun `parses file segment into media metadata and history`() {
        val event = obj(
            """
            {
              "time": 1798200310, "self_id": 10001, "post_type": "message",
              "message_type": "group", "group_id": 90001, "message_id": 602, "user_id": 20003,
              "message": [
                {"type": "file", "data": {
                  "file": "/data/资料.zip",
                  "file_name": "资料.zip",
                  "file_id": "file-1",
                  "file_size": "2048",
                  "url": "https://example.test/download/资料.zip"
                }}
              ],
              "sender": {"user_id": 20003, "nickname": "pm", "card": "产品经理"}
            }
            """.trimIndent(),
        )
        val parsed = OneBotEventParser.parseLiveEvent(event)!!
        assertEquals(MessageKind.FILE, parsed.kind)
        assertEquals("[文件]", parsed.text)
        val media = parsed.media!!
        assertEquals("资料.zip", media.fileName)
        assertEquals("file-1", media.fileId)
        assertEquals(2048L, media.sizeBytes)
        assertEquals("application/zip", media.mimeType)
        assertEquals("https://example.test/download/资料.zip", media.remoteUrl)
        assertEquals("/data/资料.zip", media.serverFile)

        val history = obj(
            """
            {
              "message_id": 603, "user_id": 20002, "time": 1798200320,
              "sender": {"user_id": 20002, "nickname": "小渔"},
              "message": [
                {"type": "file", "data": {"file": "report.pdf", "file_name": "报告.pdf", "file_size": 4096}}
              ]
            }
            """.trimIndent(),
        )
        val parsedHistory = OneBotEventParser.parseHistory(
            history,
            ConversationType.PRIVATE,
            20002L,
            10001L,
        )!!
        assertEquals(MessageKind.FILE, parsedHistory.kind)
        assertEquals("报告.pdf", parsedHistory.media!!.fileName)
        assertEquals("application/pdf", parsedHistory.media!!.mimeType)
    }

    @Test
    fun `parses image CQ string into media metadata`() {
        val event = obj(
            """
            {
              "time": 1798200330, "self_id": 10001, "post_type": "message",
              "message_type": "private", "message_id": 604, "user_id": 20002,
              "message": "[CQ:image,file=abc.jpg,url=https://example.test/pic.jpg]",
              "sender": {"user_id": 20002, "nickname": "小渔"}
            }
            """.trimIndent(),
        )
        val parsed = OneBotEventParser.parseLiveEvent(event)!!
        assertEquals(MessageKind.IMAGE, parsed.kind)
        assertEquals("[图片]", parsed.text)
        assertEquals("https://example.test/pic.jpg", parsed.media!!.remoteUrl)
        assertEquals("abc.jpg", parsed.media!!.fileName)
    }

    @Test
    fun `history parser accepts live-shaped private message_sent without target id`() {
        val raw = obj(
            """
            {
              "time": 1798200200, "self_id": 10001, "post_type": "message_sent",
              "message_type": "private", "message_id": 203, "user_id": 10001,
              "message": [{"type": "text", "data": {"text": "历史里的自己"}}]
            }
            """.trimIndent(),
        )
        val parsed = OneBotEventParser.parseHistory(raw, ConversationType.PRIVATE, 20002L, 10001L)!!
        assertEquals(20002L, parsed.peerId)
        assertTrue(parsed.isSelf)
        assertEquals("历史里的自己", parsed.text)
    }
}
