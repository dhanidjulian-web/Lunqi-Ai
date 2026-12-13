package com.example.data.local

import android.content.Context
import com.example.data.model.GEMINI_PROVIDER_ID
import com.example.data.model.Persona
import com.example.data.model.PersonaAssets
import com.example.data.model.PersonaCategory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

enum class CorePersonaGroup(
    val displayName: String,
    val shortLabel: String,
    val slugPrefix: String
) {
    AI_LIVE_GUIDE("AI Live Guide", "Live Guide", "live"),
    MUSYAWARAH_PLANNER("Musyawarah Planner", "Planner", "planner"),
    GORO_EXECUTOR("Goro Executor", "Executor", "executor");

    companion object {
        fun fromSlug(slug: String): CorePersonaGroup = when {
            slug.startsWith("live_") -> AI_LIVE_GUIDE
            slug.startsWith("planner_") -> MUSYAWARAH_PLANNER
            else -> GORO_EXECUTOR
        }
    }
}

data class CorePersonaEntry(
    val code: String,
    val number: Int,
    val slug: String,
    val group: CorePersonaGroup,
    val subgroup: String,
    val role: String,
    val pairs: List<String>,
    val persona: Persona
)

object CorePersonaCatalogParser {
    private val headerRegex = Regex("^#(\\d{3})\\s+([a-z0-9_]+)\\s*$")

    private val liveStopSectionHeaders = setOf(
        "deskripsi",
        "cara bicara",
        "perilaku",
        "saat screen sharing",
        "kelebihan",
        "kekurangan",
        "system prompt",
        "quick prompt"
    )

    private val plannerExecutorKeys = setOf(
        "nama",
        "group",
        "role",
        "deskripsi",
        "fungsi utama",
        "thinking style",
        "communication style",
        "skill",
        "execution style",
        "input",
        "output",
        "cocok untuk",
        "pair executor",
        "pair planner",
        "prompt base"
    )

    fun parse(markdownText: String, userId: String = GUEST_USER_ID): List<CorePersonaEntry> {
        val lines = markdownText.lines()
        val headerIndices = mutableListOf<Triple<Int, String, String>>()
        lines.forEachIndexed { idx, line ->
            val trimmed = line.trim()
            val match = headerRegex.matchEntire(trimmed)
            if (match != null) {
                headerIndices.add(Triple(idx, match.groupValues[1], match.groupValues[2]))
            }
        }

        val entries = ArrayList<CorePersonaEntry>(530)
        for (i in headerIndices.indices) {
            val (lineIdx, numStr, slug) = headerIndices[i]
            val endIdx = if (i + 1 < headerIndices.size) headerIndices[i + 1].first else lines.size
            val rawBlockLines = lines.subList(lineIdx + 1, endIdx)

            // Stop early before summary/part banners
            val trimmedBlockLines = mutableListOf<String>()
            for (rawLine in rawBlockLines) {
                val t = rawLine.trim()
                if (t.startsWith("RINGKASAN 25") ||
                    t.startsWith("===========") ||
                    t.startsWith("# 2. ") ||
                    t.startsWith("# 3. ") ||
                    t.startsWith("# AI LIVE GUIDE") ||
                    t.startsWith("# MUSYAWARAH PLANNER")
                ) {
                    break
                }
                trimmedBlockLines.add(rawLine)
            }

            // Skip preview stub headers that lack a body
            val nonEmptyPreview = trimmedBlockLines
                .map { it.trim() }
                .filter { it.isNotEmpty() && it != "---" }
            if (nonEmptyPreview.isEmpty()) continue
            val blockSample = nonEmptyPreview.take(8).joinToString("\n")
            if ("Nama" !in blockSample) continue

            val number = numStr.toIntOrNull() ?: (entries.size + 1)
            val group = CorePersonaGroup.fromSlug(slug)
            val entry = when (group) {
                CorePersonaGroup.AI_LIVE_GUIDE -> parseLiveEntry(number, numStr, slug, trimmedBlockLines, userId)
                CorePersonaGroup.MUSYAWARAH_PLANNER,
                CorePersonaGroup.GORO_EXECUTOR -> parseStructuredEntry(group, number, numStr, slug, trimmedBlockLines, userId)
            }
            if (entry != null) {
                entries.add(entry)
            }
        }
        return entries
    }

