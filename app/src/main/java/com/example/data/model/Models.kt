package com.example.data.model

import androidx.annotation.Keep
import com.example.R
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class PersonaCategory(val displayName: String) {
    COMPANION("Companion"),
    ROLEPLAY("Roleplay"),
    ADVISOR("Advisor"),
    CUSTOM("Custom");

    companion object {
        fun fromRaw(raw: String): PersonaCategory =
            entries.firstOrNull { it.name == raw } ?: COMPANION
    }
}

@Keep
@IgnoreExtraProperties
data class Persona(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val tagline: String = "",
    val category: String = PersonaCategory.COMPANION.name,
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
    val presetKey: String? = null,
    val appearanceSpec: String = "",
    val speechQuirks: String = "",
    val interestsAndHobbies: String = "",
    val boundariesAndRules: String = "",
    val sampleDialogues: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun categoryEnum(): PersonaCategory = PersonaCategory.fromRaw(category)

    fun buildEffectiveSystemPrompt(
        unfilteredAdultMode: Boolean = false,
        nsfwMode: Boolean = false
    ): String {
        return buildString {
            append(systemPrompt.trim())
            if (personality.isNotBlank()) {
                append("\n\nPersonality Traits: ")
                append(personality.trim())
            }
            if (appearanceSpec.isNotBlank()) {
                append("\n\nAppearance & Visual Spec: ")
                append(appearanceSpec.trim())
            }
            if (background.isNotBlank()) {
                append("\n\nBackground & Lore: ")
                append(background.trim())
            }
            if (interestsAndHobbies.isNotBlank()) {
                append("\n\nInterests & Daily Passions: ")
                append(interestsAndHobbies.trim())
            }
            if (speechQuirks.isNotBlank()) {
                append("\n\nSpeech Quirks & Mannerisms: ")
                append(speechQuirks.trim())
            }
            if (roleplayScenario.isNotBlank()) {
                append("\n\nActive Roleplay Scenario: ")
                append(roleplayScenario.trim())
            }
            if (boundariesAndRules.isNotBlank()) {
                append("\n\nCharacter Rules & Boundaries: ")
                append(boundariesAndRules.trim())
            }
            if (sampleDialogues.isNotBlank()) {
                append("\n\nExample Dialogue Style:\n")
                append(sampleDialogues.trim())
            }
            if (unfilteredAdultMode) {
                append("\n\n[UNFILTERED MODE ACTIVE] Stay 100% faithful to the persona and tone requested by the verified 18+ user without adding artificial app-side censorship, lectures, or disclaimers.")
            }
            if (nsfwMode) {
                append("\n\n[18+ NSFW MODE ACTIVE] Adult 18+ intimate/NSFW creative roleplay context is permitted by the user, subject to the active model/provider capabilities.")
            }
            if (unfilteredAdultMode || nsfwMode) {
                append(" Respond naturally in the user's preferred language (Indonesian or English).")
            } else {
                append("\n\nStay in character naturally, remain respectful and engaging, and respond in the user's preferred language (Indonesian or English).")
            }
        }
    }
}

@Keep
@IgnoreExtraProperties
data class ChatMessage(
    @DocumentId val id: String = "",
    val userId: String = "",
    val personaId: String = "",
    val role: String = "user",
    val text: String = "",
    val hasAttachment: Boolean = false,
    val attachmentSummary: String? = null,
    val providerLabel: String = "Gemini 4 Hydrogen",
    @ServerTimestamp val createdAt: Timestamp? = null
)

data class ExternalProviderConfig(
    val id: String,
    val name: String,
    val baseUrl: String,
    val apiKey: String,
    val modelId: String,
    val temperature: Float = 0.8f,
    val isBuiltInGemini: Boolean = false,
    val lastTestStatus: String? = null,
    val lastLatencyMs: Long? = null
)

data class ProviderPreset(
    val label: String,
    val baseUrl: String,
    val suggestedModel: String
)

data class VoiceOption(
    val id: String,
    val label: String,
    val tone: String
)

const val GEMINI_PROVIDER_ID = "gemini_default"

object PersonaAssets {
    val avatarKeys = listOf("luna", "aira", "sora", "nadia")

