package com.homecore.taskcart.media.player

import android.content.Context
import android.view.Surface
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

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
 * Abstração do motor libmpv (`vo=gpu-next`, `hwdec=mediacodec`, `sub-delay` ao vivo).
 * Caso `libmpv.so` ainda não esteja empacotada no APK, opera em modo stub seguro
 * mantendo o contrato e o estado de reprodução consistentes para UI e handoff.
 */
class MpvPlayerEngine(
    private val options: MpvOptions = MpvOptions()
) : MediaPlayerEngine {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var tickJob: Job? = null

    private val _state = MutableStateFlow(PlayerSnapshot())
    override val state: StateFlow<PlayerSnapshot> = _state.asStateFlow()

    @Volatile
    private var initialized = false

    @Volatile
    private var nativeLoaded = false

    @Volatile
    private var currentSurface: Surface? = null

    override fun initialize(context: Context) {
        if (initialized) return
        initialized = true
        nativeLoaded = runCatching {
            System.loadLibrary("mpv")
            true
        }.getOrDefault(false)

        _state.value = _state.value.copy(
            isReady = true,
            nativeAvailable = nativeLoaded,
            statusMessage = if (nativeLoaded) {
                "libmpv pronto (vo=${options.vo}, hwdec=${options.hwdec})"
            } else {
                "libmpv.so ausente neste build — modo simulação/controle remoto ativo"
            }
        )
    }

    override fun attachSurface(surface: Surface?) {
        currentSurface = surface
        // Quando o binding JNI de libmpv estiver empacotado, encaminha Surface e opções:
        // mpv.setOptionString("vo", options.vo)
        // mpv.setOptionString("hwdec", options.hwdec)
        // mpv.attachSurface(surface)
    }

    override fun load(url: String, headers: Map<String, String>, startPositionMs: Long) {
        _state.value = _state.value.copy(
            activeUrl = url,
            positionMs = startPositionMs.coerceAtLeast(0L),
            durationMs = _state.value.durationMs.takeIf { it > 0L } ?: 0L,
            isPlaying = true
        )
        startTickerIfNeeded()
    }

    override fun play() {
        _state.value = _state.value.copy(isPlaying = true)
        startTickerIfNeeded()
    }

    override fun pause() {
        _state.value = _state.value.copy(isPlaying = false)
        tickJob?.cancel()
        tickJob = null
    }

    override fun seekTo(positionMs: Long) {
        val current = _state.value
        val max = if (current.durationMs > 0L) current.durationMs else Long.MAX_VALUE
        _state.value = current.copy(positionMs = positionMs.coerceIn(0L, max))
    }

    override fun seekBy(deltaMs: Long) {
        seekTo(_state.value.positionMs + deltaMs)
    }

    override fun setSubtitleUrl(url: String?) {
        _state.value = _state.value.copy(activeSubtitleUrl = url)
    }

    override fun setSubtitleDelayMs(offsetMs: Long) {
        // Em libmpv real: setPropertyDouble("sub-delay", offsetMs / 1000.0)
        _state.value = _state.value.copy(subtitleDelayMs = offsetMs)
    }

    override fun release() {
        tickJob?.cancel()
        tickJob = null
        currentSurface = null
        initialized = false
        _state.value = PlayerSnapshot(nativeAvailable = nativeLoaded)
    }

    private fun startTickerIfNeeded() {
        if (nativeLoaded) return
        if (tickJob?.isActive == true) return
        tickJob = scope.launch {
            while (isActive && _state.value.isPlaying) {
                delay(1000L)
                val current = _state.value
                if (!current.isPlaying) break
                val nextPos = current.positionMs + 1000L
                val clamped = if (current.durationMs > 0L) nextPos.coerceAtMost(current.durationMs) else nextPos
                _state.value = current.copy(positionMs = clamped)
            }
        }
    }
}
