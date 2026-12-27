package com.homecore.tv

import com.homecore.taskcart.media.data.ControlCommandPayload
import com.homecore.taskcart.media.data.HandoffRequestPayload
import com.homecore.taskcart.media.data.MediaDeviceInfo
import com.homecore.taskcart.media.data.MediaEpisode
import com.homecore.taskcart.media.data.MediaRecommendationShelf
import com.homecore.taskcart.media.data.MediaStream
import com.homecore.taskcart.media.data.MediaSubtitle
import com.homecore.taskcart.media.data.MediaTitleDetail
import com.homecore.taskcart.media.data.MediaTitleSummary
import com.homecore.taskcart.media.data.PlaybackStatePayload
import com.homecore.taskcart.media.data.WatchHistoryEntry
import com.homecore.taskcart.media.player.MpvOptions
import com.homecore.taskcart.media.player.PlayerSnapshot

enum class TvTab(val label: String) {
    HOME("Início"),
    SEARCH("Buscar"),
    MOVIES("Filmes"),
    SERIES("Séries"),
    CAST("Cast & TV"),
    SETTINGS("Ajustes")
}

enum class TvWsStatus(val label: String) {
    CONNECTED("Conectado"),
    CONNECTING("Conectando"),
    OFFLINE("Offline")
}

fun resolveWsStatus(connected: Boolean, connecting: Boolean): TvWsStatus = when {
    connected -> TvWsStatus.CONNECTED
    connecting -> TvWsStatus.CONNECTING
    else -> TvWsStatus.OFFLINE
}

enum class TvScreen {
    BROWSE,
    DETAIL,
    PLAYER
}

enum class TvPlayerDrawer {
    NONE,
    AUDIO,
    SUBTITLES,
    SOURCES
}

data class TvActiveMedia(
    val imdbId: String,
    val mediaType: String = "movie",
    val title: String = "",
    val season: Int? = null,
    val episode: Int? = null,
    val episodeTitle: String? = null,
    val streamUrl: String = "",
    val streamLabel: String? = null,
    val posterUrl: String? = null,
    val backdropUrl: String? = null
)

data class TvUiState(
    val activeTab: TvTab = TvTab.HOME,
    val screen: TvScreen = TvScreen.BROWSE,
    val previousScreen: TvScreen = TvScreen.BROWSE,
    val isLoadingHome: Boolean = false,
    val isLoadingDetail: Boolean = false,
    val isLoadingStreams: Boolean = false,
    val isSearching: Boolean = false,
    val isSyncingSub: Boolean = false,
    val isLoadingDevices: Boolean = false,
    val isRemovingHistory: Boolean = false,
    val errorMessage: String? = null,
    val infoMessage: String? = null,
    val wsConnected: Boolean = false,
    val wsConnecting: Boolean = true,
    val devices: List<MediaDeviceInfo> = emptyList(),
    val config: TvConfig = TvConfig(),
    val continueWatching: List<WatchHistoryEntry> = emptyList(),
    val recommendations: List<MediaRecommendationShelf> = emptyList(),
    val moviesCatalog: List<MediaTitleSummary> = emptyList(),
    val seriesCatalog: List<MediaTitleSummary> = emptyList(),
    val catalogFilterGenre: String? = null,
    val searchQuery: String = "",
    val searchTypeFilter: String? = null,
    val searchResults: List<MediaTitleSummary> = emptyList(),
    val selectedTitle: MediaTitleDetail? = null,
    val selectedSeason: Int = 1,
    val selectedEpisode: MediaEpisode? = null,
    val streams: List<MediaStream> = emptyList(),
    val showSourcesDialog: Boolean = false,
    val subtitles: List<MediaSubtitle> = emptyList(),
    val activeSubtitle: MediaSubtitle? = null,
    val activeSubtitleLang: String? = null,
    val subtitleOffsetMs: Long = 0L,
    val userSelectedSub: Boolean = false,
    val activeMedia: TvActiveMedia? = null,
    val playerState: PlayerSnapshot = PlayerSnapshot(),
    val playerDrawer: TvPlayerDrawer = TvPlayerDrawer.NONE,
    val hudVisible: Boolean = true,
    val hudInteractionTick: Long = 0L,
    val seekFlashText: String? = null
)

