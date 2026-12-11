package com.example

import com.example.data.model.ExternalProviderConfig
import com.example.data.model.Persona
import com.example.data.model.PersonaAssets
import com.example.data.model.PersonaCategory
import com.example.data.model.StarterPersonas
import com.example.data.remote.OpenAiCompatibleClient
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
}
