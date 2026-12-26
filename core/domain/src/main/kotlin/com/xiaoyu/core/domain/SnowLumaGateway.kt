package com.xiaoyu.core.domain

import com.xiaoyu.core.model.BotProfile
import com.xiaoyu.core.model.ConnectionStatus
import com.xiaoyu.core.model.ConversationType
import com.xiaoyu.core.model.IncomingMessage
import com.xiaoyu.core.model.MediaSendResult
import com.xiaoyu.core.model.MessageKind
import com.xiaoyu.core.model.OutgoingMedia
import com.xiaoyu.core.model.RosterContact
import com.xiaoyu.core.model.SnowLumaConfig
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow

/** 网络端口：core:network 的 OneBot 客户端实现它，数据层只依赖这个接口。 */
interface SnowLumaGateway {
    val events: SharedFlow<IncomingMessage>
    val isConnected: Boolean

    suspend fun connect(config: SnowLumaConfig)

    /** 挂起直到当前 WebSocket 关闭。 */
    suspend fun awaitClosed()

    /** 立即关闭连接（不挂起）。 */
    fun closeNow()

    suspend fun getLoginInfo(): BotProfile
    suspend fun getFriendList(): List<RosterContact>
    suspend fun getGroupList(): List<RosterContact>

    suspend fun getFriendHistory(
        userId: Long,
        anchorMessageId: Long?,
        count: Int,
    ): List<IncomingMessage>

    suspend fun getGroupHistory(
        groupId: Long,
        anchorMessageId: Long?,
        count: Int,
    ): List<IncomingMessage>

    suspend fun sendPrivateMessage(userId: Long, text: String): Long
    suspend fun sendGroupMessage(groupId: Long, text: String): Long

    /** 上传本地图片/文件并发送到私聊；失败抛出 SnowLumaException。 */
    suspend fun sendPrivateMedia(userId: Long, media: OutgoingMedia): MediaSendResult

    /** 上传本地图片/文件并发送到群聊；失败抛出 SnowLumaException。 */
    suspend fun sendGroupMedia(groupId: Long, media: OutgoingMedia): MediaSendResult

    /**
     * 当消息段里没有可直接下载的 HTTP 地址时，向 SnowLuma 询问图片/文件的下载地址。
     * 查不到时返回 null，不抛异常。
     */
    suspend fun resolveMediaUrl(
        type: ConversationType,
        targetId: Long,
        kind: MessageKind,
        serverFile: String?,
        fileId: String?,
        fileHash: String?,
    ): String?
}

/** 应用层的连接服务：把网络、会话、同步、发送串成一条线。 */
interface SnowLumaConnection {
    val status: StateFlow<ConnectionStatus>
    val isSyncing: StateFlow<Boolean>
    val lastSyncError: StateFlow<String?>
    val lastSyncedAt: StateFlow<Long?>

    suspend fun connect(accountId: String, config: SnowLumaConfig)
    suspend fun disconnect(accountId: String)

    /** 使用已保存的配置重新连接；手动断开后也用它恢复。 */
    suspend fun reconnect()

    suspend fun syncNow()

    /** 打开聊天页时拉取最近一页历史；返回本页条数。失败会抛出异常，由界面温和提示。 */
    suspend fun refreshConversation(accountId: String, conversationId: String): Int

    /** 向上翻页；返回是否可能还有更早的消息。 */
    suspend fun loadOlder(accountId: String, conversationId: String, pageSize: Int = 30): Boolean

    /** 发送文本消息，返回 SnowLuma 的 message_id；失败抛出异常。 */
    suspend fun sendText(
        accountId: String,
        type: ConversationType,
        targetId: Long,
        text: String,
    ): Long

    /** 上传并发送本地图片/文件，失败抛出异常。 */
    suspend fun sendMedia(
        accountId: String,
        type: ConversationType,
        targetId: Long,
        media: OutgoingMedia,
    ): MediaSendResult

    /**
     * 下载消息里的图片/文件到 App 私有目录并记录 localPath；返回本机路径。
     * 失败抛出异常，由界面温和提示。
     */
    suspend fun downloadMedia(
        accountId: String,
        conversationId: String,
        message: com.xiaoyu.core.model.ChatMessage,
    ): String
}

open class SnowLumaException(message: String, cause: Throwable? = null) : Exception(message, cause)

class SnowLumaConnectionException(message: String, cause: Throwable? = null) : SnowLumaException(message, cause)

class SnowLumaTimeoutException(message: String, cause: Throwable? = null) : SnowLumaException(message, cause)

class SnowLumaProtocolException(message: String, cause: Throwable? = null) : SnowLumaException(message, cause)

class SnowLumaApiException(
    val retcode: Long,
    val wording: String?,
) : SnowLumaException(wording?.takeIf { it.isNotBlank() } ?: "SnowLuma 返回错误（$retcode）")
