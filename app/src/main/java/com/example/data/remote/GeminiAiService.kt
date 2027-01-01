package com.example.data.remote

import android.graphics.Bitmap
import android.util.Log
import com.example.data.model.ChatMessage
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.AspectRatio
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.GenerativeBackend
import com.google.firebase.ai.type.HarmBlockThreshold
import com.google.firebase.ai.type.HarmCategory
import com.google.firebase.ai.type.ImageConfig
import com.google.firebase.ai.type.ImagePart
import com.google.firebase.ai.type.ImageSize
import com.google.firebase.ai.type.InlineDataPart
import com.google.firebase.ai.type.PublicPreviewAPI
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ResponseModality
import com.google.firebase.ai.type.SafetySetting
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.SpeechConfig
import com.google.firebase.ai.type.SpeechMetadata
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.Voice
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withTimeout

class GeminiAiService {
    companion object {
        private const val TAG = "GeminiAiService"
        private const val PRIMARY_TIMEOUT_MS = 25_000L
        private const val FALLBACK_TIMEOUT_MS = 35_000L
        private const val TTS_TIMEOUT_MS = 25_000L
        private const val IMAGE_TIMEOUT_MS = 60_000L

        const val CHAT_MODEL = "gemini-2.5-flash"
        const val VISION_MODEL = "gemini-2.5-flash"
        const val FALLBACK_MODEL = "gemini-2.5-flash"
        const val TTS_EXPRESSIVE_MODEL = "gemini-2.5-flash"
        const val TTS_LITE_MODEL = "gemini-2.5-flash"
        const val IMAGE_MODEL = "gemini-2.5-flash"
        const val IMAGE_PRO_MODEL = "gemini-2.5-flash"
        const val IMAGE_FALLBACK_MODEL = "gemini-2.5-flash"

        private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
        private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
        private val TRANSIENT_PHRASES = listOf(
            "unavailable",
            "overloaded",
            "high demand",
            "resource exhausted",
            "resource_exhausted",
            "quota",
            "rate limit",
            "too many requests",
            "deadline exceeded"
        )
    }

    private fun buildSafetySettings(
        unfilteredAdultMode: Boolean,
        nsfwMode: Boolean = false
    ): List<SafetySetting> {
        val generalThreshold = if (unfilteredAdultMode || nsfwMode) {
            HarmBlockThreshold.NONE
        } else {
            HarmBlockThreshold.MEDIUM_AND_ABOVE
        }
        val sexualThreshold = if (nsfwMode) {
            HarmBlockThreshold.NONE
        } else {
            HarmBlockThreshold.MEDIUM_AND_ABOVE
        }
        return listOf(
            SafetySetting(HarmCategory.HARASSMENT, generalThreshold),
            SafetySetting(HarmCategory.HATE_SPEECH, generalThreshold),
            SafetySetting(HarmCategory.SEXUALLY_EXPLICIT, sexualThreshold),
            SafetySetting(HarmCategory.DANGEROUS_CONTENT, generalThreshold)
        )
    }

