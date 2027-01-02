package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.ExternalProviderConfig
import com.example.data.model.GEMINI_PROVIDER_ID
import com.example.data.model.ProviderRole
import com.example.data.repository.AppSession
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.Calendar

private val Context.safetyAndMediaDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "luna_safety_media_prefs"
)

object AgeVerificationPolicy {
    const val MIN_ADULT_AGE = 18
    const val MIN_BIRTH_YEAR = 1900

    data class ValidationResult(
        val isValidAdult: Boolean,
        val computedAge: Int,
        val errorMessage: String? = null
    )

    fun calculateAgeYears(
        birthYear: Int,
        birthMonth: Int,
        birthDay: Int,
        todayYear: Int,
        todayMonth: Int,
        todayDay: Int
    ): Int {
        var age = todayYear - birthYear
        if (todayMonth < birthMonth || (todayMonth == birthMonth && todayDay < birthDay)) {
            age--
        }
        return age
    }

    fun validateBirthDate(
        birthYear: Int?,
        birthMonth: Int = 1,
        birthDay: Int = 1,
        adultConsentConfirmed: Boolean,
        calendar: Calendar = Calendar.getInstance()
    ): ValidationResult {
        val currentYear = calendar.get(Calendar.YEAR)
        val currentMonth = calendar.get(Calendar.MONTH) + 1
        val currentDay = calendar.get(Calendar.DAY_OF_MONTH)

        if (birthYear == null || birthYear < MIN_BIRTH_YEAR || birthYear > currentYear) {
            return ValidationResult(
                isValidAdult = false,
                computedAge = 0,
                errorMessage = "Masukkan tahun lahir valid ($MIN_BIRTH_YEAR–$currentYear)."
            )
        }
        if (birthMonth !in 1..12) {
            return ValidationResult(
                isValidAdult = false,
                computedAge = 0,
                errorMessage = "Bulan lahir harus antara 1 sampai 12."
            )
        }
        if (birthDay !in 1..31) {
            return ValidationResult(
                isValidAdult = false,
                computedAge = 0,
                errorMessage = "Tanggal lahir harus antara 1 sampai 31."
            )
        }

        val age = calculateAgeYears(
            birthYear = birthYear,
            birthMonth = birthMonth,
            birthDay = birthDay,
            todayYear = currentYear,
            todayMonth = currentMonth,
            todayDay = currentDay
        )

        if (age < MIN_ADULT_AGE) {
            return ValidationResult(
                isValidAdult = false,
                computedAge = age.coerceAtLeast(0),
                errorMessage = "Akses ditolak: Usia Anda terhitung $age tahun. Fitur Unfiltered / NSFW hanya untuk 18+."
            )
        }
        if (!adultConsentConfirmed) {
            return ValidationResult(
                isValidAdult = false,
                computedAge = age,
                errorMessage = "Centang pernyataan persetujuan 18+ terlebih dahulu."
            )
        }
        return ValidationResult(isValidAdult = true, computedAge = age)
    }
}

enum class MediaRouteMode(val displayName: String, val description: String) {
    AUTO_FOLLOW_ACTIVE(
        "Ikuti Provider Aktif",
        "Otomatis memakai provider aktif (BYOK eksternal jika dipilih, atau Gemini bawaan)"
    ),
    BUILTIN_GEMINI(
        "Google Gemini (Built-in)",
        "Selalu arahkan ke modul bawaan Google Gemini (identik dengan atau tanpa akun)"
    ),
    EXTERNAL_BYOK(
        "Provider Eksternal BYOK",
        "Gunakan endpoint OpenAI-compatible pilihan Anda (fallback ke Gemini bila diaktifkan)"
    );

    companion object {
        fun fromRaw(raw: String?): MediaRouteMode =
            entries.firstOrNull { it.name == raw } ?: AUTO_FOLLOW_ACTIVE
    }
}

data class MediaRoutingConfig(
    val voiceRouteMode: MediaRouteMode = MediaRouteMode.AUTO_FOLLOW_ACTIVE,
    val voiceProviderId: String = "",
    val voiceExternalModel: String = "tts-1",
    val voiceExternalVoice: String = "nova",
    val imageRouteMode: MediaRouteMode = MediaRouteMode.AUTO_FOLLOW_ACTIVE,
    val imageProviderId: String = "",
    val imageExternalModel: String = "gpt-image-1",
    val imageUseProWhenGoogleSignedIn: Boolean = false,
    val videoRouteMode: MediaRouteMode = MediaRouteMode.AUTO_FOLLOW_ACTIVE,
    val videoProviderId: String = "",
    val videoExternalModel: String = "sora-2",
    val respectGoogleAccountLimits: Boolean = false,
    val fallbackToGeminiOnExternalError: Boolean = true
)

