package com.example.ui.studio

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.audio.WavAudioPlayer
import com.example.data.local.GuestLimits
import com.example.data.local.GuestQuotaManager
import com.example.data.local.GuestUsageSnapshot
import com.example.data.local.ProviderVaultRepository
import com.example.data.model.ExternalProviderConfig
import com.example.data.model.Persona
import com.example.data.model.PersonaAssets
import com.example.data.remote.GeminiAiService
import com.example.data.remote.OpenAiCompatibleClient
import com.example.data.repository.CompanionRepository
import com.example.video.PortraitVideoExporter
import com.example.video.VideoMotionStyle
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

enum class StudioMediaMode(val label: String) {
    AVATAR("Avatar 1:1"),
    PHOTO_SCENE("Foto / Scene"),
    VIDEO_REEL("Video Reel .mp4")
}

enum class VisualArtStyle(val label: String, val promptModifier: String) {
    PHOTOREALISTIC(
        "Foto Realistis",
        "photorealistic ultra-detailed portrait photograph shot on 85mm f/1.4 prime lens, natural human skin texture with subtle pores, lifelike eyes with natural catchlights, soft natural window and rim lighting, DSLR real-world photography, zero CGI or plastic look"
    ),
    CINEMATIC_TWILIGHT(
        "Twilight Realis",
        "photorealistic cinematic evening portrait, warm twilight rim lighting, shallow depth of field, 85mm film grain, authentic atmospheric mood"
    ),
    EDITORIAL_STUDIO(
        "Editorial Studio",
        "photorealistic high-fashion magazine studio portrait, soft diffused key light, crisp natural fabric and skin textures, true-to-life color grading"
    ),
    COZY_LIFESTYLE(
        "Cozy Lifestyle",
        "photorealistic candid indoor cafe or apartment portrait, natural warm smile, golden hour sunlight, authentic everyday photography"
    ),
    SOFT_ANIME(
        "Anime Semi-Realis",
        "refined semi-realistic illustration, luminous eyes, expressive painterly shading, detailed hair and outfit"
    ),
    ASTRAL_FANTASY(
        "Astral Fantasy",
        "ethereal starlit ambiance, floating warm lantern particles, ornate fantasy attire, dreamy cinematic color palette"
    )
}

enum class ImageEngineChoice(val id: String, val label: String) {
    GEMINI_NANO_BANANA("gemini_nano_banana", "Gemini Nano Banana 2.1"),
    GEMINI_PRO_IMAGE("gemini_3_pro_image", "Gemini 3 Pro Image")
}

sealed interface StudioGenerationState {
    data object Idle : StudioGenerationState
    data object Loading : StudioGenerationState
    data class Success(val frames: List<Bitmap>) : StudioGenerationState
    data class Error(val message: String) : StudioGenerationState
}

data class MediaStudioUiState(
    val selectedPersonaId: String = "",
    val mode: StudioMediaMode = StudioMediaMode.AVATAR,
    val style: VisualArtStyle = VisualArtStyle.PHOTOREALISTIC,
    val aspectRatio: String = "1:1",
    val prompt: String = "",
    val selectedEngineId: String = ImageEngineChoice.GEMINI_NANO_BANANA.id,
    val externalImageModelOverride: String = "gpt-image-1",
    val referenceBitmap: Bitmap? = null,
    val useReferenceRemix: Boolean = false,
    val selectedFrameIndex: Int = 0,
    val motionStyle: VideoMotionStyle = VideoMotionStyle.BREATHING_GLOW,
    val isExportingVideo: Boolean = false,
    val videoExportProgress: Float = 0f,
    val exportedVideoPath: String? = null,
    val isAudioPlaying: Boolean = false,
    val statusNotice: String? = null,
    val upgradePromptMessage: String? = null
)

