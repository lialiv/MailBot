package com.example.mailbot.ui.screens.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.mailbot.data.local.dao.CategoryCount
import com.example.mailbot.data.repository.AuthRepository
import com.example.mailbot.data.repository.EmailRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class HomeViewModel @Inject constructor(
    private val emailRepository: EmailRepository,
    private val authRepository: AuthRepository,
) : ViewModel() {

    /** Currently signed-in account email, reactive. */
    val accountEmail: StateFlow<String> =
        authRepository.authState
            .map { it.accountEmail ?: "" }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), "")

    /** Category counts observed from Room — updates automatically on sync */
    val categoryCounts: StateFlow<List<CategoryCount>> =
        authRepository.authState
            .flatMapLatest { auth ->
                if (auth.accountEmail != null) {
                    emailRepository.observeCategoryCounts(auth.accountEmail)
                } else {
                    flowOf(emptyList())
                }
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    /** Total email count */
    val totalEmails: StateFlow<Int> =
        authRepository.authState
            .flatMapLatest { auth ->
                if (auth.accountEmail != null) {
                    emailRepository.observeTotalCount(auth.accountEmail)
                } else {
                    flowOf(0)
                }
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)
}
