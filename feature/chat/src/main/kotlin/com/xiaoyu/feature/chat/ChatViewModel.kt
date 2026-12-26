package com.xiaoyu.feature.chat

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.xiaoyu.core.domain.AuthRepository
import com.xiaoyu.core.domain.ChatMediaStore
import com.xiaoyu.core.domain.ChatRepository
import com.xiaoyu.core.domain.SnowLumaConnection
import com.xiaoyu.core.model.ChatMessage
import com.xiaoyu.core.model.ConnectionState
import com.xiaoyu.core.model.ConnectionStatus
import com.xiaoyu.core.model.Conversation
import com.xiaoyu.core.model.MessageKind
import com.xiaoyu.core.model.MessageMedia
import com.xiaoyu.core.model.MessageStatus
import com.xiaoyu.core.model.OutgoingMedia
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File

data class OpenMediaRequest(
    val id: Long,
    val localPath: String,
    val mimeType: String?,
    val fileName: String?,
)

data class ChatUiState(
    val conversation: Conversation? = null,
    val messages: List<ChatMessage> = emptyList(),
    val connection: ConnectionStatus = ConnectionStatus(ConnectionState.DISCONNECTED),
    val input: String = "",
    val isLoadingHistory: Boolean = true,
    val isLoadingOlder: Boolean = false,
    val hasMoreHistory: Boolean = false,
    val notice: String? = null,
    val isImportingMedia: Boolean = false,
    val downloadingMediaIds: Set<Long> = emptySet(),
    val failedMediaIds: Set<Long> = emptySet(),
    val openMedia: OpenMediaRequest? = null,
) {
    val canSend: Boolean get() = input.isNotBlank() && connection.isConnected && !isImportingMedia
}

private data class ChatLocalState(
    val input: String = "",
    val isLoadingHistory: Boolean = true,
    val isLoadingOlder: Boolean = false,
    val hasMoreHistory: Boolean = false,
    val notice: String? = null,
    val isImportingMedia: Boolean = false,
    val downloadingMediaIds: Set<Long> = emptySet(),
    val failedMediaIds: Set<Long> = emptySet(),
    val openMedia: OpenMediaRequest? = null,
)

