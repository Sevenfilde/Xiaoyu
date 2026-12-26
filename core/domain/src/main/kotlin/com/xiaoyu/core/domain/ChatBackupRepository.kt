package com.xiaoyu.core.domain

import com.xiaoyu.core.model.AccountBackup

/** 单账号聊天数据快照的导出与恢复；不触碰账号密码与 SnowLuma 令牌。 */
interface ChatBackupRepository {
    suspend fun exportAccount(accountId: String): AccountBackup
    suspend fun restoreAccount(backup: AccountBackup)
}
