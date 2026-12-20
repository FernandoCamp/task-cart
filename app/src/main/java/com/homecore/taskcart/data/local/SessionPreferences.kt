package com.homecore.taskcart.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.homecore.taskcart.data.model.TaskCartSettings
import com.homecore.taskcart.data.model.TaskCartUser
import com.homecore.taskcart.data.remote.PkceSession
import com.homecore.taskcart.ui.theme.AppThemeColor
import com.homecore.taskcart.ui.theme.AppThemeMode
import com.homecore.taskcart.ui.theme.AppThemeStyle
import com.homecore.taskcart.ui.theme.ThemeConfig
import java.net.URI
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "taskcart_prefs")

data class StoredSession(
    val serverUrl: String,
    val token: String?,
    val user: TaskCartUser?,
    val settings: TaskCartSettings,
    val themeConfig: ThemeConfig = ThemeConfig(),
    val assistDefaultHour: Int = SessionPreferences.DEFAULT_ASSIST_HOUR,
    val assistModelUrl: String = SessionPreferences.DEFAULT_ASSIST_MODEL_URL,
    val assistAutoDownloadModel: Boolean = true
)

class SessionPreferences(private val context: Context) {

    companion object {
        const val DEFAULT_SERVER_URL = "https://kazooie.tplinkdns.com"
        const val DEFAULT_LAN_URL = "http://192.168.0.56:8090"
        const val DEFAULT_EXTERNAL_URL = "https://kazooie.tplinkdns.com"
        const val DEFAULT_ASSIST_HOUR = 8
        const val DEFAULT_ASSIST_MODEL_URL =
            "https://huggingface.co/litert-community/Qwen2.5-0.5B-Instruct/resolve/main/Qwen2.5-0.5B-Instruct_multi-prefill-seq_q8_ekv1280.task"

        private val KEY_SERVER_URL = stringPreferencesKey("server_url")
        private val KEY_AUTH_TOKEN = stringPreferencesKey("auth_token")
        private val KEY_USER_ID = longPreferencesKey("user_id")
        private val KEY_USER_EMAIL = stringPreferencesKey("user_email")
        private val KEY_USER_NAME = stringPreferencesKey("user_name")
        private val KEY_USER_INITIAL = stringPreferencesKey("user_initial")
        private val KEY_USER_ROLE = stringPreferencesKey("user_role")
        private val KEY_GEOFENCE = booleanPreferencesKey("settings_geofence")
        private val KEY_TIMERS = booleanPreferencesKey("settings_timers")
        private val KEY_RADIUS = intPreferencesKey("settings_radius")
        private val KEY_DAILY_PUSH = booleanPreferencesKey("settings_daily_push")
        private val KEY_SSO_STATE = stringPreferencesKey("sso_state")
        private val KEY_SSO_VERIFIER = stringPreferencesKey("sso_verifier")
        private val KEY_SSO_CHALLENGE = stringPreferencesKey("sso_challenge")
        private val KEY_SSO_SERVER_URL = stringPreferencesKey("sso_server_url")
        private val KEY_THEME_STYLE = stringPreferencesKey("theme_style")
        private val KEY_THEME_COLOR = stringPreferencesKey("theme_color")
        private val KEY_THEME_MODE = stringPreferencesKey("theme_mode")
        private val KEY_LAST_GEO_ALERT_MS = longPreferencesKey("last_geo_alert_ms")
        private val KEY_LAST_GEO_MARKET = stringPreferencesKey("last_geo_market")
        private val KEY_ASSIST_DEFAULT_HOUR = intPreferencesKey("assist_default_hour")
        private val KEY_ASSIST_MODEL_URL = stringPreferencesKey("assist_model_url")
        private val KEY_ASSIST_AUTO_DOWNLOAD = booleanPreferencesKey("assist_auto_download_model")
    }

