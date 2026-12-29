package com.homecore.taskcart.media.ui

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.homecore.taskcart.media.clip.ClipExportRequestParams
import com.homecore.taskcart.media.clip.ClipExportStage
import com.homecore.taskcart.media.clip.ClipExportState
import com.homecore.taskcart.media.clip.ClipSelection
import com.homecore.taskcart.media.clip.MediaClipManager
import com.homecore.taskcart.media.clip.buildClipFilename
import com.homecore.taskcart.media.data.ControlCommandPayload
import com.homecore.taskcart.media.data.HandoffRequestPayload
import com.homecore.taskcart.media.data.MediaApiClient
import com.homecore.taskcart.media.data.MediaApiException
import com.homecore.taskcart.media.data.MediaConfig
import com.homecore.taskcart.media.data.MediaConfigPatch
import com.homecore.taskcart.media.data.MediaDeviceInfo
import com.homecore.taskcart.media.data.MediaEpisode
import com.homecore.taskcart.media.data.MediaLocalPreferences
import com.homecore.taskcart.media.data.MediaRecommendationShelf
import com.homecore.taskcart.media.data.MediaRecommendationsResponse
import com.homecore.taskcart.media.data.MediaResolveRequest
import com.homecore.taskcart.media.data.MediaStream
import com.homecore.taskcart.media.data.MediaSubtitle
import com.homecore.taskcart.media.data.MediaSubtitleSyncRequest
import com.homecore.taskcart.media.data.MediaTasteProfile
import com.homecore.taskcart.media.data.MediaTelemetryClient
import com.homecore.taskcart.media.data.MediaTitleDetail
import com.homecore.taskcart.media.data.MediaTitleSummary
import com.homecore.taskcart.media.data.MediaWsClient
import com.homecore.taskcart.media.data.MediaWsEvent
import com.homecore.taskcart.media.data.PlaybackStatePayload
import com.homecore.taskcart.media.data.ResolvedSubtitleBinding
import com.homecore.taskcart.media.data.SubtitleSwitchPayload
import com.homecore.taskcart.media.data.WatchHistoryEntry
import com.homecore.taskcart.media.data.WatchProgressUpdate
import com.homecore.taskcart.media.download.DeviceCodecCapabilities
import com.homecore.taskcart.media.download.DownloadCodecPolicy
import com.homecore.taskcart.media.download.DownloadItem
import com.homecore.taskcart.media.download.MediaDownloadManager
import com.homecore.taskcart.media.player.AudioTrackInfo
import com.homecore.taskcart.media.player.MediaPlayerEngine
import com.homecore.taskcart.media.player.PlayerSnapshot
import com.homecore.taskcart.media.player.SubtitleTrackInfo
import com.homecore.taskcart.media.player.shouldIgnoreStaleCastSeekPosition
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class MediaScreen {
    HOME,
    SEARCH,
    DOWNLOADS,
    DETAIL,
    STREAMS,
    PLAYER,
    SETTINGS
}

data class MediaUiState(
    val screen: MediaScreen = MediaScreen.HOME,
    val isLoading: Boolean = false,
    val isRefreshing: Boolean = false,
    val isLoadingStreams: Boolean = false,
    val errorMessage: String? = null,
    val infoMessage: String? = null,
    val searchQuery: String = "",
    val searchTypeFilter: String? = null,
    val searchResults: List<MediaTitleSummary> = emptyList(),
    val recentSearches: List<String> = emptyList(),
    val selectedHomeCategory: String = "all",
    val continueWatching: List<WatchHistoryEntry> = emptyList(),
    val watchedHistory: List<WatchHistoryEntry> = emptyList(),
    val userRatings: Map<String, Int> = emptyMap(),
    val recommendations: List<MediaRecommendationShelf> = emptyList(),
    val tasteProfile: MediaTasteProfile? = null,
    val isSyncingRecommendations: Boolean = false,
    val downloads: List<DownloadItem> = emptyList(),
    val downloadCodecCapabilities: DeviceCodecCapabilities = DeviceCodecCapabilities(),
    val catalog: List<MediaTitleSummary> = emptyList(),
    val moviesCatalog: List<MediaTitleSummary> = emptyList(),
    val seriesCatalog: List<MediaTitleSummary> = emptyList(),
    val selectedTitle: MediaTitleDetail? = null,
    val selectedEpisode: MediaEpisode? = null,
    val browsingTitle: MediaTitleDetail? = null,
    val browsingEpisode: MediaEpisode? = null,
    val browsingStreams: List<MediaStream> = emptyList(),
    val isLoadingBrowsingStreams: Boolean = false,
    val detailReturnScreen: MediaScreen = MediaScreen.HOME,
    val streams: List<MediaStream> = emptyList(),
    val subtitles: List<MediaSubtitle> = emptyList(),
    val subtitleGroups: Map<String, List<MediaSubtitle>> = emptyMap(),
    val subtitleGroupIdx: Map<String, Int> = emptyMap(),
    val activeSubNormLang: String? = null,
    val activeStreamFilename: String? = null,
    val activeSubtitle: MediaSubtitle? = null,
    val autoSyncFallbackTries: Int = 0,
    val userSelectedSub: Boolean = false,
    val isSyncingSub: Boolean = false,
    val subtitleOffsetMs: Long = 0L,
    val config: MediaConfig = MediaConfig(),
    val deviceResolutionTier: Int = 1080,
    val tvDisplayResolutionTier: Int = 2160,
    val isCastRemoteMode: Boolean = false,
    val castStreamUrl: String? = null,
    val castAudioTracks: List<AudioTrackInfo> = emptyList(),
    val castSelectedAudioTrackId: Int? = null,
    val castEmbeddedSubTracks: List<SubtitleTrackInfo> = emptyList(),
    val castActiveEmbeddedSubId: Int? = null,
    val tvOnline: Boolean = false,
    val castStatusMessage: String? = null,
    val isMiniPlayer: Boolean = false,
    val isFullscreenLandscape: Boolean = false,
    val isNextEpisodePreloaded: Boolean = false,
    val clipExportState: ClipExportState = ClipExportState(),
    val previousScreen: MediaScreen = MediaScreen.HOME,
    val wsConnected: Boolean = false,
    val remotePlaybackState: PlaybackStatePayload? = null,
    val playerState: PlayerSnapshot = PlayerSnapshot()
) {
    val hasActiveCastPlayback: Boolean
        get() = isCastRemoteMode && (!castStreamUrl.isNullOrBlank() || !remotePlaybackState?.streamUrl.isNullOrBlank())
}

internal fun parseStreamResolutionTier(quality: String?, title: String, name: String?): Int {
    val cleanTitle = title.replace(Regex("\u2699[^\\r\\n]*"), "")
    val raw = "${quality.orEmpty()} $cleanTitle ${name.orEmpty()}".lowercase()
    return when {
        Regex("\\b(2160p|4k|uhd)\\b").containsMatchIn(raw) -> 2160
        Regex("\\b(1440p|2k|qhd)\\b").containsMatchIn(raw) -> 1440
        Regex("\\b(1080p|fhd|full\\s?hd)\\b").containsMatchIn(raw) -> 1080
        Regex("\\b(720p|hd)\\b").containsMatchIn(raw) -> 720
        Regex("\\b(480p|576p|sd)\\b").containsMatchIn(raw) -> 480
        else -> 0
    }
}

internal fun isTvUnfriendlyStreamText(quality: String?, title: String, name: String?): Boolean {
    val raw = "${quality.orEmpty()} $title ${name.orEmpty()}".lowercase()
    return Regex(
        "(?<![a-z0-9])(av1(?![a-z0-9])|opus(?![a-z0-9])|bdremux(?![a-z0-9])|dts(?:[-._\\s]?(?:hd|ma|x|es|hra))?(?![a-z])|truehd(?![a-z]))"
    ).containsMatchIn(raw)
}

internal fun isTorrentioPlaceholderUrl(url: String?): Boolean {
    val lower = url?.trim()?.lowercase().orEmpty()
    if (lower.isBlank()) return false
    return lower.contains("torrentio.strem.fun/videos/") ||
        Regex("/videos/(downloading|not_cached|unavail|error)[^/]*\\.mp4").containsMatchIn(lower)
}

internal fun rankStreamsForTarget(
    streams: List<MediaStream>,
    targetTier: Int,
    preferTvCompatibleCodecs: Boolean
): List<MediaStream> {
    val all = listOf(2160, 1440, 1080, 720, 480)
    val above = all.filter { it > targetTier }
    val below = all.filter { it < targetTier }
    val order = listOf(targetTier) + above + below
    return streams.sortedWith(
        compareByDescending<MediaStream> { it.cached == true || !it.url.isNullOrBlank() }
            .thenBy { s ->
                val tier = parseStreamResolutionTier(s.quality, s.title, s.name)
                val idx = order.indexOf(tier)
                if (idx >= 0) idx else order.size + 1
            }
            .thenBy { s ->
                if (preferTvCompatibleCodecs && isTvUnfriendlyStreamText(s.quality, s.title, s.name)) 1 else 0
            }
            .thenByDescending { it.seeders ?: 0 }
    )
}

internal fun findOptimisticTitleDetail(state: MediaUiState, titleId: String): MediaTitleDetail? {
    val cleanId = titleId.trim()
    if (cleanId.isBlank()) return null
    state.browsingTitle?.takeIf { it.id == cleanId }?.let { return it }
    state.selectedTitle?.takeIf { it.id == cleanId }?.let { return it }

    val summary = sequenceOf(
        state.catalog.asSequence(),
        state.moviesCatalog.asSequence(),
        state.seriesCatalog.asSequence(),
        state.searchResults.asSequence(),
        state.recommendations.asSequence().flatMap { it.items.asSequence() }
    ).flatten().firstOrNull { it.id == cleanId || it.imdbId == cleanId }

    if (summary != null) {
        return MediaTitleDetail(
            id = summary.id.ifBlank { cleanId },
            imdbId = summary.imdbId ?: cleanId,
            type = summary.type,
            title = summary.title,
            year = summary.year,
            overview = summary.overview,
            posterUrl = summary.posterUrl,
            backdropUrl = summary.backdropUrl,
            rating = summary.rating,
            genres = summary.genres
        )
    }

    val hist = state.continueWatching.firstOrNull { it.titleId == cleanId }
        ?: state.watchedHistory.firstOrNull { it.titleId == cleanId }
    if (hist != null) {
        return MediaTitleDetail(
            id = hist.titleId,
            imdbId = hist.titleId,
            type = hist.type,
            title = hist.title,
            posterUrl = hist.posterUrl,
            backdropUrl = hist.backdropUrl
        )
    }

    val dl = state.downloads.firstOrNull { it.titleId == cleanId }
    if (dl != null) {
        return MediaTitleDetail(
            id = dl.titleId,
            imdbId = dl.titleId,
            type = dl.mediaType,
            title = dl.title,
            posterUrl = dl.posterUrl,
            backdropUrl = dl.backdropUrl
        )
    }

    return null
}

internal fun resolveDetailActiveSeason(seasons: List<Int>, preferredEpisode: MediaEpisode?): Int {
    return preferredEpisode?.season?.takeIf { s -> s > 0 && (seasons.isEmpty() || s in seasons) }
        ?: seasons.firstOrNull()
        ?: 1
}

internal fun isTvDeviceInfo(device: MediaDeviceInfo): Boolean {
    return device.role.equals("tv", ignoreCase = true) ||
        device.deviceId.contains("tv", ignoreCase = true)
}

internal fun hasActiveTvPlayback(playback: PlaybackStatePayload?): Boolean {
    return !playback?.streamUrl.isNullOrBlank()
}

internal fun isTvPlaybackStale(
    isCastRemoteMode: Boolean,
    isPlaying: Boolean,
    wsConnected: Boolean,
    lastTvStateAtMs: Long,
    lastHandoffAtMs: Long,
    nowMs: Long,
    staleThresholdMs: Long = 25_000L,
    handoffGraceMs: Long = 25_000L
): Boolean {
    if (!isCastRemoteMode || !isPlaying) return false
    if (lastHandoffAtMs > 0L && (nowMs - lastHandoffAtMs) < handoffGraceMs) return false
    if (!wsConnected) return true
    if (lastTvStateAtMs <= 0L) return false
    return (nowMs - lastTvStateAtMs) >= staleThresholdMs
}

internal fun shouldTearDownCastOnFailure(consecutiveFailures: Int, threshold: Int = 3): Boolean =
    consecutiveFailures >= threshold

internal fun shouldRouteHardwareVolumeToTv(
    isCastRemoteMode: Boolean,
    tvOnline: Boolean,
    hasLocalPlayback: Boolean
): Boolean = isCastRemoteMode || (tvOnline && !hasLocalPlayback)

internal fun shouldSyncCastPlaybackMetadata(state: MediaUiState, incoming: PlaybackStatePayload): Boolean {
    if (!state.isCastRemoteMode || incoming.titleId.isBlank()) return false
    val titleDiff = incoming.titleId != state.selectedTitle?.id
    val epDiff = (incoming.season != null && incoming.season != state.selectedEpisode?.season) ||
        (incoming.episode != null && incoming.episode != state.selectedEpisode?.episode)
    return titleDiff || epDiff
}

internal fun scoreSubtitleCompat(sub: MediaSubtitle, videoFilename: String?): Int {
    var score = 0
    val langRaw = sub.lang.lowercase()
    val label = (sub.label ?: sub.id).lowercase()
    val src = sub.source.orEmpty().lowercase()
    if (Regex("\\b(sdh|hi|forced)\\b").containsMatchIn(label)) score -= 25
    if (langRaw == "pob" || langRaw == "pb" || langRaw.contains("pt-br") || langRaw.contains("br")) score += 12
    score += when {
        src.contains("opensubtitles") -> 4
        src.contains("stremio") -> 3
        src.contains("subdl") -> 2
        else -> 0
    }
    val ignored = setOf("srt", "ass", "ssa", "vtt", "sub", "en", "eng", "pt", "por", "pob", "br")
    val sTokens = label.split(Regex("[^a-z0-9]+")).filter { it.length >= 2 }
    val meaningfulTokens = sTokens.filterNot { it in ignored }
    if (meaningfulTokens.size <= 1) {
        score -= 18
    }
    if (!videoFilename.isNullOrBlank() && label.isNotBlank()) {
        val vTokens = videoFilename.lowercase().split(Regex("[^a-z0-9]+")).filter { it.length >= 2 }.toSet()
        val tags = setOf("bluray", "bdrip", "brrip", "remux", "web", "webdl", "webrip", "hdtv", "nf", "netflix", "amzn", "hulu", "1080p", "2160p", "720p", "4k", "hevc", "x265", "h265", "x264", "h264")
        for (tok in sTokens) {
            if (tok in vTokens) score += if (tok in tags) 10 else 4
        }
    }
    return score
}

