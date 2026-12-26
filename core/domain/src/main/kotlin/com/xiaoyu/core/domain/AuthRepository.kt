package com.xiaoyu.core.domain

import com.xiaoyu.core.model.Account
import kotlinx.coroutines.flow.Flow

sealed interface AuthOutcome {
    data class Success(val account: Account) : AuthOutcome
    data class Failure(val message: String) : AuthOutcome
}

/** 邮箱账号的唯一入口。没有 QQ 登录，也不依赖任何远端账号服务。 */
interface AuthRepository {
    val session: Flow<Account?>

    suspend fun register(email: String, password: String): AuthOutcome
    suspend fun login(email: String, password: String): AuthOutcome
    suspend fun logout()
}
