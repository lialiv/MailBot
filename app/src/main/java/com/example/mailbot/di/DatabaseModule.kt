package com.example.mailbot.di

import android.content.Context
import androidx.room.Room
import com.example.mailbot.data.local.MailBotDatabase
import com.example.mailbot.data.local.dao.ActionLogDao
import com.example.mailbot.data.local.dao.EmailDao
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): MailBotDatabase =
        Room.databaseBuilder(
            context,
            MailBotDatabase::class.java,
            "mailbot.db",
        )
        .fallbackToDestructiveMigration(dropAllTables = true) // OK for development; use proper migrations in prod
        .build()

    @Provides
    fun provideEmailDao(db: MailBotDatabase): EmailDao = db.emailDao()

    @Provides
    fun provideActionLogDao(db: MailBotDatabase): ActionLogDao = db.actionLogDao()
}
