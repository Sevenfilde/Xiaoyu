package com.xiaoyu.core.network

import com.xiaoyu.core.domain.NextcloudAuthException
import com.xiaoyu.core.domain.NextcloudConfigValidator
import com.xiaoyu.core.domain.NextcloudException
import com.xiaoyu.core.domain.NextcloudGateway
import com.xiaoyu.core.domain.NextcloudNotFoundException
import com.xiaoyu.core.model.NextcloudConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Credentials
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLException

/**
 * Nextcloud 文件 WebDAV 客户端（最小实现）：
 * 路径固定为 `<server>/remote.php/dav/files/<username>/<remoteDir>/<fileName>`，
 * 使用 Nextcloud 应用密码做 HTTP Basic 鉴权；上传前逐级 MKCOL 确保目录存在。
 */
class NextcloudWebDavClient(
    private val httpClient: OkHttpClient = defaultHttpClient(),
) : NextcloudGateway {

    override suspend fun upload(config: NextcloudConfig, fileName: String, content: ByteArray) =
        withContext(Dispatchers.IO) {
            validateFileName(fileName)
            val base = parseBaseUrl(config)
            val userPath = userPathSegments(config)
            val dirSegments = remoteDirSegments(config)
            val authorization = basicAuthorization(config)

            ensureDirectories(base, userPath, dirSegments, authorization)
            val fileUrl = buildFileUrl(base, userPath, dirSegments, fileName)
            val request = Request.Builder()
                .url(fileUrl)
                .header("Authorization", authorization)
                .put(content.toRequestBody(OCTET_STREAM))
                .build()
            execute(request) { response ->
                when {
                    response.isSuccessful -> Unit
                    response.code == 401 || response.code == 403 -> throw NextcloudAuthException()
                    response.code == 507 -> throw NextcloudException("Nextcloud 存储空间不足")
                    response.code == 404 || response.code == 409 ->
                        throw NextcloudException("Nextcloud 远程目录不可用，请检查远程目录设置")

                    else -> throw NextcloudException("上传备份失败（HTTP ${response.code}）")
                }
            }
        }

    override suspend fun download(config: NextcloudConfig, fileName: String): ByteArray =
        withContext(Dispatchers.IO) {
            validateFileName(fileName)
            val base = parseBaseUrl(config)
            val fileUrl = buildFileUrl(base, userPathSegments(config), remoteDirSegments(config), fileName)
            val request = Request.Builder()
                .url(fileUrl)
                .header("Authorization", basicAuthorization(config))
                .get()
                .build()
            execute(request) { response ->
                when {
                    response.code == 404 -> throw NextcloudNotFoundException()
                    response.code == 401 || response.code == 403 -> throw NextcloudAuthException()
                    response.isSuccessful -> response.body?.bytes()
                        ?: throw NextcloudException("Nextcloud 返回了空响应")

                    else -> throw NextcloudException("读取云端备份失败（HTTP ${response.code}）")
                }
            }
        }

    private fun ensureDirectories(
        base: HttpUrl,
        userPath: List<String>,
        dirSegments: List<String>,
        authorization: String,
    ) {
        if (dirSegments.isEmpty()) return
        var path = userPath
        for (segment in dirSegments) {
            path = path + segment
            val request = Request.Builder()
                .url(buildCollectionUrl(base, path))
                .header("Authorization", authorization)
                .method("MKCOL", null)
                .build()
            execute(request) { response ->
                when {
                    response.isSuccessful -> Unit
                    // Nextcloud 对已存在的目录返回 405 Method Not Allowed。
                    response.code == 405 -> Unit
                    response.code == 401 || response.code == 403 -> throw NextcloudAuthException()
                    else -> throw NextcloudException("创建 Nextcloud 远程目录失败（HTTP ${response.code}）")
                }
            }
        }
    }

    private fun parseBaseUrl(config: NextcloudConfig): HttpUrl {
        val normalized = NextcloudConfigValidator.normalizeServerUrl(config.serverUrl)
        return normalized.toHttpUrlOrNull()
            ?: throw NextcloudException("Nextcloud 服务器地址格式不正确")
    }

    private fun userPathSegments(config: NextcloudConfig): List<String> =
        listOf("remote.php", "dav", "files", config.username.trim())

    private fun remoteDirSegments(config: NextcloudConfig): List<String> {
        NextcloudConfigValidator.validateRemoteDir(config.remoteDir)?.let { throw NextcloudException(it) }
        val normalized = NextcloudConfigValidator.normalizeRemoteDir(config.remoteDir)
        return normalized.split('/').filter { it.isNotBlank() }
    }

    private fun validateFileName(fileName: String) {
        if (fileName.isBlank() || fileName.contains('/') || fileName.contains('\\') || fileName.contains("..")) {
            throw NextcloudException("备份文件名不合法")
        }
    }

    private fun basicAuthorization(config: NextcloudConfig): String =
        Credentials.basic(config.username.trim(), config.appPassword, Charsets.UTF_8)

    private fun buildCollectionUrl(base: HttpUrl, segments: List<String>): HttpUrl {
        val builder = base.newBuilder()
        segments.forEach { builder.addPathSegment(it) }
        builder.addPathSegment("")
        return builder.build()
    }

    private fun buildFileUrl(
        base: HttpUrl,
        userPath: List<String>,
        dirSegments: List<String>,
        fileName: String,
    ): HttpUrl {
        val builder = base.newBuilder()
        userPath.forEach { builder.addPathSegment(it) }
        dirSegments.forEach { builder.addPathSegment(it) }
        builder.addPathSegment(fileName)
        return builder.build()
    }

    private fun <T> execute(request: Request, block: (Response) -> T): T {
        try {
            httpClient.newCall(request).execute().use { response -> return block(response) }
        } catch (error: NextcloudException) {
            throw error
        } catch (error: UnknownHostException) {
            throw NextcloudException("找不到 Nextcloud 服务器，请检查地址与网络", error)
        } catch (error: SocketTimeoutException) {
            throw NextcloudException("连接 Nextcloud 超时，请稍后重试", error)
        } catch (error: SSLException) {
            throw NextcloudException("Nextcloud HTTPS 证书校验失败，请检查服务器证书", error)
        } catch (error: ConnectException) {
            throw NextcloudException("无法连接到 Nextcloud，请检查地址与网络", error)
        } catch (error: IOException) {
            throw NextcloudException("Nextcloud 网络错误：${error.message ?: "请稍后重试"}", error)
        }
    }

    companion object {
        private val OCTET_STREAM = "application/octet-stream".toMediaType()

        fun defaultHttpClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .writeTimeout(60, TimeUnit.SECONDS)
            .callTimeout(120, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .build()
    }
}
