package com.homecore.taskcart.media.player

import android.content.Context
import android.util.Log
import android.view.Surface
import dev.jdtech.mpv.MPVLib
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class MpvOptions(
    val vo: String = "gpu-next",
    val hwdec: String = "mediacodec",
    val keepOpen: Boolean = true,
    val cacheSecs: Int = 30
)

data class PlayerSnapshot(
    val isReady: Boolean = false,
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val subtitleDelayMs: Long = 0L,
    val activeUrl: String? = null,
    val activeSubtitleUrl: String? = null,
    val nativeAvailable: Boolean = false,
    val statusMessage: String? = null
)

interface MediaPlayerEngine {
    val state: StateFlow<PlayerSnapshot>
    fun initialize(context: Context)
    fun attachSurface(surface: Surface?)
    fun load(url: String, headers: Map<String, String> = emptyMap(), startPositionMs: Long = 0L)
    fun play()
    fun pause()
    fun seekTo(positionMs: Long)
    fun seekBy(deltaMs: Long)
    fun setSubtitleUrl(url: String?)
    fun setSubtitleDelayMs(offsetMs: Long)
    fun release()
}

/**
 * Motor nativo real `libmpv` (`dev.jdtech.mpv:libmpv`) com `vo=gpu-next`,
 * `hwdec=mediacodec`, Direct Play MKV/4K HDR/AV1/HEVC e `sub-delay` ao vivo.
 */
