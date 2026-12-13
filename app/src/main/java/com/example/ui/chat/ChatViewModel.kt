package com.example.ui.chat

import android.graphics.Bitmap
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.audio.WavAudioPlayer
import com.example.data.local.GuestLimits
import com.example.data.local.GuestQuotaManager
import com.example.data.local.GuestUsageSnapshot
import com.example.data.local.ProviderVaultRepository
import com.example.data.model.ChatMessage
import com.example.data.model.ExternalProviderConfig
import com.example.data.model.GEMINI_PROVIDER_ID
import com.example.data.model.Persona
import com.example.data.remote.GeminiAiService
import com.example.data.remote.OpenAiCompatibleClient
import com.example.data.repository.CompanionRepository
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface MessagesUiState {
    data object Loading : MessagesUiState
    data class Success(val messages: List<ChatMessage>) : MessagesUiState
    data class Error(val message: String) : MessagesUiState
}

class ChatViewModel(
    private val repository: CompanionRepository,
    private val quotaManager: GuestQuotaManager,
    private val providerVault: ProviderVaultRepository,
    private val geminiAiService: GeminiAiService,
    private val openAiClient: OpenAiCompatibleClient,
    private val audioPlayer: WavAudioPlayer,
    val isGuestMode: Boolean,
    private val personaId: String
) : ViewModel() {

    companion object {
        private const val TAG = "ChatViewModel"
        private const val STOP_TIMEOUT_MS = 5000L
    }

    private val _persona = MutableStateFlow<Persona?>(null)
    val persona: StateFlow<Persona?> = _persona.asStateFlow()

    private val _personaError = MutableStateFlow<String?>(null)
    val personaError: StateFlow<String?> = _personaError.asStateFlow()

    val usageSnapshot: StateFlow<GuestUsageSnapshot> = quotaManager.usageFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = GuestUsageSnapshot()
        )

    private val _upgradePromptMessage = MutableStateFlow<String?>(null)
    val upgradePromptMessage: StateFlow<String?> = _upgradePromptMessage.asStateFlow()

    val providers: StateFlow<List<ExternalProviderConfig>> = providerVault.providersFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = listOf(ProviderVaultRepository.builtInGeminiProvider)
        )

    private val _selectedProviderId = MutableStateFlow<String?>(null)
    val selectedProviderId: StateFlow<String> = kotlinx.coroutines.flow.combine(
        _selectedProviderId,
        providerVault.activeProviderIdFlow,
        _persona
    ) { overrideId, globalId, loadedPersona ->
        overrideId ?: loadedPersona?.preferredProviderId?.takeIf { it.isNotBlank() } ?: globalId
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
        initialValue = GEMINI_PROVIDER_ID
    )

    val messagesState: StateFlow<MessagesUiState> =
        repository.observeMessages(personaId)
            .map<List<ChatMessage>, MessagesUiState> { MessagesUiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, "Error observing chat messages", rootError)
                emit(MessagesUiState.Error(rootError.message ?: "Failed to load conversation"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
                initialValue = MessagesUiState.Loading
            )

    private val _streamingReply = MutableStateFlow<String?>(null)
    val streamingReply: StateFlow<String?> = _streamingReply.asStateFlow()

    private val _isSending = MutableStateFlow(false)
    val isSending: StateFlow<Boolean> = _isSending.asStateFlow()

    private val _isSynthesizingAudio = MutableStateFlow(false)
    val isSynthesizingAudio: StateFlow<Boolean> = _isSynthesizingAudio.asStateFlow()

    private val _speakingMessageId = MutableStateFlow<String?>(null)
    val speakingMessageId: StateFlow<String?> = _speakingMessageId.asStateFlow()

    val isAudioPlaying: StateFlow<Boolean> = audioPlayer.isPlaying

    private val _autoSpeak = MutableStateFlow(false)
    val autoSpeak: StateFlow<Boolean> = _autoSpeak.asStateFlow()

    private val _transientError = MutableStateFlow<String?>(null)
    val transientError: StateFlow<String?> = _transientError.asStateFlow()

    private val _callLatestReply = MutableStateFlow("")
    val callLatestReply: StateFlow<String> = _callLatestReply.asStateFlow()

    init {
        loadPersona()
    }

    private fun loadPersona() {
        viewModelScope.launch {
            val result = repository.getPersona(personaId)
            result.onSuccess { loaded ->
                _persona.value = loaded
                if (loaded == null) {
                    _personaError.value = "Karakter tidak ditemukan."
                }
            }.onFailure { err ->
                _personaError.value = err.localizedMessage ?: "Gagal memuat karakter."
            }
        }
    }

    fun selectProviderForChat(providerId: String) {
        _selectedProviderId.value = providerId
    }

    fun toggleAutoSpeak() {
        _autoSpeak.value = !_autoSpeak.value
        if (!_autoSpeak.value) {
            audioPlayer.stop()
        }
    }

    fun clearError() {
        _transientError.value = null
    }

    fun clearUpgradePrompt() {
        _upgradePromptMessage.value = null
    }

    fun stopAudio() {
        audioPlayer.stop()
        _speakingMessageId.value = null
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

    fun sendMessage(
        userText: String,
        imageBitmap: Bitmap? = null,
        attachmentLabel: String? = null,
        speakReplyAutomatically: Boolean = false
    ) {
        val activePersona = _persona.value ?: return
        val cleanText = userText.trim()
        if (cleanText.isEmpty() && imageBitmap == null) return
        if (_isSending.value) return

        val effectivePromptText = cleanText.ifEmpty { "Tolong analisis dan komentari foto ini." }
        val activeProvider = resolveProvider()
        val providerDisplayLabel = when {
            activeProvider.isBuiltInGemini && imageBitmap != null -> "Gemini 4 Neon (Vision)"
            activeProvider.isBuiltInGemini -> "Gemini 4 Hydrogen"
            else -> "${activeProvider.name} · ${activeProvider.modelId}"
        }

        val currentHistory = (messagesState.value as? MessagesUiState.Success)?.messages.orEmpty()

        viewModelScope.launch {
            if (isGuestMode && !quotaManager.tryConsumeMessageQuota()) {
                _upgradePromptMessage.value =
                    "Batas ${GuestLimits.MAX_DAILY_MESSAGES} pesan harian Mode Tamu tercapai. Masuk dengan Google di Dashboard untuk obrolan tanpa batasan."
                return@launch
            }

            _isSending.value = true
            _transientError.value = null
            _streamingReply.value = ""

            try {
                // 1. Persist user message
                val saveUserRes = repository.addMessage(
                    personaId = personaId,
                    role = "user",
                    text = effectivePromptText,
                    hasAttachment = imageBitmap != null,
                    attachmentSummary = attachmentLabel,
                    providerLabel = providerDisplayLabel
                )
                saveUserRes.onFailure { throw it }

                // 2. Stream AI response from selected provider
                val systemPrompt = activePersona.buildEffectiveSystemPrompt()
                var finalReply = ""

                val replyFlow = if (activeProvider.isBuiltInGemini) {
                    geminiAiService.streamChatReply(
                        systemPrompt = systemPrompt,
                        history = currentHistory,
                        userMessage = effectivePromptText,
                        imageBitmap = imageBitmap,
                        temperature = activeProvider.temperature
                    )
                } else {
                    openAiClient.streamChatCompletion(
                        config = activeProvider,
                        systemPrompt = systemPrompt,
                        history = currentHistory,
                        userMessage = effectivePromptText,
                        imageBitmap = imageBitmap
                    )
                }

                replyFlow.collect { accumulated ->
                    finalReply = accumulated
                    _streamingReply.value = accumulated
                    _callLatestReply.value = accumulated
                }

                _streamingReply.value = null

                if (finalReply.isNotBlank()) {
                    repository.addMessage(
                        personaId = personaId,
                        role = "model",
                        text = finalReply,
                        hasAttachment = false,
                        providerLabel = providerDisplayLabel
                    )

                    if (speakReplyAutomatically || _autoSpeak.value) {
                        speakText(finalReply, messageId = "live_call")
                    }
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "AI generation timed out", e)
                _streamingReply.value = null
                _transientError.value = "Waktu permintaan habis. Silakan coba lagi."
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Chat turn failed", e)
                _streamingReply.value = null
                _transientError.value = e.localizedMessage ?: "Gagal menghasilkan balasan."
            } finally {
                _isSending.value = false
            }
        }
    }

    fun speakText(text: String, messageId: String) {
        val activePersona = _persona.value ?: return
        if (text.isBlank()) return

        if (_speakingMessageId.value == messageId && audioPlayer.isPlaying.value) {
            stopAudio()
            return
        }

        viewModelScope.launch {
            _isSynthesizingAudio.value = true
            _speakingMessageId.value = messageId
            try {
                val wavBytes = geminiAiService.synthesizeSpeech(
                    text = text,
                    voiceName = activePersona.voiceName,
                    voiceStyle = activePersona.voiceStyle,
                    expressive = true
                )
                _isSynthesizingAudio.value = false
                audioPlayer.playWavBytes(wavBytes)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Gemini TTS failed", e)
                _transientError.value = "Suara Gemini TTS gagal: ${e.localizedMessage ?: "Error"}"
            } finally {
                _isSynthesizingAudio.value = false
                if (!audioPlayer.isPlaying.value) {
                    _speakingMessageId.value = null
                }
            }
        }
    }

    fun clearConversation() {
        viewModelScope.launch {
            stopAudio()
            val res = repository.clearMessages(personaId)
            res.onFailure { err ->
                _transientError.value = err.localizedMessage ?: "Gagal menghapus obrolan."
            }
        }
    }

    suspend fun suggestChatReplies(currentInput: String): List<String> {
        val activePersona = _persona.value
        val recentTurns = (messagesState.value as? MessagesUiState.Success)
            ?.messages
            ?.takeLast(4)
            ?.joinToString(" | ") { "${it.role}: ${it.text.take(80)}" }
            .orEmpty()
        val contextHint = buildString {
            append("Chat message composer talking with ${activePersona?.name ?: "AI companion"} ")
            if (activePersona != null) {
                if (activePersona.tagline.isNotBlank()) append("(${activePersona.tagline}). ")
                if (activePersona.roleplayScenario.isNotBlank()) {
                    append("Scenario: ${activePersona.roleplayScenario.take(120)}. ")
                }
            }
            if (recentTurns.isNotBlank()) append("Recent chat: $recentTurns")
        }
        return geminiAiService.generateFieldSuggestions(
            fieldLabel = "Balasan chat natural atau aksi roleplay dari pengguna kepada karakter",
            contextHint = contextHint,
            currentValue = currentInput
        )
    }

    private fun resolveProvider(): ExternalProviderConfig {
        val targetId = selectedProviderId.value
        return providers.value.firstOrNull { it.id == targetId }
            ?: ProviderVaultRepository.builtInGeminiProvider
    }

    override fun onCleared() {
        super.onCleared()
        audioPlayer.stop()
    }
}
