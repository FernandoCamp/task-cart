package com.homecore.taskcart.media.player

import android.content.Context
import android.os.SystemClock
import android.util.Base64
import android.util.Log
import android.view.Surface
import dev.jdtech.mpv.MPVLib
import java.io.File
import java.security.KeyStore
import java.util.Locale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class MpvOptions(
    val vo: String = "gpu-next",
    val hwdec: String = "mediacodec",
    val keepOpen: Boolean = true,
    val cacheSecs: Int = 30
)

data class AudioTrackInfo(
    val id: Int,
    val lang: String? = null,
    val title: String? = null,
    val selected: Boolean = false
)

data class SubtitleTrackInfo(
    val id: Int,
    val lang: String? = null,
    val title: String? = null,
    val codec: String? = null,
    val selected: Boolean = false,
    val isExternal: Boolean = false,
    val streamIndex: Int? = null
)

data class PlayerSnapshot(
    val isReady: Boolean = false,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val videoWidth: Int = 0,
    val videoHeight: Int = 0,
    val subtitleDelayMs: Long = 0L,
    val speed: Float = 1.0f,
    val audioTracks: List<AudioTrackInfo> = emptyList(),
    val selectedAudioTrackId: Int? = null,
    val embeddedSubTracks: List<SubtitleTrackInfo> = emptyList(),
    val activeEmbeddedSubId: Int? = null,
    val activeUrl: String? = null,
    val activeSubtitleUrl: String? = null,
    val nativeAvailable: Boolean = false,
    val eofReached: Boolean = false,
    val statusMessage: String? = null
)

interface MediaPlayerEngine {
    val state: StateFlow<PlayerSnapshot>
    fun initialize(context: Context)
    fun attachSurface(surface: Surface?)
    fun updateSurfaceSize(width: Int, height: Int) {}
    fun load(url: String, headers: Map<String, String> = emptyMap(), startPositionMs: Long = 0L)
    fun play()
    fun pause()
    fun stop() {}
    fun seekTo(positionMs: Long)
    fun seekBy(deltaMs: Long)
    fun setSpeed(speed: Float) {}
    fun setPreferredAudioLangs(langs: List<String>)
    fun setAudioTrack(trackId: Int) {}
    fun refreshAudioTracks() {}
    fun setEmbeddedSubTrack(trackId: Int) {}
    fun setSubtitleUrl(url: String?)
    fun setSubtitleDelayMs(offsetMs: Long)
    fun setSubtitleScale(scale: Float) {}
    fun release()
}

/**
 * Motor nativo real `libmpv` (`dev.jdtech.mpv:libmpv:0.5.1`, pure Java JNI, `arm64-v8a`)
 * com `vo=gpu-next`, `hwdec=mediacodec`, Direct Play MKV/4K HDR/AV1/HEVC e `sub-delay` ao vivo.
 */
