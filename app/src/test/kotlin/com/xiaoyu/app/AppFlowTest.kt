package com.xiaoyu.app

import android.graphics.Bitmap
import android.graphics.Canvas
import android.net.Uri
import android.view.View
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.AndroidComposeTestRule
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import com.xiaoyu.core.model.ConversationType
import com.xiaoyu.core.model.MessageKind
import com.xiaoyu.core.model.OutgoingMedia
import com.xiaoyu.core.security.AesGcmBackupCipher
import com.xiaoyu.core.security.EncryptedPayload
import com.xiaoyu.core.security.SecretVault
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import okio.Buffer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowDialog
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.Collections
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference

/**
 * 用 Robolectric 在 JVM 上跑通真实主流程：
 * 邮箱注册 → 配置 SnowLuma（内置假 OneBot 服务端）→ 连接 → 发起群聊 → 收到私聊 → 发送 → 未读
 * → 配置 Nextcloud → 自动加密备份 → 关闭自动备份 → 新消息 → 从云端恢复 → 退出登录。
 * 不依赖模拟器，但走的是真实 Room / DataStore / OkHttp / Compose 代码。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xhdpi", application = TestXiaoyuApplication::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AppFlowTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    private val server = FakeOneBotServer()
    private val nextcloud = FakeNextcloudServer()
    private val media = FakeMediaServer()

    @After
    fun tearDown() {
        server.shutdown()
        nextcloud.shutdown()
        media.shutdown()
    }

    @Test
    fun registerConnectChatSendUnreadAndLogout() {
        composeRule.waitForText("只聊天，就够了。")
        capture("01-login")

        // 1. 注册本机邮箱账号
        composeRule.onNodeWithText("注册").performClick()
        val authFields = composeRule.onAllNodes(hasSetTextAction())
        authFields[0].performTextInput("demo@xiaoyu.app")
        authFields[1].performTextInput("secret123")
        authFields[2].performTextInput("secret123")
        capture("02-register")
        composeRule.onNodeWithText("创建账号").performClick()

        composeRule.waitForText("连接 SnowLuma，开始聊天")
        capture("03-home-empty")

        // 2. 进入 SnowLuma 连接页，先验证错误提示，再保存正确地址
        composeRule.onNodeWithText("去连接").performClick()
        composeRule.waitForText("连接配置")

        val connectionFields = composeRule.onAllNodes(hasSetTextAction())
        connectionFields[0].performTextInput("not a url")
        composeRule.onNodeWithText("保存并连接").performClick()
        composeRule.waitForText("地址格式不正确", substring = true)
        capture("04-connection-error")

        server.start()
        connectionFields[0].performTextClearance()
        connectionFields[0].performTextInput(server.wsUrl())
        composeRule.onNodeWithText("保存并连接").performClick()

        composeRule.waitForText("已连接", substring = true)
        composeRule.waitForText("测试机器人", substring = true)
        composeRule.waitForCondition {
            server.friendListServed.get() && server.groupListServed.get()
        }
        capture("05-connection-connected")

        // 通过真实容器验证“导入本地文件 → 分块上传到 SnowLuma → 发布文件”链路
        val appContainer = (composeRule.activity.application as XiaoyuApplication).container
        val uploadSource = File(composeRule.activity.cacheDir, "manual.txt").apply {
            writeText("upload from app flow")
        }
        val imported = runBlocking {
            appContainer.chatMediaStore.importLocal(
                "demo@xiaoyu.app",
                Uri.fromFile(uploadSource).toString(),
            )
        }
        val receipt = runBlocking {
            appContainer.connectionManager.sendMedia(
                accountId = "demo@xiaoyu.app",
                type = ConversationType.PRIVATE,
                targetId = 20002L,
                media = OutgoingMedia(
                    kind = MessageKind.FILE,
                    localPath = imported.localPath,
                    fileName = "manual.txt",
                    mimeType = imported.mimeType,
                ),
            )
        }
        assertEquals("private-file-sent-1", receipt.fileId)
        assertEquals(listOf("manual.txt"), server.uploadedPrivateFiles.toList())

        // 3. 回到消息页，通过“+”从同步下来的通讯录发起群聊
        composeRule.onNodeWithContentDescription("返回").performClick()
        composeRule.waitForText("已连接 · 测试机器人")

        composeRule.onNodeWithContentDescription("发起聊天").performClick()
        composeRule.waitForText("选择一位好友或一个群聊，开始对话。")
        composeRule.waitForText("小鱼研发群")
        capture("06-new-chat")
        composeRule.onNodeWithText("小鱼研发群").performClick()
        composeRule.waitForText("群聊")
        composeRule.waitForText("还没有消息")
        capture("07-group-empty")
        composeRule.onNodeWithContentDescription("返回").performClick()
        composeRule.waitForText("已连接 · 测试机器人")

        // 4. 假 SnowLuma 推送一条私聊消息，列表出现会话与未读
        server.pushPrivateMessage(
            messageId = 7001L,
            userId = 20002L,
            nickname = "小渔",
            text = "你好，小鱼",
        )
        composeRule.waitForText("鱼哥")
        composeRule.waitForText("你好，小鱼")
        composeRule.waitForCondition {
            composeRule.onAllNodesWithText("1").fetchSemanticsNodes().isNotEmpty()
        }
        capture("08-home-unread")

        // 5. 进入会话，未读清零，并发送一条消息
        composeRule.onNodeWithText("鱼哥").performClick()
        composeRule.waitForText("私聊")
        composeRule.waitForText("你好，小鱼")
        capture("09-chat")

        composeRule.onAllNodes(hasSetTextAction())[0].performTextInput("收到")
        composeRule.waitForIdle()
        composeRule.onNodeWithText("发送").performClick()
        composeRule.waitForCondition { server.sentPrivateTexts.contains("收到") }
        composeRule.waitForText("收到")
        composeRule.waitForCondition {
            composeRule.onAllNodesWithContentDescription("发送中").fetchSemanticsNodes().isEmpty()
        }
        capture("10-chat-sent")

        // 5b. 接收图片与文件：图片自动下载，文件点击后下载并请求打开
        media.start()
        server.pushPrivateImage(
            messageId = 7010L,
            userId = 20002L,
            nickname = "小渔",
            url = media.url("/pic.png"),
            fileName = "pic.png",
            size = 128L,
        )
        server.pushPrivateFile(
            messageId = 7011L,
            userId = 20002L,
            nickname = "小渔",
            url = media.url("/files/资料.txt"),
            fileName = "资料.txt",
            fileId = "file-7011",
            size = 10L,
        )
        composeRule.waitForCondition {
            composeRule.onAllNodesWithContentDescription("图片消息").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.waitForText("资料.txt")
        composeRule.waitForCondition { media.requests.contains("/pic.png") }
        composeRule.onNodeWithText("资料.txt").performClick()
        composeRule.waitForCondition { media.requests.any { it.startsWith("/files/") } }
        composeRule.waitForCondition {
            composeRule.onAllNodesWithText("点击打开", substring = true).fetchSemanticsNodes().isNotEmpty()
        }
        capture("10b-chat-media")

        // 6. 回到消息页，再收到一条消息产生未读；再次打开后未读清零
        composeRule.onNodeWithContentDescription("返回").performClick()
        composeRule.waitForText("已连接 · 测试机器人")
        composeRule.waitForCondition {
            composeRule.onAllNodesWithText("1").fetchSemanticsNodes().isEmpty()
        }

        server.pushPrivateMessage(
            messageId = 7002L,
            userId = 20002L,
            nickname = "小渔",
            text = "第二条消息",
        )
        composeRule.waitForText("第二条消息")
        composeRule.waitForCondition {
            composeRule.onAllNodesWithText("1").fetchSemanticsNodes().isNotEmpty()
        }

        composeRule.onNodeWithText("鱼哥").performClick()
        composeRule.waitForText("第二条消息")
        composeRule.onNodeWithContentDescription("返回").performClick()
        composeRule.waitForText("已连接 · 测试机器人")
        composeRule.waitForCondition {
            composeRule.onAllNodesWithText("1").fetchSemanticsNodes().isEmpty()
        }

        // 7. Nextcloud：配置 → 自动加密备份 → 关闭自动备份 → 新消息 → 从云端恢复
        nextcloud.start()
        composeRule.onNodeWithText("我").performClick()
        composeRule.waitForText("本机邮箱账号")
        composeRule.waitForText("Nextcloud 备份")
        capture("11-profile")

        composeRule.onNodeWithText("Nextcloud 备份").performClick()
        composeRule.waitForText("聊天记录目前只在本机")
        capture("12-nextcloud-empty")

        val ncFields = composeRule.onAllNodes(hasSetTextAction())
        ncFields[0].performScrollTo().performTextInput(nextcloud.baseUrl())
        ncFields[1].performScrollTo().performTextInput("alice")
        ncFields[2].performScrollTo().performTextInput("app-pass")
        ncFields[4].performScrollTo().performTextInput("backup-pass-1")
        composeRule.onNodeWithText("保存配置").performScrollTo().performClick()

        composeRule.waitForText("已保存配置")
        composeRule.waitForCondition(20_000) { nextcloud.putCount.get() >= 1 }
        composeRule.waitForText("已加密备份到 Nextcloud")
        assertTrue(
            "应先创建远程目录再上传备份",
            nextcloud.requests.contains("MKCOL /remote.php/dav/files/alice/Xiaoyu/"),
        )
        assertTrue(
            "备份文件应位于远程目录下并使用 .xybak 后缀",
            nextcloud.requests.any { request ->
                request.startsWith("PUT /remote.php/dav/files/alice/Xiaoyu/xiaoyu-") &&
                    request.endsWith(".xybak")
            },
        )
        val uploaded = nextcloud.uploadedBytes.get() ?: error("未收到备份文件")
        val uploadedText = String(uploaded, Charsets.UTF_8)
        assertTrue(uploadedText.contains("xiaoyu-backup"))
        assertFalse("云端备份不应包含明文聊天内容", uploadedText.contains("你好，小鱼"))
        assertFalse("云端备份不应包含明文聊天内容", uploadedText.contains("第二条消息"))
        assertFalse("云端备份不应包含邮箱账号", uploadedText.contains("demo@xiaoyu.app"))
        composeRule.onNodeWithText("已加密备份到 Nextcloud").performScrollTo()
        composeRule.waitForIdle()
        capture("13-nextcloud-backed-up")

        // 关闭自动备份并保存，避免后面的新消息触发第二次上传
        composeRule.onNode(isToggleable()).performScrollTo().performClick()
        composeRule.onNodeWithText("保存配置").performScrollTo().performClick()
        composeRule.waitForText("已保存配置")
        composeRule.waitForText("自动备份已关闭，仍可手动备份")

        // 备份之后收到的新消息只在本机
        server.pushPrivateMessage(
            messageId = 7003L,
            userId = 20002L,
            nickname = "小渔",
            text = "备份之后的新消息",
        )
        composeRule.onNodeWithContentDescription("返回").performClick()
        composeRule.waitForText("本机邮箱账号")
        composeRule.onNodeWithText("消息").performClick()
        composeRule.waitForText("备份之后的新消息")

        // 回到 Nextcloud 页，从云端恢复：用备份覆盖本机当前账号数据
        composeRule.onNodeWithText("我").performClick()
        composeRule.waitForText("本机邮箱账号")
        composeRule.onNodeWithText("Nextcloud 备份").performClick()
        composeRule.waitForText("自动备份已关闭")
        composeRule.onNodeWithText("从云端恢复").performScrollTo().performClick()
        composeRule.waitForText("从云端恢复？")
        capture("14-nextcloud-restore-confirm")
        composeRule.onNodeWithText("恢复").performClick()
        composeRule.waitForText("已从 Nextcloud 恢复当前账号的聊天记录")
        assertTrue(
            "恢复时应读取同一个远程备份文件",
            nextcloud.requests.any { request ->
                request.startsWith("GET /remote.php/dav/files/alice/Xiaoyu/xiaoyu-") &&
                    request.endsWith(".xybak")
            },
        )

        composeRule.onNodeWithContentDescription("返回").performClick()
        composeRule.waitForText("本机邮箱账号")
        composeRule.onNodeWithText("消息").performClick()
        composeRule.waitForText("鱼哥")
        composeRule.waitForText("第二条消息")
        composeRule.waitForCondition {
            composeRule.onAllNodesWithText("备份之后的新消息").fetchSemanticsNodes().isEmpty()
        }
        capture("15-home-after-restore")

        // 8. “我”页面与退出登录
        composeRule.onNodeWithText("我").performClick()
        composeRule.waitForText("本机邮箱账号")
        composeRule.onNodeWithText("退出登录").performClick()
        composeRule.waitForText("退出登录？")
        capture("16-logout-confirm")
        composeRule.onAllNodesWithText("退出登录").onLast().performClick()
        composeRule.waitForText("只聊天，就够了。")
    }

    /**
     * 把当前 Activity 的根视图直接绘制到 Bitmap，保存到 app/build/outputs/screenshots。
     * 不走 PixelCopy，因此可在 Robolectric 的原生图形模式下工作，方便没有设备时检查真实排版。
     */
    private fun capture(name: String) {
        composeRule.waitForIdle()
        val view: View = composeRule.activity.window.decorView
        if (view.width == 0 || view.height == 0) {
            val metrics = composeRule.activity.resources.displayMetrics
            view.measure(
                View.MeasureSpec.makeMeasureSpec(metrics.widthPixels, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(metrics.heightPixels, View.MeasureSpec.EXACTLY),
            )
            view.layout(0, 0, metrics.widthPixels, metrics.heightPixels)
        }
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bitmap))
        save(bitmap, name)

        // 弹窗与底部弹层在独立窗口里，单独截一张。
        val dialog = ShadowDialog.getLatestDialog()
        val dialogView = dialog?.takeIf { it.isShowing }?.window?.decorView
        if (dialogView != null && dialogView.width > 0 && dialogView.height > 0) {
            val dialogBitmap = Bitmap.createBitmap(dialogView.width, dialogView.height, Bitmap.Config.ARGB_8888)
            dialogView.draw(Canvas(dialogBitmap))
            save(dialogBitmap, "$name-dialog")
        }
    }

    private fun save(bitmap: Bitmap, name: String) {
        val directory = File("build/outputs/screenshots").apply { mkdirs() }
        File(directory, "$name.png").outputStream().use { output ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, output)
        }
    }
}

