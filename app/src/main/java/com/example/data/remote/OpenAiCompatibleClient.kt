package com.example.data.remote

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import com.example.data.model.ChatMessage
import com.example.data.model.ExternalProviderConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.ByteArrayOutputStream
import java.io.InputStreamReader
import java.util.concurrent.TimeUnit

data class DiscoveredModel(
    val id: String,
    val ownedBy: String = "",
    val contextLength: Int? = null
)

data class ByokValidationReport(
    val isValid: Boolean,
    val normalizedBaseUrl: String,
    val isLocalHost: Boolean,
    val baseUrlError: String? = null,
    val apiKeyError: String? = null,
    val warningMessage: String? = null
)

data class ProviderTestResult(
    val success: Boolean,
    val statusCode: Int,
    val latencyMs: Long,
    val discoveredModels: List<String>,
    val message: String,
    val normalizedBaseUrl: String = "",
    val discoveredModelInfos: List<DiscoveredModel> = emptyList(),
    val chatProbePassed: Boolean = false
)

class OpenAiCompatibleClient {
    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    fun normalizeBaseUrl(raw: String): String {
        var cleaned = raw.trim().trimEnd('/')
        val suffixes = listOf(
            "/chat/completions",
            "/completions",
            "/images/generations",
            "/audio/speech",
            "/videos/generations",
            "/models"
        )
        for (suffix in suffixes) {
            if (cleaned.endsWith(suffix, ignoreCase = true)) {
                cleaned = cleaned.dropLast(suffix.length).trimEnd('/')
            }
        }
        return cleaned
    }

    fun validateByokInputs(
        rawBaseUrl: String,
        rawApiKey: String
    ): ByokValidationReport {
        val normalized = normalizeBaseUrl(rawBaseUrl)
        var baseUrlError: String? = null
        var apiKeyError: String? = null
        var warning: String? = null
        var isLocal = false

        if (normalized.isEmpty()) {
            baseUrlError = "Base URL wajib diisi (contoh: https://api.openai.com/v1)."
        } else if (normalized.any { it.isWhitespace() }) {
            baseUrlError = "Base URL tidak boleh mengandung spasi."
        } else if (!normalized.startsWith("http://") && !normalized.startsWith("https://")) {
            baseUrlError = "Base URL harus diawali http:// atau https://"
        } else {
            val parsed = normalized.toHttpUrlOrNull()
            if (parsed == null || parsed.host.isBlank()) {
                baseUrlError = "Format Base URL tidak valid."
            } else {
                val host = parsed.host.lowercase()
                isLocal = host == "localhost" ||
                    host == "127.0.0.1" ||
                    host == "10.0.2.2" ||
                    host.startsWith("192.168.") ||
                    host.startsWith("10.")
                if (!isLocal && parsed.scheme == "http") {
                    warning = "Peringatan: http:// non-lokal tidak terenkripsi. Disarankan https://."
                }
            }
        }

        val cleanKey = rawApiKey.trim()
        if (cleanKey.any { it.isWhitespace() }) {
            apiKeyError = "API Key tidak boleh mengandung spasi atau baris baru."
        } else if (!isLocal && cleanKey.isEmpty() && baseUrlError == null) {
            apiKeyError = "API Key wajib diisi untuk endpoint cloud/remote."
        } else if (!isLocal && cleanKey.isNotEmpty() && cleanKey.length < 8) {
            apiKeyError = "API Key terlalu pendek (minimal 8 karakter)."
        }

        return ByokValidationReport(
            isValid = baseUrlError == null && apiKeyError == null,
            normalizedBaseUrl = normalized,
            isLocalHost = isLocal,
            baseUrlError = baseUrlError,
            apiKeyError = apiKeyError,
            warningMessage = warning
        )
    }

