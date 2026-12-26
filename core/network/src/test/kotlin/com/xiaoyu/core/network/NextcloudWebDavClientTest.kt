package com.xiaoyu.core.network

import com.xiaoyu.core.domain.NextcloudAuthException
import com.xiaoyu.core.domain.NextcloudException
import com.xiaoyu.core.domain.NextcloudNotFoundException
import com.xiaoyu.core.model.NextcloudConfig
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okio.Buffer
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.Base64

class NextcloudWebDavClientTest {

    private lateinit var server: MockWebServer
    private lateinit var client: NextcloudWebDavClient

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        client = NextcloudWebDavClient()
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    private fun config(
        serverUrl: String = server.url("/").toString(),
        username: String = "alice",
        appPassword: String = "app-pass",
        remoteDir: String = "Xiaoyu/backup",
    ) = NextcloudConfig(
        serverUrl = serverUrl,
        username = username,
        appPassword = appPassword,
        backupPassword = "backup-pass-1",
        remoteDir = remoteDir,
    )

    @Test
    fun `upload creates directories then puts encrypted bytes with basic auth`() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(201))
        server.enqueue(MockResponse().setResponseCode(405)) // 第二级目录已存在
        server.enqueue(MockResponse().setResponseCode(201))
        val content = "encrypted-backup-content".toByteArray()

        client.upload(config(), "xiaoyu-abc.xybak", content)

        val expectedAuth = "Basic " + Base64.getEncoder().encodeToString("alice:app-pass".toByteArray())
        val first = server.takeRequest()
        assertEquals("MKCOL", first.method)
        assertEquals("/remote.php/dav/files/alice/Xiaoyu/", first.path)
        assertEquals(expectedAuth, first.getHeader("Authorization"))

        val second = server.takeRequest()
        assertEquals("MKCOL", second.method)
        assertEquals("/remote.php/dav/files/alice/Xiaoyu/backup/", second.path)

        val third = server.takeRequest()
        assertEquals("PUT", third.method)
        assertEquals("/remote.php/dav/files/alice/Xiaoyu/backup/xiaoyu-abc.xybak", third.path)
        assertEquals(expectedAuth, third.getHeader("Authorization"))
        assertTrue(third.getHeader("Content-Type").orEmpty().startsWith("application/octet-stream"))
        assertArrayEquals(content, third.body.readByteArray())
    }

    @Test
    fun `download returns bytes and maps missing file to not found`() = runBlocking {
        val content = "cipher-text".toByteArray()
        server.enqueue(MockResponse().setResponseCode(200).setBody(Buffer().write(content)))

        val downloaded = client.download(config(remoteDir = "Xiaoyu"), "xiaoyu-abc.xybak")

        assertArrayEquals(content, downloaded)
        val request = server.takeRequest()
        assertEquals("GET", request.method)
        assertEquals("/remote.php/dav/files/alice/Xiaoyu/xiaoyu-abc.xybak", request.path)

        server.enqueue(MockResponse().setResponseCode(404))
        assertThrows(NextcloudNotFoundException::class.java) {
            runBlocking { client.download(config(remoteDir = "Xiaoyu"), "xiaoyu-abc.xybak") }
        }
        Unit
    }

    @Test
    fun `maps unauthorized responses to auth exception`() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(401))
        assertThrows(NextcloudAuthException::class.java) {
            runBlocking { client.upload(config(), "xiaoyu-abc.xybak", byteArrayOf(1)) }
        }

        server.enqueue(MockResponse().setResponseCode(403))
        assertThrows(NextcloudAuthException::class.java) {
            runBlocking { client.download(config(), "xiaoyu-abc.xybak") }
        }
        Unit
    }

    @Test
    fun `keeps server sub path and encodes username and folder segments`() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(201))
        server.enqueue(MockResponse().setResponseCode(201))

        client.upload(
            config(
                serverUrl = server.url("/nextcloud/").toString(),
                username = "alice smith",
                remoteDir = "My Backup",
            ),
            "xiaoyu-abc.xybak",
            byteArrayOf(7, 8),
        )

        val mkcol = server.takeRequest()
        assertEquals("/nextcloud/remote.php/dav/files/alice%20smith/My%20Backup/", mkcol.path)
        val put = server.takeRequest()
        assertEquals("/nextcloud/remote.php/dav/files/alice%20smith/My%20Backup/xiaoyu-abc.xybak", put.path)
    }

    @Test
    fun `rejects invalid file name and server errors with Chinese message`() = runBlocking {
        assertThrows(NextcloudException::class.java) {
            runBlocking { client.upload(config(), "../escape", byteArrayOf(1)) }
        }

        server.enqueue(MockResponse().setResponseCode(201))
        server.enqueue(MockResponse().setResponseCode(201))
        server.enqueue(MockResponse().setResponseCode(500))
        val error = assertThrows(NextcloudException::class.java) {
            runBlocking { client.upload(config(), "xiaoyu-abc.xybak", byteArrayOf(1)) }
        }
        assertTrue(error.message.orEmpty().contains("上传备份失败"))
    }
}
