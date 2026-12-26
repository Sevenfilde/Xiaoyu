package com.xiaoyu.core.domain

import com.xiaoyu.core.model.ImportedMedia

/**
 * 聊天媒体的本机存储端口：
 * - importLocal：把用户从系统选择器选中的文件复制到 App 私有目录；
 * - download：把远端图片/文件下载到 App 私有目录。
 * 具体实现放在 core:data，界面层只依赖这个接口。
 */
interface ChatMediaStore {
    suspend fun importLocal(accountId: String, sourceUri: String): ImportedMedia

    suspend fun download(
        accountId: String,
        remoteUrl: String,
        fileName: String?,
        mimeType: String?,
    ): ImportedMedia
}

/** 媒体导入/下载失败时抛出，message 直接面向用户。 */
class MediaStoreException(message: String, cause: Throwable? = null) : Exception(message, cause)