    private fun parseLiveEntry(
        number: Int,
        numStr: String,
        slug: String,
        blockLines: List<String>,
        userId: String
    ): CorePersonaEntry? {
        var name = ""
        var tipe = ""
        var genderStyle = ""
        var aura = ""

        val sections = linkedMapOf<String, MutableList<String>>()
        var currentSection: String? = null
        var inCodeFence = false

        for (rawLine in blockLines) {
            val trimmed = rawLine.trim()
            if (trimmed == "---" && !inCodeFence) continue
            if (trimmed.startsWith("```")) {
                inCodeFence = !inCodeFence
                continue
            }

            if (!inCodeFence) {
                val strippedHeading = trimmed.removePrefix("###").removePrefix("##").trim()
                val normalizedHeading = strippedHeading.lowercase()
                val cleanBullet = trimmed.removePrefix("- ").trim()
                val lowerBullet = cleanBullet.lowercase()

                when {
                    lowerBullet.startsWith("nama:") -> {
                        name = cleanBullet.substringAfter(":").trim()
                        currentSection = null
                        continue
                    }
                    lowerBullet.startsWith("tipe:") -> {
                        tipe = cleanBullet.substringAfter(":").trim()
                        currentSection = null
                        continue
                    }
                    lowerBullet.startsWith("gender style:") -> {
                        genderStyle = cleanBullet.substringAfter(":").trim()
                        currentSection = null
                        continue
                    }
                    lowerBullet.startsWith("aura:") -> {
                        aura = cleanBullet.substringAfter(":").trim()
                        currentSection = null
                        continue
                    }
                    lowerBullet.startsWith("cocok untuk:") -> {
                        currentSection = "cocok untuk"
                        val inline = cleanBullet.substringAfter(":").trim()
                        if (inline.isNotEmpty()) {
                            sections.getOrPut(currentSection) { mutableListOf() }.add(inline)
                        }
                        continue
                    }
                    normalizedHeading in liveStopSectionHeaders -> {
                        currentSection = normalizedHeading
                        continue
                    }
                }
            }

            if (currentSection != null && trimmed.isNotEmpty()) {
                val cleanedLine = if (inCodeFence) rawLine.trimEnd() else trimmed.removePrefix("- ").trim()
                if (cleanedLine.isNotEmpty()) {
                    sections.getOrPut(currentSection) { mutableListOf() }.add(cleanedLine)
                }
            }
        }

        if (name.isBlank()) return null

        val deskripsi = sections["deskripsi"]?.joinToString(" ").orEmpty()
        val caraBicara = sections["cara bicara"].orEmpty()
        val perilaku = sections["perilaku"].orEmpty()
        val screenSharing = sections["saat screen sharing"].orEmpty()
        val cocokUntuk = sections["cocok untuk"].orEmpty()
        val kelebihan = sections["kelebihan"].orEmpty()
        val kekurangan = sections["kekurangan"].orEmpty()
        val sysPrompt = sections["system prompt"]?.joinToString("\n").orEmpty()
        val quickPrompt = sections["quick prompt"]?.joinToString(" ").orEmpty()

        val contohLines = caraBicara.filter { it.startsWith("“") || it.startsWith("\"") || it.startsWith("Contoh", true) }
        val speechOnly = caraBicara.filterNot { it.equals("Contoh:", true) || it.startsWith("“") || it.startsWith("\"") }

        val category = when {
            slug in setOf("live_romantic", "live_storyteller", "live_mysterious", "live_unhinged", "live_cute") ->
                PersonaCategory.ROLEPLAY
            slug in setOf("live_professional", "live_charismatic", "live_therapist", "live_motivator", "live_teacher", "live_researcher", "live_detective", "live_elite") ->
                PersonaCategory.ADVISOR
            else -> PersonaCategory.COMPANION
        }

        val (avatarKey, voiceName) = pickAvatarAndVoice(CorePersonaGroup.AI_LIVE_GUIDE, slug, number)
        val id = "core_live_${numStr}_$slug"

        val greeting = contohLines.firstOrNull { !it.equals("Contoh:", true) }
            ?.trim('“', '”', '"', ' ')
            ?.takeIf { it.isNotBlank() }
            ?: "Halo! Aku $name ($tipe). ${quickPrompt.ifBlank { "Siap menemani kamu hari ini!" }}"

        val persona = Persona(
            id = id,
            userId = userId,
            name = name,
            tagline = tipe.ifBlank { "AI Live Guide #$numStr" },
            category = category.name,
            avatarKey = avatarKey,
            personality = aura.ifBlank { tipe },
            background = buildString {
                if (deskripsi.isNotBlank()) append(deskripsi)
                if (kelebihan.isNotEmpty()) {
                    if (isNotEmpty()) append("\n")
                    append("Kelebihan: ${kelebihan.joinToString(", ")}")
                }
                if (screenSharing.isNotEmpty()) {
                    if (isNotEmpty()) append("\n")
                    append("Saat Screen Sharing: ${screenSharing.joinToString(" / ")}")
                }
            }.trim(),
            roleplayScenario = if (cocokUntuk.isNotEmpty()) {
                "Cocok untuk: ${cocokUntuk.joinToString(", ")}"
            } else {
                quickPrompt
            },
            systemPrompt = sysPrompt.ifBlank {
                quickPrompt.ifBlank { "Kamu adalah $name ($tipe). $deskripsi" }
            },
            greetingMessage = greeting,
            voiceName = voiceName,
            voiceStyle = aura.ifBlank { "natural, expressive, and engaging" },
            preferredProviderId = GEMINI_PROVIDER_ID,
            presetKey = "core_$id",
            appearanceSpec = "Gender Style: ${genderStyle.ifBlank { "Flexible" }} · Aura: ${aura.ifBlank { tipe }}",
            speechQuirks = speechOnly.joinToString(", ").ifBlank { tipe },
            interestsAndHobbies = cocokUntuk.joinToString(", "),
            boundariesAndRules = buildString {
                if (perilaku.isNotEmpty()) append("Perilaku: ${perilaku.joinToString("; ")}. ")
                if (kekurangan.isNotEmpty()) append("Catatan keseimbangan: ${kekurangan.joinToString("; ")}.")
            }.trim(),
            sampleDialogues = (contohLines.filter { !it.equals("Contoh:", true) } + screenSharing)
                .take(3)
                .joinToString("\n")
        )

        return CorePersonaEntry(
            code = "#$numStr $slug",
            number = number,
            slug = slug,
            group = CorePersonaGroup.AI_LIVE_GUIDE,
            subgroup = tipe.ifBlank { "AI Live Guide" },
            role = tipe.ifBlank { "Live Companion" },
            pairs = emptyList(),
            persona = persona
        )
    }