sealed interface TvRemoteAction {
    data object Play : TvRemoteAction
    data object Pause : TvRemoteAction
    data object TogglePlayPause : TvRemoteAction
    data class SeekTo(val positionMs: Long) : TvRemoteAction
    data class SeekBy(val deltaMs: Long) : TvRemoteAction
    data class SetAudio(val trackIndex: Int?, val lang: String?) : TvRemoteAction
    data class SetSubtitle(val trackIndex: Int?, val lang: String?) : TvRemoteAction
    data class SetSubtitleOffset(val offsetMs: Long) : TvRemoteAction
    data object NextEpisode : TvRemoteAction
    data object Stop : TvRemoteAction
    data object Ignored : TvRemoteAction
}

fun buildChromecastMpvOptions(): MpvOptions = MpvOptions(
    vo = "gpu",
    hwdec = "mediacodec",
    keepOpen = true,
    cacheSecs = 20
)

fun normalizeTvLang(raw: String?): String {
    val clean = raw.orEmpty().trim().lowercase()
    return when {
        clean.isBlank() -> ""
        clean == "off" || clean == "none" || clean == "no" -> "off"
        clean == "por" || clean == "pob" || clean == "pb" ||
            clean.startsWith("pt") || clean.contains("portug") -> "pt"
        clean == "eng" || clean.startsWith("en") ||
            clean.contains("english") || clean.contains("ingl") -> "en"
        clean == "spa" || clean.startsWith("es") || clean.contains("span") -> "es"
        else -> clean.take(2)
    }
}

fun isTargetedToThisTv(target: String?, myDeviceId: String): Boolean {
    if (target.isNullOrBlank()) return true
    val clean = target.trim()
    return clean.equals("tv", ignoreCase = true) ||
        clean.equals(myDeviceId, ignoreCase = true)
}

fun shouldAcceptHandoffForTv(request: HandoffRequestPayload, myDeviceId: String): Boolean {
    val url = request.streamUrl.ifBlank { request.url.orEmpty() }
    if (url.isBlank()) return false
    return isTargetedToThisTv(request.target, myDeviceId)
}

fun parseRemoteControlAction(cmd: ControlCommandPayload): TvRemoteAction {
    val name = cmd.command.trim().lowercase()
    return when (name) {
        "play" -> TvRemoteAction.Play
        "pause" -> TvRemoteAction.Pause
        "toggle", "play_pause", "playpause" -> TvRemoteAction.TogglePlayPause
        "seek" -> cmd.positionMs?.let { TvRemoteAction.SeekTo(it.coerceAtLeast(0L)) } ?: TvRemoteAction.Ignored
        "seek_by", "seek_rel" -> cmd.deltaMs?.let { TvRemoteAction.SeekBy(it) } ?: TvRemoteAction.Ignored
        "set_audio", "audio" -> TvRemoteAction.SetAudio(
            trackIndex = cmd.track ?: cmd.index ?: cmd.value,
            lang = cmd.lang?.takeIf { it.isNotBlank() }
        )
        "set_subtitle", "subtitle", "sub" -> TvRemoteAction.SetSubtitle(
            trackIndex = cmd.track ?: cmd.index ?: cmd.value,
            lang = cmd.lang?.takeIf { it.isNotBlank() }
        )
        "set_offset", "subtitle_offset", "sub_delay" ->
            (cmd.subtitleOffsetMs ?: cmd.value?.toLong())?.let { TvRemoteAction.SetSubtitleOffset(it) } ?: TvRemoteAction.Ignored
        "next_episode", "next" -> TvRemoteAction.NextEpisode
        "stop", "exit" -> TvRemoteAction.Stop
        else -> TvRemoteAction.Ignored
    }
}