/**
 * Robolectric 的主线程 Looper 是暂停模式：后台线程（Room / OkHttp）把结果投递回主线程后，
 * 需要主动 waitForIdle 才能让 Compose 处理。这里用真实时间轮询，避免 Compose 时钟与真实 IO 脱节。
 */
private fun AndroidComposeTestRule<*, *>.waitForCondition(
    timeoutMillis: Long = 15_000,
    condition: () -> Boolean,
) {
    val deadline = System.currentTimeMillis() + timeoutMillis
    while (true) {
        waitForIdle()
        if (condition()) return
        if (System.currentTimeMillis() >= deadline) {
            throw AssertionError("Condition not satisfied within ${timeoutMillis}ms")
        }
        Thread.sleep(50)
    }
}

private fun AndroidComposeTestRule<*, *>.waitForText(
    text: String,
    substring: Boolean = false,
    timeoutMillis: Long = 15_000,
) {
    waitForCondition(timeoutMillis) {
        onAllNodesWithText(text, substring = substring).fetchSemanticsNodes().isNotEmpty()
    }
}

private class FakeOneBotServer {
    private val json = Json { isLenient = true }
    private val webSocket = AtomicReference<WebSocket?>()
    private var server: MockWebServer? = null

    val friendListServed = AtomicBoolean(false)
    val groupListServed = AtomicBoolean(false)
    val sentPrivateTexts = CopyOnWriteArrayList<String>()
    val uploadedPrivateFiles = CopyOnWriteArrayList<String>()
    private val uploads = ConcurrentHashMap<String, PendingUpload>()

