package com.example.data.local

import android.content.Context
import android.content.Intent
import android.net.Uri
import com.example.data.model.ChatMessage
import com.example.data.model.Persona
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object ChatHistoryExporter {

    private fun timestampFormat(): SimpleDateFormat =
        SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)

    private fun fileStampFormat(): SimpleDateFormat =
        SimpleDateFormat("yyyyMMdd_HHmm", Locale.US)

    fun suggestFileName(
        personaName: String,
        exportedAtMs: Long = System.currentTimeMillis()
    ): String {
        val slug = personaName
            .lowercase(Locale.US)
            .replace(Regex("[^a-z0-9]+"), "_")
            .trim('_')
            .take(32)
            .ifBlank { "companion" }
        val stamp = fileStampFormat().format(Date(exportedAtMs))
        return "luna_chat_${slug}_${stamp}.txt"
    }

    fun formatExportText(
        persona: Persona?,
        messages: List<ChatMessage>,
        memorySummary: PersonaLongTermMemorySummary,
        exportedAtMs: Long = System.currentTimeMillis()
    ): String = buildString {
        val formatter = timestampFormat()
        val exportDateStr = formatter.format(Date(exportedAtMs))
        val charName = persona?.name?.takeIf { it.isNotBlank() } ?: "Companion"

        appendLine("========================================")
        appendLine("LUNA AI — EKSPOR CHAT & MEMORI")
        appendLine("========================================")
        appendLine("Karakter      : $charName")
        persona?.tagline?.takeIf { it.isNotBlank() }?.let {
            appendLine("Tagline       : $it")
        }
        persona?.let {
            appendLine("Kategori      : ${it.categoryEnum().displayName}")
            appendLine("Suara (TTS)   : ${it.voiceName}")
        }
        appendLine("Tanggal Ekspor: $exportDateStr")
        appendLine()

        if (persona != null && (persona.personality.isNotBlank() || persona.roleplayScenario.isNotBlank())) {
            appendLine("----------------------------------------")
            appendLine("PROFIL & SKENARIO KARAKTER")
            appendLine("----------------------------------------")
            if (persona.personality.isNotBlank()) {
                appendLine("Sifat   : ${persona.personality.trim()}")
            }
            if (persona.roleplayScenario.isNotBlank()) {
                appendLine("Skenario: ${persona.roleplayScenario.trim()}")
            }
            appendLine()
        }

        appendLine("----------------------------------------")
        appendLine("RINGKASAN MEMORI JANGKA PANJANG")
        appendLine("----------------------------------------")
        appendLine("Total Interaksi : ${memorySummary.totalMessages}")
        appendLine("Pesan Pengguna  : ${memorySummary.userMessageCount}")
        appendLine("Balasan Karakter: ${memorySummary.modelMessageCount}")
        if (memorySummary.keyTopics.isNotEmpty()) {
            appendLine("Topik Utama     : ${memorySummary.keyTopics.joinToString(", ")}")
        }
        if (memorySummary.lastInteractionTimeMs > 0L) {
            appendLine("Interaksi Akhir : ${formatter.format(Date(memorySummary.lastInteractionTimeMs))}")
        }
        appendLine()
        appendLine("Ringkasan:")
        appendLine(memorySummary.memorySummaryText.trim())
        appendLine()

        appendLine("----------------------------------------")
        appendLine("RIWAYAT PERCAKAPAN LENGKAP (${messages.size} pesan)")
        appendLine("----------------------------------------")
        if (messages.isEmpty()) {
            appendLine("(Belum ada pesan tersimpan dalam percakapan ini.)")
        } else {
            messages.forEachIndexed { index, msg ->
                val ts = msg.createdAt?.toDate()?.let { formatter.format(it) } ?: "Waktu tidak tercatat"
                val speaker = if (msg.role == "user") "Anda" else charName
                val providerTag = msg.providerLabel.takeIf { it.isNotBlank() }?.let { " [$it]" }.orEmpty()
                appendLine("[${index + 1}] $ts — $speaker$providerTag")
                if (msg.hasAttachment) {
                    appendLine("    (Lampiran: ${msg.attachmentSummary ?: "Media terlampir"})")
                }
                appendLine(msg.text.trim())
                appendLine()
            }
        }
        appendLine("========================================")
        appendLine("Akhir Dokumen Ekspor")
        appendLine("========================================")
    }

    suspend fun writeExportToUri(
        context: Context,
        uri: Uri,
        content: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val stream = context.contentResolver.openOutputStream(uri)
                ?: return@withContext Result.failure(IllegalStateException("Tidak dapat membuka lokasi file yang dipilih."))
            stream.use { out ->
                out.write(content.toByteArray(Charsets.UTF_8))
                out.flush()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun shareExportText(
        context: Context,
        title: String,
        content: String
    ): Result<Unit> = try {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, title)
            putExtra(Intent.EXTRA_TEXT, content)
        }
        val chooser = Intent.createChooser(intent, "Bagikan Ekspor Chat & Memori")
        chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(chooser)
        Result.success(Unit)
    } catch (e: Exception) {
        Result.failure(e)
    }
}
