package com.xiaoyu.core.data

import com.xiaoyu.core.domain.AuthRepository
import com.xiaoyu.core.domain.ChatBackupRepository
import com.xiaoyu.core.domain.ChatRepository
import com.xiaoyu.core.domain.NextcloudAuthException
import com.xiaoyu.core.domain.NextcloudBackup
import com.xiaoyu.core.domain.NextcloudConfigRepository
import com.xiaoyu.core.domain.NextcloudConfigValidator
import com.xiaoyu.core.domain.NextcloudException
import com.xiaoyu.core.domain.NextcloudGateway
import com.xiaoyu.core.model.BackupPhase
import com.xiaoyu.core.model.NextcloudBackupStatus
import com.xiaoyu.core.model.NextcloudConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Nextcloud 自动加密备份的总导演：
 * - 跟着登录会话与 Nextcloud 配置走；退出登录或清空配置立即停止；
 * - 开启自动备份时，监听当前账号的会话 / 联系人变化，防抖 3 秒后加密上传；
 * - 失败时按 15s → 30s → 60s → 120s → 300s 自动重试，鉴权失败则暂停重试等用户改配置；
 * - 手动备份 / 恢复与自动备份共用一把互斥锁，避免同时写云端或恢复数据。
 */
@OptIn(ExperimentalCoroutinesApi::class)
class NextcloudBackupManager(
    private val authRepository: AuthRepository,
    private val configRepository: NextcloudConfigRepository,
    private val chatRepository: ChatRepository,
    private val chatBackupRepository: ChatBackupRepository,
    private val gateway: NextcloudGateway,
    private val codec: NextcloudBackupCodec,
    private val scope: CoroutineScope,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : NextcloudBackup {

    private val _status = MutableStateFlow(NextcloudBackupStatus())
    override val status: StateFlow<NextcloudBackupStatus> = _status.asStateFlow()

    private val mutex = Mutex()
    private var started = false

    override fun start() {
        if (started) return
        started = true
        scope.launch {
            authRepository.session
                .map { it?.email }
                .distinctUntilChanged()
                .flatMapLatest { email ->
                    if (email == null) {
                        flowOf(SessionConfig(accountId = null, config = null))
                    } else {
                        configRepository.observe(email).map { config ->
                            SessionConfig(accountId = email, config = config)
                        }
                    }
                }
                .collectLatest { session -> runAutoBackupLoop(session) }
        }
    }

    override suspend fun backupNow() {
        val accountId = authRepository.session.filterNotNull().first().email
        val config = configRepository.load(accountId)
            ?: throw NextcloudException("请先配置并保存 Nextcloud 备份")
        if (!isUsable(config)) throw NextcloudException("Nextcloud 凭据不完整，请重新填写并保存")
        mutex.withLock { performBackup(accountId, config) }
    }

    override suspend fun restoreNow() {
        val accountId = authRepository.session.filterNotNull().first().email
        val config = configRepository.load(accountId)
            ?: throw NextcloudException("请先配置并保存 Nextcloud 备份")
        if (!isUsable(config)) throw NextcloudException("Nextcloud 凭据不完整，请重新填写并保存")
        mutex.withLock { performRestore(accountId, config) }
    }

    private suspend fun runAutoBackupLoop(session: SessionConfig) {
        val accountId = session.accountId
        val config = session.config
        if (accountId == null || config == null) {
            _status.value = NextcloudBackupStatus(phase = BackupPhase.NOT_CONFIGURED)
            return
        }
        if (!isUsable(config)) {
            _status.value = NextcloudBackupStatus(
                phase = BackupPhase.ERROR,
                message = "Nextcloud 凭据不完整，请重新填写并保存",
            )
            return
        }
        if (!config.autoBackup) {
            _status.value = NextcloudBackupStatus(
                phase = BackupPhase.IDLE,
                remotePath = remoteDisplayPath(accountId, config),
                message = "自动备份已关闭，仍可手动备份",
            )
            return
        }
        _status.value = NextcloudBackupStatus(
            phase = BackupPhase.IDLE,
            remotePath = remoteDisplayPath(accountId, config),
            message = "已开启自动备份，等待同步聊天记录…",
        )
        combine(
            chatRepository.observeConversations(accountId),
            chatRepository.observeContacts(accountId),
        ) { _, _ -> Unit }
            .debounce(AUTO_BACKUP_DEBOUNCE_MS)
            .collect {
                runAutoBackupWithRetry(accountId, config)
            }
    }

    private suspend fun runAutoBackupWithRetry(accountId: String, config: NextcloudConfig) {
        var attempt = 0
        while (currentCoroutineContext().isActive) {
            val error = try {
                mutex.withLock { performBackup(accountId, config) }
                null
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (throwable: Throwable) {
                throwable
            }
            if (error == null) return

            val message = error.message?.takeIf { it.isNotBlank() } ?: "自动备份失败，请稍后重试"
            if (error is NextcloudAuthException) {
                _status.update {
                    it.copy(
                        phase = BackupPhase.ERROR,
                        message = "$message（已暂停自动重试，请更新配置后再试）",
                        remotePath = remoteDisplayPath(accountId, config),
                    )
                }
                return
            }
            attempt += 1
            val waitSeconds = retryDelayMillis(attempt) / 1000
            _status.update {
                it.copy(
                    phase = BackupPhase.ERROR,
                    message = "$message（${waitSeconds} 秒后自动重试）",
                    remotePath = remoteDisplayPath(accountId, config),
                )
            }
            delay(retryDelayMillis(attempt))
        }
    }

    private suspend fun performBackup(accountId: String, config: NextcloudConfig) {
        val remotePath = remoteDisplayPath(accountId, config)
        _status.update {
            it.copy(phase = BackupPhase.BACKING_UP, message = "正在加密并上传备份…", remotePath = remotePath)
        }
        try {
            val content = withContext(ioDispatcher) {
                val snapshot = chatBackupRepository.exportAccount(accountId)
                codec.encode(snapshot, config.backupPassword)
            }
            gateway.upload(config, codec.fileName(accountId), content.toByteArray(Charsets.UTF_8))
            _status.update {
                it.copy(
                    phase = BackupPhase.SUCCESS,
                    lastBackupAt = System.currentTimeMillis(),
                    remotePath = remotePath,
                    message = "已加密备份到 Nextcloud",
                )
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Throwable) {
            val message = error.message?.takeIf { it.isNotBlank() } ?: "备份到 Nextcloud 失败，请稍后重试"
            _status.update {
                it.copy(phase = BackupPhase.ERROR, message = message, remotePath = remotePath)
            }
            throw error
        }
    }

    private suspend fun performRestore(accountId: String, config: NextcloudConfig) {
        val remotePath = remoteDisplayPath(accountId, config)
        _status.update {
            it.copy(phase = BackupPhase.RESTORING, message = "正在下载并解密云端备份…", remotePath = remotePath)
        }
        try {
            val bytes = gateway.download(config, codec.fileName(accountId))
            val backup = withContext(ioDispatcher) {
                val decoded = codec.decode(String(bytes, Charsets.UTF_8), config.backupPassword)
                if (!decoded.accountId.equals(accountId, ignoreCase = true)) {
                    throw NextcloudException("这个备份属于另一个邮箱账号（${decoded.accountId}），请登录对应账号后再恢复")
                }
                decoded.copy(accountId = accountId)
            }
            chatBackupRepository.restoreAccount(backup)
            _status.update {
                it.copy(
                    phase = BackupPhase.SUCCESS,
                    lastRestoreAt = System.currentTimeMillis(),
                    remotePath = remotePath,
                    message = "已从 Nextcloud 恢复当前账号的聊天记录",
                )
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Throwable) {
            val message = error.message?.takeIf { it.isNotBlank() } ?: "从 Nextcloud 恢复失败，请稍后重试"
            _status.update {
                it.copy(phase = BackupPhase.ERROR, message = message, remotePath = remotePath)
            }
            throw error
        }
    }

    private fun isUsable(config: NextcloudConfig): Boolean =
        config.serverUrl.isNotBlank() &&
            config.username.isNotBlank() &&
            config.appPassword.isNotBlank() &&
            config.backupPassword.isNotBlank()

    private fun remoteDisplayPath(accountId: String, config: NextcloudConfig): String {
        val dir = NextcloudConfigValidator.normalizeRemoteDir(config.remoteDir)
        return "$dir/${codec.fileName(accountId)}"
    }

    private data class SessionConfig(
        val accountId: String?,
        val config: NextcloudConfig?,
    )

    companion object {
        const val AUTO_BACKUP_DEBOUNCE_MS = 3_000L

        private fun retryDelayMillis(attempt: Int): Long = when (attempt) {
            1 -> 15_000L
            2 -> 30_000L
            3 -> 60_000L
            4 -> 120_000L
            else -> 300_000L
        }
    }
}
