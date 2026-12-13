package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.util.Calendar
import java.util.Locale

private val Context.guestQuotaDataStore: DataStore<Preferences> by preferencesDataStore(name = "luna_guest_quota")

object GuestLimits {
    const val MAX_CUSTOM_PERSONAS = 1
    const val MAX_DAILY_MESSAGES = 15
    const val MAX_DAILY_CALLS = 3
    const val MAX_DAILY_STUDIO_IMAGES = 2
    const val MAX_EXTERNAL_PROVIDERS = 1
    const val ALLOW_VIDEO_REEL_EXPORT_IN_GUEST = false
}

data class GuestUsageSnapshot(
    val dayKey: String = "",
    val messagesSentToday: Int = 0,
    val callsStartedToday: Int = 0,
    val studioImagesToday: Int = 0
) {
    val remainingMessages: Int get() = (GuestLimits.MAX_DAILY_MESSAGES - messagesSentToday).coerceAtLeast(0)
    val remainingCalls: Int get() = (GuestLimits.MAX_DAILY_CALLS - callsStartedToday).coerceAtLeast(0)
    val remainingStudioImages: Int get() = (GuestLimits.MAX_DAILY_STUDIO_IMAGES - studioImagesToday).coerceAtLeast(0)
}

class GuestQuotaManager(context: Context) {
    private val appContext = context.applicationContext

    private val dayKeyPref = stringPreferencesKey("quota_day_key")
    private val messagesCountPref = intPreferencesKey("quota_messages_today")
    private val callsCountPref = intPreferencesKey("quota_calls_today")
    private val studioImagesCountPref = intPreferencesKey("quota_studio_images_today")

    val usageFlow: Flow<GuestUsageSnapshot> = appContext.guestQuotaDataStore.data.map { prefs ->
        val today = currentDayKey()
        if (prefs[dayKeyPref] != today) {
            GuestUsageSnapshot(dayKey = today)
        } else {
            GuestUsageSnapshot(
                dayKey = today,
                messagesSentToday = prefs[messagesCountPref] ?: 0,
                callsStartedToday = prefs[callsCountPref] ?: 0,
                studioImagesToday = prefs[studioImagesCountPref] ?: 0
            )
        }
    }

    suspend fun currentUsage(): GuestUsageSnapshot = usageFlow.first()

    suspend fun tryConsumeMessageQuota(): Boolean {
        val today = currentDayKey()
        var allowed = false
        appContext.guestQuotaDataStore.edit { prefs ->
            val savedDay = prefs[dayKeyPref]
            val current = if (savedDay == today) (prefs[messagesCountPref] ?: 0) else 0
            if (current < GuestLimits.MAX_DAILY_MESSAGES) {
                prefs[dayKeyPref] = today
                prefs[messagesCountPref] = current + 1
                if (savedDay != today) {
                    prefs[callsCountPref] = 0
                    prefs[studioImagesCountPref] = 0
                }
                allowed = true
            }
        }
        return allowed
    }

    suspend fun tryConsumeCallQuota(): Boolean {
        val today = currentDayKey()
        var allowed = false
        appContext.guestQuotaDataStore.edit { prefs ->
            val savedDay = prefs[dayKeyPref]
            val current = if (savedDay == today) (prefs[callsCountPref] ?: 0) else 0
            if (current < GuestLimits.MAX_DAILY_CALLS) {
                prefs[dayKeyPref] = today
                prefs[callsCountPref] = current + 1
                if (savedDay != today) {
                    prefs[messagesCountPref] = 0
                    prefs[studioImagesCountPref] = 0
                }
                allowed = true
            }
        }
        return allowed
    }

    suspend fun tryConsumeStudioImageQuota(): Boolean {
        val today = currentDayKey()
        var allowed = false
        appContext.guestQuotaDataStore.edit { prefs ->
            val savedDay = prefs[dayKeyPref]
            val current = if (savedDay == today) (prefs[studioImagesCountPref] ?: 0) else 0
            if (current < GuestLimits.MAX_DAILY_STUDIO_IMAGES) {
                prefs[dayKeyPref] = today
                prefs[studioImagesCountPref] = current + 1
                if (savedDay != today) {
                    prefs[messagesCountPref] = 0
                    prefs[callsCountPref] = 0
                }
                allowed = true
            }
        }
        return allowed
    }

    companion object {
        fun currentDayKey(): String {
            val cal = Calendar.getInstance()
            return String.format(
                Locale.US,
                "%04d-%02d-%02d",
                cal.get(Calendar.YEAR),
                cal.get(Calendar.MONTH) + 1,
                cal.get(Calendar.DAY_OF_MONTH)
            )
        }
    }
}