enum class CharacterMemoryMode(
    val displayName: String,
    val shortLabel: String,
    val description: String
) {
    CENTRALIZED(
        "Memori Terpusat",
        "Terpusat",
        "Semua karakter berbagi ringkasan memori dan konteks lintas percakapan."
    ),
    INDIVIDUAL(
        "Memori Individual Karakter",
        "Individual",
        "Setiap karakter hanya menyimpan dan memakai memori percakapannya sendiri."
    );

    companion object {
        fun fromRaw(raw: String?): CharacterMemoryMode =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: INDIVIDUAL
    }
}

data class SafetyAndMediaState(
    val isAge18Verified: Boolean = false,
    val verifiedBirthYear: Int? = null,
    val verifiedBirthMonth: Int? = null,
    val verifiedBirthDay: Int? = null,
    val ageVerifiedAtMs: Long? = null,
    val isUnfilteredEnabled: Boolean = false,
    val isNsfwEnabled: Boolean = false,
    val mediaRouting: MediaRoutingConfig = MediaRoutingConfig(),
    val memoryMode: CharacterMemoryMode = CharacterMemoryMode.INDIVIDUAL
) {
    val isCentralizedMemoryActive: Boolean
        get() = memoryMode == CharacterMemoryMode.CENTRALIZED

    val isIndividualMemoryActive: Boolean
        get() = memoryMode == CharacterMemoryMode.INDIVIDUAL

    val isEffectiveUnfilteredActive: Boolean
        get() = isAge18Verified && isUnfilteredEnabled

    val isEffectiveNsfwActive: Boolean
        get() = isAge18Verified && isNsfwEnabled

    val isEffectiveAnyAdultActive: Boolean
        get() = isEffectiveUnfilteredActive || isEffectiveNsfwActive

    val isNsfwUnfilteredEnabled: Boolean
        get() = isUnfilteredEnabled || isNsfwEnabled
}

enum class ResolvedEngineType {
    BUILTIN_GEMINI,
    EXTERNAL_BYOK
}

data class ResolvedMediaRoute(
    val engineType: ResolvedEngineType,
    val provider: ExternalProviderConfig?,
    val effectiveModelId: String,
    val accountStatusLabel: String,
    val routeSummary: String,
    val lockedReason: String? = null,
    val fallbackAllowed: Boolean = true
) {
    val isAllowed: Boolean get() = lockedReason == null
}

object MediaRoutingResolver {

    fun resolveVoiceRoute(
        config: MediaRoutingConfig,
        session: AppSession,
        activeProviderId: String,
        providers: List<ExternalProviderConfig>
    ): ResolvedMediaRoute {
        val accountLabel = accountStatusText(session)
        val extProvider = pickExternalProvider(
            explicitId = config.voiceProviderId,
            activeProviderId = activeProviderId,
            providers = providers,
            preferredRole = ProviderRole.TTS
        )
        val useExternal = when (config.voiceRouteMode) {
            MediaRouteMode.EXTERNAL_BYOK -> extProvider != null
            MediaRouteMode.BUILTIN_GEMINI -> false
            MediaRouteMode.AUTO_FOLLOW_ACTIVE -> {
                val roleDedicated = providers.firstOrNull { !it.isBuiltInGemini && it.roleEnum() == ProviderRole.TTS }
                if (roleDedicated != null) true
                else {
                    val active = providers.firstOrNull { it.id == activeProviderId }
                    active != null && !active.isBuiltInGemini
                }
            }
        }

        return if (useExternal && extProvider != null) {
            val ttsModel = if (extProvider.roleEnum() == ProviderRole.TTS && extProvider.modelId.isNotBlank()) {
                extProvider.modelId
            } else {
                config.voiceExternalModel.ifBlank { "tts-1" }
            }
            ResolvedMediaRoute(
                engineType = ResolvedEngineType.EXTERNAL_BYOK,
                provider = extProvider,
                effectiveModelId = ttsModel,
                accountStatusLabel = accountLabel,
                routeSummary = "${extProvider.name} (/audio/speech · $ttsModel)",
                fallbackAllowed = config.fallbackToGeminiOnExternalError
            )
        } else {
            val geminiModel = "gemini-2.5-flash"
            val note = if (config.voiceRouteMode == MediaRouteMode.EXTERNAL_BYOK && extProvider == null) {
                "Provider eksternal belum ada — gunakan Android TTS / Gemini"
            } else {
                "Suara Bawaan (Gemini TTS / Android TTS)"
            }
            ResolvedMediaRoute(
                engineType = ResolvedEngineType.BUILTIN_GEMINI,
                provider = ProviderVaultRepository.builtInGeminiProvider,
                effectiveModelId = geminiModel,
                accountStatusLabel = accountLabel,
                routeSummary = note,
                fallbackAllowed = false
            )
        }
    }

