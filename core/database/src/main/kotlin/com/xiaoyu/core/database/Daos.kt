package com.xiaoyu.core.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface AccountDao {
    @Query("SELECT * FROM accounts WHERE email = :email LIMIT 1")
    suspend fun find(email: String): AccountEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(entity: AccountEntity)
}

@Dao
interface ConversationDao {
    @Query(
        "SELECT * FROM conversations WHERE accountId = :accountId " +
            "ORDER BY lastMessageTime DESC, updatedAt DESC",
    )
    fun observeAll(accountId: String): Flow<List<ConversationEntity>>

    @Query("SELECT * FROM conversations WHERE accountId = :accountId AND id = :id LIMIT 1")
    fun observe(accountId: String, id: String): Flow<ConversationEntity?>

    @Query("SELECT * FROM conversations WHERE accountId = :accountId AND id = :id LIMIT 1")
    suspend fun find(accountId: String, id: String): ConversationEntity?

    @Query(
        "SELECT * FROM conversations WHERE accountId = :accountId " +
            "ORDER BY lastMessageTime DESC, updatedAt DESC LIMIT :limit",
    )
    suspend fun recent(accountId: String, limit: Int): List<ConversationEntity>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIgnore(entity: ConversationEntity): Long

    @Update
    suspend fun update(entity: ConversationEntity)

    @Query("UPDATE conversations SET unreadCount = 0 WHERE accountId = :accountId AND id = :id")
    suspend fun markRead(accountId: String, id: String)

    @Query("UPDATE conversations SET title = :title, updatedAt = :now WHERE accountId = :accountId AND id = :id")
    suspend fun updateTitle(accountId: String, id: String, title: String, now: Long)

    @Query("SELECT * FROM conversations WHERE accountId = :accountId ORDER BY lastMessageTime ASC, updatedAt ASC")
    suspend fun all(accountId: String): List<ConversationEntity>

    @Query("DELETE FROM conversations WHERE accountId = :accountId")
    suspend fun deleteAll(accountId: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(conversations: List<ConversationEntity>)
}

@Dao
interface MessageDao {
    @Query(
        "SELECT * FROM messages WHERE accountId = :accountId AND conversationId = :conversationId " +
            "ORDER BY timestamp ASC, localId ASC",
    )
    fun observe(accountId: String, conversationId: String): Flow<List<MessageEntity>>

    @Query("SELECT * FROM messages WHERE accountId = :accountId AND remoteId = :remoteId LIMIT 1")
    suspend fun findByRemoteId(accountId: String, remoteId: Long): MessageEntity?

    @Query("SELECT * FROM messages WHERE localId = :localId LIMIT 1")
    suspend fun findById(localId: Long): MessageEntity?

    /** 本地已发出、但还没绑定服务端 remoteId 的文件消息；用于把服务端回显对齐到占位行。 */
    @Query(
        "SELECT * FROM messages WHERE accountId = :accountId AND mediaFileId = :fileId " +
            "AND isSelf = 1 AND remoteId IS NULL AND ABS(timestamp - :timestamp) <= 300 " +
            "ORDER BY localId DESC LIMIT 1",
    )
    suspend fun findUnboundOutgoingFile(accountId: String, fileId: String, timestamp: Long): MessageEntity?

    /** 同一账号最近 5 分钟内、同一 fileId 的己方文件消息；用于上传回执与回显竞态去重。 */
    @Query(
        "SELECT * FROM messages WHERE accountId = :accountId AND mediaFileId = :fileId " +
            "AND isSelf = 1 AND localId != :excludeLocalId AND ABS(timestamp - :timestamp) <= 300 " +
            "ORDER BY localId DESC LIMIT 1",
    )
    suspend fun findRecentSelfFile(
        accountId: String,
        fileId: String,
        timestamp: Long,
        excludeLocalId: Long,
    ): MessageEntity?

    @Query(
        "SELECT * FROM messages WHERE accountId = :accountId AND conversationId = :conversationId " +
            "AND remoteId IS NOT NULL ORDER BY timestamp ASC, localId ASC LIMIT 1",
    )
    suspend fun oldestRemote(accountId: String, conversationId: String): MessageEntity?

    @Query(
        "SELECT * FROM messages WHERE accountId = :accountId AND conversationId = :conversationId " +
            "ORDER BY timestamp DESC, localId DESC LIMIT 1",
    )
    suspend fun latest(accountId: String, conversationId: String): MessageEntity?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIgnore(entity: MessageEntity): Long

    @Query("UPDATE messages SET remoteId = :remoteId, status = :status WHERE localId = :localId")
    suspend fun markSent(localId: Long, remoteId: Long, status: String)

    @Query(
        "UPDATE messages SET status = :status, mediaFileId = COALESCE(:fileId, mediaFileId), " +
            "remoteId = COALESCE(:remoteId, remoteId) WHERE localId = :localId",
    )
    suspend fun markFileSent(localId: Long, fileId: String?, remoteId: Long?, status: String)

    @Query("UPDATE messages SET remoteId = :remoteId, status = 'SENT' WHERE localId = :localId AND remoteId IS NULL")
    suspend fun attachRemoteId(localId: Long, remoteId: Long)

    @Query("UPDATE messages SET mediaLocalPath = :localPath WHERE localId = :localId")
    suspend fun updateMediaLocalPath(localId: Long, localPath: String)

    @Query("UPDATE messages SET mediaRemoteUrl = :url WHERE localId = :localId AND mediaRemoteUrl IS NULL")
    suspend fun attachMediaRemoteUrl(localId: Long, url: String)

    @Query("UPDATE messages SET status = :status WHERE localId = :localId")
    suspend fun updateStatus(localId: Long, status: String)

    @Query("DELETE FROM messages WHERE localId = :localId")
    suspend fun deleteById(localId: Long)

    @Query("SELECT * FROM messages WHERE accountId = :accountId ORDER BY conversationId ASC, timestamp ASC, localId ASC")
    suspend fun all(accountId: String): List<MessageEntity>

    @Query("DELETE FROM messages WHERE accountId = :accountId")
    suspend fun deleteAll(accountId: String)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAll(messages: List<MessageEntity>): List<Long>
}

@Dao
interface ContactDao {
    @Query(
        "SELECT * FROM contacts WHERE accountId = :accountId " +
            "ORDER BY CASE WHEN type = 'GROUP' THEN 0 ELSE 1 END, title COLLATE NOCASE ASC",
    )
    fun observeAll(accountId: String): Flow<List<ContactEntity>>

    @Query("SELECT * FROM contacts WHERE accountId = :accountId AND type = :type AND targetId = :targetId LIMIT 1")
    suspend fun find(accountId: String, type: String, targetId: Long): ContactEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(contacts: List<ContactEntity>)

    @Query("SELECT * FROM contacts WHERE accountId = :accountId ORDER BY type ASC, targetId ASC")
    suspend fun all(accountId: String): List<ContactEntity>

    @Query("DELETE FROM contacts WHERE accountId = :accountId")
    suspend fun deleteAll(accountId: String)
}
