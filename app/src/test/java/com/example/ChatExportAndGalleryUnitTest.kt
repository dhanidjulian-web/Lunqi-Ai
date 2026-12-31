package com.example

import com.example.data.local.ChatHistoryExporter
import com.example.data.local.CustomAvatarVault
import com.example.data.local.PersonaLongTermMemoryManager
import com.example.data.model.ChatMessage
import com.example.data.model.Persona
import com.example.data.model.PersonaAssets
import com.example.data.model.PersonaCategory
import com.example.ui.components.CharacterEmotionalPreset
import com.google.firebase.Timestamp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Date

class ChatExportAndGalleryUnitTest {

    @Test
    fun `suggestFileName sanitizes persona name and uses txt extension`() {
        val fileName = ChatHistoryExporter.suggestFileName(
            personaName = "Luna Twilight / #1!",
            exportedAtMs = 1767225600000L
        )
        assertTrue(fileName.startsWith("luna_chat_luna_twilight_1_"))
        assertTrue(fileName.endsWith(".txt"))
    }

    @Test
    fun `formatExportText includes persona profile memory summary and full messages`() {
        val persona = Persona(
            id = "p_luna",
            name = "Luna",
            tagline = "Affectionate Confidante",
            category = PersonaCategory.COMPANION.name,
            personality = "Warm and empathetic",
            roleplayScenario = "Evening tea by the window",
            voiceName = "Aoede"
        )
        val messages = listOf(
            ChatMessage(
                id = "m1",
                personaId = "p_luna",
                role = "user",
                text = "Halo, rencana kerja hari ini cukup padat.",
                providerLabel = "Gemini",
                createdAt = Timestamp(Date(1767225600000L))
            ),
            ChatMessage(
                id = "m2",
                personaId = "p_luna",
                role = "model",
                text = "Tarik napas dulu, mari kita bahas strategi terbaiknya.",
                hasAttachment = true,
                attachmentSummary = "Foto catatan",
                providerLabel = "Gemini",
                createdAt = Timestamp(Date(1767225660000L))
            )
        )
        val summary = PersonaLongTermMemoryManager.synthesizeMemorySummary("p_luna", messages)
        val exported = ChatHistoryExporter.formatExportText(
            persona = persona,
            messages = messages,
            memorySummary = summary,
            exportedAtMs = 1767225700000L
        )

        assertTrue(exported.contains("LUNA AI — EKSPOR CHAT & MEMORI"))
        assertTrue(exported.contains("Karakter      : Luna"))
        assertTrue(exported.contains("Total Interaksi : 2"))
        assertTrue(exported.contains("Pesan Pengguna  : 1"))
        assertTrue(exported.contains("Balasan Karakter: 1"))
        assertTrue(exported.contains("Strategi & Pekerjaan"))
        assertTrue(exported.contains("[1]"))
        assertTrue(exported.contains("[2]"))
        assertTrue(exported.contains("(Lampiran: Foto catatan)"))
        assertTrue(exported.contains("Tarik napas dulu, mari kita bahas strategi terbaiknya."))
    }

    @Test
    fun `formatExportText handles empty conversation cleanly`() {
        val summary = PersonaLongTermMemoryManager.synthesizeMemorySummary("p_empty", emptyList())
        val exported = ChatHistoryExporter.formatExportText(
            persona = null,
            messages = emptyList(),
            memorySummary = summary,
            exportedAtMs = 1767225700000L
        )
        assertTrue(exported.contains("Belum ada pesan tersimpan dalam percakapan ini."))
        assertTrue(exported.contains("Total Interaksi : 0"))
    }

    @Test
    fun `defaultAvatarItems match all PersonaAssets avatar keys`() {
        val items = CustomAvatarVault.defaultAvatarItems()
        assertEquals(PersonaAssets.avatarKeys.size, items.size)
        assertEquals(PersonaAssets.avatarKeys, items.map { it.key })
        items.forEach { item ->
            assertTrue(item.label.isNotBlank())
            assertTrue(item.styleTag.isNotBlank())
        }
    }

    @Test
    fun `formatFileSize formats bytes kilobytes and megabytes`() {
        assertEquals("512 B", CustomAvatarVault.formatFileSize(512L))
        assertEquals("2 KB", CustomAvatarVault.formatFileSize(2048L))
        assertEquals("1.5 MB", CustomAvatarVault.formatFileSize((1.5 * 1024 * 1024).toLong()))
    }

    @Test
    fun `emotional presets provide non-empty labels descriptions and valid pulse durations`() {
        assertTrue(CharacterEmotionalPreset.entries.size >= 8)
        CharacterEmotionalPreset.entries.forEach { preset ->
            assertTrue(preset.info.label.isNotBlank())
            assertTrue(preset.info.emoji.isNotBlank())
            assertTrue(preset.info.description.isNotBlank())
            assertTrue(preset.info.pulseDurationMs > 0)
            assertTrue(preset.info.maxScale > 1.0f)
        }
    }
}