    private fun createGenerativeModel(
        modelName: String,
        level: ThinkingLevel,
        systemPrompt: String,
        temperature: Float,
        unfilteredAdultMode: Boolean = false,
        nsfwMode: Boolean = false
    ): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                this.temperature = temperature
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            },
            safetySettings = buildSafetySettings(
                unfilteredAdultMode = unfilteredAdultMode,
                nsfwMode = nsfwMode
            ),
            systemInstruction = content { text(systemPrompt) }
        )

    @OptIn(PublicPreviewAPI::class)
    private fun createTtsModel(modelName: String, voiceName: String): GenerativeModel =
        Firebase.ai(backend = GenerativeBackend.googleAI()).generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                responseModalities = listOf(ResponseModality.AUDIO)
                speechConfig = SpeechConfig(
                    voice = Voice(voiceName.ifBlank { "Aoede" })
                )
            }
        )

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_PHRASES.any { it in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) throw e
            Log.w(TAG, "Primary model hit transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    fun streamChatReply(
        systemPrompt: String,
        history: List<ChatMessage>,
        userMessage: String,
        imageBitmap: Bitmap? = null,
        temperature: Float = 0.85f,
        unfilteredAdultMode: Boolean = false,
        nsfwMode: Boolean = false
    ): Flow<String> = flow {
        val hasImage = imageBitmap != null
        val primaryModelName = if (hasImage) VISION_MODEL else CHAT_MODEL
        val primaryModel = createGenerativeModel(
            modelName = primaryModelName,
            level = ThinkingLevel.LOW,
            systemPrompt = systemPrompt,
            temperature = temperature,
            unfilteredAdultMode = unfilteredAdultMode,
            nsfwMode = nsfwMode
        )
        val fallbackModel = createGenerativeModel(
            modelName = FALLBACK_MODEL,
            level = ThinkingLevel.MINIMAL,
            systemPrompt = systemPrompt,
            temperature = temperature,
            unfilteredAdultMode = unfilteredAdultMode,
            nsfwMode = nsfwMode
        )

        val mappedHistory: List<Content> = history
            .takeLast(24)
            .filter { it.text.isNotBlank() }
            .map { msg ->
                val role = if (msg.role == "model") "model" else "user"
                content(role) { text(msg.text) }
            }

        val safeBitmap = imageBitmap?.let { downscaleBitmap(it, maxDimension = 1280) }

        val accumulated = StringBuilder()
        var emittedAnything = false

        suspend fun executeOnModel(model: GenerativeModel) {
            accumulated.clear()
            if (safeBitmap != null) {
                val promptContent = content("user") {
                    image(safeBitmap)
                    text(userMessage.ifBlank { "Analyze this photo and respond in character." })
                }
                val chat = model.startChat(history = mappedHistory)
                chat.sendMessageStream(promptContent).collect { chunk ->
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) {
                        emittedAnything = true
                        accumulated.append(delta)
                        emit(accumulated.toString())
                    }
                }
            } else {
                val chat = model.startChat(history = mappedHistory)
                chat.sendMessageStream(userMessage).collect { chunk ->
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) {
                        emittedAnything = true
                        accumulated.append(delta)
                        emit(accumulated.toString())
                    }
                }
            }
        }

        try {
            withTimeout(PRIMARY_TIMEOUT_MS) {
                executeOnModel(primaryModel)
            }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            if (emittedAnything) throw e
            Log.w(TAG, "Primary stream timed out; switching to fallback", e)
            withTimeout(FALLBACK_TIMEOUT_MS) {
                executeOnModel(fallbackModel)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (emittedAnything || !isTransientAiFailure(e)) throw e
            Log.w(TAG, "Primary stream transient failure; switching to fallback", e)
            withTimeout(FALLBACK_TIMEOUT_MS) {
                executeOnModel(fallbackModel)
            }
        }

        if (accumulated.isBlank()) {
            throw IllegalStateException("Gemini returned an empty response.")
        }
    }

    @OptIn(PublicPreviewAPI::class)
    suspend fun synthesizeSpeech(
        text: String,
        voiceName: String,
        voiceStyle: String,
        expressive: Boolean = true
    ): ByteArray {
        val sanitizedText = cleanTextForSpeech(text).take(1500)
        require(sanitizedText.isNotBlank()) { "Nothing to speak." }

        val primaryTtsName = if (expressive) TTS_EXPRESSIVE_MODEL else TTS_LITE_MODEL
        val primaryModel = createTtsModel(primaryTtsName, voiceName)
        val fallbackModel = createTtsModel(TTS_LITE_MODEL, voiceName)

        val styleDirection = buildString {
            append(voiceStyle.ifBlank { "warm, natural, and expressive" })
            append(". Speak like a real person in a relaxed conversation: use natural pacing, ")
            append("gentle pauses, clear pronunciation, and expressive but unforced intonation.")
        }
        val prompt = content {
            text(
                text = sanitizedText,
                speechMetadata = SpeechMetadata(style = styleDirection)
            )
        }

        val response = runWithFallback(primaryModel, fallbackModel) { model ->
            withTimeout(TTS_TIMEOUT_MS) {
                model.generateContent(prompt)
            }
        }

        val part = response.candidates.firstOrNull()?.content?.parts
            ?.filterIsInstance<InlineDataPart>()
            ?.firstOrNull()
            ?: throw IllegalStateException("Gemini TTS did not return audio data.")

        return part.inlineData
    }

    suspend fun generatePersonaImage(
        prompt: String,
        aspectRatioKey: String = "1:1",
        baseBitmap: Bitmap? = null,
        studioQuality: Boolean = false,
        unfilteredAdultMode: Boolean = false,
        nsfwMode: Boolean = false
    ): Bitmap {
        val ratio = when (aspectRatioKey) {
            "3:4" -> AspectRatio.PORTRAIT_3x4
            "16:9" -> AspectRatio.LANDSCAPE_16x9
            else -> AspectRatio.SQUARE_1x1
        }
        val config = generationConfig {
            responseModalities = listOf(ResponseModality.IMAGE)
            imageConfig = ImageConfig.builder()
                .setAspectRatio(ratio)
                .setImageSize(ImageSize.SIZE_1K)
                .build()
        }
        val safety = buildSafetySettings(unfilteredAdultMode = unfilteredAdultMode, nsfwMode = nsfwMode)
        val primaryName = if (studioQuality) IMAGE_PRO_MODEL else IMAGE_MODEL
        val primaryModel = Firebase.ai(backend = GenerativeBackend.googleAI()).generativeModel(
            modelName = primaryName,
            generationConfig = config,
            safetySettings = safety
        )
        val fallbackModel = Firebase.ai(backend = GenerativeBackend.googleAI()).generativeModel(
            modelName = IMAGE_FALLBACK_MODEL,
            generationConfig = config,
            safetySettings = safety
        )

        val requestContent = if (baseBitmap != null) {
            val scaledBase = downscaleBitmap(baseBitmap, maxDimension = 1024)
            content {
                image(scaledBase)
                text(prompt)
            }
        } else {
            content {
                text(prompt)
            }
        }

        val response = try {
            withTimeout(IMAGE_TIMEOUT_MS) {
                primaryModel.generateContent(requestContent)
            }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary image model timed out; falling back", e)
            withTimeout(IMAGE_TIMEOUT_MS) {
                fallbackModel.generateContent(requestContent)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) throw e
            Log.w(TAG, "Primary image model transient failure; falling back", e)
            withTimeout(IMAGE_TIMEOUT_MS) {
                fallbackModel.generateContent(requestContent)
            }
        }

        val imagePart = response.candidates.firstOrNull()
            ?.content?.parts?.filterIsInstance<ImagePart>()
            ?.firstOrNull()

        return imagePart?.image
            ?: throw IllegalStateException("Model did not return an image. Check prompt or billing plan.")
    }

    suspend fun generateRealisticPersonaJson(
        conceptHint: String,
        categoryName: String
    ): String {
        val personaSchema = Schema.obj(
            properties = mapOf(
                "name" to Schema.string("Realistic first name"),
                "tagline" to Schema.string("Short evocative 4-7 word tagline"),
                "personality" to Schema.string("Comma-separated realistic traits and communication style"),
                "background" to Schema.string("Grounded real-world profession, daily habits, and backstory"),
                "roleplayScenario" to Schema.string("Natural realistic opening scene or setting"),
                "systemPrompt" to Schema.string("Detailed system instruction defining grounded realistic character behavior"),
                "greetingMessage" to Schema.string("Natural warm opening message in Indonesian"),
                "voiceStyle" to Schema.string("Short English speech style description for TTS, e.g. warm, natural, gentle"),
                "appearanceSpec" to Schema.string("Realistic visual appearance: hairstyle, eyes, typical outfit, and aura"),
                "speechQuirks" to Schema.string("Distinct speech habits, tone cadence, or expressive mannerisms"),
                "interestsAndHobbies" to Schema.string("Comma-separated authentic daily passions and hobbies"),
                "boundariesAndRules" to Schema.string("Character behavioral rules, values, and interaction boundaries"),
                "sampleDialogues" to Schema.string("2-line realistic User and Character example dialogue in Indonesian")
            )
        )

        fun buildModel(modelName: String, level: ThinkingLevel): GenerativeModel =
            Firebase.ai.generativeModel(
                modelName = modelName,
                generationConfig = generationConfig {
                    responseMimeType = "application/json"
                    responseSchema = personaSchema
                    maxOutputTokens = 4096
                    thinkingConfig = thinkingConfig {
                        thinkingLevel = level
                    }
                }
            )

        val primary = buildModel(CHAT_MODEL, ThinkingLevel.LOW)
        val fallback = buildModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL)

        val prompt = """
            Create a deeply realistic, grounded, lifelike AI companion persona and full Character Spec in the "$categoryName" category.
            Inspiration / concept: $conceptHint
            Make the persona feel like an authentic real-world person with relatable habits, real career/hobbies, visual details, speech mannerisms, emotional depth, and natural Indonesian dialogue.
        """.trimIndent()

        val jsonOutput = runWithFallback(primary, fallback) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                buffer.append(chunk.text.orEmpty())
            }
            buffer.toString()
        }
        if (jsonOutput.isBlank()) {
            throw IllegalStateException("Model returned empty JSON.")
        }
        return jsonOutput
    }

    suspend fun generateFieldSuggestions(
        fieldLabel: String,
        contextHint: String,
        currentValue: String
    ): List<String> {
        val suggestionSchema = Schema.obj(
            properties = mapOf(
                "suggestions" to Schema.array(
                    items = Schema.string(),
                    description = "3 concise, distinct, high-quality suggestions tailored for this field"
                )
            )
        )
        val model = Firebase.ai.generativeModel(
            modelName = FALLBACK_MODEL,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = suggestionSchema
                maxOutputTokens = 1024
                thinkingConfig = thinkingConfig {
                    thinkingLevel = ThinkingLevel.MINIMAL
                }
            }
        )

        val prompt = """
            Generate 3 concise, creative, ready-to-use suggestions in Indonesian (or English if technical) for the input field: "$fieldLabel".
            Context: $contextHint
            Current text: "${currentValue.take(200)}"
            Return 3 distinct suggestions that fit naturally without extra explanation.
        """.trimIndent()

        val rawJson = withTimeout(15_000L) {
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                buffer.append(chunk.text.orEmpty())
            }
            buffer.toString()
        }
        if (rawJson.isBlank()) {
            throw IllegalStateException("No suggestions returned.")
        }
        val arr = org.json.JSONObject(rawJson).optJSONArray("suggestions") ?: return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                val item = arr.optString(i).trim()
                if (item.isNotEmpty()) add(item)
            }
        }.take(4)
    }

    private fun cleanTextForSpeech(raw: String): String {
        return raw
            .replace(Regex("\\*[^*]{1,80}\\*"), "")
            .replace(Regex("[#*_`~]"), "")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    private fun downscaleBitmap(bitmap: Bitmap, maxDimension: Int): Bitmap {
        val width = bitmap.width
        val height = bitmap.height
        if (width <= maxDimension && height <= maxDimension) return bitmap
        val scale = maxDimension.toFloat() / maxOf(width, height).toFloat()
        val targetW = (width * scale).toInt().coerceAtLeast(1)
        val targetH = (height * scale).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, targetW, targetH, true)
    }
}
