package com.xiaoyu.core.network

import com.xiaoyu.core.model.ConversationType
import com.xiaoyu.core.model.IncomingMessage
import com.xiaoyu.core.model.MessageKind
import com.xiaoyu.core.model.MessageMedia
import java.net.URLDecoder
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.longOrNull

/**
 * 把 OneBot v11 / SnowLuma 的原始 JSON 翻译成领域消息。
 * 纯函数、无网络依赖，方便用单元测试固定协议细节。
 */
object OneBotEventParser {

    fun parseLiveEvent(root: JsonObject): IncomingMessage? {
        val postType = root.stringOrEmpty("post_type")
        if (postType != "message" && postType != "message_sent") return null

        val selfId = root.longOrNull("self_id") ?: 0L
        val type = when (root.stringOrEmpty("message_type")) {
            "private" -> ConversationType.PRIVATE
            "group" -> ConversationType.GROUP
            else -> return null
        }
        val remoteId = root.longOrNull("message_id") ?: return null
        val userId = root.longOrNull("user_id") ?: 0L
        val sent = postType == "message_sent"
        val isSelf = sent || (selfId != 0L && userId == selfId)

        val peerId = when (type) {
            ConversationType.GROUP -> root.longOrNull("group_id") ?: return null
            ConversationType.PRIVATE -> when {
                sent -> root.longOrNull("target_id")
                    ?: root.longOrNull("peer_id")
                    ?: userId.takeIf { selfId == 0L || it != selfId }
                    ?: return null

                else -> userId.takeIf { it > 0 } ?: return null
            }
        }
        if (peerId <= 0) return null

        val sender = root.obj("sender")
        val senderId = if (isSelf) selfId.takeIf { it > 0 } ?: userId else userId
        val senderName = resolveSenderName(sender, type == ConversationType.GROUP, isSelf, senderId)
        val content = parseContent(root["message"], root.stringOrEmpty("raw_message"))
        return IncomingMessage(
            type = type,
            peerId = peerId,
            remoteId = remoteId,
            senderId = senderId,
            senderName = senderName,
            text = content.text,
            timestamp = normalizeTimestamp(root.longOrNull("time")),
            isSelf = isSelf,
            selfId = selfId,
            kind = content.kind,
            media = content.media,
        )
    }

    /**
     * 历史接口返回的消息对象有时带完整的 post_type/message_type，有时只有消息字段。
     * 这里统一归一化，并强制使用调用方已知的会话对端，避免私聊历史缺少 target_id 时丢消息。
     */
    fun parseHistory(
        raw: JsonObject,
        type: ConversationType,
        peerId: Long,
        selfId: Long,
    ): IncomingMessage? {
        val liveShaped = parseLiveEvent(raw)
        if (liveShaped != null) {
            return if (liveShaped.type == type && liveShaped.peerId == peerId) {
                liveShaped
            } else {
                liveShaped.copy(type = type, peerId = peerId, selfId = if (selfId != 0L) selfId else liveShaped.selfId)
            }
        }

        val remoteId = raw.longOrNull("message_id") ?: raw.longOrNull("message_seq") ?: return null
        val postType = raw.stringOrEmpty("post_type")
        val sender = raw.obj("sender")
        val userId = raw.longOrNull("user_id") ?: sender?.longOrNull("user_id") ?: 0L
        val isSelf = (selfId != 0L && userId == selfId) || postType == "message_sent"
        val senderId = if (isSelf) selfId.takeIf { it > 0 } ?: userId else userId
        val senderName = resolveSenderName(sender, type == ConversationType.GROUP, isSelf, senderId)
        val content = parseContent(raw["message"], raw.stringOrEmpty("raw_message"))
        return IncomingMessage(
            type = type,
            peerId = peerId,
            remoteId = remoteId,
            senderId = senderId,
            senderName = senderName,
            text = content.text,
            timestamp = normalizeTimestamp(raw.longOrNull("time")),
            isSelf = isSelf,
            selfId = selfId,
            kind = content.kind,
            media = content.media,
        )
    }

    private data class ParsedContent(
        val text: String,
        val kind: MessageKind,
        val media: MessageMedia?,
    )

