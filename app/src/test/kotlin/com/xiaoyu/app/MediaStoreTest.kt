package com.xiaoyu.app

import android.net.Uri
import com.xiaoyu.core.data.AndroidChatMediaStore
import com.xiaoyu.core.domain.MediaStoreException
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okio.Buffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class MediaStoreTest {

    @Test
    fun `importLocal copies selected file into private media directory`() = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        val store = AndroidChatMediaStore(context)
        val source = File.createTempFile("xiaoyu-upload-", ".txt").apply {
            writeText("hello media")
        }
        try {
            val imported = store.importLocal("demo@xiaoyu.app", Uri.fromFile(source).toString())
            val copied = File(imported.localPath)
            assertTrue(copied.isFile)
            assertTrue(copied.absolutePath.contains(File.separator + "media" + File.separator))
            assertEquals("hello media", copied.readText())
            assertEquals("text/plain", imported.mimeType)
            assertEquals(11L, imported.sizeBytes)
            assertTrue(imported.fileName.startsWith("xiaoyu-upload-"))
        } finally {
            source.delete()
        }
    }

    @Test
    fun `download streams remote file into private media directory`() = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        val store = AndroidChatMediaStore(context)
        val server = MockWebServer()
        val payload = "downloaded file content"
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setHeader("Content-Type", "application/pdf")
                .setBody(Buffer().write(payload.toByteArray())),
        )
        server.start()
        try {
            val imported = store.download(
                accountId = "demo@xiaoyu.app",
                remoteUrl = server.url("/files/report.pdf").toString(),
                fileName = "报告.pdf",
                mimeType = null,
            )
            val downloaded = File(imported.localPath)
            assertTrue(downloaded.isFile)
            assertEquals(payload, downloaded.readText())
            assertEquals("application/pdf", imported.mimeType)
            assertEquals(payload.length.toLong(), imported.sizeBytes)
            assertEquals("报告.pdf", imported.fileName)
            assertNotNull(server.takeRequest())
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun `download rejects files over configured size limit`() = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        val store = AndroidChatMediaStore(context, maxBytes = 4)
        val server = MockWebServer()
        server.enqueue(MockResponse().setResponseCode(200).setBody("too-large"))
        server.start()
        try {
            store.download(
                accountId = "demo@xiaoyu.app",
                remoteUrl = server.url("/big.bin").toString(),
                fileName = "big.bin",
                mimeType = "application/octet-stream",
            )
            fail("expected MediaStoreException")
        } catch (error: MediaStoreException) {
            assertTrue(error.message.orEmpty().contains("超过"))
        } finally {
            server.shutdown()
        }
    }
}