    private fun parseStructuredEntry(
        group: CorePersonaGroup,
        number: Int,
        numStr: String,
        slug: String,
        blockLines: List<String>,
        userId: String
    ): CorePersonaEntry? {
        val sections = linkedMapOf<String, MutableList<String>>()
        var currentKey: String? = null

        for (rawLine in blockLines) {
            val trimmed = rawLine.trim()
            if (trimmed == "---" || trimmed.isEmpty()) continue

            val withoutDash = if (trimmed.startsWith("- ")) trimmed.removePrefix("- ").trim() else trimmed
            val colonIdx = withoutDash.indexOf(':')
            if (colonIdx > 0) {
                val candidateKey = withoutDash.substring(0, colonIdx).trim().lowercase()
                if (candidateKey in plannerExecutorKeys) {
                    currentKey = candidateKey
                    val valueAfter = withoutDash.substring(colonIdx + 1).trim()
                    val list = sections.getOrPut(candidateKey) { mutableListOf() }
                    if (valueAfter.isNotEmpty()) list.add(valueAfter)
                    continue
                }
            }

            if (currentKey != null) {
                val item = trimmed.removePrefix("- ").trim()
                if (item.isNotEmpty()) {
                    sections.getOrPut(currentKey) { mutableListOf() }.add(item)
                }
            }
        }

        val name = sections["nama"]?.firstOrNull().orEmpty()
        if (name.isBlank()) return null

        val subgroup = sections["group"]?.firstOrNull().orEmpty().ifBlank { group.displayName }
        val role = sections["role"]?.firstOrNull().orEmpty().ifBlank { subgroup }
        val deskripsi = sections["deskripsi"]?.joinToString(" ").orEmpty()
        val fungsi = sections["fungsi utama"].orEmpty()
        val thinking = sections["thinking style"].orEmpty()
        val commStyle = sections["communication style"].orEmpty()
        val skill = sections["skill"].orEmpty()
        val execStyle = sections["execution style"].orEmpty()
        val input = sections["input"].orEmpty()
        val output = sections["output"].orEmpty()
        val cocok = sections["cocok untuk"].orEmpty()
        val pairs = (sections["pair executor"].orEmpty() + sections["pair planner"].orEmpty())
            .filter { it.isNotBlank() }
        val promptBase = sections["prompt base"]?.joinToString(" ")?.trim('"', ' ')
            .orEmpty()

        val id = "core_${group.slugPrefix}_${numStr}_$slug"
        val (avatarKey, voiceName) = pickAvatarAndVoice(group, slug, number)
        val category = when (group) {
            CorePersonaGroup.AI_LIVE_GUIDE -> PersonaCategory.COMPANION
            CorePersonaGroup.MUSYAWARAH_PLANNER -> PersonaCategory.ADVISOR
            CorePersonaGroup.GORO_EXECUTOR -> PersonaCategory.CUSTOM
        }

        val traitsList = (thinking + commStyle + execStyle).distinct()
        val background = buildString {
            append(deskripsi)
            if (fungsi.isNotEmpty()) {
                if (isNotEmpty()) append("\n")
                append("Fungsi Utama: ${fungsi.joinToString(", ")}")
            }
            if (skill.isNotEmpty()) {
                if (isNotEmpty()) append("\n")
                append("Skill: ${skill.joinToString(", ")}")
            }
        }.trim()

        val scenario = buildString {
            if (cocok.isNotEmpty()) append("Cocok untuk: ${cocok.joinToString(", ")}. ")
            if (input.isNotEmpty()) append("Input: ${input.joinToString(", ")}. ")
            if (output.isNotEmpty()) append("Output: ${output.joinToString(", ")}.")
        }.trim()

        val fullSystemPrompt = buildString {
            if (promptBase.isNotBlank()) {
                append(promptBase)
            } else {
                append("Bertindak sebagai $name ($role).")
            }
            if (deskripsi.isNotBlank()) {
                append("\nPeran: $deskripsi")
            }
            if (fungsi.isNotEmpty()) {
                append("\nFungsi Utama: ${fungsi.joinToString("; ")}")
            }
            if (pairs.isNotEmpty()) {
                append("\nSinergi Pair Agent: ${pairs.joinToString(", ")}")
            }
        }.trim()

        val greeting = when (group) {
            CorePersonaGroup.MUSYAWARAH_PLANNER ->
                "Halo! Saya $name ($role). Ceritakan tujuan atau kendala Anda, mari kita susun rencana strategis terbaik bersama."
            CorePersonaGroup.GORO_EXECUTOR ->
                "Siap eksekusi! Saya $name ($role). Kirimkan spesifikasi atau tugas Anda untuk langsung diproses secara presisi."
            CorePersonaGroup.AI_LIVE_GUIDE ->
                "Halo! Aku $name. Ada yang bisa aku bantu sekarang?"
        }

        val persona = Persona(
            id = id,
            userId = userId,
            name = name,
            tagline = "$role · $subgroup",
            category = category.name,
            avatarKey = avatarKey,
            personality = traitsList.joinToString(", ").ifBlank { role },
            background = background,
            roleplayScenario = scenario.ifBlank { "Sesi kolaborasi $subgroup bersama $name." },
            systemPrompt = fullSystemPrompt,
            greetingMessage = greeting,
            voiceName = voiceName,
            voiceStyle = commStyle.joinToString(", ").ifBlank {
                execStyle.joinToString(", ").ifBlank { "clear, confident, and collaborative" }
            },
            preferredProviderId = GEMINI_PROVIDER_ID,
            presetKey = "core_$id",
            appearanceSpec = "${group.displayName} #$numStr · $subgroup",
            speechQuirks = (commStyle + execStyle).distinct().joinToString(", "),
            interestsAndHobbies = (cocok + skill).distinct().joinToString(", "),
            boundariesAndRules = if (pairs.isNotEmpty()) {
                "Pair Agent: ${pairs.joinToString(", ")}"
            } else {
                "Fokus pada peran $role dengan pendekatan terstruktur."
            },
            sampleDialogues = if (promptBase.isNotBlank()) {
                "Prompt Base: $promptBase"
            } else ""
        )

        return CorePersonaEntry(
            code = "#$numStr $slug",
            number = number,
            slug = slug,
            group = group,
            subgroup = subgroup,
            role = role,
            pairs = pairs,
            persona = persona
        )
    }

