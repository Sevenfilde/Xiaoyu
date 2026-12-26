package com.xiaoyu.feature.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.xiaoyu.core.domain.AuthRepository
import com.xiaoyu.core.domain.ConfigRepository
import com.xiaoyu.core.domain.SnowLumaConfigValidator
import com.xiaoyu.core.domain.SnowLumaConnection
import com.xiaoyu.core.model.ConnectionState
import com.xiaoyu.core.model.ConnectionStatus
import com.xiaoyu.core.model.SnowLumaConfig
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ConnectionUiState(
    val accountId: String? = null,
    val wsUrl: String = "",
    val accessToken: String = "",
    val tokenVisible: Boolean = false,
    val urlError: String? = null,
    val formError: String? = null,
    val isSaving: Boolean = false,
    val hasSavedConfig: Boolean = false,
    val status: ConnectionStatus = ConnectionStatus(ConnectionState.DISCONNECTED),
    val isSyncing: Boolean = false,
    val lastSyncError: String? = null,
)

private data class ConnectionFormState(
    val wsUrl: String = "",
    val accessToken: String = "",
    val tokenVisible: Boolean = false,
    val urlError: String? = null,
    val formError: String? = null,
    val isSaving: Boolean = false,
    val hasSavedConfig: Boolean = false,
)

class ConnectionViewModel(
    private val authRepository: AuthRepository,
    private val configRepository: ConfigRepository,
    private val connection: SnowLumaConnection,
) : ViewModel() {

    private val accountId = MutableStateFlow<String?>(null)
    private val form = MutableStateFlow(ConnectionFormState())

    val state: StateFlow<ConnectionUiState> = combine(
        accountId,
        form,
        connection.status,
        connection.isSyncing,
        connection.lastSyncError,
    ) { id, formState, status, syncing, syncError ->
        ConnectionUiState(
            accountId = id,
            wsUrl = formState.wsUrl,
            accessToken = formState.accessToken,
            tokenVisible = formState.tokenVisible,
            urlError = formState.urlError,
            formError = formState.formError,
            isSaving = formState.isSaving,
            hasSavedConfig = formState.hasSavedConfig,
            status = status,
            isSyncing = syncing,
            lastSyncError = syncError,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ConnectionUiState())

    init {
        viewModelScope.launch {
            val account = authRepository.session.filterNotNull().first()
            accountId.value = account.email
            val saved = configRepository.load(account.email)
            if (saved != null) {
                form.update {
                    it.copy(
                        wsUrl = saved.wsUrl,
                        accessToken = saved.accessToken,
                        hasSavedConfig = true,
                    )
                }
            }
        }
    }

    fun onWsUrlChange(value: String) {
        form.update {
            it.copy(
                wsUrl = value.take(300),
                urlError = null,
                formError = null,
            )
        }
    }

    fun onAccessTokenChange(value: String) {
        form.update {
            it.copy(
                accessToken = value.take(300),
                formError = null,
            )
        }
    }

    fun toggleTokenVisibility() {
        form.update { it.copy(tokenVisible = !it.tokenVisible) }
    }

    fun saveAndConnect() {
        val current = form.value
        val id = accountId.value ?: return
        if (current.isSaving) return

        val urlError = SnowLumaConfigValidator.validate(current.wsUrl)
        if (urlError != null) {
            form.update { it.copy(urlError = urlError, formError = null) }
            return
        }

        val normalized = SnowLumaConfigValidator.normalizeWsUrl(current.wsUrl)
        form.update {
            it.copy(
                wsUrl = normalized,
                isSaving = true,
                urlError = null,
                formError = null,
            )
        }
        viewModelScope.launch {
            val result = runCatching {
                connection.connect(
                    accountId = id,
                    config = SnowLumaConfig(wsUrl = normalized, accessToken = current.accessToken.trim()),
                )
            }
            form.update {
                it.copy(
                    isSaving = false,
                    hasSavedConfig = result.isSuccess || it.hasSavedConfig,
                    formError = result.exceptionOrNull()?.let { error ->
                        error.message?.takeIf { message -> message.isNotBlank() } ?: "保存连接配置失败，请重试"
                    },
                )
            }
        }
    }

    fun disconnect() {
        val id = accountId.value ?: return
        viewModelScope.launch { connection.disconnect(id) }
    }

    fun syncNow() {
        viewModelScope.launch { connection.syncNow() }
    }

    companion object {
        fun factory(
            authRepository: AuthRepository,
            configRepository: ConfigRepository,
            connection: SnowLumaConnection,
        ): ViewModelProvider.Factory = viewModelFactory {
            initializer { ConnectionViewModel(authRepository, configRepository, connection) }
        }
    }
}
