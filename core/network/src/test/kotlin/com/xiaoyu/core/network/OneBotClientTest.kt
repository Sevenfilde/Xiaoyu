package com.xiaoyu.core.network

import com.xiaoyu.core.domain.SnowLumaApiException
import com.xiaoyu.core.domain.SnowLumaConnectionException
import com.xiaoyu.core.domain.SnowLumaTimeoutException
import com.xiaoyu.core.model.ConversationType
import com.xiaoyu.core.model.MessageKind
import com.xiaoyu.core.model.OutgoingMedia
import com.xiaoyu.core.model.SnowLumaConfig
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.yield
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.File
import java.util.Base64
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference

class OneBotClientTest {

    private val json = Json { isLenient = true }
    private val servers = mutableListOf<MockWebServer>()
    private val clients = mutableListOf<OneBotClient>()

    @After
    fun tearDown() {
        clients.forEach { it.closeNow() }
        clients.clear()
        servers.forEach { runCatching { it.shutdown() } }
        servers.clear()
    }

    @Test
    fun `talks to SnowLuma over one websocket with token and echo correlation`() = runBlocking {
        val server = startFakeServer()
        val client = newClient(requestTimeoutMs = 3_000)
        val config = SnowLumaConfig(wsUrl = server.wsUrl(), accessToken = "secret-token")

        client.connect(config)
        assertTrue(client.isConnected)

        val handshake = server.takeRequest(2, TimeUnit.SECONDS)
        assertTrue(handshake!!.path!!.contains("access_token=secret-token"))
        assertEquals("Bearer secret-token", handshake.getHeader("Authorization"))

        val login = client.getLoginInfo()
        assertEquals(10001L, login.userId)
        assertEquals("小鱼机器人", login.nickname)

        val friends = client.getFriendList()
        assertEquals(1, friends.size)
        assertEquals(ConversationType.PRIVATE, friends.first().type)
        assertEquals(20002L, friends.first().targetId)
        assertEquals("鱼哥", friends.first().title)
        assertEquals("小渔 · QQ 20002", friends.first().subtitle)

        val groups = client.getGroupList()
        assertEquals(1, groups.size)
        assertEquals(ConversationType.GROUP, groups.first().type)
        assertEquals("小鱼研发群", groups.first().title)
        assertEquals("8 人", groups.first().subtitle)

        val friendHistory = client.getFriendHistory(20002L, anchorMessageId = null, count = 20)
        assertEquals(2, friendHistory.size)
        assertEquals("在吗", friendHistory[0].text)
        assertFalse(friendHistory[0].isSelf)
        assertEquals("在的", friendHistory[1].text)
        assertTrue(friendHistory[1].isSelf)
        assertEquals(20002L, friendHistory[1].peerId)

        val groupHistory = client.getGroupHistory(90001L, anchorMessageId = 500L, count = 20)
        assertEquals(1, groupHistory.size)
        assertEquals("组长", groupHistory[0].senderName)
        assertEquals("群历史", groupHistory[0].text)

        val sentPrivate = client.sendPrivateMessage(20002L, "你好")
        assertEquals(9001L, sentPrivate)
        val privateRequest = server.lastRequest.get()!!
        assertEquals("send_private_msg", privateRequest["action"]!!.jsonPrimitive.content)
        val privateParams = privateRequest["params"]!!.jsonObject
        assertEquals("20002", privateParams["user_id"]!!.jsonPrimitive.content)
        val segments = privateParams["message"].toString()
        assertTrue(segments.contains("\"type\":\"text\""))
        assertTrue(segments.contains("你好"))

        val sentGroup = client.sendGroupMessage(90001L, "大家好")
        assertEquals(9002L, sentGroup)

        server.failGroupSend.set(true)
        try {
            client.sendGroupMessage(90001L, "会失败")
            fail("expected SnowLumaApiException")
        } catch (error: SnowLumaApiException) {
            assertEquals(1200L, error.retcode)
            assertEquals("群不存在", error.wording)
        }

        val eventDeferred = async { client.events.first() }
        yield()
        server.pushEvent(
            """
            {
              "time": 1798200300, "self_id": 10001, "post_type": "message",
              "message_type": "private", "message_id": 777, "user_id": 20002,
              "message": [{"type": "text", "data": {"text": "实时消息"}}],
              "sender": {"user_id": 20002, "nickname": "小渔"}
            }
            """.trimIndent(),
        )
        val event = withTimeout(2_000) { eventDeferred.await() }
        assertEquals(777L, event.remoteId)
        assertEquals("实时消息", event.text)
        assertEquals(ConversationType.PRIVATE, event.type)

        client.closeNow()
        assertFalse(client.isConnected)
        withTimeout(1_000) { client.awaitClosed() }
    }