    suspend fun fetchAndValidateEndpoint(
        baseUrl: String,
        apiKey: String,
        preferredModelId: String = ""
    ): ProviderTestResult = withContext(Dispatchers.IO) {
        val validation = validateByokInputs(baseUrl, apiKey)
        if (!validation.isValid) {
            val reason = listOfNotNull(validation.baseUrlError, validation.apiKeyError).joinToString(" ")
            return@withContext ProviderTestResult(
                success = false,
                statusCode = 0,
                latencyMs = 0L,
                discoveredModels = emptyList(),
                message = reason.ifBlank { "Input Base URL atau API Key tidak valid." },
                normalizedBaseUrl = validation.normalizedBaseUrl
            )
        }

        val base = validation.normalizedBaseUrl
        val cleanKey = apiKey.trim()
        val startNs = System.nanoTime()
        try {
            val modelsReqBuilder = Request.Builder()
                .url("$base/models")
                .header("Accept", "application/json")
                .get()
            if (cleanKey.isNotEmpty()) {
                modelsReqBuilder.header("Authorization", "Bearer $cleanKey")
            }

            client.newCall(modelsReqBuilder.build()).execute().use { response ->
                val elapsedMs = (System.nanoTime() - startNs) / 1_000_000L
                val bodyStr = response.body?.string().orEmpty()

                if (response.isSuccessful) {
                    val modelInfos = parseDiscoveredModels(bodyStr)
                    val modelIds = modelInfos.map { it.id }
                    val cleanPreferred = preferredModelId.trim()
                    val matchInfo = when {
                        modelIds.isEmpty() ->
                            "Terhubung (${elapsedMs}ms), namun daftar /models kosong. Anda tetap bisa mengisi Model ID manual."
                        cleanPreferred.isNotEmpty() && cleanPreferred !in modelIds ->
                            "Validasi OK (${modelIds.size} model ditemukan, ${elapsedMs}ms). Catatan: '$cleanPreferred' belum ada di daftar—pilih dari daftar di bawah."
                        else ->
                            "Validasi OK · ${modelIds.size} model tersedia (${elapsedMs}ms)."
                    }
                    return@withContext ProviderTestResult(
                        success = true,
                        statusCode = response.code,
                        latencyMs = elapsedMs,
                        discoveredModels = modelIds,
                        message = matchInfo,
                        normalizedBaseUrl = base,
                        discoveredModelInfos = modelInfos
                    )
                }

                // Some OpenAI-compatible gateways don't implement /models (404/405); try minimal /chat/completions
                if ((response.code == 404 || response.code == 405) && preferredModelId.isNotBlank()) {
                    return@withContext testChatCompletionsPing(
                        base = base,
                        apiKey = cleanKey,
                        modelId = preferredModelId.trim(),
                        startNs = startNs
                    )
                }

                val errMsg = extractErrorMessage(bodyStr, "HTTP ${response.code}")
                val authHint = when (response.code) {
                    401, 403 -> "Autentikasi ditolak (${response.code}): API Key tidak valid atau akses ditolak. $errMsg"
                    404 -> "Endpoint /models tidak ditemukan (404). Periksa akhiran /v1 pada Base URL."
                    else -> "Error endpoint (${response.code}): $errMsg"
                }
                return@withContext ProviderTestResult(
                    success = false,
                    statusCode = response.code,
                    latencyMs = elapsedMs,
                    discoveredModels = emptyList(),
                    message = authHint,
                    normalizedBaseUrl = base
                )
            }
        } catch (e: Exception) {
            val elapsedMs = (System.nanoTime() - startNs) / 1_000_000L
            ProviderTestResult(
                success = false,
                statusCode = 0,
                latencyMs = elapsedMs,
                discoveredModels = emptyList(),
                message = "Koneksi gagal: ${e.localizedMessage ?: "Timeout / host tidak terjangkau"}",
                normalizedBaseUrl = base
            )
        }
    }

    suspend fun testModelCompletion(config: ExternalProviderConfig): ProviderTestResult =
        withContext(Dispatchers.IO) {
            val validation = validateByokInputs(config.baseUrl, config.apiKey)
            if (!validation.isValid) {
                val reason = listOfNotNull(validation.baseUrlError, validation.apiKeyError).joinToString(" ")
                return@withContext ProviderTestResult(
                    success = false,
                    statusCode = 0,
                    latencyMs = 0L,
                    discoveredModels = emptyList(),
                    message = reason,
                    normalizedBaseUrl = validation.normalizedBaseUrl
                )
            }
            val cleanModel = config.modelId.trim()
            if (cleanModel.isEmpty()) {
                return@withContext ProviderTestResult(
                    success = false,
                    statusCode = 0,
                    latencyMs = 0L,
                    discoveredModels = emptyList(),
                    message = "Pilih atau masukkan Model ID terlebih dahulu sebelum menguji chat model.",
                    normalizedBaseUrl = validation.normalizedBaseUrl
                )
            }
            val startNs = System.nanoTime()
            try {
                testChatCompletionsPing(
                    base = validation.normalizedBaseUrl,
                    apiKey = config.apiKey.trim(),
                    modelId = cleanModel,
                    startNs = startNs
                )
            } catch (e: Exception) {
                val elapsedMs = (System.nanoTime() - startNs) / 1_000_000L
                ProviderTestResult(
                    success = false,
                    statusCode = 0,
                    latencyMs = elapsedMs,
                    discoveredModels = emptyList(),
                    message = "Uji chat gagal: ${e.localizedMessage ?: "Error koneksi"}",
                    normalizedBaseUrl = validation.normalizedBaseUrl
                )
            }
        }