    private data class PendingUpload(
        val fileName: String,
        val fileSize: Long,
        val totalChunks: Int,
    )

    private val listener = object : WebSocketListener() {
        override fun onOpen(webSocket: WebSocket, response: Response) {
            this@FakeOneBotServer.webSocket.set(webSocket)
        }

        override fun onMessage(webSocket: WebSocket, text: String) {
            val root = json.parseToJsonElement(text).jsonObject
            val action = root["action"]?.jsonPrimitive?.content ?: return
            val echo: JsonElement = root["echo"] ?: return
            when (action) {
                "get_login_info" -> webSocket.send(
                    ok("""{"user_id":10001,"nickname":"测试机器人"}""", echo),
                )

                "get_friend_list" -> {
                    friendListServed.set(true)
                    webSocket.send(
                        ok("""[{"user_id":20002,"nickname":"小渔","remark":"鱼哥"}]""", echo),
                    )
                }

                "get_group_list" -> {
                    groupListServed.set(true)
                    webSocket.send(
                        ok("""[{"group_id":90001,"group_name":"小鱼研发群","member_count":8}]""", echo),
                    )
                }

                "get_friend_msg_history" -> webSocket.send(ok("""{"messages":[]}""", echo))

                "get_group_msg_history" -> webSocket.send(ok("""{"messages":[]}""", echo))

                "send_private_msg" -> {
                    val params = root["params"]!!.jsonObject
                    val messageText = extractText(params["message"].toString())
                    if (messageText.isNotBlank()) sentPrivateTexts += messageText
                    webSocket.send(ok("""{"message_id":9001}""", echo))
                }

                "send_group_msg" -> webSocket.send(ok("""{"message_id":9002}""", echo))

                "upload_file_stream" -> {
                    val params = root["params"]!!.jsonObject
                    val streamId = params["stream_id"]?.jsonPrimitive?.content.orEmpty()
                    if (params["is_complete"]?.jsonPrimitive?.content == "true") {
                        val info = uploads[streamId]
                        if (info == null) {
                            webSocket.send(
                                """{"status":"failed","retcode":1404,"wording":"unknown stream","data":null,"echo":$echo}""",
                            )
                        } else {
                            webSocket.send(
                                ok(
                                    """
                                    {"type":"response","status":"file_complete","stream_id":"$streamId",
                                     "received_chunks":${info.totalChunks},"total_chunks":${info.totalChunks},
                                     "file_path":"/tmp/snowluma/${info.fileName}","file_name":"${info.fileName}",
                                     "file_size":${info.fileSize},"sha256":"${"0".repeat(64)}"}
                                    """.trimIndent(),
                                    echo,
                                ),
                            )
                        }
                    } else {
                        val fileName = params["filename"]?.jsonPrimitive?.content.orEmpty().ifBlank { "file" }
                        val totalChunks = params["total_chunks"]?.jsonPrimitive?.content?.toIntOrNull() ?: 1
                        val fileSize = params["file_size"]?.jsonPrimitive?.content?.toLongOrNull() ?: 0L
                        val chunkIndex = params["chunk_index"]?.jsonPrimitive?.content?.toIntOrNull() ?: 0
                        uploads[streamId] = PendingUpload(fileName, fileSize, totalChunks)
                        webSocket.send(
                            ok(
                                """
                                {"type":"stream","status":"chunk_received","stream_id":"$streamId",
                                 "received_chunks":${chunkIndex + 1},"total_chunks":$totalChunks}
                                """.trimIndent(),
                                echo,
                            ),
                        )
                    }
                }

                "upload_private_file" -> {
                    val name = root["params"]!!.jsonObject["name"]?.jsonPrimitive?.content.orEmpty()
                    uploadedPrivateFiles += name
                    webSocket.send(ok("""{"file_id":"private-file-sent-1"}""", echo))
                }

                else -> webSocket.send(
                    """{"status":"failed","retcode":1404,"wording":"unknown action","data":null,"echo":$echo}""",
                )
            }
        }
    }

