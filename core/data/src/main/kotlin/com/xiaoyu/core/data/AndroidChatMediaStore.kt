package com.xiaoyu.core.data

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import com.xiaoyu.core.domain.ChatMediaStore
import com.xiaoyu.core.domain.MediaStoreException
import com.xiaoyu.core.model.ImportedMedia
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.security.MessageDigest
import java.util.UUID
import java.util.concurrent.TimeUnit

/**
 * 聊天媒体的本机文件仓库：
 * - 所有文件都放在 App 私有目录 filesDir/media/<账号哈希>/ 下，不依赖外部存储权限；
 * - 文件名由 UUID 生成，远端文件名只用于界面展示，避免路径穿越；
 * - 单个文件上限 100 MB，下载和导入都流式写入，不整文件读进内存。
 */
class AndroidChatMediaStore(
    context: Context,
    private val httpClient: OkHttpClient = defaultDownloadClient(),
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val maxBytes: Long = MAX_MEDIA_BYTES,
) : ChatMediaStore {

    private val appContext = context.applicationContext
    private val rootDir = File(appContext.filesDir, MEDIA_DIR_NAME)

    override suspend fun importLocal(accountId: String, sourceUri: String): ImportedMedia =
        withContext(ioDispatcher) {
            val uri = Uri.parse(sourceUri)
            val displayName = queryDisplayName(uri)?.trim().orEmpty().ifBlank { "file" }
            val declaredSize = querySize(uri)
            if (declaredSize != null && declaredSize > maxBytes) {
                throw MediaStoreException("文件超过 ${maxBytes / (1024 * 1024)} MB，暂时无法发送")
            }
            val mimeType = appContext.contentResolver.getType(uri)?.takeIf { it.isNotBlank() }
                ?: mimeFromName(displayName)
            val input = openSourceStream(uri)
                ?: throw MediaStoreException("无法读取所选文件，请重新选择")
            val target = allocateTarget(accountId, displayName, mimeType)
            try {
                val written = input.use { stream -> copyLimited(stream, target, maxBytes) }
                ImportedMedia(
                    localPath = target.absolutePath,
                    fileName = displayName.take(MAX_DISPLAY_NAME_LENGTH),
                    mimeType = mimeType ?: guessMimeType(displayName, target),
                    sizeBytes = written,
                )
            } catch (error: Throwable) {
                target.delete()
                throw error
            }
        }

    override suspend fun download(
        accountId: String,
        remoteUrl: String,
        fileName: String?,
        mimeType: String?,
    ): ImportedMedia = withContext(ioDispatcher) {
        if (!isHttpUrl(remoteUrl)) {
            throw MediaStoreException("下载地址格式不正确")
        }
        val request = Request.Builder()
            .url(remoteUrl)
            .header("User-Agent", USER_AGENT)
            .header("Accept", "*/*")
            .get()
            .build()
        val response = try {
            httpClient.newCall(request).execute()
        } catch (error: Exception) {
            throw MediaStoreException("下载失败，请检查网络后重试", error)
        }
        response.use {
            if (!it.isSuccessful) {
                throw MediaStoreException("下载失败（HTTP ${it.code}）")
            }
            val body = it.body ?: throw MediaStoreException("下载内容为空")
            if (body.contentLength() > maxBytes) {
                throw MediaStoreException("文件超过 ${maxBytes / (1024 * 1024)} MB，暂时无法下载")
            }
            val resolvedMime = mimeType?.takeIf { value -> value.isNotBlank() }
                ?: it.header("Content-Type")?.substringBefore(';')?.trim()?.takeIf { value -> value.isNotBlank() }
            val resolvedName = fileName?.takeIf { value -> value.isNotBlank() }
                ?: fileNameFromUrl(remoteUrl)
                ?: "download"
            val target = allocateTarget(accountId, resolvedName, resolvedMime)
            try {
                val written = body.byteStream().use { stream -> copyLimited(stream, target, maxBytes) }
                ImportedMedia(
                    localPath = target.absolutePath,
                    fileName = resolvedName.take(MAX_DISPLAY_NAME_LENGTH),
                    mimeType = resolvedMime ?: guessMimeType(resolvedName, target),
                    sizeBytes = written,
                )
            } catch (error: Throwable) {
                target.delete()
                throw error
            }
        }
    }

    private fun openSourceStream(uri: Uri): InputStream? = when (uri.scheme?.lowercase()) {
        "file" -> uri.path?.let { path -> runCatching { FileInputStream(File(path)) }.getOrNull() }
        else -> runCatching { appContext.contentResolver.openInputStream(uri) }.getOrNull()
    }

    private fun queryDisplayName(uri: Uri): String? = queryColumn(uri, OpenableColumns.DISPLAY_NAME)

    private fun querySize(uri: Uri): Long? = queryColumn(uri, OpenableColumns.SIZE)?.toLongOrNull()

    private fun queryColumn(uri: Uri, column: String): String? {
        if (uri.scheme == "file") {
            val path = uri.path ?: return null
            if (column == OpenableColumns.DISPLAY_NAME) return File(path).name
            if (column == OpenableColumns.SIZE) return File(path).length().toString()
            return null
        }
        return runCatching {
            appContext.contentResolver.query(uri, arrayOf(column), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val index = cursor.getColumnIndex(column)
                    if (index >= 0 && !cursor.isNull(index)) cursor.getString(index) else null
                } else {
                    null
                }
            }
        }.getOrNull()
    }

    private fun allocateTarget(accountId: String, displayName: String, mimeType: String?): File {
        val dir = File(rootDir, accountHash(accountId)).apply { mkdirs() }
        if (!dir.exists() || !dir.isDirectory) {
            throw MediaStoreException("无法创建本地媒体目录")
        }
        val extension = extensionFor(displayName, mimeType)
        return File(dir, "${UUID.randomUUID()}.$extension")
    }

    private fun extensionFor(displayName: String, mimeType: String?): String {
        val fromName = displayName.substringAfterLast('.', "")
            .lowercase()
            .filter { it in 'a'..'z' || it in '0'..'9' }
            .take(10)
        if (fromName.isNotEmpty()) return fromName
        val fromMime = mimeType
            ?.takeIf { it != "image/*" }
            ?.let { MimeTypeMap.getSingleton().getExtensionFromMimeType(it) }
            ?.lowercase()
            ?.filter { it in 'a'..'z' || it in '0'..'9' }
            ?.take(10)
        return fromMime?.takeIf { it.isNotEmpty() } ?: "bin"
    }

    private fun copyLimited(input: InputStream, target: File, limit: Long): Long {
        val temp = File(target.parentFile, "${target.name}.part")
        var total = 0L
        try {
            FileOutputStream(temp).use { output ->
                val buffer = ByteArray(COPY_BUFFER_SIZE)
                while (true) {
                    val read = input.read(buffer)
                    if (read < 0) break
                    total += read
                    if (total > limit) {
                        throw MediaStoreException("文件超过 ${limit / (1024 * 1024)} MB，暂时无法传输")
                    }
                    output.write(buffer, 0, read)
                }
                output.flush()
            }
            if (target.exists()) target.delete()
            if (!temp.renameTo(target)) {
                temp.copyTo(target, overwrite = true)
                temp.delete()
            }
            return total
        } catch (error: Throwable) {
            temp.delete()
            throw error
        }
    }

    private fun guessMimeType(displayName: String, target: File): String? {
        val ext = target.extension.ifBlank { displayName.substringAfterLast('.', "") }
        if (ext.isBlank()) return null
        return mimeFromName("file.$ext")
            ?: MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext.lowercase())
    }

    private fun mimeFromName(displayName: String): String? {
        val ext = displayName.substringAfterLast('.', "").lowercase()
        val known = when (ext) {
            "jpg", "jpeg" -> "image/jpeg"
            "png" -> "image/png"
            "gif" -> "image/gif"
            "webp" -> "image/webp"
            "bmp" -> "image/bmp"
            "heic", "heif" -> "image/heif"
            "txt", "log", "md" -> "text/plain"
            "pdf" -> "application/pdf"
            "zip" -> "application/zip"
            "rar" -> "application/vnd.rar"
            "7z" -> "application/x-7z-compressed"
            "gz", "tar" -> "application/gzip"
            "doc" -> "application/msword"
            "docx" -> "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
            "xls" -> "application/vnd.ms-excel"
            "xlsx" -> "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
            "ppt" -> "application/vnd.ms-powerpoint"
            "pptx" -> "application/vnd.openxmlformats-officedocument.presentationml.presentation"
            "apk" -> "application/vnd.android.package-archive"
            "mp3" -> "audio/mpeg"
            "mp4" -> "video/mp4"
            else -> null
        }
        return known ?: ext.takeIf { it.isNotBlank() }?.let {
            MimeTypeMap.getSingleton().getMimeTypeFromExtension(it)
        }
    }

    private fun fileNameFromUrl(url: String): String? = runCatching {
        val path = Uri.parse(url).lastPathSegment
        path?.takeIf { it.isNotBlank() }
    }.getOrNull()

    private fun isHttpUrl(value: String): Boolean =
        value.startsWith("http://", ignoreCase = true) || value.startsWith("https://", ignoreCase = true)

    private fun accountHash(accountId: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(accountId.trim().lowercase().toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }.take(16)
    }

    companion object {
        const val MEDIA_DIR_NAME = "media"
        const val MAX_MEDIA_BYTES = 100L * 1024 * 1024
        private const val COPY_BUFFER_SIZE = 16 * 1024
        private const val MAX_DISPLAY_NAME_LENGTH = 120
        private const val USER_AGENT =
            "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0 Mobile Safari/537.36"

        fun defaultDownloadClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
    }
}
