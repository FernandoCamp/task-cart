package com.homecore.taskcart.media.ui

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.homecore.taskcart.media.data.ControlCommandPayload
import com.homecore.taskcart.media.data.HandoffRequestPayload
import com.homecore.taskcart.media.data.MediaApiClient
import com.homecore.taskcart.media.data.MediaConfig
import com.homecore.taskcart.media.data.MediaConfigPatch
import com.homecore.taskcart.media.data.MediaEpisode
import com.homecore.taskcart.media.data.MediaResolveRequest
import com.homecore.taskcart.media.data.MediaStream
import com.homecore.taskcart.media.data.MediaSubtitle
import com.homecore.taskcart.media.data.MediaTitleDetail
import com.homecore.taskcart.media.data.MediaTitleSummary
import com.homecore.taskcart.media.data.MediaWsClient
import com.homecore.taskcart.media.data.MediaWsEvent
import com.homecore.taskcart.media.data.PlaybackStatePayload
import com.homecore.taskcart.media.data.SubtitleSwitchPayload
import com.homecore.taskcart.media.data.WatchHistoryEntry
import com.homecore.taskcart.media.data.WatchProgressUpdate
import com.homecore.taskcart.media.player.MediaPlayerEngine
import com.homecore.taskcart.media.player.PlayerSnapshot
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class MediaScreen {
    HOME,
    DETAIL,
    STREAMS,
    PLAYER,
    SETTINGS
}

data class MediaUiState(
    val screen: MediaScreen = MediaScreen.HOME,
    val isLoading: Boolean = false,
    val errorMessage: String? = null,
    val infoMessage: String? = null,
    val searchQuery: String = "",
    val continueWatching: List<WatchHistoryEntry> = emptyList(),
    val catalog: List<MediaTitleSummary> = emptyList(),
    val selectedTitle: MediaTitleDetail? = null,
    val selectedEpisode: MediaEpisode? = null,
    val streams: List<MediaStream> = emptyList(),
    val subtitles: List<MediaSubtitle> = emptyList(),
    val activeSubtitle: MediaSubtitle? = null,
    val subtitleOffsetMs: Long = 0L,
    val config: MediaConfig = MediaConfig(),
    val isCastRemoteMode: Boolean = false,
    val wsConnected: Boolean = false,
    val remotePlaybackState: PlaybackStatePayload? = null,
    val playerState: PlayerSnapshot = PlayerSnapshot()
)

