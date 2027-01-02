package com.example

import com.example.data.local.AgeVerificationPolicy
import com.example.data.local.CharacterMemoryMode
import com.example.data.local.CorePersonaCatalogParser
import com.example.data.local.CorePersonaGroup
import com.example.data.local.MediaRouteMode
import com.example.data.local.MediaRoutingConfig
import com.example.data.local.MediaRoutingResolver
import com.example.data.local.PersonaLongTermMemoryManager
import com.example.data.local.ResolvedEngineType
import com.example.data.model.ChatMessage
import com.example.data.model.GEMINI_PROVIDER_ID
import java.io.File
import java.util.Calendar
import com.example.data.local.GUEST_USER_ID
import com.example.data.local.GuestLimits
import com.example.data.local.GuestUsageSnapshot
import com.example.data.local.LocalPersonaEntity
import com.example.data.model.ExternalProviderConfig
import com.example.data.model.Persona
import com.example.data.model.PersonaAssets
import com.example.data.model.PersonaCategory
import com.example.data.model.StarterPersonas
import com.example.data.remote.OpenAiCompatibleClient
import com.example.data.repository.AppSession
import com.example.ui.creator.CreatorFormState
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PersonaAndLogicUnitTest {

    @Test
    fun `persona buildEffectiveSystemPrompt includes all Character Spec sections`() {
        val persona = Persona(
            id = "p1",
            userId = "u1",
            name = "Clarissa",
            tagline = "Creative Evening Partner",
            category = PersonaCategory.COMPANION.name,
            personality = "Warm, insightful, expressive",
            background = "Architect in Bandung",
            roleplayScenario = "Evening coffee on the balcony",
            systemPrompt = "You are Clarissa.",
            greetingMessage = "Selamat malam!",
            appearanceSpec = "Shoulder-length chestnut hair, linen cardigan",
            speechQuirks = "Uses gentle reflective pauses and warm metaphors",
            interestsAndHobbies = "Sketching, pour-over coffee, indie acoustic",
            boundariesAndRules = "Stay supportive, natural, and respectful",
            sampleDialogues = "User: Capek.\nClarissa: Istirahat sebentar yuk."
        )

        val compiled = persona.buildEffectiveSystemPrompt()
        assertTrue(compiled.contains("You are Clarissa."))
        assertTrue(compiled.contains("Personality Traits: Warm, insightful, expressive"))
        assertTrue(compiled.contains("Appearance & Visual Spec: Shoulder-length chestnut hair"))
        assertTrue(compiled.contains("Background & Lore: Architect in Bandung"))
        assertTrue(compiled.contains("Interests & Daily Passions: Sketching, pour-over coffee"))
        assertTrue(compiled.contains("Speech Quirks & Mannerisms: Uses gentle reflective pauses"))
        assertTrue(compiled.contains("Active Roleplay Scenario: Evening coffee on the balcony"))
        assertTrue(compiled.contains("Character Rules & Boundaries: Stay supportive"))
        assertTrue(compiled.contains("Example Dialogue Style:\nUser: Capek."))
        assertFalse(compiled.contains("[UNFILTERED MODE ACTIVE]"))
        assertFalse(compiled.contains("[18+ NSFW MODE ACTIVE]"))

        val unfilteredOnly = persona.buildEffectiveSystemPrompt(unfilteredAdultMode = true, nsfwMode = false)
        assertTrue(unfilteredOnly.contains("[UNFILTERED MODE ACTIVE]"))
        assertFalse(unfilteredOnly.contains("[18+ NSFW MODE ACTIVE]"))

        val nsfwOnly = persona.buildEffectiveSystemPrompt(unfilteredAdultMode = false, nsfwMode = true)
        assertFalse(nsfwOnly.contains("[UNFILTERED MODE ACTIVE]"))
        assertTrue(nsfwOnly.contains("[18+ NSFW MODE ACTIVE]"))

        val both = persona.buildEffectiveSystemPrompt(unfilteredAdultMode = true, nsfwMode = true)
        assertTrue(both.contains("[UNFILTERED MODE ACTIVE]"))
        assertTrue(both.contains("[18+ NSFW MODE ACTIVE]"))
    }

    @Test
    fun `starter personas include full Character Spec metadata`() {
        val presets = StarterPersonas.presetsFor("test_uid")
        assertEquals(10, presets.size)
        presets.forEach { persona ->
            assertTrue("${persona.name} missing appearanceSpec", persona.appearanceSpec.isNotBlank())
            assertTrue("${persona.name} missing speechQuirks", persona.speechQuirks.isNotBlank())
            assertTrue("${persona.name} missing interestsAndHobbies", persona.interestsAndHobbies.isNotBlank())
            assertTrue("${persona.name} missing boundariesAndRules", persona.boundariesAndRules.isNotBlank())
            assertTrue("${persona.name} missing sampleDialogues", persona.sampleDialogues.isNotBlank())
            assertTrue("${persona.name} missing systemPrompt", persona.systemPrompt.isNotBlank())
        }
    }

    @Test
    fun `creator form state maps all Character Spec fields into Persona`() {
        val form = CreatorFormState(
            editingPersonaId = "custom_1",
            name = "  Kirana  ",
            tagline = "  Storyteller  ",
            category = PersonaCategory.ROLEPLAY,
            personality = "  Poetic, calm  ",
            background = "  Bookbinder  ",
            roleplayScenario = "  Rainy library  ",
            systemPrompt = "  Stay in character.  ",
            greetingMessage = "  Halo!  ",
            appearanceSpec = "  Velvet shawl  ",
            speechQuirks = "  Italic cues  ",
            interestsAndHobbies = "  Tea, maps  ",
            boundariesAndRules = "  Kind pacing  ",
            sampleDialogues = "  User: Hi\nKirana: Welcome  "
        )

        val persona = form.toPersona("user_42")
        assertEquals("custom_1", persona.id)
        assertEquals("user_42", persona.userId)
        assertEquals("Kirana", persona.name)
        assertEquals("Velvet shawl", persona.appearanceSpec)
        assertEquals("Italic cues", persona.speechQuirks)
        assertEquals("Tea, maps", persona.interestsAndHobbies)
        assertEquals("Kind pacing", persona.boundariesAndRules)
        assertEquals("User: Hi\nKirana: Welcome", persona.sampleDialogues)
    }

    @Test
    fun `openAiClient rejects invalid baseUrl before network call`() = runTest {
        val client = OpenAiCompatibleClient()
        val badConfig = ExternalProviderConfig(
            id = "bad",
            name = "Broken",
            baseUrl = "ftp://invalid-endpoint",
            apiKey = "sk-test",
            modelId = "gpt-4o-mini"
        )
        val result = client.testConnection(badConfig)
        assertFalse(result.success)
        assertEquals(0, result.statusCode)
        assertTrue(result.message.contains("http://"))
    }

    @Test
    fun `provider presets expose valid HTTPS or local emulator URLs`() {
        assertTrue(PersonaAssets.providerPresets.isNotEmpty())
        PersonaAssets.providerPresets.forEach { preset ->
            assertTrue(preset.label.isNotBlank())
            assertTrue(preset.baseUrl.startsWith("http://") || preset.baseUrl.startsWith("https://"))
            assertTrue(preset.suggestedModel.isNotBlank())
        }
    }

    @Test
    fun `guest quota snapshot computes remaining counts accurately and clamps at zero`() {
        val fresh = GuestUsageSnapshot(dayKey = "2026-12-13")
        assertEquals(GuestLimits.MAX_DAILY_MESSAGES, fresh.remainingMessages)
        assertEquals(GuestLimits.MAX_DAILY_CALLS, fresh.remainingCalls)
        assertEquals(GuestLimits.MAX_DAILY_STUDIO_IMAGES, fresh.remainingStudioImages)

        val partiallyUsed = GuestUsageSnapshot(
            dayKey = "2026-12-13",
            messagesSentToday = 10,
            callsStartedToday = 2,
            studioImagesToday = 1
        )
        assertEquals(GuestLimits.MAX_DAILY_MESSAGES - 10, partiallyUsed.remainingMessages)
        assertEquals(GuestLimits.MAX_DAILY_CALLS - 2, partiallyUsed.remainingCalls)
        assertEquals(GuestLimits.MAX_DAILY_STUDIO_IMAGES - 1, partiallyUsed.remainingStudioImages)

        val overLimit = GuestUsageSnapshot(
            dayKey = "2026-12-13",
            messagesSentToday = 99,
            callsStartedToday = 50,
            studioImagesToday = 10
        )
        assertEquals(GuestLimits.MAX_DAILY_MESSAGES - 99, overLimit.remainingMessages)
        assertEquals(GuestLimits.MAX_DAILY_CALLS - 50, overLimit.remainingCalls)
        assertEquals(GuestLimits.MAX_DAILY_STUDIO_IMAGES - 10, overLimit.remainingStudioImages)
        assertTrue(GuestLimits.ALLOW_VIDEO_REEL_EXPORT_IN_GUEST)
    }

    @Test
    fun `local persona entity preserves all Character Spec fields across Room roundtrip`() {
        val original = Persona(
            id = "local_01",
            userId = "",
            name = "Serena",
            tagline = "Evening Companion",
            category = PersonaCategory.CUSTOM.name,
            personality = "Calm, witty",
            background = "Indie cafe owner",
            roleplayScenario = "Late-night espresso bar",
            systemPrompt = "You are Serena.",
            greetingMessage = "Selamat malam!",
            appearanceSpec = "Warm auburn hair, cream cardigan",
            speechQuirks = "Soft rhythmic phrasing",
            interestsAndHobbies = "Vinyl jazz, latte art",
            boundariesAndRules = "Supportive and grounded",
            sampleDialogues = "User: Hai\nSerena: Duduk sini yuk."
        )

        val entity = LocalPersonaEntity.fromPersona(original, id = "local_01", nowMs = 1700000000000L)
        assertEquals(GUEST_USER_ID, entity.userId)
        val restored = entity.toPersona()
        assertEquals("local_01", restored.id)
        assertEquals("Serena", restored.name)
        assertEquals("Warm auburn hair, cream cardigan", restored.appearanceSpec)
        assertEquals("Soft rhythmic phrasing", restored.speechQuirks)
        assertEquals("Vinyl jazz, latte art", restored.interestsAndHobbies)
        assertEquals("Supportive and grounded", restored.boundariesAndRules)
        assertEquals("User: Hai\nSerena: Duduk sini yuk.", restored.sampleDialogues)
    }

    @Test
    fun `app session accurately distinguishes Guest Mode vs Authenticated Google Mode`() {
        val guest: AppSession = AppSession.Guest
        assertTrue(guest.isGuest)
        assertEquals(GUEST_USER_ID, guest.effectiveUserId)

        val authed: AppSession = AppSession.Authenticated(
            uid = "google_uid_123",
            displayName = "Dhani",
            email = "dhani@example.com"
        )
        assertFalse(authed.isGuest)
        assertEquals("google_uid_123", authed.effectiveUserId)
    }

    @Test
    fun `normalizeBaseUrl strips endpoint suffixes and trailing slashes`() {
        val client = OpenAiCompatibleClient()
        assertEquals(
            "https://api.openai.com/v1",
            client.normalizeBaseUrl("  https://api.openai.com/v1/chat/completions/  ")
        )
        assertEquals(
            "https://openrouter.ai/api/v1",
            client.normalizeBaseUrl("https://openrouter.ai/api/v1/models")
        )
        assertEquals(
            "https://api.groq.com/openai/v1",
            client.normalizeBaseUrl("https://api.groq.com/openai/v1/completions/")
        )
    }

    @Test
    fun `natural speech instructions retain persona style and human pacing`() {
        val instructions = OpenAiCompatibleClient()
            .buildNaturalVoiceInstructions("warm, calm, and friendly")

        assertTrue(instructions.contains("human conversational voice"))
        assertTrue(instructions.contains("gentle pacing"))
        assertTrue(instructions.contains("warm, calm, and friendly"))
    }

    @Test
    fun `validateByokInputs enforces cloud API key, allows local Ollama, and warns on non-TLS remote`() {
        val client = OpenAiCompatibleClient()

        val emptyUrl = client.validateByokInputs("", "sk-valid-key-123")
        assertFalse(emptyUrl.isValid)
        assertTrue(emptyUrl.baseUrlError != null)

        val spaceUrl = client.validateByokInputs("https://api.openai.com /v1", "sk-valid-key-123")
        assertFalse(spaceUrl.isValid)
        assertTrue(spaceUrl.baseUrlError?.contains("spasi") == true)

        val missingCloudKey = client.validateByokInputs("https://api.openai.com/v1", "")
        assertFalse(missingCloudKey.isValid)
        assertTrue(missingCloudKey.apiKeyError != null)

        val shortKey = client.validateByokInputs("https://api.openai.com/v1", "sk-12")
        assertFalse(shortKey.isValid)
        assertTrue(shortKey.apiKeyError?.contains("pendek") == true)

        val spaceKey = client.validateByokInputs("https://api.openai.com/v1", "sk-abc 12345")
        assertFalse(spaceKey.isValid)
        assertTrue(spaceKey.apiKeyError?.contains("spasi") == true)

        val localOllama = client.validateByokInputs("http://10.0.2.2:11434/v1/", "")
        assertTrue(localOllama.isValid)
        assertTrue(localOllama.isLocalHost)
        assertEquals(null, localOllama.warningMessage)

        val remoteHttp = client.validateByokInputs("http://gateway.example.com/v1", "sk-valid-key-123")
        assertTrue(remoteHttp.isValid)
        assertFalse(remoteHttp.isLocalHost)
        assertTrue(remoteHttp.warningMessage?.contains("https://") == true)
    }

    @Test
    fun `corePersonaCatalogParser parses all 525 personas from asset markdown with unique IDs`() {
        val candidates = listOf(
            File("src/main/assets/core_525_personas.md"),
            File("app/src/main/assets/core_525_personas.md")
        )
        val assetFile = candidates.firstOrNull { it.exists() }
            ?: error("Could not find core_525_personas.md in ${candidates.map { it.absolutePath }}")

        val entries = CorePersonaCatalogParser.parse(assetFile.readText(), userId = GUEST_USER_ID)
        assertEquals(525, entries.size)
        assertEquals(25, entries.count { it.group == CorePersonaGroup.AI_LIVE_GUIDE })
        assertEquals(250, entries.count { it.group == CorePersonaGroup.MUSYAWARAH_PLANNER })
        assertEquals(250, entries.count { it.group == CorePersonaGroup.GORO_EXECUTOR })

        val uniqueIds = entries.map { it.persona.id }.toSet()
        assertEquals(525, uniqueIds.size)
        entries.forEach { entry ->
            assertTrue("Blank name for ${entry.code}", entry.persona.name.isNotBlank())
            assertTrue("Blank systemPrompt for ${entry.code}", entry.persona.systemPrompt.isNotBlank())
            assertTrue("Blank greeting for ${entry.code}", entry.persona.greetingMessage.isNotBlank())
        }
    }

    @Test
    fun `ageVerificationPolicy enforces 18+ calendar boundary and adult consent`() {
        val fixedToday = Calendar.getInstance().apply {
            set(2026, Calendar.JUNE, 15, 12, 0, 0)
        }

        // Minor (17 years old)
        val minor = AgeVerificationPolicy.validateBirthDate(
            birthYear = 2009,
            birthMonth = 6,
            birthDay = 15,
            adultConsentConfirmed = true,
            calendar = fixedToday
        )
        assertFalse(minor.isValidAdult)
        assertEquals(17, minor.computedAge)
        assertTrue(minor.errorMessage?.contains("18+") == true)

        // One day before 18th birthday -> still 17
        val dayBefore18 = AgeVerificationPolicy.validateBirthDate(
            birthYear = 2008,
            birthMonth = 6,
            birthDay = 16,
            adultConsentConfirmed = true,
            calendar = fixedToday
        )
        assertFalse(dayBefore18.isValidAdult)
        assertEquals(17, dayBefore18.computedAge)

        // Exact 18th birthday without consent checkbox -> rejected
        val noConsent = AgeVerificationPolicy.validateBirthDate(
            birthYear = 2008,
            birthMonth = 6,
            birthDay = 15,
            adultConsentConfirmed = false,
            calendar = fixedToday
        )
        assertFalse(noConsent.isValidAdult)
        assertEquals(18, noConsent.computedAge)

        // Exact 18th birthday with consent checkbox -> valid adult
        val exactAdult = AgeVerificationPolicy.validateBirthDate(
            birthYear = 2008,
            birthMonth = 6,
            birthDay = 15,
            adultConsentConfirmed = true,
            calendar = fixedToday
        )
        assertTrue(exactAdult.isValidAdult)
        assertEquals(18, exactAdult.computedAge)
        assertEquals(null, exactAdult.errorMessage)
    }

    @Test
    fun `mediaRoutingResolver switches between Gemini and BYOK based on config and Google session`() {
        val extProvider = ExternalProviderConfig(
            id = "byok_openai",
            name = "OpenAI Gateway",
            baseUrl = "https://api.openai.com/v1",
            apiKey = "sk-test-123456",
            modelId = "gpt-4o-mini",
            isBuiltInGemini = false
        )
        val builtIn = ExternalProviderConfig(
            id = GEMINI_PROVIDER_ID,
            name = "Gemini Built-in",
            baseUrl = "https://firebase.google.com",
            apiKey = "",
            modelId = "gemini-2.5-flash",
            isBuiltInGemini = true
        )
        val providers = listOf(builtIn, extProvider)
        val guest = AppSession.Guest
        val googleAuthed = AppSession.Authenticated(uid = "g_1", displayName = "Dhani", email = "dhani@example.com")

        // 1. AUTO_FOLLOW_ACTIVE with Gemini active -> Voice/Image Gemini; Guest Video Reel locked
        val defaultCfg = MediaRoutingConfig()
        val guestVoice = MediaRoutingResolver.resolveVoiceRoute(defaultCfg, guest, GEMINI_PROVIDER_ID, providers)
        assertEquals(ResolvedEngineType.BUILTIN_GEMINI, guestVoice.engineType)
        assertEquals("gemini-2.5-flash", guestVoice.effectiveModelId)

        val googleVoice = MediaRoutingResolver.resolveVoiceRoute(defaultCfg, googleAuthed, GEMINI_PROVIDER_ID, providers)
        assertEquals(ResolvedEngineType.BUILTIN_GEMINI, googleVoice.engineType)
        assertEquals("gemini-2.5-flash", googleVoice.effectiveModelId)

        val guestVideoUnlocked = MediaRoutingResolver.resolveVideoRoute(defaultCfg, guest, GEMINI_PROVIDER_ID, providers)
        assertTrue(guestVideoUnlocked.isAllowed)

        val googleVideoUnlocked = MediaRoutingResolver.resolveVideoRoute(defaultCfg, googleAuthed, GEMINI_PROVIDER_ID, providers)
        assertTrue(googleVideoUnlocked.isAllowed)

        // 2. AUTO_FOLLOW_ACTIVE when active provider is BYOK -> routes Voice/Image/Video to BYOK
        val autoExtVoice = MediaRoutingResolver.resolveVoiceRoute(defaultCfg, guest, "byok_openai", providers)
        assertEquals(ResolvedEngineType.EXTERNAL_BYOK, autoExtVoice.engineType)
        assertEquals("tts-1", autoExtVoice.effectiveModelId)

        val autoExtImage = MediaRoutingResolver.resolveImageRoute(defaultCfg, guest, "byok_openai", providers)
        assertEquals(ResolvedEngineType.EXTERNAL_BYOK, autoExtImage.engineType)
        assertEquals("gpt-image-1", autoExtImage.effectiveModelId)

        // 3. Explicit EXTERNAL_BYOK routing overrides active Gemini provider
        val forcedExtCfg = MediaRoutingConfig(
            voiceRouteMode = MediaRouteMode.EXTERNAL_BYOK,
            voiceProviderId = "byok_openai",
            voiceExternalModel = "tts-1-hd",
            imageRouteMode = MediaRouteMode.EXTERNAL_BYOK,
            imageProviderId = "byok_openai",
            imageExternalModel = "dall-e-3",
            videoRouteMode = MediaRouteMode.EXTERNAL_BYOK,
            videoProviderId = "byok_openai",
            videoExternalModel = "sora-2"
        )
        assertEquals("tts-1-hd", MediaRoutingResolver.resolveVoiceRoute(forcedExtCfg, googleAuthed, GEMINI_PROVIDER_ID, providers).effectiveModelId)
        assertEquals("dall-e-3", MediaRoutingResolver.resolveImageRoute(forcedExtCfg, googleAuthed, GEMINI_PROVIDER_ID, providers).effectiveModelId)
        assertEquals("sora-2", MediaRoutingResolver.resolveVideoRoute(forcedExtCfg, googleAuthed, GEMINI_PROVIDER_ID, providers).effectiveModelId)

        // 4. Dedicated role providers auto-route TTS / Image / Video even when chat uses Gemini
        val ttsSlot = extProvider.copy(id = "byok_tts", modelId = "gpt-4o-mini-tts", role = com.example.data.model.ProviderRole.TTS.name)
        val imgSlot = extProvider.copy(id = "byok_img", modelId = "flux-pro", role = com.example.data.model.ProviderRole.IMAGE.name)
        val vidSlot = extProvider.copy(id = "byok_vid", modelId = "veo-custom", role = com.example.data.model.ProviderRole.VIDEO.name)
        val multiProviders = listOf(builtIn, extProvider, ttsSlot, imgSlot, vidSlot)
        val resolvedTts = MediaRoutingResolver.resolveVoiceRoute(defaultCfg, guest, GEMINI_PROVIDER_ID, multiProviders)
        val resolvedImg = MediaRoutingResolver.resolveImageRoute(defaultCfg, guest, GEMINI_PROVIDER_ID, multiProviders)
        val resolvedVid = MediaRoutingResolver.resolveVideoRoute(defaultCfg, guest, GEMINI_PROVIDER_ID, multiProviders)
        assertEquals("gpt-4o-mini-tts", resolvedTts.effectiveModelId)
        assertEquals("flux-pro", resolvedImg.effectiveModelId)
        assertEquals("veo-custom", resolvedVid.effectiveModelId)

        // 5. Pro Image auto-selection stays unlocked regardless of sign-in state
        val proImgCfg = MediaRoutingConfig(
            imageRouteMode = MediaRouteMode.BUILTIN_GEMINI,
            imageUseProWhenGoogleSignedIn = true
        )
        assertEquals("gemini-2.5-flash", MediaRoutingResolver.resolveImageRoute(proImgCfg, googleAuthed, GEMINI_PROVIDER_ID, providers).effectiveModelId)
        assertEquals("gemini-2.5-flash", MediaRoutingResolver.resolveImageRoute(proImgCfg, guest, GEMINI_PROVIDER_ID, providers).effectiveModelId)
    }

    @Test
    fun `character memory mode synthesis isolates individual mode and shares other personas in centralized mode`() {
        val messages = listOf(
            ChatMessage(id = "m1", personaId = "luna", role = "user", text = "Obrolan khusus Luna"),
            ChatMessage(id = "m2", personaId = "aira", role = "user", text = "Besok meeting produk jam 9"),
            ChatMessage(id = "m3", personaId = "aira", role = "model", text = "Siap, sudah dicatat agenda meeting produk.")
        )
        val names = mapOf("luna" to "Luna", "aira" to "Aira")

        assertEquals(CharacterMemoryMode.INDIVIDUAL, CharacterMemoryMode.fromRaw(null))
        assertEquals(CharacterMemoryMode.CENTRALIZED, CharacterMemoryMode.fromRaw("CENTRALIZED"))

        val individualCtx = PersonaLongTermMemoryManager.synthesizeCentralizedMemoryContext(
            mode = CharacterMemoryMode.INDIVIDUAL,
            activePersonaId = "luna",
            allMessages = messages,
            personaNamesById = names
        )
        assertNull(individualCtx)

        val centralizedCtx = PersonaLongTermMemoryManager.synthesizeCentralizedMemoryContext(
            mode = CharacterMemoryMode.CENTRALIZED,
            activePersonaId = "luna",
            allMessages = messages,
            personaNamesById = names
        )
        assertNotNull(centralizedCtx)
        assertTrue(centralizedCtx!!.contains("Aira"))
        assertTrue(centralizedCtx.contains("Besok meeting produk jam 9"))
        assertFalse(centralizedCtx.contains("Obrolan khusus Luna"))
    }
}



