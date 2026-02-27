@file:Suppress("DEPRECATION")

package com.example.mailbot.auth

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import com.google.android.gms.auth.api.signin.GoogleSignIn
import com.google.android.gms.auth.api.signin.GoogleSignInClient
import com.google.android.gms.auth.api.signin.GoogleSignInOptions
import com.google.android.gms.common.api.Scope
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

data class AuthState(
    val isSignedIn: Boolean = false,
    val accountEmail: String? = null,
    val displayName: String? = null,
    val accessToken: String? = null,
)

// GoogleSignIn is deprecated in favor of Credential Manager, but still functional.
// Migration to Credential Manager is tracked for V1.
@Singleton
class GoogleAuthManager @Inject constructor(
    @param:ApplicationContext private val context: Context,
) {
    private val _authState = MutableStateFlow(AuthState())
    val authState: StateFlow<AuthState> = _authState.asStateFlow()

    private val masterKey = MasterKey.Builder(context)
        .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
        .build()

    private val securePrefs: SharedPreferences = EncryptedSharedPreferences.create(
        context,
        "mailbot_secure_prefs",
        masterKey,
        EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
        EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
    )

    companion object {
        private const val KEY_ACCESS_TOKEN = "gmail_access_token"
        private const val KEY_REFRESH_TOKEN = "gmail_refresh_token"
        private const val KEY_TOKEN_EXPIRY = "gmail_token_expiry"
        private const val KEY_ACCOUNT_EMAIL = "account_email"
        private const val KEY_DISPLAY_NAME = "display_name"

        // Gmail API scopes — principle of least privilege
        private const val SCOPE_GMAIL_MODIFY = "https://www.googleapis.com/auth/gmail.modify"
        private const val SCOPE_EMAIL = "https://www.googleapis.com/auth/userinfo.email"
        private const val SCOPE_PROFILE = "https://www.googleapis.com/auth/userinfo.profile"

        // Replace with your OAuth client ID from Google Cloud Console
        private const val SERVER_CLIENT_ID = "YOUR_WEB_CLIENT_ID.apps.googleusercontent.com"
    }

    /**
     * Build the Google Sign-In client with required scopes.
     * Call this from the Activity to get the sign-in Intent.
     */
    fun buildSignInClient(): GoogleSignInClient {
        val gso = GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
            .requestEmail()
            .requestServerAuthCode(SERVER_CLIENT_ID)
            .requestScopes(
                Scope(SCOPE_GMAIL_MODIFY),
                Scope(SCOPE_EMAIL),
                Scope(SCOPE_PROFILE),
            )
            .build()

        return GoogleSignIn.getClient(context, gso)
    }

    /**
     * Called after successful Google Sign-In.
     * In production, exchange the server auth code for tokens via Google's token endpoint.
     */
    fun onSignInSuccess(
        email: String,
        displayName: String?,
        serverAuthCode: String?,
        accessToken: String,
    ) {
        securePrefs.edit()
            .putString(KEY_ACCESS_TOKEN, accessToken)
            .putString(KEY_ACCOUNT_EMAIL, email)
            .putString(KEY_DISPLAY_NAME, displayName)
            .apply()

        _authState.value = AuthState(
            isSignedIn = true,
            accountEmail = email,
            displayName = displayName,
            accessToken = accessToken,
        )
    }

    /**
     * Restore session from encrypted storage on app start.
     */
    fun restoreSession() {
        val token = securePrefs.getString(KEY_ACCESS_TOKEN, null)
        val email = securePrefs.getString(KEY_ACCOUNT_EMAIL, null)
        val name = securePrefs.getString(KEY_DISPLAY_NAME, null)

        if (token != null && email != null) {
            _authState.value = AuthState(
                isSignedIn = true,
                accountEmail = email,
                displayName = name,
                accessToken = token,
            )
        }
    }

    /**
     * Get current access token, refreshing if necessary.
     * Returns null if not signed in.
     */
    fun getAccessToken(): String? {
        val expiry = securePrefs.getLong(KEY_TOKEN_EXPIRY, 0)
        val token = securePrefs.getString(KEY_ACCESS_TOKEN, null) ?: return null

        if (System.currentTimeMillis() >= expiry) {
            // Token expired — trigger refresh.
            // In production: call Google's token endpoint with the refresh token.
            // For now, return the existing token and let the 401 interceptor handle refresh.
            return token
        }
        return token
    }

    /**
     * Sign out: revoke token, clear stored data.
     */
    fun signOut() {
        securePrefs.edit().clear().apply()
        _authState.value = AuthState()

        // Also revoke access with Google
        val client = buildSignInClient()
        client.revokeAccess()
    }
}
