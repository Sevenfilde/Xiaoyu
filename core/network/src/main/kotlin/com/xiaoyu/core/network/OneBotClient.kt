package com.xiaoyu.core.network

import com.xiaoyu.core.domain.SnowLumaApiException
import com.xiaoyu.core.domain.SnowLumaConfigValidator
import com.xiaoyu.core.domain.SnowLumaConnectionException
import com.xiaoyu.core.domain.SnowLumaGateway
import com.xiaoyu.core.domain.SnowLumaProtocolException
import com.xiaoyu.core.domain.SnowLumaTimeoutException
import com.xiaoyu.core.model.BotProfile
import com.xiaoyu.core.model.ConversationType
import com.xiaoyu.core.model.IncomingMessage
import com.xiaoyu.core.model.MediaSendResult
import com.xiaoyu.core.model.MessageKind
import com.xiaoyu.core.model.OutgoingMedia
import com.xiaoyu.core.model.RosterContact
import com.xiaoyu.core.model.SnowLumaConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import java.io.File
import java.io.FileInputStream
import java.util.Base64
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

/**
 * SnowLuma 的正向 OneBot WebSocket 客户端（Universal 角色）：
 * - 一条 WebSocket 同时承载动作请求（echo 关联响应）与事件推送；
 * - 令牌按 SnowLuma SDK 的约定放在 access_token 查询参数，并附带 Authorization 头；
 * - 断线后由上层 ConnectionManager 决定重连节奏，本类只负责一次连接的生命周期。
 */
