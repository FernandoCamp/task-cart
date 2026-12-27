package com.homecore.tv

import android.content.Context
import android.content.Intent
import com.homecore.taskcart.media.MediaAuthCredentials
import com.homecore.taskcart.media.MediaAuthProvider
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map

data class TvConfig(
    val serverUrl: String = DEFAULT_DEVICE_SERVER_URL,
    val tvToken: String = "",
    val deviceId: String = DEFAULT_TV_DEVICE_ID,
    val preferredAudioLang: String = "original",
    val preferredSubtitleLang: String = "pt-BR",
    val subtitleScale: Float = DEFAULT_SUBTITLE_SCALE,
    val autoPlayNext: Boolean = true
) {
    companion object {
        const val DEFAULT_DEVICE_SERVER_URL = "http://192.168.0.56:8090"
        const val DEFAULT_TV_DEVICE_ID = "chromecast-tv-lan"
        const val SUBTITLE_SCALE_SMALL = 0.85f
        const val SUBTITLE_SCALE_MEDIUM = 1.0f
        const val SUBTITLE_SCALE_LARGE = 1.25f
        const val DEFAULT_SUBTITLE_SCALE = SUBTITLE_SCALE_MEDIUM
    }
}

fun normalizeSubtitleScale(raw: Float): Float =
    if (raw.isFinite()) raw.coerceIn(0.6f, 2.0f) else TvConfig.DEFAULT_SUBTITLE_SCALE

fun normalizeServerUrl(raw: String, fallback: String = TvConfig.DEFAULT_DEVICE_SERVER_URL): String {
    val trimmed = raw.trim().trimEnd('/')
    if (trimmed.isBlank()) return fallback.trim().trimEnd('/')
    return if (trimmed.startsWith("http://", ignoreCase = true) ||
        trimmed.startsWith("https://", ignoreCase = true)
    ) {
        trimmed
    } else {
        "http://$trimmed"
    }
}

fun resolveTvConfig(
    storedUrl: String?,
    storedToken: String?,
    storedDeviceId: String?,
    storedAudio: String?,
    storedSub: String?,
    storedSubtitleScale: Float? = null,
    storedAutoPlay: Boolean?,
    defaultUrl: String,
    defaultToken: String
): TvConfig {
    val effectiveUrl = storedUrl?.takeIf { it.isNotBlank() } ?: defaultUrl
    val effectiveToken = storedToken?.takeIf { it.isNotBlank() } ?: defaultToken.trim()
    val effectiveDeviceId = storedDeviceId?.trim()?.takeIf { it.isNotBlank() }
        ?: TvConfig.DEFAULT_TV_DEVICE_ID
    return TvConfig(
        serverUrl = normalizeServerUrl(effectiveUrl),
        tvToken = effectiveToken,
        deviceId = effectiveDeviceId,
        preferredAudioLang = storedAudio?.trim()?.takeIf { it.isNotBlank() } ?: "original",
        preferredSubtitleLang = storedSub?.trim()?.takeIf { it.isNotBlank() } ?: "pt-BR",
        subtitleScale = storedSubtitleScale?.let(::normalizeSubtitleScale) ?: TvConfig.DEFAULT_SUBTITLE_SCALE,
        autoPlayNext = storedAutoPlay ?: true
    )
}

fun tokenStatusLabel(token: String): String =
    if (token.isNotBlank()) "Configurado" else "Ausente"

fun mergeProvisioningExtras(
    current: TvConfig,
    extraUrl: String?,
    extraToken: String?,
    extraDeviceId: String?
): TvConfig {
    val nextUrl = extraUrl?.trim()?.takeIf { it.isNotBlank() }?.let { normalizeServerUrl(it) } ?: current.serverUrl
    val nextToken = extraToken?.trim()?.takeIf { it.isNotBlank() } ?: current.tvToken
    val nextDevice = extraDeviceId?.trim()?.takeIf { it.isNotBlank() } ?: current.deviceId
    return current.copy(
        serverUrl = nextUrl,
        tvToken = nextToken,
        deviceId = nextDevice
    )
}

