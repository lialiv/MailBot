package com.example.mailbot.data.local

import androidx.room.Database
import androidx.room.RoomDatabase
import com.example.mailbot.data.local.dao.ActionLogDao
import com.example.mailbot.data.local.dao.EmailDao
import com.example.mailbot.data.local.entity.AccountEntity
import com.example.mailbot.data.local.entity.ActionLogEntity
import com.example.mailbot.data.local.entity.EmailMetadataEntity

@Database(
    entities = [
        EmailMetadataEntity::class,
        AccountEntity::class,
        ActionLogEntity::class,
    ],
    version = 1,
    exportSchema = true,
)
abstract class MailBotDatabase : RoomDatabase() {
    abstract fun emailDao(): EmailDao
    abstract fun actionLogDao(): ActionLogDao
}