@OptIn(ExperimentalCoroutinesApi::class)
class ChatViewModel(
    private val authRepository: AuthRepository,
    private val chatRepository: ChatRepository,
    private val connection: SnowLumaConnection,
    private val mediaStore: ChatMediaStore,
    private val conversationId: String,
) : ViewModel() {

    private val local = MutableStateFlow(ChatLocalState())
    private var accountId: String? = null

    val state: StateFlow<ChatUiState> = authRepository.session
        .filterNotNull()
        .map { it.email }
        .flatMapLatest { email ->
            combine(
                chatRepository.observeConversation(email, conversationId),
                chatRepository.observeMessages(email, conversationId),
                connection.status,
                local,
            ) { conversation, messages, status, localState ->
                ChatUiState(
                    conversation = conversation,
                    messages = messages,
                    connection = status,
                    input = localState.input,
                    isLoadingHistory = localState.isLoadingHistory,
                    isLoadingOlder = localState.isLoadingOlder,
                    hasMoreHistory = localState.hasMoreHistory,
                    notice = localState.notice,
                    isImportingMedia = localState.isImportingMedia,
                    downloadingMediaIds = localState.downloadingMediaIds,
                    failedMediaIds = localState.failedMediaIds,
                    openMedia = localState.openMedia,
                )
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ChatUiState())

    init {
        chatRepository.setActiveConversation(conversationId)
        viewModelScope.launch {
            val email = authRepository.session.filterNotNull().first().email
            accountId = email
            chatRepository.markRead(email, conversationId)
            loadLatestHistory(email)
        }
    }

    /** 聊天页进入前台：标记为正在阅读并清零未读。 */
    fun onScreenEntered() {
        chatRepository.setActiveConversation(conversationId)
        val email = accountId ?: return
        viewModelScope.launch { chatRepository.markRead(email, conversationId) }
    }

    /** 聊天页离开前台：取消正在阅读标记，期间到达的消息会正常计入未读。 */
    fun onScreenLeft() {
        chatRepository.clearActiveConversation(conversationId)
    }

    fun onInputChange(value: String) {
        local.update { it.copy(input = value.take(MAX_MESSAGE_LENGTH)) }
    }

    fun send() {
        val email = accountId ?: return
        val text = local.value.input.trim()
        if (text.isEmpty()) return
        val conversation = state.value.conversation ?: return
        if (!connection.status.value.isConnected) {
            showNotice("尚未连接 SnowLuma，暂时无法发送")
            return
        }
        local.update { it.copy(input = "") }
        viewModelScope.launch {
            val pending = runCatching {
                chatRepository.enqueueOutgoing(
                    accountId = email,
                    conversationId = conversationId,
                    text = text,
                    senderName = "我",
                )
            }.getOrNull()
            if (pending == null) {
                local.update { it.copy(input = text) }
                showNotice("消息保存失败，请重试")
                return@launch
            }
            deliver(conversation, pending)
        }
    }

    fun sendImage(sourceUri: String) {
        sendMediaFromUri(sourceUri, MessageKind.IMAGE)
    }

    fun sendFile(sourceUri: String) {
        sendMediaFromUri(sourceUri, MessageKind.FILE)
    }

    fun retry(localId: Long) {
        val email = accountId ?: return
        val conversation = state.value.conversation ?: return
        val message = state.value.messages.firstOrNull { it.localId == localId } ?: return
        if (message.status != MessageStatus.FAILED) return
        if (!connection.status.value.isConnected) {
            showNotice("尚未连接 SnowLuma，暂时无法重试")
            return
        }
        viewModelScope.launch {
            chatRepository.markOutgoingSending(localId)
            if (message.kind == MessageKind.TEXT) {
                deliver(conversation, message)
            } else {
                deliverMedia(conversation, message)
            }
        }
    }

    /** 图片自动加载或文件点击下载时调用；openAfter 为 true 时下载完成会自动请求打开文件。 */
    fun downloadMedia(message: ChatMessage, openAfter: Boolean = false) {
        val email = accountId ?: return
        if (message.kind != MessageKind.IMAGE && message.kind != MessageKind.FILE) return
        val snapshot = local.value
        if (message.localId in snapshot.downloadingMediaIds) return

        val existing = message.media?.localPath?.takeIf { isReadableFile(it) }
        if (existing != null) {
            local.update { it.copy(failedMediaIds = it.failedMediaIds - message.localId) }
            if (openAfter) requestOpen(message, existing)
            return
        }

        local.update {
            it.copy(
                downloadingMediaIds = it.downloadingMediaIds + message.localId,
                failedMediaIds = it.failedMediaIds - message.localId,
            )
        }
        viewModelScope.launch {
            val result = runCatching { connection.downloadMedia(email, conversationId, message) }
            val path = result.getOrNull()
            local.update { current ->
                current.copy(
                    downloadingMediaIds = current.downloadingMediaIds - message.localId,
                    failedMediaIds = if (path == null) {
                        current.failedMediaIds + message.localId
                    } else {
                        current.failedMediaIds - message.localId
                    },
                    openMedia = if (path != null && openAfter) {
                        OpenMediaRequest(
                            id = System.nanoTime(),
                            localPath = path,
                            mimeType = message.media?.mimeType,
                            fileName = message.media?.fileName,
                        )
                    } else {
                        current.openMedia
                    },
                )
            }
            if (path == null) {
                val label = if (message.kind == MessageKind.IMAGE) "图片" else "文件"
                val detail = result.exceptionOrNull()?.message?.takeIf { it.isNotBlank() }
                showNotice(if (detail != null) "${label}下载失败：$detail" else "${label}下载失败，点按重试")
            }
        }
    }

    fun onFileClick(message: ChatMessage) {
        val existing = message.media?.localPath?.takeIf { isReadableFile(it) }
        if (existing != null) {
            requestOpen(message, existing)
        } else {
            downloadMedia(message, openAfter = true)
        }
    }

    fun onOpenMediaHandled() {
        local.update { it.copy(openMedia = null) }
    }

    fun onOpenMediaFailed(reason: String) {
        local.update { it.copy(openMedia = null) }
        showNotice(reason)
    }

    fun loadOlder() {
        val email = accountId ?: return
        val snapshot = local.value
        if (snapshot.isLoadingOlder || !snapshot.hasMoreHistory) return
        if (!connection.status.value.isConnected) {
            showNotice("尚未连接 SnowLuma，暂时无法加载更早消息")
            return
        }
        local.update { it.copy(isLoadingOlder = true) }
        viewModelScope.launch {
            val result = runCatching { connection.loadOlder(email, conversationId) }
            val hasMore = result.getOrDefault(false)
            local.update {
                it.copy(
                    isLoadingOlder = false,
                    hasMoreHistory = hasMore,
                    notice = result.exceptionOrNull()?.let { "加载更早消息失败，请稍后重试" } ?: it.notice,
                )
            }
        }
    }

    fun dismissNotice() {
        local.update { it.copy(notice = null) }
    }

    override fun onCleared() {
        chatRepository.clearActiveConversation(conversationId)
        super.onCleared()
    }

    private fun sendMediaFromUri(sourceUri: String, kind: MessageKind) {
        val email = accountId ?: return
        val conversation = state.value.conversation ?: return
        if (!connection.status.value.isConnected) {
            showNotice("尚未连接 SnowLuma，暂时无法发送")
            return
        }
        if (local.value.isImportingMedia) return
        local.update { it.copy(isImportingMedia = true) }
        viewModelScope.launch {
            val imported = try {
                mediaStore.importLocal(email, sourceUri)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Throwable) {
                local.update { it.copy(isImportingMedia = false) }
                showNotice(error.message?.takeIf { it.isNotBlank() } ?: "读取文件失败，请重试")
                return@launch
            }

            val preview = when (kind) {
                MessageKind.IMAGE -> "[图片]"
                MessageKind.FILE -> "[文件] ${imported.fileName}"
                else -> imported.fileName
            }
            val media = MessageMedia(
                localPath = imported.localPath,
                fileName = imported.fileName,
                mimeType = imported.mimeType,
                sizeBytes = imported.sizeBytes,
            )
            val pending = runCatching {
                chatRepository.enqueueOutgoing(
                    accountId = email,
                    conversationId = conversationId,
                    text = preview,
                    senderName = "我",
                    kind = kind,
                    media = media,
                )
            }.getOrNull()
            local.update { it.copy(isImportingMedia = false) }
            if (pending == null) {
                showNotice("文件保存失败，请重试")
                return@launch
            }
            deliverMedia(conversation, pending)
        }
    }

    private suspend fun loadLatestHistory(email: String) {
        local.update { it.copy(isLoadingHistory = true) }
        val result = runCatching { connection.refreshConversation(email, conversationId) }
        val fetched = result.getOrDefault(0)
        val shouldNotify = result.isFailure && connection.status.value.isConnected
        local.update {
            it.copy(
                isLoadingHistory = false,
                // 最近一页没满，说明服务端已经没有更早的消息，不必显示“加载更早消息”。
                hasMoreHistory = fetched >= HISTORY_PAGE_SIZE,
                notice = if (shouldNotify) "历史消息同步失败，仍可实时收发消息" else it.notice,
            )
        }
    }

    private suspend fun deliver(conversation: Conversation, message: ChatMessage) {
        val email = accountId ?: return
        val result = runCatching {
            connection.sendText(
                accountId = email,
                type = conversation.type,
                targetId = conversation.targetId,
                text = message.text,
            )
        }
        result.fold(
            onSuccess = { remoteId ->
                chatRepository.markOutgoingSent(message.localId, remoteId, message.timestamp)
            },
            onFailure = {
                chatRepository.markOutgoingFailed(message.localId)
                showNotice("消息发送失败，点按气泡旁的感叹号重试")
            },
        )
    }

    private suspend fun deliverMedia(conversation: Conversation, message: ChatMessage) {
        val email = accountId ?: return
        val label = if (message.kind == MessageKind.IMAGE) "图片" else "文件"
        val media = message.media
        val localPath = media?.localPath
        if (media == null || localPath.isNullOrBlank() || !isReadableFile(localPath)) {
            chatRepository.markOutgoingFailed(message.localId)
            showNotice("本地文件已丢失，请重新选择")
            return
        }
        val result = runCatching {
            connection.sendMedia(
                accountId = email,
                type = conversation.type,
                targetId = conversation.targetId,
                media = OutgoingMedia(
                    kind = message.kind,
                    localPath = localPath,
                    fileName = media.fileName?.takeIf { it.isNotBlank() } ?: File(localPath).name,
                    mimeType = media.mimeType,
                ),
            )
        }
        result.fold(
            onSuccess = { receipt ->
                val messageId = receipt.messageId
                if (messageId != null) {
                    chatRepository.markOutgoingSent(message.localId, messageId, message.timestamp)
                } else {
                    chatRepository.markOutgoingFileSent(message.localId, receipt.fileId, null)
                }
            },
            onFailure = { error ->
                chatRepository.markOutgoingFailed(message.localId)
                val detail = error.message?.takeIf { it.isNotBlank() }
                showNotice(
                    if (detail != null) {
                        "${label}发送失败：$detail，点按感叹号重试"
                    } else {
                        "${label}发送失败，点按感叹号重试"
                    },
                )
            },
        )
    }

    private fun requestOpen(message: ChatMessage, localPath: String) {
        local.update {
            it.copy(
                openMedia = OpenMediaRequest(
                    id = System.nanoTime(),
                    localPath = localPath,
                    mimeType = message.media?.mimeType,
                    fileName = message.media?.fileName,
                ),
            )
        }
    }

    private fun isReadableFile(path: String): Boolean = runCatching { File(path).isFile }.getOrDefault(false)

    private fun showNotice(message: String) {
        local.update { it.copy(notice = message) }
    }

    companion object {
        const val MAX_MESSAGE_LENGTH = 2000
        private const val HISTORY_PAGE_SIZE = 30

        fun factory(
            authRepository: AuthRepository,
            chatRepository: ChatRepository,
            connection: SnowLumaConnection,
            mediaStore: ChatMediaStore,
            conversationId: String,
        ): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                ChatViewModel(authRepository, chatRepository, connection, mediaStore, conversationId)
            }
        }
    }
}
