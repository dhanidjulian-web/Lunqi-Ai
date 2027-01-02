package com.example.ui.chat

import android.content.Context
import android.graphics.Bitmap
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.audio.AndroidTtsController
import com.example.audio.WavAudioPlayer
import com.example.audio.speakNaturally
import com.example.data.local.AgeVerificationPolicy
import com.example.data.local.CharacterMemoryMode
import com.example.data.local.ChatHistoryExporter
import com.example.data.local.GuestLimits
import com.example.data.local.GuestQuotaManager
import com.example.data.local.GuestUsageSnapshot
import com.example.data.local.MediaRoutingResolver
import com.example.data.local.PersonaLongTermMemoryManager
import com.example.data.local.ProviderVaultRepository
import com.example.data.local.ResolvedEngineType
import com.example.data.local.ResolvedMediaRoute
import com.example.data.local.SafetyAndMediaState
import com.example.data.local.UserSafetyAndMediaPreferences
import com.example.data.model.ChatMessage
import com.example.data.model.ExternalProviderConfig
import com.example.data.model.GEMINI_PROVIDER_ID
import com.example.data.model.Persona
import com.example.data.remote.GeminiAiService
import com.example.data.remote.OpenAiCompatibleClient
import com.example.data.repository.AppSession
import com.example.data.repository.CompanionRepository
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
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
    private val personaId: String,
    private val appContext: Context? = null,
    private val session: AppSession = if (isGuestMode) AppSession.Guest else AppSession.Authenticated("user"),
    private val safetyPrefs: UserSafetyAndMediaPreferences? = null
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

    val safetyAndMediaState: StateFlow<SafetyAndMediaState> =
        (safetyPrefs?.stateFlow ?: MutableStateFlow(SafetyAndMediaState()))
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
                initialValue = SafetyAndMediaState()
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
    val selectedProviderId: StateFlow<String> = combine(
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

    val resolvedVoiceRoute: StateFlow<ResolvedMediaRoute> = combine(
        safetyAndMediaState,
        selectedProviderId,
        providers
    ) { safety, activeId, providerList ->
        MediaRoutingResolver.resolveVoiceRoute(
            config = safety.mediaRouting,
            session = session,
            activeProviderId = activeId,
            providers = providerList
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
        initialValue = MediaRoutingResolver.resolveVoiceRoute(
            config = SafetyAndMediaState().mediaRouting,
            session = session,
            activeProviderId = GEMINI_PROVIDER_ID,
            providers = listOf(ProviderVaultRepository.builtInGeminiProvider)
        )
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
    private var speechJob: kotlinx.coroutines.Job? = null

    val isAudioPlaying: StateFlow<Boolean> = combine(
        audioPlayer.isPlaying,
        AndroidTtsController.isSpeaking
    ) { wavPlaying, ttsPlaying -> wavPlaying || ttsPlaying }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = false
        )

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
            stopAudio()
        }
    }

    suspend fun verifyAdultAge(
        birthYear: Int,
        birthMonth: Int,
        birthDay: Int,
        adultConsentConfirmed: Boolean
    ): AgeVerificationPolicy.ValidationResult {
        val prefs = safetyPrefs ?: return AgeVerificationPolicy.ValidationResult(false, 0, "Preferensi belum siap.")
        return prefs.verifyAdultAge(birthYear, birthMonth, birthDay, adultConsentConfirmed, enableNsfwImmediately = true)
    }

    fun setUnfilteredEnabled(enabled: Boolean) {
        viewModelScope.launch {
            safetyPrefs?.setUnfilteredEnabled(enabled)
        }
    }

    fun setNsfwEnabled(enabled: Boolean) {
        viewModelScope.launch {
            safetyPrefs?.setNsfwEnabled(enabled)
        }
    }

    fun setNsfwUnfilteredEnabled(enabled: Boolean) {
        viewModelScope.launch {
            safetyPrefs?.setNsfwUnfilteredEnabled(enabled)
        }
    }

    fun clearError() {
        _transientError.value = null
    }

    fun clearUpgradePrompt() {
        _upgradePromptMessage.value = null
    }

    fun stopAudio() {
        speechJob?.cancel()
        speechJob = null
        audioPlayer.stop()
        AndroidTtsController.stop()
        _speakingMessageId.value = null
    }

    fun tryConsumeCallQuota(onAllowed: () -> Unit) {
        onAllowed()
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
        val safety = safetyAndMediaState.value
        val unfilteredActive = safety.isEffectiveUnfilteredActive
        val nsfwActive = safety.isEffectiveNsfwActive
        val providerDisplayLabel = buildString {
            append(
                when {
                    activeProvider.isBuiltInGemini && imageBitmap != null -> "Gemini 2.5 Flash (Vision)"
                    activeProvider.isBuiltInGemini -> "Gemini 2.5 Flash"
                    else -> "${activeProvider.name} · ${activeProvider.modelId}"
                }
            )
            if (unfilteredActive) append(" · Unfiltered")
            if (nsfwActive) append(" · NSFW")
        }

        val currentHistory = (messagesState.value as? MessagesUiState.Success)?.messages.orEmpty()

        viewModelScope.launch {
            quotaManager.tryConsumeMessageQuota()

            _isSending.value = true
            _transientError.value = null
            _streamingReply.value = ""

            try {
                val saveUserRes = repository.addMessage(
                    personaId = personaId,
                    role = "user",
                    text = effectivePromptText,
                    hasAttachment = imageBitmap != null,
                    attachmentSummary = attachmentLabel,
                    providerLabel = providerDisplayLabel
                )
                saveUserRes.onFailure { throw it }

                val baseSystemPrompt = activePersona.buildEffectiveSystemPrompt(
                    unfilteredAdultMode = unfilteredActive,
                    nsfwMode = nsfwActive
                )
                val systemPrompt = when (safety.memoryMode) {
                    CharacterMemoryMode.CENTRALIZED -> {
                        val allPersonas = runCatching { repository.observePersonas().first() }
                            .getOrDefault(emptyList())
                        val personaNamesById = allPersonas.associate { it.id to it.name }
                        val allMessages = repository.getAllMessagesOnce(personaNamesById.keys.toList())
                        val sharedContext = PersonaLongTermMemoryManager.synthesizeCentralizedMemoryContext(
                            mode = CharacterMemoryMode.CENTRALIZED,
                            activePersonaId = personaId,
                            allMessages = allMessages,
                            personaNamesById = personaNamesById
                        )
                        if (sharedContext.isNullOrBlank()) {
                            "$baseSystemPrompt\n\n[MEMORI TERPUSAT AKTIF] Belum ada riwayat lintas karakter lain yang tersedia saat ini."
                        } else {
                            "$baseSystemPrompt\n\n$sharedContext"
                        }
                    }
                    CharacterMemoryMode.INDIVIDUAL -> {
                        "$baseSystemPrompt\n\n[MEMORI INDIVIDUAL KARAKTER AKTIF] Hanya gunakan riwayat percakapan karakter ini; jangan mencampur konteks dari karakter lain."
                    }
                }
                var finalReply = ""

                val replyFlow = if (activeProvider.isBuiltInGemini) {
                    geminiAiService.streamChatReply(
                        systemPrompt = systemPrompt,
                        history = currentHistory,
                        userMessage = effectivePromptText,
                        imageBitmap = imageBitmap,
                        temperature = activeProvider.temperature,
                        unfilteredAdultMode = unfilteredActive,
                        nsfwMode = nsfwActive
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
                val detail = e.localizedMessage ?: "Gagal menghasilkan balasan."
                _transientError.value = if (imageBitmap != null && !activeProvider.isBuiltInGemini) {
                    "$detail Pastikan model BYOK mendukung input gambar/vision."
                } else {
                    detail
                }
            } finally {
                _isSending.value = false
            }
        }
    }

    fun speakText(text: String, messageId: String) {
        val activePersona = _persona.value ?: return
        if (text.isBlank()) return

        if (_speakingMessageId.value == messageId &&
            (_isSynthesizingAudio.value || isAudioPlaying.value)
        ) {
            stopAudio()
            return
        }

        val currentSafety = safetyAndMediaState.value
        val route = MediaRoutingResolver.resolveVoiceRoute(
            config = currentSafety.mediaRouting,
            session = session,
            activeProviderId = selectedProviderId.value,
            providers = providers.value
        )

        speechJob?.cancel()
        audioPlayer.stop()
        AndroidTtsController.stop()
        speechJob = viewModelScope.launch {
            _isSynthesizingAudio.value = true
            _speakingMessageId.value = messageId
            try {
                val audioBytes: ByteArray = if (
                    route.engineType == ResolvedEngineType.EXTERNAL_BYOK &&
                    route.provider != null
                ) {
                    try {
                        val extVoice = MediaRoutingResolver.mapPersonaVoiceToOpenAi(
                            geminiVoiceName = activePersona.voiceName,
                            customVoiceOverride = currentSafety.mediaRouting.voiceExternalVoice
                        )
                        openAiClient.synthesizeSpeech(
                            config = route.provider,
                            text = text,
                            voice = extVoice,
                            modelOverride = route.effectiveModelId,
                            voiceStyle = activePersona.voiceStyle
                        )
                    } catch (extErr: Exception) {
                        if (!route.fallbackAllowed) throw extErr
                        Log.w(TAG, "External /audio/speech failed, falling back to Gemini TTS: ${extErr.message}")
                        geminiAiService.synthesizeSpeech(
                            text = text,
                            voiceName = activePersona.voiceName,
                            voiceStyle = activePersona.voiceStyle,
                            expressive = true
                        )
                    }
                } else {
                    geminiAiService.synthesizeSpeech(
                        text = text,
                        voiceName = activePersona.voiceName,
                        voiceStyle = activePersona.voiceStyle,
                        expressive = true
                    )
                }

                _isSynthesizingAudio.value = false
                audioPlayer.playAudioBytes(audioBytes, appContext)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val context = appContext
                if (context == null) {
                    Log.e(TAG, "TTS failed and no Android context is available for fallback", e)
                    _transientError.value = "Suara TTS gagal: ${e.localizedMessage ?: "Error"}"
                } else {
                    Log.w(TAG, "Cloud TTS unavailable; using Android speech engine", e)
                    try {
                        _isSynthesizingAudio.value = false
                        speakNaturally(context, text)
                    } catch (fallbackError: CancellationException) {
                        throw fallbackError
                    } catch (fallbackError: Exception) {
                        Log.e(TAG, "Android speech fallback failed", fallbackError)
                        _transientError.value =
                            "Suara TTS gagal: ${fallbackError.localizedMessage ?: "Error"}"
                    }
                }
            } finally {
                _isSynthesizingAudio.value = false
                if (!audioPlayer.isPlaying.value && !AndroidTtsController.isSpeaking.value) {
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

    fun suggestedExportFileName(): String {
        val name = _persona.value?.name ?: "companion"
        return ChatHistoryExporter.suggestFileName(name)
    }

    fun buildChatExportText(): String {
        val activePersona = _persona.value
        val currentMessages = (messagesState.value as? MessagesUiState.Success)?.messages.orEmpty()
        val activeMode = safetyAndMediaState.value.memoryMode
        val baseSummary = PersonaLongTermMemoryManager.synthesizeMemorySummary(
            personaId = personaId,
            messages = currentMessages
        )
        val memorySummary = baseSummary.copy(
            memorySummaryText = buildString {
                append("Mode memori aktif: ${activeMode.displayName}")
                if (baseSummary.memorySummaryText.isNotBlank()) {
                    append("\n")
                    append(baseSummary.memorySummaryText)
                }
            }
        )
        return ChatHistoryExporter.formatExportText(
            persona = activePersona,
            messages = currentMessages,
            memorySummary = memorySummary
        )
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
            val safety = safetyAndMediaState.value
            if (safety.isEffectiveUnfilteredActive) {
                append("Mode: Unfiltered. ")
            }
            if (safety.isEffectiveNsfwActive) {
                append("Mode: 18+ NSFW Roleplay. ")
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
        AndroidTtsController.stop()
    }
}