    fun resolveImageRoute(
        config: MediaRoutingConfig,
        session: AppSession,
        activeProviderId: String,
        providers: List<ExternalProviderConfig>,
        studioEngineOverrideId: String? = null
    ): ResolvedMediaRoute {
        val accountLabel = accountStatusText(session)
        val extProvider = when {
            !studioEngineOverrideId.isNullOrBlank() &&
                studioEngineOverrideId != "gemini_nano_banana" &&
                studioEngineOverrideId != "gemini_3_pro_image" -> {
                providers.firstOrNull { it.id == studioEngineOverrideId && !it.isBuiltInGemini }
            }
            else -> pickExternalProvider(
                explicitId = config.imageProviderId,
                activeProviderId = activeProviderId,
                providers = providers,
                preferredRole = ProviderRole.IMAGE
            )
        }

        val useExternal = when {
            studioEngineOverrideId == "gemini_nano_banana" || studioEngineOverrideId == "gemini_3_pro_image" -> false
            !studioEngineOverrideId.isNullOrBlank() && extProvider != null -> true
            config.imageRouteMode == MediaRouteMode.EXTERNAL_BYOK -> extProvider != null
            config.imageRouteMode == MediaRouteMode.BUILTIN_GEMINI -> false
            else -> {
                val roleDedicated = providers.firstOrNull { !it.isBuiltInGemini && it.roleEnum() == ProviderRole.IMAGE }
                if (roleDedicated != null) true
                else {
                    val active = providers.firstOrNull { it.id == activeProviderId }
                    active != null && !active.isBuiltInGemini
                }
            }
        }

        return if (useExternal && extProvider != null) {
            val imgModel = if (extProvider.roleEnum() == ProviderRole.IMAGE && extProvider.modelId.isNotBlank()) {
                extProvider.modelId
            } else {
                config.imageExternalModel.ifBlank { "gpt-image-1" }
            }
            ResolvedMediaRoute(
                engineType = ResolvedEngineType.EXTERNAL_BYOK,
                provider = extProvider,
                effectiveModelId = imgModel,
                accountStatusLabel = accountLabel,
                routeSummary = "${extProvider.name} (/images/generations · $imgModel)",
                fallbackAllowed = config.fallbackToGeminiOnExternalError
            )
        } else {
            val modelId = "gemini-2.5-flash"
            ResolvedMediaRoute(
                engineType = ResolvedEngineType.BUILTIN_GEMINI,
                provider = ProviderVaultRepository.builtInGeminiProvider,
                effectiveModelId = modelId,
                accountStatusLabel = accountLabel,
                routeSummary = "Google Gemini Image ($modelId)",
                lockedReason = null,
                fallbackAllowed = false
            )
        }
    }

