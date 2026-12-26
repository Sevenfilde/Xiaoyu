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
import com.xiaoyu.core.security.BackupCipher
import com.xiaoyu.core.security.BackupCipherException
import com.xiaoyu.core.security.EncryptedPayload
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.security.MessageDigest

/**
 * Nextcloud 备份文件编解码：
 * 外层只暴露格式、版本、时间与加密参数；账号、会话、消息全部在 AES-GCM 密文里。
 */
class NextcloudBackupCodec(
    private val cipher: BackupCipher,
) {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun fileName(accountId: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(accountId.trim().lowercase().toByteArray(Charsets.UTF_8))
        val hex = digest.joinToString(separator = "") { byte -> "%02x".format(byte) }
        return "xiaoyu-${hex.take(ACCOUNT_HASH_LENGTH)}.$FILE_EXTENSION"
    }

    fun encode(backup: AccountBackup, password: String): String {
        val payload = BackupPayload(
            account = backup.accountId,
            exportedAt = backup.exportedAt,
            conversations = backup.conversations.map { it.toDto() },
            messages = backup.messages.map { it.toDto() },
            contacts = backup.contacts.map { it.toDto() },
        )
        val plainText = json.encodeToString(payload)
        val encrypted = cipher.encrypt(plainText, password)
        val envelope = BackupEnvelope(
            createdAt = System.currentTimeMillis(),
            iterations = encrypted.iterations,
            salt = encrypted.salt,
            iv = encrypted.iv,
            ciphertext = encrypted.ciphertext,
        )
        return json.encodeToString(envelope)
    }

    fun decode(content: String, password: String): AccountBackup {
        val envelope = try {
            json.decodeFromString<BackupEnvelope>(content)
        } catch (error: Exception) {
            throw NextcloudException("备份文件格式不正确，可能不是小鱼生成的备份", error)
        }
        if (envelope.format != ENVELOPE_FORMAT || envelope.version != ENVELOPE_VERSION) {
            throw NextcloudException("不支持的备份文件版本")
        }
        val plainText = try {
            cipher.decrypt(
                EncryptedPayload(
                    iterations = envelope.iterations,
                    salt = envelope.salt,
                    iv = envelope.iv,
                    ciphertext = envelope.ciphertext,
                ),
                password,
            )
        } catch (error: BackupCipherException) {
            throw NextcloudException(error.message ?: "备份密码不正确，或备份文件已损坏", error)
        }
        val payload = try {
            json.decodeFromString<BackupPayload>(plainText)
        } catch (error: Exception) {
            throw NextcloudException("备份内容已损坏，无法解析", error)
        }
        if (payload.format != PAYLOAD_FORMAT || payload.version != PAYLOAD_VERSION) {
            throw NextcloudException("不支持的备份内容版本")
        }
        return AccountBackup(
            accountId = payload.account,
            exportedAt = payload.exportedAt,
            conversations = payload.conversations.map { it.toModel() },
            messages = payload.messages.map { it.toModel() },
            contacts = payload.contacts.map { it.toModel() },
        )
    }

    companion object {
        const val FILE_EXTENSION = "xybak"
        const val ENVELOPE_FORMAT = "xiaoyu-backup"
        const val ENVELOPE_VERSION = 1
        const val PAYLOAD_FORMAT = "xiaoyu-backup-payload"
        const val PAYLOAD_VERSION = 1
        private const val ACCOUNT_HASH_LENGTH = 16
    }
}

@Serializable
private data class BackupEnvelope(
    val format: String = NextcloudBackupCodec.ENVELOPE_FORMAT,
    val version: Int = NextcloudBackupCodec.ENVELOPE_VERSION,
    val createdAt: Long,
    val kdf: String = "PBKDF2-HMAC-SHA256",
    val iterations: Int,
    val salt: String,
    val iv: String,
    val ciphertext: String,
)

@Serializable
private data class BackupPayload(
    val format: String = NextcloudBackupCodec.PAYLOAD_FORMAT,
    val version: Int = NextcloudBackupCodec.PAYLOAD_VERSION,
    val account: String,
    val exportedAt: Long,
    val conversations: List<BackupConversation>,
    val messages: List<BackupMessage>,
    val contacts: List<BackupContact>,
)

