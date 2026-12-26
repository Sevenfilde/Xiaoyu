package com.xiaoyu.feature.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.xiaoyu.core.domain.AuthRepository
import com.xiaoyu.core.domain.ChatRepository
import com.xiaoyu.core.domain.NextcloudBackup
import com.xiaoyu.core.domain.SnowLumaConnection
import com.xiaoyu.core.model.Account
import com.xiaoyu.core.model.ConnectionState
import com.xiaoyu.core.model.ConnectionStatus
import com.xiaoyu.core.model.Contact
import com.xiaoyu.core.model.Conversation
import com.xiaoyu.core.model.NextcloudBackupStatus
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class HomeUiState(
    val account: Account? = null,
    val conversations: List<Conversation> = emptyList(),
    val contacts: List<Contact> = emptyList(),
    val connection: ConnectionStatus = ConnectionStatus(ConnectionState.DISCONNECTED),
    val isSyncing: Boolean = false,
    val lastSyncError: String? = null,
    val startingChat: Boolean = false,
    val backupStatus: NextcloudBackupStatus = NextcloudBackupStatus(),
) {
    val totalUnread: Int get() = conversations.sumOf { it.unreadCount }
}

@OptIn(ExperimentalCoroutinesApi::class)
class HomeViewModel(
    private val authRepository: AuthRepository,
    private val chatRepository: ChatRepository,
    private val connection: SnowLumaConnection,
    private val nextcloudBackup: NextcloudBackup,
) : ViewModel() {

    private val startingChat = MutableStateFlow(false)

    val state: StateFlow<HomeUiState> = authRepository.session
        .filterNotNull()
        .flatMapLatest { account ->
            val base = combine(
                chatRepository.observeConversations(account.email),
                chatRepository.observeContacts(account.email),
                connection.status,
            ) { conversations, contacts, status ->
                Triple(conversations, contacts, status)
            }
            combine(
                base,
                connection.isSyncing,
                connection.lastSyncError,
                startingChat,
                nextcloudBackup.status,
            ) { triple, isSyncing, syncError, starting, backupStatus ->
                HomeUiState(
                    account = account,
                    conversations = triple.first,
                    contacts = triple.second,
                    connection = triple.third,
                    isSyncing = isSyncing,
                    lastSyncError = syncError,
                    startingChat = starting,
                    backupStatus = backupStatus,
                )
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeUiState())

    fun refresh() {
        viewModelScope.launch { connection.syncNow() }
    }

    fun reconnect() {
        viewModelScope.launch { connection.reconnect() }
    }

    fun logout() {
        viewModelScope.launch { authRepository.logout() }
    }

    fun startChat(contact: Contact, onReady: (String) -> Unit) {
        val account = state.value.account ?: return
        if (startingChat.value) return
        startingChat.value = true
        viewModelScope.launch {
            val conversation = runCatching {
                chatRepository.ensureConversation(
                    accountId = account.email,
                    type = contact.type,
                    targetId = contact.targetId,
                    title = contact.title,
                )
            }.getOrNull()
            startingChat.value = false
            if (conversation != null) onReady(conversation.id)
        }
    }

    companion object {
        fun factory(
            authRepository: AuthRepository,
            chatRepository: ChatRepository,
            connection: SnowLumaConnection,
            nextcloudBackup: NextcloudBackup,
        ): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                HomeViewModel(authRepository, chatRepository, connection, nextcloudBackup)
            }
        }
    }
}
