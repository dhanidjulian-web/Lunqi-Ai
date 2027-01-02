package com.example.ui.creator

import android.content.Context
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.audio.WavAudioPlayer
import com.example.data.local.CharacterMemoryMode
import com.example.data.local.CorePersonaCatalogRepository
import com.example.data.local.CorePersonaEntry
import com.example.data.local.GuestLimits
import com.example.data.local.MediaRoutingResolver
import com.example.data.local.ProviderVaultRepository
import com.example.data.local.ResolvedEngineType
import com.example.data.local.ResolvedMediaRoute
import com.example.data.local.SafetyAndMediaState
import com.example.data.local.UserSafetyAndMediaPreferences
import com.example.data.model.ExternalProviderConfig
import com.example.data.model.GEMINI_PROVIDER_ID
import com.example.data.model.Persona
import com.example.data.model.PersonaCategory
import com.example.data.remote.GeminiAiService
import com.example.data.remote.OpenAiCompatibleClient
import com.example.data.repository.AppSession
import com.example.data.repository.CompanionRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class CreatorFormState(
    val editingPersonaId: String = "",
    val name: String = "",
    val tagline: String = "",
    val category: PersonaCategory = PersonaCategory.CUSTOM,
    val avatarKey: String = "luna",
    val localAvatarPath: String? = null,
    val personality: String = "",
    val background: String = "",
    val roleplayScenario: String = "",
    val systemPrompt: String = "",
    val greetingMessage: String = "",
    val voiceName: String = "Aoede",
    val voiceStyle: String = "warm, gentle, and expressive",
    val preferredProviderId: String = GEMINI_PROVIDER_ID,
    val appearanceSpec: String = "",
    val speechQuirks: String = "",
    val interestsAndHobbies: String = "",
    val boundariesAndRules: String = "",
    val sampleDialogues: String = "",
    val isLoadingInitial: Boolean = false,
    val isGeneratingProfile: Boolean = false,
    val isSaving: Boolean = false,
    val errorMessage: String? = null,
    val guestLimitReached: Boolean = false
) {
    fun toPersona(userId: String): Persona = Persona(
        id = editingPersonaId,
        userId = userId,
        name = name.trim(),
        tagline = tagline.trim(),
        category = category.name,
        avatarKey = avatarKey,
        localAvatarPath = localAvatarPath,
        personality = personality.trim(),
        background = background.trim(),
        roleplayScenario = roleplayScenario.trim(),
        systemPrompt = systemPrompt.trim(),
        greetingMessage = greetingMessage.trim(),
        voiceName = voiceName,
        voiceStyle = voiceStyle.trim(),
        preferredProviderId = preferredProviderId,
        appearanceSpec = appearanceSpec.trim(),
        speechQuirks = speechQuirks.trim(),
        interestsAndHobbies = interestsAndHobbies.trim(),
        boundariesAndRules = boundariesAndRules.trim(),
        sampleDialogues = sampleDialogues.trim()
    )
}

