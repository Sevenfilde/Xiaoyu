package com.xiaoyu.feature.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.xiaoyu.core.domain.AuthRepository
import com.xiaoyu.core.domain.NextcloudBackup
import com.xiaoyu.core.domain.NextcloudConfigRepository
import com.xiaoyu.core.domain.NextcloudConfigValidator
import com.xiaoyu.core.model.NextcloudBackupStatus
import com.xiaoyu.core.model.NextcloudConfig
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class NextcloudUiState(
    val accountId: String? = null,
    val serverUrl: String = "",
    val username: String = "",
    val appPassword: String = "",
    val backupPassword: String = "",
    val remoteDir: String = NextcloudConfigValidator.DEFAULT_REMOTE_DIR,
    val autoBackup: Boolean = true,
    val appPasswordVisible: Boolean = false,
    val backupPasswordVisible: Boolean = false,
    val serverUrlError: String? = null,
    val usernameError: String? = null,
    val appPasswordError: String? = null,
    val backupPasswordError: String? = null,
    val remoteDirError: String? = null,
    val formError: String? = null,
    val savedNotice: String? = null,
    val isSaving: Boolean = false,
    val hasSavedConfig: Boolean = false,
    val status: NextcloudBackupStatus = NextcloudBackupStatus(),
) {
    val isBusy: Boolean get() = status.isBusy || isSaving
    val canBackup: Boolean get() = hasSavedConfig && !isBusy
    val canRestore: Boolean get() = hasSavedConfig && !isBusy
}

private data class NextcloudFormState(
    val serverUrl: String = "",
    val username: String = "",
    val appPassword: String = "",
    val backupPassword: String = "",
    val remoteDir: String = NextcloudConfigValidator.DEFAULT_REMOTE_DIR,
    val autoBackup: Boolean = true,
    val appPasswordVisible: Boolean = false,
    val backupPasswordVisible: Boolean = false,
    val serverUrlError: String? = null,
    val usernameError: String? = null,
    val appPasswordError: String? = null,
    val backupPasswordError: String? = null,
    val remoteDirError: String? = null,
    val formError: String? = null,
    val savedNotice: String? = null,
    val isSaving: Boolean = false,
    val hasSavedConfig: Boolean = false,
)