fun clearPlaybackUiState(state: TvUiState): TvUiState {
    val returnScreen = if (state.previousScreen == TvScreen.PLAYER) {
        if (state.selectedTitle != null) TvScreen.DETAIL else TvScreen.BROWSE
    } else {
        state.previousScreen
    }
    return state.copy(
        screen = returnScreen,
        activeMedia = null,
        activeSubtitle = null,
        activeSubtitleLang = null,
        subtitleOffsetMs = 0L,
        userSelectedSub = false,
        isSyncingSub = false,
        playerDrawer = TvPlayerDrawer.NONE,
        hudVisible = true,
        seekFlashText = null,
        playerState = state.playerState.copy(
            activeUrl = null,
            activeSubtitleUrl = null,
            isPlaying = false,
            isBuffering = false,
            positionMs = 0L,
            durationMs = 0L,
            audioTracks = emptyList(),
            selectedAudioTrackId = null,
            embeddedSubTracks = emptyList(),
            activeEmbeddedSubId = null,
            eofReached = false
        )
    )
}

fun buildIdlePlaybackState(): PlaybackStatePayload = PlaybackStatePayload(
    titleId = "",
    imdbId = "",
    title = "",
    type = "movie",
    mediaType = "movie",
    season = null,
    episode = null,
    streamUrl = null,
    positionMs = 0L,
    durationMs = 0L,
    isPlaying = false,
    paused = true,
    subtitleOffsetMs = 0L,
    audioLang = null,
    subtitleLang = null
)

private fun parseResolutionTier(quality: String?, title: String, name: String?): Int {
    val raw = "${quality.orEmpty()} $title ${name.orEmpty()}".lowercase()
    return when {
        Regex("\\b(2160p|4k|uhd)\\b").containsMatchIn(raw) -> 2160
        Regex("\\b(1440p|2k|qhd)\\b").containsMatchIn(raw) -> 1440
        Regex("\\b(1080p|fhd|full\\s?hd)\\b").containsMatchIn(raw) -> 1080
        Regex("\\b(720p|hd)\\b").containsMatchIn(raw) -> 720
        Regex("\\b(480p|576p|sd)\\b").containsMatchIn(raw) -> 480
        else -> 0
    }
}

private fun isHeavyCodecForChromecast(quality: String?, title: String, name: String?): Boolean {
    val raw = "${quality.orEmpty()} $title ${name.orEmpty()}".lowercase()
    return Regex("\\b(av1|bdremux|truehd|dts[-._\\s]?(?:hd|ma|x))\\b").containsMatchIn(raw)
}

fun rankStreamsForTv(
    streams: List<MediaStream>,
    preferredTier: Int = 1080
): List<MediaStream> {
    val order = listOf(preferredTier, 2160, 1440, 1080, 720, 480).distinct()
    return streams.sortedWith(
        compareByDescending<MediaStream> { it.cached == true || !it.url.isNullOrBlank() }
            .thenBy { s -> if (isHeavyCodecForChromecast(s.quality, s.title, s.name)) 1 else 0 }
            .thenBy { s ->
                val tier = parseResolutionTier(s.quality, s.title, s.name)
                val idx = order.indexOf(tier)
                if (idx >= 0) idx else order.size + 1
            }
            .thenByDescending { it.seeders ?: 0 }
    )
}

fun formatTvTime(positionMs: Long): String {
    val totalSeconds = (positionMs / 1000L).coerceAtLeast(0L)
    val hours = totalSeconds / 3600L
    val minutes = (totalSeconds % 3600L) / 60L
    val seconds = totalSeconds % 60L
    return if (hours > 0L) {
        "%d:%02d:%02d".format(hours, minutes, seconds)
    } else {
        "%02d:%02d".format(minutes, seconds)
    }
}

fun formatOffsetLabel(offsetMs: Long): String {
    val prefix = if (offsetMs > 0L) "+" else ""
    return "${prefix}${offsetMs}ms"
}