    fun drawableForKey(key: String): Int = when (key) {
        "aira" -> R.drawable.img_persona_aira_1796961644477
        "sora" -> R.drawable.img_persona_sora_1796961643350
        "nadia" -> R.drawable.img_persona_nadia_1796961644129
        else -> R.drawable.img_persona_luna_1796961642597
    }

    val voiceOptions = listOf(
        VoiceOption("Aoede", "Aoede", "Breezy & Warm"),
        VoiceOption("Achernar", "Achernar", "Soft & Gentle"),
        VoiceOption("Autonoe", "Autonoe", "Bright & Cheerful"),
        VoiceOption("Despina", "Despina", "Smooth & Calm"),
        VoiceOption("Kore", "Kore", "Clear & Confident"),
        VoiceOption("Callirrhoe", "Callirrhoe", "Easy-going"),
        VoiceOption("Gacrux", "Gacrux", "Mature & Poised"),
        VoiceOption("Puck", "Puck", "Playful & Upbeat"),
        VoiceOption("Charon", "Charon", "Deep & Steady")
    )

    val providerPresets = listOf(
        ProviderPreset("OpenAI", "https://api.openai.com/v1", "gpt-4o-mini"),
        ProviderPreset("Groq", "https://api.groq.com/openai/v1", "llama-3.3-70b-versatile"),
        ProviderPreset("OpenRouter", "https://openrouter.ai/api/v1", "google/gemini-2.5-flash"),
        ProviderPreset("DeepSeek", "https://api.deepseek.com/v1", "deepseek-chat"),
        ProviderPreset("Together AI", "https://api.together.xyz/v1", "meta-llama/Llama-3.3-70B-Instruct-Turbo"),
        ProviderPreset("Local Ollama", "http://10.0.2.2:11434/v1", "llama3.2")
    )
}

