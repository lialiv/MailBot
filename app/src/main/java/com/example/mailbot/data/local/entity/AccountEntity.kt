package com.example.mailbot.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "accounts")
data class AccountEntity(
    @PrimaryKey val id: String,
    val email: String,
    val provider: String,       // "gmail" or "outlook"
    val displayName: String,
    val addedAt: Long,
    val lastSyncAt: Long,
)
