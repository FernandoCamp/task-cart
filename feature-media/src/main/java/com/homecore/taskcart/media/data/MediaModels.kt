package com.homecore.taskcart.media.data

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement

@Serializable
data class MediaTitleSummary(
    val id: String = "",
    @SerialName("imdb_id") val imdbId: String? = null,
    val type: String = "movie",
    val title: String = "",
    val year: Int? = null,
    val overview: String? = null,
    @SerialName("poster_url") val posterUrl: String? = null,
    @SerialName("backdrop_url") val backdropUrl: String? = null,
    val rating: Double? = null,
    val genres: List<String> = emptyList(),
    @SerialName("season_count") val seasonCount: Int? = null
)

@Serializable
data class MediaEpisode(
    val id: String = "",
    val season: Int = 1,
    val episode: Int = 1,
    val title: String = "",
    val overview: String? = null,
    @SerialName("thumbnail_url") val thumbnailUrl: String? = null,
    @SerialName("runtime_minutes") val runtimeMinutes: Int? = null,
    @SerialName("air_date") val airDate: String? = null
)

@Serializable
data class MediaTitleDetail(
    val id: String = "",
    @SerialName("imdb_id") val imdbId: String? = null,
    val type: String = "movie",
    val title: String = "",
    val year: Int? = null,
    val overview: String? = null,
    @SerialName("poster_url") val posterUrl: String? = null,
    @SerialName("backdrop_url") val backdropUrl: String? = null,
    val rating: Double? = null,
    val genres: List<String> = emptyList(),
    @SerialName("runtime_minutes") val runtimeMinutes: Int? = null,
    @SerialName("original_language") val originalLanguage: String? = null,
    val episodes: List<MediaEpisode> = emptyList()
)

@Serializable
data class MediaStream(
    val id: String = "",
    val title: String = "",
    val name: String? = null,
    val url: String? = null,
    @SerialName("info_hash") val infoHash: String? = null,
    @SerialName("file_idx") val fileIdx: Int? = null,
    val quality: String? = null,
    val size: String? = null,
    val seeders: Int? = null,
    val language: String? = null,
    val cached: Boolean? = null,
    val source: String? = null
)

@Serializable
data class ResolvedSubtitleBinding(
    val source: String = "",
    val lang: String = "",
    val label: String = "",
    @SerialName("stream_index") val streamIndex: Int? = null,
    val url: String = "",
    @SerialName("offset_ms") val offsetMs: Long = 0L,
    val scale: Double = 1.0,
    @SerialName("sync_status") val syncStatus: String = "ready",
    val confidence: Double? = null
)

@Serializable
data class MediaResolveRequest(
    @SerialName("stream_id") val streamId: String? = null,
    @SerialName("info_hash") val infoHash: String? = null,
    @SerialName("file_idx") val fileIdx: Int? = null,
    val url: String? = null,
    val title: String? = null,
    @SerialName("imdb_id") val imdbId: String? = null,
    @SerialName("media_type") val mediaType: String? = null,
    val season: Int? = null,
    val episode: Int? = null,
    @SerialName("position_seconds") val positionSeconds: Double? = null
)

@Serializable
data class MediaResolveResponse(
    val url: String = "",
    @SerialName("mime_type") val mimeType: String? = null,
    val filename: String? = null,
    val headers: Map<String, String> = emptyMap(),
    val subtitles: List<MediaSubtitle> = emptyList(),
    @SerialName("subtitle_binding") val subtitleBinding: ResolvedSubtitleBinding? = null
)

@Serializable
data class MediaSubtitle(
    val id: String = "",
    val lang: String = "pt-BR",
    val label: String? = null,
    val url: String = "",
    val format: String? = null,
    val source: String? = null,
    @SerialName("offset_ms") val offsetMs: Long = 0L,
    @SerialName("is_default") val isDefault: Boolean = false,
    @SerialName("is_hearing_impaired") val isHearingImpaired: Boolean = false,
    @SerialName("uploaded_at") val uploadedAt: String? = null,
    @SerialName("recency_rank") val recencyRank: Long? = null
)

@Serializable
data class SavedStreamInfo(
    val url: String? = null,
    val filename: String? = null,
    @SerialName("info_hash") val infoHash: String? = null,
    @SerialName("file_idx") val fileIdx: Int? = null,
    @SerialName("sub_url") val subUrl: String? = null,
    @SerialName("sub_lang") val subLang: String? = null,
    @SerialName("offset_ms") val offsetMs: Long = 0L
)

