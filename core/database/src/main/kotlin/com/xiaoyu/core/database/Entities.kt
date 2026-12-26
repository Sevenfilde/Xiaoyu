package com.xiaoyu.core.database

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "accounts")
data class AccountEntity(
    @PrimaryKey val email: String,
    val passwordHash: String,
    val salt: String,
    val iterations: Int,
    val createdAt: Long,
)

@Entity(
    tableName = "conversations",
    primaryKeys = ["accountId", "id"],
    indices = [Index(value = ["accountId", "lastMessageTime"])],
)
data class ConversationEntity(
    val accountId: String,
    val id: String,
    val type: String,
    val targetId: Long,
    val title: String,
    val lastMessage: String,
    val lastMessageTime: Long,
    val unreadCount: Int,
    val updatedAt: Long,
)

@Entity(
    tableName = "messages",
    indices = [
        Index(value = ["accountId", "conversationId", "timestamp"]),
        Index(value = ["accountId", "remoteId"], unique = true),
    ],
)
data class MessageEntity(
    @PrimaryKey(autoGenerate = true) val localId: Long = 0,
    val accountId: String,
    val conversationId: String,
    val remoteId: Long?,
    val senderId: Long,
    val senderName: String,
    val isSelf: Boolean,
    val text: String,
    val timestamp: Long,
    val status: String,
    val isGroup: Boolean,
    @ColumnInfo(defaultValue = "TEXT") val kind: String = "TEXT",
    val mediaRemoteUrl: String? = null,
    val mediaLocalPath: String? = null,
    val mediaFileName: String? = null,
    val mediaMimeType: String? = null,
    val mediaSizeBytes: Long? = null,
    val mediaFileId: String? = null,
    val mediaServerFile: String? = null,
    val mediaFileHash: String? = null,
)

@Entity(
    tableName = "contacts",
    primaryKeys = ["accountId", "type", "targetId"],
)
data class ContactEntity(
    val accountId: String,
    val type: String,
    val targetId: Long,
    val title: String,
    val subtitle: String,
    val updatedAt: Long,
)