class MediaViewModel(
    private val api: MediaApiClient,
    private val wsClient: MediaWsClient,
    val playerEngine: MediaPlayerEngine,
    private val telemetry: MediaTelemetryClient? = null
) : ViewModel() {

    private val _uiState = MutableStateFlow(MediaUiState())
    val uiState: StateFlow<MediaUiState> = _uiState.asStateFlow()

    private var appContext: Context? = null
    private var localPrefs: MediaLocalPreferences? = null
    private var downloadManager: MediaDownloadManager? = null
    private var currentPlaybackCompleted: Boolean = false
    private var activeStreamInfoHash: String? = null
    private var activeStreamFileIdx: Int? = null
    private var resumingFromSavedUrl: Boolean = false
    private var resumeFallbackAttempted: Boolean = false
    private var resumeFallbackEpisode: MediaEpisode? = null
    private var resumeFallbackStartMs: Long = 0L
    private var lastProgressPersistAtMs: Long = 0L
    private var searchDebounceJob: Job? = null
    private var searchRequestJob: Job? = null
    private var openTitleJob: Job? = null
    private var detailStreamsJob: Job? = null
    private var playbackJob: Job? = null
    private var subtitleJob: Job? = null
    private var subtitleSyncTimeoutJob: Job? = null
    private var preloadJob: Job? = null
    private var clipManager: MediaClipManager? = null
    private var preloadedNext: PreloadedNextEpisode? = null
    private var preloadingNextKey: String? = null
    private var lastCastHandoffAtMs: Long = 0L
    private var lastTvStateReceivedAtMs: Long = 0L
    private var lastStaleReconcileAtMs: Long = 0L
    private var lastCastSeekAtMs: Long = 0L
    private var lastCastSeekTargetMs: Long = -1L
    private var lastCastSeekDirection: Int = 0
    private var reconcileTvJob: Job? = null
    private var castProbeJob: Job? = null
    private var tvDisconnectGraceJob: Job? = null
    private var consecutiveReconcileFailures: Int = 0
    private var consecutiveMissingTvCount: Int = 0
    private var consecutiveIdleTvCount: Int = 0
    private var userExplicitlyDisconnectedCast: Boolean = false
    private var wasAutoDisconnectedFromCast: Boolean = false
    private var lastTvVolumeSentAtMs: Long = 0L
    private var playbackLoadAtMs: Long = 0L
    private var playbackStartedReported: Boolean = false
    private var bufferingStartedAtMs: Long = 0L
    private var lastPlayerStatusReported: String? = null
    @Volatile
    private var isAppInForeground: Boolean = true

    private fun clearCastSeekGuard() {
        lastCastSeekAtMs = 0L
        lastCastSeekTargetMs = -1L
        lastCastSeekDirection = 0
    }

    private data class PreloadedNextEpisode(
        val key: String,
        val titleId: String,
        val episode: MediaEpisode,
        val streams: List<MediaStream>,
        val bestStream: MediaStream,
        val resolved: com.homecore.taskcart.media.data.MediaResolveResponse,
        val directUrl: String,
        val filename: String,
        val subtitles: List<MediaSubtitle>,
        val subtitleGroups: Map<String, List<MediaSubtitle>>,
        val autoSubLang: String?,
        val chosenSub: MediaSubtitle?,
        val localSubPath: String?,
        val preloadedAtMs: Long
    )

    init {
        wsClient.onTelemetry = { level, category, event, message, context ->
            telemetry?.record(
                level = level,
                category = category,
                event = event,
                imdbId = _uiState.value.selectedTitle?.id,
                message = message,
                context = context
            )
        }
        observeWs()
        observePlayer()
        observeRemoteTicker()
        wsClient.connect()
        loadHome()
    }

    fun flushTelemetry() {
        telemetry?.flushAsync()
    }

    fun initPlayer(context: Context) {
        val appCtx = context.applicationContext
        appContext = appCtx
        if (localPrefs == null) {
            val prefs = MediaLocalPreferences(appCtx)
            localPrefs = prefs
            _uiState.update { cur -> cur.copy(config = prefs.mergeInto(cur.config)) }
        }
        playerEngine.initialize(appCtx)
        if (downloadManager == null) {
            val mgr = MediaDownloadManager.getInstance(appCtx)
            downloadManager = mgr
            val caps = DownloadCodecPolicy.detectDeviceCapabilities()
            _uiState.update { it.copy(downloadCodecCapabilities = caps, downloads = mgr.downloads.value) }
            viewModelScope.launch {
                mgr.downloads.collect { list ->
                    _uiState.update { it.copy(downloads = list) }
                }
            }
        }
        if (clipManager == null) {
            val cm = MediaClipManager.getInstance(appCtx)
            clipManager = cm
            _uiState.update { it.copy(clipExportState = cm.state.value) }
            viewModelScope.launch {
                var wasBusy = cm.state.value.isBusy
                cm.state.collect { clipState ->
                    val justCompleted = wasBusy && clipState.stage == ClipExportStage.COMPLETED
                    wasBusy = clipState.isBusy
                    _uiState.update { cur ->
                        cur.copy(
                            clipExportState = clipState,
                            infoMessage = if (justCompleted) "Trecho salvo na Galeria!" else cur.infoMessage
                        )
                    }
                }
            }
        }
    }

    fun setDeviceResolution(widthPx: Int, heightPx: Int) {
        val maxDim = maxOf(widthPx, heightPx)
        val minDim = minOf(widthPx, heightPx)
        val tier = when {
            maxDim >= 3200 || minDim >= 1800 -> 2160
            maxDim >= 2200 || minDim >= 1200 -> 1440
            maxDim >= 1600 || minDim >= 900 -> 1080
            maxDim >= 1100 || minDim >= 640 -> 720
            else -> 480
        }
        _uiState.update { it.copy(deviceResolutionTier = tier) }
    }

    private fun parseStreamResolutionTier(stream: MediaStream): Int =
        parseStreamResolutionTier(stream.quality, stream.title, stream.name)

    private fun isTvUnfriendlyStream(stream: MediaStream): Boolean =
        isTvUnfriendlyStreamText(stream.quality, stream.title, stream.name)

    private fun resolveTargetResolutionTier(forCast: Boolean = _uiState.value.isCastRemoteMode): Int {
        if (forCast) return _uiState.value.tvDisplayResolutionTier
        val pref = _uiState.value.config.preferredQuality.trim().lowercase()
        return when (pref) {
            "4k", "2160p", "2160" -> 2160
            "1440p", "1440", "2k" -> 1440
            "1080p", "1080" -> 1080
            "720p", "720" -> 720
            "480p", "480", "sd" -> 480
            else -> _uiState.value.deviceResolutionTier
        }
    }

    private fun rankStreamsForDevice(
        streams: List<MediaStream>,
        forCast: Boolean = _uiState.value.isCastRemoteMode
    ): List<MediaStream> {
        val target = resolveTargetResolutionTier(forCast = forCast)
        return rankStreamsForTarget(streams, targetTier = target, preferTvCompatibleCodecs = forCast)
    }

    private fun observeRemoteTicker() {
        viewModelScope.launch {
            while (true) {
                delay(1_000L)
                val st = _uiState.value
                val remote = st.remotePlaybackState
                if (st.isCastRemoteMode && remote != null && remote.isPlaying) {
                    val now = android.os.SystemClock.elapsedRealtime()
                    val stale = isTvPlaybackStale(
                        isCastRemoteMode = true,
                        isPlaying = remote.isPlaying,
                        wsConnected = st.wsConnected,
                        lastTvStateAtMs = lastTvStateReceivedAtMs,
                        lastHandoffAtMs = lastCastHandoffAtMs,
                        nowMs = now
                    )
                    if (stale) {
                        if (!isAppInForeground) continue
                        if (!st.wsConnected) {
                            wsClient.connect()
                        }
                        if (st.castStatusMessage.isNullOrBlank()) {
                            val msg = if (!st.wsConnected) "Reconectando à TV..." else "Verificando conexão com a TV..."
                            _uiState.update { cur ->
                                if (cur.isCastRemoteMode && cur.castStatusMessage.isNullOrBlank()) {
                                    cur.copy(castStatusMessage = msg)
                                } else cur
                            }
                        }
                        if (now - lastStaleReconcileAtMs >= 10_000L) {
                            lastStaleReconcileAtMs = now
                            reconcileTvState(silentIfIdle = false)
                        }
                        continue
                    }
                    if (!st.tvOnline) continue
                    if (lastCastSeekAtMs > 0L && now - lastCastSeekAtMs < 1_000L) continue
                    val maxDur = remote.durationMs
                    val nextPos = if (maxDur > 0L) (remote.positionMs + 1_000L).coerceAtMost(maxDur) else remote.positionMs + 1_000L
                    _uiState.update { cur ->
                        val r = cur.remotePlaybackState ?: return@update cur
                        if (!cur.isCastRemoteMode || !r.isPlaying) return@update cur
                        cur.copy(remotePlaybackState = r.copy(positionMs = nextPos))
                    }
                    if (maxDur >= 60_000L && nextPos >= (maxDur * 80L) / 100L) {
                        maybePreloadNextEpisode()
                    }
                }
            }
        }
    }

    private fun handleTvDisconnected(reason: String) {
        telemetry?.record(
            level = "warn",
            category = "cast",
            event = "tv_disconnected",
            imdbId = _uiState.value.selectedTitle?.id,
            message = reason
        )
        lastTvStateReceivedAtMs = 0L
        clearCastSeekGuard()
        _uiState.update { cur ->
            val wasCasting = cur.isCastRemoteMode
            val nextScreen = if (wasCasting && cur.screen == MediaScreen.PLAYER && cur.playerState.activeUrl.isNullOrBlank()) {
                cur.previousScreen
            } else {
                cur.screen
            }
            cur.copy(
                tvOnline = false,
                remotePlaybackState = null,
                castStreamUrl = null,
                castStatusMessage = null,
                castAudioTracks = emptyList(),
                castEmbeddedSubTracks = emptyList(),
                castSelectedAudioTrackId = null,
                castActiveEmbeddedSubId = null,
                isCastRemoteMode = if (wasCasting) false else cur.isCastRemoteMode,
                screen = nextScreen,
                infoMessage = if (wasCasting) reason else cur.infoMessage
            )
        }
    }

    private fun adoptTvPlayback(
        tvPlayback: PlaybackStatePayload,
        openPlayer: Boolean = true,
        infoMsg: String? = null
    ) {
        playerEngine.stop()
        tvDisconnectGraceJob?.cancel()
        consecutiveReconcileFailures = 0
        consecutiveMissingTvCount = 0
        consecutiveIdleTvCount = 0
        userExplicitlyDisconnectedCast = false
        wasAutoDisconnectedFromCast = false
        val now = android.os.SystemClock.elapsedRealtime()
        lastTvStateReceivedAtMs = now
        lastStaleReconcileAtMs = now
        clearCastSeekGuard()
        val pickedTitle = if (tvPlayback.titleId.isNotBlank()) {
            _uiState.value.selectedTitle?.takeIf { it.id == tvPlayback.titleId }
                ?: MediaTitleDetail(
                    id = tvPlayback.titleId,
                    imdbId = tvPlayback.titleId,
                    type = tvPlayback.type,
                    title = tvPlayback.title.ifBlank { "Na TV Samsung" }
                )
        } else {
            _uiState.value.selectedTitle
        }
        val pickedEp = if (tvPlayback.season != null && tvPlayback.episode != null) {
            val s = tvPlayback.season
            val e = tvPlayback.episode
            pickedTitle?.episodes?.firstOrNull { it.season == s && it.episode == e }
                ?: MediaEpisode(
                    id = "${tvPlayback.titleId}:$s:$e",
                    season = s,
                    episode = e,
                    title = "Episódio $e"
                )
        } else {
            null
        }
        val syncMsg = infoMsg ?: "Sincronizado com a TV: ${tvPlayback.title.ifBlank { "Samsung" }}"
        _uiState.update { cur ->
            cur.copy(
                isLoading = false,
                isCastRemoteMode = true,
                tvOnline = true,
                selectedTitle = pickedTitle,
                selectedEpisode = pickedEp,
                remotePlaybackState = tvPlayback,
                castStreamUrl = tvPlayback.streamUrl,
                subtitleOffsetMs = tvPlayback.subtitleOffsetMs,
                castStatusMessage = null,
                isMiniPlayer = false,
                isFullscreenLandscape = false,
                previousScreen = if (cur.screen != MediaScreen.PLAYER) cur.screen else cur.previousScreen,
                screen = if (openPlayer) MediaScreen.PLAYER else cur.screen,
                infoMessage = syncMsg
            )
        }
        syncCastTitleMetadata(tvPlayback)
        tvPlayback.streamUrl?.let(::probeCastStream)
    }

    fun onAppForegrounded() {
        isAppInForeground = true
        wsClient.ensureAlive()
        reconcileTvState(silentIfIdle = true)
    }

    fun onAppBackgrounded(inPip: Boolean) {
        persistWatchProgress()
        flushTelemetry()
        if (!inPip) {
            isAppInForeground = false
            wsClient.pauseForBackground()
        }
    }

    fun onNetworkAvailable() {
        if (isAppInForeground && !wsClient.connected.value) {
            wsClient.ensureAlive(networkRestored = true)
            reconcileTvState(silentIfIdle = true)
        }
    }

    private fun reconcileTvState(silentIfIdle: Boolean = true) {
        reconcileTvJob?.cancel()
        reconcileTvJob = viewModelScope.launch {
            val devicesRes = runCatching { api.getDevices() }
            if (devicesRes.isFailure) {
                consecutiveReconcileFailures += 1
                if (isAppInForeground) {
                    wsClient.connect(force = false)
                }
                if (!silentIfIdle && _uiState.value.isCastRemoteMode) {
                    if (shouldTearDownCastOnFailure(consecutiveReconcileFailures)) {
                        wasAutoDisconnectedFromCast = true
                        handleTvDisconnected("TV Samsung dessincronizada ou desconectada")
                    } else {
                        _uiState.update { cur ->
                            if (cur.isCastRemoteMode) cur.copy(castStatusMessage = "Reconectando à TV...") else cur
                        }
                    }
                }
                return@launch
            }
            consecutiveReconcileFailures = 0
            val now = android.os.SystemClock.elapsedRealtime()
            val inHandoffGrace = lastCastHandoffAtMs > 0L && (now - lastCastHandoffAtMs) < 25_000L
            val tv = devicesRes.getOrDefault(emptyList()).firstOrNull(::isTvDeviceInfo)
            val tvPlayback = tv?.playback?.takeIf(::hasActiveTvPlayback)

            if (tv != null) {
                consecutiveMissingTvCount = 0
                tvDisconnectGraceJob?.cancel()
                lastTvStateReceivedAtMs = now
                var shouldSyncMeta = false
                if (tvPlayback != null) {
                    consecutiveIdleTvCount = 0
                    val stNow = _uiState.value
                    if (wasAutoDisconnectedFromCast && !userExplicitlyDisconnectedCast &&
                        !stNow.isCastRemoteMode && stNow.playerState.activeUrl.isNullOrBlank()
                    ) {
                        wasAutoDisconnectedFromCast = false
                        adoptTvPlayback(tvPlayback, openPlayer = false, infoMsg = "Reconectado à TV Samsung")
                        return@launch
                    }
                }
                var shouldScheduleIdleRecheck = false
                val curBefore = _uiState.value
                val shouldIncrementIdle = tvPlayback == null &&
                    curBefore.isCastRemoteMode &&
                    curBefore.castStreamUrl != null &&
                    !inHandoffGrace
                val nextIdleCount = if (shouldIncrementIdle) consecutiveIdleTvCount + 1 else consecutiveIdleTvCount
                if (shouldIncrementIdle) {
                    consecutiveIdleTvCount = nextIdleCount
                }
                _uiState.update { cur ->
                    if (tvPlayback != null) {
                        if (shouldSyncCastPlaybackMetadata(cur, tvPlayback)) {
                            shouldSyncMeta = true
                        }
                        cur.copy(
                            tvOnline = true,
                            remotePlaybackState = tvPlayback,
                            castStreamUrl = if (cur.isCastRemoteMode) tvPlayback.streamUrl else cur.castStreamUrl,
                            subtitleOffsetMs = if (cur.isCastRemoteMode) tvPlayback.subtitleOffsetMs else cur.subtitleOffsetMs,
                            castStatusMessage = if (cur.isCastRemoteMode) null else cur.castStatusMessage
                        )
                    } else if (cur.isCastRemoteMode && cur.castStreamUrl != null && !inHandoffGrace) {
                        if (nextIdleCount >= 2) {
                            cur.copy(
                                tvOnline = true,
                                remotePlaybackState = null,
                                castStreamUrl = null,
                                castStatusMessage = null,
                                castAudioTracks = emptyList(),
                                castEmbeddedSubTracks = emptyList(),
                                castSelectedAudioTrackId = null,
                                castActiveEmbeddedSubId = null,
                                infoMessage = "Reprodução encerrada na TV"
                            )
                        } else {
                            shouldScheduleIdleRecheck = true
                            cur.copy(tvOnline = true)
                        }
                    } else {
                        cur.copy(
                            tvOnline = true,
                            castStatusMessage = if (cur.isCastRemoteMode && !inHandoffGrace &&
                                (cur.castStatusMessage == "Verificando conexão com a TV..." || cur.castStatusMessage == "Reconectando à TV...")
                            ) null else cur.castStatusMessage
                        )
                    }
                }
                if (shouldScheduleIdleRecheck) {
                    viewModelScope.launch {
                        delay(3_500L)
                        if (_uiState.value.isCastRemoteMode && consecutiveIdleTvCount == 1) {
                            reconcileTvState(silentIfIdle = false)
                        }
                    }
                }
                if (shouldSyncMeta && tvPlayback != null) {
                    syncCastTitleMetadata(tvPlayback)
                }
            } else {
                if (_uiState.value.isCastRemoteMode && !inHandoffGrace) {
                    consecutiveMissingTvCount += 1
                    if (consecutiveMissingTvCount >= 2) {
                        wasAutoDisconnectedFromCast = true
                        handleTvDisconnected("TV Samsung desconectada")
                    } else {
                        _uiState.update { cur ->
                            if (cur.isCastRemoteMode) cur.copy(castStatusMessage = "Reconectando à TV...") else cur
                        }
                        tvDisconnectGraceJob?.cancel()
                        tvDisconnectGraceJob = viewModelScope.launch {
                            delay(5_000L)
                            if (_uiState.value.isCastRemoteMode && consecutiveMissingTvCount == 1) {
                                reconcileTvState(silentIfIdle = false)
                            }
                        }
                    }
                } else {
                    _uiState.update { it.copy(tvOnline = false, remotePlaybackState = null) }
                }
            }
        }
    }

    private fun probeCastStream(url: String) {
        if (url.isBlank()) return
        castProbeJob?.cancel()
        castProbeJob = viewModelScope.launch {
            val st = _uiState.value
            val posSec = ((st.remotePlaybackState?.positionMs ?: 0L) / 1000.0).takeIf { it > 0.0 }
            runCatching {
                api.probeStream(
                    url = url,
                    imdbId = st.selectedTitle?.id,
                    mediaType = st.selectedTitle?.type,
                    season = st.selectedEpisode?.season,
                    episode = st.selectedEpisode?.episode,
                    positionSeconds = posSec
                )
            }.onSuccess { res ->
                _uiState.update { cur ->
                    if (!cur.isCastRemoteMode || (cur.castStreamUrl ?: cur.remotePlaybackState?.streamUrl) != url) {
                        return@update cur
                    }
                    val keepId = cur.castSelectedAudioTrackId?.takeIf { id -> res.audioTracks.any { it.id == id } }
                        ?: res.audioTracks.firstOrNull { it.selected }?.id
                        ?: res.audioTracks.firstOrNull()?.id
                    val updatedAudio = res.audioTracks.map { it.copy(selected = it.id == keepId) }
                    val updatedRemote = cur.remotePlaybackState?.let { r ->
                        if (r.durationMs <= 0L && res.durationMs > 0L) r.copy(durationMs = res.durationMs) else r
                    }
                    val binding = res.defaultSubtitle
                    val canAutoApplySub = cur.castActiveEmbeddedSubId == null &&
                        cur.activeSubtitle == null &&
                        !cur.userSelectedSub &&
                        binding != null
                    val autoEmbId = if (canAutoApplySub && binding.source == "embedded") {
                        binding.streamIndex?.let { sIdx ->
                            res.subtitleTracks.firstOrNull { it.streamIndex == sIdx }?.id
                        } ?: res.subtitleTracks.firstOrNull {
                            binding.lang.isNotBlank() && it.lang.equals(binding.lang, ignoreCase = true)
                        }?.id
                    } else {
                        cur.castActiveEmbeddedSubId
                    }
                    val autoExtSub = if (
                        canAutoApplySub &&
                        autoEmbId == null &&
                        binding.source == "external" &&
                        binding.url.isNotBlank()
                    ) {
                        MediaSubtitle(
                            id = binding.url,
                            lang = binding.lang.ifBlank { "pt-BR" },
                            label = binding.label.ifBlank { binding.lang },
                            url = binding.url,
                            source = "server",
                            offsetMs = if (binding.syncStatus == "ready") binding.offsetMs else 0L
                        )
                    } else {
                        cur.activeSubtitle
                    }
                    val nextOffset = if (autoExtSub != null && autoExtSub !== cur.activeSubtitle) {
                        autoExtSub.offsetMs
                    } else {
                        cur.subtitleOffsetMs
                    }
                    cur.copy(
                        castAudioTracks = updatedAudio,
                        castSelectedAudioTrackId = keepId,
                        castEmbeddedSubTracks = res.subtitleTracks,
                        castActiveEmbeddedSubId = autoEmbId,
                        activeSubtitle = autoExtSub,
                        activeSubNormLang = autoExtSub?.lang?.let(::normalizeSubLang) ?: cur.activeSubNormLang,
                        subtitleOffsetMs = nextOffset,
                        remotePlaybackState = updatedRemote
                    )
                }
            }
        }
    }

    private fun syncCastTitleMetadata(pb: PlaybackStatePayload) {
        val imdbId = pb.titleId.trim()
        if (imdbId.isBlank()) return
        viewModelScope.launch {
            val detail = if (_uiState.value.selectedTitle?.id == imdbId) {
                _uiState.value.selectedTitle
            } else {
                runCatching { api.getTitleDetail(imdbId) }.getOrNull()
            } ?: return@launch
            val isSeries = detail.type.equals("series", ignoreCase = true) || detail.episodes.isNotEmpty()
            val pickedEp = if (isSeries) {
                val s = pb.season?.takeIf { it > 0 } ?: 1
                val e = pb.episode?.takeIf { it > 0 } ?: 1
                detail.episodes.firstOrNull { it.season == s && it.episode == e }
                    ?: MediaEpisode(id = "${detail.id}:$s:$e", season = s, episode = e, title = "Episódio $e")
            } else null
            _uiState.update { cur ->
                if (!cur.isCastRemoteMode) return@update cur
                cur.copy(selectedTitle = detail, selectedEpisode = pickedEp)
            }
            val subs = runCatching {
                api.getSubtitles(
                    titleId = detail.id,
                    season = pickedEp?.season,
                    episode = pickedEp?.episode,
                    mediaType = detail.type
                )
            }.getOrDefault(emptyList())
            val grouped = groupAndRankSubtitles(subs, null)
            val matchSub = pb.subtitleLang?.takeIf { it.isNotBlank() }?.let { normalizeSubLang(it) }
            _uiState.update { cur ->
                if (!cur.isCastRemoteMode) return@update cur
                cur.copy(
                    subtitles = subs,
                    subtitleGroups = grouped,
                    activeSubNormLang = matchSub ?: cur.activeSubNormLang
                )
            }
            pb.streamUrl?.takeIf { it.isNotBlank() }?.let(::probeCastStream)
        }
    }

    private fun sendTvControlReliable(payload: ControlCommandPayload) {
        val targetDeviceId = _uiState.value.config.tvDeviceId
        val sentWs = wsClient.connected.value && wsClient.sendControlCommand(payload, targetDeviceId = targetDeviceId)
        if (!sentWs) {
            wsClient.connect()
            viewModelScope.launch {
                runCatching {
                    api.sendControlCommand(payload, wsClient.deviceId, targetDeviceId)
                }
            }
        }
    }

    private fun sendTvSubtitleSwitchReliable(payload: SubtitleSwitchPayload) {
        val targetDeviceId = _uiState.value.config.tvDeviceId
        val sentWs = wsClient.connected.value && wsClient.sendSubtitleSwitch(payload, targetDeviceId = targetDeviceId)
        if (!sentWs) {
            wsClient.connect()
            viewModelScope.launch {
                runCatching {
                    api.sendSubtitleSwitch(payload, wsClient.deviceId, targetDeviceId)
                }
            }
        }
    }

    private fun castResolvedToTv(
        directUrl: String,
        title: MediaTitleDetail?,
        episode: MediaEpisode?,
        startPositionMs: Long,
        knownDurationMs: Long = 0L,
        subtitle: MediaSubtitle? = null,
        offsetMs: Long = 0L,
        filename: String? = null,
        initialAudioTracks: List<AudioTrackInfo> = emptyList(),
        infoMsg: String = "Reproduzindo na TV Samsung"
    ) {
        val current = _uiState.value
        val clampedStart = startPositionMs.coerceAtLeast(0L)
        playerEngine.stop()
        clearCastSeekGuard()
        tvDisconnectGraceJob?.cancel()
        consecutiveReconcileFailures = 0
        consecutiveMissingTvCount = 0
        consecutiveIdleTvCount = 0
        userExplicitlyDisconnectedCast = false
        wasAutoDisconnectedFromCast = false
        lastCastHandoffAtMs = android.os.SystemClock.elapsedRealtime()
        val handoffPayload = HandoffRequestPayload(
            target = "tv",
            titleId = title?.id.orEmpty(),
            imdbId = title?.id,
            title = title?.title.orEmpty(),
            type = title?.type ?: "movie",
            mediaType = title?.type ?: "movie",
            season = episode?.season,
            episode = episode?.episode,
            streamUrl = directUrl,
            url = directUrl,
            positionMs = clampedStart,
            subtitleId = subtitle?.id,
            subtitleUrl = subtitle?.url,
            subtitleLang = subtitle?.lang,
            subtitleOffsetMs = offsetMs,
            subtitleManual = current.userSelectedSub
        )
        val targetDeviceId = current.config.tvDeviceId
        if (!wsClient.connected.value) {
            wsClient.connect()
        }
        viewModelScope.launch {
            runCatching {
                api.sendHandoffRequest(handoffPayload, wsClient.deviceId, targetDeviceId)
            }.onSuccess { ack ->
                _uiState.update { cur ->
                    if (!cur.isCastRemoteMode || cur.castStreamUrl != directUrl) return@update cur
                    cur.copy(
                        tvOnline = ack.tvConnected,
                        castStatusMessage = if (ack.tvConnected) {
                            "Enviando para a TV Samsung..."
                        } else {
                            "Abrindo HomeCore TV..."
                        }
                    )
                }
            }.onFailure { err ->
                val sentViaWs = wsClient.sendHandoffRequest(handoffPayload, targetDeviceId = targetDeviceId)
                if (!sentViaWs) {
                    telemetry?.record(
                        level = "error",
                        category = "cast",
                        event = "handoff_error",
                        imdbId = title?.id,
                        message = err.message ?: "sem conexão",
                        context = mapOf("stage" to "http_and_ws_failed")
                    )
                    _uiState.update { cur ->
                        if (!cur.isCastRemoteMode) return@update cur
                        cur.copy(
                            castStatusMessage = null,
                            errorMessage = "Não foi possível enviar para a TV: ${err.message ?: "sem conexão"}"
                        )
                    }
                }
            }
        }
        val optimistic = PlaybackStatePayload(
            titleId = title?.id.orEmpty(),
            title = title?.title.orEmpty(),
            type = title?.type ?: "movie",
            season = episode?.season,
            episode = episode?.episode,
            streamUrl = directUrl,
            positionMs = clampedStart,
            durationMs = knownDurationMs.coerceAtLeast(0L),
            isPlaying = true,
            subtitleId = subtitle?.id,
            subtitleOffsetMs = offsetMs,
            subtitleLang = subtitle?.lang
        )
        val prev = when {
            title?.type.equals("series", ignoreCase = true) ||
                title?.episodes?.isNotEmpty() == true ||
                episode != null -> MediaScreen.DETAIL
            current.screen != MediaScreen.PLAYER && current.screen != MediaScreen.STREAMS -> current.screen
            else -> current.previousScreen
        }
        val selectedAudio = initialAudioTracks.firstOrNull { it.selected }?.id ?: initialAudioTracks.firstOrNull()?.id
        _uiState.update {
            it.copy(
                isLoading = false,
                isCastRemoteMode = true,
                castStreamUrl = directUrl,
                castAudioTracks = initialAudioTracks,
                castSelectedAudioTrackId = selectedAudio,
                castEmbeddedSubTracks = emptyList(),
                castActiveEmbeddedSubId = null,
                activeStreamFilename = filename ?: it.activeStreamFilename,
                subtitleOffsetMs = offsetMs,
                isSyncingSub = false,
                isMiniPlayer = false,
                isFullscreenLandscape = false,
                previousScreen = prev,
                screen = MediaScreen.PLAYER,
                remotePlaybackState = optimistic,
                castStatusMessage = if (current.tvOnline) "Enviando para a TV Samsung..." else "Abrindo HomeCore TV...",
                infoMessage = if (current.tvOnline) infoMsg else "Abrindo HomeCore TV..."
            )
        }
        probeCastStream(directUrl)
    }

    private fun observeWs() {
        viewModelScope.launch {
            wsClient.connected.collect { connected ->
                _uiState.update { cur ->
                    cur.copy(
                        wsConnected = connected,
                        castStatusMessage = if (!connected && cur.isCastRemoteMode) "Reconectando à TV..." else cur.castStatusMessage
                    )
                }
                if (connected) reconcileTvState(silentIfIdle = true)
            }
        }
        viewModelScope.launch {
            wsClient.events.collect { event ->
                when (event) {
                    is MediaWsEvent.DevicePresence -> {
                        if (event.role.equals("tv", ignoreCase = true) || event.deviceId.contains("tv", ignoreCase = true)) {
                            val now = android.os.SystemClock.elapsedRealtime()
                            if (event.joined) {
                                tvDisconnectGraceJob?.cancel()
                                consecutiveMissingTvCount = 0
                                consecutiveReconcileFailures = 0
                                lastTvStateReceivedAtMs = now
                                _uiState.update { cur ->
                                    cur.copy(
                                        tvOnline = true,
                                        castStatusMessage = if (cur.castStatusMessage == "Reconectando à TV...") null else cur.castStatusMessage
                                    )
                                }
                            } else {
                                val inHandoffGrace = lastCastHandoffAtMs > 0L && (now - lastCastHandoffAtMs) < 15_000L
                                if (!inHandoffGrace) {
                                    if (_uiState.value.isCastRemoteMode) {
                                        _uiState.update { cur ->
                                            if (cur.isCastRemoteMode) cur.copy(castStatusMessage = "Reconectando à TV...") else cur
                                        }
                                        tvDisconnectGraceJob?.cancel()
                                        tvDisconnectGraceJob = viewModelScope.launch {
                                            delay(10_000L)
                                            if (_uiState.value.isCastRemoteMode) {
                                                reconcileTvState(silentIfIdle = false)
                                            }
                                        }
                                    } else {
                                        _uiState.update { it.copy(tvOnline = false) }
                                    }
                                }
                            }
                        }
                    }
                    is MediaWsEvent.PlaybackState -> {
                        if (event.fromDeviceId == wsClient.deviceId) return@collect
                        val incoming = event.state
                        tvDisconnectGraceJob?.cancel()
                        consecutiveReconcileFailures = 0
                        consecutiveMissingTvCount = 0
                        consecutiveIdleTvCount = 0
                        lastTvStateReceivedAtMs = android.os.SystemClock.elapsedRealtime()
                        if (incoming.streamUrl.isNullOrBlank()) {
                            if (android.os.SystemClock.elapsedRealtime() - lastCastHandoffAtMs < 15_000L) {
                                return@collect
                            }
                            _uiState.update { cur ->
                                val endedOnTv = cur.isCastRemoteMode && cur.castStreamUrl != null
                                cur.copy(
                                    remotePlaybackState = null,
                                    castStreamUrl = if (endedOnTv) null else cur.castStreamUrl,
                                    castAudioTracks = if (endedOnTv) emptyList() else cur.castAudioTracks,
                                    castEmbeddedSubTracks = if (endedOnTv) emptyList() else cur.castEmbeddedSubTracks,
                                    castSelectedAudioTrackId = if (endedOnTv) null else cur.castSelectedAudioTrackId,
                                    castActiveEmbeddedSubId = if (endedOnTv) null else cur.castActiveEmbeddedSubId,
                                    infoMessage = if (endedOnTv) "Reprodução encerrada na TV" else cur.infoMessage
                                )
                            }
                            return@collect
                        }
                        if (wasAutoDisconnectedFromCast && !userExplicitlyDisconnectedCast &&
                            !_uiState.value.isCastRemoteMode && _uiState.value.playerState.activeUrl.isNullOrBlank()
                        ) {
                            wasAutoDisconnectedFromCast = false
                            adoptTvPlayback(incoming, openPlayer = false, infoMsg = "Reconectado à TV Samsung")
                            return@collect
                        }
                        var shouldSyncMeta = false
                        _uiState.update { cur ->
                            val prev = cur.remotePlaybackState
                            var merged = incoming
                            if (prev != null && (
                                    prev.streamUrl == incoming.streamUrl ||
                                        (incoming.titleId.isNotBlank() && prev.titleId == incoming.titleId)
                                    )
                            ) {
                                if (incoming.durationMs <= 0L && prev.durationMs > 0L) {
                                    merged = merged.copy(durationMs = prev.durationMs)
                                }
                                if (cur.isCastRemoteMode && lastCastSeekAtMs > 0L) {
                                    val elapsed = android.os.SystemClock.elapsedRealtime() - lastCastSeekAtMs
                                    if (shouldIgnoreStaleCastSeekPosition(
                                            incomingPosMs = merged.positionMs,
                                            lastSeekTargetMs = lastCastSeekTargetMs,
                                            lastSeekDirection = lastCastSeekDirection,
                                            elapsedSinceSeekMs = elapsed
                                        )
                                    ) {
                                        merged = merged.copy(positionMs = prev.positionMs)
                                    } else {
                                        clearCastSeekGuard()
                                    }
                                }
                            }
                            if (shouldSyncCastPlaybackMetadata(cur, incoming)) {
                                shouldSyncMeta = true
                            }
                            cur.copy(
                                tvOnline = true,
                                castStatusMessage = if (cur.isCastRemoteMode && (merged.positionMs > 0L || merged.durationMs > 0L)) null else cur.castStatusMessage,
                                remotePlaybackState = merged,
                                castStreamUrl = if (cur.isCastRemoteMode) merged.streamUrl else cur.castStreamUrl,
                                subtitleOffsetMs = if (cur.isCastRemoteMode) merged.subtitleOffsetMs else cur.subtitleOffsetMs
                            )
                        }
                        if (shouldSyncMeta) syncCastTitleMetadata(incoming)
                    }
                    is MediaWsEvent.ControlCommand -> {
                        if (event.fromDeviceId == wsClient.deviceId ||
                            event.target.equals("tv", ignoreCase = true) ||
                            _uiState.value.isCastRemoteMode
                        ) {
                            return@collect
                        }
                        handleIncomingControl(event.command)
                    }
                    is MediaWsEvent.HandoffStatus -> {
                        _uiState.update { cur ->
                            if (cur.isCastRemoteMode) cur.copy(castStatusMessage = event.message) else cur
                        }
                    }
                    is MediaWsEvent.HandoffError -> {
                        telemetry?.record(
                            level = "warn",
                            category = "cast",
                            event = "handoff_error",
                            imdbId = _uiState.value.selectedTitle?.id,
                            message = event.error
                        )
                        _uiState.update { cur ->
                            cur.copy(
                                castStatusMessage = null,
                                errorMessage = event.error
                            )
                        }
                    }
                    is MediaWsEvent.HandoffRequest -> {
                        if (event.fromDeviceId == wsClient.deviceId) return@collect
                        val req = event.request
                        if (req.target.equals("mobile", ignoreCase = true) && req.streamUrl.isNotBlank()) {
                            playerEngine.load(req.streamUrl, startPositionMs = req.positionMs)
                            playerEngine.setSubtitleDelayMs(req.subtitleOffsetMs)
                            _uiState.update {
                                it.copy(
                                    screen = MediaScreen.PLAYER,
                                    isCastRemoteMode = false,
                                    castStreamUrl = null,
                                    subtitleOffsetMs = req.subtitleOffsetMs,
                                    infoMessage = "Reprodução transferida da TV"
                                )
                            }
                        }
                    }
                    is MediaWsEvent.SubtitleBindingReady -> {
                        val st = _uiState.value
                        if (!st.userSelectedSub && !st.isCastRemoteMode &&
                            event.streamUrl != null && event.streamUrl == st.playerState.activeUrl
                        ) {
                            applyServerSubtitleBinding(event.binding)
                        }
                    }
                    is MediaWsEvent.SubtitleSyncResult -> {
                        val res = event.result
                        val st = _uiState.value
                        val imdbMatches = res.imdbId.isNullOrBlank() || res.imdbId == st.selectedTitle?.id
                        val seasonMatches = res.season == null || res.season <= 0 || res.season == st.selectedEpisode?.season
                        val episodeMatches = res.episode == null || res.episode <= 0 || res.episode == st.selectedEpisode?.episode
                        val expectedTarget = if (st.isCastRemoteMode) "tv" else "mobile"
                        val targetMatches = res.target.isNullOrBlank() || res.target.equals(expectedTarget, ignoreCase = true)
                        if (!imdbMatches || !seasonMatches || !episodeMatches || !targetMatches) {
                            return@collect
                        }
                        subtitleSyncTimeoutJob?.cancel()
                        subtitleSyncTimeoutJob = null
                        val err = res.error
                        if (!err.isNullOrBlank()) {
                            telemetry?.record(
                                level = "warn",
                                category = "subtitle",
                                event = "subtitle_sync_error",
                                imdbId = st.selectedTitle?.id,
                                message = err
                            )
                            _uiState.update {
                                it.copy(
                                    isSyncingSub = false,
                                    errorMessage = "Auto-Sync falhou: $err"
                                )
                            }
                        } else {
                            val offset = res.offsetMs
                            val conf = res.confidence ?: 0.0
                            val confPct = (conf * 100.0).toInt()
                            val canApply = res.applied != false && conf >= 0.45
                            val activeEmb = if (st.isCastRemoteMode) st.castActiveEmbeddedSubId else st.playerState.activeEmbeddedSubId
                            if (canApply && activeEmb == null) {
                                if (!st.isCastRemoteMode) {
                                    playerEngine.setSubtitleDelayMs(offset)
                                }
                                _uiState.update {
                                    it.copy(
                                        isSyncingSub = false,
                                        autoSyncFallbackTries = 0,
                                        subtitleOffsetMs = offset,
                                        infoMessage = "Sync aplicado: ${if (offset >= 0) "+" else ""}${offset}ms ($confPct% confiança)"
                                    )
                                }
                            } else {
                                _uiState.update {
                                    it.copy(
                                        isSyncingSub = false,
                                        autoSyncFallbackTries = 0,
                                        infoMessage = "Baixa confiança ($confPct%) — offset ignorado"
                                    )
                                }
                            }
                        }
                    }
                    is MediaWsEvent.SubtitleSwitch -> {
                        if (event.fromDeviceId == wsClient.deviceId ||
                            event.target.equals("tv", ignoreCase = true) ||
                            _uiState.value.isCastRemoteMode
                        ) {
                            return@collect
                        }
                        val sw = event.switch
                        val found = _uiState.value.subtitles.firstOrNull { it.id == sw.subtitleId }
                        playerEngine.setSubtitleUrl(sw.url ?: found?.url)
                        playerEngine.setSubtitleDelayMs(sw.offsetMs)
                        _uiState.update {
                            it.copy(
                                activeSubtitle = found ?: it.activeSubtitle,
                                subtitleOffsetMs = sw.offsetMs
                            )
                        }
                    }
                    is MediaWsEvent.Raw -> Unit
                }
            }
        }
    }

    private fun observePlayer() {
        viewModelScope.launch {
            playerEngine.state.collect { snapshot ->
                _uiState.update { it.copy(playerState = snapshot) }
                val curTitleId = _uiState.value.selectedTitle?.id
                val nowElapsed = android.os.SystemClock.elapsedRealtime()
                if (!playbackStartedReported && playbackLoadAtMs > 0L &&
                    snapshot.isPlaying && !snapshot.isBuffering && snapshot.positionMs > 0L
                ) {
                    playbackStartedReported = true
                    telemetry?.record(
                        level = "info",
                        category = "playback",
                        event = "playback_started",
                        imdbId = curTitleId,
                        valueMs = (nowElapsed - playbackLoadAtMs).toDouble().coerceAtLeast(0.0),
                        context = mapOf(
                            "width" to snapshot.videoWidth,
                            "height" to snapshot.videoHeight
                        )
                    )
                }
                if (snapshot.isBuffering && playbackStartedReported && bufferingStartedAtMs == 0L) {
                    bufferingStartedAtMs = nowElapsed
                } else if (!snapshot.isBuffering && bufferingStartedAtMs > 0L) {
                    val stallMs = nowElapsed - bufferingStartedAtMs
                    bufferingStartedAtMs = 0L
                    if (stallMs >= 400L) {
                        telemetry?.record(
                            level = "warn",
                            category = "playback",
                            event = "buffering_stall",
                            imdbId = curTitleId,
                            valueMs = stallMs.toDouble(),
                            context = mapOf("position_ms" to snapshot.positionMs)
                        )
                    }
                }
                val statusMsg = snapshot.statusMessage
                if (!statusMsg.isNullOrBlank() && statusMsg != lastPlayerStatusReported &&
                    (statusMsg.startsWith("Erro") || statusMsg.startsWith("Falha"))
                ) {
                    lastPlayerStatusReported = statusMsg
                    telemetry?.record(
                        level = "error",
                        category = "playback",
                        event = "mpv_error",
                        imdbId = curTitleId,
                        message = statusMsg
                    )
                } else if (statusMsg.isNullOrBlank()) {
                    lastPlayerStatusReported = null
                }
                // If a resumed saved direct URL failed (e.g., expired RD link), fall back once to streams_cache.
                if (resumingFromSavedUrl && !resumeFallbackAttempted &&
                    snapshot.statusMessage?.startsWith("Falha ao abrir") == true
                ) {
                    resumingFromSavedUrl = false
                    resumeFallbackAttempted = true
                    telemetry?.record(
                        level = "warn",
                        category = "stream",
                        event = "saved_stream_fallback",
                        imdbId = curTitleId,
                        message = "Saved direct URL failed; falling back to streams cache"
                    )
                    _uiState.update { it.copy(infoMessage = "Link salvo expirou — buscando fonte em cache...") }
                    playBestStream(resumeFallbackEpisode, startPositionMs = resumeFallbackStartMs)
                }
                // Clear fallback flag once playback actually advances.
                if (resumingFromSavedUrl && snapshot.positionMs > 1_000L && snapshot.durationMs > 0L) {
                    resumingFromSavedUrl = false
                }
                // Reset completion flag when starting a new playback session well before the end.
                if (snapshot.isPlaying && !snapshot.eofReached && snapshot.durationMs > 0L &&
                    snapshot.positionMs < (snapshot.durationMs * 85L) / 100L
                ) {
                    currentPlaybackCompleted = false
                }
                // Mark as watched immediately when reaching natural end-of-file (avoids resetting to 0%).
                if (snapshot.eofReached && !currentPlaybackCompleted && snapshot.durationMs > 0L) {
                    currentPlaybackCompleted = true
                    persistWatchProgress(forceCompleted = true)
                    val cur = _uiState.value
                    val nextEp = getNextEpisode(cur)
                    if (nextEp != null && cur.config.autoPlayNext) {
                        _uiState.update { it.copy(infoMessage = "Episódio concluído") }
                    } else {
                        _uiState.update { it.copy(infoMessage = "Marcado como assistido") }
                    }
                }
                // Periodically persist watch progress + last_stream_info every 15s while playing.
                if (snapshot.isPlaying && snapshot.positionMs > 5_000L && snapshot.durationMs > 0L) {
                    val now = android.os.SystemClock.elapsedRealtime()
                    if (now - lastProgressPersistAtMs >= 15_000L) {
                        lastProgressPersistAtMs = now
                        persistWatchProgress()
                    }
                }
                // Preload next episode torrent metadata/streams/URL/subtitle once playback reaches 80%.
                if (snapshot.isPlaying && snapshot.durationMs >= 60_000L &&
                    snapshot.positionMs >= (snapshot.durationMs * 80L) / 100L
                ) {
                    maybePreloadNextEpisode()
                }
            }
        }
    }

    private fun clearPreloadedNext() {
        preloadJob?.cancel()
        preloadJob = null
        preloadedNext = null
        preloadingNextKey = null
        if (_uiState.value.isNextEpisodePreloaded) {
            _uiState.update { it.copy(isNextEpisodePreloaded = false) }
        }
    }

    private fun maybePreloadNextEpisode() {
        val current = _uiState.value
        val title = current.selectedTitle ?: return
        val nextEp = getNextEpisode(current) ?: return
        val key = "${title.id}:${nextEp.season}:${nextEp.episode}"
        if (preloadedNext?.key == key || preloadingNextKey == key) return
        preloadingNextKey = key
        preloadJob?.cancel()
        preloadJob = viewModelScope.launch {
            runCatching {
                val (streamsRes, subsRes) = coroutineScope {
                    val st = async {
                        runCatching {
                            api.getStreams(
                                titleId = title.id,
                                season = nextEp.season,
                                episode = nextEp.episode,
                                mediaType = title.type
                            )
                        }
                    }
                    val sb = async {
                        runCatching {
                            api.getSubtitles(
                                titleId = title.id,
                                season = nextEp.season,
                                episode = nextEp.episode,
                                mediaType = title.type
                            )
                        }
                    }
                    st.await() to sb.await()
                }
                val streams = streamsRes.getOrNull().orEmpty()
                val ranked = rankStreamsForDevice(streams)
                val best = ranked.firstOrNull() ?: return@runCatching
                val resolved = api.resolveStream(
                    MediaResolveRequest(
                        streamId = best.id.takeIf { it.isNotBlank() },
                        infoHash = best.infoHash,
                        fileIdx = best.fileIdx,
                        url = best.url,
                        title = title.title,
                        imdbId = title.id,
                        mediaType = title.type,
                        season = nextEp.season,
                        episode = nextEp.episode,
                        positionSeconds = 0.0
                    )
                )
                val directUrl = api.resolveDirectStreamUrl(resolved.url)
                val subs = resolved.subtitles.ifEmpty { subsRes.getOrDefault(emptyList()) }
                val filename = resolved.filename ?: best.title
                val grouped = groupAndRankSubtitles(subs, filename)
                val prefNorm = normalizeSubLang(_uiState.value.config.preferredSubtitleLang)
                val autoLang = if (_uiState.value.config.subtitleAutoSync) {
                    grouped.keys.firstOrNull { it == prefNorm } ?: grouped.keys.firstOrNull()
                } else null
                var chosenSub = autoLang?.let { grouped[it]?.firstOrNull() }
                var localSubPath: String? = null
                if (autoLang != null) {
                    val ctx = appContext
                    for (cand in grouped[autoLang].orEmpty().take(5)) {
                        val dl = if (ctx != null) api.downloadSubtitleToCache(ctx.cacheDir, cand.url) else cand.url
                        if (dl != null) {
                            chosenSub = cand
                            localSubPath = dl
                            break
                        }
                    }
                }
                if (_uiState.value.selectedTitle?.id == title.id) {
                    preloadedNext = PreloadedNextEpisode(
                        key = key,
                        titleId = title.id,
                        episode = nextEp,
                        streams = ranked,
                        bestStream = best,
                        resolved = resolved,
                        directUrl = directUrl,
                        filename = filename,
                        subtitles = subs,
                        subtitleGroups = grouped,
                        autoSubLang = autoLang,
                        chosenSub = chosenSub,
                        localSubPath = localSubPath,
                        preloadedAtMs = android.os.SystemClock.elapsedRealtime()
                    )
                    _uiState.update { it.copy(isNextEpisodePreloaded = true) }
                }
            }
            if (preloadingNextKey == key) {
                preloadingNextKey = null
            }
        }
    }

    private fun handleIncomingControl(cmd: ControlCommandPayload) {
        when (cmd.command.lowercase()) {
            "play" -> playerEngine.play()
            "pause" -> playerEngine.pause()
            "seek" -> cmd.positionMs?.let { playerEngine.seekTo(it) }
            "seek_by" -> cmd.deltaMs?.let { playerEngine.seekBy(it) }
            "subtitle_offset" -> cmd.subtitleOffsetMs?.let { offset ->
                playerEngine.setSubtitleDelayMs(offset)
                _uiState.update { it.copy(subtitleOffsetMs = offset) }
            }
        }
    }

    fun loadHome(isRefresh: Boolean = false) {
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isLoading = !isRefresh && it.catalog.isEmpty(),
                    isRefreshing = isRefresh,
                    errorMessage = null
                )
            }
            val results = coroutineScope {
                val h = async { runCatching { api.getContinueWatching() } }
                val w = async { runCatching { api.getWatchedHistory() } }
                val c = async { runCatching { api.getCatalog() } }
                val m = async { runCatching { api.getCatalog(type = "movie") } }
                val s = async { runCatching { api.getCatalog(type = "series") } }
                val cfg = async { runCatching { api.getConfig() } }
                val rat = async { runCatching { api.getRatings() } }
                val rec = async { runCatching { api.getRecommendations() } }
                listOf(h.await(), w.await(), c.await(), m.await(), s.await(), cfg.await(), rat.await(), rec.await())
            }
            @Suppress("UNCHECKED_CAST")
            val hRes = results[0] as Result<List<WatchHistoryEntry>>
            @Suppress("UNCHECKED_CAST")
            val wRes = results[1] as Result<List<WatchHistoryEntry>>
            @Suppress("UNCHECKED_CAST")
            val cRes = results[2] as Result<List<MediaTitleSummary>>
            @Suppress("UNCHECKED_CAST")
            val mRes = results[3] as Result<List<MediaTitleSummary>>
            @Suppress("UNCHECKED_CAST")
            val sRes = results[4] as Result<List<MediaTitleSummary>>
            @Suppress("UNCHECKED_CAST")
            val cfgRes = results[5] as Result<MediaConfig>
            @Suppress("UNCHECKED_CAST")
            val ratRes = results[6] as Result<Map<String, Int>>
            @Suppress("UNCHECKED_CAST")
            val recRes = results[7] as Result<MediaRecommendationsResponse>

            _uiState.update { current ->
                val mergedWatched = wRes.getOrElse { current.watchedHistory }
                val ratingsFromWatched = mergedWatched.mapNotNull { e ->
                    e.userRating?.let { r -> e.titleId to r }
                }.toMap()
                val mergedRatings = ratRes.getOrElse { current.userRatings } + ratingsFromWatched
                val recData = recRes.getOrNull()
                current.copy(
                    isLoading = false,
                    isRefreshing = false,
                    continueWatching = hRes.getOrElse { current.continueWatching },
                    watchedHistory = mergedWatched,
                    userRatings = mergedRatings,
                    recommendations = recData?.shelves ?: current.recommendations,
                    tasteProfile = recData?.profile ?: current.tasteProfile,
                    catalog = cRes.getOrElse { current.catalog },
                    moviesCatalog = mRes.getOrElse { current.moviesCatalog },
                    seriesCatalog = sRes.getOrElse { current.seriesCatalog },
                    config = cfgRes.getOrNull()?.let { remote ->
                        localPrefs?.mergeInto(remote) ?: remote
                    } ?: current.config,
                    errorMessage = cRes.exceptionOrNull()?.message
                        ?: hRes.exceptionOrNull()?.message
                )
            }
            reconcileTvState(silentIfIdle = true)
        }
    }

    fun refreshHome() = loadHome(isRefresh = true)

    fun removeFromContinueWatching(entry: WatchHistoryEntry) {
        val targetId = entry.titleId
        if (targetId.isBlank()) return
        val prevContinue = _uiState.value.continueWatching
        val prevWatched = _uiState.value.watchedHistory
        _uiState.update { current ->
            current.copy(
                continueWatching = current.continueWatching.filterNot { it.titleId == targetId },
                watchedHistory = current.watchedHistory.filterNot { it.titleId == targetId }
            )
        }
        viewModelScope.launch {
            runCatching { api.deleteWatchHistory(targetId) }
                .onSuccess {
                    _uiState.update { it.copy(infoMessage = "\"${entry.title}\" removido do histórico") }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            continueWatching = prevContinue,
                            watchedHistory = prevWatched,
                            errorMessage = err.message ?: "Falha ao remover do histórico"
                        )
                    }
                }
        }
    }

    fun selectHomeCategory(category: String) {
        _uiState.update { it.copy(selectedHomeCategory = category) }
    }

    fun setSearchTypeFilter(type: String?) {
        _uiState.update { it.copy(searchTypeFilter = type) }
        val q = _uiState.value.searchQuery.trim()
        if (q.isNotEmpty()) {
            runSearch(recordHistory = false)
        }
    }

    fun clearSearch() {
        searchDebounceJob?.cancel()
        searchRequestJob?.cancel()
        _uiState.update { it.copy(searchQuery = "", searchResults = emptyList(), isLoading = false, errorMessage = null) }
    }

    fun updateSearchQuery(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
        searchDebounceJob?.cancel()
        val trimmed = query.trim()
        if (trimmed.isEmpty()) {
            _uiState.update { it.copy(searchResults = emptyList(), isLoading = false) }
            return
        }
        if (trimmed.length >= 2) {
            searchDebounceJob = viewModelScope.launch {
                delay(350L)
                runSearch(recordHistory = false)
            }
        }
    }

    fun runSearch(recordHistory: Boolean = true) {
        searchDebounceJob?.cancel()
        searchRequestJob?.cancel()
        val q = _uiState.value.searchQuery.trim()
        if (q.isEmpty()) {
            _uiState.update { it.copy(searchResults = emptyList(), isLoading = false) }
            return
        }
        val typeFilter = _uiState.value.searchTypeFilter
        searchRequestJob = viewModelScope.launch {
            _uiState.update { current ->
                val updatedHistory = if (recordHistory) {
                    (listOf(q) + current.recentSearches.filterNot { it.equals(q, ignoreCase = true) }).take(8)
                } else {
                    current.recentSearches
                }
                current.copy(isLoading = true, errorMessage = null, recentSearches = updatedHistory)
            }
            runCatching { api.searchTitles(q, type = typeFilter) }
                .onSuccess { results ->
                    _uiState.update { it.copy(isLoading = false, searchResults = results) }
                }
                .onFailure { err ->
                    _uiState.update { it.copy(isLoading = false, errorMessage = err.message) }
                }
        }
    }

    fun openTitleDetailOnly(titleId: String, season: Int? = null, episode: Int? = null) {
        openTitle(titleId, initialSeason = season, initialEpisode = episode)
    }

    fun quickPlayTitle(titleId: String) {
        if (_uiState.value.selectedTitle?.id != titleId) clearPreloadedNext()
        val existingHistory = _uiState.value.continueWatching.firstOrNull { it.titleId == titleId }
        if (existingHistory != null) {
            openHistoryEntry(existingHistory)
            return
        }
        playbackJob?.cancel()
        subtitleJob?.cancel()
        subtitleSyncTimeoutJob?.cancel()
        playbackJob = viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            runCatching { api.getTitleDetail(titleId) }
                .onSuccess { detail ->
                    val isSeries = detail.type.equals("series", ignoreCase = true) || detail.episodes.isNotEmpty()
                    val firstEp = if (isSeries) {
                        detail.episodes.minWithOrNull(compareBy({ it.season }, { it.episode }))
                            ?: MediaEpisode(id = "${detail.id}:1:1", season = 1, episode = 1, title = "Episódio 1")
                    } else null
                    _uiState.update {
                        it.copy(
                            selectedTitle = detail,
                            selectedEpisode = firstEp,
                            browsingTitle = detail,
                            browsingEpisode = firstEp
                        )
                    }
                    playBestStream(firstEp, titleOverride = detail)
                }
                .onFailure { err ->
                    _uiState.update { it.copy(isLoading = false, errorMessage = err.message) }
                }
        }
    }

    fun loadStreamsInPlace(episode: MediaEpisode? = null) {
        val title = _uiState.value.selectedTitle ?: return
        val isSeries = title.type.equals("series", ignoreCase = true)
        val targetEpisode = episode ?: _uiState.value.selectedEpisode ?: if (isSeries) {
            MediaEpisode(id = "${title.id}:1:1", season = 1, episode = 1, title = "Episódio 1")
        } else null
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isLoadingStreams = true,
                    errorMessage = null,
                    selectedEpisode = targetEpisode
                )
            }
            runCatching {
                api.getStreams(
                    titleId = title.id,
                    season = targetEpisode?.season,
                    episode = targetEpisode?.episode,
                    mediaType = title.type
                )
            }.onSuccess { streams ->
                val ranked = rankStreamsForDevice(streams)
                _uiState.update { it.copy(isLoadingStreams = false, streams = ranked) }
            }.onFailure { err ->
                _uiState.update { it.copy(isLoadingStreams = false, errorMessage = err.message) }
            }
        }
    }

    fun setFullscreenLandscape(enabled: Boolean) {
        _uiState.update { it.copy(isFullscreenLandscape = enabled) }
    }

    fun getNextEpisode(state: MediaUiState = _uiState.value): MediaEpisode? {
        val eps = state.selectedTitle?.episodes.orEmpty()
        if (eps.isEmpty()) return null
        val cur = state.selectedEpisode ?: return null
        val sorted = eps.sortedWith(compareBy({ it.season }, { it.episode }))
        val idx = sorted.indexOfFirst { it.season == cur.season && it.episode == cur.episode }
        return if (idx in 0 until sorted.lastIndex) sorted[idx + 1] else null
    }

    fun playNextEpisode() {
        val next = getNextEpisode()
        if (next != null) {
            playBestStream(next, startPositionMs = 0L)
        } else {
            _uiState.update { it.copy(infoMessage = "Você já está no último episódio disponível.") }
        }
    }

    fun openTitle(titleId: String, initialSeason: Int? = null, initialEpisode: Int? = null) {
        openTitleJob?.cancel()
        detailStreamsJob?.cancel()
        val optimistic = findOptimisticTitleDetail(_uiState.value, titleId)
        if (optimistic != null) {
            val isOptSeries = optimistic.type.equals("series", ignoreCase = true) || optimistic.episodes.isNotEmpty()
            val optEp = if (isOptSeries && (initialSeason != null || initialEpisode != null)) {
                val s = initialSeason?.takeIf { it > 0 } ?: 1
                val e = initialEpisode?.takeIf { it > 0 } ?: 1
                optimistic.episodes.firstOrNull { it.season == s && it.episode == e }
                    ?: MediaEpisode(id = "${optimistic.id}:$s:$e", season = s, episode = e, title = "Episódio $e")
            } else null
            _uiState.update { cur ->
                val hasPlayback = cur.playerState.activeUrl != null || cur.hasActiveCastPlayback
                val returnScreen = when (cur.screen) {
                    MediaScreen.SEARCH -> MediaScreen.SEARCH
                    MediaScreen.DOWNLOADS -> MediaScreen.DOWNLOADS
                    MediaScreen.DETAIL -> cur.detailReturnScreen
                    else -> MediaScreen.HOME
                }
                cur.copy(
                    isLoading = true,
                    errorMessage = null,
                    browsingTitle = optimistic,
                    browsingEpisode = optEp,
                    browsingStreams = emptyList(),
                    isLoadingBrowsingStreams = false,
                    detailReturnScreen = returnScreen,
                    isMiniPlayer = if (cur.screen == MediaScreen.PLAYER && hasPlayback) true else cur.isMiniPlayer,
                    isFullscreenLandscape = false,
                    screen = MediaScreen.DETAIL
                )
            }
        } else {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
        }
        openTitleJob = viewModelScope.launch {
            runCatching { api.getTitleDetail(titleId) }
                .onSuccess { detail ->
                    val isSeries = detail.type.equals("series", ignoreCase = true) || detail.episodes.isNotEmpty()
                    val current = _uiState.value
                    val pickedEp = if (isSeries) {
                        when {
                            initialSeason != null || initialEpisode != null -> {
                                val targetSeason = initialSeason?.takeIf { it > 0 } ?: 1
                                val targetEpisode = initialEpisode?.takeIf { it > 0 } ?: 1
                                detail.episodes.firstOrNull { it.season == targetSeason && it.episode == targetEpisode }
                                    ?: detail.episodes.firstOrNull { it.season == targetSeason }
                                    ?: MediaEpisode(
                                        id = "${detail.id}:$targetSeason:$targetEpisode",
                                        season = targetSeason,
                                        episode = targetEpisode,
                                        title = "Episódio $targetEpisode"
                                    )
                            }
                            current.selectedTitle?.id == detail.id && current.selectedEpisode != null -> {
                                current.selectedEpisode
                            }
                            else -> {
                                val hist = current.continueWatching.firstOrNull { it.titleId == detail.id }
                                val hSeason = hist?.season?.takeIf { it > 0 }
                                val hEp = hist?.episode?.takeIf { it > 0 }
                                if (hSeason != null && hEp != null) {
                                    detail.episodes.firstOrNull { it.season == hSeason && it.episode == hEp }
                                        ?: detail.episodes.firstOrNull { it.season == hSeason }
                                        ?: MediaEpisode(
                                            id = "${detail.id}:$hSeason:$hEp",
                                            season = hSeason,
                                            episode = hEp,
                                            title = "Episódio $hEp"
                                        )
                                } else {
                                    detail.episodes.minWithOrNull(compareBy({ it.season }, { it.episode }))
                                        ?: MediaEpisode(
                                            id = "${detail.id}:1:1",
                                            season = 1,
                                            episode = 1,
                                            title = "Episódio 1"
                                        )
                                }
                            }
                        }
                    } else null
                    _uiState.update { cur ->
                        if (optimistic != null && cur.browsingTitle?.id != null && cur.browsingTitle.id != detail.id) {
                            return@update cur.copy(isLoading = false)
                        }
                        val hasPlayback = cur.playerState.activeUrl != null || cur.hasActiveCastPlayback
                        val returnScreen = when (cur.screen) {
                            MediaScreen.SEARCH -> MediaScreen.SEARCH
                            MediaScreen.DOWNLOADS -> MediaScreen.DOWNLOADS
                            MediaScreen.DETAIL -> cur.detailReturnScreen
                            else -> MediaScreen.HOME
                        }
                        cur.copy(
                            isLoading = false,
                            browsingTitle = detail,
                            browsingEpisode = pickedEp,
                            browsingStreams = if (cur.browsingTitle?.id == detail.id) cur.browsingStreams else emptyList(),
                            isLoadingBrowsingStreams = if (cur.browsingTitle?.id == detail.id) cur.isLoadingBrowsingStreams else false,
                            detailReturnScreen = returnScreen,
                            isMiniPlayer = if (cur.screen == MediaScreen.PLAYER && hasPlayback) true else cur.isMiniPlayer,
                            isFullscreenLandscape = false,
                            screen = MediaScreen.DETAIL
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update { cur ->
                        if (optimistic != null && cur.browsingTitle?.id == optimistic.id) {
                            cur.copy(isLoading = false, infoMessage = "Não foi possível atualizar todos os detalhes agora")
                        } else {
                            cur.copy(isLoading = false, errorMessage = err.message)
                        }
                    }
                }
        }
    }

    fun loadDetailStreams(episode: MediaEpisode? = null) {
        val title = _uiState.value.browsingTitle ?: return
        val isSeries = title.type.equals("series", ignoreCase = true) || title.episodes.isNotEmpty()
        val currentBrowsingEp = _uiState.value.browsingEpisode?.takeIf { ep ->
            ep.id.startsWith("${title.id}:") || (title.episodes.isNotEmpty() && title.episodes.any { it.season == ep.season && it.episode == ep.episode })
        }
        val targetEpisode = episode ?: currentBrowsingEp ?: if (isSeries) {
            title.episodes.minWithOrNull(compareBy({ it.season }, { it.episode }))
                ?: MediaEpisode(id = "${title.id}:1:1", season = 1, episode = 1, title = "Episódio 1")
        } else null
        detailStreamsJob?.cancel()
        detailStreamsJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isLoadingBrowsingStreams = true,
                    errorMessage = null,
                    browsingEpisode = targetEpisode,
                    browsingStreams = emptyList()
                )
            }
            runCatching {
                api.getStreams(
                    titleId = title.id,
                    season = targetEpisode?.season,
                    episode = targetEpisode?.episode,
                    mediaType = title.type
                )
            }.onSuccess { streams ->
                val ranked = rankStreamsForDevice(streams)
                _uiState.update { cur ->
                    if (cur.browsingTitle?.id != title.id) return@update cur
                    cur.copy(isLoadingBrowsingStreams = false, browsingStreams = ranked)
                }
            }.onFailure { err ->
                _uiState.update { cur ->
                    if (cur.browsingTitle?.id != title.id) return@update cur
                    cur.copy(isLoadingBrowsingStreams = false, errorMessage = err.message)
                }
            }
        }
    }

    fun playBestFromDetail(episode: MediaEpisode? = null) {
        val title = _uiState.value.browsingTitle ?: return
        playBestStream(episode = episode, startPositionMs = 0L, titleOverride = title)
    }

    fun playDetailStream(stream: MediaStream, episode: MediaEpisode? = null) {
        val title = _uiState.value.browsingTitle ?: return
        playStream(
            stream = stream,
            startPositionMs = 0L,
            titleOverride = title,
            episodeOverride = episode ?: _uiState.value.browsingEpisode
        )
    }

    fun openHistoryEntry(entry: WatchHistoryEntry) {
        if (_uiState.value.selectedTitle?.id != entry.titleId) clearPreloadedNext()
        val resumeMs = entry.positionMs.coerceAtLeast(0L)
        playbackJob?.cancel()
        subtitleJob?.cancel()
        subtitleSyncTimeoutJob?.cancel()
        playbackJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isLoading = true,
                    errorMessage = null,
                    subtitleOffsetMs = entry.subtitleOffsetMs,
                    infoMessage = if (resumeMs > 5_000L) "Retomando ${entry.title}..." else null
                )
            }
            runCatching { api.getTitleDetail(entry.titleId) }
                .onSuccess { detail ->
                    val isSeries = detail.type.equals("series", ignoreCase = true)
                    val targetSeason = entry.season?.takeIf { it > 0 } ?: 1
                    val targetEpisode = entry.episode?.takeIf { it > 0 } ?: 1
                    val pickedEp = if (isSeries) {
                        detail.episodes.firstOrNull { it.season == targetSeason && it.episode == targetEpisode }
                            ?: MediaEpisode(
                                id = "${detail.id}:$targetSeason:$targetEpisode",
                                season = targetSeason,
                                episode = targetEpisode,
                                title = "Episódio $targetEpisode"
                            )
                    } else null
                    _uiState.update {
                        it.copy(
                            selectedTitle = detail,
                            selectedEpisode = pickedEp,
                            browsingTitle = detail,
                            browsingEpisode = pickedEp
                        )
                    }
                    val savedUrl = entry.lastStreamInfo?.url?.trim().orEmpty()
                    if (savedUrl.startsWith("http://") || savedUrl.startsWith("https://")) {
                        resumeFromSavedStream(detail, pickedEp, entry.lastStreamInfo!!, resumeMs)
                    } else {
                        playBestStream(pickedEp, startPositionMs = resumeMs, titleOverride = detail)
                    }
                }
                .onFailure { err ->
                    _uiState.update { it.copy(isLoading = false, errorMessage = err.message) }
                }
        }
    }

    private suspend fun resumeFromSavedStream(
        title: MediaTitleDetail,
        episode: MediaEpisode?,
        saved: com.homecore.taskcart.media.data.SavedStreamInfo,
        startPositionMs: Long
    ) {
        val rawUrl = saved.url?.trim().orEmpty()
        val directUrl = api.resolveDirectStreamUrl(rawUrl)
        val prefNorm = normalizeSubLang(_uiState.value.config.preferredSubtitleLang)
        val autoEnabled = _uiState.value.config.subtitleAutoSync
        val offset = saved.offsetMs
        activeStreamInfoHash = saved.infoHash
        activeStreamFileIdx = saved.fileIdx
        resumingFromSavedUrl = true
        resumeFallbackAttempted = false
        resumeFallbackEpisode = episode
        resumeFallbackStartMs = startPositionMs

        if (_uiState.value.isCastRemoteMode) {
            val savedSub = saved.subUrl?.takeIf { it.isNotBlank() }?.let { subUrl ->
                MediaSubtitle(
                    id = "saved",
                    lang = saved.subLang ?: prefNorm,
                    label = saved.subLang ?: "Salva",
                    url = subUrl,
                    offsetMs = offset
                )
            }
            castResolvedToTv(
                directUrl = directUrl,
                title = title,
                episode = episode,
                startPositionMs = startPositionMs,
                subtitle = savedSub,
                offsetMs = offset,
                filename = saved.filename,
                infoMsg = if (startPositionMs > 5_000L) "Retomando na TV Samsung..." else "Reproduzindo na TV Samsung"
            )
            viewModelScope.launch {
                val subs = runCatching {
                    api.getSubtitles(
                        titleId = title.id,
                        season = episode?.season,
                        episode = episode?.episode,
                        mediaType = title.type
                    )
                }.getOrDefault(emptyList())
                val grouped = groupAndRankSubtitles(subs, saved.filename)
                val autoLang = if (autoEnabled) {
                    grouped.keys.firstOrNull { it == prefNorm } ?: grouped.keys.firstOrNull()
                } else null
                val cand = autoLang?.let { grouped[it]?.firstOrNull() }
                _uiState.update {
                    it.copy(
                        subtitles = subs,
                        subtitleGroups = grouped,
                        activeSubNormLang = if (savedSub != null) autoLang else null,
                        activeSubtitle = savedSub
                    )
                }
            }
            return
        }

        (playerEngine as? com.homecore.taskcart.media.player.MpvPlayerEngine)
            ?.setSubtitlePreference(prefNorm, autoEnabled)
        val audioPriority = buildAudioPriorityList(title.originalLanguage)
        playerEngine.setPreferredAudioLangs(audioPriority)
        playerEngine.load(directUrl, startPositionMs = startPositionMs.coerceAtLeast(0L))
        playerEngine.setSubtitleDelayMs(offset)

        _uiState.update {
            it.copy(
                isLoading = false,
                activeStreamFilename = saved.filename,
                subtitleOffsetMs = offset,
                isSyncingSub = false,
                isCastRemoteMode = false,
                isMiniPlayer = false,
                isFullscreenLandscape = false,
                previousScreen = if (title.type.equals("series", ignoreCase = true) ||
                    title.episodes.isNotEmpty() || episode != null
                ) MediaScreen.DETAIL else MediaScreen.HOME,
                screen = MediaScreen.PLAYER,
                infoMessage = if (startPositionMs > 5_000L) "Retomando link salvo..." else null
            )
        }
        broadcastPlaybackState()
        // Fetch subtitle list in background (won't delay video start!)
        viewModelScope.launch {
            val subs = runCatching {
                api.getSubtitles(
                    titleId = title.id,
                    season = episode?.season,
                    episode = episode?.episode,
                    mediaType = title.type
                )
            }.getOrDefault(emptyList())
            val grouped = groupAndRankSubtitles(subs, saved.filename)
            val autoLang = if (autoEnabled) {
                grouped.keys.firstOrNull { it == prefNorm } ?: grouped.keys.firstOrNull()
            } else null
            val cand = autoLang?.let { grouped[it]?.firstOrNull() }
            _uiState.update {
                it.copy(
                    subtitles = subs,
                    subtitleGroups = grouped,
                    activeSubNormLang = autoLang,
                    activeSubtitle = cand
                )
            }
            if (autoEnabled && cand != null && !_uiState.value.isCastRemoteMode && _uiState.value.playerState.activeEmbeddedSubId == null) {
                if (!cand.url.contains("/api/media/embedded-sub")) {
                    val ctx = appContext
                    val localPath = if (ctx != null) api.downloadSubtitleToCache(ctx.cacheDir, cand.url) else cand.url
                    if (localPath != null && !_uiState.value.isCastRemoteMode && _uiState.value.playerState.activeEmbeddedSubId == null) {
                        playerEngine.setSubtitleUrl(localPath)
                    }
                }
            }
        }
    }

    fun loadStreams(episode: MediaEpisode? = null) {
        val title = _uiState.value.browsingTitle ?: _uiState.value.selectedTitle ?: return
        val isSeries = title.type.equals("series", ignoreCase = true) || title.episodes.isNotEmpty()
        val targetEpisode = episode ?: _uiState.value.browsingEpisode?.takeIf {
            it.id.startsWith("${title.id}:") || title.episodes.any { ep -> ep.season == it.season && ep.episode == it.episode }
        } ?: _uiState.value.selectedEpisode?.takeIf {
            _uiState.value.selectedTitle?.id == title.id
        } ?: if (isSeries) {
            MediaEpisode(id = "${title.id}:1:1", season = 1, episode = 1, title = "Episódio 1")
        } else null
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isLoading = true,
                    errorMessage = null,
                    selectedEpisode = targetEpisode
                )
            }
            val streamsResult = runCatching {
                api.getStreams(
                    titleId = title.id,
                    season = targetEpisode?.season,
                    episode = targetEpisode?.episode,
                    mediaType = title.type
                )
            }
            val subsResult = runCatching {
                api.getSubtitles(
                    titleId = title.id,
                    season = targetEpisode?.season,
                    episode = targetEpisode?.episode,
                    mediaType = title.type
                )
            }
            streamsResult
                .onSuccess { streams ->
                    val subs = subsResult.getOrDefault(emptyList())
                    val grouped = groupAndRankSubtitles(subs, null)
                    val prefNorm = normalizeSubLang(_uiState.value.config.preferredSubtitleLang)
                    val autoLang = if (_uiState.value.config.subtitleAutoSync) {
                        grouped.keys.firstOrNull { it == prefNorm } ?: grouped.keys.firstOrNull()
                    } else null
                    val defaultSub = autoLang?.let { grouped[it]?.firstOrNull() }
                    val ranked = rankStreamsForDevice(streams)
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            streams = ranked,
                            subtitles = subs,
                            subtitleGroups = grouped,
                            subtitleGroupIdx = emptyMap(),
                            activeSubNormLang = autoLang,
                            activeSubtitle = defaultSub,
                            screen = MediaScreen.STREAMS
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update { it.copy(isLoading = false, errorMessage = err.message) }
                }
        }
    }

    fun playStream(
        stream: MediaStream,
        startPositionMs: Long = 0L,
        titleOverride: MediaTitleDetail? = null,
        episodeOverride: MediaEpisode? = null,
        prefetchedSubs: List<MediaSubtitle>? = null,
        rankedStreamsOverride: List<MediaStream>? = null,
        fallbackCandidates: List<MediaStream> = emptyList()
    ) {
        launchPlayStream(
            stream = stream,
            startPositionMs = startPositionMs,
            titleOverride = titleOverride,
            episodeOverride = episodeOverride,
            prefetchedSubs = prefetchedSubs,
            rankedStreamsOverride = rankedStreamsOverride,
            fallbackCandidates = fallbackCandidates,
            cancelExisting = true
        )
    }

    private fun launchPlayStream(
        stream: MediaStream,
        startPositionMs: Long = 0L,
        titleOverride: MediaTitleDetail? = null,
        episodeOverride: MediaEpisode? = null,
        prefetchedSubs: List<MediaSubtitle>? = null,
        rankedStreamsOverride: List<MediaStream>? = null,
        fallbackCandidates: List<MediaStream> = emptyList(),
        cancelExisting: Boolean
    ) {
        val title = titleOverride ?: _uiState.value.selectedTitle
        val episode = episodeOverride ?: _uiState.value.selectedEpisode
        if (cancelExisting) {
            playbackJob?.cancel()
            subtitleJob?.cancel()
            subtitleSyncTimeoutJob?.cancel()
        }
        playbackJob = viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            runCatching {
                api.resolveStream(
                    MediaResolveRequest(
                        streamId = stream.id.takeIf { it.isNotBlank() },
                        infoHash = stream.infoHash,
                        fileIdx = stream.fileIdx,
                        url = stream.url,
                        title = title?.title,
                        imdbId = title?.id,
                        mediaType = title?.type,
                        season = episode?.season,
                        episode = episode?.episode,
                        positionSeconds = (startPositionMs / 1000.0).takeIf { it > 0.0 }
                    )
                )
            }.onSuccess { resolved ->
                val directUrl = api.resolveDirectStreamUrl(resolved.url)
                if (isTorrentioPlaceholderUrl(directUrl)) {
                    telemetry?.record(
                        level = "warn",
                        category = "stream",
                        event = "torrentio_placeholder_skipped",
                        imdbId = title?.id,
                        message = "Torrentio placeholder video skipped",
                        context = mapOf("has_fallback" to fallbackCandidates.isNotEmpty())
                    )
                    if (fallbackCandidates.isNotEmpty()) {
                        launchPlayStream(
                            stream = fallbackCandidates.first(),
                            startPositionMs = startPositionMs,
                            titleOverride = title,
                            episodeOverride = episode,
                            prefetchedSubs = resolved.subtitles.ifEmpty { prefetchedSubs.orEmpty() },
                            rankedStreamsOverride = rankedStreamsOverride,
                            fallbackCandidates = fallbackCandidates.drop(1),
                            cancelExisting = false
                        )
                    } else {
                        _uiState.update {
                            it.copy(
                                isLoading = false,
                                errorMessage = "Fonte ainda baixando no Real-Debrid — tente outra fonte"
                            )
                        }
                    }
                    return@onSuccess
                }
                val switchingTitle = title != null && _uiState.value.selectedTitle?.id != title.id
                if (switchingTitle) {
                    clearPreloadedNext()
                }
                var subs = resolved.subtitles.ifEmpty {
                    prefetchedSubs ?: if (!switchingTitle) _uiState.value.subtitles else emptyList()
                }
                if (subs.isEmpty() && title != null) {
                    subs = runCatching {
                        api.getSubtitles(
                            titleId = title.id,
                            season = episode?.season,
                            episode = episode?.episode,
                            mediaType = title.type
                        )
                    }.getOrDefault(emptyList())
                }
                val filename = resolved.filename ?: stream.title
                val grouped = groupAndRankSubtitles(subs, filename)
                val prefNorm = normalizeSubLang(_uiState.value.config.preferredSubtitleLang)
                val autoLang = if (_uiState.value.config.subtitleAutoSync) {
                    grouped.keys.firstOrNull { it == prefNorm } ?: grouped.keys.firstOrNull()
                } else null
                val activeSub = autoLang?.let { grouped[it]?.firstOrNull() }
                val offset = activeSub?.offsetMs ?: 0L

                activeStreamInfoHash = stream.infoHash
                activeStreamFileIdx = stream.fileIdx
                resumingFromSavedUrl = false
                val autoEnabled = _uiState.value.config.subtitleAutoSync

                if (_uiState.value.isCastRemoteMode) {
                    _uiState.update {
                        it.copy(
                            selectedTitle = title ?: it.selectedTitle,
                            selectedEpisode = episode,
                            browsingTitle = title ?: it.browsingTitle,
                            browsingEpisode = episode,
                            streams = rankedStreamsOverride ?: it.streams,
                            subtitles = subs,
                            subtitleGroups = grouped,
                            subtitleGroupIdx = emptyMap(),
                            activeSubNormLang = null,
                            activeStreamFilename = filename,
                            activeSubtitle = null,
                            autoSyncFallbackTries = 0,
                            userSelectedSub = false
                        )
                    }
                    castResolvedToTv(
                        directUrl = directUrl,
                        title = title,
                        episode = episode,
                        startPositionMs = startPositionMs,
                        subtitle = null,
                        offsetMs = 0L,
                        filename = filename
                    )
                    return@onSuccess
                }

                (playerEngine as? com.homecore.taskcart.media.player.MpvPlayerEngine)
                    ?.setSubtitlePreference(prefNorm, autoEnabled)
                // Apply authoritative server subtitle binding when available (embedded-first -> external fallback).
                val binding = resolved.subtitleBinding
                var chosenSub = activeSub
                var localSubPath: String? = null
                var initialOffset = offset
                if (binding != null && binding.source == "embedded") {
                    chosenSub = null
                    localSubPath = null
                    initialOffset = 0L
                } else if (binding != null && binding.source == "external" && binding.url.isNotBlank()) {
                    val ctx = appContext
                    localSubPath = if (ctx != null) api.downloadSubtitleToCache(ctx.cacheDir, binding.url) else binding.url
                    chosenSub = subs.firstOrNull { it.url == binding.url }
                        ?: MediaSubtitle(
                            id = binding.url,
                            lang = binding.lang.ifBlank { prefNorm },
                            label = binding.label.ifBlank { binding.lang },
                            url = binding.url,
                            source = "server",
                            offsetMs = binding.offsetMs
                        )
                    if (binding.syncStatus == "ready") {
                        initialOffset = binding.offsetMs
                    }
                } else if (autoLang != null) {
                    val candidates = grouped[autoLang].orEmpty()
                    val ctx = appContext
                    for (cand in candidates.take(5)) {
                        val dl = if (ctx != null) api.downloadSubtitleToCache(ctx.cacheDir, cand.url) else cand.url
                        if (dl != null) {
                            chosenSub = cand
                            localSubPath = dl
                            break
                        }
                    }
                }
                val audioPriority = buildAudioPriorityList(title?.originalLanguage)
                playbackLoadAtMs = android.os.SystemClock.elapsedRealtime()
                playbackStartedReported = false
                bufferingStartedAtMs = 0L
                lastPlayerStatusReported = null
                playerEngine.setPreferredAudioLangs(audioPriority)
                playerEngine.load(directUrl, headers = resolved.headers, startPositionMs = startPositionMs.coerceAtLeast(0L))
                playerEngine.setSubtitleUrl(localSubPath)
                playerEngine.setSubtitleDelayMs(initialOffset)
                _uiState.update {
                    val nextTitle = title ?: it.selectedTitle
                    it.copy(
                        isLoading = false,
                        selectedTitle = nextTitle,
                        selectedEpisode = episode,
                        browsingTitle = title ?: it.browsingTitle,
                        browsingEpisode = episode,
                        streams = rankedStreamsOverride ?: it.streams,
                        subtitles = subs,
                        subtitleGroups = grouped,
                        subtitleGroupIdx = emptyMap(),
                        activeSubNormLang = chosenSub?.let { c -> normalizeSubLang(c.lang) } ?: autoLang,
                        activeStreamFilename = filename,
                        activeSubtitle = chosenSub,
                        autoSyncFallbackTries = 0,
                        userSelectedSub = false,
                        subtitleOffsetMs = initialOffset,
                        isSyncingSub = false,
                        isCastRemoteMode = false,
                        isMiniPlayer = false,
                        isFullscreenLandscape = false,
                        previousScreen = if (nextTitle?.type.equals("series", ignoreCase = true) == true ||
                            nextTitle?.episodes?.isNotEmpty() == true ||
                            episode != null
                        ) {
                            MediaScreen.DETAIL
                        } else if (it.screen != MediaScreen.PLAYER && it.screen != MediaScreen.STREAMS) {
                            it.screen
                        } else {
                            it.previousScreen
                        },
                        screen = MediaScreen.PLAYER
                    )
                }
                broadcastPlaybackState()
            }.onFailure { err ->
                _uiState.update { it.copy(isLoading = false, errorMessage = err.message) }
            }
        }
    }

    fun togglePlayPause() {
        val current = _uiState.value
        if (current.isCastRemoteMode) {
            val isRemotePlaying = current.remotePlaybackState?.isPlaying == true
            val nextPlaying = !isRemotePlaying
            _uiState.update { cur ->
                val r = cur.remotePlaybackState ?: return@update cur
                cur.copy(remotePlaybackState = r.copy(isPlaying = nextPlaying, paused = !nextPlaying))
            }
            sendTvControlReliable(
                ControlCommandPayload(command = if (isRemotePlaying) "pause" else "play")
            )
        } else {
            if (current.playerState.isPlaying) {
                playerEngine.pause()
            } else {
                playerEngine.play()
            }
            broadcastPlaybackState()
            persistWatchProgress()
        }
    }

    fun seekBy(deltaMs: Long) {
        val current = _uiState.value
        if (current.isCastRemoteMode) {
            val prevRemote = current.remotePlaybackState
            if (prevRemote != null) {
                val max = prevRemote.durationMs.takeIf { it > 0L } ?: Long.MAX_VALUE
                val nextPos = (prevRemote.positionMs + deltaMs).coerceIn(0L, max)
                lastCastSeekAtMs = android.os.SystemClock.elapsedRealtime()
                lastCastSeekTargetMs = nextPos
                lastCastSeekDirection = when {
                    deltaMs < 0L -> -1
                    deltaMs > 0L -> 1
                    else -> 0
                }
                _uiState.update { cur ->
                    val r = cur.remotePlaybackState ?: return@update cur
                    cur.copy(remotePlaybackState = r.copy(positionMs = nextPos))
                }
            }
            sendTvControlReliable(
                ControlCommandPayload(command = "seek_by", deltaMs = deltaMs)
            )
        } else {
            playerEngine.seekBy(deltaMs)
            broadcastPlaybackState()
        }
    }

    fun adjustSubtitleOffset(deltaMs: Long) {
        val next = _uiState.value.subtitleOffsetMs + deltaMs
        _uiState.update { it.copy(subtitleOffsetMs = next) }
        if (_uiState.value.isCastRemoteMode) {
            sendTvControlReliable(
                ControlCommandPayload(command = "subtitle_offset", subtitleOffsetMs = next)
            )
        } else {
            playerEngine.setSubtitleDelayMs(next)
            broadcastPlaybackState()
        }
    }

    fun selectSubtitle(subtitle: MediaSubtitle) {
        _uiState.update {
            it.copy(
                activeSubtitle = subtitle,
                castActiveEmbeddedSubId = null,
                subtitleOffsetMs = subtitle.offsetMs
            )
        }
        if (_uiState.value.isCastRemoteMode) {
            sendTvSubtitleSwitchReliable(
                SubtitleSwitchPayload(
                    target = "tv",
                    subtitleId = subtitle.id,
                    url = subtitle.url,
                    lang = subtitle.lang,
                    offsetMs = subtitle.offsetMs
                )
            )
        } else {
            val ctx = appContext
            if (ctx != null) {
                subtitleJob?.cancel()
                subtitleJob = viewModelScope.launch {
                    val localSubPath = api.downloadSubtitleToCache(ctx.cacheDir, subtitle.url) ?: subtitle.url
                    playerEngine.setSubtitleUrl(localSubPath)
                    playerEngine.setSubtitleDelayMs(subtitle.offsetMs)
                    broadcastPlaybackState()
                }
            } else {
                playerEngine.setSubtitleUrl(subtitle.url)
                playerEngine.setSubtitleDelayMs(subtitle.offsetMs)
                broadcastPlaybackState()
            }
        }
    }

    fun adjustTvVolume(up: Boolean) {
        val now = android.os.SystemClock.elapsedRealtime()
        if (now - lastTvVolumeSentAtMs < 100L) return
        lastTvVolumeSentAtMs = now
        val key = if (up) "KEY_VOLUP" else "KEY_VOLDOWN"
        viewModelScope.launch {
            runCatching { api.sendTvKey(key) }.onFailure { err ->
                telemetry?.record(
                    level = "warn",
                    category = "cast",
                    event = "tv_volume_error",
                    imdbId = _uiState.value.selectedTitle?.id,
                    message = err.message ?: "Failed to send $key",
                    context = mapOf("key" to key)
                )
            }
        }
    }

    fun activateCastMode() {
        tvDisconnectGraceJob?.cancel()
        userExplicitlyDisconnectedCast = false
        wasAutoDisconnectedFromCast = false
        consecutiveReconcileFailures = 0
        consecutiveMissingTvCount = 0
        consecutiveIdleTvCount = 0
        if (!wsClient.connected.value) {
            wsClient.connect()
        }
        val currentBefore = _uiState.value
        val activeLocalUrl = currentBefore.playerState.activeUrl?.takeIf { it.isNotBlank() }
        if (activeLocalUrl != null) {
            handoffLocalPlaybackToTv(currentBefore, activeLocalUrl)
            return
        }
        viewModelScope.launch {
            // Not playing locally: adopt active TV playback if present.
            val devices = runCatching { api.getDevices() }.getOrDefault(emptyList())
            val tv = devices.firstOrNull(::isTvDeviceInfo)
            val tvPlayback = tv?.playback?.takeIf(::hasActiveTvPlayback)
            if (tvPlayback != null) {
                adoptTvPlayback(tvPlayback, openPlayer = true)
                return@launch
            }

            _uiState.update { cur ->
                cur.copy(
                    isCastRemoteMode = true,
                    tvOnline = tv != null,
                    infoMessage = if (tv != null) {
                        "Modo TV ativo — escolha um filme ou série para enviar à TV"
                    } else {
                        "Modo TV ativado — ao escolher um título, o app da TV abrirá automaticamente"
                    }
                )
            }
        }
    }

    private fun handoffLocalPlaybackToTv(current: MediaUiState, activeLocalUrl: String) {
        val tvTarget = current.tvDisplayResolutionTier
        val localTier = parseStreamResolutionTier(null, current.activeStreamFilename.orEmpty(), activeLocalUrl)
        val title = current.selectedTitle
        val episode = current.selectedEpisode
        val startPos = current.playerState.positionMs
        val knownDur = current.playerState.durationMs
        val activeSub = if (current.userSelectedSub && current.playerState.activeEmbeddedSubId == null) {
            current.activeSubtitle
        } else {
            null
        }
        val offsetMs = if (activeSub != null) current.subtitleOffsetMs else 0L
        val localFilename = current.activeStreamFilename
        val localAudioTracks = current.playerState.audioTracks

        val canTryUpgrade = title != null && (localTier in 0 until tvTarget)
        if (!canTryUpgrade) {
            castResolvedToTv(
                directUrl = activeLocalUrl,
                title = title,
                episode = episode,
                startPositionMs = startPos,
                knownDurationMs = knownDur,
                subtitle = activeSub,
                offsetMs = offsetMs,
                filename = localFilename,
                initialAudioTracks = localAudioTracks,
                infoMsg = "Transmitindo na TV Samsung (${tvTarget}p)"
            )
            return
        }

        playerEngine.stop()
        _uiState.update {
            it.copy(
                isLoading = true,
                isCastRemoteMode = true,
                infoMessage = "Buscando versão ${if (tvTarget >= 2160) "4K" else "${tvTarget}p"} para a TV..."
            )
        }
        viewModelScope.launch {
            val upgraded = runCatching {
                val fetched = api.getStreams(
                    titleId = title!!.id,
                    season = episode?.season,
                    episode = episode?.episode,
                    mediaType = title.type
                )
                val ranked = rankStreamsForDevice(fetched, forCast = true)
                _uiState.update { it.copy(streams = ranked) }
                var found: Triple<String, String, Int>? = null
                for (cand in ranked.take(4)) {
                    val bestTier = parseStreamResolutionTier(cand)
                    val bestIsBetter = bestTier > localTier ||
                        (bestTier == localTier && isTvUnfriendlyStreamText(null, localFilename.orEmpty(), activeLocalUrl) && !isTvUnfriendlyStream(cand))
                    if (!bestIsBetter) continue
                    val resolved = runCatching {
                        api.resolveStream(
                            MediaResolveRequest(
                                streamId = cand.id.takeIf { it.isNotBlank() },
                                infoHash = cand.infoHash,
                                fileIdx = cand.fileIdx,
                                url = cand.url,
                                title = title.title,
                                imdbId = title.id,
                                mediaType = title.type,
                                season = episode?.season,
                                episode = episode?.episode,
                                positionSeconds = (startPos / 1000.0).takeIf { it > 0.0 }
                            )
                        )
                    }.getOrNull() ?: continue
                    val direct = api.resolveDirectStreamUrl(resolved.url)
                    if (isTorrentioPlaceholderUrl(direct)) continue
                    found = Triple(direct, resolved.filename ?: cand.title, bestTier)
                    break
                }
                found
            }.getOrNull()

            if (upgraded != null) {
                val (url, fname, tier) = upgraded
                val label = if (tier >= 2160) "4K" else "${tier}p"
                castResolvedToTv(
                    directUrl = url,
                    title = title,
                    episode = episode,
                    startPositionMs = startPos,
                    knownDurationMs = knownDur,
                    subtitle = activeSub,
                    offsetMs = offsetMs,
                    filename = fname,
                    infoMsg = "Transmitindo na TV Samsung ($label)"
                )
            } else if (isTorrentioPlaceholderUrl(activeLocalUrl)) {
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        errorMessage = "Fonte ainda baixando no Real-Debrid — tente outra fonte"
                    )
                }
            } else {
                castResolvedToTv(
                    directUrl = activeLocalUrl,
                    title = title,
                    episode = episode,
                    startPositionMs = startPos,
                    knownDurationMs = knownDur,
                    subtitle = activeSub,
                    offsetMs = offsetMs,
                    filename = localFilename,
                    initialAudioTracks = localAudioTracks,
                    infoMsg = "Transmitindo na TV Samsung"
                )
            }
        }
    }

    fun deactivateCastMode() {
        castProbeJob?.cancel()
        _uiState.update {
            it.copy(
                isCastRemoteMode = false,
                castStreamUrl = null,
                castAudioTracks = emptyList(),
                castEmbeddedSubTracks = emptyList(),
                castSelectedAudioTrackId = null,
                castActiveEmbeddedSubId = null,
                infoMessage = "Modo TV desativado"
            )
        }
    }

    fun resumeCastOnPhone() {
        userExplicitlyDisconnectedCast = true
        wasAutoDisconnectedFromCast = false
        tvDisconnectGraceJob?.cancel()
        val current = _uiState.value
        val url = current.castStreamUrl ?: current.remotePlaybackState?.streamUrl
        val pos = current.remotePlaybackState?.positionMs ?: 0L
        val sub = current.activeSubtitle
        val offset = current.subtitleOffsetMs
        castProbeJob?.cancel()
        clearCastSeekGuard()
        sendTvControlReliable(ControlCommandPayload(command = "stop"))
        _uiState.update {
            it.copy(
                isCastRemoteMode = false,
                castStreamUrl = null,
                remotePlaybackState = null,
                castAudioTracks = emptyList(),
                castEmbeddedSubTracks = emptyList(),
                castSelectedAudioTrackId = null,
                castActiveEmbeddedSubId = null,
                isMiniPlayer = false,
                isFullscreenLandscape = false,
                screen = if (!url.isNullOrBlank()) MediaScreen.PLAYER else it.previousScreen,
                infoMessage = "Reprodução retomada no celular"
            )
        }
        if (!url.isNullOrBlank()) {
            playerEngine.load(url, startPositionMs = pos.coerceAtLeast(0L))
            playerEngine.setSubtitleDelayMs(offset)
            if (sub != null && sub.url.isNotBlank()) {
                val ctx = appContext
                if (ctx != null) {
                    viewModelScope.launch {
                        val localPath = api.downloadSubtitleToCache(ctx.cacheDir, sub.url) ?: sub.url
                        playerEngine.setSubtitleUrl(localPath)
                    }
                } else {
                    playerEngine.setSubtitleUrl(sub.url)
                }
            }
        }
    }

    fun stopTvPlayback() {
        userExplicitlyDisconnectedCast = true
        wasAutoDisconnectedFromCast = false
        tvDisconnectGraceJob?.cancel()
        val current = _uiState.value
        castProbeJob?.cancel()
        clearCastSeekGuard()
        sendTvControlReliable(ControlCommandPayload(command = "stop"))
        val safeScreen = if (current.screen == MediaScreen.PLAYER) {
            when {
                hasEpisodeList(current) -> MediaScreen.DETAIL
                current.previousScreen != MediaScreen.PLAYER && current.previousScreen != MediaScreen.STREAMS -> current.previousScreen
                else -> MediaScreen.HOME
            }
        } else {
            current.screen
        }
        _uiState.update {
            val syncBrowsing = current.screen == MediaScreen.PLAYER && safeScreen == MediaScreen.DETAIL
            val nextBrowsingTitle = if (syncBrowsing) it.selectedTitle else it.browsingTitle
            val nextBrowsingEpisode = if (syncBrowsing) it.selectedEpisode else it.browsingEpisode
            it.copy(
                isCastRemoteMode = false,
                castStreamUrl = null,
                remotePlaybackState = null,
                castAudioTracks = emptyList(),
                castEmbeddedSubTracks = emptyList(),
                castSelectedAudioTrackId = null,
                castActiveEmbeddedSubId = null,
                browsingTitle = nextBrowsingTitle,
                browsingEpisode = nextBrowsingEpisode,
                isMiniPlayer = false,
                isFullscreenLandscape = false,
                screen = if (safeScreen == MediaScreen.DETAIL && nextBrowsingTitle == null) MediaScreen.HOME else safeScreen,
                infoMessage = "Reprodução parada na TV"
            )
        }
    }

    fun disconnectCastKeepTvPlaying() {
        userExplicitlyDisconnectedCast = true
        wasAutoDisconnectedFromCast = false
        tvDisconnectGraceJob?.cancel()
        val current = _uiState.value
        castProbeJob?.cancel()
        clearCastSeekGuard()
        val safeScreen = if (current.screen == MediaScreen.PLAYER) {
            when {
                hasEpisodeList(current) -> MediaScreen.DETAIL
                current.previousScreen != MediaScreen.PLAYER && current.previousScreen != MediaScreen.STREAMS -> current.previousScreen
                else -> MediaScreen.HOME
            }
        } else {
            current.screen
        }
        _uiState.update {
            val syncBrowsing = current.screen == MediaScreen.PLAYER && safeScreen == MediaScreen.DETAIL
            val nextBrowsingTitle = if (syncBrowsing) it.selectedTitle else it.browsingTitle
            val nextBrowsingEpisode = if (syncBrowsing) it.selectedEpisode else it.browsingEpisode
            it.copy(
                isCastRemoteMode = false,
                castStreamUrl = null,
                remotePlaybackState = null,
                castAudioTracks = emptyList(),
                castEmbeddedSubTracks = emptyList(),
                castSelectedAudioTrackId = null,
                castActiveEmbeddedSubId = null,
                browsingTitle = nextBrowsingTitle,
                browsingEpisode = nextBrowsingEpisode,
                isMiniPlayer = false,
                isFullscreenLandscape = false,
                screen = if (safeScreen == MediaScreen.DETAIL && nextBrowsingTitle == null) MediaScreen.HOME else safeScreen,
                infoMessage = "Controle desconectado (vídeo continua na TV)"
            )
        }
    }

    fun toggleCastToTv() {
        val current = _uiState.value
        if (!current.isCastRemoteMode) {
            activateCastMode()
        } else if (current.hasActiveCastPlayback) {
            resumeCastOnPhone()
        } else {
            deactivateCastMode()
        }
    }

    fun playBestStream(
        episode: MediaEpisode? = null,
        startPositionMs: Long = 0L,
        titleOverride: MediaTitleDetail? = null
    ) {
        val title = titleOverride ?: _uiState.value.selectedTitle ?: return
        val isSeries = title.type.equals("series", ignoreCase = true) || title.episodes.isNotEmpty()
        val switchingTitle = _uiState.value.selectedTitle?.id != title.id
        val fallbackEp = if (titleOverride != null) {
            _uiState.value.browsingEpisode?.takeIf { ep ->
                ep.id.startsWith("${title.id}:") || title.episodes.any { it.season == ep.season && it.episode == ep.episode }
            }
        } else {
            _uiState.value.selectedEpisode
        }
        val targetEpisode = episode ?: fallbackEp ?: if (isSeries) {
            title.episodes.minWithOrNull(compareBy({ it.season }, { it.episode }))
                ?: MediaEpisode(id = "${title.id}:1:1", season = 1, episode = 1, title = "Episódio 1")
        } else null
        val pre = preloadedNext
        val targetKey = targetEpisode?.let { "${title.id}:${it.season}:${it.episode}" }
        if (startPositionMs <= 0L &&
            pre != null &&
            targetKey != null &&
            pre.key == targetKey &&
            !isTorrentioPlaceholderUrl(pre.directUrl) &&
            (android.os.SystemClock.elapsedRealtime() - pre.preloadedAtMs) < 20 * 60_000L
        ) {
            preloadedNext = null
            preloadingNextKey = null
            activeStreamInfoHash = pre.bestStream.infoHash
            activeStreamFileIdx = pre.bestStream.fileIdx
            resumingFromSavedUrl = true
            resumeFallbackAttempted = false
            resumeFallbackEpisode = targetEpisode
            resumeFallbackStartMs = 0L
            val prefNorm = normalizeSubLang(_uiState.value.config.preferredSubtitleLang)
            val autoEnabled = _uiState.value.config.subtitleAutoSync
            val offset = pre.chosenSub?.offsetMs ?: 0L
            if (_uiState.value.isCastRemoteMode) {
                _uiState.update {
                    it.copy(
                        isNextEpisodePreloaded = false,
                        selectedTitle = title,
                        selectedEpisode = targetEpisode,
                        browsingTitle = title,
                        browsingEpisode = targetEpisode,
                        streams = pre.streams,
                        subtitles = pre.subtitles,
                        subtitleGroups = pre.subtitleGroups,
                        subtitleGroupIdx = emptyMap(),
                        activeSubNormLang = null,
                        activeStreamFilename = pre.filename,
                        activeSubtitle = null,
                        autoSyncFallbackTries = 0,
                        userSelectedSub = false
                    )
                }
                castResolvedToTv(
                    directUrl = pre.directUrl,
                    title = title,
                    episode = targetEpisode,
                    startPositionMs = 0L,
                    subtitle = null,
                    offsetMs = 0L,
                    filename = pre.filename,
                    infoMsg = "Próximo episódio pré-carregado na TV!"
                )
                return
            }
            (playerEngine as? com.homecore.taskcart.media.player.MpvPlayerEngine)
                ?.setSubtitlePreference(prefNorm, autoEnabled)
            playerEngine.setPreferredAudioLangs(buildAudioPriorityList(title.originalLanguage))
            playerEngine.load(pre.directUrl, headers = pre.resolved.headers, startPositionMs = 0L)
            playerEngine.setSubtitleUrl(pre.localSubPath)
            playerEngine.setSubtitleDelayMs(offset)
            _uiState.update {
                it.copy(
                    isLoading = false,
                    isNextEpisodePreloaded = false,
                    selectedTitle = title,
                    selectedEpisode = targetEpisode,
                    browsingTitle = title,
                    browsingEpisode = targetEpisode,
                    streams = pre.streams,
                    subtitles = pre.subtitles,
                    subtitleGroups = pre.subtitleGroups,
                    subtitleGroupIdx = emptyMap(),
                    activeSubNormLang = pre.autoSubLang,
                    activeStreamFilename = pre.filename,
                    activeSubtitle = pre.chosenSub,
                    autoSyncFallbackTries = 0,
                    userSelectedSub = false,
                    subtitleOffsetMs = offset,
                    isSyncingSub = false,
                    isCastRemoteMode = false,
                    isMiniPlayer = false,
                    isFullscreenLandscape = false,
                    previousScreen = MediaScreen.DETAIL,
                    screen = MediaScreen.PLAYER,
                    infoMessage = "Próximo episódio pré-carregado!"
                )
            }
            broadcastPlaybackState()
            return
        }
        playbackJob?.cancel()
        subtitleJob?.cancel()
        subtitleSyncTimeoutJob?.cancel()
        playbackJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isLoading = true,
                    errorMessage = null,
                    selectedEpisode = if (switchingTitle) it.selectedEpisode else targetEpisode,
                    infoMessage = if (startPositionMs > 5_000L) "Retomando de onde parou..." else "Preparando melhor fonte..."
                )
            }
            val streamsResult = runCatching {
                api.getStreams(
                    titleId = title.id,
                    season = targetEpisode?.season,
                    episode = targetEpisode?.episode,
                    mediaType = title.type
                )
            }
            val subsResult = runCatching {
                api.getSubtitles(
                    titleId = title.id,
                    season = targetEpisode?.season,
                    episode = targetEpisode?.episode,
                    mediaType = title.type
                )
            }
            streamsResult
                .onSuccess { streams ->
                    val subs = subsResult.getOrDefault(emptyList())
                    val grouped = groupAndRankSubtitles(subs, null)
                    val prefNorm = normalizeSubLang(_uiState.value.config.preferredSubtitleLang)
                    val autoLang = if (_uiState.value.config.subtitleAutoSync) {
                        grouped.keys.firstOrNull { it == prefNorm } ?: grouped.keys.firstOrNull()
                    } else null
                    val defaultSub = autoLang?.let { grouped[it]?.firstOrNull() }
                    val ranked = rankStreamsForDevice(streams)
                    if (!switchingTitle) {
                        _uiState.update {
                            it.copy(
                                streams = ranked,
                                subtitles = subs,
                                subtitleGroups = grouped,
                                subtitleGroupIdx = emptyMap(),
                                activeSubNormLang = autoLang,
                                activeSubtitle = defaultSub
                            )
                        }
                    }
                    val best = ranked.firstOrNull()
                    if (best != null) {
                        playStream(
                            stream = best,
                            startPositionMs = startPositionMs,
                            titleOverride = title,
                            episodeOverride = targetEpisode,
                            prefetchedSubs = subs,
                            rankedStreamsOverride = ranked,
                            fallbackCandidates = ranked.drop(1).take(3)
                        )
                    } else {
                        _uiState.update {
                            it.copy(
                                isLoading = false,
                                errorMessage = "Nenhuma fonte disponível para este título."
                            )
                        }
                    }
                }
                .onFailure { err ->
                    _uiState.update { it.copy(isLoading = false, errorMessage = err.message) }
                }
        }
    }

    private fun hasEpisodeList(state: MediaUiState): Boolean {
        val title = state.selectedTitle ?: return false
        return title.type.equals("series", ignoreCase = true) ||
            title.episodes.isNotEmpty() ||
            state.selectedEpisode != null
    }

    fun minimizeToMiniPlayer() {
        persistWatchProgress()
        val current = _uiState.value
        val target = when {
            hasEpisodeList(current) -> MediaScreen.DETAIL
            current.previousScreen == MediaScreen.PLAYER || current.previousScreen == MediaScreen.STREAMS -> MediaScreen.DETAIL
            else -> current.previousScreen
        }
        val safeTarget = if (target == MediaScreen.DETAIL && current.selectedTitle == null) MediaScreen.HOME else target
        _uiState.update {
            it.copy(
                isMiniPlayer = true,
                isFullscreenLandscape = false,
                browsingTitle = if (safeTarget == MediaScreen.DETAIL) current.selectedTitle else it.browsingTitle,
                browsingEpisode = if (safeTarget == MediaScreen.DETAIL) current.selectedEpisode else it.browsingEpisode,
                screen = safeTarget,
                errorMessage = null
            )
        }
    }

    fun expandMiniPlayer() {
        _uiState.update { it.copy(isMiniPlayer = false, isFullscreenLandscape = false, screen = MediaScreen.PLAYER, errorMessage = null) }
    }

    fun onSystemPipDismissed() {
        persistWatchProgress()
        playerEngine.pause()
        broadcastPlaybackState()
    }

    fun closeMiniPlayer() {
        val current = _uiState.value
        if (current.hasActiveCastPlayback) {
            stopTvPlayback()
            return
        }
        persistWatchProgress()
        playerEngine.pause()
        _uiState.update {
            it.copy(
                isMiniPlayer = false,
                isFullscreenLandscape = false,
                isCastRemoteMode = false
            )
        }
    }

    fun openHome() {
        _uiState.update { it.copy(screen = MediaScreen.HOME, errorMessage = null) }
    }

    fun openSearch() {
        _uiState.update { it.copy(screen = MediaScreen.SEARCH, errorMessage = null) }
    }

    fun openDownloads() {
        _uiState.update { it.copy(screen = MediaScreen.DOWNLOADS, errorMessage = null) }
    }

    fun rateTitle(titleId: String, rating: Int) {
        val clean = titleId.trim()
        if (clean.isBlank() || rating !in 1..5) return
        val prevRatings = _uiState.value.userRatings
        val prevWatched = _uiState.value.watchedHistory
        _uiState.update { cur ->
            cur.copy(
                userRatings = cur.userRatings + (clean to rating),
                watchedHistory = cur.watchedHistory.map { e ->
                    if (e.titleId == clean) e.copy(userRating = rating) else e
                },
                infoMessage = "Avaliação salva: $rating★ (${starRatingLabel(rating)})"
            )
        }
        viewModelScope.launch {
            runCatching {
                api.rateTitle(clean, rating)
                api.getRecommendations()
            }.onSuccess { rec ->
                _uiState.update { cur ->
                    cur.copy(
                        recommendations = rec.shelves,
                        tasteProfile = rec.profile
                    )
                }
            }.onFailure { err ->
                _uiState.update { cur ->
                    cur.copy(
                        userRatings = prevRatings,
                        watchedHistory = prevWatched,
                        errorMessage = err.message ?: "Falha ao salvar avaliação"
                    )
                }
            }
        }
    }

    fun clearRating(titleId: String) {
        val clean = titleId.trim()
        if (clean.isBlank()) return
        val prevRatings = _uiState.value.userRatings
        val prevWatched = _uiState.value.watchedHistory
        _uiState.update { cur ->
            cur.copy(
                userRatings = cur.userRatings - clean,
                watchedHistory = cur.watchedHistory.map { e ->
                    if (e.titleId == clean) e.copy(userRating = null) else e
                },
                infoMessage = "Avaliação removida"
            )
        }
        viewModelScope.launch {
            runCatching {
                api.deleteRating(clean)
                api.getRecommendations()
            }.onSuccess { rec ->
                _uiState.update { cur ->
                    cur.copy(
                        recommendations = rec.shelves,
                        tasteProfile = rec.profile
                    )
                }
            }.onFailure { err ->
                _uiState.update { cur ->
                    cur.copy(
                        userRatings = prevRatings,
                        watchedHistory = prevWatched,
                        errorMessage = err.message ?: "Falha ao remover avaliação"
                    )
                }
            }
        }
    }

    fun syncRecommendationMetadata() {
        if (_uiState.value.isSyncingRecommendations) return
        _uiState.update {
            it.copy(
                isSyncingRecommendations = true,
                infoMessage = "Baixando metadados para recomendações..."
            )
        }
        viewModelScope.launch {
            runCatching { api.syncRecommendationsMetadata() }
                .onSuccess { res ->
                    _uiState.update { cur ->
                        cur.copy(
                            isSyncingRecommendations = false,
                            recommendations = res.shelves,
                            tasteProfile = res.profile,
                            infoMessage = "Recomendações atualizadas (${res.catalogCount} títulos no catálogo)"
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update { cur ->
                        cur.copy(
                            isSyncingRecommendations = false,
                            errorMessage = err.message ?: "Falha ao atualizar metadados"
                        )
                    }
                }
        }
    }

    fun enqueueDownload(
        title: MediaTitleDetail,
        episode: MediaEpisode? = null,
        preferredStream: MediaStream? = null
    ) {
        val ctx = appContext
        val mgr = downloadManager ?: ctx?.let { MediaDownloadManager.getInstance(it) }?.also { downloadManager = it }
        if (mgr == null) {
            _uiState.update { it.copy(errorMessage = "Gerenciador de downloads indisponível") }
            return
        }
        _uiState.update { it.copy(infoMessage = "Preparando download de \"${title.title}\"...") }
        viewModelScope.launch {
            runCatching {
                val caps = _uiState.value.downloadCodecCapabilities
                val streams = if (preferredStream != null) {
                    listOf(preferredStream)
                } else {
                    api.getStreams(
                        titleId = title.id,
                        season = episode?.season,
                        episode = episode?.episode,
                        mediaType = title.type
                    )
                }
                if (streams.isEmpty()) error("Nenhuma fonte encontrada para download")

                val ranked = DownloadCodecPolicy.rankStreamsForDownload(streams, caps)
                val best = ranked.firstOrNull() ?: error("Nenhuma fonte compatível")

                val resolved = api.resolveStream(
                    MediaResolveRequest(
                        streamId = best.id.takeIf { it.isNotBlank() },
                        infoHash = best.infoHash,
                        fileIdx = best.fileIdx,
                        url = best.url,
                        title = title.title,
                        imdbId = title.id,
                        mediaType = title.type,
                        season = episode?.season,
                        episode = episode?.episode,
                        positionSeconds = 0.0
                    )
                )
                val directUrl = api.resolveDirectStreamUrl(resolved.url)
                if (directUrl.isBlank() || isTorrentioPlaceholderUrl(directUrl)) {
                    error("Fonte indisponível ou ainda baixando no Real-Debrid")
                }

                val subs = resolved.subtitles.ifEmpty {
                    runCatching {
                        api.getSubtitles(
                            titleId = title.id,
                            season = episode?.season,
                            episode = episode?.episode,
                            mediaType = title.type
                        )
                    }.getOrDefault(emptyList())
                }
                val filename = resolved.filename ?: best.title
                val grouped = groupAndRankSubtitles(subs, filename)
                val prefNorm = normalizeSubLang(_uiState.value.config.preferredSubtitleLang)
                val chosenLang = grouped.keys.firstOrNull { it == prefNorm }
                    ?: grouped.keys.firstOrNull { it.startsWith("pt") }
                    ?: grouped.keys.firstOrNull { it == "en" }
                    ?: grouped.keys.firstOrNull()
                var chosenSub: MediaSubtitle? = null
                var cachedSubPath: String? = null
                if (chosenLang != null) {
                    for (cand in grouped[chosenLang].orEmpty().take(5)) {
                        val dl = if (ctx != null) api.downloadSubtitleToCache(ctx.cacheDir, cand.url) else null
                        if (dl != null) {
                            chosenSub = cand
                            cachedSubPath = dl
                            break
                        }
                    }
                    if (chosenSub == null) chosenSub = grouped[chosenLang]?.firstOrNull()
                }

                val codec = DownloadCodecPolicy.detectStreamCodec(best)
                val resTier = parseStreamResolutionTier(best.quality, best.title, best.name)
                val resLabel = resTier.takeIf { it > 0 }?.let { "${it}p" }
                val sizeGb = DownloadCodecPolicy.parseStreamSizeGb(best.size, best.title, best.name)
                val expectedBytes = sizeGb?.let { (it * 1024.0 * 1024.0 * 1024.0).toLong() } ?: 0L

                mgr.enqueue(
                    titleId = title.id,
                    title = title.title,
                    mediaType = title.type,
                    season = episode?.season,
                    episode = episode?.episode,
                    episodeTitle = episode?.title,
                    posterUrl = title.posterUrl,
                    backdropUrl = title.backdropUrl,
                    streamTitle = filename,
                    streamUrl = directUrl,
                    codec = codec.label,
                    resolution = resLabel,
                    expectedBytes = expectedBytes,
                    subtitleSourceUrl = chosenSub?.url,
                    subtitleLocalCachePath = cachedSubPath,
                    subtitleLang = chosenSub?.lang,
                    subtitleLabel = chosenSub?.label
                )
                val metaSummary = listOfNotNull(codec.label, resLabel, best.size).joinToString(" · ")
                val subMsg = if (chosenSub != null) " + legenda ${chosenSub.lang}" else ""
                _uiState.update {
                    it.copy(infoMessage = "Download na fila: $metaSummary$subMsg")
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(errorMessage = "Erro ao iniciar download: ${err.message ?: "falha"}")
                }
            }
        }
    }

    fun playDownloaded(item: DownloadItem) {
        val videoFile = java.io.File(item.localVideoPath)
        if (!videoFile.exists()) {
            _uiState.update { it.copy(errorMessage = "Arquivo local não encontrado") }
            return
        }
        currentPlaybackCompleted = false
        activeStreamInfoHash = null
        activeStreamFileIdx = null
        val detail = MediaTitleDetail(
            id = item.titleId,
            imdbId = item.titleId,
            type = item.mediaType,
            title = item.title,
            posterUrl = item.posterUrl,
            backdropUrl = item.backdropUrl
        )
        val ep = if (item.season != null && item.episode != null) {
            MediaEpisode(
                id = "${item.titleId}:${item.season}:${item.episode}",
                season = item.season,
                episode = item.episode,
                title = item.episodeTitle ?: "Episódio ${item.episode}"
            )
        } else null
        val prev = _uiState.value.screen.takeIf { it != MediaScreen.PLAYER } ?: MediaScreen.DOWNLOADS
        playerEngine.load(videoFile.absolutePath, startPositionMs = 0L)
        val subPath = item.localSubtitlePath?.takeIf { java.io.File(it).exists() }
        if (subPath != null) {
            playerEngine.setSubtitleUrl(subPath)
            playerEngine.setSubtitleDelayMs(0L)
        }
        val activeSub = subPath?.let {
            MediaSubtitle(
                id = "offline:${item.id}",
                lang = item.subtitleLang ?: "pt-BR",
                label = item.subtitleLabel ?: "Legenda offline",
                url = it,
                source = "offline"
            )
        }
        _uiState.update {
            it.copy(
                selectedTitle = detail,
                selectedEpisode = ep,
                activeStreamFilename = videoFile.name,
                activeSubtitle = activeSub,
                activeSubNormLang = activeSub?.lang?.let(::normalizeSubLang),
                subtitleOffsetMs = 0L,
                isCastRemoteMode = false,
                isMiniPlayer = false,
                isFullscreenLandscape = false,
                previousScreen = prev,
                screen = MediaScreen.PLAYER,
                infoMessage = "Reproduzindo offline"
            )
        }
    }

    fun cancelDownload(id: String) {
        downloadManager?.cancelDownload(id)
    }

    fun retryDownload(id: String) {
        downloadManager?.retryDownload(id)
    }

    fun deleteDownload(id: String) {
        downloadManager?.deleteDownload(id)
        _uiState.update { it.copy(infoMessage = "Download removido") }
    }

    fun seekTo(positionMs: Long) {
        val current = _uiState.value
        if (current.isCastRemoteMode) {
            val prevRemote = current.remotePlaybackState
            if (prevRemote != null) {
                val max = prevRemote.durationMs.takeIf { it > 0L } ?: Long.MAX_VALUE
                val prevPos = prevRemote.positionMs
                val nextPos = positionMs.coerceIn(0L, max)
                lastCastSeekAtMs = android.os.SystemClock.elapsedRealtime()
                lastCastSeekTargetMs = nextPos
                lastCastSeekDirection = when {
                    nextPos < prevPos - 500L -> -1
                    nextPos > prevPos + 500L -> 1
                    else -> 0
                }
                _uiState.update { cur ->
                    val r = cur.remotePlaybackState ?: return@update cur
                    cur.copy(remotePlaybackState = r.copy(positionMs = nextPos))
                }
            }
            sendTvControlReliable(
                ControlCommandPayload(command = "seek", positionMs = positionMs)
            )
        } else {
            playerEngine.seekTo(positionMs)
            broadcastPlaybackState()
        }
    }

    fun setPlaybackSpeed(speed: Float) {
        playerEngine.setSpeed(speed)
    }

    fun selectAudioTrack(trackId: Int) {
        val current = _uiState.value
        if (current.isCastRemoteMode) {
            val chosen = current.castAudioTracks.firstOrNull { it.id == trackId }
            val updated = current.castAudioTracks.map { it.copy(selected = it.id == trackId) }
            _uiState.update {
                it.copy(
                    castAudioTracks = updated,
                    castSelectedAudioTrackId = trackId,
                    infoMessage = "Áudio alterado na TV"
                )
            }
            sendTvControlReliable(
                ControlCommandPayload(
                    command = "set_audio",
                    track = trackId,
                    index = trackId,
                    value = trackId,
                    lang = chosen?.lang
                )
            )
        } else {
            playerEngine.setAudioTrack(trackId)
        }
    }

    fun refreshAudioTracks() {
        val current = _uiState.value
        if (current.isCastRemoteMode) {
            val url = current.castStreamUrl ?: current.remotePlaybackState?.streamUrl
            if (current.castAudioTracks.isEmpty() && !url.isNullOrBlank()) {
                probeCastStream(url)
            }
        } else {
            playerEngine.refreshAudioTracks()
        }
    }

    fun openSettings() {
        _uiState.update { it.copy(screen = MediaScreen.SETTINGS) }
        viewModelScope.launch {
            runCatching { api.getConfig() }
                .onSuccess { cfg ->
                    val merged = localPrefs?.mergeInto(cfg) ?: cfg
                    _uiState.update { it.copy(config = merged) }
                }
        }
    }

    fun saveConfig(patch: MediaConfigPatch) {
        val prefs = localPrefs
        prefs?.savePatch(patch)
        val mergedLocal = _uiState.value.config.copy(
            preferredQuality = patch.preferredQuality ?: _uiState.value.config.preferredQuality,
            preferredAudioLang = patch.preferredAudioLang ?: _uiState.value.config.preferredAudioLang,
            preferredSubtitleLang = patch.preferredSubtitleLang ?: _uiState.value.config.preferredSubtitleLang,
            autoPlayNext = patch.autoPlayNext ?: _uiState.value.config.autoPlayNext,
            subtitleAutoSync = patch.subtitleAutoSync ?: _uiState.value.config.subtitleAutoSync,
            tvDeviceId = patch.tvDeviceId
        )
        _uiState.update { it.copy(config = mergedLocal, isLoading = true, errorMessage = null) }
        viewModelScope.launch {
            runCatching { api.patchConfig(patch) }
                .onSuccess { updated ->
                    val finalConfig = prefs?.mergeInto(updated) ?: mergedLocal.copy(
                        preferredSubtitleLang = updated.preferredSubtitleLang,
                        subtitleAutoSync = updated.subtitleAutoSync,
                        debridConfigured = updated.debridConfigured
                    )
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            config = finalConfig,
                            infoMessage = "Configurações salvas"
                        )
                    }
                }
                .onFailure { err ->
                    if (err is MediaApiException && err.statusCode == 403) {
                        _uiState.update {
                            it.copy(
                                isLoading = false,
                                config = mergedLocal,
                                infoMessage = "Preferências locais salvas (ajuste do servidor requer admin — HTTP 403)"
                            )
                        }
                    } else {
                        _uiState.update {
                            it.copy(
                                isLoading = false,
                                config = mergedLocal,
                                errorMessage = "Salvo localmente; falha no servidor: ${err.message}"
                            )
                        }
                    }
                }
        }
    }

    fun navigateBack() {
        val current = _uiState.value
        if (current.screen == MediaScreen.PLAYER) {
            if (current.isFullscreenLandscape) {
                _uiState.update { it.copy(isFullscreenLandscape = false) }
                return
            }
            if (current.playerState.activeUrl != null || current.hasActiveCastPlayback) {
                minimizeToMiniPlayer()
                return
            }
        }
        val next = when (current.screen) {
            MediaScreen.HOME -> MediaScreen.HOME
            MediaScreen.SEARCH -> MediaScreen.HOME
            MediaScreen.DOWNLOADS -> MediaScreen.HOME
            MediaScreen.DETAIL -> current.detailReturnScreen
            MediaScreen.STREAMS -> MediaScreen.DETAIL
            MediaScreen.PLAYER -> MediaScreen.DETAIL
            MediaScreen.SETTINGS -> MediaScreen.HOME
        }
        _uiState.update { it.copy(screen = next, errorMessage = null) }
    }

    fun clearMessages() {
        _uiState.update { it.copy(errorMessage = null, infoMessage = null) }
    }

    private fun broadcastPlaybackState() {
        val current = _uiState.value
        if (current.isCastRemoteMode) return
        val title = current.selectedTitle
        val episode = current.selectedEpisode
        val titleId = title?.id.orEmpty()
        val mediaType = title?.type ?: "movie"
        val isPlaying = current.playerState.isPlaying
        wsClient.sendPlaybackState(
            PlaybackStatePayload(
                titleId = titleId,
                imdbId = titleId,
                title = title?.title.orEmpty(),
                type = mediaType,
                mediaType = mediaType,
                season = episode?.season,
                episode = episode?.episode,
                streamUrl = current.playerState.activeUrl,
                positionMs = current.playerState.positionMs,
                durationMs = current.playerState.durationMs,
                isPlaying = isPlaying,
                paused = !isPlaying,
                subtitleId = current.activeSubtitle?.id,
                subtitleOffsetMs = current.subtitleOffsetMs
            ),
            targetDeviceId = current.config.tvDeviceId
        )
    }

    private fun persistWatchProgress(forceCompleted: Boolean = false) {
        val current = _uiState.value
        if (current.isCastRemoteMode) return
        val title = current.selectedTitle ?: return
        val episode = current.selectedEpisode
        val rawPosMs = current.playerState.positionMs
        val durMs = current.playerState.durationMs
        if (rawPosMs <= 0L && durMs <= 0L && !forceCompleted) return
        val isCompleted = forceCompleted ||
            currentPlaybackCompleted ||
            current.playerState.eofReached ||
            (durMs > 0L && rawPosMs >= (durMs * 92L) / 100L)
        val effectivePosMs = if (isCompleted && durMs > 0L) maxOf(rawPosMs, durMs) else rawPosMs
        if (isCompleted) {
            currentPlaybackCompleted = true
            val entry = WatchHistoryEntry(
                id = "${title.id}:${episode?.season ?: 0}:${episode?.episode ?: 0}",
                titleId = title.id,
                title = title.title,
                type = title.type,
                posterUrl = title.posterUrl,
                backdropUrl = title.backdropUrl,
                season = episode?.season,
                episode = episode?.episode,
                episodeTitle = episode?.title,
                positionMs = effectivePosMs,
                durationMs = durMs,
                completed = true
            )
            _uiState.update { cur ->
                cur.copy(
                    continueWatching = cur.continueWatching.filterNot {
                        it.titleId == title.id && it.season == episode?.season && it.episode == episode?.episode
                    },
                    watchedHistory = listOf(entry) + cur.watchedHistory.filterNot { it.titleId == title.id }
                )
            }
        }
        val activeUrl = current.playerState.activeUrl?.takeIf { it.startsWith("http://") || it.startsWith("https://") }
        val savedStream = activeUrl?.let { url ->
            com.homecore.taskcart.media.data.SavedStreamInfo(
                url = url,
                filename = current.activeStreamFilename,
                infoHash = activeStreamInfoHash,
                fileIdx = activeStreamFileIdx,
                subUrl = current.activeSubtitle?.url,
                subLang = current.activeSubtitle?.lang,
                offsetMs = current.subtitleOffsetMs
            )
        }
        val apiClient = api
        val updatePayload = WatchProgressUpdate(
            titleId = title.id,
            title = title.title,
            type = title.type,
            season = episode?.season,
            episode = episode?.episode,
            positionMs = effectivePosMs,
            durationMs = durMs,
            completed = if (isCompleted) true else null,
            subtitleOffsetMs = current.subtitleOffsetMs,
            subtitleId = current.activeSubtitle?.id,
            lastStreamInfo = savedStream
        )
        detachedPersistScope.launch {
            runCatching {
                apiClient.updateWatchHistory(updatePayload)
            }
        }
    }

    fun selectEmbeddedSubTrack(trackId: Int) {
        subtitleJob?.cancel()
        subtitleSyncTimeoutJob?.cancel()
        val current = _uiState.value
        if (current.isCastRemoteMode) {
            _uiState.update {
                it.copy(
                    castActiveEmbeddedSubId = trackId,
                    activeSubtitle = null,
                    activeSubNormLang = null,
                    userSelectedSub = true,
                    subtitleOffsetMs = 0L,
                    infoMessage = "Legenda embutida ativada na TV"
                )
            }
            sendTvControlReliable(
                ControlCommandPayload(
                    command = "set_subtitle",
                    track = trackId,
                    index = trackId,
                    value = trackId
                )
            )
            return
        }
        playerEngine.setEmbeddedSubTrack(trackId)
        _uiState.update {
            it.copy(
                activeSubtitle = null,
                activeSubNormLang = null,
                userSelectedSub = true,
                subtitleOffsetMs = 0L,
                infoMessage = "Legenda embutida ativada (sincronia nativa)"
            )
        }
    }

    fun selectSubtitleLanguage(normLang: String, nextVariant: Boolean = false, isManual: Boolean = true) {
        val current = _uiState.value
        val list = current.subtitleGroups[normLang] ?: return
        if (list.isEmpty()) return
        val curIdx = current.subtitleGroupIdx[normLang] ?: 0
        val nextIdx = if (nextVariant && list.size > 1) (curIdx + 1) % list.size else curIdx
        val sub = list[nextIdx]
        val nextMap = current.subtitleGroupIdx.toMutableMap().apply { put(normLang, nextIdx) }
        _uiState.update {
            it.copy(
                activeSubNormLang = normLang,
                subtitleGroupIdx = nextMap,
                activeSubtitle = sub,
                userSelectedSub = isManual,
                subtitleOffsetMs = sub.offsetMs
            )
        }
        selectSubtitle(sub)
    }

    fun disableSubtitles() {
        subtitleJob?.cancel()
        subtitleSyncTimeoutJob?.cancel()
        val current = _uiState.value
        _uiState.update {
            it.copy(
                castActiveEmbeddedSubId = null,
                activeSubNormLang = null,
                activeSubtitle = null,
                userSelectedSub = true
            )
        }
        if (current.isCastRemoteMode) {
            sendTvControlReliable(
                ControlCommandPayload(
                    command = "set_subtitle",
                    track = -1,
                    index = -1,
                    value = -1
                )
            )
        } else {
            playerEngine.setSubtitleUrl(null)
        }
    }

    internal fun applyServerSubtitleBinding(binding: ResolvedSubtitleBinding?) {
        val current = _uiState.value
        if (binding == null || current.userSelectedSub || current.isCastRemoteMode) return
        if (binding.source == "embedded") {
            val embeddedTracks = playerEngine.state.value.embeddedSubTracks
            val matched = binding.streamIndex?.let { sIdx ->
                embeddedTracks.firstOrNull { it.streamIndex == sIdx }
            } ?: binding.lang.takeIf { it.isNotBlank() }?.let { lang ->
                val norm = normalizeSubLang(lang)
                embeddedTracks.firstOrNull { normalizeSubLang(it.lang.orEmpty()) == norm }
            }
            if (matched != null) {
                playerEngine.setEmbeddedSubTrack(matched.id)
                playerEngine.setSubtitleDelayMs(0L)
            }
            _uiState.update { it.copy(activeSubtitle = null, subtitleOffsetMs = 0L) }
            return
        }
        if (binding.source == "external" && binding.url.isNotBlank()) {
            subtitleJob?.cancel()
            subtitleJob = viewModelScope.launch {
                val ctx = appContext
                val localPath = if (ctx != null) api.downloadSubtitleToCache(ctx.cacheDir, binding.url) else binding.url
                val stNow = _uiState.value
                if (stNow.userSelectedSub || stNow.isCastRemoteMode) return@launch
                if (localPath != null) {
                    playerEngine.setSubtitleUrl(localPath)
                }
                val appliedOffset = if (binding.syncStatus == "ready") binding.offsetMs else 0L
                playerEngine.setSubtitleDelayMs(appliedOffset)
                val matchedSub = stNow.subtitles.firstOrNull { it.url == binding.url }
                    ?: MediaSubtitle(
                        id = binding.url,
                        lang = binding.lang.ifBlank { "pt-BR" },
                        label = binding.label.ifBlank { binding.lang },
                        url = binding.url,
                        source = "server",
                        offsetMs = appliedOffset
                    )
                _uiState.update {
                    it.copy(
                        activeSubtitle = matchedSub,
                        activeSubNormLang = normalizeSubLang(matchedSub.lang),
                        subtitleOffsetMs = appliedOffset
                    )
                }
            }
        }
    }

    fun startClipExport(selection: ClipSelection, burnSubtitles: Boolean) {
        val ctx = appContext ?: run {
            _uiState.update {
                it.copy(
                    clipExportState = ClipExportState(
                        stage = ClipExportStage.FAILED,
                        statusText = "Contexto do app indisponível",
                        errorMessage = "Contexto do app indisponível"
                    )
                )
            }
            return
        }
        val st = _uiState.value
        val sourceUrl = if (st.isCastRemoteMode) {
            st.castStreamUrl ?: st.remotePlaybackState?.streamUrl
        } else {
            st.playerState.activeUrl
        }
        if (sourceUrl.isNullOrBlank()) {
            _uiState.update {
                it.copy(
                    clipExportState = ClipExportState(
                        stage = ClipExportStage.FAILED,
                        statusText = "Nenhum vídeo ativo",
                        errorMessage = "Nenhum vídeo ativo para recortar"
                    )
                )
            }
            return
        }

        val audioIndex = if (st.isCastRemoteMode) {
            st.castSelectedAudioTrackId ?: 0
        } else {
            val selId = st.playerState.selectedAudioTrackId
            st.playerState.audioTracks.indexOfFirst { it.selected || (selId != null && it.id == selId) }
                .takeIf { it >= 0 } ?: 0
        }

        var embeddedSubIndex: Int? = null
        var subtitleUrl: String? = null
        var subtitleOffsetMs: Long? = null
        var subtitleLabel: String? = null
        if (burnSubtitles) {
            val embeddedList = if (st.isCastRemoteMode) st.castEmbeddedSubTracks else st.playerState.embeddedSubTracks
            val activeEmbId = if (st.isCastRemoteMode) st.castActiveEmbeddedSubId else st.playerState.activeEmbeddedSubId
            if (activeEmbId != null) {
                val idx = embeddedList.indexOfFirst { it.id == activeEmbId }
                if (idx >= 0) {
                    embeddedSubIndex = idx
                    subtitleLabel = embeddedList[idx].lang?.uppercase()
                }
            } else {
                val extUrl = st.activeSubtitle?.url?.takeIf {
                    it.startsWith("http://") || it.startsWith("https://")
                }
                if (extUrl != null) {
                    subtitleUrl = extUrl
                    subtitleOffsetMs = st.subtitleOffsetMs
                    subtitleLabel = st.activeSubtitle.lang.uppercase()
                }
            }
        }

        val fileName = buildClipFilename(
            title = st.selectedTitle?.title,
            season = st.selectedEpisode?.season,
            episode = st.selectedEpisode?.episode,
            startMs = selection.startMs
        )
        val isHttp = sourceUrl.startsWith("http://") || sourceUrl.startsWith("https://")
        val mgr = clipManager ?: MediaClipManager.getInstance(ctx).also { clipManager = it }
        mgr.startExport(
            api = api,
            params = ClipExportRequestParams(
                sourceUrl = sourceUrl,
                isHttp = isHttp,
                selection = selection,
                audioIndex = audioIndex,
                title = st.selectedTitle?.title,
                season = st.selectedEpisode?.season,
                episode = st.selectedEpisode?.episode,
                burnSubtitles = burnSubtitles && isHttp,
                embeddedSubIndex = embeddedSubIndex,
                subtitleUrl = subtitleUrl,
                subtitleOffsetMs = subtitleOffsetMs,
                subtitleLabel = subtitleLabel,
                fallbackFileName = fileName
            )
        )
    }

    fun cancelClipExport() {
        clipManager?.cancelExport()
    }

    fun resetClipExportState() {
        clipManager?.resetState()
    }

    fun triggerAutoSync() {
        val current = _uiState.value
        val title = current.selectedTitle ?: return
        val audioUrl = if (current.isCastRemoteMode) {
            current.castStreamUrl ?: current.remotePlaybackState?.streamUrl
        } else {
            current.playerState.activeUrl
        } ?: return
        val sub = current.activeSubtitle
        if (sub == null || sub.url.isBlank()) {
            _uiState.update { it.copy(errorMessage = "Selecione uma legenda antes de sincronizar.") }
            return
        }
        val durMs = if (current.isCastRemoteMode) current.remotePlaybackState?.durationMs ?: 0L else current.playerState.durationMs
        val posMs = if (current.isCastRemoteMode) current.remotePlaybackState?.positionMs ?: 0L else current.playerState.positionMs
        subtitleSyncTimeoutJob?.cancel()
        subtitleSyncTimeoutJob = viewModelScope.launch {
            delay(45_000L)
            if (_uiState.value.isSyncingSub) {
                _uiState.update {
                    it.copy(
                        isSyncingSub = false,
                        infoMessage = "Auto-Sync expirou — tente novamente"
                    )
                }
            }
        }
        _uiState.update { it.copy(isSyncingSub = true, infoMessage = "Analisando fala vs legenda (Rust VAD)...") }
        viewModelScope.launch {
            runCatching {
                api.triggerSubtitleSync(
                    MediaSubtitleSyncRequest(
                        imdbId = title.id,
                        season = current.selectedEpisode?.season,
                        episode = current.selectedEpisode?.episode,
                        lang = sub.lang,
                        audioUrl = audioUrl,
                        subtitleUrl = sub.url,
                        durationSeconds = (durMs / 1000.0).takeIf { it > 0.0 },
                        positionSeconds = (posMs / 1000.0).coerceAtLeast(0.0)
                    )
                )
            }.onFailure { err ->
                subtitleSyncTimeoutJob?.cancel()
                subtitleSyncTimeoutJob = null
                telemetry?.record(
                    level = "warn",
                    category = "subtitle",
                    event = "subtitle_sync_error",
                    imdbId = _uiState.value.selectedTitle?.id,
                    message = err.message ?: "Auto-Sync erro"
                )
                _uiState.update { it.copy(isSyncingSub = false, errorMessage = "Auto-Sync erro: ${err.message}") }
            }
        }
    }

    private fun buildAudioPriorityList(originalLang: String?): List<String> {
        val map = mapOf(
            "jpn" to listOf("jpn", "ja"),
            "eng" to listOf("eng", "en"),
            "por" to listOf("por", "pob", "pt"),
            "kor" to listOf("kor", "ko"),
            "zho" to listOf("zho", "chi", "zh"),
            "fra" to listOf("fra", "fre", "fr"),
            "spa" to listOf("spa", "es"),
            "deu" to listOf("deu", "ger", "de"),
            "ita" to listOf("ita", "it"),
            "rus" to listOf("rus", "ru")
        )
        val out = mutableListOf<String>()
        val orig = originalLang?.trim()?.lowercase()?.takeIf { it.isNotBlank() }
        if (orig != null) {
            out.addAll(map[orig] ?: listOf(orig))
        }
        for (fb in listOf("eng", "en", "por", "pob", "pt")) {
            if (fb !in out) out.add(fb)
        }
        return out
    }

    private fun normalizeSubLang(raw: String): String {
        val l = raw.trim().lowercase()
        return when {
            l == "por" || l == "pob" || l == "pb" || l.startsWith("pt") || l.contains("portug") -> "pt"
            l == "eng" || l.startsWith("en") || l.contains("english") || l.contains("ingl") -> "en"
            else -> l
        }
    }



    private fun subtitleTier(sub: MediaSubtitle): Int {
        val txt = "${sub.label.orEmpty()} ${sub.id}".lowercase()
        return when {
            txt.contains("forced") -> 2
            sub.isHearingImpaired || Regex("\\b(sdh|hi|cc)\\b").containsMatchIn(txt) -> 1
            else -> 0
        }
    }

    private fun groupAndRankSubtitles(subs: List<MediaSubtitle>, _videoFilename: String?): Map<String, List<MediaSubtitle>> {
        val allowed = setOf("en", "pt")
        val grouped = mutableMapOf<String, MutableList<MediaSubtitle>>()
        for (s in subs) {
            val norm = normalizeSubLang(s.lang)
            if (norm !in allowed || s.url.isBlank()) continue
            grouped.getOrPut(norm) { mutableListOf() }.add(s)
        }
        val pref = normalizeSubLang(_uiState.value.config.preferredSubtitleLang)
        val sortedKeys = grouped.keys.sortedWith(compareBy { if (it == pref) 0 else 1 })
        return buildMap {
            for (k in sortedKeys) {
                put(
                    k,
                    grouped[k]!!.sortedWith(
                        compareBy<MediaSubtitle> { subtitleTier(it) }
                            .thenByDescending { it.recencyRank ?: 0L }
                    )
                )
            }
        }
    }

    override fun onCleared() {
        persistWatchProgress()
        subtitleSyncTimeoutJob?.cancel()
        telemetry?.close()
        wsClient.disconnect()
        playerEngine.release()
        super.onCleared()
    }

    companion object {
        private val detachedPersistScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    }

    class Factory(
        private val api: MediaApiClient,
        private val wsClient: MediaWsClient,
        private val playerEngine: MediaPlayerEngine,
        private val telemetry: MediaTelemetryClient? = null
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return MediaViewModel(api, wsClient, playerEngine, telemetry) as T
        }
    }
}