    private fun parseContent(message: JsonElement?, rawMessage: String): ParsedContent {
        var kind = MessageKind.TEXT
        var media: MessageMedia? = null
        val rendered = when (message) {
            is JsonArray -> buildString {
                for (element in message) {
                    append(renderSegment(element))
                    if (media == null) {
                        val segment = element as? JsonObject ?: continue
                        val data = segment.obj("data")
                        when (segment.stringOrEmpty("type")) {
                            "image" -> parseImageSegment(data)?.let {
                                kind = MessageKind.IMAGE
                                media = it
                            }

                            "file" -> parseFileSegment(data)?.let {
                                kind = MessageKind.FILE
                                media = it
                            }
                        }
                    }
                }
            }

            is JsonPrimitive -> if (message.isString) {
                val parsed = parseCqContent(message.content)
                kind = parsed.kind
                media = parsed.media
                parsed.text
            } else {
                ""
            }

            else -> ""
        }.trim()
        val text = if (rendered.isNotBlank()) rendered else rawMessage.trim().ifBlank { "[消息]" }
        return ParsedContent(text = text, kind = kind, media = media)
    }

    fun renderMessage(message: JsonElement?, rawMessage: String): String =
        parseContent(message, rawMessage).text

    private fun renderSegment(element: JsonElement): String {
        val segment = element as? JsonObject ?: return ""
        val type = segment.stringOrEmpty("type")
        val data = segment.obj("data") ?: JsonObject(emptyMap())
        return when (type) {
            "text" -> data.stringOrEmpty("text")
            "at" -> when {
                data.stringOrEmpty("qq") == "all" -> "@全体成员 "
                data.stringOrEmpty("name").isNotBlank() -> "@${data.stringOrEmpty("name")} "
                data.stringOrEmpty("qq").isNotBlank() -> "@${data.stringOrEmpty("qq")} "
                else -> ""
            }

            "face" -> "[表情]"
            "mface" -> data.stringOrEmpty("summary").takeIf { it.isNotBlank() } ?: "[表情]"
            "image" -> data.stringOrEmpty("summary").takeIf { it.isNotBlank() } ?: "[图片]"
            "record" -> "[语音]"
            "video" -> "[视频]"
            "file" -> "[文件]"
            "json", "ark" -> "[卡片消息]"
            "forward" -> "[合并转发]"
            "poke" -> "[戳一戳]"
            "location" -> "[位置]"
            "contact" -> "[名片]"
            "music" -> "[音乐]"
            "share" -> "[链接]"
            "dice" -> "[骰子]"
            "rps" -> "[猜拳]"
            "markdown" -> "[消息]"
            "reply" -> ""
            else -> if (type.isBlank()) "" else "[消息]"
        }
    }

    /** SnowLuma 推荐 array 消息格式；这里兼容字符串 CQ 码，避免旧配置直接丢消息。 */
    fun renderCqString(input: String): String = parseCqContent(input).text

    private fun parseCqContent(input: String): ParsedContent {
        val builder = StringBuilder()
        var cursor = 0
        var kind = MessageKind.TEXT
        var media: MessageMedia? = null
        for (match in CQ_CODE_REGEX.findAll(input)) {
            builder.append(unescapeCq(input.substring(cursor, match.range.first)))
            val type = match.groupValues[1]
            val params = match.groupValues[2]
                .removePrefix(",")
                .split(',')
                .mapNotNull { part ->
                    val separator = part.indexOf('=')
                    if (separator <= 0) null
                    else part.substring(0, separator) to unescapeCq(part.substring(separator + 1))
                }
                .toMap()
            if (media == null) {
                when (type) {
                    "image" -> parseImageParams(params)?.let {
                        kind = MessageKind.IMAGE
                        media = it
                    }

                    "file" -> parseFileParams(params)?.let {
                        kind = MessageKind.FILE
                        media = it
                    }
                }
            }
            builder.append(
                when (type) {
                    "text" -> params["text"].orEmpty()
                    "at" -> when {
                        params["qq"] == "all" -> "@全体成员 "
                        !params["qq"].isNullOrBlank() -> "@${params["qq"]} "
                        else -> ""
                    }

                    "face" -> "[表情]"
                    "image" -> "[图片]"
                    "record" -> "[语音]"
                    "video" -> "[视频]"
                    "file" -> "[文件]"
                    "reply" -> ""
                    else -> "[消息]"
                },
            )
            cursor = match.range.last + 1
        }
        builder.append(unescapeCq(input.substring(cursor)))
        return ParsedContent(text = builder.toString(), kind = kind, media = media)
    }