    fun resolveVideoRoute(
        config: MediaRoutingConfig,
        session: AppSession,
        activeProviderId: String,
        providers: List<ExternalProviderConfig>
    ): ResolvedMediaRoute {
        val accountLabel = accountStatusText(session)
        val extProvider = pickExternalProvider(
            explicitId = config.videoProviderId,
            activeProviderId = activeProviderId,
            providers = providers,
            preferredRole = ProviderRole.VIDEO
        )
        val useExternal = when (config.videoRouteMode) {
            MediaRouteMode.EXTERNAL_BYOK -> extProvider != null
            MediaRouteMode.BUILTIN_GEMINI -> false
            MediaRouteMode.AUTO_FOLLOW_ACTIVE -> {
                val roleDedicated = providers.firstOrNull { !it.isBuiltInGemini && it.roleEnum() == ProviderRole.VIDEO }
                if (roleDedicated != null) true
                else {
                    val active = providers.firstOrNull { it.id == activeProviderId }
                    active != null && !active.isBuiltInGemini
                }
            }
        }

        return if (useExternal && extProvider != null) {
            val vidModel = if (extProvider.roleEnum() == ProviderRole.VIDEO && extProvider.modelId.isNotBlank()) {
                extProvider.modelId
            } else {
                config.videoExternalModel.ifBlank { "sora-2" }
            }
            ResolvedMediaRoute(
                engineType = ResolvedEngineType.EXTERNAL_BYOK,
                provider = extProvider,
                effectiveModelId = vidModel,
                accountStatusLabel = accountLabel,
                routeSummary = "${extProvider.name} (/videos/generations + Reel H.264 · $vidModel)",
                lockedReason = null,
                fallbackAllowed = config.fallbackToGeminiOnExternalError
            )
        } else {
            ResolvedMediaRoute(
                engineType = ResolvedEngineType.BUILTIN_GEMINI,
                provider = ProviderVaultRepository.builtInGeminiProvider,
                effectiveModelId = "gemini-keyframe-reel-h264",
                accountStatusLabel = accountLabel,
                routeSummary = "Gemini Keyframes + Renderer .MP4 Lokal",
                lockedReason = null,
                fallbackAllowed = false
            )
        }
    }

    fun mapPersonaVoiceToOpenAi(geminiVoiceName: String, customVoiceOverride: String): String {
        val override = customVoiceOverride.trim()
        if (override.isNotBlank()) return override
        return when (geminiVoiceName.lowercase()) {
            "aoede" -> "nova"
            "achernar" -> "shimmer"
            "autonoe", "kore" -> "alloy"
            "despina", "gacrux" -> "sage"
            "puck" -> "echo"
            "charon" -> "onyx"
            else -> "nova"
        }
    }

    private fun pickExternalProvider(
        explicitId: String,
        activeProviderId: String,
        providers: List<ExternalProviderConfig>,
        preferredRole: ProviderRole? = null
    ): ExternalProviderConfig? {
        if (explicitId.isNotBlank() && explicitId != GEMINI_PROVIDER_ID) {
            providers.firstOrNull { it.id == explicitId && !it.isBuiltInGemini }?.let { return it }
        }
        if (preferredRole != null) {
            providers.firstOrNull { !it.isBuiltInGemini && it.roleEnum() == preferredRole }?.let { return it }
        }
        if (activeProviderId != GEMINI_PROVIDER_ID) {
            providers.firstOrNull { it.id == activeProviderId && !it.isBuiltInGemini }?.let { return it }
        }
        return providers.firstOrNull { !it.isBuiltInGemini }
    }

    private fun accountStatusText(session: AppSession): String = when (session) {
        is AppSession.Guest -> "Akses Penuh (Tanpa Akun · Lokal)"
        is AppSession.Authenticated -> "Akses Penuh (Cloud · ${session.email ?: session.displayName ?: "Terhubung"})"
    }
}

class UserSafetyAndMediaPreferences(context: Context) {
    private val appContext = context.applicationContext

    private object Keys {
        val ageVerified = booleanPreferencesKey("age_18_verified")
        val birthYear = intPreferencesKey("verified_birth_year")
        val birthMonth = intPreferencesKey("verified_birth_month")
        val birthDay = intPreferencesKey("verified_birth_day")
        val verifiedAtMs = longPreferencesKey("age_verified_at_ms")
        val unfilteredEnabled = booleanPreferencesKey("unfiltered_mode_enabled")
        val nsfwEnabled = booleanPreferencesKey("nsfw_unfiltered_enabled")

        val voiceMode = stringPreferencesKey("media_voice_route_mode")
        val voiceProviderId = stringPreferencesKey("media_voice_provider_id")
        val voiceExternalModel = stringPreferencesKey("media_voice_external_model")
        val voiceExternalVoice = stringPreferencesKey("media_voice_external_voice")

        val imageMode = stringPreferencesKey("media_image_route_mode")
        val imageProviderId = stringPreferencesKey("media_image_provider_id")
        val imageExternalModel = stringPreferencesKey("media_image_external_model")
        val imageUseProGoogle = booleanPreferencesKey("media_image_use_pro_google")

        val videoMode = stringPreferencesKey("media_video_route_mode")
        val videoProviderId = stringPreferencesKey("media_video_provider_id")
        val videoExternalModel = stringPreferencesKey("media_video_external_model")

