package com.example.mailbot.data.local.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "email_metadata",
    indices = [
        Index("accountId"),
        Index("category"),
        Index("receivedAt"),
        Index("senderEmail"),
        Index("sizeBytes"),
    ]
)
data class EmailMetadataEntity(
    @PrimaryKey val id: String,
    val accountId: String,
    val threadId: String,
    val senderEmail: String,
    val senderName: String,
    val toRecipients: String,
    val subject: String,
    val snippet: String,
    val receivedAt: Long,
    val sizeBytes: Long,
    val hasAttachments: Boolean,
    val labelIds: String,       // JSON array: ["INBOX","UNREAD"]
    val isRead: Boolean,
    val isStarred: Boolean,
    val category: String,       // EmailCategory.name
    val categoryConfidence: Float,
    val classifiedBy: String,   // "rules" or "llm"
    val listUnsubscribe: String?,
    val isProtected: Boolean = false,
    val lastSyncedAt: Long,
)
