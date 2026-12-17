package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.security.MessageDigest

private val Context.displaySettingsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "layar_tv_display_settings",
)

data class DisplaySettings(
    val showClock: Boolean = true,
    val enableKenBurns: Boolean = true,
    val imageDurationSeconds: Int = 10,
    val logoPath: String? = null,
    val screenName: String = "Layar Utama",
    val adminName: String = "Pengelola Layar",
    val adminEmail: String = "admin@layartv.id",
    val hasSeededSamples: Boolean = false,
)

data class AuthAccountPrefs(
    val adminName: String = "Pengelola Layar",
    val adminEmail: String = "admin@layartv.id",
    val passwordHash: String = hashPassword("admin123"),
    val rememberMe: Boolean = false,
    val isLoggedIn: Boolean = false,
)

fun hashPassword(raw: String): String {
    val digest = MessageDigest.getInstance("SHA-256").digest(raw.toByteArray(Charsets.UTF_8))
    return digest.joinToString("") { "%02x".format(it) }
}

class DisplayPreferencesDataStore(private val context: Context) {

    private object Keys {
        val SHOW_CLOCK = booleanPreferencesKey("show_clock")
        val ENABLE_KEN_BURNS = booleanPreferencesKey("enable_ken_burns")
        val IMAGE_DURATION_SECONDS = intPreferencesKey("image_duration_seconds")
        val LOGO_PATH = stringPreferencesKey("logo_path")
        val SCREEN_NAME = stringPreferencesKey("screen_name")
        val ADMIN_NAME = stringPreferencesKey("admin_name")
        val ADMIN_EMAIL = stringPreferencesKey("admin_email")
        val HAS_SEEDED_SAMPLES = booleanPreferencesKey("has_seeded_samples")
        val PASSWORD_HASH = stringPreferencesKey("password_hash")
        val REMEMBER_ME = booleanPreferencesKey("remember_me")
        val IS_LOGGED_IN = booleanPreferencesKey("is_logged_in")
    }

    val settingsFlow: Flow<DisplaySettings> = context.displaySettingsDataStore.data.map { prefs ->
        DisplaySettings(
            showClock = prefs[Keys.SHOW_CLOCK] ?: true,
            enableKenBurns = prefs[Keys.ENABLE_KEN_BURNS] ?: true,
            imageDurationSeconds = (prefs[Keys.IMAGE_DURATION_SECONDS] ?: 10).coerceIn(3, 300),
            logoPath = prefs[Keys.LOGO_PATH]?.takeIf { it.isNotBlank() },
            screenName = prefs[Keys.SCREEN_NAME] ?: "Layar Utama",
            adminName = prefs[Keys.ADMIN_NAME] ?: "Pengelola Layar",
            adminEmail = prefs[Keys.ADMIN_EMAIL] ?: "admin@layartv.id",
            hasSeededSamples = prefs[Keys.HAS_SEEDED_SAMPLES] ?: false,
        )
    }

    val authAccountFlow: Flow<AuthAccountPrefs> = context.displaySettingsDataStore.data.map { prefs ->
        AuthAccountPrefs(
            adminName = prefs[Keys.ADMIN_NAME] ?: "Pengelola Layar",
            adminEmail = prefs[Keys.ADMIN_EMAIL] ?: "admin@layartv.id",
            passwordHash = prefs[Keys.PASSWORD_HASH] ?: hashPassword("admin123"),
            rememberMe = prefs[Keys.REMEMBER_ME] ?: false,
            isLoggedIn = prefs[Keys.IS_LOGGED_IN] ?: false,
        )
    }

    suspend fun updateDisplayControls(
        showClock: Boolean,
        enableKenBurns: Boolean,
        imageDurationSeconds: Int,
    ) {
        context.displaySettingsDataStore.edit { prefs ->
            prefs[Keys.SHOW_CLOCK] = showClock
            prefs[Keys.ENABLE_KEN_BURNS] = enableKenBurns
            prefs[Keys.IMAGE_DURATION_SECONDS] = imageDurationSeconds.coerceIn(3, 300)
        }
    }

    suspend fun updateSettings(
        showClock: Boolean,
        enableKenBurns: Boolean,
        imageDurationSeconds: Int,
        screenName: String,
        adminName: String,
        adminEmail: String,
    ) {
        context.displaySettingsDataStore.edit { prefs ->
            prefs[Keys.SHOW_CLOCK] = showClock
            prefs[Keys.ENABLE_KEN_BURNS] = enableKenBurns
            prefs[Keys.IMAGE_DURATION_SECONDS] = imageDurationSeconds.coerceIn(3, 300)
            prefs[Keys.SCREEN_NAME] = screenName.trim().ifBlank { "Layar Utama" }
            prefs[Keys.ADMIN_NAME] = adminName.trim().ifBlank { "Pengelola Layar" }
            prefs[Keys.ADMIN_EMAIL] = adminEmail.trim().ifBlank { "admin@layartv.id" }
        }
    }

    suspend fun updateLogoPath(logoPath: String?) {
        context.displaySettingsDataStore.edit { prefs ->
            if (logoPath.isNullOrBlank()) {
                prefs.remove(Keys.LOGO_PATH)
            } else {
                prefs[Keys.LOGO_PATH] = logoPath
            }
        }
    }

    suspend fun markSeeded() {
        context.displaySettingsDataStore.edit { prefs ->
            prefs[Keys.HAS_SEEDED_SAMPLES] = true
        }
    }

    suspend fun saveLoginSession(rememberMe: Boolean, persistLoggedIn: Boolean) {
        context.displaySettingsDataStore.edit { prefs ->
            prefs[Keys.REMEMBER_ME] = rememberMe
            prefs[Keys.IS_LOGGED_IN] = persistLoggedIn
        }
    }

    suspend fun clearLoginSession() {
        context.displaySettingsDataStore.edit { prefs ->
            prefs[Keys.IS_LOGGED_IN] = false
        }
    }
}