@Serializable
data class WatchHistoryEntry(
    val id: String = "",
    @SerialName("title_id") val titleId: String = "",
    val title: String = "",
    val type: String = "movie",
    @SerialName("poster_url") val posterUrl: String? = null,
    @SerialName("backdrop_url") val backdropUrl: String? = null,
    val season: Int? = null,
    val episode: Int? = null,
    @SerialName("episode_title") val episodeTitle: String? = null,
    @SerialName("position_ms") val positionMs: Long = 0L,
    @SerialName("duration_ms") val durationMs: Long = 0L,
    @SerialName("subtitle_offset_ms") val subtitleOffsetMs: Long = 0L,
    @SerialName("subtitle_id") val subtitleId: String? = null,
    val completed: Boolean = false,
    @SerialName("user_rating") val userRating: Int? = null,
    @SerialName("last_stream_info") val lastStreamInfo: SavedStreamInfo? = null,
    @SerialName("updated_at") val updatedAt: String? = null
)

@Serializable
data class MediaRecommendationShelf(
    val id: String = "",
    val title: String = "",
    val subtitle: String? = null,
    val items: List<MediaTitleSummary> = emptyList()
)

@Serializable
data class MediaTasteProfile(
    @SerialName("rated_count") val ratedCount: Int = 0,
    @SerialName("watched_count") val watchedCount: Int = 0,
    @SerialName("top_genres") val topGenres: List<String> = emptyList(),
    @SerialName("avoided_genres") val avoidedGenres: List<String> = emptyList()
)

@Serializable
data class MediaRecommendationsResponse(
    val shelves: List<MediaRecommendationShelf> = emptyList(),
    val profile: MediaTasteProfile = MediaTasteProfile(),
    @SerialName("catalog_count") val catalogCount: Int = 0,
    val synced: Int = 0
)

@Serializable
data class WatchProgressUpdate(
    @SerialName("title_id") val titleId: String,
    val title: String? = null,
    val type: String = "movie",
    val season: Int? = null,
    val episode: Int? = null,
    @SerialName("position_ms") val positionMs: Long,
    @SerialName("duration_ms") val durationMs: Long,
    val completed: Boolean? = null,
    @SerialName("subtitle_offset_ms") val subtitleOffsetMs: Long = 0L,
    @SerialName("subtitle_id") val subtitleId: String? = null,
    @SerialName("last_stream_info") val lastStreamInfo: SavedStreamInfo? = null
)

@Serializable
data class MediaConfig(
    @SerialName("preferred_quality") val preferredQuality: String = "1080p",
    @SerialName("preferred_audio_lang") val preferredAudioLang: String = "original",
    @SerialName("preferred_subtitle_lang") val preferredSubtitleLang: String = "en",
    @SerialName("auto_play_next") val autoPlayNext: Boolean = true,
    @SerialName("debrid_provider") val debridProvider: String = "",
    @SerialName("debrid_configured") val debridConfigured: Boolean = false,
    @SerialName("subtitle_auto_sync") val subtitleAutoSync: Boolean = true,
    @SerialName("tv_device_id") val tvDeviceId: String? = null,
    @SerialName("extra") val extra: Map<String, JsonElement> = emptyMap()
)

@Serializable
data class MediaConfigPatch(
    @SerialName("preferred_quality") val preferredQuality: String? = null,
    @SerialName("preferred_audio_lang") val preferredAudioLang: String? = null,
    @SerialName("preferred_subtitle_lang") val preferredSubtitleLang: String? = null,
    @SerialName("auto_play_next") val autoPlayNext: Boolean? = null,
    @SerialName("subtitle_auto_sync") val subtitleAutoSync: Boolean? = null,
    @SerialName("tv_device_id") val tvDeviceId: String? = null
)

@Serializable
data class MediaWsEnvelope(
    val type: String,
    @SerialName("device_id") val deviceId: String? = null,
    @SerialName("target_device_id") val targetDeviceId: String? = null,
    val role: String? = null,
    val payload: JsonElement? = null,
    val timestamp: Long? = null
)