@Serializable
private data class BackupConversation(
    val id: String,
    val type: String,
    val targetId: Long,
    val title: String,
    val lastMessage: String,
    val lastMessageTime: Long,
    val unreadCount: Int,
    val updatedAt: Long,
)

@Serializable
private data class BackupMessage(
    val localId: Long,
    val conversationId: String,
    val remoteId: Long? = null,
    val senderId: Long,
    val senderName: String,
    val isSelf: Boolean,
    val text: String,
    val timestamp: Long,
    val status: String,
    val isGroup: Boolean,
    val kind: String = "TEXT",
    val mediaRemoteUrl: String? = null,
    val mediaFileName: String? = null,
    val mediaMimeType: String? = null,
    val mediaSizeBytes: Long? = null,
    val mediaFileId: String? = null,
    val mediaServerFile: String? = null,
    val mediaFileHash: String? = null,
)

@Serializable
private data class BackupContact(
    val type: String,
    val targetId: Long,
    val title: String,
    val subtitle: String,
    val updatedAt: Long,
)

private fun Conversation.toDto(): BackupConversation = BackupConversation(
    id = id,
    type = type.name,
    targetId = targetId,
    title = title,
    lastMessage = lastMessage,
    lastMessageTime = lastMessageTime,
    unreadCount = unreadCount,
    updatedAt = updatedAt,
)

private fun BackupConversation.toModel(): Conversation = Conversation(
    id = id,
    accountId = "",
    type = parseConversationType(type),
    targetId = targetId,
    title = title,
    lastMessage = lastMessage,
    lastMessageTime = lastMessageTime,
    unreadCount = unreadCount,
    updatedAt = updatedAt,
)

private fun ChatMessage.toDto(): BackupMessage = BackupMessage(
    localId = localId,
    conversationId = conversationId,
    remoteId = remoteId,
    senderId = senderId,
    senderName = senderName,
    isSelf = isSelf,
    text = text,
    timestamp = timestamp,
    status = status.name,
    isGroup = isGroup,
    kind = kind.name,
    // 只备份元数据，不备份 App 私有目录里的绝对路径；恢复后可按 remoteUrl/fileId 重新下载。
    mediaRemoteUrl = media?.remoteUrl,
    mediaFileName = media?.fileName,
    mediaMimeType = media?.mimeType,
    mediaSizeBytes = media?.sizeBytes,
    mediaFileId = media?.fileId,
    mediaServerFile = media?.serverFile,
    mediaFileHash = media?.fileHash,
)

private fun BackupMessage.toModel(): ChatMessage = ChatMessage(
    localId = localId,
    accountId = "",
    conversationId = conversationId,
    remoteId = remoteId,
    senderId = senderId,
    senderName = senderName,
    isSelf = isSelf,
    text = text,
    timestamp = timestamp,
    status = runCatching { MessageStatus.valueOf(status) }.getOrDefault(MessageStatus.RECEIVED),
    isGroup = isGroup,
    kind = runCatching { MessageKind.valueOf(kind) }.getOrDefault(MessageKind.TEXT),
    media = runCatching {
        val hasMedia = mediaRemoteUrl != null || mediaFileName != null || mediaMimeType != null ||
            mediaSizeBytes != null || mediaFileId != null || mediaServerFile != null || mediaFileHash != null
        if (!hasMedia) {
            null
        } else {
            MessageMedia(
                remoteUrl = mediaRemoteUrl,
                localPath = null,
                fileName = mediaFileName,
                mimeType = mediaMimeType,
                sizeBytes = mediaSizeBytes,
                fileId = mediaFileId,
                serverFile = mediaServerFile,
                fileHash = mediaFileHash,
            )
        }
    }.getOrNull(),
)

private fun Contact.toDto(): BackupContact = BackupContact(
    type = type.name,
    targetId = targetId,
    title = title,
    subtitle = subtitle,
    updatedAt = updatedAt,
)

private fun BackupContact.toModel(): Contact = Contact(
    accountId = "",
    type = parseConversationType(type),
    targetId = targetId,
    title = title,
    subtitle = subtitle,
    updatedAt = updatedAt,
)

private fun parseConversationType(value: String): ConversationType =
    if (value == ConversationType.GROUP.name) ConversationType.GROUP else ConversationType.PRIVATE
