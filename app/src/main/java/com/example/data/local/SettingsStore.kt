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
import com.example.ui.theme.ThemePreference
import com.example.ui.theme.VisualStyle
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val Context.catatDataStore: DataStore<Preferences> by preferencesDataStore(name = "catat_uangku_prefs")

enum class LightAiModelOption(
    val modelId: String,
    val displayName: String,
    val description: String,
) {
    HYDROGEN(
        modelId = "gemini-4-hydrogen",
        displayName = "Gemini 4 Hydrogen",
        description = "Model utama flagship — cepat, akurat & seimbang untuk audit keuangan (bawaan)",
    ),
    FLASH_38(
        modelId = "gemini-3.8-flash",
        displayName = "Gemini 3.8 Flash",
        description = "Alternatif responsif untuk evaluasi periodik & cadangan otomatis",
    ),
    FLASH_LITE_35(
        modelId = "gemini-3.5-flash-lite",
        displayName = "Gemini 3.5 Flash-Lite",
        description = "Paling ringan, ultra-cepat & cadangan otomatis saat jaringan/kuota padat",
    ),
}

data class UserPreferences(
    val displayName: String = "Pengguna",
    val avatarKey: String = "anime_portrait",
    val customAvatarPath: String = "",
    val themePreference: ThemePreference = ThemePreference.SYSTEM,
    val visualStyle: VisualStyle = VisualStyle.FINTECH_ANIME,
    val compactRupiah: Boolean = false,
    val pinHash: String = "",
    val aiEnabled: Boolean = true,
    val preferredAuditorModel: LightAiModelOption = LightAiModelOption.HYDROGEN,
    val aiDailyLimit: Int = 25,
    val aiCallsToday: Int = 0,
    val aiCallsDateKey: String = "",
    val remindersEnabled: Boolean = true,
    val maskLockScreenNotification: Boolean = true,
    val lastBackupAtMillis: Long = 0L,
) {
    val isPinEnabled: Boolean get() = pinHash.isNotBlank()
}

class SettingsStore(private val context: Context) {

    private object Keys {
        val DISPLAY_NAME = stringPreferencesKey("display_name")
        val AVATAR_KEY = stringPreferencesKey("avatar_key")
        val CUSTOM_AVATAR_PATH = stringPreferencesKey("custom_avatar_path")
        val THEME_PREF = stringPreferencesKey("theme_pref")
        val VISUAL_STYLE = stringPreferencesKey("visual_style")
        val COMPACT_RUPIAH = booleanPreferencesKey("compact_rupiah")
        val PIN_HASH = stringPreferencesKey("pin_hash")
        val AI_ENABLED = booleanPreferencesKey("ai_enabled")
        val AUDITOR_MODEL = stringPreferencesKey("auditor_model")
        val AI_DAILY_LIMIT = intPreferencesKey("ai_daily_limit")
        val AI_CALLS_TODAY = intPreferencesKey("ai_calls_today")
        val AI_CALLS_DATE = stringPreferencesKey("ai_calls_date")
        val REMINDERS_ENABLED = booleanPreferencesKey("reminders_enabled")
        val MASK_LOCK_SCREEN = booleanPreferencesKey("mask_lock_screen")
        val LAST_BACKUP_AT = longPreferencesKey("last_backup_at")
    }

    val preferences: Flow<UserPreferences> = context.catatDataStore.data.map { prefs ->
        val todayKey = currentDayKey()
        val storedDate = prefs[Keys.AI_CALLS_DATE].orEmpty()
        val callsToday = if (storedDate == todayKey) prefs[Keys.AI_CALLS_TODAY] ?: 0 else 0
        UserPreferences(
            displayName = prefs[Keys.DISPLAY_NAME]?.takeIf { it.isNotBlank() } ?: "Pengguna",
            avatarKey = prefs[Keys.AVATAR_KEY] ?: "anime_portrait",
            customAvatarPath = prefs[Keys.CUSTOM_AVATAR_PATH].orEmpty(),
            themePreference = runCatching {
                ThemePreference.valueOf(prefs[Keys.THEME_PREF] ?: ThemePreference.SYSTEM.name)
            }.getOrDefault(ThemePreference.SYSTEM),
            visualStyle = runCatching {
                VisualStyle.valueOf(prefs[Keys.VISUAL_STYLE] ?: VisualStyle.FINTECH_ANIME.name)
            }.getOrDefault(VisualStyle.FINTECH_ANIME),
            compactRupiah = prefs[Keys.COMPACT_RUPIAH] ?: false,
            pinHash = prefs[Keys.PIN_HASH].orEmpty(),
            aiEnabled = prefs[Keys.AI_ENABLED] ?: true,
            preferredAuditorModel = runCatching {
                LightAiModelOption.valueOf(prefs[Keys.AUDITOR_MODEL] ?: LightAiModelOption.HYDROGEN.name)
            }.getOrDefault(LightAiModelOption.HYDROGEN),
            aiDailyLimit = prefs[Keys.AI_DAILY_LIMIT] ?: 25,
            aiCallsToday = callsToday,
            aiCallsDateKey = todayKey,
            remindersEnabled = prefs[Keys.REMINDERS_ENABLED] ?: true,
            maskLockScreenNotification = prefs[Keys.MASK_LOCK_SCREEN] ?: true,
            lastBackupAtMillis = prefs[Keys.LAST_BACKUP_AT] ?: 0L,
        )
    }

