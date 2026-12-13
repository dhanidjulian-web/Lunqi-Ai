package com.example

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
    }

    @Test
    fun `starter personas include full Character Spec metadata`() {
        val presets = StarterPersonas.presetsFor("test_uid")
        assertEquals(4, presets.size)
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
        assertEquals(0, overLimit.remainingMessages)
        assertEquals(0, overLimit.remainingCalls)
        assertEquals(0, overLimit.remainingStudioImages)
        assertFalse(GuestLimits.ALLOW_VIDEO_REEL_EXPORT_IN_GUEST)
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
}


