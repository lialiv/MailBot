package com.example.mailbot.ui.screens.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.example.mailbot.data.repository.AuthRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val authRepository: AuthRepository,
) : ViewModel() {

    val accountEmail: StateFlow<String> =
        authRepository.authState
            .map { it.accountEmail ?: "" }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), "")

    fun signOut(onComplete: () -> Unit) {
        viewModelScope.launch {
            authRepository.signOut()
            onComplete()
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    onSignOut: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val accountEmail by viewModel.accountEmail.collectAsStateWithLifecycle()
    var showDisconnectDialog by remember { mutableStateOf(false) }

    // Settings state — in production, read/write from DataStore
    var autoSync by remember { mutableStateOf(true) }
    var wifiOnly by remember { mutableStateOf(true) }
    var protectStarred by remember { mutableStateOf(true) }
    var protectImportant by remember { mutableStateOf(true) }
    var allowPermanentDelete by remember { mutableStateOf(false) }
    var aiDraftSuggestions by remember { mutableStateOf(false) }
    var aiClassification by remember { mutableStateOf(false) }

    if (showDisconnectDialog) {
        DisconnectConfirmDialog(
            onConfirm = {
                showDisconnectDialog = false
                viewModel.signOut(onComplete = onSignOut)
            },
            onDismiss = { showDisconnectDialog = false },
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Settings") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back")
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState()),
        ) {
            // Account section
            SectionHeader("Account")
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(accountEmail, style = MaterialTheme.typography.bodyLarge)
                    Text("Gmail", style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                OutlinedButton(onClick = { showDisconnectDialog = true }) {
                    Text("Disconnect")
                }
            }

            HorizontalDivider()

            // Sync section
            SectionHeader("Sync")
            SettingsToggle("Auto-sync", "Sync email metadata in background", autoSync) { autoSync = it }
            SettingsToggle("Wi-Fi only", "Only sync on Wi-Fi connections", wifiOnly) { wifiOnly = it }

            HorizontalDivider()

            // Safety section
            SectionHeader("Safety")
            SettingsToggle("Protect starred", "Never include starred emails in cleanup", protectStarred) { protectStarred = it }
            SettingsToggle("Protect important", "Never include important emails in cleanup", protectImportant) { protectImportant = it }
            SettingsToggle("Allow permanent delete", "Enable permanent deletion (use with caution)", allowPermanentDelete) { allowPermanentDelete = it }

            HorizontalDivider()

            // AI features section
            SectionHeader("AI Features")
            SettingsToggle("Draft suggestions", "Get AI-powered reply suggestions (opt-in)", aiDraftSuggestions) { aiDraftSuggestions = it }
            SettingsToggle("AI classification", "Use AI for emails that rules can't classify", aiClassification) { aiClassification = it }

            Spacer(modifier = Modifier.height(8.dp))
            TextButton(
                onClick = { /* V1: Navigate to "What was sent to AI" screen */ },
                modifier = Modifier.padding(horizontal = 16.dp),
                enabled = aiDraftSuggestions || aiClassification,
            ) {
                Text("View what was sent to AI")
            }

            HorizontalDivider()

            // About section
            SectionHeader("About")
            Text(
                text = "Version 1.0.0",
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            TextButton(
                onClick = { /* V1: Open privacy policy URL */ },
                modifier = Modifier.padding(horizontal = 16.dp),
            ) {
                Text("Privacy Policy")
            }

            Spacer(modifier = Modifier.height(32.dp))
        }
    }
}

@Composable
private fun SectionHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
    )
}

@Composable
private fun SettingsToggle(
    title: String,
    description: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(
                description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun DisconnectConfirmDialog(
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Disconnect your Gmail account?") },
        text = {
            Column {
                Text("This will:")
                Text(
                    "Remove all local email data from this app.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text("This will NOT:")
                Text(
                    "Delete any emails from your Gmail account. Your Gmail is completely untouched.",
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text("Disconnect", color = MaterialTheme.colorScheme.error)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        },
    )
}
