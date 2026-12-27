package com.homecore.tv

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.SystemClock
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.homecore.taskcart.media.data.ControlCommandPayload
import com.homecore.taskcart.media.data.HandoffRequestPayload
import com.homecore.taskcart.media.data.MediaApiClient
import com.homecore.taskcart.media.data.MediaEpisode
import com.homecore.taskcart.media.data.MediaResolveRequest
import com.homecore.taskcart.media.data.MediaStream
import com.homecore.taskcart.media.data.MediaSubtitle
import com.homecore.taskcart.media.data.MediaSubtitleSyncRequest
import com.homecore.taskcart.media.data.MediaTelemetryClient
import com.homecore.taskcart.media.data.MediaTitleSummary
import com.homecore.taskcart.media.data.MediaWsClient
import com.homecore.taskcart.media.data.MediaWsEvent
import com.homecore.taskcart.media.data.PlaybackStatePayload
import com.homecore.taskcart.media.data.ResolvedSubtitleBinding
import com.homecore.taskcart.media.data.SavedStreamInfo
import com.homecore.taskcart.media.data.WatchHistoryEntry
import com.homecore.taskcart.media.data.WatchProgressUpdate
import com.homecore.taskcart.media.player.MediaPlayerEngine
import com.homecore.taskcart.media.player.MpvPlayerEngine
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
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class TvViewModel(
    private val appContext: Context,
    private val prefs: TvPreferences,
    private val api: MediaApiClient = MediaApiClient(prefs.asAuthProvider()),
    val playerEngine: MediaPlayerEngine = MpvPlayerEngine(buildChromecastMpvOptions())
) : ViewModel() {

    // Detached IO scope so history persistence on exit/onCleared is never cancelled.
    private val persistScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _uiState = MutableStateFlow(TvUiState(config = prefs.currentConfig))
    val uiState: StateFlow<TvUiState> = _uiState.asStateFlow()

    private val connectivityManager: ConnectivityManager? =
        appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager

    private var wsClient: MediaWsClient = createWsClient(prefs.currentConfig.deviceId)
    private var telemetry: MediaTelemetryClient = MediaTelemetryClient.create(
        api = api,
        deviceId = wsClient.deviceId,
        appVersion = "chromecast-1.0.0",
        source = "tv"
    )

    private var wsConnectedJob: Job? = null
    private var wsEventsJob: Job? = null
    private var wsWatchdogJob: Job? = null
    private var wsConnectingJob: Job? = null
    private var playbackHeartbeatJob: Job? = null
    private var searchJob: Job? = null
    private var subtitleJob: Job? = null
    private var seekFlashJob: Job? = null

    private var wsHasConnectedOnce: Boolean = false
    private var lastHistorySavedAtMs: Long = 0L
    private var lastAutoNextKey: String? = null
    private var pendingPreferredAudioLang: String? = null
    private var pendingAudioAppliedForUrl: String? = null

    init {
        playerEngine.initialize(appContext)
        applyPlayerLanguagePrefs(prefs.currentConfig)
        observePlayer()
        observeWsClient()
        startWsWatchdog()
        startPlaybackHeartbeat()
        beginWsConnectingWindow()
        wsClient.connect()
        loadHome()
    }

    private fun isNetworkAvailable(): Boolean {
        val cm = connectivityManager ?: return true
        val active = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(active) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    private fun createWsClient(deviceId: String): MediaWsClient {
        return MediaWsClient(
            authProvider = prefs.asAuthProvider(),
            deviceId = deviceId.ifBlank { TvConfig.DEFAULT_TV_DEVICE_ID },
            isNetworkAvailable = ::isNetworkAvailable,
            role = "tv"
        ).also { client ->
            client.onTelemetry = { level, category, event, message, context ->
                telemetry.record(
                    level = level,
                    category = category,
                    event = event,
                    message = message,
                    context = context
                )
            }
        }
    }

    private fun applyPlayerLanguagePrefs(cfg: TvConfig) {
        val audioPref = normalizeTvLang(cfg.preferredAudioLang)
        if (audioPref.isNotBlank() && audioPref != "or") {
            val langs = if (audioPref == "pt") listOf("por", "pob", "pt-BR", "pt") else listOf("eng", "en")
            playerEngine.setPreferredAudioLangs(langs)
        }
        playerEngine.setSubtitleScale(cfg.subtitleScale)
        val engine = playerEngine as? MpvPlayerEngine
        if (engine != null) {
            val subNorm = normalizeTvLang(cfg.preferredSubtitleLang)
            if (subNorm == "off" || subNorm.isBlank()) {
                engine.setSubtitlePreference("en", autoEnabled = false)
            } else {
                engine.setSubtitlePreference(subNorm, autoEnabled = true)
            }
        }
    }

    private fun beginWsConnectingWindow() {
        wsConnectingJob?.cancel()
        _uiState.update { it.copy(wsConnecting = true) }
        wsConnectingJob = viewModelScope.launch {
            delay(6_000L)
            _uiState.update { if (!it.wsConnected) it.copy(wsConnecting = false) else it }
        }
    }

    private fun observeWsClient() {
        wsConnectedJob?.cancel()
        wsEventsJob?.cancel()
        val client = wsClient
        wsConnectedJob = viewModelScope.launch {
            client.connected.collect { connected ->
                if (connected) {
                    wsConnectingJob?.cancel()
                    wsHasConnectedOnce = true
                    _uiState.update { it.copy(wsConnected = true, wsConnecting = false) }
                    if (_uiState.value.screen == TvScreen.PLAYER && _uiState.value.activeMedia != null) {
                        broadcastPlaybackState()
                    } else {
                        wsClient.sendPlaybackState(buildIdlePlaybackState())
                    }
                } else {
                    val stillConnecting = !wsHasConnectedOnce && wsConnectingJob?.isActive == true
                    _uiState.update { it.copy(wsConnected = false, wsConnecting = stillConnecting) }
                }
            }
        }
        wsEventsJob = viewModelScope.launch {
            client.events.collect { event ->
                handleWsEvent(event)
            }
        }
    }

    private fun startWsWatchdog() {
        wsWatchdogJob?.cancel()
        wsWatchdogJob = viewModelScope.launch {
            while (isActive) {
                delay(15_000L)
                wsClient.ensureAlive(maxIdleMs = 30_000L)
            }
        }
    }

    private fun startPlaybackHeartbeat() {
        playbackHeartbeatJob?.cancel()
        playbackHeartbeatJob = viewModelScope.launch {
            while (isActive) {
                delay(1_500L)
                val st = _uiState.value
                val media = st.activeMedia
                if (st.screen == TvScreen.PLAYER && media != null && media.streamUrl.isNotBlank()) {
                    broadcastPlaybackState()
                    val now = SystemClock.elapsedRealtime()
                    if (st.playerState.isPlaying && (now - lastHistorySavedAtMs) >= 15_000L) {
                        persistWatchHistory(completedOverride = null)
                    }
                }
            }
        }
    }

    private fun observePlayer() {
        viewModelScope.launch {
            playerEngine.state.collect { snapshot ->
                val prev = _uiState.value.playerState
                _uiState.update { it.copy(playerState = snapshot) }

                val activeMedia = _uiState.value.activeMedia
                if (activeMedia != null && snapshot.activeUrl != null) {
                    // Apply requested audio language from handoff once tracks are discovered.
                    val desiredAudio = pendingPreferredAudioLang
                    if (!desiredAudio.isNullOrBlank() &&
                        pendingAudioAppliedForUrl != snapshot.activeUrl &&
                        snapshot.audioTracks.isNotEmpty()
                    ) {
                        val normDesired = normalizeTvLang(desiredAudio)
                        val match = snapshot.audioTracks.firstOrNull {
                            normalizeTvLang(it.lang) == normDesired || normalizeTvLang(it.title) == normDesired
                        }
                        if (match != null) {
                            playerEngine.setAudioTrack(match.id)
                        }
                        pendingAudioAppliedForUrl = snapshot.activeUrl
                    }

                    // Persist history when transitioning from playing -> paused.
                    if (prev.isPlaying && !snapshot.isPlaying && snapshot.positionMs > 0L && !snapshot.eofReached) {
                        persistWatchHistory(completedOverride = null)
                    }

                    // Auto-play next episode when reaching EOF.
                    if (snapshot.eofReached && !prev.eofReached) {
                        persistWatchHistory(completedOverride = true)
                        val key = "${activeMedia.imdbId}:${activeMedia.season ?: 0}:${activeMedia.episode ?: 0}"
                        if (_uiState.value.config.autoPlayNext &&
                            activeMedia.mediaType.equals("series", ignoreCase = true) &&
                            lastAutoNextKey != key
                        ) {
                            lastAutoNextKey = key
                            playNextEpisode()
                        }
                    }
                }
            }
        }
    }

    private fun handleWsEvent(event: MediaWsEvent) {
        when (event) {
            is MediaWsEvent.HandoffRequest -> {
                if (event.fromDeviceId == wsClient.deviceId) return
                val req = event.request
                if (!shouldAcceptHandoffForTv(req, wsClient.deviceId)) return
                handleIncomingHandoff(req)
            }
            is MediaWsEvent.ControlCommand -> {
                if (event.fromDeviceId == wsClient.deviceId) return
                if (!isTargetedToThisTv(event.target ?: event.command.target, wsClient.deviceId)) return
                handleRemoteControl(event.command)
            }
            is MediaWsEvent.SubtitleBindingReady -> {
                val st = _uiState.value
                val media = st.activeMedia ?: return
                if (st.userSelectedSub) return
                val streamMatches = event.streamUrl.isNullOrBlank() ||
                    event.streamUrl == media.streamUrl ||
                    event.streamUrl == st.playerState.activeUrl
                val imdbMatches = event.imdbId.isNullOrBlank() || event.imdbId == media.imdbId
                if (streamMatches && imdbMatches) {
                    applyServerSubtitleBinding(event.binding)
                }
            }
            is MediaWsEvent.SubtitleSyncResult -> {
                val res = event.result
                val st = _uiState.value
                val media = st.activeMedia ?: return
                val imdbMatches = res.imdbId.isNullOrBlank() || res.imdbId == media.imdbId
                val resSeason = res.season
                val resEpisode = res.episode
                val seasonMatches = resSeason == null || resSeason <= 0 || resSeason == media.season
                val episodeMatches = resEpisode == null || resEpisode <= 0 || resEpisode == media.episode
                val targetMatches = res.target.isNullOrBlank() || isTargetedToThisTv(res.target, wsClient.deviceId)
                if (!imdbMatches || !seasonMatches || !episodeMatches || !targetMatches) return

                if (!res.error.isNullOrBlank()) {
                    _uiState.update {
                        it.copy(
                            isSyncingSub = false,
                            errorMessage = "Auto-Sync falhou: ${res.error}"
                        )
                    }
                    return
                }
                val conf = res.confidence ?: 0.0
                val confPct = (conf * 100.0).toInt()
                val canApply = res.applied != false && conf >= 0.45
                if (canApply && st.playerState.activeEmbeddedSubId == null) {
                    playerEngine.setSubtitleDelayMs(res.offsetMs)
                    _uiState.update {
                        it.copy(
                            isSyncingSub = false,
                            subtitleOffsetMs = res.offsetMs,
                            infoMessage = "Legenda sincronizada (${formatOffsetLabel(res.offsetMs)} · $confPct%)"
                        )
                    }
                    broadcastPlaybackState()
                } else {
                    _uiState.update {
                        it.copy(
                            isSyncingSub = false,
                            infoMessage = "Sync com baixa confiança ($confPct%)"
                        )
                    }
                }
            }
            is MediaWsEvent.SubtitleSwitch -> {
                if (event.fromDeviceId == wsClient.deviceId) return
                if (!isTargetedToThisTv(event.target ?: event.switch.target, wsClient.deviceId)) return
                val sw = event.switch
                if (sw.url.isNullOrBlank() && sw.subtitleId.isBlank()) {
                    disableSubtitles()
                    return
                }
                val existing = _uiState.value.subtitles.firstOrNull { it.id == sw.subtitleId }
                val targetUrl = sw.url?.takeIf { it.isNotBlank() } ?: existing?.url
                if (targetUrl.isNullOrBlank()) return
                subtitleJob?.cancel()
                subtitleJob = viewModelScope.launch {
                    val localPath = api.downloadSubtitleToCache(appContext.cacheDir, targetUrl) ?: targetUrl
                    playerEngine.setSubtitleUrl(localPath)
                    playerEngine.setSubtitleDelayMs(sw.offsetMs)
                    val activeSub = existing ?: MediaSubtitle(
                        id = sw.subtitleId.ifBlank { targetUrl },
                        lang = sw.lang.orEmpty().ifBlank { "pt-BR" },
                        label = sw.lang ?: "Legenda externa",
                        url = targetUrl,
                        offsetMs = sw.offsetMs
                    )
                    _uiState.update {
                        it.copy(
                            activeSubtitle = activeSub,
                            activeSubtitleLang = activeSub.lang,
                            subtitleOffsetMs = sw.offsetMs,
                            userSelectedSub = true
                        )
                    }
                    broadcastPlaybackState()
                }
            }
            else -> Unit
        }
    }

    private fun handleIncomingHandoff(req: HandoffRequestPayload) {
        val rawUrl = req.streamUrl.ifBlank { req.url.orEmpty() }
        if (rawUrl.isBlank()) return
        val mediaType = req.mediaType?.takeIf { it.isNotBlank() } ?: req.type.ifBlank { "movie" }
        val imdbId = req.imdbId?.takeIf { it.isNotBlank() } ?: req.titleId
        val title = req.title.ifBlank { "HomeCore TV" }
        val prev = if (_uiState.value.screen != TvScreen.PLAYER) _uiState.value.screen else _uiState.value.previousScreen

        telemetry.record(
            level = "info",
            category = "cast",
            event = "handoff_received",
            imdbId = imdbId.takeIf { it.isNotBlank() },
            message = "Handoff recebido para reprodução direta"
        )

        viewModelScope.launch {
            val resolvedUrl = api.resolveDirectStreamUrl(rawUrl)
            val active = TvActiveMedia(
                imdbId = imdbId,
                mediaType = mediaType,
                title = title,
                season = req.season?.takeIf { it > 0 },
                episode = req.episode?.takeIf { it > 0 },
                streamUrl = resolvedUrl,
                streamLabel = "Cast"
            )
            pendingPreferredAudioLang = req.audioLang?.takeIf { it.isNotBlank() }
                ?: prefs.currentConfig.preferredAudioLang.takeIf { it != "original" }
            pendingAudioAppliedForUrl = null
            lastAutoNextKey = null
            lastHistorySavedAtMs = SystemClock.elapsedRealtime()

            playerEngine.load(resolvedUrl, startPositionMs = req.positionMs.coerceAtLeast(0L))
            if (!req.subtitleUrl.isNullOrBlank()) {
                val localSub = api.downloadSubtitleToCache(appContext.cacheDir, req.subtitleUrl!!) ?: req.subtitleUrl!!
                playerEngine.setSubtitleUrl(localSub)
            } else {
                playerEngine.setSubtitleUrl(null)
            }
            playerEngine.setSubtitleDelayMs(req.subtitleOffsetMs)

            _uiState.update {
                it.copy(
                    screen = TvScreen.PLAYER,
                    previousScreen = prev,
                    activeMedia = active,
                    activeSubtitle = req.subtitleUrl?.takeIf { u -> u.isNotBlank() }?.let { u ->
                        MediaSubtitle(
                            id = req.subtitleId ?: u,
                            lang = req.subtitleLang ?: "pt-BR",
                            label = req.subtitleLang ?: "Legenda",
                            url = u,
                            offsetMs = req.subtitleOffsetMs
                        )
                    },
                    activeSubtitleLang = req.subtitleLang,
                    subtitleOffsetMs = req.subtitleOffsetMs,
                    userSelectedSub = req.subtitleManual,
                    playerDrawer = TvPlayerDrawer.NONE,
                    hudVisible = true,
                    hudInteractionTick = it.hudInteractionTick + 1L,
                    errorMessage = null,
                    infoMessage = "Reproduzindo via Cast"
                )
            }
            broadcastPlaybackState()

            if (imdbId.isNotBlank()) {
                launch {
                    runCatching { api.getTitleDetail(imdbId) }.onSuccess { detail ->
                        val ep = if (active.season != null && active.episode != null) {
                            detail.episodes.firstOrNull { it.season == active.season && it.episode == active.episode }
                        } else null
                        _uiState.update { cur ->
                            cur.copy(
                                selectedTitle = detail,
                                selectedSeason = active.season ?: 1,
                                selectedEpisode = ep,
                                activeMedia = cur.activeMedia?.copy(
                                    title = cur.activeMedia.title.ifBlank { detail.title },
                                    episodeTitle = ep?.title,
                                    posterUrl = detail.posterUrl,
                                    backdropUrl = detail.backdropUrl
                                )
                            )
                        }
                    }
                }
                launch {
                    runCatching {
                        api.getSubtitles(
                            titleId = imdbId,
                            season = active.season,
                            episode = active.episode,
                            mediaType = mediaType
                        )
                    }.onSuccess { subs ->
                        _uiState.update { it.copy(subtitles = subs) }
                    }
                }
            }
        }
    }

    private fun handleRemoteControl(cmd: ControlCommandPayload) {
        when (val action = parseRemoteControlAction(cmd)) {
            TvRemoteAction.Play -> {
                playerEngine.play()
                touchHud()
                broadcastPlaybackState()
            }
            TvRemoteAction.Pause -> {
                playerEngine.pause()
                persistWatchHistory(completedOverride = null)
                touchHud()
                broadcastPlaybackState()
            }
            TvRemoteAction.TogglePlayPause -> {
                togglePlayPause()
            }
            is TvRemoteAction.SeekTo -> {
                playerEngine.seekTo(action.positionMs)
                flashSeek("↦ ${formatTvTime(action.positionMs)}")
                broadcastPlaybackState()
            }
            is TvRemoteAction.SeekBy -> {
                seekBy(action.deltaMs)
            }
            is TvRemoteAction.SetAudio -> {
                val tracks = _uiState.value.playerState.audioTracks
                val match = when {
                    action.trackIndex != null && action.trackIndex >= 0 ->
                        tracks.firstOrNull { it.id == action.trackIndex }
                            ?: tracks.getOrNull(action.trackIndex)
                    !action.lang.isNullOrBlank() -> {
                        val norm = normalizeTvLang(action.lang)
                        tracks.firstOrNull {
                            normalizeTvLang(it.lang) == norm || normalizeTvLang(it.title) == norm
                        }
                    }
                    else -> null
                }
                if (match != null) {
                    selectAudioTrack(match.id)
                }
            }
            is TvRemoteAction.SetSubtitle -> {
                if (action.trackIndex != null && action.trackIndex < 0) {
                    disableSubtitles()
                    return
                }
                val embTracks = _uiState.value.playerState.embeddedSubTracks
                val embMatch = when {
                    action.trackIndex != null ->
                        embTracks.firstOrNull { it.id == action.trackIndex || it.streamIndex == action.trackIndex }
                            ?: embTracks.getOrNull(action.trackIndex)
                    !action.lang.isNullOrBlank() -> {
                        val norm = normalizeTvLang(action.lang)
                        if (norm == "off") {
                            disableSubtitles()
                            return
                        }
                        embTracks.firstOrNull {
                            normalizeTvLang(it.lang) == norm || normalizeTvLang(it.title) == norm
                        }
                    }
                    else -> null
                }
                if (embMatch != null) {
                    selectEmbeddedSubtitle(embMatch.id)
                } else if (!action.lang.isNullOrBlank()) {
                    val norm = normalizeTvLang(action.lang)
                    val ext = _uiState.value.subtitles.firstOrNull { normalizeTvLang(it.lang) == norm }
                    if (ext != null) selectExternalSubtitle(ext)
                }
            }
            is TvRemoteAction.SetSubtitleOffset -> {
                playerEngine.setSubtitleDelayMs(action.offsetMs)
                _uiState.update { it.copy(subtitleOffsetMs = action.offsetMs) }
                touchHud()
                broadcastPlaybackState()
            }
            TvRemoteAction.NextEpisode -> playNextEpisode()
            TvRemoteAction.Stop -> exitPlayer()
            TvRemoteAction.Ignored -> Unit
        }
    }

    private fun applyServerSubtitleBinding(binding: ResolvedSubtitleBinding) {
        if (binding.source == "embedded") {
            val tracks = playerEngine.state.value.embeddedSubTracks
            val matched = binding.streamIndex?.let { idx -> tracks.firstOrNull { it.streamIndex == idx } }
                ?: binding.lang.takeIf { it.isNotBlank() }?.let { lang ->
                    val norm = normalizeTvLang(lang)
                    tracks.firstOrNull { normalizeTvLang(it.lang) == norm }
                }
            if (matched != null) {
                playerEngine.setEmbeddedSubTrack(matched.id)
                playerEngine.setSubtitleDelayMs(0L)
                _uiState.update {
                    it.copy(
                        activeSubtitle = null,
                        activeSubtitleLang = matched.lang,
                        subtitleOffsetMs = 0L
                    )
                }
                broadcastPlaybackState()
            }
            return
        }
        if (binding.source == "external" && binding.url.isNotBlank()) {
            subtitleJob?.cancel()
            subtitleJob = viewModelScope.launch {
                val localPath = api.downloadSubtitleToCache(appContext.cacheDir, binding.url) ?: binding.url
                if (_uiState.value.userSelectedSub) return@launch
                playerEngine.setSubtitleUrl(localPath)
                val offset = if (binding.syncStatus == "ready") binding.offsetMs else 0L
                playerEngine.setSubtitleDelayMs(offset)
                val sub = _uiState.value.subtitles.firstOrNull { it.url == binding.url }
                    ?: MediaSubtitle(
                        id = binding.url,
                        lang = binding.lang.ifBlank { "pt-BR" },
                        label = binding.label.ifBlank { binding.lang },
                        url = binding.url,
                        source = "server",
                        offsetMs = offset
                    )
                _uiState.update {
                    it.copy(
                        activeSubtitle = sub,
                        activeSubtitleLang = sub.lang,
                        subtitleOffsetMs = offset
                    )
                }
                broadcastPlaybackState()
            }
        }
    }

    fun selectTab(tab: TvTab) {
        _uiState.update {
            it.copy(
                activeTab = tab,
                screen = TvScreen.BROWSE,
                catalogFilterGenre = null,
                showSourcesDialog = false,
                errorMessage = null
            )
        }
        if (tab == TvTab.CAST) {
            refreshDevices()
        }
    }

    fun refreshDevices() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingDevices = true) }
            val res = runCatching { api.getDevices() }
            _uiState.update { cur ->
                cur.copy(
                    isLoadingDevices = false,
                    devices = res.getOrElse { cur.devices },
                    errorMessage = res.exceptionOrNull()?.message
                )
            }
        }
    }

    fun removeFromHistory(imdbId: String) {
        val clean = imdbId.trim()
        if (clean.isBlank()) return
        viewModelScope.launch {
            _uiState.update { it.copy(isRemovingHistory = true, errorMessage = null) }
            val res = runCatching { api.deleteWatchHistory(clean) }
            _uiState.update { cur ->
                if (res.isSuccess) {
                    cur.copy(
                        isRemovingHistory = false,
                        continueWatching = cur.continueWatching.filterNot { it.titleId == clean },
                        infoMessage = "Removido do histórico"
                    )
                } else {
                    cur.copy(
                        isRemovingHistory = false,
                        errorMessage = res.exceptionOrNull()?.message ?: "Erro ao remover do histórico"
                    )
                }
            }
        }
    }

    fun playHeroMedia(imdbId: String, season: Int? = null, episode: Int? = null) {
        if (imdbId.isBlank()) return
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingStreams = true, errorMessage = null) }
            val detail = runCatching { api.getTitleDetail(imdbId) }.getOrElse { err ->
                _uiState.update {
                    it.copy(isLoadingStreams = false, errorMessage = err.message ?: "Erro ao abrir título")
                }
                return@launch
            }
            val isSeries = detail.type.equals("series", ignoreCase = true)
            val chosenEp = if (isSeries) {
                detail.episodes.firstOrNull {
                    (season == null || it.season == season) && (episode == null || it.episode == episode)
                } ?: detail.episodes.firstOrNull()
            } else null
            _uiState.update {
                it.copy(
                    selectedTitle = detail,
                    selectedSeason = chosenEp?.season ?: season ?: 1,
                    selectedEpisode = chosenEp
                )
            }
            playFromDetail(chosenStream = null, episodeOverride = chosenEp)
        }
    }

    fun selectCatalogGenre(genre: String?) {
        _uiState.update { it.copy(catalogFilterGenre = genre) }
    }

    fun clearMessages() {
        _uiState.update { it.copy(errorMessage = null, infoMessage = null) }
    }

    fun loadHome() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingHome = true, errorMessage = null) }
            val results = coroutineScope {
                val cont = async { runCatching { api.getContinueWatching() } }
                val rec = async { runCatching { api.getRecommendations(limit = 16) } }
                val movies = async { runCatching { api.getCatalog(type = "movie") } }
                val series = async { runCatching { api.getCatalog(type = "series") } }
                listOf(cont.await(), rec.await(), movies.await(), series.await())
            }
            @Suppress("UNCHECKED_CAST")
            val contRes = results[0] as Result<List<WatchHistoryEntry>>
            @Suppress("UNCHECKED_CAST")
            val recRes = results[1] as Result<com.homecore.taskcart.media.data.MediaRecommendationsResponse>
            @Suppress("UNCHECKED_CAST")
            val moviesRes = results[2] as Result<List<MediaTitleSummary>>
            @Suppress("UNCHECKED_CAST")
            val seriesRes = results[3] as Result<List<MediaTitleSummary>>

            val allFailed = contRes.isFailure && recRes.isFailure && moviesRes.isFailure && seriesRes.isFailure
            val firstError = listOfNotNull(
                contRes.exceptionOrNull()?.message,
                moviesRes.exceptionOrNull()?.message,
                seriesRes.exceptionOrNull()?.message
            ).firstOrNull()

            _uiState.update { cur ->
                cur.copy(
                    isLoadingHome = false,
                    continueWatching = contRes.getOrElse { cur.continueWatching },
                    recommendations = recRes.getOrNull()?.shelves ?: cur.recommendations,
                    moviesCatalog = moviesRes.getOrElse { cur.moviesCatalog },
                    seriesCatalog = seriesRes.getOrElse { cur.seriesCatalog },
                    errorMessage = if (allFailed) {
                        firstError ?: "Não foi possível conectar ao servidor ${cur.config.serverUrl}"
                    } else {
                        null
                    }
                )
            }
        }
    }

    fun updateSearchQuery(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
        searchJob?.cancel()
        if (query.trim().length < 2) {
            if (query.isBlank()) {
                _uiState.update { it.copy(searchResults = emptyList(), isSearching = false) }
            }
            return
        }
        searchJob = viewModelScope.launch {
            delay(350L)
            executeSearch(query, _uiState.value.searchTypeFilter)
        }
    }

    fun setSearchTypeFilter(type: String?) {
        _uiState.update { it.copy(searchTypeFilter = type) }
        val q = _uiState.value.searchQuery
        if (q.trim().length >= 2) {
            searchJob?.cancel()
            searchJob = viewModelScope.launch { executeSearch(q, type) }
        }
    }

    fun submitSearch() {
        searchJob?.cancel()
        val st = _uiState.value
        if (st.searchQuery.isBlank()) return
        searchJob = viewModelScope.launch { executeSearch(st.searchQuery, st.searchTypeFilter) }
    }

    private suspend fun executeSearch(query: String, type: String?) {
        _uiState.update { it.copy(isSearching = true, errorMessage = null) }
        val res = runCatching { api.searchTitles(query, type) }
        _uiState.update { cur ->
            cur.copy(
                isSearching = false,
                searchResults = res.getOrDefault(emptyList()),
                errorMessage = res.exceptionOrNull()?.message
            )
        }
    }

    fun openDetail(imdbId: String, initialSeason: Int? = null, initialEpisode: Int? = null) {
        if (imdbId.isBlank()) return
        val prev = if (_uiState.value.screen == TvScreen.BROWSE) TvScreen.BROWSE else _uiState.value.previousScreen
        _uiState.update {
            it.copy(
                screen = TvScreen.DETAIL,
                previousScreen = prev,
                isLoadingDetail = true,
                streams = emptyList(),
                showSourcesDialog = false,
                errorMessage = null
            )
        }
        viewModelScope.launch {
            val detailRes = runCatching { api.getTitleDetail(imdbId) }
            detailRes.onSuccess { detail ->
                val seasons = detail.episodes.map { it.season }.distinct().sorted()
                val chosenSeason = initialSeason?.takeIf { s -> s > 0 && (seasons.isEmpty() || s in seasons) }
                    ?: seasons.firstOrNull()
                    ?: 1
                val chosenEp = if (detail.type.equals("series", ignoreCase = true)) {
                    detail.episodes.firstOrNull {
                        it.season == chosenSeason && (initialEpisode == null || it.episode == initialEpisode)
                    } ?: detail.episodes.firstOrNull { it.season == chosenSeason }
                        ?: detail.episodes.firstOrNull()
                } else null
                _uiState.update {
                    it.copy(
                        isLoadingDetail = false,
                        selectedTitle = detail,
                        selectedSeason = chosenSeason,
                        selectedEpisode = chosenEp
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isLoadingDetail = false,
                        errorMessage = err.message ?: "Erro ao carregar detalhes"
                    )
                }
            }
        }
    }

    fun openContinueEntry(entry: WatchHistoryEntry) {
        openDetail(entry.titleId, initialSeason = entry.season, initialEpisode = entry.episode)
    }

    fun selectSeason(season: Int) {
        val detail = _uiState.value.selectedTitle ?: return
        val firstEp = detail.episodes.firstOrNull { it.season == season }
        _uiState.update {
            it.copy(
                selectedSeason = season,
                selectedEpisode = firstEp,
                streams = emptyList()
            )
        }
    }

    fun navigateBackFromDetail() {
        _uiState.update {
            it.copy(
                screen = TvScreen.BROWSE,
                showSourcesDialog = false,
                errorMessage = null
            )
        }
    }

    fun openSourcesPicker() {
        _uiState.update { it.copy(showSourcesDialog = true) }
        val st = _uiState.value
        val detail = st.selectedTitle ?: return
        val ep = st.selectedEpisode
        loadStreams(detail.imdbId ?: detail.id, detail.type, ep?.season, ep?.episode)
    }

    fun closeSourcesPicker() {
        _uiState.update { it.copy(showSourcesDialog = false) }
    }

    private fun loadStreams(imdbId: String, mediaType: String, season: Int?, episode: Int?) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingStreams = true, errorMessage = null) }
            val res = runCatching {
                rankStreamsForTv(
                    api.getStreams(
                        titleId = imdbId,
                        season = season,
                        episode = episode,
                        mediaType = mediaType
                    )
                )
            }
            _uiState.update { cur ->
                cur.copy(
                    isLoadingStreams = false,
                    streams = res.getOrDefault(emptyList()),
                    errorMessage = res.exceptionOrNull()?.message
                )
            }
        }
    }

    fun playFromDetail(chosenStream: MediaStream? = null, episodeOverride: MediaEpisode? = null) {
        val st = _uiState.value
        val detail = st.selectedTitle ?: return
        val imdbId = detail.imdbId ?: detail.id
        val isSeries = detail.type.equals("series", ignoreCase = true)
        val ep = episodeOverride ?: st.selectedEpisode ?: if (isSeries) detail.episodes.firstOrNull() else null
        val resumeEntry = st.continueWatching.firstOrNull {
            it.titleId == imdbId &&
                (!isSeries || (it.season == ep?.season && it.episode == ep?.episode))
        }
        val resumePosMs = resumeEntry?.positionMs?.takeIf { it > 15_000L } ?: 0L

        _uiState.update {
            it.copy(
                selectedEpisode = ep ?: it.selectedEpisode,
                showSourcesDialog = false,
                isLoadingStreams = chosenStream == null,
                errorMessage = null
            )
        }

        viewModelScope.launch {
            val stream = chosenStream ?: run {
                val fetched = runCatching {
                    rankStreamsForTv(
                        api.getStreams(
                            titleId = imdbId,
                            season = ep?.season,
                            episode = ep?.episode,
                            mediaType = detail.type
                        )
                    )
                }.getOrElse { err ->
                    _uiState.update {
                        it.copy(isLoadingStreams = false, errorMessage = err.message ?: "Erro ao buscar fontes")
                    }
                    return@launch
                }
                _uiState.update { it.copy(streams = fetched, isLoadingStreams = false) }
                fetched.firstOrNull { it.cached == true || !it.url.isNullOrBlank() } ?: fetched.firstOrNull()
            }

            if (stream == null) {
                _uiState.update { it.copy(isLoadingStreams = false, errorMessage = "Nenhuma fonte disponível") }
                return@launch
            }

            val resolved = runCatching {
                val rawUrl = stream.url?.takeIf { it.isNotBlank() }
                if (rawUrl != null && stream.infoHash.isNullOrBlank()) {
                    api.resolveDirectStreamUrl(rawUrl)
                } else {
                    val resp = api.resolveStream(
                        MediaResolveRequest(
                            streamId = stream.id,
                            infoHash = stream.infoHash,
                            fileIdx = stream.fileIdx,
                            url = rawUrl,
                            title = stream.title,
                            imdbId = imdbId,
                            mediaType = detail.type,
                            season = ep?.season,
                            episode = ep?.episode,
                            positionSeconds = resumePosMs / 1000.0
                        )
                    )
                    resp.url
                }
            }.getOrElse { err ->
                _uiState.update {
                    it.copy(isLoadingStreams = false, errorMessage = err.message ?: "Erro ao resolver stream")
                }
                return@launch
            }

            if (resolved.isBlank()) {
                _uiState.update { it.copy(isLoadingStreams = false, errorMessage = "Stream vazio retornado") }
                return@launch
            }

            val prev = if (_uiState.value.screen != TvScreen.PLAYER) _uiState.value.screen else _uiState.value.previousScreen
            val active = TvActiveMedia(
                imdbId = imdbId,
                mediaType = detail.type,
                title = detail.title,
                season = ep?.season,
                episode = ep?.episode,
                episodeTitle = ep?.title,
                streamUrl = resolved,
                streamLabel = listOfNotNull(stream.quality, if (stream.cached == true) "RD+" else null).joinToString(" · ").ifBlank { null },
                posterUrl = detail.posterUrl,
                backdropUrl = detail.backdropUrl
            )
            pendingPreferredAudioLang = prefs.currentConfig.preferredAudioLang.takeIf { it != "original" }
            pendingAudioAppliedForUrl = null
            lastAutoNextKey = null
            lastHistorySavedAtMs = SystemClock.elapsedRealtime()

            applyPlayerLanguagePrefs(prefs.currentConfig)
            playerEngine.load(resolved, startPositionMs = resumePosMs)

            _uiState.update {
                it.copy(
                    screen = TvScreen.PLAYER,
                    previousScreen = prev,
                    isLoadingStreams = false,
                    activeMedia = active,
                    activeSubtitle = null,
                    activeSubtitleLang = null,
                    subtitleOffsetMs = 0L,
                    userSelectedSub = false,
                    playerDrawer = TvPlayerDrawer.NONE,
                    hudVisible = true,
                    hudInteractionTick = it.hudInteractionTick + 1L
                )
            }
            broadcastPlaybackState()

            // Fetch external subtitles in background for drawer / auto-sync.
            val subs = runCatching {
                api.getSubtitles(
                    titleId = imdbId,
                    season = ep?.season,
                    episode = ep?.episode,
                    mediaType = detail.type
                )
            }.getOrDefault(emptyList())
            _uiState.update { it.copy(subtitles = subs) }
        }
    }

    fun playNextEpisode() {
        val st = _uiState.value
        val detail = st.selectedTitle ?: return
        val media = st.activeMedia
        val curSeason = media?.season ?: st.selectedEpisode?.season ?: return
        val curEp = media?.episode ?: st.selectedEpisode?.episode ?: return
        val sorted = detail.episodes.sortedWith(compareBy<MediaEpisode> { it.season }.thenBy { it.episode })
        val idx = sorted.indexOfFirst { it.season == curSeason && it.episode == curEp }
        val next = if (idx >= 0) sorted.getOrNull(idx + 1) else null
        if (next == null) {
            _uiState.update { it.copy(infoMessage = "Último episódio alcançado") }
            return
        }
        _uiState.update { it.copy(selectedSeason = next.season, selectedEpisode = next) }
        playFromDetail(chosenStream = null, episodeOverride = next)
    }

    fun togglePlayPause() {
        val snap = _uiState.value.playerState
        if (snap.isPlaying) {
            playerEngine.pause()
            persistWatchHistory(completedOverride = null)
        } else {
            playerEngine.play()
        }
        touchHud()
        broadcastPlaybackState()
    }

    fun seekBy(deltaMs: Long) {
        playerEngine.seekBy(deltaMs)
        val sec = (deltaMs / 1000L).toInt()
        flashSeek(if (sec >= 0) "+${sec}s" else "${sec}s")
        broadcastPlaybackState()
    }

    fun adjustSubtitleOffset(deltaMs: Long) {
        val next = _uiState.value.subtitleOffsetMs + deltaMs
        playerEngine.setSubtitleDelayMs(next)
        _uiState.update { it.copy(subtitleOffsetMs = next) }
        touchHud()
        broadcastPlaybackState()
    }

    fun selectAudioTrack(trackId: Int) {
        playerEngine.setAudioTrack(trackId)
        touchHud()
        broadcastPlaybackState()
    }

    fun selectEmbeddedSubtitle(trackId: Int) {
        playerEngine.setEmbeddedSubTrack(trackId)
        val found = _uiState.value.playerState.embeddedSubTracks.firstOrNull { it.id == trackId }
        _uiState.update {
            it.copy(
                activeSubtitle = null,
                activeSubtitleLang = found?.lang,
                subtitleOffsetMs = 0L,
                userSelectedSub = true
            )
        }
        touchHud()
        broadcastPlaybackState()
    }

    fun selectExternalSubtitle(sub: MediaSubtitle) {
        subtitleJob?.cancel()
        subtitleJob = viewModelScope.launch {
            val localPath = api.downloadSubtitleToCache(appContext.cacheDir, sub.url) ?: sub.url
            playerEngine.setSubtitleUrl(localPath)
            playerEngine.setSubtitleDelayMs(sub.offsetMs)
            _uiState.update {
                it.copy(
                    activeSubtitle = sub,
                    activeSubtitleLang = sub.lang,
                    subtitleOffsetMs = sub.offsetMs,
                    userSelectedSub = true
                )
            }
            touchHud()
            broadcastPlaybackState()
        }
    }

    fun disableSubtitles() {
        subtitleJob?.cancel()
        playerEngine.setSubtitleUrl(null)
        _uiState.update {
            it.copy(
                activeSubtitle = null,
                activeSubtitleLang = "off",
                subtitleOffsetMs = 0L,
                userSelectedSub = true
            )
        }
        touchHud()
        broadcastPlaybackState()
    }

    fun triggerAutoSync() {
        val st = _uiState.value
        val media = st.activeMedia ?: return
        val sub = st.activeSubtitle
        if (sub == null || sub.url.isBlank()) {
            _uiState.update { it.copy(infoMessage = "Selecione uma legenda externa para Auto-Sync") }
            return
        }
        _uiState.update { it.copy(isSyncingSub = true, infoMessage = "Sincronizando legenda...") }
        viewModelScope.launch {
            val res = runCatching {
                api.triggerSubtitleSync(
                    MediaSubtitleSyncRequest(
                        imdbId = media.imdbId,
                        season = media.season,
                        episode = media.episode,
                        lang = sub.lang,
                        audioUrl = media.streamUrl,
                        subtitleUrl = sub.url,
                        audioIndex = st.playerState.selectedAudioTrackId,
                        durationSeconds = (st.playerState.durationMs / 1000.0).takeIf { it > 0.0 },
                        positionSeconds = (st.playerState.positionMs / 1000.0).takeIf { it > 0.0 },
                        deviceId = wsClient.deviceId
                    )
                )
            }
            res.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isSyncingSub = false,
                        errorMessage = "Auto-Sync erro: ${err.message}"
                    )
                }
            }
        }
    }

    fun openPlayerDrawer(drawer: TvPlayerDrawer) {
        if (drawer == TvPlayerDrawer.SOURCES) {
            val media = _uiState.value.activeMedia
            if (media != null && media.imdbId.isNotBlank() && _uiState.value.streams.isEmpty()) {
                loadStreams(media.imdbId, media.mediaType, media.season, media.episode)
            }
        } else if (drawer == TvPlayerDrawer.AUDIO || drawer == TvPlayerDrawer.SUBTITLES) {
            playerEngine.refreshAudioTracks()
        }
        _uiState.update {
            it.copy(
                playerDrawer = drawer,
                hudVisible = true,
                hudInteractionTick = it.hudInteractionTick + 1L
            )
        }
    }

    fun closePlayerDrawer() {
        _uiState.update {
            it.copy(
                playerDrawer = TvPlayerDrawer.NONE,
                hudInteractionTick = it.hudInteractionTick + 1L
            )
        }
    }

    fun setHudVisible(visible: Boolean) {
        _uiState.update {
            it.copy(
                hudVisible = visible,
                hudInteractionTick = if (visible) it.hudInteractionTick + 1L else it.hudInteractionTick
            )
        }
    }

    fun touchHud() {
        _uiState.update {
            it.copy(
                hudVisible = true,
                hudInteractionTick = it.hudInteractionTick + 1L
            )
        }
    }

    private fun flashSeek(text: String) {
        seekFlashJob?.cancel()
        _uiState.update {
            it.copy(
                seekFlashText = text,
                hudVisible = true,
                hudInteractionTick = it.hudInteractionTick + 1L
            )
        }
        seekFlashJob = viewModelScope.launch {
            delay(1_200L)
            _uiState.update { it.copy(seekFlashText = null) }
        }
    }

    fun switchActiveStream(stream: MediaStream) {
        val st = _uiState.value
        val media = st.activeMedia ?: return
        val resumeMs = st.playerState.positionMs.coerceAtLeast(0L)
        closePlayerDrawer()
        viewModelScope.launch {
            val resolved = runCatching {
                val rawUrl = stream.url?.takeIf { it.isNotBlank() }
                if (rawUrl != null && stream.infoHash.isNullOrBlank()) {
                    api.resolveDirectStreamUrl(rawUrl)
                } else {
                    api.resolveStream(
                        MediaResolveRequest(
                            streamId = stream.id,
                            infoHash = stream.infoHash,
                            fileIdx = stream.fileIdx,
                            url = rawUrl,
                            title = stream.title,
                            imdbId = media.imdbId,
                            mediaType = media.mediaType,
                            season = media.season,
                            episode = media.episode,
                            positionSeconds = resumeMs / 1000.0
                        )
                    ).url
                }
            }.getOrElse { err ->
                _uiState.update { it.copy(errorMessage = err.message ?: "Erro ao trocar fonte") }
                return@launch
            }
            if (resolved.isBlank()) return@launch
            playerEngine.load(resolved, startPositionMs = resumeMs)
            _uiState.update {
                it.copy(
                    activeMedia = media.copy(
                        streamUrl = resolved,
                        streamLabel = listOfNotNull(stream.quality, if (stream.cached == true) "RD+" else null)
                            .joinToString(" · ").ifBlank { null }
                    ),
                    activeSubtitle = null,
                    subtitleOffsetMs = 0L,
                    userSelectedSub = false
                )
            }
            broadcastPlaybackState()
        }
    }

    fun exitPlayer() {
        persistWatchHistory(completedOverride = null)
        playerEngine.stop()
        _uiState.update { clearPlaybackUiState(it) }
        wsClient.sendPlaybackState(buildIdlePlaybackState())
        // Refresh continue watching quietly after exiting playback.
        viewModelScope.launch {
            runCatching { api.getContinueWatching() }.onSuccess { items ->
                _uiState.update { it.copy(continueWatching = items) }
            }
        }
    }

    private fun persistWatchHistory(completedOverride: Boolean?) {
        val st = _uiState.value
        val media = st.activeMedia ?: return
        if (media.imdbId.isBlank()) return
        val snap = st.playerState
        val posMs = snap.positionMs.coerceAtLeast(0L)
        val durMs = snap.durationMs.coerceAtLeast(0L)
        if (posMs <= 0L && completedOverride != true) return
        lastHistorySavedAtMs = SystemClock.elapsedRealtime()
        val update = WatchProgressUpdate(
            titleId = media.imdbId,
            title = media.title,
            type = media.mediaType,
            season = media.season,
            episode = media.episode,
            positionMs = posMs,
            durationMs = durMs,
            completed = completedOverride,
            subtitleOffsetMs = st.subtitleOffsetMs,
            subtitleId = st.activeSubtitle?.id,
            lastStreamInfo = SavedStreamInfo(
                url = media.streamUrl.takeIf { it.isNotBlank() },
                subUrl = st.activeSubtitle?.url,
                subLang = st.activeSubtitleLang,
                offsetMs = st.subtitleOffsetMs
            )
        )
        persistScope.launch {
            runCatching { api.updateWatchHistory(update) }
        }
    }

    private fun broadcastPlaybackState() {
        val st = _uiState.value
        val media = st.activeMedia
        if (st.screen != TvScreen.PLAYER || media == null) {
            wsClient.sendPlaybackState(buildIdlePlaybackState())
            return
        }
        val snap = st.playerState
        val activeAudioLang = snap.audioTracks.firstOrNull { it.selected || it.id == snap.selectedAudioTrackId }?.lang
        val activeSubLang = st.activeSubtitleLang
            ?: snap.embeddedSubTracks.firstOrNull { it.id == snap.activeEmbeddedSubId }?.lang
            ?: st.activeSubtitle?.lang
        wsClient.sendPlaybackState(
            PlaybackStatePayload(
                titleId = media.imdbId,
                imdbId = media.imdbId,
                title = media.title,
                type = media.mediaType,
                mediaType = media.mediaType,
                season = media.season,
                episode = media.episode,
                streamUrl = media.streamUrl.takeIf { it.isNotBlank() },
                positionMs = snap.positionMs.coerceAtLeast(0L),
                durationMs = snap.durationMs.coerceAtLeast(0L),
                isPlaying = snap.isPlaying,
                paused = !snap.isPlaying,
                subtitleId = st.activeSubtitle?.id,
                subtitleOffsetMs = st.subtitleOffsetMs,
                audioLang = activeAudioLang,
                subtitleLang = activeSubLang
            )
        )
    }

    fun previewSubtitleScale(scale: Float) {
        playerEngine.setSubtitleScale(normalizeSubtitleScale(scale))
    }

    fun saveServerConfig(
        serverUrl: String,
        newTokenInput: String,
        deviceId: String
    ) {
        val prevCfg = prefs.currentConfig
        val nextToken = if (newTokenInput.isNotBlank()) newTokenInput.trim() else prevCfg.tvToken
        val nextCfg = prevCfg.copy(
            serverUrl = normalizeServerUrl(serverUrl),
            tvToken = nextToken,
            deviceId = deviceId.trim().ifBlank { TvConfig.DEFAULT_TV_DEVICE_ID }
        )
        prefs.saveConfig(nextCfg)
        _uiState.update { it.copy(config = nextCfg, infoMessage = "Configurações do servidor salvas") }
        reconnectWs(forceRebuild = nextCfg.deviceId != prevCfg.deviceId)
        loadHome()
        refreshDevices()
    }

    fun savePreferences(
        preferredAudioLang: String,
        preferredSubtitleLang: String,
        subtitleScale: Float,
        autoPlayNext: Boolean
    ) {
        val prevCfg = prefs.currentConfig
        val nextCfg = prevCfg.copy(
            preferredAudioLang = preferredAudioLang,
            preferredSubtitleLang = preferredSubtitleLang,
            subtitleScale = normalizeSubtitleScale(subtitleScale),
            autoPlayNext = autoPlayNext
        )
        prefs.saveConfig(nextCfg)
        applyPlayerLanguagePrefs(nextCfg)
        _uiState.update { it.copy(config = nextCfg, infoMessage = "Preferências salvas") }
    }

    fun onProvisioningExtrasApplied() {
        val updated = prefs.currentConfig
        _uiState.update { it.copy(config = updated) }
        applyPlayerLanguagePrefs(updated)
        reconnectWs(forceRebuild = updated.deviceId != wsClient.deviceId)
        loadHome()
    }

    fun reconnectWs(forceRebuild: Boolean = false) {
        wsHasConnectedOnce = false
        beginWsConnectingWindow()
        if (forceRebuild) {
            wsConnectedJob?.cancel()
            wsEventsJob?.cancel()
            wsClient.disconnect()
            wsClient = createWsClient(prefs.currentConfig.deviceId)
            observeWsClient()
        }
        wsClient.connect(force = true)
    }

    fun onNetworkAvailable() {
        wsClient.ensureAlive(networkRestored = true)
    }

    fun onAppForegrounded() {
        wsClient.ensureAlive(networkRestored = true)
    }

    fun onAppBackgrounded() {
        if (_uiState.value.screen == TvScreen.PLAYER && _uiState.value.activeMedia != null) {
            playerEngine.pause()
            persistWatchHistory(completedOverride = null)
        }
    }

    override fun onCleared() {
        persistWatchHistory(completedOverride = null)
        wsWatchdogJob?.cancel()
        wsConnectingJob?.cancel()
        playbackHeartbeatJob?.cancel()
        wsConnectedJob?.cancel()
        wsEventsJob?.cancel()
        wsClient.disconnect()
        telemetry.close()
        playerEngine.release()
        super.onCleared()
    }

    class Factory(
        private val context: Context,
        private val prefs: TvPreferences
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return TvViewModel(
                appContext = context.applicationContext,
                prefs = prefs
            ) as T
        }
    }
}
