package com.xiaoyu.core.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import com.xiaoyu.core.domain.NextcloudConfigRepository
import com.xiaoyu.core.domain.NextcloudConfigValidator
import com.xiaoyu.core.model.NextcloudConfig
import com.xiaoyu.core.security.SecretVault
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.io.IOException

/**
 * 每个邮箱账号一份 Nextcloud 备份配置。
 * 服务器地址、用户名、远程目录、自动备份开关明文保存；
 * 应用密码与备份密码先经 Android Keystore 加密再落盘。
 */
class NextcloudConfigRepositoryImpl(
    private val dataStore: DataStore<Preferences>,
    private val secretVault: SecretVault,
) : NextcloudConfigRepository {

    override fun observe(accountId: String): Flow<NextcloudConfig?> = dataStore.data
        .catch { error ->
            if (error is IOException) emit(emptyPreferences()) else throw error
        }
        .map { preferences -> toConfig(accountId, preferences) }
        .distinctUntilChanged()

    override suspend fun load(accountId: String): NextcloudConfig? = dataStore.data
        .catch { error ->
            if (error is IOException) emit(emptyPreferences()) else throw error
        }
        .first()
        .let { preferences -> toConfig(accountId, preferences) }

    override suspend fun save(accountId: String, config: NextcloudConfig) {
        val serverUrl = NextcloudConfigValidator.normalizeServerUrl(config.serverUrl)
        val username = config.username.trim()
        val remoteDir = NextcloudConfigValidator.normalizeRemoteDir(config.remoteDir)
        require(serverUrl.isNotEmpty()) { "Nextcloud 服务器地址不能为空" }
        require(username.isNotEmpty()) { "Nextcloud 用户名不能为空" }
        require(config.appPassword.isNotEmpty()) { "Nextcloud 应用密码不能为空" }
        require(config.backupPassword.isNotEmpty()) { "备份密码不能为空" }

        val encryptedAppPassword = encryptOrThrow(config.appPassword)
        val encryptedBackupPassword = encryptOrThrow(config.backupPassword)
        dataStore.edit { preferences ->
            preferences[SessionKeys.nextcloudServer(accountId)] = serverUrl
            preferences[SessionKeys.nextcloudUser(accountId)] = username
            preferences[SessionKeys.nextcloudAppPassword(accountId)] = encryptedAppPassword
            preferences[SessionKeys.nextcloudBackupPassword(accountId)] = encryptedBackupPassword
            preferences[SessionKeys.nextcloudRemoteDir(accountId)] = remoteDir
            preferences[SessionKeys.nextcloudAutoBackup(accountId)] = config.autoBackup
        }
    }

    override suspend fun clear(accountId: String) {
        dataStore.edit { preferences ->
            preferences.remove(SessionKeys.nextcloudServer(accountId))
            preferences.remove(SessionKeys.nextcloudUser(accountId))
            preferences.remove(SessionKeys.nextcloudAppPassword(accountId))
            preferences.remove(SessionKeys.nextcloudBackupPassword(accountId))
            preferences.remove(SessionKeys.nextcloudRemoteDir(accountId))
            preferences.remove(SessionKeys.nextcloudAutoBackup(accountId))
        }
    }

    private fun toConfig(accountId: String, preferences: Preferences): NextcloudConfig? {
        val serverUrl = preferences[SessionKeys.nextcloudServer(accountId)]?.trim().orEmpty()
        val username = preferences[SessionKeys.nextcloudUser(accountId)]?.trim().orEmpty()
        if (serverUrl.isEmpty() || username.isEmpty()) return null
        return NextcloudConfig(
            serverUrl = serverUrl,
            username = username,
            appPassword = decryptOrEmpty(preferences[SessionKeys.nextcloudAppPassword(accountId)].orEmpty()),
            backupPassword = decryptOrEmpty(preferences[SessionKeys.nextcloudBackupPassword(accountId)].orEmpty()),
            remoteDir = preferences[SessionKeys.nextcloudRemoteDir(accountId)]
                ?.takeIf { it.isNotBlank() }
                ?: NextcloudConfigValidator.DEFAULT_REMOTE_DIR,
            autoBackup = preferences[SessionKeys.nextcloudAutoBackup(accountId)] ?: true,
        )
    }

    private fun encryptOrThrow(value: String): String = runCatching { secretVault.encrypt(value) }
        .getOrElse { throw IllegalStateException("无法安全保存 Nextcloud 凭据，请重试", it) }

    private fun decryptOrEmpty(value: String): String = if (value.isEmpty()) {
        ""
    } else {
        runCatching { secretVault.decrypt(value) }.getOrDefault("")
    }
}
