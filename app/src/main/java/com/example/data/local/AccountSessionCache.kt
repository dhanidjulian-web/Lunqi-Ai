package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.accountCacheDataStore: DataStore<Preferences> by preferencesDataStore(name = "luna_account_cache")

/**
 * Local DataStore cache for NON-SENSITIVE account metadata and cloud-sync status.
 *
 * Authentication tokens and credentials are NEVER stored here; Firebase Auth handles
 * secure session persistence internally and Credential Manager handles silent restore.
 */
data class CachedAccountInfo(
    val lastUid: String = "",
    val lastDisplayName: String = "",
    val lastEmail: String = "",
    val lastPhotoUrl: String = "",
    val lastProviders: String = "",
    val lastEmailVerified: Boolean = false,
    val lastLoginAtMs: Long = 0L,
    val lastSyncedAtMs: Long = 0L,
    val lastSyncedPersonas: Int = 0,
    val lastSyncedMessages: Int = 0
) {
    val hasSavedAccount: Boolean
        get() = lastUid.isNotBlank() && (lastEmail.isNotBlank() || lastDisplayName.isNotBlank())

    val providerDisplayLabel: String
        get() {
            if (lastProviders.isBlank()) return "Akun Cloud"
            val parts = lastProviders.split(",")
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .map { id ->
                    when {
                        id.contains("google", ignoreCase = true) -> "Google"
                        id.contains("github", ignoreCase = true) -> "GitHub"
                        else -> id
                    }
                }
            return parts.distinct().joinToString(" & ").ifBlank { "Akun Cloud" }
        }
}

class AccountSessionCache(context: Context) {
    private val appContext = context.applicationContext

    private val uidKey = stringPreferencesKey("cached_uid")
    private val nameKey = stringPreferencesKey("cached_display_name")
    private val emailKey = stringPreferencesKey("cached_email")
    private val photoKey = stringPreferencesKey("cached_photo_url")
    private val providersKey = stringPreferencesKey("cached_providers")
    private val verifiedKey = booleanPreferencesKey("cached_email_verified")
    private val loginAtKey = longPreferencesKey("cached_last_login_at_ms")
    private val syncedAtKey = longPreferencesKey("cached_last_synced_at_ms")
    private val syncedPersonasKey = intPreferencesKey("cached_last_synced_personas")
    private val syncedMessagesKey = intPreferencesKey("cached_last_synced_messages")

    val cachedAccountFlow: Flow<CachedAccountInfo> = appContext.accountCacheDataStore.data.map { prefs ->
        CachedAccountInfo(
            lastUid = prefs[uidKey] ?: "",
            lastDisplayName = prefs[nameKey] ?: "",
            lastEmail = prefs[emailKey] ?: "",
            lastPhotoUrl = prefs[photoKey] ?: "",
            lastProviders = prefs[providersKey] ?: "",
            lastEmailVerified = prefs[verifiedKey] ?: false,
            lastLoginAtMs = prefs[loginAtKey] ?: 0L,
            lastSyncedAtMs = prefs[syncedAtKey] ?: 0L,
            lastSyncedPersonas = prefs[syncedPersonasKey] ?: 0,
            lastSyncedMessages = prefs[syncedMessagesKey] ?: 0
        )
    }

    suspend fun current(): CachedAccountInfo = cachedAccountFlow.first()

    suspend fun saveSignedInMetadata(
        uid: String,
        displayName: String?,
        email: String?,
        photoUrl: String?,
        authProviders: List<String>,
        emailVerified: Boolean
    ) {
        if (uid.isBlank()) return
        appContext.accountCacheDataStore.edit { prefs ->
            prefs[uidKey] = uid.take(128)
            prefs[nameKey] = displayName.orEmpty().trim().take(120)
            prefs[emailKey] = email.orEmpty().trim().take(160)
            prefs[photoKey] = photoUrl.orEmpty().trim().take(500)
            prefs[providersKey] = authProviders.filter { it.isNotBlank() }.distinct().take(10).joinToString(",")
            prefs[verifiedKey] = emailVerified
            prefs[loginAtKey] = System.currentTimeMillis()
        }
    }

    suspend fun recordSyncCompleted(personasSynced: Int, messagesSynced: Int) {
        appContext.accountCacheDataStore.edit { prefs ->
            prefs[syncedAtKey] = System.currentTimeMillis()
            prefs[syncedPersonasKey] = personasSynced.coerceAtLeast(0)
            prefs[syncedMessagesKey] = messagesSynced.coerceAtLeast(0)
        }
    }

    suspend fun clear() {
        appContext.accountCacheDataStore.edit { prefs -> prefs.clear() }
    }
}