    fun start() {
        if (server != null) return
        val mock = MockWebServer()
        mock.enqueue(MockResponse().withWebSocketUpgrade(listener))
        mock.start()
        server = mock
    }

    fun wsUrl(): String {
        val url = server!!.url("/")
        return "ws://${url.host}:${url.port}/"
    }

    fun pushPrivateMessage(messageId: Long, userId: Long, nickname: String, text: String) {
        val nowSeconds = System.currentTimeMillis() / 1000
        val payload = """
            {
              "time": $nowSeconds,
              "self_id": 10001,
              "post_type": "message",
              "message_type": "private",
              "sub_type": "friend",
              "message_id": $messageId,
              "user_id": $userId,
              "message": [{"type": "text", "data": {"text": "$text"}}],
              "raw_message": "$text",
              "sender": {"user_id": $userId, "nickname": "$nickname"}
            }
        """.trimIndent()
        sendEvent(payload)
    }

    fun pushPrivateImage(
        messageId: Long,
        userId: Long,
        nickname: String,
        url: String,
        fileName: String,
        size: Long,
    ) {
        val nowSeconds = System.currentTimeMillis() / 1000
        val payload = """
            {
              "time": $nowSeconds,
              "self_id": 10001,
              "post_type": "message",
              "message_type": "private",
              "sub_type": "friend",
              "message_id": $messageId,
              "user_id": $userId,
              "message": [{"type": "image", "data": {
                "file": "$fileName",
                "url": "$url",
                "file_size": $size
              }}],
              "raw_message": "[图片]",
              "sender": {"user_id": $userId, "nickname": "$nickname"}
            }
        """.trimIndent()
        sendEvent(payload)
    }