    val sessionFlow: Flow<StoredSession> = context.dataStore.data.map { prefs ->
        val serverUrl = normalizeServerUrl(prefs[KEY_SERVER_URL] ?: DEFAULT_SERVER_URL)
        val rawToken = prefs[KEY_AUTH_TOKEN]?.takeIf { it.isNotBlank() }
        val token = rawToken?.let { AndroidKeyStoreTokenCipher.decryptOrLegacyPlaintext(it).first }
            ?.takeIf { it.isNotBlank() }
        val userId = prefs[KEY_USER_ID]
        val userEmail = prefs[KEY_USER_EMAIL]
        val userName = prefs[KEY_USER_NAME]
        val userInitial = prefs[KEY_USER_INITIAL]
        val userRole = prefs[KEY_USER_ROLE] ?: "user"

        val user = if (userId != null && !userEmail.isNullOrBlank() && !userName.isNullOrBlank()) {
            TaskCartUser(
                id = userId,
                email = userEmail,
                displayName = userName,
                initial = userInitial ?: userName.take(1).uppercase(),
                role = userRole
            )
        } else {
            null
        }

        val settings = TaskCartSettings(
            backgroundGeofenceEnabled = prefs[KEY_GEOFENCE] ?: true,
            taskTimerAlertsEnabled = prefs[KEY_TIMERS] ?: true,
            supermarketRadiusMeters = prefs[KEY_RADIUS] ?: 250,
            dailyPushEnabled = prefs[KEY_DAILY_PUSH] ?: true
        )

        val themeConfig = ThemeConfig(
            style = AppThemeStyle.fromKey(prefs[KEY_THEME_STYLE]),
            color = AppThemeColor.fromKey(prefs[KEY_THEME_COLOR]),
            mode = AppThemeMode.fromKey(prefs[KEY_THEME_MODE])
        )

        val assistDefaultHour = (prefs[KEY_ASSIST_DEFAULT_HOUR] ?: DEFAULT_ASSIST_HOUR).coerceIn(0, 23)
        val assistModelUrl = prefs[KEY_ASSIST_MODEL_URL]?.takeIf { it.isNotBlank() } ?: DEFAULT_ASSIST_MODEL_URL
        val assistAutoDownloadModel = prefs[KEY_ASSIST_AUTO_DOWNLOAD] ?: true

        StoredSession(
            serverUrl = serverUrl,
            token = token,
            user = user,
            settings = settings,
            themeConfig = themeConfig,
            assistDefaultHour = assistDefaultHour,
            assistModelUrl = assistModelUrl,
            assistAutoDownloadModel = assistAutoDownloadModel
        )
    }

    suspend fun getSnapshot(): StoredSession = sessionFlow.first()

    suspend fun saveLogin(serverUrl: String, token: String, user: TaskCartUser) {
        val normalized = normalizeServerUrl(serverUrl)
        val encryptedToken = AndroidKeyStoreTokenCipher.encrypt(token)
        context.dataStore.edit { prefs ->
            prefs[KEY_SERVER_URL] = normalized
            prefs[KEY_AUTH_TOKEN] = encryptedToken
            prefs[KEY_USER_ID] = user.id
            prefs[KEY_USER_EMAIL] = user.email
            prefs[KEY_USER_NAME] = user.displayName
            prefs[KEY_USER_INITIAL] = user.initial
            prefs[KEY_USER_ROLE] = user.role
        }
    }

    suspend fun saveServerUrl(serverUrl: String) {
        val normalized = normalizeServerUrl(serverUrl)
        context.dataStore.edit { prefs ->
            prefs[KEY_SERVER_URL] = normalized
        }
    }

    suspend fun saveSettings(settings: TaskCartSettings) {
        context.dataStore.edit { prefs ->
            prefs[KEY_GEOFENCE] = settings.backgroundGeofenceEnabled
            prefs[KEY_TIMERS] = settings.taskTimerAlertsEnabled
            prefs[KEY_RADIUS] = settings.supermarketRadiusMeters
            prefs[KEY_DAILY_PUSH] = settings.dailyPushEnabled
        }
    }

    suspend fun saveThemeConfig(config: ThemeConfig) {
        context.dataStore.edit { prefs ->
            prefs[KEY_THEME_STYLE] = config.style.key
            prefs[KEY_THEME_COLOR] = config.color.key
            prefs[KEY_THEME_MODE] = config.mode.key
        }
    }

    suspend fun getLastGeofenceAlert(): Pair<Long, String> {
        val prefs = context.dataStore.data.first()
        val ts = prefs[KEY_LAST_GEO_ALERT_MS] ?: 0L
        val market = prefs[KEY_LAST_GEO_MARKET] ?: ""
        return ts to market
    }

