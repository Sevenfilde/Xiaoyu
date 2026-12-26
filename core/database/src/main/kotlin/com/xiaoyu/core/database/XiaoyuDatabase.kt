package com.xiaoyu.core.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        AccountEntity::class,
        ConversationEntity::class,
        MessageEntity::class,
        ContactEntity::class,
    ],
    version = 2,
    exportSchema = false,
)
abstract class XiaoyuDatabase : RoomDatabase() {
    abstract fun accountDao(): AccountDao
    abstract fun conversationDao(): ConversationDao
    abstract fun messageDao(): MessageDao
    abstract fun contactDao(): ContactDao

    companion object {
        const val NAME = "xiaoyu.db"

        /** v2：聊天消息支持图片/文件等媒体元数据，旧文本消息保持原样。 */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE messages ADD COLUMN kind TEXT NOT NULL DEFAULT 'TEXT'")
                db.execSQL("ALTER TABLE messages ADD COLUMN mediaRemoteUrl TEXT")
                db.execSQL("ALTER TABLE messages ADD COLUMN mediaLocalPath TEXT")
                db.execSQL("ALTER TABLE messages ADD COLUMN mediaFileName TEXT")
                db.execSQL("ALTER TABLE messages ADD COLUMN mediaMimeType TEXT")
                db.execSQL("ALTER TABLE messages ADD COLUMN mediaSizeBytes INTEGER")
                db.execSQL("ALTER TABLE messages ADD COLUMN mediaFileId TEXT")
                db.execSQL("ALTER TABLE messages ADD COLUMN mediaServerFile TEXT")
                db.execSQL("ALTER TABLE messages ADD COLUMN mediaFileHash TEXT")
            }
        }

        fun create(context: Context): XiaoyuDatabase =
            Room.databaseBuilder(context.applicationContext, XiaoyuDatabase::class.java, NAME)
                .addMigrations(MIGRATION_1_2)
                .build()
    }
}
