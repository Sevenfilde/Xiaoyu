package com.xiaoyu.core.data

import android.database.sqlite.SQLiteConstraintException
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import com.xiaoyu.core.database.AccountDao
import com.xiaoyu.core.database.AccountEntity
import com.xiaoyu.core.domain.AuthOutcome
import com.xiaoyu.core.domain.AuthRepository
import com.xiaoyu.core.domain.CredentialsValidator
import com.xiaoyu.core.model.Account
import com.xiaoyu.core.security.PasswordDigest
import com.xiaoyu.core.security.PasswordHasher
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.IOException

/**
 * 本机邮箱账号：
 * - 注册：邮箱 + 密码，密码经 PBKDF2 哈希后写入 Room；
 * - 登录：校验哈希，不保存明文密码；
 * - 会话：DataStore 只保存当前邮箱，重启后自动恢复。
 * 没有远端账号服务器，因此“邮箱登录”不验证邮箱归属，只作为本机身份与数据隔离键。
 */
class AuthRepositoryImpl(
    private val accountDao: AccountDao,
    private val passwordHasher: PasswordHasher,
    private val dataStore: DataStore<Preferences>,
    private val hashingDispatcher: CoroutineDispatcher = Dispatchers.Default,
) : AuthRepository {

    override val session: Flow<Account?> = dataStore.data
        .catch { error ->
            if (error is IOException) emit(emptyPreferences()) else throw error
        }
        .map { preferences ->
            preferences[SessionKeys.currentAccount]?.let { email ->
                accountDao.find(email)?.toDomain()
            }
        }
        .distinctUntilChanged()

    override suspend fun register(email: String, password: String): AuthOutcome {
        val normalized = CredentialsValidator.normalizeEmail(email)
        CredentialsValidator.validateEmail(normalized)?.let { return AuthOutcome.Failure(it) }
        CredentialsValidator.validatePassword(password)?.let { return AuthOutcome.Failure(it) }

        return withContext(hashingDispatcher) {
            if (accountDao.find(normalized) != null) {
                return@withContext AuthOutcome.Failure("该邮箱已注册，请直接登录")
            }
            val digest = passwordHasher.hash(password)
            val now = System.currentTimeMillis()
            try {
                accountDao.insert(
                    AccountEntity(
                        email = normalized,
                        passwordHash = digest.hash,
                        salt = digest.salt,
                        iterations = digest.iterations,
                        createdAt = now,
                    ),
                )
            } catch (_: SQLiteConstraintException) {
                return@withContext AuthOutcome.Failure("该邮箱已注册，请直接登录")
            }
            setCurrentAccount(normalized)
            AuthOutcome.Success(Account(email = normalized, createdAt = now))
        }
    }

    override suspend fun login(email: String, password: String): AuthOutcome {
        val normalized = CredentialsValidator.normalizeEmail(email)
        CredentialsValidator.validateEmail(normalized)?.let { return AuthOutcome.Failure(it) }
        CredentialsValidator.validatePassword(password)?.let { return AuthOutcome.Failure(it) }

        return withContext(hashingDispatcher) {
            val entity = accountDao.find(normalized)
                ?: return@withContext AuthOutcome.Failure("该邮箱尚未注册，请先创建账号")
            val digest = PasswordDigest(entity.passwordHash, entity.salt, entity.iterations)
            if (!passwordHasher.verify(password, digest)) {
                return@withContext AuthOutcome.Failure("密码不正确")
            }
            setCurrentAccount(normalized)
            AuthOutcome.Success(Account(email = entity.email, createdAt = entity.createdAt))
        }
    }

    override suspend fun logout() {
        dataStore.edit { preferences -> preferences.remove(SessionKeys.currentAccount) }
    }

    private suspend fun setCurrentAccount(email: String) {
        dataStore.edit { preferences -> preferences[SessionKeys.currentAccount] = email }
    }
}

private fun AccountEntity.toDomain(): Account = Account(email = email, createdAt = createdAt)
