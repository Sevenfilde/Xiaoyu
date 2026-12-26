package com.xiaoyu.core.data

import com.xiaoyu.core.domain.NextcloudException
import com.xiaoyu.core.model.AccountBackup
import com.xiaoyu.core.model.ChatMessage
import com.xiaoyu.core.model.Contact
import com.xiaoyu.core.model.Conversation
import com.xiaoyu.core.model.ConversationType
import com.xiaoyu.core.model.MessageKind
import com.xiaoyu.core.model.MessageMedia
import com.xiaoyu.core.model.MessageStatus
import com.xiaoyu.core.security.AesGcmBackupCipher
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class NextcloudBackupCodecTest {

    private val codec = NextcloudBackupCodec(AesGcmBackupCipher(iterations = 1_000))
    private val account = "demo@xiaoyu.app"

    private fun sampleBackup() = AccountBackup(
        accountId = account,
        exportedAt = 1_700_000_000_000L,
        conversations = listOf(
            Conversation(
                id = "private:20002",
                accountId = account,
                type = ConversationType.PRIVATE,
                targetId = 20002L,
                title = "鱼哥",
                lastMessage = "收到",
                lastMessageTime = 1_700_000_000_000L,
                unreadCount = 1,
                updatedAt = 1_700_000_000_500L,
            ),
        ),
        messages = listOf(
            ChatMessage(
                localId = 11,
                accountId = account,
                conversationId = "private:20002",
                remoteId = 7001L,
                senderId = 20002L,
                senderName = "小渔",
                isSelf = false,
                text = "你好，小鱼",
                timestamp = 1_699_999_999_000L,
                status = MessageStatus.RECEIVED,
                isGroup = false,
            ),
            ChatMessage(
                localId = 12,
                accountId = account,
                conversationId = "private:20002",
                remoteId = null,
                senderId = 0L,
                senderName = "我",
                isSelf = true,
                text = "收到",
                timestamp = 1_700_000_000_000L,
                status = MessageStatus.FAILED,
                isGroup = false,
            ),
        ),
        contacts = listOf(
            Contact(
                accountId = account,
                type = ConversationType.PRIVATE,
                targetId = 20002L,
                title = "鱼哥",
                subtitle = "小渔 · QQ 20002",
                updatedAt = 1_700_000_000_500L,
            ),
        ),
    )

    @Test
    fun `round trips account backup through encrypted envelope`() {
        val original = sampleBackup()
        val encoded = codec.encode(original, "backup-pass-1")

        // 外层元数据与密文都不应泄露账号、聊天内容。
        assertTrue(encoded.contains(NextcloudBackupCodec.ENVELOPE_FORMAT))
        assertFalse(encoded.contains(account))
        assertFalse(encoded.contains("你好，小鱼"))
        assertFalse(encoded.contains("收到"))

        val decoded = codec.decode(encoded, "backup-pass-1")
        assertEquals(original.accountId, decoded.accountId)
        assertEquals(original.exportedAt, decoded.exportedAt)
        assertEquals(original.conversations, decoded.conversations.map { it.copy(accountId = account) })
        assertEquals(original.messages, decoded.messages.map { it.copy(accountId = account) })
        assertEquals(original.contacts, decoded.contacts.map { it.copy(accountId = account) })
    }

    @Test
    fun `preserves media metadata but drops local path on restore`() {
        val original = sampleBackup().copy(
            messages = listOf(
                ChatMessage(
                    localId = 21,
                    accountId = account,
                    conversationId = "private:20002",
                    remoteId = 7010L,
                    senderId = 20002L,
                    senderName = "小渔",
                    isSelf = false,
                    text = "[图片]",
                    timestamp = 1_700_000_001_000L,
                    status = MessageStatus.RECEIVED,
                    isGroup = false,
                    kind = MessageKind.IMAGE,
                    media = MessageMedia(
                        remoteUrl = "https://example.test/pic.png",
                        localPath = "/data/user/0/com.xiaoyu.app/files/media/abc/pic.png",
                        fileName = "pic.png",
                        mimeType = "image/png",
                        sizeBytes = 1234L,
                        fileId = "file-7010",
                        serverFile = "abc.png",
                        fileHash = "hash-7010",
                    ),
                ),
            ),
        )

        val decoded = codec.decode(codec.encode(original, "backup-pass-1"), "backup-pass-1")
        val message = decoded.messages.single()
        assertEquals(MessageKind.IMAGE, message.kind)
        assertNull(message.media!!.localPath)
        assertEquals(original.messages.single().media!!.copy(localPath = null), message.media)
    }

    @Test
    fun `backup file name is deterministic per account and hides email`() {
        val first = codec.fileName(account)
        val second = codec.fileName("  DEMO@XIAOYU.APP ")
        val other = codec.fileName("other@xiaoyu.app")

        assertEquals(first, second)
        assertNotEquals(first, other)
        assertTrue(first.startsWith("xiaoyu-"))
        assertTrue(first.endsWith(".xybak"))
        assertFalse(first.contains("demo"))
        assertFalse(first.contains("@"))
    }

    @Test
    fun `rejects wrong password`() {
        val encoded = codec.encode(sampleBackup(), "backup-pass-1")
        val error = assertThrows(NextcloudException::class.java) {
            codec.decode(encoded, "backup-pass-2")
        }
        assertTrue(error.message.orEmpty().contains("备份密码"))
    }

    @Test
    fun `rejects malformed or unsupported envelope`() {
        val notJson = assertThrows(NextcloudException::class.java) {
            codec.decode("not a backup", "backup-pass-1")
        }
        assertTrue(notJson.message.orEmpty().contains("备份文件格式不正确"))

        val encoded = codec.encode(sampleBackup(), "backup-pass-1")
        val root = Json.parseToJsonElement(encoded).jsonObject
        val changedVersion = JsonObject(root + ("version" to JsonPrimitive(99))).toString()
        assertTrue(
            assertThrows(NextcloudException::class.java) {
                codec.decode(changedVersion, "backup-pass-1")
            }.message.orEmpty().contains("不支持的备份文件版本"),
        )

        val ciphertext = (root["ciphertext"] as JsonPrimitive).content
        val flipped = (if (ciphertext.first() == 'A') "B" else "A") + ciphertext.drop(1)
        val tampered = JsonObject(root + ("ciphertext" to JsonPrimitive(flipped))).toString()
        assertTrue(
            assertThrows(NextcloudException::class.java) {
                codec.decode(tampered, "backup-pass-1")
            }.message.orEmpty().contains("备份密码不正确"),
        )
    }
}
