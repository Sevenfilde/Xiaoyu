package com.xiaoyu.core.model

/** 本机邮箱账号。密码只以哈希形式保存在本机。 */
data class Account(
    val email: String,
    val createdAt: Long,
)

enum class ConversationType { PRIVATE, GROUP }

/** 会话是消息列表里的“一行”，只承载聊天需要的最小信息。 */
data class Conversation(
    val id: String,
    val accountId: String,
    val type: ConversationType,
    val targetId: Long,
    val title: String,
    val lastMessage: String,
    val lastMessageTime: Long,
    val unreadCount: Int,
    val updatedAt: Long,
)

enum class MessageStatus { SENDING, SENT, FAILED, RECEIVED }

enum class MessageKind { TEXT, IMAGE, FILE, OTHER }

/**
 * 图片/文件的元数据。localPath 只指向 App 私有目录里的副本；
 * 接收方未下载时先保存 remoteUrl / fileId，等用户打开或自动加载时再落盘。
 */
data class MessageMedia(
    val remoteUrl: String? = null,
    val localPath: String? = null,
    val fileName: String? = null,
    val mimeType: String? = null,
    val sizeBytes: Long? = null,
    val fileId: String? = null,
    val serverFile: String? = null,
    val fileHash: String? = null,
)

/** 从系统文件选择器导入到 App 私有目录后的结果。 */
data class ImportedMedia(
    val localPath: String,
    val fileName: String,
    val mimeType: String?,
    val sizeBytes: Long,
)

/** 发送端待上传的本地媒体。 */
data class OutgoingMedia(
    val kind: MessageKind,
    val localPath: String,
    val fileName: String,
    val mimeType: String? = null,
)

/** 媒体发送回执：图片返回 message_id；文件返回 file_id（不同协议端可能两者只给其一）。 */
data class MediaSendResult(
    val messageId: Long? = null,
    val fileId: String? = null,
)

data class ChatMessage(
    val localId: Long = 0,
    val accountId: String,
    val conversationId: String,
    val remoteId: Long?,
    val senderId: Long,
    val senderName: String,
    val isSelf: Boolean,
    val text: String,
    val timestamp: Long,
    val status: MessageStatus,
    val isGroup: Boolean,
    val kind: MessageKind = MessageKind.TEXT,
    val media: MessageMedia? = null,
)

/** 从 SnowLuma 同步下来的好友 / 群资料，用来给会话起名字，不直接出现在消息列表里。 */
data class RosterContact(
    val type: ConversationType,
    val targetId: Long,
    val title: String,
    val subtitle: String = "",
)

data class Contact(
    val accountId: String,
    val type: ConversationType,
    val targetId: Long,
    val title: String,
    val subtitle: String,
    val updatedAt: Long,
)

data class BotProfile(
    val userId: Long,
    val nickname: String,
)

data class SnowLumaConfig(
    val wsUrl: String,
    val accessToken: String = "",
)

enum class ConnectionState {
    NOT_CONFIGURED,
    DISCONNECTED,
    CONNECTING,
    CONNECTED,
    RECONNECTING,
}

data class ConnectionStatus(
    val state: ConnectionState,
    val bot: BotProfile? = null,
    val message: String? = null,
    val connectedAt: Long? = null,
) {
    val isConnected: Boolean get() = state == ConnectionState.CONNECTED
    val isBusy: Boolean get() = state == ConnectionState.CONNECTING || state == ConnectionState.RECONNECTING
}

/** 从 OneBot 事件或历史记录中归一化出来的一条消息。 */
data class IncomingMessage(
    val type: ConversationType,
    val peerId: Long,
    val remoteId: Long,
    val senderId: Long,
    val senderName: String,
    val text: String,
    val timestamp: Long,
    val isSelf: Boolean,
    val selfId: Long,
    val kind: MessageKind = MessageKind.TEXT,
    val media: MessageMedia? = null,
)
