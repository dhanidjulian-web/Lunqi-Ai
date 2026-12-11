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

data class ProviderTestResult(
    val success: Boolean,
    val statusCode: Int,
    val latencyMs: Long,
    val discoveredModels: List<String>,
    val message: String
)

class OpenAiCompatibleClient {
    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    private fun normalizeBaseUrl(raw: String): String {
        return raw.trim().trimEnd('/')
    }

    suspend fun testConnection(config: ExternalProviderConfig): ProviderTestResult =
        withContext(Dispatchers.IO) {
            val base = normalizeBaseUrl(config.baseUrl)
            if (!base.startsWith("http://") && !base.startsWith("https://")) {
                return@withContext ProviderTestResult(
                    success = false,
                    statusCode = 0,
                    latencyMs = 0L,
                    discoveredModels = emptyList(),
                    message = "Base URL must start with http:// or https://"
                )
            }

            val startNs = System.nanoTime()
            try {
                // 1. Try GET /models first
                val modelsReqBuilder = Request.Builder()
                    .url("$base/models")
                    .get()
                if (config.apiKey.isNotBlank()) {
                    modelsReqBuilder.header("Authorization", "Bearer ${config.apiKey.trim()}")
                }

                client.newCall(modelsReqBuilder.build()).execute().use { response ->
                    val elapsedMs = (System.nanoTime() - startNs) / 1_000_000L
                    val bodyStr = response.body?.string().orEmpty()

                    if (response.isSuccessful) {
                        val models = parseModelsList(bodyStr)
                        val matchInfo = if (config.modelId.isNotBlank() && models.isNotEmpty() && config.modelId !in models) {
                            "Connected (${models.size} models found; note '${config.modelId}' not in /models list)."
                        } else {
                            "Connected (${models.size} models available, ${elapsedMs}ms)."
                        }
                        return@withContext ProviderTestResult(
                            success = true,
                            statusCode = response.code,
                            latencyMs = elapsedMs,
                            discoveredModels = models.take(25),
                            message = matchInfo
                        )
                    }

                    // Some OpenAI-compatible gateways don't implement /models (404/405); try minimal /chat/completions
                    if (response.code == 404 || response.code == 405) {
                        return@withContext testChatCompletionsPing(base, config, startNs)
                    }

                    val errMsg = extractErrorMessage(bodyStr, "HTTP ${response.code}")
                    return@withContext ProviderTestResult(
                        success = false,
                        statusCode = response.code,
                        latencyMs = elapsedMs,
                        discoveredModels = emptyList(),
                        message = "Auth/Endpoint error (${response.code}): $errMsg"
                    )
                }
            } catch (e: Exception) {
                val elapsedMs = (System.nanoTime() - startNs) / 1_000_000L
                ProviderTestResult(
                    success = false,
                    statusCode = 0,
                    latencyMs = elapsedMs,
                    discoveredModels = emptyList(),
                    message = e.localizedMessage ?: "Connection failed"
                )
            }
        }

    private fun testChatCompletionsPing(
        base: String,
        config: ExternalProviderConfig,
        startNs: Long
    ): ProviderTestResult {
        val payload = JSONObject().apply {
            put("model", config.modelId.ifBlank { "gpt-4o-mini" })
            put("max_tokens", 8)
            put("messages", JSONArray().apply {
                put(JSONObject().apply {
                    put("role", "user")
                    put("content", "Hi")
                })
            })
        }
        val reqBuilder = Request.Builder()
            .url("$base/chat/completions")
            .post(payload.toString().toRequestBody(jsonMediaType))
        if (config.apiKey.isNotBlank()) {
            reqBuilder.header("Authorization", "Bearer ${config.apiKey.trim()}")
        }

        client.newCall(reqBuilder.build()).execute().use { response ->
            val elapsedMs = (System.nanoTime() - startNs) / 1_000_000L
            val bodyStr = response.body?.string().orEmpty()
            return if (response.isSuccessful) {
                ProviderTestResult(
                    success = true,
                    statusCode = response.code,
                    latencyMs = elapsedMs,
                    discoveredModels = listOf(config.modelId).filter { it.isNotBlank() },
                    message = "Chat endpoint verified (${elapsedMs}ms)."
                )
            } else {
                val errMsg = extractErrorMessage(bodyStr, "HTTP ${response.code}")
                ProviderTestResult(
                    success = false,
                    statusCode = response.code,
                    latencyMs = elapsedMs,
                    discoveredModels = emptyList(),
                    message = "Chat endpoint rejected (${response.code}): $errMsg"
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

    private fun parseModelsList(raw: String): List<String> {
        return try {
            val json = JSONObject(raw)
            val data = json.optJSONArray("data") ?: return emptyList()
            buildList {
                for (i in 0 until data.length()) {
                    val item = data.optJSONObject(i)
                    val id = item?.optString("id").orEmpty()
                    if (id.isNotBlank()) add(id)
                }
            }
        } catch (_: Exception) {
            emptyList()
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