    suspend fun testConnection(config: ExternalProviderConfig): ProviderTestResult {
        return fetchAndValidateEndpoint(
            baseUrl = config.baseUrl,
            apiKey = config.apiKey,
            preferredModelId = config.modelId
        )
    }

    private fun testChatCompletionsPing(
        base: String,
        apiKey: String,
        modelId: String,
        startNs: Long
    ): ProviderTestResult {
        val payload = JSONObject().apply {
            put("model", modelId.ifBlank { "gpt-4o-mini" })
            put("max_tokens", 8)
            put("temperature", 0)
            put("messages", JSONArray().apply {
                put(JSONObject().apply {
                    put("role", "user")
                    put("content", "Reply with OK.")
                })
            })
        }
        val reqBuilder = Request.Builder()
            .url("$base/chat/completions")
            .header("Accept", "application/json")
            .post(payload.toString().toRequestBody(jsonMediaType))
        if (apiKey.isNotBlank()) {
            reqBuilder.header("Authorization", "Bearer $apiKey")
        }

        client.newCall(reqBuilder.build()).execute().use { response ->
            val elapsedMs = (System.nanoTime() - startNs) / 1_000_000L
            val bodyStr = response.body?.string().orEmpty()
            return if (response.isSuccessful) {
                val sample = parseUnaryCompletion(bodyStr).trim().take(48)
                val suffix = if (sample.isNotEmpty()) " · Balasan: \"$sample\"" else ""
                ProviderTestResult(
                    success = true,
                    statusCode = response.code,
                    latencyMs = elapsedMs,
                    discoveredModels = listOf(modelId).filter { it.isNotBlank() },
                    message = "Model '$modelId' terverifikasi aktif (${elapsedMs}ms)$suffix",
                    normalizedBaseUrl = base,
                    chatProbePassed = true
                )
            } else {
                val errMsg = extractErrorMessage(bodyStr, "HTTP ${response.code}")
                val statusHint = when (response.code) {
                    401, 403 -> "API Key ditolak (${response.code}): $errMsg"
                    402 -> "Saldo/kredit API habis (402): $errMsg"
                    404 -> "Model '$modelId' atau endpoint /chat/completions tidak ditemukan (404): $errMsg"
                    429 -> "Rate limit / kuota terlampaui (429): $errMsg"
                    else -> "Uji chat ditolak (${response.code}): $errMsg"
                }
                ProviderTestResult(
                    success = false,
                    statusCode = response.code,
                    latencyMs = elapsedMs,
                    discoveredModels = emptyList(),
                    message = statusHint,
                    normalizedBaseUrl = base,
                    chatProbePassed = false
                )
            }
        }
    }

