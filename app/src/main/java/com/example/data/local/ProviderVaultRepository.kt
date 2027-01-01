package com.example.data.local

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import android.util.Log
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.ExternalProviderConfig
import com.example.data.model.GEMINI_PROVIDER_ID
import com.example.data.model.ProviderRole
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

private val Context.providerDataStore: DataStore<Preferences> by preferencesDataStore(name = "luna_provider_vault")

class ProviderVaultRepository(context: Context) {
    private val appContext = context.applicationContext
    private val providersKey = stringPreferencesKey("encrypted_providers_json")
    private val activeProviderIdKey = stringPreferencesKey("active_provider_id")
    private fun roleKey(role: ProviderRole) = stringPreferencesKey("active_provider_role_${role.name}")

    companion object {
        private const val TAG = "ProviderVault"
        private const val KEY_ALIAS = "luna_provider_vault_aes_key"
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val GCM_IV_LENGTH = 12
        private const val GCM_TAG_LENGTH = 128

        val builtInGeminiProvider = ExternalProviderConfig(
            id = GEMINI_PROVIDER_ID,
            name = "Google Gemini (Built-in)",
            baseUrl = "Firebase AI Logic · App Check",
            apiKey = "",
            modelId = "gemini-2.5-flash",
            temperature = 0.85f,
            isBuiltInGemini = true,
            lastTestStatus = "Active via Firebase App Check",
            role = ProviderRole.CHAT.name,
            note = "Default bawaan (Chat/Vision/Flash)"
        )
    }

    val providersFlow: Flow<List<ExternalProviderConfig>> =
        appContext.providerDataStore.data.map { prefs ->
            val rawJson = prefs[providersKey]
            val customList = if (rawJson.isNullOrBlank()) emptyList() else decodeProviders(rawJson)
            listOf(builtInGeminiProvider) + customList
        }

    val activeProviderIdFlow: Flow<String> =
        appContext.providerDataStore.data.map { prefs ->
            prefs[activeProviderIdKey] ?: GEMINI_PROVIDER_ID
        }

    val roleDefaultsFlow: Flow<Map<ProviderRole, String>> =
        appContext.providerDataStore.data.map { prefs ->
            buildMap {
                ProviderRole.entries.forEach { role ->
                    prefs[roleKey(role)]?.takeIf { it.isNotBlank() }?.let { put(role, it) }
                }
            }
        }

    suspend fun setActiveProvider(providerId: String) {
        appContext.providerDataStore.edit { prefs ->
            prefs[activeProviderIdKey] = providerId
        }
    }

    suspend fun setActiveProviderForRole(role: ProviderRole, providerId: String) {
        appContext.providerDataStore.edit { prefs ->
            prefs[roleKey(role)] = providerId
            if (role == ProviderRole.CHAT || role == ProviderRole.FLASH || role == ProviderRole.THINKING) {
                prefs[activeProviderIdKey] = providerId
            }
        }
    }

    suspend fun saveProvider(config: ExternalProviderConfig) {
        if (config.isBuiltInGemini) return
        appContext.providerDataStore.edit { prefs ->
            val current = decodeProviders(prefs[providersKey]).toMutableList()
            val index = current.indexOfFirst { it.id == config.id }
            if (index >= 0) {
                current[index] = config
            } else {
                current.add(config)
            }
            prefs[providersKey] = encodeProviders(current)
        }
    }

    suspend fun deleteProvider(providerId: String) {
        if (providerId == GEMINI_PROVIDER_ID) return
        appContext.providerDataStore.edit { prefs ->
            val current = decodeProviders(prefs[providersKey])
                .filterNot { it.id == providerId }
            prefs[providersKey] = encodeProviders(current)
            if (prefs[activeProviderIdKey] == providerId) {
                prefs[activeProviderIdKey] = GEMINI_PROVIDER_ID
            }
            ProviderRole.entries.forEach { role ->
                if (prefs[roleKey(role)] == providerId) {
                    prefs.remove(roleKey(role))
                }
            }
        }
    }

    private fun encodeProviders(list: List<ExternalProviderConfig>): String {
        val array = JSONArray()
        list.forEach { item ->
            val obj = JSONObject().apply {
                put("id", item.id)
                put("name", item.name)
                put("baseUrl", item.baseUrl)
                put("encryptedApiKey", encryptSecret(item.apiKey))
                put("modelId", item.modelId)
                put("temperature", item.temperature.toDouble())
                put("lastTestStatus", item.lastTestStatus ?: "")
                put("lastLatencyMs", item.lastLatencyMs ?: -1L)
                put("role", item.roleEnum().name)
                put("note", item.note)
            }
            array.put(obj)
        }
        return array.toString()
    }

    private fun decodeProviders(raw: String?): List<ExternalProviderConfig> {
        if (raw.isNullOrBlank()) return emptyList()
        return try {
            val array = JSONArray(raw)
            buildList {
                for (i in 0 until array.length()) {
                    val obj = array.getJSONObject(i)
                    val latency = obj.optLong("lastLatencyMs", -1L).takeIf { it >= 0L }
                    val status = obj.optString("lastTestStatus", "").takeIf { it.isNotBlank() }
                    val encryptedKey = obj.optString("encryptedApiKey", "")
                    val role = ProviderRole.fromRaw(obj.optString("role", ProviderRole.CHAT.name)).name
                    val note = obj.optString("note", "")
                    add(
                        ExternalProviderConfig(
                            id = obj.getString("id"),
                            name = obj.getString("name"),
                            baseUrl = obj.getString("baseUrl"),
                            apiKey = decryptSecret(encryptedKey),
                            modelId = obj.getString("modelId"),
                            temperature = obj.optDouble("temperature", 0.8).toFloat(),
                            isBuiltInGemini = false,
                            lastTestStatus = status,
                            lastLatencyMs = latency,
                            role = role,
                            note = note
                        )
                    )
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to decode provider vault", e)
            emptyList()
        }
    }

    private fun getOrCreateKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing

        val keyGenerator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        keyGenerator.init(spec)
        return keyGenerator.generateKey()
    }

    private fun encryptSecret(plainText: String): String {
        if (plainText.isEmpty()) return ""
        return try {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
            val iv = cipher.iv
            val encrypted = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))
            val combined = ByteArray(iv.size + encrypted.size)
            System.arraycopy(iv, 0, combined, 0, iv.size)
            System.arraycopy(encrypted, 0, combined, iv.size, encrypted.size)
            Base64.encodeToString(combined, Base64.NO_WRAP)
        } catch (e: Exception) {
            Log.e(TAG, "Encryption failed", e)
            ""
        }
    }

    private fun decryptSecret(cipherText: String): String {
        if (cipherText.isEmpty()) return ""
        return try {
            val combined = Base64.decode(cipherText, Base64.NO_WRAP)
            if (combined.size <= GCM_IV_LENGTH) return ""
            val iv = combined.copyOfRange(0, GCM_IV_LENGTH)
            val encrypted = combined.copyOfRange(GCM_IV_LENGTH, combined.size)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(GCM_TAG_LENGTH, iv))
            String(cipher.doFinal(encrypted), Charsets.UTF_8)
        } catch (e: Exception) {
            Log.e(TAG, "Decryption failed", e)
            ""
        }
    }
}