    @Test
    fun `uploads chunks and sends private image through SnowLuma`() = runBlocking {
        val server = startFakeServer()
        val client = newClient(requestTimeoutMs = 3_000)
        client.connect(SnowLumaConfig(server.wsUrl()))

        val file = File.createTempFile("xiaoyu-image-", ".jpg")
        try {
            val original = ByteArray(70_000) { index -> (index % 251).toByte() }
            file.writeBytes(original)
            val receipt = client.sendPrivateMedia(
                20002L,
                OutgoingMedia(
                    kind = MessageKind.IMAGE,
                    localPath = file.absolutePath,
                    fileName = "photo.jpg",
                    mimeType = "image/jpeg",
                ),
            )

            assertEquals(9001L, receipt.messageId)
            assertEquals(1, server.uploadCompletes.get())
            assertTrue(server.uploadedBytes().contentEquals(original))
            val request = server.lastRequest.get()!!
            assertEquals("send_private_msg", request["action"]!!.jsonPrimitive.content)
            val message = request["params"]!!.jsonObject["message"].toString()
            assertTrue(message.contains("\"type\":\"image\""))
            assertTrue(message.contains("/tmp/snowluma/photo.jpg"))
        } finally {
            file.delete()
        }
    }

    @Test
    fun `uploads and publishes group file via upload_group_file`() = runBlocking {
        val server = startFakeServer()
        val client = newClient(requestTimeoutMs = 3_000)
        client.connect(SnowLumaConfig(server.wsUrl()))

        val file = File.createTempFile("xiaoyu-doc-", ".zip")
        try {
            file.writeText("zip-bytes")
            val receipt = client.sendGroupMedia(
                90001L,
                OutgoingMedia(
                    kind = MessageKind.FILE,
                    localPath = file.absolutePath,
                    fileName = "资料.zip",
                    mimeType = "application/zip",
                ),
            )

            assertEquals("group-file-1", receipt.fileId)
            val request = server.lastRequest.get()!!
            assertEquals("upload_group_file", request["action"]!!.jsonPrimitive.content)
            val params = request["params"]!!.jsonObject
            assertEquals("90001", params["group_id"]!!.jsonPrimitive.content)
            assertEquals("/tmp/snowluma/资料.zip", params["file"]!!.jsonPrimitive.content)
            assertEquals("资料.zip", params["name"]!!.jsonPrimitive.content)
            assertEquals("true", params["upload_file"]!!.jsonPrimitive.content)
        } finally {
            file.delete()
        }
    }

    @Test
    fun `resolves image and group file urls through OneBot actions`() = runBlocking {
        val server = startFakeServer()
        val client = newClient(requestTimeoutMs = 3_000)
        client.connect(SnowLumaConfig(server.wsUrl()))

        val imageUrl = client.resolveMediaUrl(
            type = ConversationType.PRIVATE,
            targetId = 20002L,
            kind = MessageKind.IMAGE,
            serverFile = "abc.jpg",
            fileId = null,
            fileHash = null,
        )
        assertEquals("http://example.test/pic.png", imageUrl)

        val fileUrl = client.resolveMediaUrl(
            type = ConversationType.GROUP,
            targetId = 90001L,
            kind = MessageKind.FILE,
            serverFile = null,
            fileId = "group-file-1",
            fileHash = null,
        )
        assertEquals("http://example.test/group-file.zip", fileUrl)
    }