    private fun pickAvatarAndVoice(
        group: CorePersonaGroup,
        slug: String,
        number: Int
    ): Pair<String, String> {
        val avatarKey = when (group) {
            CorePersonaGroup.AI_LIVE_GUIDE -> when {
                slug.contains("romantic") || slug.contains("cute") || slug.contains("companion") -> "luna"
                slug.contains("professional") || slug.contains("elite") || slug.contains("researcher") -> "aira"
                slug.contains("mysterious") || slug.contains("philosopher") || slug.contains("hacker") -> "sora"
                else -> PersonaAssets.avatarKeys[number % PersonaAssets.avatarKeys.size]
            }
            CorePersonaGroup.MUSYAWARAH_PLANNER -> when (number % 4) {
                0 -> "aira"
                1 -> "luna"
                2 -> "sora"
                else -> "nadia"
            }
            CorePersonaGroup.GORO_EXECUTOR -> when (number % 4) {
                0 -> "sora"
                1 -> "aira"
                2 -> "nadia"
                else -> "luna"
            }
        }

        val voiceName = when (group) {
            CorePersonaGroup.AI_LIVE_GUIDE -> when {
                slug.contains("romantic") || slug.contains("cute") || slug.contains("calm") -> "Aoede"
                slug.contains("professional") || slug.contains("elite") || slug.contains("charismatic") -> "Autonoe"
                slug.contains("mysterious") || slug.contains("guardian") -> "Despina"
                slug.contains("hacker") || slug.contains("unhinged") -> "Charon"
                else -> "Achernar"
            }
            CorePersonaGroup.MUSYAWARAH_PLANNER -> PersonaAssets.voiceOptions[number % PersonaAssets.voiceOptions.size].id
            CorePersonaGroup.GORO_EXECUTOR -> PersonaAssets.voiceOptions[(number + 4) % PersonaAssets.voiceOptions.size].id
        }

        return avatarKey to voiceName
    }
}

class CorePersonaCatalogRepository(context: Context) {
    private val appContext = context.applicationContext
    private val mutex = Mutex()

    @Volatile
    private var cachedEntries: List<CorePersonaEntry>? = null

    @Volatile
    private var cachedById: Map<String, CorePersonaEntry>? = null

    suspend fun getAllEntries(): List<CorePersonaEntry> {
        cachedEntries?.let { return it }
        return mutex.withLock {
            cachedEntries?.let { return@withLock it }
            val loaded = withContext(Dispatchers.IO) {
                val markdown = appContext.assets.open("core_525_personas.md")
                    .bufferedReader(Charsets.UTF_8)
                    .use { it.readText() }
                CorePersonaCatalogParser.parse(markdown)
            }
            cachedEntries = loaded
            cachedById = loaded.associateBy { it.persona.id }
            loaded
        }
    }

    suspend fun findById(personaId: String): CorePersonaEntry? {
        if (!personaId.startsWith("core_")) return null
        cachedById?.get(personaId)?.let { return it }
        getAllEntries()
        return cachedById?.get(personaId)
    }
}