    fun pushPrivateFile(
        messageId: Long,
        userId: Long,
        nickname: String,
        url: String,
        fileName: String,
        fileId: String,
        size: Long,
    ) {
        val nowSeconds = System.currentTimeMillis() / 1000
        val payload = """
            {
              "time": $nowSeconds,
              "self_id": 10001,
              "post_type": "message",
              "message_type": "private",
              "sub_type": "friend",
              "message_id": $messageId,
              "user_id": $userId,
              "message": [{"type": "file", "data": {
                "file": "/data/$fileName",
                "file_name": "$fileName",
                "file_id": "$fileId",
                "file_size": $size,
                "url": "$url"
              }}],
              "raw_message": "[文件]",
              "sender": {"user_id": $userId, "nickname": "$nickname"}
            }
        """.trimIndent()
        sendEvent(payload)
    }

    private fun sendEvent(payload: String) {
        val socket = webSocket.get() ?: error("WebSocket 尚未连接")
        assertTrue("事件发送失败", socket.send(payload))
    }

    fun shutdown() {
        webSocket.getAndSet(null)?.let { runCatching { it.close(1000, "test done") } }
        server?.let { runCatching { it.shutdown() } }
        server = null
    }

    private fun extractText(messageJson: String): String =
        Regex("\"text\"\\s*:\\s*\"([^\"]*)\"").find(messageJson)?.groupValues?.getOrNull(1).orEmpty()