    suspend fun saveLastGeofenceAlert(timestampMillis: Long, supermarketName: String) {
        context.dataStore.edit { prefs ->
            prefs[KEY_LAST_GEO_ALERT_MS] = timestampMillis
            prefs[KEY_LAST_GEO_MARKET] = supermarketName
        }
    }

    suspend fun clearAuth() {
        context.dataStore.edit { prefs ->
            prefs.remove(KEY_AUTH_TOKEN)
            prefs.remove(KEY_USER_ID)
            prefs.remove(KEY_USER_EMAIL)
            prefs.remove(KEY_USER_NAME)
            prefs.remove(KEY_USER_INITIAL)
            prefs.remove(KEY_USER_ROLE)
        }
    }

    suspend fun savePendingSso(session: PkceSession) {
        val encryptedVerifier = AndroidKeyStoreTokenCipher.encrypt(session.codeVerifier)
        context.dataStore.edit { prefs ->
            prefs[KEY_SSO_STATE] = session.state
            prefs[KEY_SSO_VERIFIER] = encryptedVerifier
            prefs[KEY_SSO_CHALLENGE] = session.codeChallenge
            prefs[KEY_SSO_SERVER_URL] = normalizeServerUrl(session.serverUrl)
        }
    }

    suspend fun getPendingSso(): PkceSession? {
        val prefs = context.dataStore.data.first()
        val state = prefs[KEY_SSO_STATE]?.takeIf { it.isNotBlank() } ?: return null
        val rawVerifier = prefs[KEY_SSO_VERIFIER]?.takeIf { it.isNotBlank() } ?: return null
        val verifier = AndroidKeyStoreTokenCipher.decryptOrLegacyPlaintext(rawVerifier).first
            ?.takeIf { it.isNotBlank() }
            ?: return null
        val challenge = prefs[KEY_SSO_CHALLENGE]?.takeIf { it.isNotBlank() } ?: return null
        val serverUrl = normalizeServerUrl(prefs[KEY_SSO_SERVER_URL] ?: DEFAULT_SERVER_URL)
        return PkceSession(state, verifier, challenge, serverUrl)
    }

    suspend fun clearPendingSso() {
        context.dataStore.edit { prefs ->
            prefs.remove(KEY_SSO_STATE)
            prefs.remove(KEY_SSO_VERIFIER)
            prefs.remove(KEY_SSO_CHALLENGE)
            prefs.remove(KEY_SSO_SERVER_URL)
        }
    }

    suspend fun saveAssistDefaultHour(hour: Int) {
        context.dataStore.edit { prefs ->
            prefs[KEY_ASSIST_DEFAULT_HOUR] = hour.coerceIn(0, 23)
        }
    }

    suspend fun saveAssistModelUrl(url: String) {
        val clean = url.trim().ifBlank { DEFAULT_ASSIST_MODEL_URL }
        context.dataStore.edit { prefs ->
            prefs[KEY_ASSIST_MODEL_URL] = clean
        }
    }

    suspend fun saveAssistAutoDownload(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[KEY_ASSIST_AUTO_DOWNLOAD] = enabled
        }
    }
}

private val ALLOWED_CLEARTEXT_HOSTS = setOf("192.168.0.56", "10.0.2.2", "localhost", "127.0.0.1")

fun isAllowedServerUrl(raw: String): Boolean {
    val trimmed = raw.trim().trimEnd('/')
    if (trimmed.isBlank()) return false
    val uri = runCatching { URI(trimmed) }.getOrNull() ?: return false
    if (uri.userInfo != null || uri.rawQuery != null || uri.rawFragment != null) return false
    val host = uri.host?.lowercase() ?: return false
    val scheme = uri.scheme?.lowercase() ?: return false
    return when (scheme) {
        "https" -> true
        "http" -> host in ALLOWED_CLEARTEXT_HOSTS
        else -> false
    }
}

fun normalizeServerUrl(raw: String): String {
    val trimmed = raw.trim().trimEnd('/')
    return if (isAllowedServerUrl(trimmed)) trimmed else SessionPreferences.DEFAULT_SERVER_URL
}
