package com.xiaoyu.core.domain

import com.xiaoyu.core.model.NextcloudConfig

/** Nextcloud WebDAV 的最小边界：上传 / 下载一个备份文件。 */
interface NextcloudGateway {
    suspend fun upload(config: NextcloudConfig, fileName: String, content: ByteArray)
    suspend fun download(config: NextcloudConfig, fileName: String): ByteArray
}

open class NextcloudException(message: String, cause: Throwable? = null) : Exception(message, cause)

class NextcloudAuthException(
    message: String = "Nextcloud 鉴权失败，请检查用户名和应用密码",
    cause: Throwable? = null,
) : NextcloudException(message, cause)

class NextcloudNotFoundException(
    message: String = "云端还没有备份文件",
    cause: Throwable? = null,
) : NextcloudException(message, cause)