        val respectGoogleLimits = booleanPreferencesKey("media_respect_google_limits")
        val fallbackOnError = booleanPreferencesKey("media_fallback_gemini_on_error")
        val characterMemoryMode = stringPreferencesKey("character_memory_mode")
    }

    val stateFlow: Flow<SafetyAndMediaState> = appContext.safetyAndMediaDataStore.data.map { prefs ->
        val ageOk = prefs[Keys.ageVerified] ?: false
        val rawNsfw = prefs[Keys.nsfwEnabled] ?: false
        val rawUnfiltered = prefs[Keys.unfilteredEnabled] ?: rawNsfw
        SafetyAndMediaState(
            isAge18Verified = ageOk,
            verifiedBirthYear = prefs[Keys.birthYear],
            verifiedBirthMonth = prefs[Keys.birthMonth],
            verifiedBirthDay = prefs[Keys.birthDay],
            ageVerifiedAtMs = prefs[Keys.verifiedAtMs],
            isUnfilteredEnabled = ageOk && rawUnfiltered,
            isNsfwEnabled = ageOk && rawNsfw,
            mediaRouting = MediaRoutingConfig(
                voiceRouteMode = MediaRouteMode.fromRaw(prefs[Keys.voiceMode]),
                voiceProviderId = prefs[Keys.voiceProviderId] ?: "",
                voiceExternalModel = prefs[Keys.voiceExternalModel] ?: "tts-1",
                voiceExternalVoice = prefs[Keys.voiceExternalVoice] ?: "nova",
                imageRouteMode = MediaRouteMode.fromRaw(prefs[Keys.imageMode]),
                imageProviderId = prefs[Keys.imageProviderId] ?: "",
                imageExternalModel = prefs[Keys.imageExternalModel] ?: "gpt-image-1",
                imageUseProWhenGoogleSignedIn = prefs[Keys.imageUseProGoogle] ?: false,
                videoRouteMode = MediaRouteMode.fromRaw(prefs[Keys.videoMode]),
                videoProviderId = prefs[Keys.videoProviderId] ?: "",
                videoExternalModel = prefs[Keys.videoExternalModel] ?: "sora-2",
                respectGoogleAccountLimits = false,
                fallbackToGeminiOnExternalError = prefs[Keys.fallbackOnError] ?: true
            ),
            memoryMode = CharacterMemoryMode.fromRaw(prefs[Keys.characterMemoryMode])
        )
    }

    suspend fun setCharacterMemoryMode(mode: CharacterMemoryMode) {
        appContext.safetyAndMediaDataStore.edit { prefs ->
            prefs[Keys.characterMemoryMode] = mode.name
        }
    }

    /** When centralized is enabled, individual is automatically disabled (and vice versa). */
    suspend fun setCentralizedMemoryEnabled(enabled: Boolean) {
        setCharacterMemoryMode(if (enabled) CharacterMemoryMode.CENTRALIZED else CharacterMemoryMode.INDIVIDUAL)
    }

    /** When individual is enabled, centralized is automatically disabled (and vice versa). */
    suspend fun setIndividualMemoryEnabled(enabled: Boolean) {
        setCharacterMemoryMode(if (enabled) CharacterMemoryMode.INDIVIDUAL else CharacterMemoryMode.CENTRALIZED)
    }

    suspend fun verifyAdultAge(
        birthYear: Int,
        birthMonth: Int,
        birthDay: Int,
        adultConsentConfirmed: Boolean,
        enableUnfilteredImmediately: Boolean = true,
        enableNsfwImmediately: Boolean = true
    ): AgeVerificationPolicy.ValidationResult {
        val validation = AgeVerificationPolicy.validateBirthDate(
            birthYear = birthYear,
            birthMonth = birthMonth,
            birthDay = birthDay,
            adultConsentConfirmed = adultConsentConfirmed
        )
        if (!validation.isValidAdult) return validation

        appContext.safetyAndMediaDataStore.edit { prefs ->
            prefs[Keys.ageVerified] = true
            prefs[Keys.birthYear] = birthYear
            prefs[Keys.birthMonth] = birthMonth
            prefs[Keys.birthDay] = birthDay
            prefs[Keys.verifiedAtMs] = System.currentTimeMillis()
            if (enableUnfilteredImmediately) {
                prefs[Keys.unfilteredEnabled] = true
            }
            if (enableNsfwImmediately) {
                prefs[Keys.nsfwEnabled] = true
            }
        }
        return validation
    }

