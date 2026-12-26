package com.xiaoyu.core.data

import com.xiaoyu.core.domain.AuthRepository
import com.xiaoyu.core.domain.ChatMediaStore
import com.xiaoyu.core.domain.ChatRepository
import com.xiaoyu.core.domain.ConfigRepository
import com.xiaoyu.core.domain.SnowLumaConnection
import com.xiaoyu.core.domain.SnowLumaConnectionException
import com.xiaoyu.core.domain.SnowLumaGateway
import com.xiaoyu.core.model.BotProfile
import com.xiaoyu.core.model.ChatMessage
import com.xiaoyu.core.model.ConnectionState
import com.xiaoyu.core.model.ConnectionStatus
import com.xiaoyu.core.model.Conversation
import com.xiaoyu.core.model.ConversationIds
import com.xiaoyu.core.model.ConversationType
import com.xiaoyu.core.model.MediaSendResult
import com.xiaoyu.core.model.MessageKind
import com.xiaoyu.core.model.OutgoingMedia
import com.xiaoyu.core.model.SnowLumaConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * 连接的总导演：
 * - 跟着登录会话自动连接 / 断开；
 * - 一条 WebSocket 断开后按 1s → 2s → 4s → 8s → 15s → 30s 退避重连；
 * - 连上后同步好友 / 群资料，并补拉最近会话的历史消息；
 * - 把网关事件交给 ChatRepository 落盘。
 */