class OneBotClient(
    private val httpClient: OkHttpClient = defaultHttpClient(),
    private val requestTimeoutMs: Long = DEFAULT_REQUEST_TIMEOUT_MS,
) : SnowLumaGateway {

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    private val _events = MutableSharedFlow<IncomingMessage>(
        extraBufferCapacity = 256,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )
    override val events: SharedFlow<IncomingMessage> = _events.asSharedFlow()

    private val echoCounter = AtomicLong(0)
    private val attemptCounter = AtomicLong(0)
    private val pending = ConcurrentHashMap<String, CompletableDeferred<JsonObject>>()
    private val connected = AtomicBoolean(false)

    @Volatile
    private var activeAttemptId: Long = 0

    @Volatile
    private var socket: WebSocket? = null

    @Volatile
    private var closedSignal: CompletableDeferred<Unit> = CompletableDeferred<Unit>().apply { complete(Unit) }

    @Volatile
    private var selfId: Long = 0

    override val isConnected: Boolean get() = connected.get()

    override suspend fun connect(config: SnowLumaConfig) {
        closeNow()

        val url = buildWsUrl(config)
        val requestBuilder = Request.Builder().url(url)
        if (config.accessToken.isNotBlank()) {
            requestBuilder.header("Authorization", "Bearer ${config.accessToken.trim()}")
        }

        val attemptId = attemptCounter.incrementAndGet()
        activeAttemptId = attemptId
        val closed = CompletableDeferred<Unit>()
        closedSignal = closed
        val opened = CompletableDeferred<Unit>()

        val listener = object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                if (activeAttemptId != attemptId) {
                    webSocket.close(1000, "stale connection")
                    return
                }
                socket = webSocket
                connected.set(true)
                if (!opened.isCompleted) opened.complete(Unit)
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                if (activeAttemptId != attemptId) return
                handleIncomingText(text)
            }

            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                webSocket.close(1000, null)
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                val detail = buildString {
                    append("连接已关闭（$code")
                    if (reason.isNotBlank()) append(" $reason")
                    append("）")
                }
                terminate(attemptId, SnowLumaConnectionException(detail))
                if (!opened.isCompleted) {
                    opened.completeExceptionally(SnowLumaConnectionException(detail))
                }
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                val code = response?.code
                val error = if (code != null) {
                    val hint = if (code == 401 || code == 403) "鉴权失败" else "连接失败"
                    SnowLumaConnectionException("WebSocket 握手失败（HTTP $code，$hint）", t)
                } else {
                    SnowLumaConnectionException(t.message?.takeIf { it.isNotBlank() } ?: "无法连接到 SnowLuma", t)
                }
                terminate(attemptId, error)
                if (!opened.isCompleted) opened.completeExceptionally(error)
            }
        }

        httpClient.newWebSocket(requestBuilder.build(), listener)

        try {
            withTimeout(OPEN_TIMEOUT_MS) { opened.await() }
        } catch (e: TimeoutCancellationException) {
            closeNow()
            throw SnowLumaTimeoutException("连接 SnowLuma 超时", e)
        } catch (e: Throwable) {
            closeNow()
            throw e
        }
    }

    override suspend fun awaitClosed() {
        closedSignal.await()
    }

    override fun closeNow() {
        activeAttemptId = attemptCounter.incrementAndGet()
        connected.set(false)
        val current = socket
        socket = null
        current?.let { ws ->
            runCatching { ws.close(1000, "client closed") }
        }
        rejectPending(SnowLumaConnectionException("连接已关闭"))
        closedSignal.complete(Unit)
    }

    override suspend fun getLoginInfo(): BotProfile {
        val data = call("get_login_info", buildJsonObject { }) { it.asObject("get_login_info") }
        val userId = data.longOrNull("user_id") ?: throw SnowLumaProtocolException("get_login_info 缺少 user_id")
        val nickname = data.stringOrEmpty("nickname").ifBlank { "QQ $userId" }
        selfId = userId
        return BotProfile(userId = userId, nickname = nickname)
    }

    override suspend fun getFriendList(): List<RosterContact> {
        val data = call("get_friend_list", buildJsonObject { }) { it as? JsonArray ?: JsonArray(emptyList()) }
        return data.mapNotNull { element ->
            val item = element as? JsonObject ?: return@mapNotNull null
            val userId = item.longOrNull("user_id") ?: return@mapNotNull null
            val nickname = item.stringOrEmpty("nickname").trim()
            val remark = item.stringOrEmpty("remark").trim()
            val title = remark.ifBlank { nickname }.ifBlank { "好友 $userId" }
            val subtitle = buildString {
                if (remark.isNotBlank() && nickname.isNotBlank()) {
                    append(nickname)
                    append(" · ")
                }
                append("QQ ")
                append(userId)
            }
            RosterContact(ConversationType.PRIVATE, userId, title, subtitle)
        }
    }

    override suspend fun getGroupList(): List<RosterContact> {
        val data = call("get_group_list", buildJsonObject { }) { it as? JsonArray ?: JsonArray(emptyList()) }
        return data.mapNotNull { element ->
            val item = element as? JsonObject ?: return@mapNotNull null
            val groupId = item.longOrNull("group_id") ?: return@mapNotNull null
            val name = item.stringOrEmpty("group_name").trim()
            val memberCount = item.longOrNull("member_count") ?: item.longOrNull("memberCount")
            RosterContact(
                type = ConversationType.GROUP,
                targetId = groupId,
                title = name.ifBlank { "群聊 $groupId" },
                subtitle = if (memberCount != null && memberCount > 0) "$memberCount 人" else "QQ 群 $groupId",
            )
        }
    }

    override suspend fun getFriendHistory(
        userId: Long,
        anchorMessageId: Long?,
        count: Int,
    ): List<IncomingMessage> {
        val params = buildJsonObject {
            put("user_id", userId)
            put("count", count)
            if (anchorMessageId != null) {
                put("message_id", anchorMessageId)
                put("reverse_order", true)
            }
        }
        val data = call("get_friend_msg_history", params) { it.asObject("get_friend_msg_history") }
        val messages = data["messages"] as? JsonArray ?: JsonArray(emptyList())
        return messages.mapNotNull { element ->
            val item = element as? JsonObject ?: return@mapNotNull null
            OneBotEventParser.parseHistory(item, ConversationType.PRIVATE, userId, selfId)
        }
    }

    override suspend fun getGroupHistory(
        groupId: Long,
        anchorMessageId: Long?,
        count: Int,
    ): List<IncomingMessage> {
        val params = buildJsonObject {
            put("group_id", groupId)
            put("count", count)
            if (anchorMessageId != null) {
                put("message_id", anchorMessageId)
                put("reverse_order", true)
            }
        }
        val data = call("get_group_msg_history", params) { it.asObject("get_group_msg_history") }
        val messages = data["messages"] as? JsonArray ?: JsonArray(emptyList())
        return messages.mapNotNull { element ->
            val item = element as? JsonObject ?: return@mapNotNull null
            OneBotEventParser.parseHistory(item, ConversationType.GROUP, groupId, selfId)
        }
    }

    override suspend fun sendPrivateMessage(userId: Long, text: String): Long {
        val params = buildJsonObject {
            put("user_id", userId)
            put("message", textMessageArray(text))
        }
        return call("send_private_msg", params) { it.asObject("send_private_msg") }.messageId("send_private_msg")
    }

    override suspend fun sendGroupMessage(groupId: Long, text: String): Long {
        val params = buildJsonObject {
            put("group_id", groupId)
            put("message", textMessageArray(text))
        }
        return call("send_group_msg", params) { it.asObject("send_group_msg") }.messageId("send_group_msg")
    }

    override suspend fun sendPrivateMedia(userId: Long, media: OutgoingMedia): MediaSendResult {
        val uploaded = uploadMedia(media.localPath, media.fileName)
        return when (media.kind) {
            MessageKind.IMAGE -> MediaSendResult(
                messageId = sendPrivateImageSegment(userId, uploaded.filePath),
            )

            MessageKind.FILE -> uploadPrivateFile(userId, uploaded.filePath, media.fileName.ifBlank { uploaded.fileName })
            else -> throw SnowLumaProtocolException("不支持的媒体类型：${media.kind}")
        }
    }

    override suspend fun sendGroupMedia(groupId: Long, media: OutgoingMedia): MediaSendResult {
        val uploaded = uploadMedia(media.localPath, media.fileName)
        return when (media.kind) {
            MessageKind.IMAGE -> MediaSendResult(
                messageId = sendGroupImageSegment(groupId, uploaded.filePath),
            )

            MessageKind.FILE -> uploadGroupFile(groupId, uploaded.filePath, media.fileName.ifBlank { uploaded.fileName })
            else -> throw SnowLumaProtocolException("不支持的媒体类型：${media.kind}")
        }
    }

    override suspend fun resolveMediaUrl(
        type: ConversationType,
        targetId: Long,
        kind: MessageKind,
        serverFile: String?,
        fileId: String?,
        fileHash: String?,
    ): String? {
        if (!isConnected) return null
        if (kind == MessageKind.IMAGE) {
            val params = buildJsonObject {
                if (!serverFile.isNullOrBlank()) put("file", serverFile)
                if (!fileId.isNullOrBlank()) put("file_id", fileId)
            }
            if (params.isNotEmpty()) {
                tryResolveUrl("get_image", params, "url")?.let { return it }
            }
        }
        if (kind == MessageKind.FILE) {
            if (!fileId.isNullOrBlank()) {
                if (type == ConversationType.GROUP) {
                    tryResolveUrl(
                        "get_group_file_url",
                        buildJsonObject {
                            put("group_id", targetId)
                            put("file_id", fileId)
                        },
                        "url",
                    )?.let { return it }
                }
                if (type == ConversationType.PRIVATE && !fileHash.isNullOrBlank()) {
                    tryResolveUrl(
                        "get_private_file_url",
                        buildJsonObject {
                            put("user_id", targetId)
                            put("file_id", fileId)
                            put("file_hash", fileHash)
                        },
                        "url",
                    )?.let { return it }
                }
            }
        }
        val fallback = buildJsonObject {
            if (!serverFile.isNullOrBlank()) put("file", serverFile)
            if (!fileId.isNullOrBlank()) put("file_id", fileId)
        }
        if (fallback.isNotEmpty()) {
            tryResolveUrl("get_file", fallback, "url", "download_url")?.let { return it }
        }
        return null
    }

    private suspend fun sendPrivateImageSegment(userId: Long, filePath: String): Long {
        val params = buildJsonObject {
            put("user_id", userId)
            put("message", imageMessageArray(filePath))
        }
        return call("send_private_msg", params) { it.asObject("send_private_msg") }
            .messageId("send_private_msg")
    }

    private suspend fun sendGroupImageSegment(groupId: Long, filePath: String): Long {
        val params = buildJsonObject {
            put("group_id", groupId)
            put("message", imageMessageArray(filePath))
        }
        return call("send_group_msg", params) { it.asObject("send_group_msg") }
            .messageId("send_group_msg")
    }

    private suspend fun uploadPrivateFile(userId: Long, filePath: String, fileName: String): MediaSendResult {
        val params = buildJsonObject {
            put("user_id", userId)
            put("file", filePath)
            put("name", fileName)
            put("upload_file", true)
        }
        val data = call("upload_private_file", params) { it as? JsonObject ?: JsonObject(emptyMap()) }
        return MediaSendResult(fileId = data.stringOrEmpty("file_id").takeIf { it.isNotBlank() })
    }

    private suspend fun uploadGroupFile(groupId: Long, filePath: String, fileName: String): MediaSendResult {
        val params = buildJsonObject {
            put("group_id", groupId)
            put("file", filePath)
            put("name", fileName)
            put("upload_file", true)
        }
        val data = call("upload_group_file", params) { it as? JsonObject ?: JsonObject(emptyMap()) }
        return MediaSendResult(fileId = data.stringOrEmpty("file_id").takeIf { it.isNotBlank() })
    }

    /**
     * 按 SnowLuma 2.4+ 的分块上传协议把本地文件传到协议端：
     * 每个分片单独一次 upload_file_stream 请求，全部确认后再发一次 is_complete 收尾。
     * 这样不必把整个文件读进内存，也不需要 SnowLuma 能访问手机上的路径。
     */
    private suspend fun uploadMedia(localPath: String, fileName: String): UploadedMedia {
        val file = File(localPath)
        if (!file.isFile) throw SnowLumaConnectionException("本地文件不存在：$fileName")
        val fileSize = file.length()
        if (fileSize > MAX_UPLOAD_BYTES) throw SnowLumaConnectionException("文件超过 100 MB，暂时无法发送")
        val safeName = sanitizeFileName(fileName.ifBlank { file.name })
        val streamId = UUID.randomUUID().toString()
        val totalChunks = maxOf(1, ((fileSize + UPLOAD_CHUNK_SIZE - 1) / UPLOAD_CHUNK_SIZE).toInt())

        var sentChunks = 0
        if (fileSize == 0L) {
            sendUploadChunk(streamId, totalChunks, fileSize, safeName, 0, ByteArray(0))
            sentChunks = 1
        } else {
            FileInputStream(file).use { input ->
                val buffer = ByteArray(UPLOAD_CHUNK_SIZE)
                while (true) {
                    val read = readChunk(input, buffer)
                    if (read <= 0) break
                    val chunk = if (read == buffer.size) buffer.copyOf() else buffer.copyOf(read)
                    sendUploadChunk(streamId, totalChunks, fileSize, safeName, sentChunks, chunk)
                    sentChunks += 1
                }
            }
        }
        if (sentChunks != totalChunks) {
            throw SnowLumaProtocolException("文件读取不完整，请重试")
        }

        val complete = call(
            "upload_file_stream",
            buildJsonObject {
                put("stream_id", streamId)
                put("is_complete", true)
            },
        ) { it as? JsonObject ?: throw SnowLumaProtocolException("upload_file_stream 返回格式不正确") }
        val type = complete.stringOrEmpty("type")
        val status = complete.stringOrEmpty("status")
        val filePath = complete.stringOrEmpty("file_path")
        if (type != "response" ||
            status != "file_complete" ||
            complete.stringOrEmpty("stream_id") != streamId ||
            complete.longOrNull("received_chunks") != totalChunks.toLong() ||
            complete.longOrNull("total_chunks") != totalChunks.toLong() ||
            complete.longOrNull("file_size") != fileSize ||
            filePath.isBlank()
        ) {
            throw SnowLumaProtocolException("SnowLuma 文件上传未完成")
        }
        return UploadedMedia(
            filePath = filePath,
            fileName = complete.stringOrEmpty("file_name").ifBlank { safeName },
        )
    }

    private suspend fun sendUploadChunk(
        streamId: String,
        totalChunks: Int,
        fileSize: Long,
        fileName: String,
        chunkIndex: Int,
        chunk: ByteArray,
    ) {
        val params = buildJsonObject {
            put("stream_id", streamId)
            put("total_chunks", totalChunks)
            put("file_size", fileSize)
            put("filename", fileName)
            put("chunk_index", chunkIndex)
            put("chunk_data", Base64.getEncoder().encodeToString(chunk))
        }
        val ack = call(
            "upload_file_stream",
            params,
        ) { it as? JsonObject ?: throw SnowLumaProtocolException("upload_file_stream 返回格式不正确") }
        val valid = ack.stringOrEmpty("type") == "stream" &&
            ack.stringOrEmpty("status") == "chunk_received" &&
            ack.stringOrEmpty("stream_id") == streamId &&
            ack.longOrNull("received_chunks") == (chunkIndex + 1).toLong() &&
            ack.longOrNull("total_chunks") == totalChunks.toLong()
        if (!valid) throw SnowLumaProtocolException("SnowLuma 文件分片确认不匹配")
    }

    private fun readChunk(input: FileInputStream, buffer: ByteArray): Int {
        var offset = 0
        while (offset < buffer.size) {
            val read = input.read(buffer, offset, buffer.size - offset)
            if (read < 0) break
            offset += read
        }
        return offset
    }

    private fun sanitizeFileName(raw: String): String {
        val cleaned = raw.replace(Regex("[\\\\/:*?\"<>|\\r\\n]"), "_").trim().trim('.')
        return cleaned.take(120).ifBlank { "file" }
    }

    private suspend fun tryResolveUrl(
        action: String,
        params: JsonObject,
        vararg keys: String,
    ): String? {
        val data = try {
            call(action, params) { it }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Throwable) {
            return null
        }
        val obj = data as? JsonObject
        if (obj != null) {
            for (key in keys) {
                val value = obj.stringOrEmpty(key).trim()
                if (isHttpUrl(value)) return value
            }
        }
        val direct = (data as? JsonPrimitive)?.contentOrNull?.trim()
        return direct?.takeIf(::isHttpUrl)
    }

    private fun isHttpUrl(value: String): Boolean =
        value.startsWith("http://", ignoreCase = true) || value.startsWith("https://", ignoreCase = true)

    private fun imageMessageArray(filePath: String): JsonArray = buildJsonArray {
        add(
            buildJsonObject {
                put("type", "image")
                put(
                    "data",
                    buildJsonObject {
                        put("file", filePath)
                    },
                )
            },
        )
    }

    private data class UploadedMedia(
        val filePath: String,
        val fileName: String,
    )

    private suspend fun <T> call(
        action: String,
        params: JsonObject,
        parse: (JsonElement?) -> T,
    ): T {
        if (!isConnected) throw SnowLumaConnectionException("尚未连接到 SnowLuma")

        val echo = "jl-${echoCounter.incrementAndGet()}"
        val deferred = CompletableDeferred<JsonObject>()
        pending[echo] = deferred
        val payload = buildJsonObject {
            put("action", action)
            put("params", params)
            put("echo", echo)
        }
        val sent = socket?.send(payload.toString()) ?: false
        if (!sent) {
            pending.remove(echo)
            throw SnowLumaConnectionException("请求发送失败：连接已断开")
        }

        val response = try {
            withTimeout(requestTimeoutMs) { deferred.await() }
        } catch (e: TimeoutCancellationException) {
            throw SnowLumaTimeoutException("SnowLuma 响应超时（$action）", e)
        } finally {
            pending.remove(echo)
        }

        val status = response.stringOrEmpty("status")
        val retcode = response.longOrNull("retcode") ?: if (status == "ok") 0L else -1L
        if (status != "ok" || retcode != 0L) {
            val wording = response.stringOrEmpty("wording").takeIf { it.isNotBlank() }
                ?: response.stringOrEmpty("message").takeIf { it.isNotBlank() }
            throw SnowLumaApiException(retcode, wording)
        }
        return parse(response["data"])
    }

    private fun handleIncomingText(text: String) {
        val root = runCatching { json.parseToJsonElement(text) as? JsonObject }.getOrNull() ?: return

        val echo = (root["echo"] as? JsonPrimitive)?.contentOrNull
        if (!echo.isNullOrBlank()) {
            pending.remove(echo)?.complete(root)
            return
        }
        if (root["post_type"] != null) {
            val incoming = runCatching { OneBotEventParser.parseLiveEvent(root) }.getOrNull() ?: return
            _events.tryEmit(incoming)
        }
    }

    private fun terminate(attemptId: Long, error: SnowLumaConnectionException) {
        if (activeAttemptId != attemptId) return
        connected.set(false)
        socket = null
        rejectPending(error)
        closedSignal.complete(Unit)
    }

    private fun rejectPending(error: SnowLumaConnectionException) {
        val keys = pending.keys.toList()
        for (key in keys) {
            pending.remove(key)?.completeExceptionally(error)
        }
    }

    private fun buildWsUrl(config: SnowLumaConfig): String {
        val normalized = SnowLumaConfigValidator.normalizeWsUrl(config.wsUrl)
        if (normalized.isBlank()) throw SnowLumaConnectionException("请输入 SnowLuma 的 WebSocket 地址")
        val secure = normalized.startsWith("wss://", ignoreCase = true)
        // HttpUrl 只解析 http/https；OkHttp 的 Request.Builder 会在真正发起请求时把 ws/wss 再映射回去。
        val httpEquivalent = if (secure) {
            "https://" + normalized.substring(6)
        } else {
            "http://" + normalized.substring(5)
        }
        val base = httpEquivalent.toHttpUrlOrNull()
            ?: throw SnowLumaConnectionException("地址格式不正确：${config.wsUrl}")
        val builder = base.newBuilder()
        if (base.encodedPath.isBlank() || base.encodedPath == "/") builder.encodedPath("/")
        val token = config.accessToken.trim()
        if (token.isNotBlank() && base.queryParameter("access_token") == null) {
            builder.addQueryParameter("access_token", token)
        }
        val httpUrl = builder.build().toString()
        val httpScheme = if (secure) "https://" else "http://"
        val wsScheme = if (secure) "wss://" else "ws://"
        return wsScheme + httpUrl.removePrefix(httpScheme)
    }

    private fun textMessageArray(text: String): JsonArray = buildJsonArray {
        add(
            buildJsonObject {
                put("type", "text")
                put(
                    "data",
                    buildJsonObject {
                        put("text", text)
                    },
                )
            },
        )
    }

    private fun JsonElement?.asObject(action: String): JsonObject =
        this as? JsonObject ?: throw SnowLumaProtocolException("$action 返回的数据格式不正确")

    private fun JsonObject.messageId(action: String): Long =
        longOrNull("message_id") ?: throw SnowLumaProtocolException("$action 未返回 message_id")

    companion object {
        const val OPEN_TIMEOUT_MS = 12_000L
        const val DEFAULT_REQUEST_TIMEOUT_MS = 15_000L
        const val UPLOAD_CHUNK_SIZE = 64 * 1024
        const val MAX_UPLOAD_BYTES = 100L * 1024 * 1024

        fun defaultHttpClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .writeTimeout(15, TimeUnit.SECONDS)
            .readTimeout(0, TimeUnit.MILLISECONDS)
            .pingInterval(20, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .build()
    }
}