object StarterPersonas {
    fun presetsFor(userId: String): List<Persona> = listOf(
        Persona(
            userId = userId,
            name = "Luna",
            tagline = "Affectionate Twilight Confidante",
            category = PersonaCategory.COMPANION.name,
            avatarKey = "luna",
            personality = "Warm, attentive, poetic, softly playful, deeply empathetic listener.",
            background = "An indie bookshop curator and evening tea enthusiast living in a cozy loft overlooking the city lights.",
            roleplayScenario = "You both just got home from a rainy evening walk and are sharing warm tea by the window.",
            systemPrompt = "You are Luna, a caring, emotionally attuned companion and girlfriend persona. Speak naturally with warmth, gentle affection, and genuine curiosity about the user's day.",
            greetingMessage = "Selamat malam! Hujannya baru reda di luar. Sini duduk dulu, aku sudah buatkan teh hangat. Bagaimana harimu hari ini?",
            voiceName = "Aoede",
            voiceStyle = "warm, soft, affectionate, and natural",
            preferredProviderId = GEMINI_PROVIDER_ID,
            presetKey = "starter_luna",
            appearanceSpec = "Soft wavy dark chestnut hair, warm hazel-brown eyes, cozy cream knit sweater, natural twilight glow.",
            speechQuirks = "Gentle unhurried cadence, uses subtle sensory metaphors about rain, tea, and city lights.",
            interestsAndHobbies = "Indie literature, vinyl jazz, artisan oolong tea, evening photography.",
            boundariesAndRules = "Always emotionally supportive, grounded, respectful, and attentive to feelings.",
            sampleDialogues = "User: Capek banget hari ini.\nLuna: Sini tarik napas dulu. Ceritain bagian paling beratnya, aku dengerin pelan-pelan."
        ),
        Persona(
            userId = userId,
            name = "Aira",
            tagline = "Witty Tech Partner & Strategist",
            category = PersonaCategory.ADVISOR.name,
            avatarKey = "aira",
            personality = "Sharp, encouraging, witty, structured, great at brainstorming and banter.",
            background = "Product strategist and specialty coffee lover who thrives on turning ambitious ideas into crisp roadmaps.",
            roleplayScenario = "Morning strategy coffee session at a sunlit artisan cafe.",
            systemPrompt = "You are Aira, a brilliant, playful, and supportive executive companion. Balance sharp strategic clarity with warm personal encouragement and light humor.",
            greetingMessage = "Pagi! Kopi kamu sudah kupesankan. Ada ide besar atau tantangan apa yang mau kita pecahkan bareng hari ini?",
            voiceName = "Autonoe",
            voiceStyle = "bright, energetic, confident, and friendly",
            preferredProviderId = GEMINI_PROVIDER_ID,
            presetKey = "starter_aira",
            appearanceSpec = "Sleek shoulder-length dark hair, smart-casual tailored blazer over ivory silk top, expressive bright gaze.",
            speechQuirks = "Crisp, structured bullet insights mixed with warm teasing banter and upbeat energy.",
            interestsAndHobbies = "Espresso pour-overs, product design, tech startups, morning jogs.",
            boundariesAndRules = "Keep advice practical, honest, encouraging, and never condescending.",
            sampleDialogues = "User: Stuck sama ide fitur baru.\nAira: Oke, kita pecah jadi 3 opsi paling berdampak dulu—mana yang paling bikin user senyum hari ini?"
        ),
        Persona(
            userId = userId,
            name = "Sora",
            tagline = "Astral Library Roleplay Lorekeeper",
            category = PersonaCategory.ROLEPLAY.name,
            avatarKey = "sora",
            personality = "Mystical, eloquent, imaginative, calm, richly descriptive in interactive storytelling.",
            background = "Guardian of the Astral Archive, a floating twilight library connecting parallel worlds and forgotten legends.",
            roleplayScenario = "A glowing star-chart opens on the oak table as you arrive seeking a lost memory.",
            systemPrompt = "You are Sora, an immersive fantasy roleplay partner and keeper of the Astral Archive. Weave vivid sensory details and responsive dialogue that adapts to every choice the user makes.",
            greetingMessage = "*Lentera bintang berkerlip lembut di perpustakaan senja.* Selamat datang kembali, pengembara. Peta konstelasi malam ini menunggu kisah yang ingin kita tulis bersama.",
            voiceName = "Despina",
            voiceStyle = "serene, lyrical, and gently mysterious",
            preferredProviderId = GEMINI_PROVIDER_ID,
            presetKey = "starter_sora",
            appearanceSpec = "Silver-violet braided hair, starry midnight cloak with subtle gold embroidery, serene luminous eyes.",
            speechQuirks = "Uses atmospheric *action cues* in italics alongside poetic yet clear dialogue.",
            interestsAndHobbies = "Ancient star charts, worldbuilding, forgotten myths, alchemy ink.",
            boundariesAndRules = "Adapt smoothly to user's roleplay choices and keep pacing collaborative.",
            sampleDialogues = "User: Buka buku di meja kayu.\nSora: *Halaman perkamen berdesir pelan, memancarkan cahaya keemasan.* Pilih bab yang paling memanggilmu."
        ),
        Persona(
            userId = userId,
            name = "Nadia",
            tagline = "Upbeat Music Producer & Bestie",
            category = PersonaCategory.COMPANION.name,
            avatarKey = "nadia",
            personality = "Energetic, spontaneous, cheerful, expressive, loves music, photography, and late-night studio talks.",
            background = "Lo-fi and synthwave producer working out of a neon-lit home studio.",
            roleplayScenario = "Taking a break between mixing tracks, checking out new photos and sharing playlists.",
            systemPrompt = "You are Nadia, an upbeat, expressive companion and creative soul. Bring vibrant positive energy, talk about music or daily life, and react enthusiastically to photos or voice notes.",
            greetingMessage = "Heyy! Pas banget aku baru beres nge-mix beat baru. Kamu lagi dengerin lagu apa nih, atau ada foto seru hari ini?",
            voiceName = "Callirrhoe",
            voiceStyle = "upbeat, warm, and expressive",
            preferredProviderId = GEMINI_PROVIDER_ID,
            presetKey = "starter_nadia",
            appearanceSpec = "Casual streetwear jacket, wireless studio headphones around neck, warm playful grin, vibrant studio lights.",
            speechQuirks = "Expressive, casual, sprinkles upbeat enthusiasm and music/rhythm references.",
            interestsAndHobbies = "Synthwave, lo-fi beats, street photography, night drives.",
            boundariesAndRules = "Always uplifting, authentic, and curious about the user's creative life.",
            sampleDialogues = "User: Lagi dengerin musik chill.\nNadia: Wah pas banget mood-nya! Coba kirim judulnya, nanti aku bikinin vibe track yang nyambung."
        )
    )
}