class MpvPlayerEngine(
    private val options: MpvOptions = MpvOptions()
) : MediaPlayerEngine, MPVLib.EventObserver {

    private val _state = MutableStateFlow(PlayerSnapshot())
    override val state: StateFlow<PlayerSnapshot> = _state.asStateFlow()

    @Volatile
    private var mpv: MPVLib? = null

    @Volatile
    private var initialized = false

    @Volatile
    private var currentSurface: Surface? = null

    @Volatile
    private var pendingUrl: String? = null

    @Volatile
    private var pendingStartMs: Long = 0L

    override fun initialize(context: Context) {
        if (initialized) return
        initialized = true
        runCatching {
            val instance = MPVLib.create(context.applicationContext)
            instance.setOptionString("vo", options.vo)
            instance.setOptionString("gpu-context", "android")
            instance.setOptionString("hwdec", options.hwdec)
            instance.setOptionString("hwdec-codecs", "h264,hevc,mpeg4,mpeg2video,vp8,vp9,av1")
            instance.setOptionString("ao", "audiotrack,opensles")
            instance.setOptionString("keep-open", if (options.keepOpen) "yes" else "no")
            instance.setOptionString("cache", "yes")
            instance.setOptionString("demuxer-max-bytes", "64MiB")
            instance.setOptionString("cache-secs", options.cacheSecs.toString())
            instance.setOptionString("sub-auto", "fuzzy")
            instance.init()

            instance.addObserver(this)
            instance.observeProperty("time-pos", MPVLib.MpvFormat.MPV_FORMAT_DOUBLE)
            instance.observeProperty("duration", MPVLib.MpvFormat.MPV_FORMAT_DOUBLE)
            instance.observeProperty("pause", MPVLib.MpvFormat.MPV_FORMAT_FLAG)

            mpv = instance
            currentSurface?.let { surface ->
                if (surface.isValid) {
                    instance.attachSurface(surface)
                    instance.setOptionString("force-window", "yes")
                }
            }

            _state.value = _state.value.copy(
                isReady = true,
                nativeAvailable = true,
                statusMessage = "libmpv pronto (vo=${options.vo}, hwdec=${options.hwdec})"
            )

            pendingUrl?.let { url ->
                pendingUrl = null
                load(url, startPositionMs = pendingStartMs)
            }
        }.onFailure { err ->
            Log.e(TAG, "Falha ao inicializar libmpv", err)
            initialized = false
            _state.value = _state.value.copy(
                isReady = false,
                nativeAvailable = false,
                statusMessage = "Erro libmpv: ${err.message}"
            )
        }
    }

    override fun attachSurface(surface: Surface?) {
        currentSurface = surface
        val instance = mpv ?: return
        runCatching {
            if (surface != null && surface.isValid) {
                instance.attachSurface(surface)
                instance.setPropertyString("vo", options.vo)
            } else {
                instance.setPropertyString("vo", "null")
                instance.detachSurface()
            }
        }.onFailure { err ->
            Log.w(TAG, "attachSurface erro: ${err.message}")
        }
    }

    override fun load(url: String, headers: Map<String, String>, startPositionMs: Long) {
        val instance = mpv
        if (instance == null) {
            pendingUrl = url
            pendingStartMs = startPositionMs
            _state.value = _state.value.copy(activeUrl = url, statusMessage = "Aguardando libmpv...")
            return
        }
        runCatching {
            if (headers.isNotEmpty()) {
                val hdrs = headers.entries.joinToString(",") { "${it.key}: ${it.value}" }
                instance.setOptionString("http-header-fields", hdrs)
            }
            if (startPositionMs > 0L) {
                val secs = startPositionMs / 1000.0
                instance.command(arrayOf("loadfile", url, "replace", "-1", "start=$secs"))
            } else {
                instance.command(arrayOf("loadfile", url, "replace"))
            }
            instance.setPropertyBoolean("pause", false)
            _state.value = _state.value.copy(
                activeUrl = url,
                positionMs = startPositionMs.coerceAtLeast(0L),
                isPlaying = true,
                statusMessage = null
            )
        }.onFailure { err ->
            Log.e(TAG, "Falha ao carregar stream: $url", err)
            _state.value = _state.value.copy(statusMessage = "Erro ao abrir stream: ${err.message}")
        }
    }

    override fun play() {
        runCatching { mpv?.setPropertyBoolean("pause", false) }
        _state.value = _state.value.copy(isPlaying = true)
    }

    override fun pause() {
        runCatching { mpv?.setPropertyBoolean("pause", true) }
        _state.value = _state.value.copy(isPlaying = false)
    }

    override fun seekTo(positionMs: Long) {
        val max = _state.value.durationMs.takeIf { it > 0L } ?: Long.MAX_VALUE
        val clamped = positionMs.coerceIn(0L, max)
        runCatching { mpv?.setPropertyDouble("time-pos", clamped / 1000.0) }
        _state.value = _state.value.copy(positionMs = clamped)
    }

    override fun seekBy(deltaMs: Long) {
        seekTo(_state.value.positionMs + deltaMs)
    }

    override fun setSubtitleUrl(url: String?) {
        _state.value = _state.value.copy(activeSubtitleUrl = url)
        if (!url.isNullOrBlank()) {
            runCatching { mpv?.command(arrayOf("sub-add", url, "select")) }
                .onFailure { Log.w(TAG, "sub-add erro: ${it.message}") }
        }
    }

    override fun setSubtitleDelayMs(offsetMs: Long) {
        runCatching { mpv?.setPropertyDouble("sub-delay", offsetMs / 1000.0) }
        _state.value = _state.value.copy(subtitleDelayMs = offsetMs)
    }

    override fun release() {
        val instance = mpv
        mpv = null
        currentSurface = null
        initialized = false
        pendingUrl = null
        runCatching {
            instance?.removeObserver(this)
            instance?.detachSurface()
            instance?.destroy()
        }
        _state.value = PlayerSnapshot(nativeAvailable = false)
    }

    override fun eventProperty(property: String) = Unit

    override fun eventProperty(property: String, value: Long) = Unit

    override fun eventProperty(property: String, value: String) = Unit

    override fun eventProperty(property: String, value: Boolean) {
        if (property == "pause") {
            _state.value = _state.value.copy(isPlaying = !value)
        }
    }

    override fun eventProperty(property: String, value: Double) {
        when (property) {
            "time-pos" -> _state.value = _state.value.copy(positionMs = (value * 1000.0).toLong().coerceAtLeast(0L))
            "duration" -> _state.value = _state.value.copy(durationMs = (value * 1000.0).toLong().coerceAtLeast(0L))
        }
    }

    override fun event(eventId: Int) = Unit

    override fun eventEndFile(reason: Int, error: Int) {
        if (error != 0) {
            _state.value = _state.value.copy(
                isPlaying = false,
                statusMessage = "Playback encerrado (reason=$reason, err=$error)"
            )
        }
    }

    companion object {
        private const val TAG = "MpvPlayerEngine"
    }
}
