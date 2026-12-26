package com.xiaoyu.core.model

/** 每个邮箱账号一份 Nextcloud 备份配置；应用密码与备份密码在落盘前由安全模块加密。 */
data class NextcloudConfig(
    val serverUrl: String,
    val username: String,
    val appPassword: String,
    val backupPassword: String,
    val remoteDir: String = "Xiaoyu",
    val autoBackup: Boolean = true,
)

/** 从 Room 导出的单账号聊天数据快照，不包含账号密码哈希与 SnowLuma 访问令牌。 */
data class AccountBackup(
    val accountId: String,
    val exportedAt: Long,
    val conversations: List<Conversation>,
    val messages: List<ChatMessage>,
    val contacts: List<Contact>,
)

enum class BackupPhase {
    NOT_CONFIGURED,
    IDLE,
    BACKING_UP,
    RESTORING,
    SUCCESS,
    ERROR,
}

data class NextcloudBackupStatus(
    val phase: BackupPhase = BackupPhase.NOT_CONFIGURED,
    val lastBackupAt: Long? = null,
    val lastRestoreAt: Long? = null,
    val remotePath: String? = null,
    val message: String? = null,
) {
    val isBusy: Boolean get() = phase == BackupPhase.BACKING_UP || phase == BackupPhase.RESTORING
}