    suspend fun updateProfile(displayName: String, avatarKey: String) {
        context.catatDataStore.edit { prefs ->
            prefs[Keys.DISPLAY_NAME] = displayName.trim().ifBlank { "Pengguna" }
            prefs[Keys.AVATAR_KEY] = avatarKey
        }
    }

    suspend fun updateCustomAvatarPath(path: String) {
        context.catatDataStore.edit { prefs ->
            prefs[Keys.CUSTOM_AVATAR_PATH] = path
        }
    }

    suspend fun restoreProfileFromBackup(
        displayName: String,
        avatarKey: String,
        customAvatarPath: String?,
        themePreference: ThemePreference?,
        visualStyle: VisualStyle?,
    ) {
        context.catatDataStore.edit { prefs ->
            prefs[Keys.DISPLAY_NAME] = displayName.trim().ifBlank { "Pengguna" }
            prefs[Keys.AVATAR_KEY] = avatarKey.trim().ifBlank { "anime_portrait" }
            if (customAvatarPath != null) {
                prefs[Keys.CUSTOM_AVATAR_PATH] = customAvatarPath
            }
            if (themePreference != null) {
                prefs[Keys.THEME_PREF] = themePreference.name
            }
            if (visualStyle != null) {
                prefs[Keys.VISUAL_STYLE] = visualStyle.name
            }
        }
    }

    suspend fun updateTheme(theme: ThemePreference) {
        context.catatDataStore.edit { it[Keys.THEME_PREF] = theme.name }
    }

    suspend fun updateVisualStyle(style: VisualStyle) {
        context.catatDataStore.edit { it[Keys.VISUAL_STYLE] = style.name }
    }

    suspend fun updateCompactRupiah(compact: Boolean) {
        context.catatDataStore.edit { it[Keys.COMPACT_RUPIAH] = compact }
    }

    suspend fun setPin(rawPin: String) {
        context.catatDataStore.edit { prefs ->
            prefs[Keys.PIN_HASH] = if (rawPin.isBlank()) "" else hashPin(rawPin)
        }
    }

    suspend fun updateAiSettings(
        enabled: Boolean,
        model: LightAiModelOption,
        dailyLimit: Int,
    ) {
        context.catatDataStore.edit { prefs ->
            prefs[Keys.AI_ENABLED] = enabled
            prefs[Keys.AUDITOR_MODEL] = model.name
            prefs[Keys.AI_DAILY_LIMIT] = dailyLimit.coerceIn(5, 200)
        }
    }

    suspend fun incrementAiCallCount() {
        val today = currentDayKey()
        context.catatDataStore.edit { prefs ->
            val current = if (prefs[Keys.AI_CALLS_DATE] == today) prefs[Keys.AI_CALLS_TODAY] ?: 0 else 0
            prefs[Keys.AI_CALLS_DATE] = today
            prefs[Keys.AI_CALLS_TODAY] = current + 1
        }
    }

    suspend fun updateNotificationPrefs(remindersEnabled: Boolean, maskLockScreen: Boolean) {
        context.catatDataStore.edit { prefs ->
            prefs[Keys.REMINDERS_ENABLED] = remindersEnabled
            prefs[Keys.MASK_LOCK_SCREEN] = maskLockScreen
        }
    }

    suspend fun recordBackupTimestamp(timestampMillis: Long = System.currentTimeMillis()) {
        context.catatDataStore.edit { it[Keys.LAST_BACKUP_AT] = timestampMillis }
    }

    companion object {
        fun hashPin(rawPin: String): String {
            val digest = MessageDigest.getInstance("SHA-256")
            val bytes = digest.digest("catat_uangku_pin_v1:$rawPin".toByteArray(Charsets.UTF_8))
            return bytes.joinToString("") { "%02x".format(it) }
        }

        fun verifyPin(rawPin: String, storedHash: String): Boolean {
            if (storedHash.isBlank()) return true
            return MessageDigest.isEqual(
                hashPin(rawPin).toByteArray(Charsets.UTF_8),
                storedHash.toByteArray(Charsets.UTF_8),
            )
        }

        private fun currentDayKey(): String =
            SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
    }
}