class MediaStudioViewModel(
    private val appContext: Context,
    private val repository: CompanionRepository,
    private val quotaManager: GuestQuotaManager,
    private val providerVault: ProviderVaultRepository,
    private val geminiAiService: GeminiAiService,
    private val openAiClient: OpenAiCompatibleClient,
    private val audioPlayer: WavAudioPlayer,
    val isGuestMode: Boolean,
    initialPersonaId: String? = null,
    initialDraftName: String? = null,
    initialDraftDetails: String? = null
) : ViewModel() {

    companion object {
        private const val TAG = "MediaStudioVM"
    }

    val personas: StateFlow<List<Persona>> =
        repository.observePersonas()
            .catch { emit(emptyList()) }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = emptyList()
            )

    val usageSnapshot: StateFlow<GuestUsageSnapshot> = quotaManager.usageFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = GuestUsageSnapshot()
        )

    val externalProviders: StateFlow<List<ExternalProviderConfig>> =
        providerVault.providersFlow
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = listOf(ProviderVaultRepository.builtInGeminiProvider)
            )

    private val _uiState = MutableStateFlow(
        MediaStudioUiState(
            selectedPersonaId = initialPersonaId.orEmpty(),
            prompt = buildDefaultPromptText(
                name = initialDraftName.orEmpty(),
                details = initialDraftDetails.orEmpty(),
                style = VisualArtStyle.PHOTOREALISTIC,
                mode = StudioMediaMode.AVATAR
            )
        )
    )
    val uiState: StateFlow<MediaStudioUiState> = _uiState.asStateFlow()

    private val _genState = MutableStateFlow<StudioGenerationState>(StudioGenerationState.Idle)
    val genState: StateFlow<StudioGenerationState> = _genState.asStateFlow()

    private val generatedFrames = mutableListOf<Bitmap>()

    init {
        if (!initialPersonaId.isNullOrBlank()) {
            viewModelScope.launch {
                val res = repository.getPersona(initialPersonaId)
                res.getOrNull()?.let { persona ->
                    selectPersona(persona)
                }
            }
        }
    }

    fun selectPersona(persona: Persona) {
        val current = _uiState.value
        val promptText = buildPersonaPrompt(persona, current.style, current.mode)
        _uiState.update {
            it.copy(
                selectedPersonaId = persona.id,
                prompt = promptText
            )
        }
        loadPersonaBitmapAsBase(persona)
    }

    private fun loadPersonaBitmapAsBase(persona: Persona) {
        viewModelScope.launch {
            val bmp = withContext(Dispatchers.IO) {
                val localPath = persona.localAvatarPath
                if (!localPath.isNullOrBlank() && File(localPath).exists()) {
                    BitmapFactory.decodeFile(localPath)
                } else {
                    BitmapFactory.decodeResource(
                        appContext.resources,
                        PersonaAssets.drawableForKey(persona.avatarKey)
                    )
                }
            }
            if (bmp != null) {
                _uiState.update { it.copy(referenceBitmap = bmp) }
                if (generatedFrames.isEmpty()) {
                    generatedFrames.add(bmp)
                    _genState.value = StudioGenerationState.Success(generatedFrames.toList())
                }
            }
        }
    }

    fun setMode(mode: StudioMediaMode) {
        val ratio = when (mode) {
            StudioMediaMode.AVATAR -> "1:1"
            StudioMediaMode.PHOTO_SCENE, StudioMediaMode.VIDEO_REEL -> "3:4"
        }
        _uiState.update { it.copy(mode = mode, aspectRatio = ratio) }
    }

    fun setStyle(style: VisualArtStyle) {
        _uiState.update { it.copy(style = style) }
    }

    fun setAspectRatio(ratio: String) {
        _uiState.update { it.copy(aspectRatio = ratio) }
    }

    fun updatePrompt(prompt: String) {
        _uiState.update { it.copy(prompt = prompt) }
    }

    fun selectEngine(engineId: String) {
        _uiState.update { it.copy(selectedEngineId = engineId) }
    }

    fun updateExternalImageModel(model: String) {
        _uiState.update { it.copy(externalImageModelOverride = model) }
    }

    fun setReferenceBitmap(bitmap: Bitmap?, enableRemix: Boolean = true) {
        _uiState.update { it.copy(referenceBitmap = bitmap, useReferenceRemix = enableRemix && bitmap != null) }
    }

    fun toggleReferenceRemix(enabled: Boolean) {
        _uiState.update { it.copy(useReferenceRemix = enabled && it.referenceBitmap != null) }
    }

    fun selectFrame(index: Int) {
        _uiState.update { it.copy(selectedFrameIndex = index.coerceIn(0, (generatedFrames.size - 1).coerceAtLeast(0))) }
    }

    fun setMotionStyle(motionStyle: VideoMotionStyle) {
        _uiState.update { it.copy(motionStyle = motionStyle) }
    }

    fun autoBuildPromptFromSelectedPersona() {
        val current = _uiState.value
        val persona = personas.value.firstOrNull { it.id == current.selectedPersonaId }
        val built = if (persona != null) {
            buildPersonaPrompt(persona, current.style, current.mode)
        } else {
            buildDefaultPromptText(
                name = "Luna",
                details = "Warm companion, soft smile, modern twilight aesthetic",
                style = current.style,
                mode = current.mode
            )
        }
        _uiState.update { it.copy(prompt = built) }
    }

    fun generateMedia() {
        val current = _uiState.value
        val rawPrompt = current.prompt.trim()
        if (rawPrompt.isEmpty()) {
            _uiState.update { it.copy(statusNotice = "Masukkan deskripsi gambar atau avatar terlebih dahulu.") }
            return
        }

        val fullPrompt = buildString {
            append(rawPrompt)
            append(". Visual style: ")
            append(current.style.promptModifier)
            append(". High detail, cohesive framing, tasteful and expressive character portrait.")
        }

        viewModelScope.launch {
            if (isGuestMode && !quotaManager.tryConsumeStudioImageQuota()) {
                _uiState.update {
                    it.copy(
                        upgradePromptMessage = "Batas ${GuestLimits.MAX_DAILY_STUDIO_IMAGES} gambar Studio harian Mode Tamu tercapai. Masuk dengan Google di Dashboard untuk generate tanpa batasan."
                    )
                }
                return@launch
            }

            _genState.value = StudioGenerationState.Loading
            _uiState.update { it.copy(statusNotice = null, exportedVideoPath = null) }
            try {
                val baseImg = if (current.useReferenceRemix) current.referenceBitmap else null
                val bitmap: Bitmap = when (current.selectedEngineId) {
                    ImageEngineChoice.GEMINI_NANO_BANANA.id -> {
                        geminiAiService.generatePersonaImage(
                            prompt = fullPrompt,
                            aspectRatioKey = current.aspectRatio,
                            baseBitmap = baseImg,
                            studioQuality = false
                        )
                    }
                    ImageEngineChoice.GEMINI_PRO_IMAGE.id -> {
                        geminiAiService.generatePersonaImage(
                            prompt = fullPrompt,
                            aspectRatioKey = current.aspectRatio,
                            baseBitmap = baseImg,
                            studioQuality = true
                        )
                    }
                    else -> {
                        val extProvider = externalProviders.value.firstOrNull {
                            it.id == current.selectedEngineId && !it.isBuiltInGemini
                        }
                        if (extProvider != null) {
                            val size = when (current.aspectRatio) {
                                "3:4" -> "1024x1792"
                                "16:9" -> "1792x1024"
                                else -> "1024x1024"
                            }
                            openAiClient.generateImage(
                                config = extProvider,
                                prompt = fullPrompt,
                                size = size,
                                imageModelOverride = current.externalImageModelOverride
                            )
                        } else {
                            geminiAiService.generatePersonaImage(
                                prompt = fullPrompt,
                                aspectRatioKey = current.aspectRatio,
                                baseBitmap = baseImg,
                                studioQuality = false
                            )
                        }
                    }
                }

                if (generatedFrames.size >= 6) {
                    generatedFrames.removeAt(0)
                }
                generatedFrames.add(bitmap)
                val newIndex = generatedFrames.lastIndex
                _genState.value = StudioGenerationState.Success(generatedFrames.toList())
                _uiState.update {
                    it.copy(
                        selectedFrameIndex = newIndex,
                        statusNotice = "Gambar berhasil dibuat!"
                    )
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Image generation timed out", e)
                _genState.value = StudioGenerationState.Error("Pembuatan gambar melebihi batas waktu (60 detik). Silakan coba lagi.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Image generation failed", e)
                _genState.value = StudioGenerationState.Error(e.localizedMessage ?: "Gagal menghasilkan gambar.")
            }
        }
    }

    fun exportVideoReel() {
        if (isGuestMode && !GuestLimits.ALLOW_VIDEO_REEL_EXPORT_IN_GUEST) {
            _uiState.update {
                it.copy(
                    upgradePromptMessage = "Ekspor Video Reel .MP4 terkunci di Mode Tamu. Masuk dengan Google di Dashboard untuk merender dan menyimpan video."
                )
            }
            return
        }

        val framesToRender = generatedFrames.toList()
        if (framesToRender.isEmpty()) {
            _uiState.update { it.copy(statusNotice = "Buat atau pilih minimal 1 gambar terlebih dahulu sebelum ekspor video.") }
            return
        }
        val current = _uiState.value
        val persona = personas.value.firstOrNull { it.id == current.selectedPersonaId }
        val displayName = persona?.name?.takeIf { it.isNotBlank() } ?: "Luna AI"
        val tagline = persona?.tagline?.takeIf { it.isNotBlank() } ?: "Persona Motion Reel"

        viewModelScope.launch {
            _uiState.update { it.copy(isExportingVideo = true, videoExportProgress = 0f, statusNotice = null) }
            try {
                val mp4File = PortraitVideoExporter.exportPortraitReelMp4(
                    context = appContext,
                    frames = framesToRender,
                    personaName = displayName,
                    tagline = tagline,
                    motionStyle = current.motionStyle,
                    onProgress = { progress ->
                        _uiState.update { it.copy(videoExportProgress = progress) }
                    }
                )
                PortraitVideoExporter.saveVideoToGallery(
                    context = appContext,
                    mp4File = mp4File,
                    displayNamePrefix = displayName.lowercase().replace(Regex("[^a-z0-9]"), "_")
                )
                _uiState.update {
                    it.copy(
                        isExportingVideo = false,
                        videoExportProgress = 1f,
                        exportedVideoPath = mp4File.absolutePath,
                        statusNotice = "Video Reel .mp4 berhasil dirender & disimpan ke Movies/LunaAI!"
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Video export failed", e)
                _uiState.update {
                    it.copy(
                        isExportingVideo = false,
                        statusNotice = "Gagal ekspor video .mp4: ${e.localizedMessage}"
                    )
                }
            }
        }
    }

    fun playCharacterVoicePreview() {
        if (_uiState.value.isAudioPlaying) {
            audioPlayer.stop()
            _uiState.update { it.copy(isAudioPlaying = false) }
            return
        }
        val persona = personas.value.firstOrNull { it.id == _uiState.value.selectedPersonaId }
        val text = persona?.greetingMessage?.takeIf { it.isNotBlank() }
            ?: "Hai! Senang sekali akhirnya kita bisa bertemu di sini. Bagaimana menurutmu tampilan baruku?"
        val voice = persona?.voiceName ?: "Aoede"
        val style = persona?.voiceStyle ?: "warm, expressive, and affectionate"

        viewModelScope.launch {
            try {
                _uiState.update { it.copy(isAudioPlaying = true) }
                val wav = geminiAiService.synthesizeSpeech(
                    text = text,
                    voiceName = voice,
                    voiceStyle = style,
                    expressive = true
                )
                audioPlayer.playWavBytes(wav)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update { it.copy(statusNotice = e.localizedMessage) }
            } finally {
                _uiState.update { it.copy(isAudioPlaying = false) }
            }
        }
    }

    fun applySelectedAsPersonaAvatar(onAvatarApplied: (String) -> Unit) {
        val current = _uiState.value
        val frame = generatedFrames.getOrNull(current.selectedFrameIndex) ?: return
        viewModelScope.launch {
            try {
                val savedPath = PortraitVideoExporter.saveAvatarBitmapToInternal(appContext, frame)
                val persona = personas.value.firstOrNull { it.id == current.selectedPersonaId }
                if (persona != null) {
                    repository.savePersona(
                        persona.copy(avatarKey = "custom", localAvatarPath = savedPath)
                    )
                }
                _uiState.update { it.copy(statusNotice = "Avatar diterapkan ke karakter!") }
                onAvatarApplied(savedPath)
            } catch (e: Exception) {
                _uiState.update { it.copy(statusNotice = "Gagal menerapkan avatar: ${e.localizedMessage}") }
            }
        }
    }

    fun saveSelectedToGallery() {
        val frame = generatedFrames.getOrNull(_uiState.value.selectedFrameIndex) ?: return
        val persona = personas.value.firstOrNull { it.id == _uiState.value.selectedPersonaId }
        val prefix = (persona?.name ?: "persona").lowercase().replace(Regex("[^a-z0-9]"), "_")
        viewModelScope.launch {
            try {
                PortraitVideoExporter.saveBitmapToGallery(appContext, frame, prefix)
                _uiState.update { it.copy(statusNotice = "Foto tersimpan ke Galeri (Pictures/LunaAI)!") }
            } catch (e: Exception) {
                _uiState.update { it.copy(statusNotice = "Gagal menyimpan foto: ${e.localizedMessage}") }
            }
        }
    }

    fun currentSelectedBitmap(): Bitmap? =
        generatedFrames.getOrNull(_uiState.value.selectedFrameIndex)

    fun clearStatusNotice() {
        _uiState.update { it.copy(statusNotice = null) }
    }

    fun clearUpgradePrompt() {
        _uiState.update { it.copy(upgradePromptMessage = null) }
    }

    suspend fun suggestForField(fieldLabel: String, currentValue: String): List<String> {
        val current = _uiState.value
        val persona = personas.value.firstOrNull { it.id == current.selectedPersonaId }
        val contextHint = buildString {
            append("Persona Media Studio mode ${current.mode.label}, style ${current.style.label}. ")
            if (persona != null) {
                append("Character ${persona.name}: ${persona.appearanceSpec.ifBlank { persona.tagline }.take(140)}")
            }
        }
        return geminiAiService.generateFieldSuggestions(
            fieldLabel = fieldLabel,
            contextHint = contextHint,
            currentValue = currentValue
        )
    }

    override fun onCleared() {
        super.onCleared()
        audioPlayer.stop()
    }

    private fun buildPersonaPrompt(
        persona: Persona,
        style: VisualArtStyle,
        mode: StudioMediaMode
    ): String {
        val framing = when (mode) {
            StudioMediaMode.AVATAR -> "Photorealistic close-up character portrait photograph, centered face, natural lifelike expression and warm eye contact"
            StudioMediaMode.PHOTO_SCENE -> "Photorealistic upper-body candid portrait photograph in an authentic real-world scene"
            StudioMediaMode.VIDEO_REEL -> "Photorealistic cinematic vertical portrait photograph framed for smooth motion reel"
        }
        return buildString {
            append(framing)
            append(" of ")
            append(persona.name.ifBlank { "a charismatic real-life companion" })
            if (persona.tagline.isNotBlank()) {
                append(", ")
                append(persona.tagline)
            }
            if (persona.personality.isNotBlank()) {
                append(". Natural expression and vibe: ")
                append(persona.personality.take(160))
            }
            if (persona.roleplayScenario.isNotBlank() && mode != StudioMediaMode.AVATAR) {
                append(". Real-world setting: ")
                append(persona.roleplayScenario.take(200))
            } else if (persona.background.isNotBlank()) {
                append(". Realistic outfit & environment details: ")
                append(persona.background.take(160))
            }
        }
    }

    private fun buildDefaultPromptText(
        name: String,
        details: String,
        style: VisualArtStyle,
        mode: StudioMediaMode
    ): String {
        val subject = name.ifBlank { "Luna" }
        val cue = details.ifBlank { "authentic warm smile, natural evening indoor lighting, lifelike portrait photography" }
        return when (mode) {
            StudioMediaMode.AVATAR -> "Photorealistic close-up portrait photograph of $subject, $cue"
            else -> "Photorealistic candid portrait photograph of $subject, $cue"
        }
    }
}
