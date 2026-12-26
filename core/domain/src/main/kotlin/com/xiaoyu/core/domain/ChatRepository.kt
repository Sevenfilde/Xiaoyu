package com.xiaoyu.core.domain

import com.xiaoyu.core.model.ChatMessage
import com.xiaoyu.core.model.Contact
import com.xiaoyu.core.model.Conversation
import com.xiaoyu.core.model.ConversationType
import com.xiaoyu.core.model.IncomingMessage
import com.xiaoyu.core.model.MessageKind
import com.xiaoyu.core.model.MessageMedia
import com.xiaoyu.core.model.RosterContact
import kotlinx.coroutines.flow.Flow

/**
 * 本机聊天数据的唯一入口。
 * 会话列表、消息、通讯录资料、发送状态都在这里落盘，界面只观察 Flow。
 */
interface ChatRepository {
    fun observeConversations(accountId: String): Flow<List<Conversation>>
    fun observeConversation(accountId: String, conversationId: String): Flow<Conversation?>
    fun observeMessages(accountId: String, conversationId: String): Flow<List<ChatMessage>>
    fun observeContacts(accountId: String): Flow<List<Contact>>

    suspend fun ensureConversation(
        accountId: String,
        type: ConversationType,
        targetId: Long,
        title: String,
    ): Conversation

    suspend fun getConversation(accountId: String, conversationId: String): Conversation?
    suspend fun recentConversations(accountId: String, limit: Int): List<Conversation>

    suspend fun saveRoster(accountId: String, roster: List<RosterContact>)

    /** 实时消息落盘；按 remoteId 去重。返回 true 表示确实是新消息。 */
    suspend fun saveIncoming(accountId: String, incoming: IncomingMessage): Boolean

    /** 合并历史消息；返回本次新增的条数。countUnread 为 false 时不增加未读（例如正在聊天页）。 */
    suspend fun mergeHistory(
        accountId: String,
        conversationId: String,
        messages: List<IncomingMessage>,
        countUnread: Boolean,
    ): Int

    suspend fun oldestRemoteMessage(accountId: String, conversationId: String): ChatMessage?

    suspend fun markRead(accountId: String, conversationId: String)

    /** 当前正停留在哪个会话；用于避免给正在阅读的聊天增加未读。 */
    fun setActiveConversation(conversationId: String?)
    fun clearActiveConversation(conversationId: String)

    suspend fun enqueueOutgoing(
        accountId: String,
        conversationId: String,
        text: String,
        senderName: String,
        kind: MessageKind = MessageKind.TEXT,
        media: MessageMedia? = null,
    ): ChatMessage

    suspend fun markOutgoingSending(localId: Long)
    suspend fun markOutgoingSent(localId: Long, remoteId: Long, timestamp: Long)

    /** 文件消息没有 message_id 时以 file_id 作为发送回执。 */
    suspend fun markOutgoingFileSent(localId: Long, fileId: String?, remoteId: Long?)

    suspend fun markOutgoingFailed(localId: Long)

    /** 图片/文件下载或导入完成后，记录 App 私有目录中的副本路径。 */
    suspend fun setMediaLocalPath(localId: Long, localPath: String)
}
