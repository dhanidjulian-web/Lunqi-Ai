package com.example.data.local

import com.example.data.model.ChatMessage

data class PersonaLongTermMemorySummary(
    val personaId: String,
    val totalMessages: Int,
    val userMessageCount: Int,
    val modelMessageCount: Int,
    val memorySummaryText: String,
    val keyTopics: List<String>,
    val lastInteractionTimeMs: Long
)

object PersonaLongTermMemoryManager {
    fun synthesizeMemorySummary(personaId: String, messages: List<ChatMessage>): PersonaLongTermMemorySummary {
        val total = messages.size
        val userMsgs = messages.filter { it.role == "user" }
        val modelMsgs = messages.filter { it.role == "model" }
        val lastTime = messages.maxOfOrNull { it.createdAt?.toDate()?.time ?: 0L } ?: System.currentTimeMillis()

        val recentSnippets = messages.takeLast(12).joinToString("\n") { msg ->
            val speaker = if (msg.role == "user") "User" else "Persona"
            "$speaker: ${msg.text.take(140)}"
        }

        val topics = mutableSetOf<String>()
        messages.forEach { msg ->
            val txt = msg.text.lowercase()
            if (txt.contains("cinta") || txt.contains("sayang") || txt.contains("romantis") || txt.contains("rindu")) topics.add("Romantisme & Kedekatan")
            if (txt.contains("kerja") || txt.contains("projek") || txt.contains("bisnis") || txt.contains("strategi") || txt.contains("eksekutif")) topics.add("Strategi & Pekerjaan")
            if (txt.contains("musyawarah") || txt.contains("rencana") || txt.contains("goro") || txt.contains("koordinasi")) topics.add("Musyawarah & Gotong Royong")
            if (txt.contains("game") || txt.contains("main") || txt.contains("hobi") || txt.contains("santai")) topics.add("Hobi & Rekreasi")
            if (txt.contains("unfiltered") || txt.contains("nsfw") || txt.contains("18+")) topics.add("Mode Khusus & Unfiltered")
        }
        if (topics.isEmpty()) topics.add("Percakapan Umum & Eksplorasi")

        val summaryText = if (total == 0) {
            "Belum ada riwayat percakapan jangka panjang. Hubungan baru dimulai."
        } else {
            "Total $total interaksi tercatat di memori (${userMsgs.size} pesan pengguna, ${modelMsgs.size} balasan persona). " +
                "Fokus topik: ${topics.joinToString(", ")}. " +
                "Konteks & jejak ingatan terakhir:\n$recentSnippets"
        }

        return PersonaLongTermMemorySummary(
            personaId = personaId,
            totalMessages = total,
            userMessageCount = userMsgs.size,
            modelMessageCount = modelMsgs.size,
            memorySummaryText = summaryText,
            keyTopics = topics.toList(),
            lastInteractionTimeMs = lastTime
        )
    }
}