    @Test
    fun `reports handshake 401 as connection exception`() = runBlocking {
        val server = MockWebServer()
        server.enqueue(MockResponse().setResponseCode(401))
        server.start()
        servers += server

        val client = newClient(requestTimeoutMs = 2_000)
        val url = server.url("/")
        try {
            client.connect(SnowLumaConfig("ws://${url.host}:${url.port}/", "bad-token"))
            fail("expected connection failure")
        } catch (error: SnowLumaConnectionException) {
            assertTrue(error.message.orEmpty().contains("401"))
        }
        assertFalse(client.isConnected)
    }

    @Test
    fun `times out when SnowLuma never answers an action`() = runBlocking {
        val server = startFakeServer(ignoreFriendList = true)
        val client = newClient(requestTimeoutMs = 300)
        client.connect(SnowLumaConfig(server.wsUrl()))
        assertEquals("小鱼机器人", client.getLoginInfo().nickname)

        try {
            client.getFriendList()
            fail("expected timeout")
        } catch (error: SnowLumaTimeoutException) {
            assertTrue(error.message.orEmpty().contains("超时"))
        }
    }

    @Test
    fun `awaitClosed resumes when the server closes the socket`() = runBlocking {
        val server = startFakeServer()
        val client = newClient(requestTimeoutMs = 2_000)
        client.connect(SnowLumaConfig(server.wsUrl()))
        client.getLoginInfo()

        val closed = async { client.awaitClosed() }
        yield()
        server.closeFromServer()
        withTimeout(2_000) { closed.await() }
        assertFalse(client.isConnected)
    }

    private fun newClient(requestTimeoutMs: Long): OneBotClient {
        val http = OkHttpClient.Builder()
            .connectTimeout(2, TimeUnit.SECONDS)
            .readTimeout(0, TimeUnit.MILLISECONDS)
            .build()
        return OneBotClient(httpClient = http, requestTimeoutMs = requestTimeoutMs).also { clients += it }
    }

    private fun startFakeServer(ignoreFriendList: Boolean = false): FakeOneBotServer {
        val server = MockWebServer()
        val fake = FakeOneBotServer(ignoreFriendList)
        server.enqueue(MockResponse().withWebSocketUpgrade(fake.listener))
        server.start()
        servers += server
        fake.attach(server)
        return fake
    }