    private fun ok(dataJson: String, echo: JsonElement): String =
        """{"status":"ok","retcode":0,"data":$dataJson,"echo":$echo}"""
}

/**
 * Robolectric 不实现 AndroidKeyStore，这里用真实 AES-GCM 模拟 Keystore 保险箱，
 * 让测试仍走完整的“加密落盘 → 解密读取”路径。
 */
private class InMemorySecretVault : SecretVault {
    private val cipher = AesGcmBackupCipher(iterations = 1_000)

    override fun encrypt(plainText: String): String {
        if (plainText.isEmpty()) return ""
        val payload = cipher.encrypt(plainText, "robolectric-vault")
        return "v1.${payload.iterations}.${payload.salt}.${payload.iv}.${payload.ciphertext}"
    }

    override fun decrypt(cipherText: String): String {
        if (cipherText.isEmpty()) return ""
        val parts = cipherText.split('.')
        require(parts.size == 5 && parts[0] == "v1") { "无法识别的密文格式" }
        return cipher.decrypt(
            EncryptedPayload(parts[1].toInt(), parts[2], parts[3], parts[4]),
            "robolectric-vault",
        )
    }
}

class TestXiaoyuApplication : XiaoyuApplication() {
    override fun createContainer(): AppContainer =
        AppContainer(this, secretVault = InMemorySecretVault())
}