@Serializable
data class PlaybackStatePayload(
    @SerialName("title_id") val titleId: String = "",
    @SerialName("imdb_id") val imdbId: String = titleId,
    val title: String = "",
    val type: String = "movie",
    @SerialName("media_type") val mediaType: String = type,
    val season: Int? = null,
    val episode: Int? = null,
    @SerialName("stream_url") val streamUrl: String? = null,
    @SerialName("position_ms") val positionMs: Long = 0L,
    @SerialName("duration_ms") val durationMs: Long = 0L,
    @SerialName("is_playing") val isPlaying: Boolean = false,
    val paused: Boolean = !isPlaying,
    @SerialName("subtitle_id") val subtitleId: String? = null,
    @SerialName("subtitle_offset_ms") val subtitleOffsetMs: Long = 0L,
    @SerialName("audio_lang") val audioLang: String? = null,
    @SerialName("subtitle_lang") val subtitleLang: String? = null
)

@Serializable
data class ControlCommandPayload(
    val command: String,
    val target: String = "tv",
    @SerialName("position_ms") val positionMs: Long? = null,
    @SerialName("delta_ms") val deltaMs: Long? = null,
    val volume: Int? = null,
    @SerialName("subtitle_offset_ms") val subtitleOffsetMs: Long? = null,
    @SerialName("subtitle_id") val subtitleId: String? = null,
    val track: Int? = null,
    val index: Int? = null,
    val value: Int? = null,
    val lang: String? = null,
    val codec: String? = null
)

@Serializable
data class HandoffRequestPayload(
    val target: String = "tv",
    @SerialName("title_id") val titleId: String = "",
    @SerialName("imdb_id") val imdbId: String? = null,
    val title: String = "",
    val type: String = "movie",
    @SerialName("media_type") val mediaType: String? = null,
    val season: Int? = null,
    val episode: Int? = null,
    @SerialName("stream_url") val streamUrl: String = "",
    val url: String? = null,
    @SerialName("position_ms") val positionMs: Long = 0L,
    @SerialName("subtitle_id") val subtitleId: String? = null,
    @SerialName("subtitle_url") val subtitleUrl: String? = null,
    @SerialName("subtitle_lang") val subtitleLang: String? = null,
    @SerialName("subtitle_offset_ms") val subtitleOffsetMs: Long = 0L,
    @SerialName("subtitle_manual") val subtitleManual: Boolean = false,
    @SerialName("audio_lang") val audioLang: String? = null
)

@Serializable
data class SubtitleSyncResultPayload(
    @SerialName("subtitle_id") val subtitleId: String? = null,
    @SerialName("imdb_id") val imdbId: String? = null,
    val season: Int? = null,
    val episode: Int? = null,
    val target: String? = null,
    @SerialName("offset_ms") val offsetMs: Long = 0L,
    val scale: Double? = null,
    val confidence: Double? = null,
    val applied: Boolean? = null,
    val method: String? = null,
    val error: String? = null,
    val status: String? = null
)

@Serializable
data class SubtitleSwitchPayload(
    val target: String = "tv",
    @SerialName("subtitle_id") val subtitleId: String = "",
    val url: String? = null,
    val lang: String? = null,
    @SerialName("offset_ms") val offsetMs: Long = 0L
)

data class MediaHandoffAck(
    val ok: Boolean = true,
    val tvConnected: Boolean = false,
    val dispatched: String = ""
)

data class MediaDeviceInfo(
    val deviceId: String,
    val role: String,
    val playback: PlaybackStatePayload? = null
)

data class MediaProbeResult(
    val durationMs: Long = 0L,
    val videoCodec: String? = null,
    val audioTracks: List<com.homecore.taskcart.media.player.AudioTrackInfo> = emptyList(),
    val subtitleTracks: List<com.homecore.taskcart.media.player.SubtitleTrackInfo> = emptyList(),
    val defaultSubtitle: ResolvedSubtitleBinding? = null
)

@Serializable
data class MediaSubtitleSyncRequest(
    @SerialName("imdb_id") val imdbId: String,
    val season: Int? = null,
    val episode: Int? = null,
    val lang: String,
    @SerialName("audio_url") val audioUrl: String,
    @SerialName("subtitle_url") val subtitleUrl: String,
    @SerialName("audio_index") val audioIndex: Int? = null,
    @SerialName("duration_seconds") val durationSeconds: Double? = null,
    @SerialName("position_seconds") val positionSeconds: Double? = null,
    @SerialName("device_id") val deviceId: String? = null
)
