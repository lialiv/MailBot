@file:Suppress("DEPRECATION")

package com.example.mailbot

import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.rememberNavController
import com.example.mailbot.auth.GoogleAuthManager
import com.example.mailbot.ui.navigation.MailBotNavGraph
import com.example.mailbot.ui.theme.MailBotTheme
import com.example.mailbot.worker.EmailSyncWorker
import com.google.android.gms.auth.api.signin.GoogleSignIn
import com.google.android.gms.common.api.ApiException
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@Suppress("DEPRECATION")
@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject
    lateinit var authManager: GoogleAuthManager

    private val signInLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val task = GoogleSignIn.getSignedInAccountFromIntent(result.data)
        try {
            val account = task.getResult(ApiException::class.java)
            authManager.onSignInSuccess(
                email = account.email ?: "",
                displayName = account.displayName,
                serverAuthCode = account.serverAuthCode,
                // In production: exchange serverAuthCode for access token via Google token endpoint.
                // For the skeleton, we use the ID token as a placeholder.
                accessToken = account.idToken ?: "",
            )
            // Start periodic sync after sign-in
            EmailSyncWorker.schedule(this)
        } catch (e: ApiException) {
            Log.e("MainActivity", "Google sign-in failed: ${e.statusCode}", e)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        // Restore session from encrypted storage
        authManager.restoreSession()

        setContent {
            MailBotTheme {
                val navController = rememberNavController()
                val authState by authManager.authState.collectAsStateWithLifecycle()

                MailBotNavGraph(
                    navController = navController,
                    isSignedIn = authState.isSignedIn,
                    onSignInClick = {
                        val client = authManager.buildSignInClient()
                        signInLauncher.launch(client.signInIntent)
                    },
                )
            }
        }
    }
}