class MediaViewModel(
    private val api: MediaApiClient,
    private val wsClient: MediaWsClient,
    val playerEngine: MediaPlayerEngine
) : ViewModel() {

    private val _uiState = MutableStateFlow(MediaUiState())
    val uiState: StateFlow<MediaUiState> = _uiState.asStateFlow()

    init {
        observeWs()
        observePlayer()
        wsClient.connect()
        loadHome()
    }

    fun initPlayer(context: Context) {
        playerEngine.initialize(context.applicationContext)
    }

    private fun observeWs() {
        viewModelScope.launch {
            wsClient.connected.collect { connected ->
                _uiState.update { it.copy(wsConnected = connected) }
            }
        }
        viewModelScope.launch {
            wsClient.events.collect { event ->
                when (event) {
                    is MediaWsEvent.PlaybackState -> {
                        _uiState.update { it.copy(remotePlaybackState = event.state) }
                    }
                    is MediaWsEvent.ControlCommand -> {
                        handleIncomingControl(event.command)
                    }
                    is MediaWsEvent.HandoffRequest -> {
                        val req = event.request
                        if (req.target.equals("mobile", ignoreCase = true) && req.streamUrl.isNotBlank()) {
                            playerEngine.load(req.streamUrl, startPositionMs = req.positionMs)
                            playerEngine.setSubtitleDelayMs(req.subtitleOffsetMs)
                            _uiState.update {
                                it.copy(
                                    screen = MediaScreen.PLAYER,
                                    isCastRemoteMode = false,
                                    subtitleOffsetMs = req.subtitleOffsetMs,
                                    infoMessage = "Reprodução transferida da TV"
                                )
                            }
                        }
                    }
                    is MediaWsEvent.SubtitleSyncResult -> {
                        val offset = event.result.offsetMs
                        playerEngine.setSubtitleDelayMs(offset)
                        _uiState.update {
                            it.copy(
                                subtitleOffsetMs = offset,
                                infoMessage = "Sincronia de legenda atualizada (${offset}ms)"
                            )
                        }
                    }
                    is MediaWsEvent.SubtitleSwitch -> {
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

    fun loadHome() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            val historyResult = runCatching { api.getContinueWatching() }
            val catalogResult = runCatching { api.getCatalog() }
            val configResult = runCatching { api.getConfig() }

            _uiState.update { current ->
                current.copy(
                    isLoading = false,
                    continueWatching = historyResult.getOrElse { current.continueWatching },
                    catalog = catalogResult.getOrElse { current.catalog },
                    config = configResult.getOrElse { current.config },
                    errorMessage = catalogResult.exceptionOrNull()?.message
                        ?: historyResult.exceptionOrNull()?.message
                )
            }
        }
    }

    fun updateSearchQuery(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
    }

    fun runSearch() {
        val q = _uiState.value.searchQuery.trim()
        if (q.isEmpty()) {
            loadHome()
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            runCatching { api.searchTitles(q) }
                .onSuccess { results ->
                    _uiState.update { it.copy(isLoading = false, catalog = results) }
                }
                .onFailure { err ->
                    _uiState.update { it.copy(isLoading = false, errorMessage = err.message) }
                }
        }
    }

    fun openTitle(titleId: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            runCatching { api.getTitleDetail(titleId) }
                .onSuccess { detail ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            selectedTitle = detail,
                            selectedEpisode = detail.episodes.firstOrNull(),
                            screen = MediaScreen.DETAIL
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update { it.copy(isLoading = false, errorMessage = err.message) }
                }
        }
    }

    fun openHistoryEntry(entry: WatchHistoryEntry) {
        _uiState.update { it.copy(subtitleOffsetMs = entry.subtitleOffsetMs) }
        openTitle(entry.titleId)
    }

    fun loadStreams(episode: MediaEpisode? = null) {
        val title = _uiState.value.selectedTitle ?: return
        val targetEpisode = episode ?: _uiState.value.selectedEpisode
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
                    episode = targetEpisode?.episode
                )
            }
            val subsResult = runCatching {
                api.getSubtitles(
                    titleId = title.id,
                    season = targetEpisode?.season,
                    episode = targetEpisode?.episode,
                    lang = _uiState.value.config.preferredSubtitleLang
                )
            }
            streamsResult
                .onSuccess { streams ->
                    val subs = subsResult.getOrDefault(emptyList())
                    val defaultSub = subs.firstOrNull { it.isDefault } ?: subs.firstOrNull()
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            streams = streams,
                            subtitles = subs,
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

    fun playStream(stream: MediaStream) {
        val title = _uiState.value.selectedTitle
        val episode = _uiState.value.selectedEpisode
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            runCatching {
                api.resolveStream(
                    MediaResolveRequest(
                        streamId = stream.id.takeIf { it.isNotBlank() },
                        infoHash = stream.infoHash,
                        fileIdx = stream.fileIdx,
                        url = stream.url,
                        title = title?.title,
                        season = episode?.season,
                        episode = episode?.episode
                    )
                )
            }.onSuccess { resolved ->
                val subs = resolved.subtitles.ifEmpty { _uiState.value.subtitles }
                val activeSub = subs.firstOrNull { it.isDefault } ?: subs.firstOrNull()
                val offset = activeSub?.offsetMs ?: _uiState.value.subtitleOffsetMs
                playerEngine.load(resolved.url, headers = resolved.headers, startPositionMs = 0L)
                playerEngine.setSubtitleUrl(activeSub?.url)
                playerEngine.setSubtitleDelayMs(offset)
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        subtitles = subs,
                        activeSubtitle = activeSub,
                        subtitleOffsetMs = offset,
                        isCastRemoteMode = false,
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
            wsClient.sendControlCommand(
                ControlCommandPayload(command = if (isRemotePlaying) "pause" else "play"),
                targetDeviceId = current.config.tvDeviceId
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
            wsClient.sendControlCommand(
                ControlCommandPayload(command = "seek_by", deltaMs = deltaMs),
                targetDeviceId = current.config.tvDeviceId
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
            wsClient.sendControlCommand(
                ControlCommandPayload(command = "subtitle_offset", subtitleOffsetMs = next),
                targetDeviceId = _uiState.value.config.tvDeviceId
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
                subtitleOffsetMs = subtitle.offsetMs
            )
        }
        if (_uiState.value.isCastRemoteMode) {
            wsClient.sendSubtitleSwitch(
                SubtitleSwitchPayload(
                    subtitleId = subtitle.id,
                    url = subtitle.url,
                    lang = subtitle.lang,
                    offsetMs = subtitle.offsetMs
                ),
                targetDeviceId = _uiState.value.config.tvDeviceId
            )
        } else {
            playerEngine.setSubtitleUrl(subtitle.url)
            playerEngine.setSubtitleDelayMs(subtitle.offsetMs)
            broadcastPlaybackState()
        }
    }

    fun toggleCastToTv() {
        val current = _uiState.value
        val toTv = !current.isCastRemoteMode
        val title = current.selectedTitle
        val episode = current.selectedEpisode
        val streamUrl = current.playerState.activeUrl.orEmpty()

        if (toTv) {
            playerEngine.pause()
            wsClient.sendHandoffRequest(
                HandoffRequestPayload(
                    target = "tv",
                    titleId = title?.id.orEmpty(),
                    title = title?.title.orEmpty(),
                    type = title?.type ?: "movie",
                    season = episode?.season,
                    episode = episode?.episode,
                    streamUrl = streamUrl,
                    positionMs = current.playerState.positionMs,
                    subtitleId = current.activeSubtitle?.id,
                    subtitleOffsetMs = current.subtitleOffsetMs
                ),
                targetDeviceId = current.config.tvDeviceId
            )
        } else {
            val remotePos = current.remotePlaybackState?.positionMs ?: current.playerState.positionMs
            playerEngine.seekTo(remotePos)
            playerEngine.play()
        }

        _uiState.update {
            it.copy(
                isCastRemoteMode = toTv,
                infoMessage = if (toTv) "Enviado para TV — modo controle remoto" else "Reprodução retomada no celular"
            )
        }
    }

    fun openSettings() {
        _uiState.update { it.copy(screen = MediaScreen.SETTINGS) }
        viewModelScope.launch {
            runCatching { api.getConfig() }
                .onSuccess { cfg -> _uiState.update { it.copy(config = cfg) } }
        }
    }

    fun saveConfig(patch: MediaConfigPatch) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            runCatching { api.patchConfig(patch) }
                .onSuccess { updated ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            config = updated,
                            infoMessage = "Configurações salvas"
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update { it.copy(isLoading = false, errorMessage = err.message) }
                }
        }
    }

    fun navigateBack() {
        val next = when (_uiState.value.screen) {
            MediaScreen.HOME -> MediaScreen.HOME
            MediaScreen.DETAIL -> MediaScreen.HOME
            MediaScreen.STREAMS -> MediaScreen.DETAIL
            MediaScreen.PLAYER -> MediaScreen.STREAMS
            MediaScreen.SETTINGS -> MediaScreen.HOME
        }
        _uiState.update { it.copy(screen = next, errorMessage = null) }
    }

    fun clearMessages() {
        _uiState.update { it.copy(errorMessage = null, infoMessage = null) }
    }

    private fun broadcastPlaybackState() {
        val current = _uiState.value
        val title = current.selectedTitle
        val episode = current.selectedEpisode
        wsClient.sendPlaybackState(
            PlaybackStatePayload(
                titleId = title?.id.orEmpty(),
                title = title?.title.orEmpty(),
                type = title?.type ?: "movie",
                season = episode?.season,
                episode = episode?.episode,
                streamUrl = current.playerState.activeUrl,
                positionMs = current.playerState.positionMs,
                durationMs = current.playerState.durationMs,
                isPlaying = current.playerState.isPlaying,
                subtitleId = current.activeSubtitle?.id,
                subtitleOffsetMs = current.subtitleOffsetMs
            ),
            targetDeviceId = current.config.tvDeviceId
        )
    }

    private fun persistWatchProgress() {
        val current = _uiState.value
        val title = current.selectedTitle ?: return
        val episode = current.selectedEpisode
        viewModelScope.launch {
            runCatching {
                api.updateWatchHistory(
                    WatchProgressUpdate(
                        titleId = title.id,
                        title = title.title,
                        type = title.type,
                        season = episode?.season,
                        episode = episode?.episode,
                        positionMs = current.playerState.positionMs,
                        durationMs = current.playerState.durationMs,
                        subtitleOffsetMs = current.subtitleOffsetMs,
                        subtitleId = current.activeSubtitle?.id
                    )
                )
            }
        }
    }

    override fun onCleared() {
        persistWatchProgress()
        wsClient.disconnect()
        playerEngine.release()
        super.onCleared()
    }

    class Factory(
        private val api: MediaApiClient,
        private val wsClient: MediaWsClient,
        private val playerEngine: MediaPlayerEngine
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return MediaViewModel(api, wsClient, playerEngine) as T
        }
    }
}