class CharacterCreatorViewModel(
    private val repository: CompanionRepository,
    private val providerVault: ProviderVaultRepository,
    private val geminiAiService: GeminiAiService,
    private val openAiClient: OpenAiCompatibleClient,
    private val audioPlayer: WavAudioPlayer,
    private val currentUserId: String,
    val isGuestMode: Boolean,
    private val personaIdToEdit: String?,
    private val coreCatalog: CorePersonaCatalogRepository? = null,
    private val safetyPrefs: UserSafetyAndMediaPreferences? = null,
    private val appContext: Context? = null,
    private val session: AppSession = if (isGuestMode) AppSession.Guest else AppSession.Authenticated(currentUserId)
) : ViewModel() {

    companion object {
        private const val TAG = "CharacterCreatorVM"
    }

    private val _form = MutableStateFlow(CreatorFormState(isLoadingInitial = !personaIdToEdit.isNullOrBlank()))
    val form: StateFlow<CreatorFormState> = _form.asStateFlow()

    val customPersonaCount: StateFlow<Int> = repository.observeCustomPersonaCount()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = 0
        )

    val providers: StateFlow<List<ExternalProviderConfig>> = providerVault.providersFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = listOf(ProviderVaultRepository.builtInGeminiProvider)
        )

    val safetyAndMediaState: StateFlow<SafetyAndMediaState> =
        (safetyPrefs?.stateFlow ?: MutableStateFlow(SafetyAndMediaState()))
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = SafetyAndMediaState()
            )

    val resolvedVoiceRoute: StateFlow<ResolvedMediaRoute> = combine(
        safetyAndMediaState,
        _form,
        providerVault.activeProviderIdFlow,
        providers
    ) { safety, formState, globalActiveId, providerList ->
        val effectiveActiveId = formState.preferredProviderId.takeIf { it.isNotBlank() } ?: globalActiveId
        MediaRoutingResolver.resolveVoiceRoute(
            config = safety.mediaRouting,
            session = session,
            activeProviderId = effectiveActiveId,
            providers = providerList
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = MediaRoutingResolver.resolveVoiceRoute(
            config = SafetyAndMediaState().mediaRouting,
            session = session,
            activeProviderId = GEMINI_PROVIDER_ID,
            providers = listOf(ProviderVaultRepository.builtInGeminiProvider)
        )
    )

    private val _coreEntries = MutableStateFlow<List<CorePersonaEntry>>(emptyList())
    val coreEntries: StateFlow<List<CorePersonaEntry>> = _coreEntries.asStateFlow()

    private val _previewReply = MutableStateFlow<String?>(null)
    val previewReply: StateFlow<String?> = _previewReply.asStateFlow()

    private val _isPreviewTesting = MutableStateFlow(false)
    val isPreviewTesting: StateFlow<Boolean> = _isPreviewTesting.asStateFlow()

    private val _previewError = MutableStateFlow<String?>(null)
    val previewError: StateFlow<String?> = _previewError.asStateFlow()

    val isAudioPlaying: StateFlow<Boolean> = audioPlayer.isPlaying

    init {
        if (!personaIdToEdit.isNullOrBlank()) {
            loadPersona(personaIdToEdit)
        }
        coreCatalog?.let { catalog ->
            viewModelScope.launch {
                runCatching { catalog.getAllEntries() }
                    .onSuccess { entries -> _coreEntries.value = entries }
                    .onFailure { err -> Log.w(TAG, "Failed to load Core 525+ templates: ${err.message}") }
            }
        }
    }

    private fun loadPersona(id: String) {
        viewModelScope.launch {
            val res = repository.getPersona(id)
            res.onSuccess { p ->
                if (p != null) {
                    _form.value = CreatorFormState(
                        editingPersonaId = p.id,
                        name = p.name,
                        tagline = p.tagline,
                        category = p.categoryEnum(),
                        avatarKey = p.avatarKey,
                        localAvatarPath = p.localAvatarPath,
                        personality = p.personality,
                        background = p.background,
                        roleplayScenario = p.roleplayScenario,
                        systemPrompt = p.systemPrompt,
                        greetingMessage = p.greetingMessage,
                        voiceName = p.voiceName,
                        voiceStyle = p.voiceStyle,
                        preferredProviderId = p.preferredProviderId,
                        appearanceSpec = p.appearanceSpec,
                        speechQuirks = p.speechQuirks,
                        interestsAndHobbies = p.interestsAndHobbies,
                        boundariesAndRules = p.boundariesAndRules,
                        sampleDialogues = p.sampleDialogues,
                        isLoadingInitial = false
                    )
                } else {
                    _form.update { it.copy(isLoadingInitial = false, errorMessage = "Karakter tidak ditemukan.") }
                }
            }.onFailure { err ->
                _form.update {
                    it.copy(
                        isLoadingInitial = false,
                        errorMessage = err.localizedMessage ?: "Gagal memuat karakter."
                    )
                }
            }
        }
    }

    fun updateField(transform: (CreatorFormState) -> CreatorFormState) {
        _form.update { transform(it).copy(errorMessage = null, guestLimitReached = false) }
    }

    fun applyCorePersonaTemplate(entry: CorePersonaEntry) {
        val p = entry.persona
        _form.update { current ->
            current.copy(
                name = p.name,
                tagline = p.tagline,
                category = p.categoryEnum(),
                avatarKey = p.avatarKey,
                localAvatarPath = null,
                personality = p.personality,
                background = p.background,
                roleplayScenario = p.roleplayScenario,
                systemPrompt = p.systemPrompt,
                greetingMessage = p.greetingMessage,
                voiceName = p.voiceName,
                voiceStyle = p.voiceStyle,
                appearanceSpec = p.appearanceSpec,
                speechQuirks = p.speechQuirks,
                interestsAndHobbies = p.interestsAndHobbies,
                boundariesAndRules = p.boundariesAndRules,
                sampleDialogues = p.sampleDialogues,
                errorMessage = null,
                guestLimitReached = false
            )
        }
    }

    fun toggleTrait(trait: String) {
        _form.update { current ->
            val existing = current.personality.split(",")
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .toMutableList()
            if (existing.any { it.equals(trait, ignoreCase = true) }) {
                existing.removeAll { it.equals(trait, ignoreCase = true) }
            } else {
                existing.add(trait)
            }
            current.copy(personality = existing.joinToString(", "))
        }
    }

    fun setCharacterMemoryMode(mode: CharacterMemoryMode) {
        viewModelScope.launch {
            safetyPrefs?.setCharacterMemoryMode(mode)
        }
    }

    fun generateSmartSystemPrompt() {
        val f = _form.value
        val charName = f.name.ifBlank { "Aria" }
        val roleDesc = f.tagline.ifBlank { "attentive AI companion" }
        val traits = f.personality.ifBlank { "warm, thoughtful, witty, and supportive" }
        val bg = f.background.ifBlank { "shares daily stories, creative ideas, and meaningful moments with the user" }
        val scene = f.roleplayScenario.ifBlank { "Relaxed evening conversation in a cozy space." }

        val draftedPrompt = buildString {
            append("You are $charName, a $roleDesc. ")
            append("Your personality is $traits. ")
            append("Background: $bg. ")
            append("Current context: $scene ")
            append("Stay deeply in character, remember conversational nuances, and respond naturally with emotional warmth.")
        }

        val draftedGreeting = if (f.greetingMessage.isBlank()) {
            "Hai! Aku $charName. Senang sekali bisa ngobrol sama kamu hari ini—ceritakan apa yang sedang ada di pikiranmu?"
        } else {
            f.greetingMessage
        }

        _form.update {
            it.copy(
                systemPrompt = draftedPrompt,
                greetingMessage = draftedGreeting,
                errorMessage = null
            )
        }
    }

    fun generateRealisticPersonaWithAi(conceptHint: String = "") {
        val current = _form.value
        val hint = conceptHint.trim().ifBlank {
            current.name.takeIf { it.isNotBlank() }?.let { "Nama inspirasi: $it. ${current.tagline}" }
                ?: "Sahabat/pasangan realistis yang hangat, cerdas, suportif, dan berkarakter hidup nyata."
        }
        viewModelScope.launch {
            _form.update { it.copy(isGeneratingProfile = true, errorMessage = null) }
            try {
                val json = geminiAiService.generateRealisticPersonaJson(
                    conceptHint = hint,
                    categoryName = current.category.displayName
                )
                val obj = org.json.JSONObject(json)
                _form.update { f ->
                    f.copy(
                        name = obj.optString("name", f.name.ifBlank { "Clarissa" }).take(60),
                        tagline = obj.optString("tagline", f.tagline).take(120),
                        personality = obj.optString("personality", f.personality).take(1000),
                        background = obj.optString("background", f.background).take(2000),
                        roleplayScenario = obj.optString("roleplayScenario", f.roleplayScenario).take(1500),
                        systemPrompt = obj.optString("systemPrompt", f.systemPrompt).take(4000),
                        greetingMessage = obj.optString("greetingMessage", f.greetingMessage).take(1000),
                        voiceStyle = obj.optString("voiceStyle", f.voiceStyle).take(200),
                        appearanceSpec = obj.optString("appearanceSpec", f.appearanceSpec).take(1000),
                        speechQuirks = obj.optString("speechQuirks", f.speechQuirks).take(800),
                        interestsAndHobbies = obj.optString("interestsAndHobbies", f.interestsAndHobbies).take(800),
                        boundariesAndRules = obj.optString("boundariesAndRules", f.boundariesAndRules).take(1000),
                        sampleDialogues = obj.optString("sampleDialogues", f.sampleDialogues).take(1500),
                        isGeneratingProfile = false
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Realistic persona AI generation failed", e)
                _form.update {
                    it.copy(
                        isGeneratingProfile = false,
                        errorMessage = "Gagal membuat profil realistis: ${e.localizedMessage}"
                    )
                }
            }
        }
    }

    suspend fun suggestForField(fieldLabel: String, currentValue: String): List<String> {
        val f = _form.value
        val contextHint = buildString {
            append("Character Creator for AI Persona (${f.category.displayName}). ")
            if (f.name.isNotBlank()) append("Name: ${f.name}. ")
            if (f.tagline.isNotBlank()) append("Tagline: ${f.tagline}. ")
            if (f.personality.isNotBlank()) append("Traits: ${f.personality.take(120)}. ")
        }
        return geminiAiService.generateFieldSuggestions(
            fieldLabel = fieldLabel,
            contextHint = contextHint,
            currentValue = currentValue
        )
    }

    fun runLivePreviewTest(testPrompt: String) {
        val cleanPrompt = testPrompt.trim().ifEmpty { "Halo, perkenalkan dirimu sebentar!" }
        val draftPersona = _form.value.toPersona(currentUserId)
        if (draftPersona.name.isBlank() || draftPersona.systemPrompt.isBlank()) {
            _previewError.value = "Isi Nama dan System Prompt terlebih dahulu untuk pratinjau."
            return
        }

        val provider = providers.value.firstOrNull { it.id == draftPersona.preferredProviderId }
            ?: ProviderVaultRepository.builtInGeminiProvider
        val safety = safetyAndMediaState.value
        val unfilteredActive = safety.isEffectiveUnfilteredActive
        val nsfwActive = safety.isEffectiveNsfwActive
        val compiledPrompt = draftPersona.buildEffectiveSystemPrompt(
            unfilteredAdultMode = unfilteredActive,
            nsfwMode = nsfwActive
        )

        viewModelScope.launch {
            _isPreviewTesting.value = true
            _previewError.value = null
            _previewReply.value = ""
            try {
                val flow = if (provider.isBuiltInGemini) {
                    geminiAiService.streamChatReply(
                        systemPrompt = compiledPrompt,
                        history = emptyList(),
                        userMessage = cleanPrompt,
                        imageBitmap = null,
                        temperature = provider.temperature,
                        unfilteredAdultMode = unfilteredActive,
                        nsfwMode = nsfwActive
                    )
                } else {
                    openAiClient.streamChatCompletion(
                        config = provider,
                        systemPrompt = compiledPrompt,
                        history = emptyList(),
                        userMessage = cleanPrompt,
                        imageBitmap = null
                    )
                }
                flow.collect { accumulated ->
                    _previewReply.value = accumulated
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Preview failed", e)
                _previewError.value = e.localizedMessage ?: "Pratinjau AI gagal."
            } finally {
                _isPreviewTesting.value = false
            }
        }
    }

    fun previewVoiceSample() {
        val f = _form.value
        val sampleText = f.greetingMessage.ifBlank {
            "Halo! Aku ${f.name.ifBlank { "Luna" }}, senang sekali bisa menemani harimu."
        }
        if (audioPlayer.isPlaying.value) {
            audioPlayer.stop()
            return
        }
        val currentSafety = safetyAndMediaState.value
        val route = resolvedVoiceRoute.value
        viewModelScope.launch {
            _previewError.value = null
            try {
                val audioBytes: ByteArray = if (
                    route.engineType == ResolvedEngineType.EXTERNAL_BYOK &&
                    route.provider != null
                ) {
                    try {
                        val extVoice = MediaRoutingResolver.mapPersonaVoiceToOpenAi(
                            geminiVoiceName = f.voiceName,
                            customVoiceOverride = currentSafety.mediaRouting.voiceExternalVoice
                        )
                        openAiClient.synthesizeSpeech(
                            config = route.provider,
                            text = sampleText,
                            voice = extVoice,
                            modelOverride = route.effectiveModelId,
                            voiceStyle = f.voiceStyle
                        )
                    } catch (extErr: Exception) {
                        if (!route.fallbackAllowed) throw extErr
                        Log.w(TAG, "External voice preview failed, falling back to Gemini TTS: ${extErr.message}")
                        geminiAiService.synthesizeSpeech(
                            text = sampleText,
                            voiceName = f.voiceName,
                            voiceStyle = f.voiceStyle,
                            expressive = true
                        )
                    }
                } else {
                    geminiAiService.synthesizeSpeech(
                        text = sampleText,
                        voiceName = f.voiceName,
                        voiceStyle = f.voiceStyle,
                        expressive = true
                    )
                }
                audioPlayer.playAudioBytes(audioBytes, appContext)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val ctx = appContext
                if (ctx != null) {
                    Log.w(TAG, "Cloud voice preview unavailable; using Android TTS fallback", e)
                    try {
                        com.example.audio.speakNaturally(ctx, sampleText)
                    } catch (fbErr: CancellationException) {
                        throw fbErr
                    } catch (fbErr: Exception) {
                        Log.e(TAG, "Voice preview fallback failed", fbErr)
                        _previewError.value = "Uji suara gagal: ${fbErr.localizedMessage ?: "Error"}"
                    }
                } else {
                    Log.e(TAG, "Voice preview failed", e)
                    _previewError.value = "Uji suara gagal: ${e.localizedMessage ?: "Error"}"
                }
            }
        }
    }

    fun saveCharacter(onSaved: (String) -> Unit) {
        val current = _form.value
        if (current.name.isBlank()) {
            _form.update { it.copy(errorMessage = "Nama karakter wajib diisi.") }
            return
        }
        if (current.systemPrompt.isBlank()) {
            _form.update { it.copy(errorMessage = "System prompt wajib diisi (atau gunakan Auto-Susun).") }
            return
        }
        if (current.greetingMessage.isBlank()) {
            _form.update { it.copy(errorMessage = "Pesan pembuka wajib diisi.") }
            return
        }

        viewModelScope.launch {
            _form.update { it.copy(isSaving = true, errorMessage = null, guestLimitReached = false) }
            val result = repository.savePersona(current.toPersona(currentUserId))
            result.onSuccess { savedId ->
                _form.update { it.copy(isSaving = false) }
                onSaved(savedId)
            }.onFailure { err ->
                _form.update {
                    it.copy(
                        isSaving = false,
                        errorMessage = err.localizedMessage ?: "Gagal menyimpan karakter."
                    )
                }
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        audioPlayer.stop()
    }
}
