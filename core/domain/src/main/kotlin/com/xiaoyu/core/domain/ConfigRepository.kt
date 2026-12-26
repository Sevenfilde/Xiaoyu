package com.xiaoyu.core.domain

import com.xiaoyu.core.model.SnowLumaConfig

/** 每个邮箱账号各自保存一份 SnowLuma 连接配置；令牌在落盘前由安全模块加密。 */
interface ConfigRepository {
    suspend fun load(accountId: String): SnowLumaConfig?
    suspend fun save(accountId: String, config: SnowLumaConfig)
    suspend fun clear(accountId: String)
}