class ConnectionManager(
    private val authRepository: AuthRepository,
    private val configRepository: ConfigRepository,
    private val chatRepository: ChatRepository,
    private val gateway: SnowLumaGateway,
    private val mediaStore: ChatMediaStore,
    private val scope: CoroutineScope,
) : SnowLumaConnection {

    private val _status = MutableStateFlow(ConnectionStatus(ConnectionState.DISCONNECTED))
    override val status: StateFlow<ConnectionStatus> = _status.asStateFlow()

    private val _isSyncing = MutableStateFlow(false)
    override val isSyncing: StateFlow<Boolean> = _isSyncing.asStateFlow()

    private val _lastSyncError = MutableStateFlow<String?>(null)
    override val lastSyncError: StateFlow<String?> = _lastSyncError.asStateFlow()

    private val _lastSyncedAt = MutableStateFlow<Long?>(null)
    override val lastSyncedAt: StateFlow<Long?> = _lastSyncedAt.asStateFlow()

    private val restartMutex = Mutex()
    private val syncMutex = Mutex()

    private var started = false
    private var connectionJob: Job? = null

    @Volatile
    private var activeAccountId: String? = null

    @Volatile
    private var activeConfig: SnowLumaConfig? = null

    @Volatile
    private var activeBot: BotProfile? = null

    fun start() {
        if (started) return
        started = true

        scope.launch {
            gateway.events.collect { incoming ->
                val accountId = activeAccountId ?: return@collect
                if (activeConfig == null) return@collect
                runCatching { chatRepository.saveIncoming(accountId, incoming) }
            }
        }

        scope.launch {
            authRepository.session.collect { account ->
                onSessionChanged(account?.email)
            }
        }
    }

    private suspend fun onSessionChanged(email: String?) {
        if (email == null) {
            restartMutex.withLock {
                stopLocked()
                activeAccountId = null
                _status.value = ConnectionStatus(ConnectionState.DISCONNECTED)
            }
            return
        }

        val config = configRepository.load(email)
        restartMutex.withLock {
            connectionJob?.cancelAndJoin()
            connectionJob = null
            gateway.closeNow()
            activeAccountId = email
            activeConfig = null
            activeBot = null
            _lastSyncError.value = null
            _isSyncing.value = false
            if (config == null) {
                _status.value = ConnectionStatus(ConnectionState.NOT_CONFIGURED)
            } else {
                activeConfig = config
                _status.value = ConnectionStatus(ConnectionState.CONNECTING)
                connectionJob = scope.launch { runConnection(email, config) }
            }
        }
    }

    override suspend fun connect(accountId: String, config: SnowLumaConfig) {
        configRepository.save(accountId, config)
        restartMutex.withLock {
            connectionJob?.cancelAndJoin()
            connectionJob = null
            gateway.closeNow()
            activeAccountId = accountId
            activeConfig = config
            activeBot = null
            _lastSyncError.value = null
            _isSyncing.value = false
            _status.value = ConnectionStatus(ConnectionState.CONNECTING)
            connectionJob = scope.launch { runConnection(accountId, config) }
        }
    }

    override suspend fun disconnect(accountId: String) {
        restartMutex.withLock {
            stopLocked()
            activeAccountId = accountId
            _status.value = ConnectionStatus(ConnectionState.DISCONNECTED, message = "已断开连接")
        }
    }

    override suspend fun reconnect() {
        val accountId = activeAccountId ?: return
        val config = configRepository.load(accountId)
        if (config == null) {
            restartMutex.withLock {
                _status.value = ConnectionStatus(ConnectionState.NOT_CONFIGURED)
            }
            return
        }
        connect(accountId, config)
    }

    override suspend fun syncNow() {
        val accountId = activeAccountId ?: return
        if (!gateway.isConnected) return
        syncSafely(accountId)
    }

    override suspend fun refreshConversation(accountId: String, conversationId: String): Int {
        val conversation = chatRepository.getConversation(accountId, conversationId) ?: return 0
        val parsed = ConversationIds.parse(conversationId) ?: return 0
        val history = fetchHistory(parsed.type, parsed.targetId, anchorMessageId = null, count = PAGE_SIZE)
        if (history.isNotEmpty()) {
            chatRepository.mergeHistory(accountId, conversation.id, history, countUnread = false)
        }
        return history.size
    }

    override suspend fun loadOlder(accountId: String, conversationId: String, pageSize: Int): Boolean {
        val anchor = chatRepository.oldestRemoteMessage(accountId, conversationId)?.remoteId ?: return false
        val parsed = ConversationIds.parse(conversationId) ?: return false
        val history = fetchHistory(parsed.type, parsed.targetId, anchorMessageId = anchor, count = pageSize)
        if (history.isEmpty()) return false
        val inserted = chatRepository.mergeHistory(accountId, conversationId, history, countUnread = false)
        // 服务端把锚点消息也包含在本页里，所以“本页满且确实带来了新消息”才认为可能还有更早的。
        return inserted > 0 && history.size >= pageSize
    }

    override suspend fun sendText(
        accountId: String,
        type: ConversationType,
        targetId: Long,
        text: String,
    ): Long {
        if (activeAccountId != accountId) throw SnowLumaConnectionException("登录账号已变化，请重试")
        if (!gateway.isConnected) throw SnowLumaConnectionException("尚未连接到 SnowLuma")
        return when (type) {
            ConversationType.PRIVATE -> gateway.sendPrivateMessage(targetId, text)
            ConversationType.GROUP -> gateway.sendGroupMessage(targetId, text)
        }
    }

    override suspend fun sendMedia(
        accountId: String,
        type: ConversationType,
        targetId: Long,
        media: OutgoingMedia,
    ): MediaSendResult {
        if (activeAccountId != accountId) throw SnowLumaConnectionException("登录账号已变化，请重试")
        if (!gateway.isConnected) throw SnowLumaConnectionException("尚未连接到 SnowLuma")
        return when (type) {
            ConversationType.PRIVATE -> gateway.sendPrivateMedia(targetId, media)
            ConversationType.GROUP -> gateway.sendGroupMedia(targetId, media)
        }
    }

    override suspend fun downloadMedia(
        accountId: String,
        conversationId: String,
        message: ChatMessage,
    ): String {
        if (activeAccountId != accountId) throw SnowLumaConnectionException("登录账号已变化，请重试")
        val media = message.media ?: throw SnowLumaConnectionException("消息里没有可下载的文件")
        val directUrl = media.remoteUrl?.takeIf { it.startsWith("http://", true) || it.startsWith("https://", true) }
        val url = directUrl ?: run {
            if (!gateway.isConnected) throw SnowLumaConnectionException("尚未连接到 SnowLuma，无法获取下载地址")
            val parsed = ConversationIds.parse(conversationId)
                ?: throw SnowLumaConnectionException("会话标识不正确")
            gateway.resolveMediaUrl(
                type = parsed.type,
                targetId = parsed.targetId,
                kind = message.kind,
                serverFile = media.serverFile,
                fileId = media.fileId,
                fileHash = media.fileHash,
            )
        } ?: throw SnowLumaConnectionException("暂时无法获取下载地址，请稍后重试")

        val imported = mediaStore.download(
            accountId = accountId,
            remoteUrl = url,
            fileName = media.fileName,
            mimeType = media.mimeType,
        )
        chatRepository.setMediaLocalPath(message.localId, imported.localPath)
        return imported.localPath
    }

    private suspend fun stopLocked() {
        connectionJob?.cancelAndJoin()
        connectionJob = null
        gateway.closeNow()
        activeConfig = null
        activeBot = null
        _lastSyncError.value = null
        _isSyncing.value = false
    }

    private suspend fun runConnection(accountId: String, config: SnowLumaConfig) {
        var attempt = 0
        var lastError: String? = null
        try {
            while (currentCoroutineContext().isActive) {
                val state = if (attempt == 0) ConnectionState.CONNECTING else ConnectionState.RECONNECTING
                _status.value = ConnectionStatus(state = state, message = if (attempt == 0) null else lastError)
                try {
                    gateway.connect(config)
                    val bot = gateway.getLoginInfo()
                    activeBot = bot
                    attempt = 0
                    lastError = null
                    _status.value = ConnectionStatus(
                        state = ConnectionState.CONNECTED,
                        bot = bot,
                        connectedAt = System.currentTimeMillis(),
                    )
                    syncSafely(accountId)
                    gateway.awaitClosed()
                    // 服务端正常关闭：不等待，立刻进入重连。
                    attempt = 1
                    lastError = "连接已断开，正在重连…"
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (error: Throwable) {
                    gateway.closeNow()
                    attempt += 1
                    lastError = ConnectionErrors.describe(error)
                    _status.value = ConnectionStatus(
                        state = ConnectionState.RECONNECTING,
                        message = lastError,
                    )
                    delay(backoffMillis(attempt))
                }
            }
        } finally {
            gateway.closeNow()
        }
    }

    private suspend fun syncSafely(accountId: String) {
        if (!syncMutex.tryLock()) return
        _isSyncing.value = true
        try {
            performSync(accountId)
            _lastSyncError.value = null
            _lastSyncedAt.value = System.currentTimeMillis()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Throwable) {
            _lastSyncError.value = ConnectionErrors.describe(error)
        } finally {
            _isSyncing.value = false
            syncMutex.unlock()
        }
    }

    private suspend fun performSync(accountId: String) {
        var rosterError: Throwable? = null
        var rosterSuccess = 0

        val friends = runCatching { gateway.getFriendList() }
            .onFailure { rosterError = it }
            .getOrNull()
        if (friends != null) rosterSuccess += 1

        val groups = runCatching { gateway.getGroupList() }
            .onFailure { rosterError = rosterError ?: it }
            .getOrNull()
        if (groups != null) rosterSuccess += 1

        if (rosterSuccess == 0 && rosterError != null) throw rosterError!!

        val roster = buildList {
            friends?.let { addAll(it) }
            groups?.let { addAll(it) }
        }
        if (roster.isNotEmpty()) chatRepository.saveRoster(accountId, roster)

        val recent = chatRepository.recentConversations(accountId, SYNC_RECENT_LIMIT)
        if (recent.isEmpty()) return

        var historySuccess = 0
        var historyError: Throwable? = null
        for (conversation in recent) {
            if (!gateway.isConnected) break
            val result = runCatching { refreshLatest(accountId, conversation, count = SYNC_PAGE_SIZE) }
            if (result.isSuccess) {
                historySuccess += 1
            } else {
                val error = result.exceptionOrNull()
                if (error is CancellationException) throw error
                historyError = historyError ?: error
            }
        }
        if (historySuccess == 0 && historyError != null) throw historyError
    }

    private suspend fun refreshLatest(accountId: String, conversation: Conversation, count: Int) {
        val parsed = ConversationIds.parse(conversation.id) ?: return
        val history = fetchHistory(parsed.type, parsed.targetId, anchorMessageId = null, count = count)
        if (history.isNotEmpty()) {
            chatRepository.mergeHistory(accountId, conversation.id, history, countUnread = true)
        }
    }

    private suspend fun fetchHistory(
        type: ConversationType,
        targetId: Long,
        anchorMessageId: Long?,
        count: Int,
    ) = when (type) {
        ConversationType.PRIVATE -> gateway.getFriendHistory(targetId, anchorMessageId, count)
        ConversationType.GROUP -> gateway.getGroupHistory(targetId, anchorMessageId, count)
    }

    private fun backoffMillis(attempt: Int): Long = when (attempt) {
        1 -> 1_000L
        2 -> 2_000L
        3 -> 4_000L
        4 -> 8_000L
        5 -> 15_000L
        else -> 30_000L
    }

    private companion object {
        const val SYNC_RECENT_LIMIT = 20
        const val SYNC_PAGE_SIZE = 20
        const val PAGE_SIZE = 30
    }
}

private suspend fun Job?.cancelAndJoin() {
    this?.cancel()
    this?.join()
}
