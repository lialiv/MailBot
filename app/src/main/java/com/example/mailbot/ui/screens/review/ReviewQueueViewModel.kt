package com.example.mailbot.ui.screens.review

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.mailbot.data.local.entity.EmailMetadataEntity
import com.example.mailbot.data.repository.AuthRepository
import com.example.mailbot.data.repository.EmailRepository
import com.example.mailbot.domain.model.CleanupAction
import com.example.mailbot.domain.model.EmailCategory
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class ReviewUiState(
    val selectedIds: Set<String> = emptySet(),
    val isExecuting: Boolean = false,
    val isDone: Boolean = false,
    val resultMessage: String? = null,
    val lastActionId: Long? = null, // For undo
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class ReviewQueueViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val emailRepository: EmailRepository,
    private val authRepository: AuthRepository,
) : ViewModel() {

    val category: String = savedStateHandle["category"] ?: "PROMOTION"

    private val _uiState = MutableStateFlow(ReviewUiState())
    val uiState: StateFlow<ReviewUiState> = _uiState.asStateFlow()

    /** Whether this is a special category that doesn't map to EmailCategory */
    val isSpecialCategory: Boolean = category in setOf("LARGE", "UNANSWERED", "TOP_CONTACTS")

    /** Emails matching this category, respecting the different query paths. */
    val emails: StateFlow<List<EmailMetadataEntity>> =
        authRepository.authState
            .flatMapLatest { auth ->
                if (auth.accountEmail != null) {
                    when (category) {
                        "LARGE" -> {
                            // Large emails: > 5MB, regardless of age
                            emailRepository.getLargeEmails(5L * 1024 * 1024)
                        }
                        "UNANSWERED", "TOP_CONTACTS" -> {
                            // V1 features — return empty for now
                            flowOf(emptyList())
                        }
                        else -> {
                            // Standard category: emails older than 30 days
                            val thirtyDaysAgo = System.currentTimeMillis() - (30L * 24 * 60 * 60 * 1000)
                            emailRepository.getEmailsForCleanup(
                                category = EmailCategory.fromString(category),
                                beforeMillis = thirtyDaysAgo,
                            )
                        }
                    }
                } else {
                    flowOf(emptyList())
                }
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    /** Toggle selection of a specific email */
    fun toggleSelection(emailId: String) {
        _uiState.update { state ->
            val newSelection = if (emailId in state.selectedIds) {
                state.selectedIds - emailId
            } else {
                state.selectedIds + emailId
            }
            state.copy(selectedIds = newSelection)
        }
    }

    /** Select all currently visible emails */
    fun selectAll() {
        _uiState.update { state ->
            state.copy(selectedIds = emails.value.map { it.id }.toSet())
        }
    }

    /** Deselect all */
    fun deselectAll() {
        _uiState.update { it.copy(selectedIds = emptySet()) }
    }

    /** Execute the cleanup action (move selected to trash) */
    fun executeTrash() {
        val selected = _uiState.value.selectedIds.toList()
        if (selected.isEmpty()) return

        val accountId = authRepository.authState.value.accountEmail ?: return

        viewModelScope.launch {
            _uiState.update { it.copy(isExecuting = true) }

            try {
                val actionId = emailRepository.executeAction(
                    action = CleanupAction.Trash(selected),
                    accountId = accountId,
                )
                _uiState.update {
                    it.copy(
                        isExecuting = false,
                        isDone = true,
                        resultMessage = "${selected.size} emails moved to trash",
                        lastActionId = actionId,
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isExecuting = false,
                        resultMessage = "Error: ${e.message}",
                    )
                }
            }
        }
    }

    /** Undo the last action */
    fun undo() {
        val actionId = _uiState.value.lastActionId ?: return

        viewModelScope.launch {
            val success = emailRepository.undoAction(actionId)
            if (success) {
                _uiState.update {
                    it.copy(
                        isDone = false,
                        resultMessage = "Action undone — emails restored",
                        lastActionId = null,
                        selectedIds = emptySet(),
                    )
                }
            }
        }
    }

    fun getCategoryDisplayName(): String = when (category) {
        "LARGE" -> "Large Emails"
        "UNANSWERED" -> "Unanswered"
        "TOP_CONTACTS" -> "Top Contacts"
        else -> EmailCategory.fromString(category).displayName
    }

    fun getSubtitleText(): String = when (category) {
        "LARGE" -> "Emails larger than 5 MB"
        "UNANSWERED" -> "Coming in a future update"
        "TOP_CONTACTS" -> "Coming in a future update"
        else -> "Emails older than 30 days"
    }

    fun getSelectedCount(): Int = _uiState.value.selectedIds.size

    fun getEstimatedSize(): Long =
        emails.value
            .filter { it.id in _uiState.value.selectedIds }
            .sumOf { it.sizeBytes }
}