    suspend fun setUnfilteredEnabled(enabled: Boolean): Boolean {
        var applied = false
        appContext.safetyAndMediaDataStore.edit { prefs ->
            val verified = prefs[Keys.ageVerified] ?: false
            if (enabled && !verified) {
                applied = false
            } else {
                prefs[Keys.unfilteredEnabled] = enabled
                applied = true
            }
        }
        return applied
    }

    suspend fun setNsfwEnabled(enabled: Boolean): Boolean {
        var applied = false
        appContext.safetyAndMediaDataStore.edit { prefs ->
            val verified = prefs[Keys.ageVerified] ?: false
            if (enabled && !verified) {
                applied = false
            } else {
                prefs[Keys.nsfwEnabled] = enabled
                applied = true
            }
        }
        return applied
    }

    suspend fun setNsfwUnfilteredEnabled(enabled: Boolean): Boolean {
        var applied = false
        appContext.safetyAndMediaDataStore.edit { prefs ->
            val verified = prefs[Keys.ageVerified] ?: false
            if (enabled && !verified) {
                applied = false
            } else {
                prefs[Keys.unfilteredEnabled] = enabled
                prefs[Keys.nsfwEnabled] = enabled
                applied = true
            }
        }
        return applied
    }

    suspend fun revokeAgeVerification() {
        appContext.safetyAndMediaDataStore.edit { prefs ->
            prefs[Keys.ageVerified] = false
            prefs[Keys.unfilteredEnabled] = false
            prefs[Keys.nsfwEnabled] = false
            prefs.remove(Keys.birthYear)
            prefs.remove(Keys.birthMonth)
            prefs.remove(Keys.birthDay)
            prefs.remove(Keys.verifiedAtMs)
        }
    }

    suspend fun updateMediaRouting(transform: (MediaRoutingConfig) -> MediaRoutingConfig) {
        appContext.safetyAndMediaDataStore.edit { prefs ->
            val current = MediaRoutingConfig(
                voiceRouteMode = MediaRouteMode.fromRaw(prefs[Keys.voiceMode]),
                voiceProviderId = prefs[Keys.voiceProviderId] ?: "",
                voiceExternalModel = prefs[Keys.voiceExternalModel] ?: "tts-1",
                voiceExternalVoice = prefs[Keys.voiceExternalVoice] ?: "nova",
                imageRouteMode = MediaRouteMode.fromRaw(prefs[Keys.imageMode]),
                imageProviderId = prefs[Keys.imageProviderId] ?: "",
                imageExternalModel = prefs[Keys.imageExternalModel] ?: "gpt-image-1",
                imageUseProWhenGoogleSignedIn = prefs[Keys.imageUseProGoogle] ?: false,
                videoRouteMode = MediaRouteMode.fromRaw(prefs[Keys.videoMode]),
                videoProviderId = prefs[Keys.videoProviderId] ?: "",
                videoExternalModel = prefs[Keys.videoExternalModel] ?: "sora-2",
                respectGoogleAccountLimits = false,
                fallbackToGeminiOnExternalError = prefs[Keys.fallbackOnError] ?: true
            )
            val updated = transform(current)
            prefs[Keys.voiceMode] = updated.voiceRouteMode.name
            prefs[Keys.voiceProviderId] = updated.voiceProviderId
            prefs[Keys.voiceExternalModel] = updated.voiceExternalModel.ifBlank { "tts-1" }
            prefs[Keys.voiceExternalVoice] = updated.voiceExternalVoice.ifBlank { "nova" }

            prefs[Keys.imageMode] = updated.imageRouteMode.name
            prefs[Keys.imageProviderId] = updated.imageProviderId
            prefs[Keys.imageExternalModel] = updated.imageExternalModel.ifBlank { "gpt-image-1" }
            prefs[Keys.imageUseProGoogle] = false

            prefs[Keys.videoMode] = updated.videoRouteMode.name
            prefs[Keys.videoProviderId] = updated.videoProviderId
            prefs[Keys.videoExternalModel] = updated.videoExternalModel.ifBlank { "sora-2" }

            prefs[Keys.respectGoogleLimits] = false
            prefs[Keys.fallbackOnError] = updated.fallbackToGeminiOnExternalError
        }
    }
}
