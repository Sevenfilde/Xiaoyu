package com.xiaoyu.core.data

import androidx.room.withTransaction
import com.xiaoyu.core.database.ContactEntity
import com.xiaoyu.core.database.ConversationEntity
import com.xiaoyu.core.database.XiaoyuDatabase
import com.xiaoyu.core.database.MessageEntity
import com.xiaoyu.core.domain.ChatRepository
import com.xiaoyu.core.model.ChatMessage
import com.xiaoyu.core.model.Contact
import com.xiaoyu.core.model.Conversation
import com.xiaoyu.core.model.ConversationIds
import com.xiaoyu.core.model.ConversationType
import com.xiaoyu.core.model.IncomingMessage
import com.xiaoyu.core.model.MessageKind
import com.xiaoyu.core.model.MessageMedia
import com.xiaoyu.core.model.MessageStatus
import com.xiaoyu.core.model.RosterContact
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * 本机聊天仓库。所有多表写入都放在 Room 事务里：
 * 一条新消息 = 插入消息 + 更新会话最后一条 + 未读数。
 */
class ChatRepositoryImpl(
    private val database: XiaoyuDatabase,
) : ChatRepository {

    private val conversationDao = database.conversationDao()
    private val messageDao = database.messageDao()
    private val contactDao = database.contactDao()

    @Volatile
    private var activeConversationId: String? = null

    override fun observeConversations(accountId: String): Flow<List<Conversation>> =
        conversationDao.observeAll(accountId).map { rows -> rows.map { it.toDomain() } }

    override fun observeConversation(accountId: String, conversationId: String): Flow<Conversation?> =
        conversationDao.observe(accountId, conversationId).map { it?.toDomain() }

    override fun observeMessages(accountId: String, conversationId: String): Flow<List<ChatMessage>> =
        messageDao.observe(accountId, conversationId).map { rows -> rows.map { it.toDomain() } }

    override fun observeContacts(accountId: String): Flow<List<Contact>> =
        contactDao.observeAll(accountId).map { rows -> rows.map { it.toDomain() } }

    override suspend fun ensureConversation(
        accountId: String,
        type: ConversationType,
        targetId: Long,
        title: String,
    ): Conversation = database.withTransaction {
        val id = ConversationIds.of(type, targetId)
        val now = System.currentTimeMillis()
        val cleanTitle = title.trim().ifBlank { defaultTitle(type, targetId) }
        val existing = conversationDao.find(accountId, id)
        if (existing != null) {
            if (existing.title != cleanTitle) {
                conversationDao.updateTitle(accountId, id, cleanTitle, now)
                existing.copy(title = cleanTitle, updatedAt = now).toDomain()
            } else {
                existing.toDomain()
            }
        } else {
            val entity = ConversationEntity(
                accountId = accountId,
                id = id,
                type = type.name,
                targetId = targetId,
                title = cleanTitle,
                lastMessage = "",
                lastMessageTime = 0L,
                unreadCount = 0,
                updatedAt = now,
            )
            conversationDao.insertIgnore(entity)
            entity.toDomain()
        }
    }

    override suspend fun getConversation(accountId: String, conversationId: String): Conversation? =
        conversationDao.find(accountId, conversationId)?.toDomain()

    override suspend fun recentConversations(accountId: String, limit: Int): List<Conversation> =
        conversationDao.recent(accountId, limit).map { it.toDomain() }

    override suspend fun saveRoster(accountId: String, roster: List<RosterContact>) {
        if (roster.isEmpty()) return
        database.withTransaction {
            val now = System.currentTimeMillis()
            contactDao.upsertAll(
                roster.map {
                    ContactEntity(
                        accountId = accountId,
                        type = it.type.name,
                        targetId = it.targetId,
                        title = it.title,
                        subtitle = it.subtitle,
                        updatedAt = now,
                    )
                },
            )
            for (item in roster) {
                val conversationId = ConversationIds.of(item.type, item.targetId)
                val existing = conversationDao.find(accountId, conversationId) ?: continue
                if (item.title.isNotBlank() && existing.title != item.title) {
                    conversationDao.updateTitle(accountId, conversationId, item.title, now)
                }
            }
        }
    }

    override suspend fun saveIncoming(accountId: String, incoming: IncomingMessage): Boolean =
        database.withTransaction {
            if (messageDao.findByRemoteId(accountId, incoming.remoteId) != null) {
                return@withTransaction false
            }
            // 文件消息可能先由本地上传拿到 file_id，随后服务端回显同一条文件消息；
            // 用 file_id 对齐本地占位行，避免出现两条重复的文件卡片。
            val incomingMedia = incoming.media
            val incomingFileId = incomingMedia?.fileId
            if (incoming.kind == MessageKind.FILE && !incomingFileId.isNullOrBlank()) {
                val existing = messageDao.findUnboundOutgoingFile(
                    accountId = accountId,
                    fileId = incomingFileId,
                    timestamp = System.currentTimeMillis() / 1000,
                )
                if (existing != null) {
                    messageDao.attachRemoteId(existing.localId, incoming.remoteId)
                    incomingMedia.remoteUrl?.takeIf { it.isNotBlank() }?.let { url ->
                        messageDao.attachMediaRemoteUrl(existing.localId, url)
                    }
                    return@withTransaction false
                }
            }
            val conversationId = ConversationIds.of(incoming.type, incoming.peerId)
            val now = System.currentTimeMillis()
            // OneBot 的时间戳只有秒级精度；本地发送时间也统一截断到秒，
            // 避免“同一秒内先发后收”的消息在排序与预览里被误判为更旧。
            val timestamp = normalizeToSeconds(incoming.timestamp)
            val conversation = findOrCreateConversation(
                accountId = accountId,
                type = incoming.type,
                targetId = incoming.peerId,
                fallbackTitle = incoming.senderName,
                now = now,
            )
            val rowId = messageDao.insertIgnore(
                incoming.toEntity(
                    accountId = accountId,
                    conversationId = conversationId,
                    timestamp = timestamp,
                    status = MessageStatus.RECEIVED,
                    isGroup = incoming.type == ConversationType.GROUP,
                ),
            )
            if (rowId == -1L) return@withTransaction false

            val isNewest = timestamp >= conversation.lastMessageTime
            val shouldCountUnread = !incoming.isSelf && activeConversationId != conversationId
            conversationDao.update(
                conversation.copy(
                    lastMessage = if (isNewest) incoming.text else conversation.lastMessage,
                    lastMessageTime = if (isNewest) timestamp else conversation.lastMessageTime,
                    unreadCount = if (shouldCountUnread) conversation.unreadCount + 1 else conversation.unreadCount,
                    updatedAt = now,
                ),
            )
            true
        }

    override suspend fun mergeHistory(
        accountId: String,
        conversationId: String,
        messages: List<IncomingMessage>,
        countUnread: Boolean,
    ): Int = database.withTransaction {
        val parsed = ConversationIds.parse(conversationId) ?: return@withTransaction 0
        val now = System.currentTimeMillis()
        var conversation = findOrCreateConversation(
            accountId = accountId,
            type = parsed.type,
            targetId = parsed.targetId,
            fallbackTitle = messages.firstOrNull { !it.isSelf }?.senderName.orEmpty(),
            now = now,
        )
        val isActive = activeConversationId == conversationId
        var inserted = 0
        var addedUnread = 0
        for (message in messages) {
            if (messageDao.findByRemoteId(accountId, message.remoteId) != null) continue
            val fileId = message.media?.fileId
            if (message.kind == MessageKind.FILE && !fileId.isNullOrBlank()) {
                val existing = messageDao.findUnboundOutgoingFile(
                    accountId = accountId,
                    fileId = fileId,
                    timestamp = System.currentTimeMillis() / 1000,
                )
                if (existing != null) {
                    messageDao.attachRemoteId(existing.localId, message.remoteId)
                    continue
                }
            }
            val rowId = messageDao.insertIgnore(
                message.toEntity(
                    accountId = accountId,
                    conversationId = conversationId,
                    timestamp = normalizeToSeconds(message.timestamp),
                    status = MessageStatus.RECEIVED,
                    isGroup = parsed.type == ConversationType.GROUP,
                ),
            )
            if (rowId != -1L) {
                inserted += 1
                if (!message.isSelf && countUnread && !isActive) addedUnread += 1
            }
        }
        if (inserted > 0) {
            val latest = messageDao.latest(accountId, conversationId)
            if (latest != null) {
                conversation = conversation.copy(
                    lastMessage = latest.text,
                    lastMessageTime = maxOf(conversation.lastMessageTime, latest.timestamp),
                    unreadCount = conversation.unreadCount + addedUnread,
                    updatedAt = now,
                )
                conversationDao.update(conversation)
            }
        }
        inserted
    }

    override suspend fun oldestRemoteMessage(accountId: String, conversationId: String): ChatMessage? =
        messageDao.oldestRemote(accountId, conversationId)?.toDomain()

    override suspend fun markRead(accountId: String, conversationId: String) {
        conversationDao.markRead(accountId, conversationId)
    }

    @Synchronized
    override fun setActiveConversation(conversationId: String?) {
        activeConversationId = conversationId
    }

    @Synchronized
    override fun clearActiveConversation(conversationId: String) {
        if (activeConversationId == conversationId) activeConversationId = null
    }

    override suspend fun enqueueOutgoing(
        accountId: String,
        conversationId: String,
        text: String,
        senderName: String,
        kind: MessageKind,
        media: MessageMedia?,
    ): ChatMessage = database.withTransaction {
        val conversation = conversationDao.find(accountId, conversationId)
            ?: error("会话不存在：$conversationId")
        val nowMs = System.currentTimeMillis()
        val timestamp = normalizeToSeconds(nowMs)
        val entity = MessageEntity(
            accountId = accountId,
            conversationId = conversationId,
            remoteId = null,
            senderId = 0L,
            senderName = senderName,
            isSelf = true,
            text = text,
            timestamp = timestamp,
            status = MessageStatus.SENDING.name,
            isGroup = conversation.type == ConversationType.GROUP.name,
            kind = kind.name,
        ).withMedia(media)
        val localId = messageDao.insertIgnore(entity)
        check(localId > 0) { "消息写入失败" }
        conversationDao.update(
            conversation.copy(
                lastMessage = text,
                lastMessageTime = maxOf(conversation.lastMessageTime, timestamp),
                updatedAt = nowMs,
            ),
        )
        entity.copy(localId = localId).toDomain()
    }

    override suspend fun markOutgoingSending(localId: Long) {
        messageDao.updateStatus(localId, MessageStatus.SENDING.name)
    }

    override suspend fun markOutgoingSent(localId: Long, remoteId: Long, timestamp: Long) {
        database.withTransaction {
            val local = messageDao.findById(localId) ?: return@withTransaction
            val duplicate = messageDao.findByRemoteId(local.accountId, remoteId)
            if (duplicate != null && duplicate.localId != localId) {
                // 服务端回显先到，本地待发送行让位给真实消息；但保留本地文件副本，界面无需重新下载。
                val localPath = local.mediaLocalPath
                if (duplicate.mediaLocalPath == null && !localPath.isNullOrBlank()) {
                    messageDao.updateMediaLocalPath(duplicate.localId, localPath)
                }
                messageDao.deleteById(localId)
            } else {
                messageDao.markSent(localId, remoteId, MessageStatus.SENT.name)
            }
            refreshConversationPreview(local.accountId, local.conversationId)
        }
    }

    override suspend fun markOutgoingFileSent(localId: Long, fileId: String?, remoteId: Long?) {
        database.withTransaction {
            val local = messageDao.findById(localId) ?: return@withTransaction
            val duplicate = fileId?.takeIf { it.isNotBlank() }?.let {
                messageDao.findRecentSelfFile(
                    accountId = local.accountId,
                    fileId = it,
                    timestamp = local.timestamp,
                    excludeLocalId = local.localId,
                )
            }
            if (duplicate != null && duplicate.localId != localId) {
                val localPath = local.mediaLocalPath
                if (duplicate.mediaLocalPath == null && !localPath.isNullOrBlank()) {
                    messageDao.updateMediaLocalPath(duplicate.localId, localPath)
                }
                messageDao.deleteById(localId)
            } else {
                messageDao.markFileSent(localId, fileId, remoteId, MessageStatus.SENT.name)
            }
            refreshConversationPreview(local.accountId, local.conversationId)
        }
    }

    override suspend fun markOutgoingFailed(localId: Long) {
        messageDao.updateStatus(localId, MessageStatus.FAILED.name)
    }

    override suspend fun setMediaLocalPath(localId: Long, localPath: String) {
        messageDao.updateMediaLocalPath(localId, localPath)
    }

    private suspend fun refreshConversationPreview(accountId: String, conversationId: String) {
        val conversation = conversationDao.find(accountId, conversationId) ?: return
        // 以数据库里的最新一条为准，避免同一秒内“发送回执晚于新消息到达”时预览被旧消息覆盖。
        val latest = messageDao.latest(accountId, conversationId) ?: return
        conversationDao.update(
            conversation.copy(
                lastMessage = latest.text,
                lastMessageTime = maxOf(conversation.lastMessageTime, latest.timestamp),
                updatedAt = System.currentTimeMillis(),
            ),
        )
    }

    private suspend fun findOrCreateConversation(
        accountId: String,
        type: ConversationType,
        targetId: Long,
        fallbackTitle: String,
        now: Long,
    ): ConversationEntity {
        val id = ConversationIds.of(type, targetId)
        conversationDao.find(accountId, id)?.let { return it }
        val contact = contactDao.find(accountId, type.name, targetId)
        val title = contact?.title?.takeIf { it.isNotBlank() }
            ?: fallbackTitle.trim().takeIf { it.isNotBlank() && it != "我" }
            ?: defaultTitle(type, targetId)
        val entity = ConversationEntity(
            accountId = accountId,
            id = id,
            type = type.name,
            targetId = targetId,
            title = title,
            lastMessage = "",
            lastMessageTime = 0L,
            unreadCount = 0,
            updatedAt = now,
        )
        conversationDao.insertIgnore(entity)
        return conversationDao.find(accountId, id) ?: entity
    }

    private fun defaultTitle(type: ConversationType, targetId: Long): String = when (type) {
        ConversationType.GROUP -> "群聊 $targetId"
        ConversationType.PRIVATE -> "好友 $targetId"
    }

    private fun normalizeToSeconds(timestampMs: Long): Long {
        val value = if (timestampMs <= 0L) System.currentTimeMillis() else timestampMs
        return (value / 1000L) * 1000L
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
    kind = runCatching { MessageKind.valueOf(kind) }.getOrDefault(MessageKind.TEXT),
    media = toMediaOrNull(),
)

internal fun MessageEntity.toMediaOrNull(): MessageMedia? {
    val hasMedia = mediaRemoteUrl != null || mediaLocalPath != null || mediaFileName != null ||
        mediaMimeType != null || mediaSizeBytes != null || mediaFileId != null ||
        mediaServerFile != null || mediaFileHash != null
    if (!hasMedia) return null
    return MessageMedia(
        remoteUrl = mediaRemoteUrl,
        localPath = mediaLocalPath,
        fileName = mediaFileName,
        mimeType = mediaMimeType,
        sizeBytes = mediaSizeBytes,
        fileId = mediaFileId,
        serverFile = mediaServerFile,
        fileHash = mediaFileHash,
    )
}

internal fun MessageEntity.withMedia(media: MessageMedia?): MessageEntity = copy(
    mediaRemoteUrl = media?.remoteUrl,
    mediaLocalPath = media?.localPath,
    mediaFileName = media?.fileName,
    mediaMimeType = media?.mimeType,
    mediaSizeBytes = media?.sizeBytes,
    mediaFileId = media?.fileId,
    mediaServerFile = media?.serverFile,
    mediaFileHash = media?.fileHash,
)

private fun IncomingMessage.toEntity(
    accountId: String,
    conversationId: String,
    timestamp: Long,
    status: MessageStatus,
    isGroup: Boolean,
): MessageEntity = MessageEntity(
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
).withMedia(media)

private fun ContactEntity.toDomain(): Contact = Contact(
    accountId = accountId,
    type = parseType(type),
    targetId = targetId,
    title = title,
    subtitle = subtitle,
    updatedAt = updatedAt,
)

private fun parseType(value: String): ConversationType =
    if (value == ConversationType.GROUP.name) ConversationType.GROUP else ConversationType.PRIVATE
