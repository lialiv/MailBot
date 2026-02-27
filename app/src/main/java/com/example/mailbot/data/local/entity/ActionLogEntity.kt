package com.example.mailbot.data.local.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "action_log",
    indices = [
        Index("accountId"),
        Index("performedAt"),
    ]
)
data class ActionLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val accountId: String,
    val actionType: String,     // "TRASH","ARCHIVE","LABEL_ADD","LABEL_REMOVE","MARK_READ"
    val messageIds: String,     // JSON array of message IDs
    val messageCount: Int,
    val description: String,    // "Trashed 142 promotions"
    val performedAt: Long,
    val isReverted: Boolean = false,
    val revertedAt: Long? = null,
)