    private class FakeOneBotServer(
        private val ignoreFriendList: Boolean = false,
    ) {
        private val json = Json { isLenient = true }
        private val socket = AtomicReference<WebSocket>()
        private var server: MockWebServer? = null
        val lastRequest = AtomicReference<JsonObject?>()
        val failGroupSend = AtomicBoolean(false)
        val uploadCompletes = AtomicInteger(0)
        private val uploads = ConcurrentHashMap<String, UploadState>()

        private data class UploadState(
            val fileName: String,
            val totalChunks: Int,
            val chunks: MutableList<ByteArray> = CopyOnWriteArrayList(),
        )

        fun uploadedBytes(): ByteArray {
            val state = uploads.values.firstOrNull() ?: return ByteArray(0)
            val total = state.chunks.sumOf { it.size }
            val result = ByteArray(total)
            var offset = 0
            for (chunk in state.chunks) {
                chunk.copyInto(result, offset)
                offset += chunk.size
            }
            return result
        }

        val listener = object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                socket.set(webSocket)
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                val root = json.parseToJsonElement(text).jsonObject
                val action = root["action"]?.jsonPrimitive?.content ?: return
                val echo: JsonElement = root["echo"] ?: return
                lastRequest.set(root)
                when (action) {
                    "get_login_info" -> webSocket.send(
                        ok("""{"user_id":10001,"nickname":"小鱼机器人"}""", echo),
                    )

                    "get_friend_list" -> if (!ignoreFriendList) {
                        webSocket.send(
                            ok("""[{"user_id":20002,"nickname":"小渔","remark":"鱼哥"}]""", echo),
                        )
                    }

                    "get_group_list" -> webSocket.send(
                        ok("""[{"group_id":90001,"group_name":"小鱼研发群","member_count":8}]""", echo),
                    )

                    "get_friend_msg_history" -> webSocket.send(
                        ok(
                            """
                            {"messages":[
                              {"message_id":501,"user_id":20002,"time":1798200100,
                               "sender":{"user_id":20002,"nickname":"小渔"},
                               "message":[{"type":"text","data":{"text":"在吗"}}]},
                              {"message_id":502,"user_id":10001,"time":1798200200,
                               "sender":{"user_id":10001,"nickname":"小鱼机器人"},
                               "message":[{"type":"text","data":{"text":"在的"}}]}
                            ]}
                            """.trimIndent(),
                            echo,
                        ),
                    )

                    "get_group_msg_history" -> webSocket.send(
                        ok(
                            """
                            {"messages":[
                              {"message_id":600,"user_id":20003,"time":1798200150,
                               "sender":{"user_id":20003,"nickname":"pm","card":"组长"},
                               "message":[{"type":"text","data":{"text":"群历史"}}]}
                            ]}
                            """.trimIndent(),
                            echo,
                        ),
                    )

                    "send_private_msg" -> webSocket.send(ok("""{"message_id":9001}""", echo))

                    "send_group_msg" -> if (failGroupSend.get()) {
                        webSocket.send(
                            """{"status":"failed","retcode":1200,"wording":"群不存在","data":null,"echo":$echo}""",
                        )
                    } else {
                        webSocket.send(ok("""{"message_id":9002}""", echo))
                    }

                    "upload_file_stream" -> {
                        val params = root["params"]!!.jsonObject
                        val streamId = params["stream_id"]!!.jsonPrimitive.content
                        if (params["is_complete"]?.jsonPrimitive?.content == "true") {
                            val state = uploads[streamId] ?: error("unknown stream $streamId")
                            uploadCompletes.incrementAndGet()
                            val size = state.chunks.sumOf { it.size }
                            webSocket.send(
                                ok(
                                    """
                                    {"type":"response","status":"file_complete","stream_id":"$streamId",
                                     "received_chunks":${state.chunks.size},"total_chunks":${state.totalChunks},
                                     "file_path":"/tmp/snowluma/${state.fileName}","file_name":"${state.fileName}",
                                     "file_size":$size,"sha256":"${"0".repeat(64)}"}
                                    """.trimIndent(),
                                    echo,
                                ),
                            )
                        } else {
                            val fileName = params["filename"]!!.jsonPrimitive.content
                            val totalChunks = params["total_chunks"]!!.jsonPrimitive.content.toInt()
                            val index = params["chunk_index"]!!.jsonPrimitive.content.toInt()
                            val data = Base64.getDecoder().decode(params["chunk_data"]!!.jsonPrimitive.content)
                            val state = uploads.computeIfAbsent(streamId) {
                                UploadState(fileName, totalChunks)
                            }
                            state.chunks.add(data)
                            webSocket.send(
                                ok(
                                    """
                                    {"type":"stream","status":"chunk_received","stream_id":"$streamId",
                                     "received_chunks":${index + 1},"total_chunks":$totalChunks}
                                    """.trimIndent(),
                                    echo,
                                ),
                            )
                        }
                    }

                    "upload_private_file" -> webSocket.send(ok("""{"file_id":"private-file-1"}""", echo))

                    "upload_group_file" -> webSocket.send(ok("""{"file_id":"group-file-1"}""", echo))

                    "get_image" -> webSocket.send(
                        ok("""{"file":"/tmp/pic.png","url":"http://example.test/pic.png"}""", echo),
                    )

                    "get_group_file_url" -> webSocket.send(
                        ok("""{"url":"http://example.test/group-file.zip"}""", echo),
                    )

                    "get_file" -> webSocket.send(
                        ok("""{"url":"http://example.test/file"}""", echo),
                    )

                    else -> webSocket.send(
                        """{"status":"failed","retcode":1404,"wording":"unknown action","data":null,"echo":$echo}""",
                    )
                }
            }
        }

        fun attach(server: MockWebServer) {
            this.server = server
        }

        fun pushEvent(eventJson: String) {
            socket.get().send(eventJson)
        }

        fun closeFromServer() {
            socket.get().close(1000, "server closing")
        }

        fun takeRequest(timeout: Long, unit: TimeUnit) = server!!.takeRequest(timeout, unit)

        fun wsUrl(): String {
            val url = server!!.url("/")
            return "ws://${url.host}:${url.port}/"
        }

        private fun ok(dataJson: String, echo: JsonElement): String =
            """{"status":"ok","retcode":0,"data":$dataJson,"echo":$echo}"""
    }
}
