package com.example.ui.companions

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.GuestLimits
import com.example.data.local.GuestQuotaManager
import com.example.data.local.GuestUsageSnapshot
import com.example.data.model.Persona
import com.example.data.model.PersonaCategory
import com.example.data.repository.CompanionRepository
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface CompanionsUiState {
    data object Loading : CompanionsUiState
    data class Success(val personas: List<Persona>) : CompanionsUiState
    data class Error(val message: String) : CompanionsUiState
}

class CompanionsViewModel(
    private val repository: CompanionRepository,
    private val quotaManager: GuestQuotaManager,
    val isGuestMode: Boolean
) : ViewModel() {

    companion object {
        private const val TAG = "CompanionsVM"
        private const val STOP_TIMEOUT_MS = 5000L
    }

    private val _selectedCategory = MutableStateFlow<PersonaCategory?>(null)
    val selectedCategory: StateFlow<PersonaCategory?> = _selectedCategory.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _actionMessage = MutableStateFlow<String?>(null)
    val actionMessage: StateFlow<String?> = _actionMessage.asStateFlow()

    private val _upgradePromptMessage = MutableStateFlow<String?>(null)
    val upgradePromptMessage: StateFlow<String?> = _upgradePromptMessage.asStateFlow()

    val usageSnapshot: StateFlow<GuestUsageSnapshot> = quotaManager.usageFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = GuestUsageSnapshot()
        )

    private val allPersonasState: StateFlow<CompanionsUiState> =
        repository.observePersonas()
            .map<List<Persona>, CompanionsUiState> { CompanionsUiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, "Error observing personas", rootError)
                emit(CompanionsUiState.Error(rootError.message ?: "Failed to load companions"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
                initialValue = CompanionsUiState.Loading
            )

    val filteredState: StateFlow<CompanionsUiState> = combine(
        allPersonasState,
        _selectedCategory,
        _searchQuery
    ) { state, category, query ->
        when (state) {
            is CompanionsUiState.Success -> {
                val q = query.trim().lowercase()
                val filtered = state.personas.filter { persona ->
                    val catMatch = category == null || persona.categoryEnum() == category
                    val queryMatch = q.isEmpty() ||
                        persona.name.lowercase().contains(q) ||
                        persona.tagline.lowercase().contains(q) ||
                        persona.personality.lowercase().contains(q)
                    catMatch && queryMatch
                }
                CompanionsUiState.Success(filtered)
            }
            else -> state
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
        initialValue = CompanionsUiState.Loading
    )

    init {
        viewModelScope.launch {
            val result = repository.seedStarterPersonasIfEmpty()
            result.onFailure { err ->
                Log.w(TAG, "Starter persona seeding skipped/failed: ${err.message}")
            }
        }
    }

    fun selectCategory(category: PersonaCategory?) {
        _selectedCategory.value = category
    }

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun tryConsumeCallQuota(onAllowed: () -> Unit) {
        if (!isGuestMode) {
            onAllowed()
            return
        }
        viewModelScope.launch {
            if (quotaManager.tryConsumeCallQuota()) {
                onAllowed()
            } else {
                _upgradePromptMessage.value =
                    "Kuota panggilan Mode Tamu (${GuestLimits.MAX_DAILY_CALLS}/hari) sudah habis. Masuk dengan Google di Dashboard untuk panggilan tanpa batasan."
            }
        }
    }

    fun deletePersona(personaId: String) {
        viewModelScope.launch {
            val res = repository.deletePersona(personaId)
            res.onSuccess {
                _actionMessage.value = "Karakter berhasil dihapus."
            }.onFailure { err ->
                _actionMessage.value = err.localizedMessage ?: "Gagal menghapus karakter."
            }
        }
    }

    fun clearActionMessage() {
        _actionMessage.value = null
    }

    fun clearUpgradePrompt() {
        _upgradePromptMessage.value = null
    }
}
