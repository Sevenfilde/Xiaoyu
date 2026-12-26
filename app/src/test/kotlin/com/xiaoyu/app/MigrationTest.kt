package com.xiaoyu.app

import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import com.xiaoyu.core.database.MessageEntity
import com.xiaoyu.core.database.XiaoyuDatabase
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class MigrationTest {

    @Test
    fun `migrates version 1 database to version 2 and keeps existing messages`() = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        val dbName = "migration-1-2-test.db"
        context.deleteDatabase(dbName)
        val dbFile = context.getDatabasePath(dbName).apply { parentFile?.mkdirs() }

        // 1.1.0 的 v1 表结构（不含 1.2.0 新增的媒体列）。
        val legacy = SQLiteDatabase.openOrCreateDatabase(dbFile, null)
        try {
            legacy.execSQL(
                "CREATE TABLE IF NOT EXISTS `accounts` (`email` TEXT NOT NULL, `passwordHash` TEXT NOT NULL, " +
                    "`salt` TEXT NOT NULL, `iterations` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL, PRIMARY KEY(`email`))",
            )
            legacy.execSQL(
                "CREATE TABLE IF NOT EXISTS `conversations` (`accountId` TEXT NOT NULL, `id` TEXT NOT NULL, " +
                    "`type` TEXT NOT NULL, `targetId` INTEGER NOT NULL, `title` TEXT NOT NULL, `lastMessage` TEXT NOT NULL, " +
                    "`lastMessageTime` INTEGER NOT NULL, `unreadCount` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, " +
                    "PRIMARY KEY(`accountId`, `id`))",
            )
            legacy.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_conversations_accountId_lastMessageTime` " +
                    "ON `conversations` (`accountId`, `lastMessageTime`)",
            )
            legacy.execSQL(
                "CREATE TABLE IF NOT EXISTS `messages` (`localId` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                    "`accountId` TEXT NOT NULL, `conversationId` TEXT NOT NULL, `remoteId` INTEGER, " +
                    "`senderId` INTEGER NOT NULL, `senderName` TEXT NOT NULL, `isSelf` INTEGER NOT NULL, " +
                    "`text` TEXT NOT NULL, `timestamp` INTEGER NOT NULL, `status` TEXT NOT NULL, `isGroup` INTEGER NOT NULL)",
            )
            legacy.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_messages_accountId_conversationId_timestamp` " +
                    "ON `messages` (`accountId`, `conversationId`, `timestamp`)",
            )
            legacy.execSQL(
                "CREATE UNIQUE INDEX IF NOT EXISTS `index_messages_accountId_remoteId` " +
                    "ON `messages` (`accountId`, `remoteId`)",
            )
            legacy.execSQL(
                "CREATE TABLE IF NOT EXISTS `contacts` (`accountId` TEXT NOT NULL, `type` TEXT NOT NULL, " +
                    "`targetId` INTEGER NOT NULL, `title` TEXT NOT NULL, `subtitle` TEXT NOT NULL, " +
                    "`updatedAt` INTEGER NOT NULL, PRIMARY KEY(`accountId`, `type`, `targetId`))",
            )
            legacy.execSQL(
                "INSERT INTO `messages` (`accountId`, `conversationId`, `remoteId`, `senderId`, `senderName`, " +
                    "`isSelf`, `text`, `timestamp`, `status`, `isGroup`) VALUES " +
                    "('demo@xiaoyu.app', 'private:20002', 7001, 20002, '小渔', 0, '旧版本消息', 1700000000, 'RECEIVED', 0)",
            )
            legacy.version = 1
        } finally {
            legacy.close()
        }

        // 2. 用真实 Room v2 + MIGRATION_1_2 打开同一个数据库文件，触发 schema 校验。
        val migrated = Room.databaseBuilder(context, XiaoyuDatabase::class.java, dbName)
            .addMigrations(XiaoyuDatabase.MIGRATION_1_2)
            .allowMainThreadQueries()
            .build()
        try {
            val oldMessages = migrated.messageDao().observe("demo@xiaoyu.app", "private:20002").first()
            assertEquals(1, oldMessages.size)
            val old = oldMessages.single()
            assertEquals("旧版本消息", old.text)
            assertEquals("TEXT", old.kind)
            assertNull(old.mediaRemoteUrl)
            assertNull(old.mediaLocalPath)
            assertNull(old.mediaFileId)

            // 3. 迁移后的表可以写入新的图片/文件元数据。
            val newId = migrated.messageDao().insertIgnore(
                MessageEntity(
                    accountId = "demo@xiaoyu.app",
                    conversationId = "private:20002",
                    remoteId = 7010,
                    senderId = 20002,
                    senderName = "小渔",
                    isSelf = false,
                    text = "[图片]",
                    timestamp = 1700000010,
                    status = "RECEIVED",
                    isGroup = false,
                    kind = "IMAGE",
                    mediaRemoteUrl = "https://example.test/pic.png",
                    mediaFileName = "pic.png",
                    mediaMimeType = "image/png",
                    mediaSizeBytes = 128,
                ),
            )
            assertTrue(newId > 0)
            val stored = migrated.messageDao().findById(newId)!!
            assertEquals("IMAGE", stored.kind)
            assertEquals("https://example.test/pic.png", stored.mediaRemoteUrl)
            assertEquals("pic.png", stored.mediaFileName)
            assertEquals(128L, stored.mediaSizeBytes)
        } finally {
            migrated.close()
            context.deleteDatabase(dbName)
        }
    }
}
