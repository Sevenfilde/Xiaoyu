package com.xiaoyu.core.domain

import com.xiaoyu.core.model.NextcloudBackupStatus
import kotlinx.coroutines.flow.StateFlow

/** 当前登录账号的 Nextcloud 加密自动备份总导演。 */
interface NextcloudBackup {
    val status: StateFlow<NextcloudBackupStatus>

    /** 启动自动备份监听；重复调用只生效一次。 */
    fun start()

    /** 立即把当前账号的聊天记录加密上传到 Nextcloud；失败时抛出带中文说明的异常。 */
    suspend fun backupNow()

    /** 下载云端备份、解密并覆盖恢复当前账号的聊天记录；失败时抛出带中文说明的异常。 */
    suspend fun restoreNow()
}
