package com.example.mailbot.data.repository

import android.content.Context
import com.example.mailbot.auth.AuthState
import com.example.mailbot.auth.GoogleAuthManager
import com.example.mailbot.data.local.MailBotDatabase
import com.example.mailbot.worker.EmailSyncWorker
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.StateFlow
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AuthRepository @Inject constructor(
    private val googleAuthManager: GoogleAuthManager,
    private val database: MailBotDatabase,
    @param:ApplicationContext private val context: Context,
) {
    val authState: StateFlow<AuthState> = googleAuthManager.authState

    fun restoreSession() {
        googleAuthManager.restoreSession()
    }

    fun getAccessToken(): String? = googleAuthManager.getAccessToken()

    suspend fun onSignInComplete(
        email: String,
        displayName: String?,
        serverAuthCode: String?,
        accessToken: String,
    ) {
        googleAuthManager.onSignInSuccess(email, displayName, serverAuthCode, accessToken)
    }

    suspend fun signOut() {
        val email = authState.value.accountEmail
        if (email != null) {
            // Clear all email data for this account
            database.emailDao().deleteAllForAccount(email)
            database.actionLogDao().deleteAllForAccount(email)
        }
        // Cancel background sync before revoking tokens
        EmailSyncWorker.cancel(context)
        googleAuthManager.signOut()
    }
}