class MpvPlayerEngine(
    private val options: MpvOptions = MpvOptions()
) : MediaPlayerEngine, MPVLib.EventObserver {

    private val _state = MutableStateFlow(PlayerSnapshot())
    override val state: StateFlow<PlayerSnapshot> = _state.asStateFlow()

    private val engineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val initLock = Any()

    @Volatile
    private var initialized = false

    @Volatile
    private var initializing = false

    @Volatile
    private var initGeneration = 0

    @Volatile
    private var currentSurface: Surface? = null

    @Volatile
    private var lastSurfaceWidth: Int = 0

    @Volatile
    private var lastSurfaceHeight: Int = 0

    @Volatile
    private var pendingUrl: String? = null

    @Volatile
    private var pendingHeaders: Map<String, String> = emptyMap()

    @Volatile
    private var pendingStartMs: Long = 0L

    @Volatile
    private var fileLoaded: Boolean = false

    @Volatile
    private var hasIssuedLoad: Boolean = false

    @Volatile
    private var awaitingStartFile: Boolean = false

    @Volatile
    private var pendingSubtitlePath: String? = null

    @Volatile
    private var pendingSubtitleDelayMs: Long = 0L

    @Volatile
    private var pendingSubtitleScale: Float = 1.0f

    @Volatile
    private var preferredSubLang: String = "en"

    @Volatile
    private var autoSubEnabled: Boolean = true

    @Volatile
    private var seekInFlight: Boolean = false

    @Volatile
    private var seekIssuedAtMs: Long = 0L

    @Volatile
    private var pendingSeekOriginMs: Long = 0L

    @Volatile
    private var pendingSeekDesiredMs: Long = -1L

    @Volatile
    private var pendingSeekLastRequestedMs: Long = -1L

    @Volatile
    private var pendingSeekDirection: Int = 0

    @Volatile
    private var pendingSeekRetries: Int = 0

    @Volatile
    private var awaitingPostSeekVerify: Boolean = false

    @Volatile
    private var postSeekSettledAtMs: Long = 0L

    private fun clearSeekTracking() {
        seekInFlight = false
        seekIssuedAtMs = 0L
        pendingSeekOriginMs = 0L
        pendingSeekDesiredMs = -1L
        pendingSeekLastRequestedMs = -1L
        pendingSeekDirection = 0
        pendingSeekRetries = 0
        awaitingPostSeekVerify = false
        postSeekSettledAtMs = 0L
    }

    fun setSubtitlePreference(normLang: String, autoEnabled: Boolean) {
        preferredSubLang = normLang
        autoSubEnabled = autoEnabled
    }

    private fun exportSystemCaBundle(context: Context): String? = runCatching {
        val outFile = File(context.filesDir, "mpv-cacert.pem")
        val nowMs = System.currentTimeMillis()
        val ageMs = nowMs - outFile.lastModified()
        if (outFile.exists() && outFile.length() > 1024L && ageMs in 0L..CA_CACHE_MAX_AGE_MS) {
            return@runCatching outFile.absolutePath
        }
        val ks = KeyStore.getInstance("AndroidCAStore").apply { load(null) }
        val sb = StringBuilder()
        val aliases = ks.aliases()
        var count = 0
        while (aliases.hasMoreElements()) {
            val alias = aliases.nextElement()
            val cert = ks.getCertificate(alias) ?: continue
            val encoded = Base64.encodeToString(cert.encoded, Base64.DEFAULT)
            sb.append("-----BEGIN CERTIFICATE-----\n")
            sb.append(encoded)
            if (!encoded.endsWith("\n")) sb.append("\n")
            sb.append("-----END CERTIFICATE-----\n")
            count++
        }
        if (count == 0) return null
        val tmpFile = File(context.filesDir, "mpv-cacert.pem.tmp")
        tmpFile.writeText(sb.toString())
        if (!tmpFile.renameTo(outFile)) {
            outFile.writeText(sb.toString())
            tmpFile.delete()
        }
        Log.i(TAG, "Exported $count system CA certs to ${outFile.absolutePath}")
        outFile.absolutePath
    }.onFailure { err ->
        Log.w(TAG, "Failed to export AndroidCAStore: ${err.message}")
    }.getOrNull()

    private fun ensureSubtitleFontDir(context: Context): String? = runCatching {
        val fontsDir = File(context.filesDir, "mpv-fonts").apply { mkdirs() }
        val dest = File(fontsDir, "Roboto-Regular.ttf")
        if (!dest.exists() || dest.length() < 10_000L) {
            val candidates = listOf(
                File("/system/fonts/Roboto-Regular.ttf"),
                File("/system/fonts/NotoSans-Regular.ttf"),
                File("/system/fonts/DroidSans.ttf")
            )
            val src = candidates.firstOrNull { it.exists() && it.canRead() }
            if (src != null) {
                src.copyTo(dest, overwrite = true)
            }
        }
        val fallback = File(context.filesDir, "subfont.ttf")
        if (dest.exists() && (!fallback.exists() || fallback.length() < 10_000L)) {
            dest.copyTo(fallback, overwrite = true)
        }
        if (dest.exists() && dest.length() > 10_000L) {
            Log.i(TAG, "Subtitle font ready: ${dest.absolutePath} (${dest.length()} bytes)")
            fontsDir.absolutePath
        } else {
            null
        }
    }.onFailure { err ->
        Log.w(TAG, "Failed to setup subtitle font: ${err.message}")
    }.getOrNull()

    override fun initialize(context: Context) {
        val appContext = context.applicationContext
        val myGen: Int
        synchronized(initLock) {
            if (initialized || initializing) return
            initializing = true
            myGen = ++initGeneration
        }
        engineScope.launch {
            runCatching {
                val caBundlePath = exportSystemCaBundle(appContext)
                val fontsDirPath = ensureSubtitleFontDir(appContext)
                synchronized(initLock) {
                    if (myGen != initGeneration) return@launch
                    MPVLib.create(appContext)
                    if (caBundlePath != null) {
                        MPVLib.setOptionString("tls-ca-file", caBundlePath)
                        MPVLib.setOptionString("tls-verify", "yes")
                    }
                    if (fontsDirPath != null) {
                        MPVLib.setOptionString("config", "yes")
                        MPVLib.setOptionString("config-dir", appContext.filesDir.absolutePath)
                        MPVLib.setOptionString("sub-font-provider", "none")
                        MPVLib.setOptionString("sub-fonts-dir", fontsDirPath)
                        MPVLib.setOptionString("sub-font", "Roboto")
                        MPVLib.setOptionString("osd-fonts-dir", fontsDirPath)
                        MPVLib.setOptionString("osd-font", "Roboto")
                        MPVLib.setOptionString("sub-font-size", "69")
                        MPVLib.setOptionString("sub-border-size", "3.0")
                        MPVLib.setOptionString("sub-shadow-offset", "1.5")
                        MPVLib.setOptionString("sub-margin-y", "38")
                    }
                    MPVLib.setOptionString("ytdl", "no")
                    MPVLib.setOptionString("user-agent", "Mozilla/5.0 (Linux; Android 15) HomeCoreMedia/1.0")
                    MPVLib.setOptionString("vo", options.vo)
                    MPVLib.setOptionString("gpu-context", "android")
                    MPVLib.setOptionString("hwdec", options.hwdec)
                    MPVLib.setOptionString("hwdec-codecs", "h264,hevc,mpeg4,mpeg2video,vp8,vp9,av1")
                    MPVLib.setOptionString("ao", "audiotrack,opensles")
                    MPVLib.setOptionString("keep-open", if (options.keepOpen) "yes" else "no")
                    MPVLib.setOptionString("cache", "yes")
                    MPVLib.setOptionString("demuxer-max-bytes", "64MiB")
                    MPVLib.setOptionString("demuxer-max-back-bytes", "64MiB")
                    MPVLib.setOptionString("demuxer-donate-buffer", "yes")
                    MPVLib.setOptionString("cache-secs", options.cacheSecs.toString())
                    MPVLib.setOptionString("keepaspect", "yes")
                    MPVLib.setOptionString("keepaspect-window", "no")
                    MPVLib.setOptionString("hr-seek", "yes")
                    MPVLib.setOptionString("hr-seek-framedrop", "yes")
                    MPVLib.setOptionString("sub-auto", "fuzzy")
                    MPVLib.init()
                    MPVLib.setPropertyDouble("sub-scale", pendingSubtitleScale.toDouble())

                    MPVLib.addObserver(this@MpvPlayerEngine)
                    MPVLib.observeProperty("time-pos", MPVLib.MPV_FORMAT_DOUBLE)
                    MPVLib.observeProperty("duration", MPVLib.MPV_FORMAT_DOUBLE)
                    MPVLib.observeProperty("pause", MPVLib.MPV_FORMAT_FLAG)
                    MPVLib.observeProperty("paused-for-cache", MPVLib.MPV_FORMAT_FLAG)
                    MPVLib.observeProperty("eof-reached", MPVLib.MPV_FORMAT_FLAG)
                    MPVLib.observeProperty("video-params/w", MPVLib.MPV_FORMAT_INT64)
                    MPVLib.observeProperty("video-params/h", MPVLib.MPV_FORMAT_INT64)

                    currentSurface?.let { surface ->
                        if (surface.isValid) {
                            MPVLib.attachSurface(surface)
                            MPVLib.setOptionString("force-window", "yes")
                            if (lastSurfaceWidth > 0 && lastSurfaceHeight > 0) {
                                MPVLib.setPropertyString("android-surface-size", "${lastSurfaceWidth}x${lastSurfaceHeight}")
                            }
                        }
                    }

                    initialized = true
                    initializing = false
                }

                _state.update {
                    it.copy(
                        isReady = true,
                        nativeAvailable = true,
                        statusMessage = null
                    )
                }

                val urlToLoad: String?
                val headersToLoad: Map<String, String>
                val startMsToLoad: Long
                synchronized(initLock) {
                    urlToLoad = pendingUrl
                    headersToLoad = pendingHeaders
                    startMsToLoad = pendingStartMs
                    pendingUrl = null
                    pendingHeaders = emptyMap()
                }
                if (urlToLoad != null) {
                    load(urlToLoad, headers = headersToLoad, startPositionMs = startMsToLoad)
                }
            }.onFailure { err ->
                Log.e(TAG, "Falha ao inicializar libmpv", err)
                synchronized(initLock) {
                    if (myGen == initGeneration) {
                        initialized = false
                        initializing = false
                    }
                }
                _state.update {
                    it.copy(
                        isReady = false,
                        nativeAvailable = false,
                        statusMessage = "Erro libmpv: ${err.message}"
                    )
                }
            }
        }
    }

    override fun attachSurface(surface: Surface?) {
        val isSame = currentSurface === surface
        currentSurface = surface
        if (!initialized) return
        runCatching {
            if (surface != null && surface.isValid) {
                if (!isSame) {
                    MPVLib.attachSurface(surface)
                    MPVLib.setPropertyString("force-window", "yes")
                    MPVLib.setPropertyString("vo", options.vo)
                }
                if (lastSurfaceWidth > 0 && lastSurfaceHeight > 0) {
                    MPVLib.setPropertyString("android-surface-size", "${lastSurfaceWidth}x${lastSurfaceHeight}")
                }
            } else {
                MPVLib.setPropertyString("vo", "null")
                MPVLib.detachSurface()
            }
        }.onFailure { err ->
            Log.w(TAG, "attachSurface erro: ${err.message}")
        }
    }

    override fun updateSurfaceSize(width: Int, height: Int) {
        if (width <= 0 || height <= 0) return
        lastSurfaceWidth = width
        lastSurfaceHeight = height
        if (!initialized) return
        runCatching {
            MPVLib.setPropertyString("android-surface-size", "${width}x${height}")
        }.onFailure { err ->
            Log.w(TAG, "android-surface-size erro: ${err.message}")
        }
    }

    override fun load(url: String, headers: Map<String, String>, startPositionMs: Long) {
        pendingSubtitlePath = null
        pendingSubtitleDelayMs = 0L
        if (!initialized) {
            synchronized(initLock) {
                pendingUrl = url
                pendingHeaders = headers
                pendingStartMs = startPositionMs
            }
            _state.update { it.copy(activeUrl = url, activeSubtitleUrl = null, subtitleDelayMs = 0L, statusMessage = "Carregando vídeo...") }
            return
        }
        runCatching {
            if (headers.isNotEmpty()) {
                val hdrs = headers.entries.joinToString(",") { "${it.key}: ${it.value}" }
                MPVLib.setOptionString("http-header-fields", hdrs)
            }
            awaitingStartFile = hasIssuedLoad
            hasIssuedLoad = true
            fileLoaded = false
            clearSeekTracking()
            if (startPositionMs > 0L) {
                val secs = startPositionMs / 1000.0
                MPVLib.command(arrayOf("loadfile", url, "replace", "-1", "start=$secs"))
            } else {
                MPVLib.command(arrayOf("loadfile", url, "replace"))
            }
            MPVLib.setPropertyBoolean("pause", false)
            MPVLib.setPropertyDouble("speed", _state.value.speed.toDouble())
            _state.update {
                it.copy(
                    activeUrl = url,
                    activeSubtitleUrl = null,
                    subtitleDelayMs = 0L,
                    positionMs = startPositionMs.coerceAtLeast(0L),
                    durationMs = 0L,
                    isPlaying = true,
                    audioTracks = emptyList(),
                    selectedAudioTrackId = null,
                    embeddedSubTracks = emptyList(),
                    activeEmbeddedSubId = null,
                    eofReached = false,
                    statusMessage = null
                )
            }
        }.onFailure { err ->
            Log.e(TAG, "Falha ao carregar stream: $url", err)
            _state.update { it.copy(statusMessage = "Erro ao abrir stream: ${err.message}") }
        }
    }

    override fun play() {
        if (initialized) runCatching { MPVLib.setPropertyBoolean("pause", false) }
        _state.update { it.copy(isPlaying = true) }
    }

    override fun pause() {
        if (initialized) runCatching { MPVLib.setPropertyBoolean("pause", true) }
        _state.update { it.copy(isPlaying = false) }
    }

    override fun stop() {
        synchronized(initLock) {
            pendingUrl = null
            pendingHeaders = emptyMap()
            pendingStartMs = 0L
        }
        pendingSubtitlePath = null
        pendingSubtitleDelayMs = 0L
        fileLoaded = false
        awaitingStartFile = false
        clearSeekTracking()
        if (initialized) {
            runCatching {
                MPVLib.command(arrayOf("stop"))
                MPVLib.setPropertyBoolean("pause", true)
            }.onFailure { err ->
                Log.w(TAG, "stop erro: ${err.message}")
            }
        }
        _state.update {
            it.copy(
                isPlaying = false,
                isBuffering = false,
                activeUrl = null,
                activeSubtitleUrl = null,
                subtitleDelayMs = 0L,
                positionMs = 0L,
                durationMs = 0L,
                audioTracks = emptyList(),
                selectedAudioTrackId = null,
                embeddedSubTracks = emptyList(),
                activeEmbeddedSubId = null,
                eofReached = false,
                statusMessage = null
            )
        }
    }

    private fun issueSeek(
        targetMs: Long,
        desiredMs: Long,
        originMs: Long,
        direction: Int,
        isRetry: Boolean
    ) {
        val max = _state.value.durationMs.takeIf { it > 0L } ?: Long.MAX_VALUE
        val clamped = targetMs.coerceIn(0L, max)
        val desiredClamped = desiredMs.coerceIn(0L, max)
        val shouldClearEof = max != Long.MAX_VALUE && desiredClamped < (max * 90L) / 100L
        seekIssuedAtMs = SystemClock.elapsedRealtime()
        pendingSeekOriginMs = originMs
        pendingSeekDesiredMs = desiredClamped
        pendingSeekLastRequestedMs = clamped
        pendingSeekDirection = direction
        if (!isRetry) {
            pendingSeekRetries = 0
        }
        awaitingPostSeekVerify = false
        seekInFlight = initialized
        if (initialized) {
            val formattedSec = String.format(Locale.US, "%.3f", clamped / 1000.0)
            runCatching {
                MPVLib.command(arrayOf("seek", formattedSec, "absolute+exact"))
            }.onFailure {
                runCatching { MPVLib.setPropertyDouble("time-pos", clamped / 1000.0) }
            }
        }
        _state.update {
            it.copy(
                positionMs = desiredClamped,
                eofReached = if (shouldClearEof) false else it.eofReached
            )
        }
    }

    override fun seekTo(positionMs: Long) {
        val now = SystemClock.elapsedRealtime()
        val max = _state.value.durationMs.takeIf { it > 0L } ?: Long.MAX_VALUE
        val clamped = positionMs.coerceIn(0L, max)
        val originMs = if ((seekInFlight || now - seekIssuedAtMs < 900L) && pendingSeekDesiredMs >= 0L) {
            pendingSeekOriginMs
        } else {
            if (initialized) {
                runCatching { MPVLib.getPropertyDouble("time-pos")?.let { (it * 1000.0).toLong() } }
                    .getOrNull()
                    ?.takeIf { it >= 0L }
                    ?: _state.value.positionMs
            } else {
                _state.value.positionMs
            }
        }
        val direction = when {
            clamped < originMs - 500L -> -1
            clamped > originMs + 500L -> 1
            else -> 0
        }
        issueSeek(
            targetMs = clamped,
            desiredMs = clamped,
            originMs = originMs,
            direction = direction,
            isRetry = false
        )
    }

    override fun seekBy(deltaMs: Long) {
        val now = SystemClock.elapsedRealtime()
        val baseMs = if ((seekInFlight || now - seekIssuedAtMs < 900L) && pendingSeekDesiredMs >= 0L) {
            pendingSeekDesiredMs
        } else if (initialized) {
            runCatching { MPVLib.getPropertyDouble("time-pos")?.let { (it * 1000.0).toLong() } }
                .getOrNull()
                ?.takeIf { it >= 0L }
                ?: _state.value.positionMs
        } else {
            _state.value.positionMs
        }
        seekTo(baseMs + deltaMs)
    }

    override fun setSpeed(speed: Float) {
        val clamped = speed.coerceIn(0.5f, 2.5f)
        if (initialized) runCatching { MPVLib.setPropertyDouble("speed", clamped.toDouble()) }
        _state.update { it.copy(speed = clamped) }
    }

    override fun setPreferredAudioLangs(langs: List<String>) {
        if (!initialized || langs.isEmpty()) return
        val value = langs.joinToString(",")
        runCatching { MPVLib.setPropertyString("alang", value) }
            .onFailure { Log.w(TAG, "alang erro: ${it.message}") }
    }

    override fun setAudioTrack(trackId: Int) {
        if (initialized) {
            runCatching { MPVLib.setPropertyInt("aid", trackId) }
                .onFailure { Log.w(TAG, "aid erro: ${it.message}") }
        }
        _state.update { cur ->
            cur.copy(
                selectedAudioTrackId = trackId,
                audioTracks = cur.audioTracks.map { it.copy(selected = it.id == trackId) }
            )
        }
    }

    override fun refreshAudioTracks() {
        if (!initialized) return
        runCatching {
            val count = MPVLib.getPropertyInt("track-list/count") ?: 0
            val activeAid = MPVLib.getPropertyInt("aid")
            val activeSid = MPVLib.getPropertyInt("sid")
            val found = mutableListOf<AudioTrackInfo>()
            val foundSubs = mutableListOf<SubtitleTrackInfo>()
            for (i in 0 until count) {
                val type = MPVLib.getPropertyString("track-list/$i/type")
                val id = MPVLib.getPropertyInt("track-list/$i/id") ?: continue
                val lang = MPVLib.getPropertyString("track-list/$i/lang")
                val title = MPVLib.getPropertyString("track-list/$i/title")
                when (type) {
                    "audio" -> {
                        val sel = MPVLib.getPropertyBoolean("track-list/$i/selected") == true || id == activeAid
                        found.add(AudioTrackInfo(id = id, lang = lang, title = title, selected = sel))
                    }
                    "sub" -> {
                        val codec = MPVLib.getPropertyString("track-list/$i/codec")
                        val isExt = MPVLib.getPropertyBoolean("track-list/$i/external") == true
                        val sel = MPVLib.getPropertyBoolean("track-list/$i/selected") == true || id == activeSid
                        if (!isExt) {
                            foundSubs.add(
                                SubtitleTrackInfo(
                                    id = id,
                                    lang = lang,
                                    title = title,
                                    codec = codec,
                                    selected = sel,
                                    isExternal = false
                                )
                            )
                        }
                    }
                }
            }
            _state.update {
                it.copy(
                    audioTracks = found,
                    selectedAudioTrackId = found.firstOrNull { a -> a.selected }?.id ?: activeAid,
                    embeddedSubTracks = foundSubs,
                    activeEmbeddedSubId = foundSubs.firstOrNull { s -> s.selected }?.id
                )
            }
        }.onFailure { Log.w(TAG, "refreshAudioTracks erro: ${it.message}") }
    }

    override fun setEmbeddedSubTrack(trackId: Int) {
        pendingSubtitlePath = null
        pendingSubtitleDelayMs = 0L
        if (initialized) {
            runCatching {
                MPVLib.setPropertyInt("sid", trackId)
                MPVLib.setPropertyDouble("sub-delay", 0.0)
            }.onFailure { Log.w(TAG, "sid=$trackId erro: ${it.message}") }
        }
        _state.update { cur ->
            cur.copy(
                embeddedSubTracks = cur.embeddedSubTracks.map { it.copy(selected = it.id == trackId) },
                activeEmbeddedSubId = trackId,
                activeSubtitleUrl = null,
                subtitleDelayMs = 0L
            )
        }
    }

    private fun normalizeTrackSubLang(raw: String?): String {
        val l = raw.orEmpty().trim().lowercase()
        return when {
            l == "por" || l == "pob" || l == "pb" || l.startsWith("pt") || l.contains("portug") -> "pt"
            l == "eng" || l.startsWith("en") || l.contains("english") || l.contains("ingl") -> "en"
            else -> l
        }
    }

    private fun pickBestEmbeddedSub(subs: List<SubtitleTrackInfo>, targetNorm: String): SubtitleTrackInfo? {
        val matching = subs.filter { normalizeTrackSubLang(it.lang) == targetNorm || normalizeTrackSubLang(it.title) == targetNorm }
        if (matching.isEmpty()) return null
        return matching.sortedWith(
            compareByDescending<SubtitleTrackInfo> {
                val c = it.codec.orEmpty().lowercase()
                when {
                    c.contains("subrip") || c.contains("srt") -> 3
                    c.contains("ass") || c.contains("ssa") -> 2
                    else -> 1 // PGS / image-based
                }
            }.thenBy {
                val t = it.title.orEmpty().lowercase()
                if (t.contains("sdh") || t.contains("hi") || t.contains("forced") || t.contains("comment")) 1 else 0
            }
        ).firstOrNull()
    }

    override fun setSubtitleUrl(url: String?) {
        _state.update {
            it.copy(
                activeSubtitleUrl = url,
                activeEmbeddedSubId = if (url != null) null else it.activeEmbeddedSubId
            )
        }
        pendingSubtitlePath = url
        if (!initialized) return
        if (!url.isNullOrBlank()) {
            // If file hasn't finished opening yet, MPV_EVENT_FILE_LOADED will prefer embedded subs first.
            if (fileLoaded) {
                runCatching { MPVLib.command(arrayOf("sub-add", url, "select")) }
                    .onFailure { Log.w(TAG, "sub-add erro: ${it.message}") }
            }
        } else {
            runCatching { MPVLib.setPropertyString("sid", "no") }
                .onFailure { Log.w(TAG, "sid=no erro: ${it.message}") }
            _state.update { it.copy(activeEmbeddedSubId = null) }
        }
    }

    override fun setSubtitleDelayMs(offsetMs: Long) {
        pendingSubtitleDelayMs = offsetMs
        if (initialized) runCatching { MPVLib.setPropertyDouble("sub-delay", -offsetMs / 1000.0) }
        _state.update { it.copy(subtitleDelayMs = offsetMs) }
    }

    override fun setSubtitleScale(scale: Float) {
        val clamped = if (scale.isFinite()) scale.coerceIn(0.6f, 2.0f) else 1.0f
        pendingSubtitleScale = clamped
        if (initialized) {
            runCatching { MPVLib.setPropertyDouble("sub-scale", clamped.toDouble()) }
                .onFailure { Log.w(TAG, "sub-scale erro: ${it.message}") }
        }
    }

    override fun release() {
        val wasInit: Boolean
        synchronized(initLock) {
            initGeneration++
            wasInit = initialized
            currentSurface = null
            initialized = false
            initializing = false
            pendingUrl = null
            pendingHeaders = emptyMap()
        }
        pendingSubtitlePath = null
        pendingSubtitleDelayMs = 0L
        clearSeekTracking()
        if (wasInit) {
            runCatching {
                MPVLib.removeObserver(this)
                MPVLib.detachSurface()
                MPVLib.destroy()
            }
        }
        _state.value = PlayerSnapshot(nativeAvailable = false)
    }

    override fun eventProperty(property: String) = Unit

    override fun eventProperty(property: String, value: Long) {
        when (property) {
            "video-params/w" -> _state.update { it.copy(videoWidth = value.toInt().coerceAtLeast(0)) }
            "video-params/h" -> _state.update { it.copy(videoHeight = value.toInt().coerceAtLeast(0)) }
        }
    }

    override fun eventProperty(property: String, value: String) = Unit

    override fun eventProperty(property: String, value: Boolean) {
        when (property) {
            "pause" -> _state.update { it.copy(isPlaying = !value) }
            "paused-for-cache" -> _state.update { it.copy(isBuffering = value) }
            "eof-reached" -> {
                if (value && fileLoaded) {
                    _state.update { cur ->
                        val finalPos = if (cur.durationMs > 0L) cur.durationMs else cur.positionMs
                        cur.copy(
                            isPlaying = false,
                            positionMs = finalPos,
                            eofReached = true
                        )
                    }
                } else if (!value) {
                    _state.update { cur ->
                        if (cur.eofReached) cur.copy(eofReached = false) else cur
                    }
                }
            }
        }
    }

    override fun eventProperty(property: String, value: Double) {
        when (property) {
            "time-pos" -> {
                val ms = (value * 1000.0).toLong().coerceAtLeast(0L)
                val now = SystemClock.elapsedRealtime()
                if (seekInFlight) {
                    if (now - seekIssuedAtMs < 1_500L) {
                        return
                    }
                    seekInFlight = false
                }
                if (awaitingPostSeekVerify) {
                    if (now - postSeekSettledAtMs >= 1_500L) {
                        awaitingPostSeekVerify = false
                        pendingSeekDirection = 0
                    } else {
                        val retryTarget = computeBackwardSeekOvershootRetryMs(
                            desiredTargetMs = pendingSeekDesiredMs,
                            lastRequestedMs = pendingSeekLastRequestedMs,
                            actualMs = ms,
                            direction = pendingSeekDirection,
                            retries = pendingSeekRetries
                        )
                        if (retryTarget != null) {
                            pendingSeekRetries += 1
                            awaitingPostSeekVerify = false
                            issueSeek(
                                targetMs = retryTarget,
                                desiredMs = pendingSeekDesiredMs,
                                originMs = pendingSeekOriginMs,
                                direction = -1,
                                isRetry = true
                            )
                            return
                        }
                        awaitingPostSeekVerify = false
                        pendingSeekDirection = 0
                    }
                }
                _state.update { cur ->
                    cur.copy(
                        positionMs = ms,
                        statusMessage = if (ms > 0L && cur.statusMessage != null) null else cur.statusMessage
                    )
                }
            }
            "duration" -> {
                val ms = (value * 1000.0).toLong().coerceAtLeast(0L)
                _state.update { cur ->
                    cur.copy(
                        durationMs = ms,
                        statusMessage = if (ms > 0L && cur.statusMessage != null) null else cur.statusMessage
                    )
                }
            }
        }
    }

    @android.annotation.SuppressLint("SwitchIntDef")
    override fun event(eventId: Int) {
        when (eventId) {
            MPVLib.MPV_EVENT_START_FILE -> {
                awaitingStartFile = false
                fileLoaded = false
                clearSeekTracking()
                _state.update { it.copy(isBuffering = false, statusMessage = null) }
            }
            MPVLib.MPV_EVENT_FILE_LOADED -> {
                awaitingStartFile = false
                fileLoaded = true
                val paused = runCatching { MPVLib.getPropertyBoolean("pause") }.getOrNull() ?: false
                _state.update {
                    it.copy(
                        isPlaying = !paused,
                        statusMessage = null
                    )
                }
                refreshAudioTracks()
                // Prefer muxed embedded subtitle in the user's preferred language (100% synced to this exact release!).
                val embeddedMatch = if (autoSubEnabled) {
                    pickBestEmbeddedSub(_state.value.embeddedSubTracks, preferredSubLang)
                } else null
                if (embeddedMatch != null) {
                    Log.i(TAG, "Using embedded subtitle --sid=${embeddedMatch.id} (${embeddedMatch.lang} ${embeddedMatch.codec})")
                    setEmbeddedSubTrack(embeddedMatch.id)
                    return
                }
                // Otherwise attach external cached subtitle and wait for Auto-Sync if needed.
                pendingSubtitlePath?.takeIf { it.isNotBlank() }?.let { subPath ->
                    runCatching {
                        MPVLib.command(arrayOf("sub-add", subPath, "select"))
                        MPVLib.setPropertyDouble("sub-delay", -pendingSubtitleDelayMs / 1000.0)
                    }.onFailure { Log.w(TAG, "deferred sub-add erro: ${it.message}") }
                }
            }
            MPVLib.MPV_EVENT_PLAYBACK_RESTART -> {
                seekInFlight = false
                if (pendingSeekDirection < 0 && pendingSeekDesiredMs >= 0L) {
                    val realMs = runCatching {
                        MPVLib.getPropertyDouble("time-pos")?.let { (it * 1000.0).toLong() }
                    }.getOrNull()
                    if (realMs != null && realMs >= 0L) {
                        val retryTarget = computeBackwardSeekOvershootRetryMs(
                            desiredTargetMs = pendingSeekDesiredMs,
                            lastRequestedMs = pendingSeekLastRequestedMs,
                            actualMs = realMs,
                            direction = pendingSeekDirection,
                            retries = pendingSeekRetries
                        )
                        if (retryTarget != null) {
                            pendingSeekRetries += 1
                            issueSeek(
                                targetMs = retryTarget,
                                desiredMs = pendingSeekDesiredMs,
                                originMs = pendingSeekOriginMs,
                                direction = -1,
                                isRetry = true
                            )
                            return
                        }
                        pendingSeekDirection = 0
                        awaitingPostSeekVerify = false
                    } else {
                        awaitingPostSeekVerify = true
                        postSeekSettledAtMs = SystemClock.elapsedRealtime()
                    }
                }
                val paused = runCatching { MPVLib.getPropertyBoolean("pause") }.getOrNull() ?: false
                _state.update {
                    it.copy(
                        isPlaying = !paused,
                        statusMessage = null
                    )
                }
            }
            MPVLib.MPV_EVENT_END_FILE -> {
                if (awaitingStartFile) {
                    Log.d(TAG, "Ignoring END_FILE from replaced previous stream")
                    return
                }
                val wasLoaded = fileLoaded
                fileLoaded = false
                _state.update { cur ->
                    val reachedEndNaturally = wasLoaded &&
                        cur.durationMs > 0L &&
                        cur.positionMs >= (cur.durationMs * 90L) / 100L
                    cur.copy(
                        isPlaying = false,
                        isBuffering = false,
                        positionMs = if (reachedEndNaturally) cur.durationMs else cur.positionMs,
                        eofReached = reachedEndNaturally || cur.eofReached,
                        statusMessage = if (!wasLoaded && cur.activeUrl != null && cur.durationMs <= 0L) {
                            "Falha ao abrir vídeo — tente outra fonte"
                        } else {
                            cur.statusMessage
                        }
                    )
                }
            }
            else -> Unit
        }
    }

    companion object {
        private const val TAG = "MpvPlayerEngine"
        private const val CA_CACHE_MAX_AGE_MS = 7L * 24L * 60L * 60L * 1000L
    }
}