    fun streamChatCompletion(
        config: ExternalProviderConfig,
        systemPrompt: String,
        history: List<ChatMessage>,
        userMessage: String,
        imageBitmap: Bitmap? = null
    ): Flow<String> = flow {
        val base = normalizeBaseUrl(config.baseUrl)
        val messagesArray = JSONArray().apply {
            put(JSONObject().apply {
                put("role", "system")
                put("content", systemPrompt)
            })
            history.takeLast(20).filter { it.text.isNotBlank() }.forEach { msg ->
                put(JSONObject().apply {
                    put("role", if (msg.role == "model") "assistant" else "user")
                    put("content", msg.text)
                })
            }
            if (imageBitmap != null) {
                val encodedImage = encodeBitmapToBase64Jpeg(imageBitmap)
                put(JSONObject().apply {
                    put("role", "user")
                    put("content", JSONArray().apply {
                        put(JSONObject().apply {
                            put("type", "text")
                            put("text", userMessage.ifBlank { "Describe and react to this photo in character." })
                        })
                        put(JSONObject().apply {
                            put("type", "image_url")
                            put("image_url", JSONObject().apply {
                                put("url", "data:image/jpeg;base64,$encodedImage")
                            })
                        })
                    })
                })
            } else {
                put(JSONObject().apply {
                    put("role", "user")
                    put("content", userMessage)
                })
            }
        }

        val payload = JSONObject().apply {
            put("model", config.modelId.ifBlank { "gpt-4o-mini" })
            put("temperature", config.temperature.toDouble())
            put("stream", true)
            put("messages", messagesArray)
        }

        val reqBuilder = Request.Builder()
            .url("$base/chat/completions")
            .header("Accept", "text/event-stream, application/json")
            .post(payload.toString().toRequestBody(jsonMediaType))
        if (config.apiKey.isNotBlank()) {
            reqBuilder.header("Authorization", "Bearer ${config.apiKey.trim()}")
        }

        client.newCall(reqBuilder.build()).execute().use { response ->
            if (!response.isSuccessful) {
                val errBody = response.body?.string().orEmpty()
                val msg = extractErrorMessage(errBody, "HTTP ${response.code}")
                throw IllegalStateException("${config.name} error (${response.code}): $msg")
            }

            val body = response.body ?: throw IllegalStateException("Empty response body.")
            val contentType = response.header("Content-Type").orEmpty().lowercase()

            if ("application/json" in contentType) {
                val raw = body.string()
                val text = parseUnaryCompletion(raw)
                if (text.isBlank()) throw IllegalStateException("Provider returned empty message.")
                emit(text)
                return@use
            }

            val reader = BufferedReader(InputStreamReader(body.byteStream()))
            val accumulated = StringBuilder()
            var line: String?
            while (reader.readLine().also { line = it } != null) {
                val trimmed = line?.trim().orEmpty()
                if (trimmed.isEmpty()) continue
                if (trimmed.startsWith("data:")) {
                    val data = trimmed.removePrefix("data:").trim()
                    if (data == "[DONE]") break
                    val delta = parseStreamDelta(data)
                    if (!delta.isNullOrEmpty()) {
                        accumulated.append(delta)
                        emit(accumulated.toString())
                    }
                } else if (trimmed.startsWith("{")) {
                    // Fallback for providers ignoring stream=true
                    val unary = parseUnaryCompletion(trimmed)
                    if (unary.isNotBlank()) {
                        accumulated.append(unary)
                        emit(accumulated.toString())
                        break
                    }
                }
            }

            if (accumulated.isBlank()) {
                throw IllegalStateException("${config.name} returned an empty response.")
            }
        }
    }.flowOn(Dispatchers.IO)