/** 假的图片/文件下载源：/pic.png 返回真实 PNG，/files/ 下返回文本文件。 */
private class FakeMediaServer {
    private var server: MockWebServer? = null
    val requests = CopyOnWriteArrayList<String>()

    private val pngBytes: ByteArray by lazy {
        val bitmap = Bitmap.createBitmap(16, 16, Bitmap.Config.ARGB_8888)
        Canvas(bitmap).drawColor(android.graphics.Color.rgb(11, 155, 91))
        ByteArrayOutputStream().also { output ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, output)
        }.toByteArray()
    }

    private val dispatcher = object : Dispatcher() {
        override fun dispatch(request: RecordedRequest): MockResponse {
            val path = request.path ?: "/"
            requests += path
            return when {
                path.startsWith("/pic.png") -> MockResponse()
                    .setResponseCode(200)
                    .setHeader("Content-Type", "image/png")
                    .setBody(Buffer().write(pngBytes))

                path.startsWith("/files/") -> MockResponse()
                    .setResponseCode(200)
                    .setHeader("Content-Type", "text/plain")
                    .setBody("hello file")

                else -> MockResponse().setResponseCode(404)
            }
        }
    }

    fun start() {
        if (server != null) return
        val mock = MockWebServer()
        mock.dispatcher = dispatcher
        mock.start()
        server = mock
    }

    fun url(path: String): String = server!!.url(path).toString()

    fun shutdown() {
        server?.let { runCatching { it.shutdown() } }
        server = null
    }
}

/** 假的 Nextcloud WebDAV：按方法响应 MKCOL / PUT / GET，并记录收到的备份密文。 */
private class FakeNextcloudServer {
    private var server: MockWebServer? = null
    private val createdDirs = Collections.synchronizedSet(mutableSetOf<String>())

    val uploadedBytes = AtomicReference<ByteArray?>(null)
    val putCount = AtomicInteger(0)
    val requests = CopyOnWriteArrayList<String>()

    private val dispatcher = object : Dispatcher() {
        override fun dispatch(request: RecordedRequest): MockResponse {
            val path = request.path ?: "/"
            requests += "${request.method} $path"
            if (request.getHeader("Authorization").isNullOrBlank()) {
                return MockResponse().setResponseCode(401)
            }
            return when (request.method) {
                "MKCOL" -> {
                    val existed = !createdDirs.add(path)
                    MockResponse().setResponseCode(if (existed) 405 else 201)
                }

                "PUT" -> {
                    uploadedBytes.set(request.body.readByteArray())
                    putCount.incrementAndGet()
                    MockResponse().setResponseCode(201)
                }

                "GET" -> {
                    val bytes = uploadedBytes.get()
                    if (bytes == null) {
                        MockResponse().setResponseCode(404)
                    } else {
                        MockResponse().setResponseCode(200).setBody(Buffer().write(bytes))
                    }
                }

                else -> MockResponse().setResponseCode(405)
            }
        }
    }

    fun start() {
        if (server != null) return
        val mock = MockWebServer()
        mock.dispatcher = dispatcher
        mock.start()
        server = mock
    }

    fun baseUrl(): String = server!!.url("/").toString()

    fun shutdown() {
        server?.let { runCatching { it.shutdown() } }
        server = null
    }
}