class TvPreferences(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _configFlow = MutableStateFlow(readConfig())
    val configFlow = _configFlow.asStateFlow()

    val currentConfig: TvConfig
        get() = _configFlow.value

    fun readConfig(): TvConfig = resolveTvConfig(
        storedUrl = prefs.getString(KEY_SERVER_URL, null),
        storedToken = prefs.getString(KEY_TV_TOKEN, null),
        storedDeviceId = prefs.getString(KEY_DEVICE_ID, null),
        storedAudio = prefs.getString(KEY_AUDIO_LANG, null),
        storedSub = prefs.getString(KEY_SUB_LANG, null),
        storedSubtitleScale = if (prefs.contains(KEY_SUBTITLE_SCALE)) {
            prefs.getFloat(KEY_SUBTITLE_SCALE, TvConfig.DEFAULT_SUBTITLE_SCALE)
        } else null,
        storedAutoPlay = if (prefs.contains(KEY_AUTO_PLAY_NEXT)) prefs.getBoolean(KEY_AUTO_PLAY_NEXT, true) else null,
        defaultUrl = BuildConfig.DEFAULT_SERVER_URL,
        defaultToken = BuildConfig.DEFAULT_TV_TOKEN
    )

    fun saveConfig(config: TvConfig) {
        val normalized = config.copy(
            serverUrl = normalizeServerUrl(config.serverUrl),
            tvToken = config.tvToken.trim(),
            deviceId = config.deviceId.trim().ifBlank { TvConfig.DEFAULT_TV_DEVICE_ID },
            preferredAudioLang = config.preferredAudioLang.trim().ifBlank { "original" },
            preferredSubtitleLang = config.preferredSubtitleLang.trim().ifBlank { "pt-BR" },
            subtitleScale = normalizeSubtitleScale(config.subtitleScale)
        )
        prefs.edit()
            .putString(KEY_SERVER_URL, normalized.serverUrl)
            .putString(KEY_TV_TOKEN, normalized.tvToken)
            .putString(KEY_DEVICE_ID, normalized.deviceId)
            .putString(KEY_AUDIO_LANG, normalized.preferredAudioLang)
            .putString(KEY_SUB_LANG, normalized.preferredSubtitleLang)
            .putFloat(KEY_SUBTITLE_SCALE, normalized.subtitleScale)
            .putBoolean(KEY_AUTO_PLAY_NEXT, normalized.autoPlayNext)
            .apply()
        _configFlow.value = normalized
    }

    /**
     * Applies optional adb/launch provisioning extras without logging sensitive token contents.
     */
    fun applyProvisioningExtras(intent: Intent?): Boolean {
        if (intent == null) return false
        val extraUrl = intent.getStringExtra(EXTRA_SERVER_URL)
        val extraToken = intent.getStringExtra(EXTRA_TV_TOKEN)
        val extraDevice = intent.getStringExtra(EXTRA_DEVICE_ID)
        if (extraUrl.isNullOrBlank() && extraToken.isNullOrBlank() && extraDevice.isNullOrBlank()) {
            return false
        }
        val merged = mergeProvisioningExtras(currentConfig, extraUrl, extraToken, extraDevice)
        if (merged == currentConfig) return false
        saveConfig(merged)
        return true
    }

    fun asAuthProvider(): MediaAuthProvider = object : MediaAuthProvider {
        override suspend fun getCredentials(): MediaAuthCredentials {
            val cfg = currentConfig
            return MediaAuthCredentials(
                serverUrl = cfg.serverUrl,
                token = cfg.tvToken.takeIf { it.isNotBlank() }
            )
        }

        override fun credentialsFlow(): Flow<MediaAuthCredentials> =
            configFlow.map { cfg ->
                MediaAuthCredentials(
                    serverUrl = cfg.serverUrl,
                    token = cfg.tvToken.takeIf { it.isNotBlank() }
                )
            }
    }

    companion object {
        private const val PREFS_NAME = "homecore_tv_prefs"
        private const val KEY_SERVER_URL = "server_url"
        private const val KEY_TV_TOKEN = "tv_token"
        private const val KEY_DEVICE_ID = "device_id"
        private const val KEY_AUDIO_LANG = "preferred_audio_lang"
        private const val KEY_SUB_LANG = "preferred_subtitle_lang"
        private const val KEY_SUBTITLE_SCALE = "subtitle_scale"
        private const val KEY_AUTO_PLAY_NEXT = "auto_play_next"

        const val EXTRA_SERVER_URL = "server_url"
        const val EXTRA_TV_TOKEN = "tv_token"
        const val EXTRA_DEVICE_ID = "device_id"
    }
}