    suspend fun generateImage(
        config: ExternalProviderConfig,
        prompt: String,
        size: String = "1024x1024",
        imageModelOverride: String? = null
    ): Bitmap = withContext(Dispatchers.IO) {
        val base = normalizeBaseUrl(config.baseUrl)
        val payload = JSONObject().apply {
            put("model", imageModelOverride?.takeIf { it.isNotBlank() } ?: config.modelId.ifBlank { "gpt-image-1" })
            put("prompt", prompt)
            put("n", 1)
            put("size", size)
            put("response_format", "b64_json")
        }

        val reqBuilder = Request.Builder()
            .url("$base/images/generations")
            .post(payload.toString().toRequestBody(jsonMediaType))
        if (config.apiKey.isNotBlank()) {
            reqBuilder.header("Authorization", "Bearer ${config.apiKey.trim()}")
        }

        client.newCall(reqBuilder.build()).execute().use { response ->
            val raw = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                val msg = extractErrorMessage(raw, "HTTP ${response.code}")
                throw IllegalStateException("${config.name} image error (${response.code}): $msg")
            }
            val json = JSONObject(raw)
            val data = json.optJSONArray("data")
                ?: throw IllegalStateException("No image data returned by ${config.name}.")
            if (data.length() == 0) {
                throw IllegalStateException("Empty image data array from ${config.name}.")
            }
            val item = data.getJSONObject(0)
            val b64 = item.optString("b64_json", "")
            if (b64.isNotBlank()) {
                val bytes = Base64.decode(b64, Base64.DEFAULT)
                return@withContext BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                    ?: throw IllegalStateException("Failed to decode base64 image.")
            }
            val url = item.optString("url", "")
            if (url.isNotBlank()) {
                val dlReq = Request.Builder().url(url).get().build()
                client.newCall(dlReq).execute().use { dlResp ->
                    if (!dlResp.isSuccessful) {
                        throw IllegalStateException("Failed to download generated image (${dlResp.code}).")
                    }
                    val bytes = dlResp.body?.bytes()
                        ?: throw IllegalStateException("Empty downloaded image.")
                    return@withContext BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                        ?: throw IllegalStateException("Failed to decode downloaded image.")
                }
            }
            throw IllegalStateException("${config.name} returned neither b64_json nor url.")
        }
    }

    suspend fun synthesizeSpeech(
        config: ExternalProviderConfig,
        text: String,
        voice: String = "nova",
        modelOverride: String = "tts-1",
        voiceStyle: String = ""
    ): ByteArray = withContext(Dispatchers.IO) {
        val base = normalizeBaseUrl(config.baseUrl)
        val cleanText = text
            .replace(Regex("\\*[^*]{1,80}\\*"), "")
            .replace(Regex("[#*_`~]"), "")
            .replace(Regex("\\s+"), " ")
            .trim()
            .take(1500)
        require(cleanText.isNotBlank()) { "Nothing to speak." }

        val payload = JSONObject().apply {
            put("model", modelOverride.ifBlank { "tts-1" })
            put("input", cleanText)
            put("voice", voice.ifBlank { "nova" })
            put("response_format", "wav")
            if (modelOverride.contains("gpt-4o-mini-tts", ignoreCase = true)) {
                put("instructions", buildNaturalVoiceInstructions(voiceStyle))
            }
        }

        val reqBuilder = Request.Builder()
            .url("$base/audio/speech")
            .header("Accept", "audio/wav, audio/mpeg, application/octet-stream")
            .post(payload.toString().toRequestBody(jsonMediaType))
        if (config.apiKey.isNotBlank()) {
            reqBuilder.header("Authorization", "Bearer ${config.apiKey.trim()}")
        }

        client.newCall(reqBuilder.build()).execute().use { response ->
            val bytes = response.body?.bytes() ?: ByteArray(0)
            if (!response.isSuccessful) {
                val rawErr = runCatching { String(bytes, Charsets.UTF_8) }.getOrDefault("")
                val msg = extractErrorMessage(rawErr, "HTTP ${response.code}")
                throw IllegalStateException("${config.name} TTS error (${response.code}): $msg")
            }
            if (bytes.isEmpty()) {
                throw IllegalStateException("${config.name} /audio/speech returned empty audio.")
            }
            bytes
        }
    }

    suspend fun generateVideoBytes(
        config: ExternalProviderConfig,
        prompt: String,
        modelOverride: String = "sora-2"
    ): ByteArray = withContext(Dispatchers.IO) {
        val base = normalizeBaseUrl(config.baseUrl)
        val payload = JSONObject().apply {
            put("model", modelOverride.ifBlank { "sora-2" })
            put("prompt", prompt)
            put("duration", 4)
        }

        val reqBuilder = Request.Builder()
            .url("$base/videos/generations")
            .post(payload.toString().toRequestBody(jsonMediaType))
        if (config.apiKey.isNotBlank()) {
            reqBuilder.header("Authorization", "Bearer ${config.apiKey.trim()}")
        }

        client.newCall(reqBuilder.build()).execute().use { response ->
            val raw = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                val msg = extractErrorMessage(raw, "HTTP ${response.code}")
                throw IllegalStateException("${config.name} video error (${response.code}): $msg")
            }
            val json = JSONObject(raw)
            val data = json.optJSONArray("data")
            val first = if (data != null && data.length() > 0) data.getJSONObject(0) else json
            val b64 = first.optString("b64_json", "")
            if (b64.isNotBlank()) {
                return@withContext Base64.decode(b64, Base64.DEFAULT)
            }
            val url = first.optString("url", "")
            if (url.isNotBlank()) {
                val dlReq = Request.Builder().url(url).get().build()
                client.newCall(dlReq).execute().use { dlResp ->
                    if (!dlResp.isSuccessful) {
                        throw IllegalStateException("Failed to download generated video (${dlResp.code}).")
                    }
                    return@withContext dlResp.body?.bytes()
                        ?: throw IllegalStateException("Empty downloaded video.")
                }
            }
            throw IllegalStateException("${config.name} /videos/generations did not return b64_json or url.")
        }
    }

    internal fun parseDiscoveredModels(raw: String): List<DiscoveredModel> {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return emptyList()
        return try {
            val items: JSONArray = when {
                trimmed.startsWith("[") -> JSONArray(trimmed)
                trimmed.startsWith("{") -> {
                    val obj = JSONObject(trimmed)
                    obj.optJSONArray("data") ?: obj.optJSONArray("models") ?: return emptyList()
                }
                else -> return emptyList()
            }
            val parsed = buildList {
                for (i in 0 until items.length()) {
                    when (val entry = items.opt(i)) {
                        is String -> {
                            if (entry.isNotBlank()) add(DiscoveredModel(id = entry.trim()))
                        }
                        is JSONObject -> {
                            val id = entry.optString("id")
                                .ifBlank { entry.optString("name") }
                                .ifBlank { entry.optString("model") }
                                .trim()
                            if (id.isNotBlank()) {
                                val owner = entry.optString("owned_by", "")
                                    .ifBlank { entry.optString("provider", "") }
                                    .trim()
                                val ctx = entry.optInt("context_length", -1).takeIf { it > 0 }
                                    ?: entry.optInt("context_window", -1).takeIf { it > 0 }
                                add(
                                    DiscoveredModel(
                                        id = id,
                                        ownedBy = owner,
                                        contextLength = ctx
                                    )
                                )
                            }
                        }
                    }
                }
            }
            parsed.distinctBy { it.id }.sortedBy { it.id.lowercase() }
        } catch (_: Exception) {
            emptyList()
        }
    }

    internal fun buildNaturalVoiceInstructions(voiceStyle: String): String =
        buildString {
            append("Speak in a natural, warm, human conversational voice with clear diction, ")
            append("gentle pacing, varied intonation, and short natural pauses. Avoid sounding robotic.")
            voiceStyle.trim().take(200).takeIf { it.isNotBlank() }?.let {
                append(" Match this voice style: ")
                append(it)
                append('.')
            }
        }

    private fun parseStreamDelta(dataJson: String): String? {
        return try {
            val obj = JSONObject(dataJson)
            val choices = obj.optJSONArray("choices") ?: return null
            if (choices.length() == 0) return null
            val first = choices.getJSONObject(0)
            val delta = first.optJSONObject("delta")
            if (delta != null && delta.has("content") && !delta.isNull("content")) {
                delta.optString("content")
            } else {
                first.optJSONObject("message")?.optString("content")
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun parseUnaryCompletion(raw: String): String {
        return try {
            val obj = JSONObject(raw)
            val choices = obj.optJSONArray("choices") ?: return ""
            if (choices.length() == 0) return ""
            choices.getJSONObject(0)
                .optJSONObject("message")
                ?.optString("content")
                .orEmpty()
        } catch (_: Exception) {
            ""
        }
    }

    private fun extractErrorMessage(raw: String, fallback: String): String {
        return try {
            val obj = JSONObject(raw)
            obj.optJSONObject("error")?.optString("message")?.takeIf { it.isNotBlank() }
                ?: obj.optString("message").takeIf { it.isNotBlank() }
                ?: fallback
        } catch (_: Exception) {
            raw.take(160).ifBlank { fallback }
        }
    }

    private fun encodeBitmapToBase64Jpeg(bitmap: Bitmap): String {
        val maxDim = 1024
        val scaled = if (bitmap.width > maxDim || bitmap.height > maxDim) {
            val ratio = maxDim.toFloat() / maxOf(bitmap.width, bitmap.height)
            Bitmap.createScaledBitmap(
                bitmap,
                (bitmap.width * ratio).toInt().coerceAtLeast(1),
                (bitmap.height * ratio).toInt().coerceAtLeast(1),
                true
            )
        } else bitmap
        val out = ByteArrayOutputStream()
        scaled.compress(Bitmap.CompressFormat.JPEG, 82, out)
        return Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
    }
}