    private fun parseImageSegment(data: JsonObject?): MessageMedia? = parseImageParams(
        data?.let { obj ->
            buildMap {
                obj.stringOrEmpty("file").takeIf { it.isNotBlank() }?.let { put("file", it) }
                obj.stringOrEmpty("url").takeIf { it.isNotBlank() }?.let { put("url", it) }
                obj.stringOrEmpty("file_id").takeIf { it.isNotBlank() }?.let { put("file_id", it) }
                obj.stringOrEmpty("file_name").takeIf { it.isNotBlank() }?.let { put("file_name", it) }
                obj.stringOrEmpty("name").takeIf { it.isNotBlank() }?.let { put("name", it) }
                obj.stringOrEmpty("summary").takeIf { it.isNotBlank() }?.let { put("summary", it) }
                obj.stringOrEmpty("mime_type").takeIf { it.isNotBlank() }?.let { put("mime_type", it) }
                obj.stringOrEmpty("file_hash").takeIf { it.isNotBlank() }?.let { put("file_hash", it) }
                obj.stringOrEmpty("md5").takeIf { it.isNotBlank() }?.let { put("md5", it) }
                obj.longOrNull("file_size")?.let { put("file_size", it.toString()) }
                obj.longOrNull("size")?.let { put("size", it.toString()) }
            }
        },
    )

    private fun parseFileSegment(data: JsonObject?): MessageMedia? = parseFileParams(
        data?.let { obj ->
            buildMap {
                obj.stringOrEmpty("file").takeIf { it.isNotBlank() }?.let { put("file", it) }
                obj.stringOrEmpty("url").takeIf { it.isNotBlank() }?.let { put("url", it) }
                obj.stringOrEmpty("file_id").takeIf { it.isNotBlank() }?.let { put("file_id", it) }
                obj.stringOrEmpty("id").takeIf { it.isNotBlank() }?.let { put("id", it) }
                obj.stringOrEmpty("file_name").takeIf { it.isNotBlank() }?.let { put("file_name", it) }
                obj.stringOrEmpty("name").takeIf { it.isNotBlank() }?.let { put("name", it) }
                obj.stringOrEmpty("mime_type").takeIf { it.isNotBlank() }?.let { put("mime_type", it) }
                obj.stringOrEmpty("file_hash").takeIf { it.isNotBlank() }?.let { put("file_hash", it) }
                obj.stringOrEmpty("md5").takeIf { it.isNotBlank() }?.let { put("md5", it) }
                obj.stringOrEmpty("hash").takeIf { it.isNotBlank() }?.let { put("hash", it) }
                obj.longOrNull("file_size")?.let { put("file_size", it.toString()) }
                obj.longOrNull("size")?.let { put("size", it.toString()) }
            }
        },
    )

    private fun parseImageParams(params: Map<String, String>?): MessageMedia? {
        if (params == null) return null
        val file = params["file"].orEmpty().trim()
        val url = params["url"].orEmpty().trim().ifBlank { file.takeIf(::isHttpUrl).orEmpty() }
        val fileId = params["file_id"].orEmpty().trim()
        if (file.isBlank() && url.isBlank() && fileId.isBlank()) return null
        val summary = params["summary"].orEmpty().trim()
        val fileName = params["file_name"].orEmpty().trim()
            .ifBlank { params["name"].orEmpty().trim() }
            .ifBlank { fileNameFrom(file) }
            .ifBlank { summary.trim('[', ']') }
            .ifBlank { "图片" }
        return MessageMedia(
            remoteUrl = url.takeIf(::isHttpUrl),
            fileName = fileName,
            mimeType = params["mime_type"].orEmpty().trim().ifBlank { guessMimeType(fileName, image = true) },
            sizeBytes = (params["file_size"] ?: params["size"])?.toLongOrNull(),
            fileId = fileId.takeIf { it.isNotBlank() },
            serverFile = file.takeIf { it.isNotBlank() && !isHttpUrl(it) },
            fileHash = (params["file_hash"] ?: params["md5"])?.takeIf { it.isNotBlank() },
        )
    }

