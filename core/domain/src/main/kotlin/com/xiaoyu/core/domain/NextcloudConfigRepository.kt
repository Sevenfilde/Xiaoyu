package com.xiaoyu.core.domain

import com.xiaoyu.core.model.NextcloudConfig
import kotlinx.coroutines.flow.Flow

/** 每个邮箱账号各自保存一份 Nextcloud 备份配置；应用密码与备份密码在落盘前加密。 */
interface NextcloudConfigRepository {
    fun observe(accountId: String): Flow<NextcloudConfig?>
    suspend fun load(accountId: String): NextcloudConfig?
    suspend fun save(accountId: String, config: NextcloudConfig)
    suspend fun clear(accountId: String)
}
