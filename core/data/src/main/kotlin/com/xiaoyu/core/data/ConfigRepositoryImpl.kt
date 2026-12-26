package com.xiaoyu.core.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import com.xiaoyu.core.domain.ConfigRepository
import com.xiaoyu.core.model.SnowLumaConfig
import com.xiaoyu.core.security.SecretVault
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import java.io.IOException

/**
 * 每个邮箱账号一份 SnowLuma 配置。
 * 地址明文保存；访问令牌先经 Android Keystore 加密再落盘。
 */
class ConfigRepositoryImpl(
    private val dataStore: DataStore<Preferences>,
    private val secretVault: SecretVault,
) : ConfigRepository {

    override suspend fun load(accountId: String): SnowLumaConfig? {
        val preferences = dataStore.data
            .catch { error ->
                if (error is IOException) emit(emptyPreferences()) else throw error
            }
            .first()
        val url = preferences[SessionKeys.wsUrl(accountId)]?.trim().orEmpty()
        if (url.isEmpty()) return null
        val encrypted = preferences[SessionKeys.token(accountId)].orEmpty()
        val token = if (encrypted.isEmpty()) {
            ""
        } else {
            runCatching { secretVault.decrypt(encrypted) }.getOrDefault("")
        }
        return SnowLumaConfig(wsUrl = url, accessToken = token)
    }

    override suspend fun save(accountId: String, config: SnowLumaConfig) {
        val url = config.wsUrl.trim()
        require(url.isNotEmpty()) { "SnowLuma 地址不能为空" }
        val encryptedToken = if (config.accessToken.isBlank()) {
            ""
        } else {
            runCatching { secretVault.encrypt(config.accessToken.trim()) }
                .getOrElse { throw IllegalStateException("无法安全保存访问令牌，请重试", it) }
        }
        dataStore.edit { preferences ->
            preferences[SessionKeys.wsUrl(accountId)] = url
            preferences[SessionKeys.token(accountId)] = encryptedToken
        }
    }

    override suspend fun clear(accountId: String) {
        dataStore.edit { preferences ->
            preferences.remove(SessionKeys.wsUrl(accountId))
            preferences.remove(SessionKeys.token(accountId))
        }
    }
}