class NextcloudViewModel(
    private val authRepository: AuthRepository,
    private val configRepository: NextcloudConfigRepository,
    private val backup: NextcloudBackup,
) : ViewModel() {

    private val accountId = MutableStateFlow<String?>(null)
    private val form = MutableStateFlow(NextcloudFormState())

    val state: StateFlow<NextcloudUiState> = combine(
        accountId,
        form,
        backup.status,
    ) { id, formState, status ->
        NextcloudUiState(
            accountId = id,
            serverUrl = formState.serverUrl,
            username = formState.username,
            appPassword = formState.appPassword,
            backupPassword = formState.backupPassword,
            remoteDir = formState.remoteDir,
            autoBackup = formState.autoBackup,
            appPasswordVisible = formState.appPasswordVisible,
            backupPasswordVisible = formState.backupPasswordVisible,
            serverUrlError = formState.serverUrlError,
            usernameError = formState.usernameError,
            appPasswordError = formState.appPasswordError,
            backupPasswordError = formState.backupPasswordError,
            remoteDirError = formState.remoteDirError,
            formError = formState.formError,
            savedNotice = formState.savedNotice,
            isSaving = formState.isSaving,
            hasSavedConfig = formState.hasSavedConfig,
            status = status,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), NextcloudUiState())

    init {
        viewModelScope.launch {
            val account = authRepository.session.filterNotNull().first()
            accountId.value = account.email
            val saved = configRepository.load(account.email)
            if (saved != null) {
                form.update {
                    it.copy(
                        serverUrl = saved.serverUrl,
                        username = saved.username,
                        appPassword = saved.appPassword,
                        backupPassword = saved.backupPassword,
                        remoteDir = saved.remoteDir,
                        autoBackup = saved.autoBackup,
                        hasSavedConfig = true,
                    )
                }
            }
        }
    }

    fun onServerUrlChange(value: String) {
        form.update {
            it.copy(serverUrl = value.take(300), serverUrlError = null, formError = null, savedNotice = null)
        }
    }

    fun onUsernameChange(value: String) {
        form.update {
            it.copy(username = value.take(128), usernameError = null, formError = null, savedNotice = null)
        }
    }

    fun onAppPasswordChange(value: String) {
        form.update {
            it.copy(appPassword = value.take(512), appPasswordError = null, formError = null, savedNotice = null)
        }
    }

    fun onBackupPasswordChange(value: String) {
        form.update {
            it.copy(backupPassword = value.take(128), backupPasswordError = null, formError = null, savedNotice = null)
        }
    }

    fun onRemoteDirChange(value: String) {
        form.update {
            it.copy(remoteDir = value.take(200), remoteDirError = null, formError = null, savedNotice = null)
        }
    }

    fun onAutoBackupChange(enabled: Boolean) {
        form.update { it.copy(autoBackup = enabled, savedNotice = null) }
    }

    fun toggleAppPasswordVisibility() {
        form.update { it.copy(appPasswordVisible = !it.appPasswordVisible) }
    }

    fun toggleBackupPasswordVisibility() {
        form.update { it.copy(backupPasswordVisible = !it.backupPasswordVisible) }
    }

    fun saveConfig() {
        val current = form.value
        val id = accountId.value ?: return
        if (current.isSaving) return

        val serverUrlError = NextcloudConfigValidator.validateServerUrl(current.serverUrl)
        val usernameError = NextcloudConfigValidator.validateUsername(current.username)
        val appPasswordError = NextcloudConfigValidator.validateAppPassword(current.appPassword)
        val backupPasswordError = NextcloudConfigValidator.validateBackupPassword(current.backupPassword)
        val remoteDirError = NextcloudConfigValidator.validateRemoteDir(current.remoteDir)
        if (serverUrlError != null || usernameError != null || appPasswordError != null ||
            backupPasswordError != null || remoteDirError != null
        ) {
            form.update {
                it.copy(
                    serverUrlError = serverUrlError,
                    usernameError = usernameError,
                    appPasswordError = appPasswordError,
                    backupPasswordError = backupPasswordError,
                    remoteDirError = remoteDirError,
                    formError = null,
                    savedNotice = null,
                )
            }
            return
        }

        val normalized = NextcloudConfig(
            serverUrl = NextcloudConfigValidator.normalizeServerUrl(current.serverUrl),
            username = current.username.trim(),
            appPassword = current.appPassword,
            backupPassword = current.backupPassword,
            remoteDir = NextcloudConfigValidator.normalizeRemoteDir(current.remoteDir),
            autoBackup = current.autoBackup,
        )
        form.update {
            it.copy(
                serverUrl = normalized.serverUrl,
                username = normalized.username,
                remoteDir = normalized.remoteDir,
                isSaving = true,
                serverUrlError = null,
                usernameError = null,
                appPasswordError = null,
                backupPasswordError = null,
                remoteDirError = null,
                formError = null,
                savedNotice = null,
            )
        }
        viewModelScope.launch {
            val result = runCatching { configRepository.save(id, normalized) }
            form.update {
                it.copy(
                    isSaving = false,
                    hasSavedConfig = result.isSuccess || it.hasSavedConfig,
                    savedNotice = if (result.isSuccess) "已保存配置" else null,
                    formError = result.exceptionOrNull()?.let { error ->
                        error.message?.takeIf { message -> message.isNotBlank() }
                            ?: "保存 Nextcloud 配置失败，请重试"
                    },
                )
            }
        }
    }

    fun backupNow() {
        if (backup.status.value.isBusy) return
        viewModelScope.launch {
            // 失败原因由 backup.status 呈现，这里不额外弹窗。
            runCatching { backup.backupNow() }
        }
    }

    fun restoreNow() {
        if (backup.status.value.isBusy) return
        viewModelScope.launch {
            runCatching { backup.restoreNow() }
        }
    }

    companion object {
        fun factory(
            authRepository: AuthRepository,
            configRepository: NextcloudConfigRepository,
            backup: NextcloudBackup,
        ): ViewModelProvider.Factory = viewModelFactory {
            initializer { NextcloudViewModel(authRepository, configRepository, backup) }
        }
    }
}