    private fun parseFileParams(params: Map<String, String>?): MessageMedia? {
        if (params == null) return null
        val file = params["file"].orEmpty().trim()
        val url = params["url"].orEmpty().trim().ifBlank { file.takeIf(::isHttpUrl).orEmpty() }
        val fileId = params["file_id"].orEmpty().trim().ifBlank { params["id"].orEmpty().trim() }
        if (file.isBlank() && url.isBlank() && fileId.isBlank()) return null
        val fileName = params["file_name"].orEmpty().trim()
            .ifBlank { params["name"].orEmpty().trim() }
            .ifBlank { fileNameFrom(url.ifBlank { file }) }
            .ifBlank { "文件" }
        return MessageMedia(
            remoteUrl = url.takeIf(::isHttpUrl),
            fileName = fileName,
            mimeType = params["mime_type"].orEmpty().trim().ifBlank { guessMimeType(fileName, image = false) },
            sizeBytes = (params["file_size"] ?: params["size"])?.toLongOrNull(),
            fileId = fileId.takeIf { it.isNotBlank() },
            serverFile = file.takeIf { it.isNotBlank() && !isHttpUrl(it) },
            fileHash = (params["file_hash"] ?: params["md5"] ?: params["hash"])?.takeIf { it.isNotBlank() },
        )
    }

    private fun isHttpUrl(value: String): Boolean =
        value.startsWith("http://", ignoreCase = true) || value.startsWith("https://", ignoreCase = true)

    private fun fileNameFrom(raw: String): String {
        val value = raw.trim()
        if (value.isBlank() || value.startsWith("base64://", ignoreCase = true)) return ""
        val withoutQuery = value.substringBefore('?').substringBefore('#')
        val segment = withoutQuery.substringAfterLast('/').substringAfterLast('\\')
        val decoded = runCatching { URLDecoder.decode(segment, "UTF-8") }.getOrDefault(segment)
        return decoded.trim().take(MAX_FILE_NAME_LENGTH).takeIf { it.isNotBlank() && it.length <= 120 }
            ?.takeUnless { it.length > 40 && !it.contains('.') && it.all { c -> c.isLetterOrDigit() || c == '_' || c == '-' } }
            .orEmpty()
    }

    private fun guessMimeType(fileName: String, image: Boolean): String? {
        val ext = fileName.substringAfterLast('.', "").lowercase()
        val mime = when (ext) {
            "jpg", "jpeg" -> "image/jpeg"
            "png" -> "image/png"
            "gif" -> "image/gif"
            "webp" -> "image/webp"
            "bmp" -> "image/bmp"
            "heic", "heif" -> "image/heif"
            "pdf" -> "application/pdf"
            "txt", "log", "md" -> "text/plain"
            "zip" -> "application/zip"
            "rar" -> "application/vnd.rar"
            "7z" -> "application/x-7z-compressed"
            "tar", "gz" -> "application/gzip"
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
        return mime ?: if (image) "image/*" else null
    }

    private const val MAX_FILE_NAME_LENGTH = 120

    private fun unescapeCq(value: String): String = value
        .replace("&#91;", "[")
        .replace("&#93;", "]")
        .replace("&#44;", ",")
        .replace("&amp;", "&")

    private fun resolveSenderName(
        sender: JsonObject?,
        isGroup: Boolean,
        isSelf: Boolean,
        fallbackId: Long,
    ): String {
        if (isSelf) return "我"
        if (sender != null) {
            if (isGroup) {
                val card = sender.stringOrEmpty("card")
                if (card.isNotBlank()) return card
            }
            val nickname = sender.stringOrEmpty("nickname")
            if (nickname.isNotBlank()) return nickname
        }
        return if (fallbackId > 0) fallbackId.toString() else "未知"
    }

    private fun normalizeTimestamp(value: Long?): Long {
        val raw = value ?: 0L
        if (raw <= 0L) return System.currentTimeMillis()
        return if (raw < 100_000_000_000L) raw * 1000L else raw
    }

    private val CQ_CODE_REGEX = Regex("\\[CQ:([A-Za-z_]+)((?:,[^\\]]*)?)\\]")
}

internal fun JsonObject.stringOrEmpty(key: String): String =
    (this[key] as? JsonPrimitive)?.contentOrNull.orEmpty()

internal fun JsonObject.longOrNull(key: String): Long? {
    val primitive = this[key] as? JsonPrimitive ?: return null
    return if (primitive.isString) primitive.content.toLongOrNull() else primitive.longOrNull
}

internal fun JsonObject.obj(key: String): JsonObject? = this[key] as? JsonObject
