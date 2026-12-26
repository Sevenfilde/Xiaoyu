package com.xiaoyu.core.data

import androidx.room.withTransaction
import com.xiaoyu.core.database.ContactEntity
import com.xiaoyu.core.database.ConversationEntity
import com.xiaoyu.core.database.MessageEntity
import com.xiaoyu.core.database.XiaoyuDatabase
import com.xiaoyu.core.domain.ChatBackupRepository
import com.xiaoyu.core.model.AccountBackup
import com.xiaoyu.core.model.ChatMessage
import com.xiaoyu.core.model.Contact
import com.xiaoyu.core.model.Conversation
import com.xiaoyu.core.model.ConversationType
import com.xiaoyu.core.model.MessageStatus
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 以 Room 为唯一数据源的账号级快照：
 * - 导出：当前账号的会话、消息、联系人；
 * - 恢复：单事务内清空当前账号旧数据再写入备份，保证重复恢复结果一致。
 */
class ChatBackupRepositoryImpl(
    private val database: XiaoyuDatabase,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : ChatBackupRepository {

    private val conversationDao = database.conversationDao()
    private val messageDao = database.messageDao()
    private val contactDao = database.contactDao()

    override suspend fun exportAccount(accountId: String): AccountBackup = withContext(ioDispatcher) {
        AccountBackup(
            accountId = accountId,
            exportedAt = System.currentTimeMillis(),
            conversations = conversationDao.all(accountId).map { it.toDomain() },
            messages = messageDao.all(accountId).map { it.toDomain() },
            contacts = contactDao.all(accountId).map { it.toDomain() },
        )
    }

    override suspend fun restoreAccount(backup: AccountBackup) {
        val accountId = backup.accountId
        database.withTransaction {
            messageDao.deleteAll(accountId)
            conversationDao.deleteAll(accountId)
            contactDao.deleteAll(accountId)

            conversationDao.insertAll(
                backup.conversations.map { conversation ->
                    conversation.copy(accountId = accountId).toEntity()
                },
            )
            // 按原顺序重新分配本地自增 ID，保持同一秒内消息的先后关系；
            // 备份里的“发送中”在恢复后已不可能继续发送，降级为“失败”让用户可以重试。
            val orderedMessages = backup.messages.sortedWith(
                compareBy<ChatMessage> { it.timestamp }.thenBy { it.localId },
            )
            messageDao.insertAll(
                orderedMessages.map { message ->
                    message.copy(
                        localId = 0,
                        accountId = accountId,
                        status = if (message.status == MessageStatus.SENDING) {
                            MessageStatus.FAILED
                        } else {
                            message.status
                        },
                        // 旧设备的本机媒体路径不可用，恢复后清空，让界面重新按远端地址下载。
                        media = message.media?.copy(localPath = null),
                    ).toEntity()
                },
            )
            contactDao.upsertAll(
                backup.contacts.map { contact -> contact.copy(accountId = accountId).toEntity() },
            )
        }
    }
}

private fun ConversationEntity.toDomain(): Conversation = Conversation(
    id = id,
    accountId = accountId,
    type = parseType(type),
    targetId = targetId,
    title = title,
    lastMessage = lastMessage,
    lastMessageTime = lastMessageTime,
    unreadCount = unreadCount,
    updatedAt = updatedAt,
)

private fun ChatMessage.toEntity(): MessageEntity = MessageEntity(
    localId = localId,
    accountId = accountId,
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
    mediaRemoteUrl = media?.remoteUrl,
    mediaLocalPath = media?.localPath,
    mediaFileName = media?.fileName,
    mediaMimeType = media?.mimeType,
    mediaSizeBytes = media?.sizeBytes,
    mediaFileId = media?.fileId,
    mediaServerFile = media?.serverFile,
    mediaFileHash = media?.fileHash,
)

private fun Conversation.toEntity(): ConversationEntity = ConversationEntity(
    accountId = accountId,
    id = id,
    type = type.name,
    targetId = targetId,
    title = title,
    lastMessage = lastMessage,
    lastMessageTime = lastMessageTime,
    unreadCount = unreadCount,
    updatedAt = updatedAt,
)

private fun MessageEntity.toDomain(): ChatMessage = ChatMessage(
    localId = localId,
    accountId = accountId,
    conversationId = conversationId,
    remoteId = remoteId,
    senderId = senderId,
    senderName = senderName,
    isSelf = isSelf,
    text = text,
    timestamp = timestamp,
    status = runCatching { MessageStatus.valueOf(status) }.getOrDefault(MessageStatus.RECEIVED),
    isGroup = isGroup,
    kind = runCatching { com.xiaoyu.core.model.MessageKind.valueOf(kind) }
        .getOrDefault(com.xiaoyu.core.model.MessageKind.TEXT),
    media = toMediaOrNull(),
)

private fun ContactEntity.toDomain(): Contact = Contact(
    accountId = accountId,
    type = parseType(type),
    targetId = targetId,
    title = title,
    subtitle = subtitle,
    updatedAt = updatedAt,
)

private fun Contact.toEntity(): ContactEntity = ContactEntity(
    accountId = accountId,
    type = type.name,
    targetId = targetId,
    title = title,
    subtitle = subtitle,
    updatedAt = updatedAt,
)

private fun parseType(value: String): ConversationType =
    if (value == ConversationType.GROUP.name) ConversationType.GROUP else ConversationType.PRIVATE
