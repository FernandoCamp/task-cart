package com.homecore.taskcart.media.data

import android.content.Context
import com.homecore.taskcart.media.MediaAuthProvider
import com.homecore.taskcart.media.clip.ClipJobStatusResponse
import com.homecore.taskcart.media.clip.ClipStorageHelper
import com.homecore.taskcart.media.clip.CreateClipApiRequest
import com.homecore.taskcart.media.clip.SavedClipResult
import com.homecore.taskcart.media.player.AudioTrackInfo
import com.homecore.taskcart.media.player.SubtitleTrackInfo
import java.io.IOException
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.decodeFromJsonElement
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

class MediaApiException(
    val statusCode: Int,
    override val message: String
) : IOException(message)

internal fun buildMediaStreamId(
    indexer: String,
    infoHash: String?,
    fileIdx: Int?,
    idx: Int
): String = "$indexer-${infoHash ?: "direct"}-${fileIdx ?: idx}-$idx"

internal data class LocalMediaPreferencesData(
    val preferredQuality: String? = null,
    val preferredAudioLang: String? = null,
    val autoPlayNext: Boolean? = null,
    val hasTvDeviceId: Boolean = false,
    val tvDeviceId: String? = null
)

internal fun mergeMediaConfigWithLocal(
    remote: MediaConfig,
    local: LocalMediaPreferencesData
): MediaConfig = remote.copy(
    preferredQuality = local.preferredQuality ?: remote.preferredQuality,
    preferredAudioLang = local.preferredAudioLang ?: remote.preferredAudioLang,
    autoPlayNext = local.autoPlayNext ?: remote.autoPlayNext,
    tvDeviceId = if (local.hasTvDeviceId) local.tvDeviceId else remote.tvDeviceId
)

class MediaLocalPreferences(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    internal fun read(): LocalMediaPreferencesData = LocalMediaPreferencesData(
        preferredQuality = prefs.getString(KEY_QUALITY, null),
        preferredAudioLang = prefs.getString(KEY_AUDIO_LANG, null),
        autoPlayNext = if (prefs.contains(KEY_AUTO_PLAY_NEXT)) prefs.getBoolean(KEY_AUTO_PLAY_NEXT, true) else null,
        hasTvDeviceId = prefs.contains(KEY_TV_DEVICE_ID),
        tvDeviceId = prefs.getString(KEY_TV_DEVICE_ID, null)?.takeIf { it.isNotBlank() }
    )

    fun savePatch(patch: MediaConfigPatch) {
        val editor = prefs.edit()
        patch.preferredQuality?.let { editor.putString(KEY_QUALITY, it) }
        patch.preferredAudioLang?.let { editor.putString(KEY_AUDIO_LANG, it) }
        patch.autoPlayNext?.let { editor.putBoolean(KEY_AUTO_PLAY_NEXT, it) }
        // tvDeviceId is nullable; callers pass explicit value when saving settings.
        editor.putString(KEY_TV_DEVICE_ID, patch.tvDeviceId?.trim().orEmpty())
        editor.apply()
    }

    fun mergeInto(remote: MediaConfig): MediaConfig = mergeMediaConfigWithLocal(remote, read())

    companion object {
        private const val PREFS_NAME = "homecore_media_prefs"
        private const val KEY_QUALITY = "preferred_quality"
        private const val KEY_AUDIO_LANG = "preferred_audio_lang"
        private const val KEY_AUTO_PLAY_NEXT = "auto_play_next"
        private const val KEY_TV_DEVICE_ID = "tv_device_id"
    }
}

@Serializable
private data class BackendContinueItem(
    @SerialName("imdb_id") val imdbId: String = "",
    val title: String = "",
    @SerialName("media_type") val mediaType: String = "movie",
    @SerialName("poster_url") val posterUrl: String? = null,
    @SerialName("backdrop_url") val backdropUrl: String? = null,
    val season: Int = 0,
    val episode: Int = 0,
    @SerialName("position_seconds") val positionSeconds: Long = 0L,
    @SerialName("duration_seconds") val durationSeconds: Long = 0L,
    @SerialName("user_rating") val userRating: Int? = null,
    @SerialName("last_stream_info") val lastStreamInfo: SavedStreamInfo? = null,
    @SerialName("updated_at") val updatedAt: String? = null
)

@Serializable
private data class BackendRatingUpsert(
    @SerialName("imdb_id") val imdbId: String,
    val rating: Int
)

@Serializable
private data class BackendRatingItem(
    @SerialName("imdb_id") val imdbId: String = "",
    val rating: Int = 0
)

@Serializable
private data class BackendRecommendationShelf(
    val id: String = "",
    val title: String = "",
    val subtitle: String? = null,
    val items: List<BackendTitleItem> = emptyList()
)

@Serializable
private data class BackendRecommendationsResponse(
    val shelves: List<BackendRecommendationShelf> = emptyList(),
    val profile: MediaTasteProfile = MediaTasteProfile(),
    @SerialName("catalog_count") val catalogCount: Int = 0,
    val synced: Int = 0
)

@Serializable
private data class BackendHistoryUpsert(
    @SerialName("imdb_id") val imdbId: String,
    @SerialName("media_type") val mediaType: String,
    val season: Int,
    val episode: Int,
    @SerialName("position_seconds") val positionSeconds: Int,
    @SerialName("duration_seconds") val durationSeconds: Int,
    val completed: Boolean? = null,
    @SerialName("last_stream_info") val lastStreamInfo: SavedStreamInfo? = null
)

@Serializable
private data class BackendEpisodeItem(
    @SerialName("imdb_id") val imdbId: String? = null,
    val season: Int = 1,
    val episode: Int = 1,
    val title: String? = null,
    val overview: String? = null,
    @SerialName("still_url") val stillUrl: String? = null,
    @SerialName("thumbnail_url") val thumbnailUrl: String? = null,
    @SerialName("runtime_minutes") val runtimeMinutes: Int? = null,
    @SerialName("air_date") val airDate: String? = null
)

@Serializable
private data class BackendTitleItem(
    @SerialName("imdb_id") val imdbId: String = "",
    @SerialName("media_type") val mediaType: String = "movie",
    val title: String = "",
    val year: Int? = null,
    val overview: String? = null,
    @SerialName("poster_url") val posterUrl: String? = null,
    @SerialName("backdrop_url") val backdropUrl: String? = null,
    val rating: Double? = null,
    val genres: List<String> = emptyList(),
    @SerialName("runtime_minutes") val runtimeMinutes: Int? = null,
    @SerialName("original_language") val originalLanguage: String? = null,
    val episodes: List<BackendEpisodeItem> = emptyList()
)

@Serializable
private data class BackendParsedRelease(
    val resolution: String? = null,
    val hdr: String? = null,
    val codec: String? = null,
    @SerialName("size_gb") val sizeGb: Double? = null
)

@Serializable
private data class BackendStreamItem(
    val indexer: String = "",
    val title: String = "",
    @SerialName("raw_name") val rawName: String = "",
    @SerialName("info_hash") val infoHash: String? = null,
    val url: String? = null,
    val seeders: Int? = null,
    @SerialName("file_idx") val fileIdx: Int? = null,
    val parsed: BackendParsedRelease? = null,
    val score: Int = 0,
    @SerialName("cached_rd") val cachedRd: Boolean = false
)

@Serializable
private data class BackendSubtitleItem(
    val id: String = "",
    val lang: String = "pt-BR",
    val url: String = "",
    val source: String? = null,
    val label: String? = null,
    @SerialName("is_hearing_impaired") val isHearingImpaired: Boolean = false,
    @SerialName("uploaded_at") val uploadedAt: String? = null,
    @SerialName("recency_rank") val recencyRank: Long? = null
)

@Serializable
private data class BackendProbeAudioTrack(
    val index: Int = 0,
    @SerialName("stream_index") val streamIndex: Int = 0,
    val codec: String = "",
    val channels: Int? = null,
    val language: String = "und",
    val title: String = ""
)

@Serializable
private data class BackendProbeSubtitleTrack(
    @SerialName("stream_index") val streamIndex: Int = 0,
    val codec: String = "",
    val language: String = "und",
    val title: String = ""
)

@Serializable
private data class BackendProbeResponse(
    @SerialName("video_codec") val videoCodec: String? = null,
    @SerialName("duration_sec") val durationSec: Double? = null,
    @SerialName("audio_tracks") val audioTracks: List<BackendProbeAudioTrack> = emptyList(),
    @SerialName("subtitle_tracks") val subtitleTracks: List<BackendProbeSubtitleTrack> = emptyList(),
    @SerialName("default_subtitle") val defaultSubtitle: ResolvedSubtitleBinding? = null
)

@Serializable
private data class BackendDispatchEnvelope<T>(
    val type: String,
    @SerialName("device_id") val deviceId: String,
    @SerialName("target_device_id") val targetDeviceId: String? = null,
    val role: String = "mobile",
    val payload: T
)

@Serializable
private data class BackendHandoffAck(
    val ok: Boolean = true,
    @SerialName("tv_connected") val tvConnected: Boolean = false,
    val dispatched: String = ""
)

@Serializable
data class TelemetryEventPayload(
    val source: String = "android",
    val level: String = "info",
    val category: String,
    val event: String,
    @SerialName("ts_ms") val tsMs: Long? = null,
    @SerialName("device_id") val deviceId: String? = null,
    @SerialName("session_id") val sessionId: String? = null,
    @SerialName("app_version") val appVersion: String? = null,
    @SerialName("imdb_id") val imdbId: String? = null,
    @SerialName("value_ms") val valueMs: Double? = null,
    val message: String? = null,
    val context: JsonObject = JsonObject(emptyMap())
)

@Serializable
private data class TelemetryBatchPayload(
    val events: List<TelemetryEventPayload>
)

@Serializable
private data class BackendTvKeyRequest(
    val key: String
)

class MediaApiClient(
    private val authProvider: MediaAuthProvider,
    val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .build(),
    val json: Json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        explicitNulls = false
    }
) {
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    suspend fun getContinueWatching(): List<WatchHistoryEntry> = withContext(Dispatchers.IO) {
        val body = execute(
            path = "/api/media/continue",
            method = "GET",
            queryParams = mapOf("limit" to "20")
        )
        decodeList<BackendContinueItem>(body, "items").map { item ->
            WatchHistoryEntry(
                id = "${item.imdbId}:${item.season}:${item.episode}",
                titleId = item.imdbId,
                title = item.title,
                type = item.mediaType,
                posterUrl = item.posterUrl,
                backdropUrl = item.backdropUrl,
                season = item.season.takeIf { it > 0 },
                episode = item.episode.takeIf { it > 0 },
                positionMs = item.positionSeconds * 1000L,
                durationMs = item.durationSeconds * 1000L,
                lastStreamInfo = item.lastStreamInfo,
                updatedAt = item.updatedAt
            )
        }
    }

    suspend fun getWatchedHistory(): List<WatchHistoryEntry> = withContext(Dispatchers.IO) {
        val body = execute(
            path = "/api/media/watched",
            method = "GET",
            queryParams = mapOf("limit" to "30")
        )
        decodeList<BackendContinueItem>(body, "items").map { item ->
            WatchHistoryEntry(
                id = "${item.imdbId}:${item.season}:${item.episode}",
                titleId = item.imdbId,
                title = item.title,
                type = item.mediaType,
                posterUrl = item.posterUrl,
                backdropUrl = item.backdropUrl,
                season = item.season.takeIf { it > 0 },
                episode = item.episode.takeIf { it > 0 },
                positionMs = (if (item.durationSeconds > 0L) item.durationSeconds else item.positionSeconds) * 1000L,
                durationMs = item.durationSeconds * 1000L,
                completed = true,
                userRating = item.userRating,
                lastStreamInfo = item.lastStreamInfo,
                updatedAt = item.updatedAt
            )
        }
    }

    suspend fun getRatings(): Map<String, Int> = withContext(Dispatchers.IO) {
        val body = execute(path = "/api/media/ratings", method = "GET")
        decodeList<BackendRatingItem>(body, "items")
            .filter { it.imdbId.isNotBlank() && it.rating in 1..5 }
            .associate { it.imdbId to it.rating }
    }

    suspend fun rateTitle(titleId: String, rating: Int) = withContext(Dispatchers.IO) {
        val payload = json.encodeToString(
            BackendRatingUpsert(
                imdbId = titleId.trim(),
                rating = rating.coerceIn(1, 5)
            )
        )
        execute(path = "/api/media/ratings", method = "PUT", bodyJson = payload)
    }

    suspend fun deleteRating(titleId: String) = withContext(Dispatchers.IO) {
        val clean = titleId.trim()
        require(clean.isNotBlank()) { "titleId obrigatório" }
        execute(path = "/api/media/ratings/$clean", method = "DELETE")
    }

    suspend fun getRecommendations(limit: Int = 12): MediaRecommendationsResponse = withContext(Dispatchers.IO) {
        val body = execute(
            path = "/api/media/recommendations",
            method = "GET",
            queryParams = mapOf("limit" to limit.toString())
        )
        parseRecommendations(body)
    }

    suspend fun syncRecommendationsMetadata(): MediaRecommendationsResponse = withContext(Dispatchers.IO) {
        val body = execute(
            path = "/api/media/recommendations/sync",
            method = "POST",
            bodyJson = "{}"
        )
        parseRecommendations(body)
    }

    suspend fun postTelemetryEvents(events: List<TelemetryEventPayload>) = withContext(Dispatchers.IO) {
        if (events.isEmpty()) return@withContext
        val payload = json.encodeToString(TelemetryBatchPayload(events.take(50)))
        execute(
            path = "/api/media/telemetry",
            method = "POST",
            bodyJson = payload
        )
    }

    suspend fun sendTvKey(key: String) = withContext(Dispatchers.IO) {
        val payload = json.encodeToString(BackendTvKeyRequest(key = key.trim().uppercase()))
        execute(
            path = "/api/tv/key",
            method = "POST",
            bodyJson = payload
        )
    }

    private fun parseRecommendations(body: String): MediaRecommendationsResponse {
        val parsed = json.decodeFromString<BackendRecommendationsResponse>(body)
        return MediaRecommendationsResponse(
            shelves = parsed.shelves.map { sh ->
                MediaRecommendationShelf(
                    id = sh.id,
                    title = sh.title,
                    subtitle = sh.subtitle,
                    items = sh.items.map(::toSummary)
                )
            },
            profile = parsed.profile,
            catalogCount = parsed.catalogCount,
            synced = parsed.synced
        )
    }

    suspend fun updateWatchHistory(update: WatchProgressUpdate) = withContext(Dispatchers.IO) {
        val payload = json.encodeToString(
            BackendHistoryUpsert(
                imdbId = update.titleId,
                mediaType = update.type,
                season = update.season ?: 0,
                episode = update.episode ?: 0,
                positionSeconds = (update.positionMs / 1000L).toInt(),
                durationSeconds = (update.durationMs / 1000L).toInt(),
                completed = update.completed,
                lastStreamInfo = update.lastStreamInfo
            )
        )
        execute(path = "/api/media/history", method = "PUT", bodyJson = payload)
    }

    suspend fun deleteWatchHistory(titleId: String) = withContext(Dispatchers.IO) {
        val clean = titleId.trim()
        require(clean.isNotBlank()) { "titleId obrigatório" }
        execute(path = "/api/media/history/$clean", method = "DELETE")
    }

    suspend fun getCatalog(query: String? = null, type: String? = null): List<MediaTitleSummary> =
        withContext(Dispatchers.IO) {
            val trimmed = query?.trim().orEmpty()
            val params = buildMap {
                if (trimmed.isNotBlank()) put("q", trimmed)
                put("limit", "30")
                if (!type.isNullOrBlank()) put("type", type.trim())
            }
            val body = execute(path = "/api/media/search", method = "GET", queryParams = params)
            decodeList<BackendTitleItem>(body, "items").map(::toSummary)
        }

    suspend fun searchTitles(query: String, type: String? = null): List<MediaTitleSummary> =
        withContext(Dispatchers.IO) {
            val trimmed = query.trim()
            if (trimmed.isBlank()) return@withContext emptyList()
            val params = buildMap {
                put("q", trimmed)
                put("limit", "24")
                if (!type.isNullOrBlank()) put("type", type.trim())
            }
            val body = execute(
                path = "/api/media/search",
                method = "GET",
                queryParams = params
            )
            decodeList<BackendTitleItem>(body, "items").map(::toSummary)
        }

    suspend fun getTitleDetail(titleId: String): MediaTitleDetail = withContext(Dispatchers.IO) {
        val body = execute(path = "/api/media/titles/$titleId", method = "GET")
        val item = json.decodeFromString<BackendTitleItem>(body)
        MediaTitleDetail(
            id = item.imdbId,
            imdbId = item.imdbId,
            type = item.mediaType,
            title = item.title,
            year = item.year,
            overview = item.overview,
            posterUrl = item.posterUrl,
            backdropUrl = item.backdropUrl,
            rating = item.rating,
            genres = item.genres,
            runtimeMinutes = item.runtimeMinutes,
            originalLanguage = item.originalLanguage,
            episodes = item.episodes.map { ep ->
                MediaEpisode(
                    id = "${item.imdbId}:${ep.season}:${ep.episode}",
                    season = ep.season,
                    episode = ep.episode,
                    title = ep.title?.takeIf { it.isNotBlank() } ?: "Episódio ${ep.episode}",
                    overview = ep.overview,
                    thumbnailUrl = ep.thumbnailUrl ?: ep.stillUrl,
                    runtimeMinutes = ep.runtimeMinutes,
                    airDate = ep.airDate
                )
            }
        )
    }

    suspend fun getStreams(
        titleId: String,
        season: Int? = null,
        episode: Int? = null,
        mediaType: String? = null
    ): List<MediaStream> = withContext(Dispatchers.IO) {
        val isSeries = mediaType.equals("series", ignoreCase = true) || (season != null && season > 0)
        val params = buildMap {
            put("imdb_id", titleId)
            if (isSeries) {
                put("type", "series")
                put("season", (season?.takeIf { it > 0 } ?: 1).toString())
                put("episode", (episode?.takeIf { it > 0 } ?: 1).toString())
            } else {
                put("type", "movie")
            }
        }
        val body = execute(
            path = "/api/media/streams",
            method = "GET",
            queryParams = params
        )
        decodeList<BackendStreamItem>(body, "streams").mapIndexed { idx, s ->
            val qualityParts = listOfNotNull(s.parsed?.resolution, s.parsed?.hdr, s.parsed?.codec)
            MediaStream(
                id = buildMediaStreamId(s.indexer, s.infoHash, s.fileIdx, idx),
                title = s.title.ifBlank { s.rawName },
                name = s.rawName.ifBlank { s.indexer },
                url = s.url,
                infoHash = s.infoHash,
                fileIdx = s.fileIdx,
                quality = qualityParts.joinToString(" · ").ifBlank { null },
                size = s.parsed?.sizeGb?.let { String.format(Locale.US, "%.2f GB", it) },
                seeders = s.seeders,
                cached = s.cachedRd || !s.url.isNullOrBlank(),
                source = s.indexer
            )
        }
    }

    suspend fun resolveDirectStreamUrl(url: String): String = withContext(Dispatchers.IO) {
        if (url.isBlank() || !url.contains("torrentio.strem.fun")) return@withContext url
        runCatching {
            val clientNoFollow = httpClient.newBuilder()
                .followRedirects(false)
                .followSslRedirects(false)
                .build()
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", "Mozilla/5.0 (Linux; Android 15) HomeCoreMedia/1.0")
                .header("Range", "bytes=0-0")
                .get()
                .build()
            clientNoFollow.newCall(req).execute().use { resp ->
                val loc = resp.header("Location")
                if (resp.isRedirect && !loc.isNullOrBlank()) loc else url
            }
        }.getOrDefault(url)
    }

    suspend fun downloadSubtitleToCache(cacheDir: java.io.File, url: String): String? = withContext(Dispatchers.IO) {
        if (url.isBlank()) return@withContext null
        if (!url.startsWith("http://") && !url.startsWith("https://")) return@withContext url
        runCatching {
            val subsDir = java.io.File(cacheDir, "subs").apply { mkdirs() }
            val key = url.hashCode().toUInt().toString(16)
            val pathLower = url.substringBefore('?').substringBefore('#').lowercase()
            val urlExt = when {
                pathLower.endsWith(".ass") -> "ass"
                pathLower.endsWith(".ssa") -> "ssa"
                pathLower.endsWith(".vtt") -> "vtt"
                else -> "srt"
            }
            val existing = listOf(urlExt, "ass", "ssa", "vtt", "srt")
                .distinct()
                .map { ext -> java.io.File(subsDir, "sub_$key.$ext") }
                .firstOrNull { it.exists() && it.length() > 64L }
            if (existing != null) return@withContext existing.absolutePath
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", "Mozilla/5.0 (Linux; Android 15) HomeCoreMedia/1.0")
                .get()
                .build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@withContext null
                val bytes = resp.body?.bytes() ?: return@withContext null
                if (bytes.size < 32) return@withContext null
                val preview = String(bytes, 0, minOf(bytes.size, 600), Charsets.UTF_8).lowercase()
                if (preview.contains("allsubs.org")) return@withContext null
                val fullText = String(bytes, Charsets.UTF_8)
                val cueCount = fullText.split("-->").size - 1
                val isAss = fullText.contains("Dialogue:", ignoreCase = false) ||
                    preview.contains("[script info]")
                if (cueCount < 1 && !isAss) return@withContext null
                val finalExt = if (isAss && urlExt == "srt") "ass" else urlExt
                val dest = java.io.File(subsDir, "sub_$key.$finalExt")
                dest.writeBytes(bytes)
                dest.absolutePath
            }
        }.getOrNull()
    }

    suspend fun resolveStream(request: MediaResolveRequest): MediaResolveResponse =
        withContext(Dispatchers.IO) {
            if (!request.url.isNullOrBlank() && request.infoHash.isNullOrBlank()) {
                return@withContext MediaResolveResponse(url = request.url, filename = request.title)
            }
            val payload = json.encodeToString(request)
            val body = execute(path = "/api/media/resolve", method = "POST", bodyJson = payload)
            json.decodeFromString<MediaResolveResponse>(body)
        }

    suspend fun getSubtitles(
        titleId: String,
        season: Int? = null,
        episode: Int? = null,
        lang: String? = null,
        mediaType: String? = null
    ): List<MediaSubtitle> = withContext(Dispatchers.IO) {
        val isSeries = mediaType.equals("series", ignoreCase = true) || (season != null && season > 0)
        val params = buildMap {
            put("imdb_id", titleId)
            if (isSeries) {
                put("type", "series")
                put("season", (season?.takeIf { it > 0 } ?: 1).toString())
                put("episode", (episode?.takeIf { it > 0 } ?: 1).toString())
            } else {
                put("type", "movie")
            }
            // Omit lang filter so both English & Portuguese are returned for clean grouping.
        }
        val body = execute(
            path = "/api/media/subtitles",
            method = "GET",
            queryParams = params
        )
        decodeList<BackendSubtitleItem>(body, "subtitles").map { s ->
            MediaSubtitle(
                id = s.id,
                lang = s.lang,
                label = s.label ?: "${s.lang} · ${s.source.orEmpty()}",
                url = s.url,
                source = s.source,
                isHearingImpaired = s.isHearingImpaired,
                uploadedAt = s.uploadedAt,
                recencyRank = s.recencyRank
            )
        }
    }

    private var cachedAudioSyncJson: JsonObject = JsonObject(emptyMap())

    suspend fun getConfig(): MediaConfig = withContext(Dispatchers.IO) {
        val body = execute(path = "/api/media/config", method = "GET")
        parseBackendConfig(body)
    }

    suspend fun patchConfig(patch: MediaConfigPatch): MediaConfig = withContext(Dispatchers.IO) {
        val merged = cachedAudioSyncJson.toMutableMap()
        patch.preferredSubtitleLang?.takeIf { it.isNotBlank() }?.let { pref ->
            merged["default_subtitle_lang"] = kotlinx.serialization.json.JsonPrimitive(pref)
            merged["fallback_subtitle_lang"] = kotlinx.serialization.json.JsonPrimitive(if (pref.startsWith("pt")) "en" else "pt-BR")
        }
        patch.subtitleAutoSync?.let { auto ->
            merged["auto_select_subtitle"] = kotlinx.serialization.json.JsonPrimitive(auto)
        }
        val bodyObj = kotlinx.serialization.json.buildJsonObject {
            put("section", kotlinx.serialization.json.JsonPrimitive("audio_sync"))
            put("value", JsonObject(merged))
        }
        execute(path = "/api/media/config", method = "PATCH", bodyJson = json.encodeToString(bodyObj))
        getConfig()
    }

    suspend fun triggerSubtitleSync(request: MediaSubtitleSyncRequest) = withContext(Dispatchers.IO) {
        val payload = json.encodeToString(request)
        execute(path = "/api/media/subtitles/sync", method = "POST", bodyJson = payload)
    }

    suspend fun createClip(request: CreateClipApiRequest): ClipJobStatusResponse =
        withContext(Dispatchers.IO) {
            val payload = json.encodeToString(request)
            val body = execute(path = "/api/media/clip", method = "POST", bodyJson = payload)
            json.decodeFromString<ClipJobStatusResponse>(body)
        }

    suspend fun getClipStatus(jobId: String): ClipJobStatusResponse =
        withContext(Dispatchers.IO) {
            val clean = jobId.trim()
            require(clean.isNotBlank()) { "jobId obrigatório" }
            val body = execute(path = "/api/media/clip/$clean", method = "GET")
            json.decodeFromString<ClipJobStatusResponse>(body)
        }

    suspend fun cancelClip(jobId: String) = withContext(Dispatchers.IO) {
        val clean = jobId.trim()
        if (clean.isBlank()) return@withContext
        execute(path = "/api/media/clip/$clean", method = "DELETE")
    }

    suspend fun downloadClipToGallery(
        context: Context,
        jobId: String,
        fallbackFileName: String,
        onProgress: (bytesWritten: Long, totalBytes: Long) -> Unit = { _, _ -> }
    ): SavedClipResult = withContext(Dispatchers.IO) {
        val clean = jobId.trim()
        require(clean.isNotBlank()) { "jobId obrigatório" }
        val creds = authProvider.getCredentials()
        val baseUrl = creds.serverUrl.trimEnd('/')
        val url = "$baseUrl/api/media/clip/$clean/download".toHttpUrlOrNull()
            ?: throw MediaApiException(0, "URL do servidor inválida: $baseUrl")

        val requestBuilder = Request.Builder()
            .url(url)
            .header("Accept", "video/mp4")
            .get()
        creds.token?.takeIf { it.isNotBlank() }?.let { token ->
            requestBuilder.header("Authorization", "Bearer $token")
        }

        val downloadClient = httpClient.newBuilder()
            .readTimeout(120, TimeUnit.SECONDS)
            .build()

        downloadClient.newCall(requestBuilder.build()).execute().use { response ->
            val contentType = response.header("Content-Type").orEmpty()
            if (contentType.contains("text/html", ignoreCase = true)) {
                throw MediaApiException(response.code, "Resposta HTML inesperada ao baixar trecho")
            }
            if (!response.isSuccessful) {
                val errBody = response.body?.string().orEmpty().take(240)
                throw MediaApiException(
                    response.code,
                    errBody.ifBlank { "HTTP ${response.code} ao baixar trecho" }
                )
            }
            val body = response.body ?: throw MediaApiException(response.code, "Resposta de vídeo vazia")
            val expectedBytes = body.contentLength().coerceAtLeast(0L)
            ClipStorageHelper.saveStreamToGallery(
                context = context,
                fileName = fallbackFileName,
                expectedBytes = expectedBytes,
                inputStream = body.byteStream(),
                onProgress = onProgress,
                isCancelled = { !isActive }
            )
        }
    }

    suspend fun sendHandoffRequest(
        payload: HandoffRequestPayload,
        deviceId: String,
        targetDeviceId: String? = null
    ): MediaHandoffAck = withContext(Dispatchers.IO) {
        val body = execute(
            path = "/api/media/handoff",
            method = "POST",
            bodyJson = json.encodeToString(
                BackendDispatchEnvelope(
                    type = "handoff.request",
                    deviceId = deviceId,
                    targetDeviceId = targetDeviceId,
                    payload = payload
                )
            )
        )
        val parsed = runCatching { json.decodeFromString<BackendHandoffAck>(body) }
            .getOrDefault(BackendHandoffAck())
        MediaHandoffAck(ok = parsed.ok, tvConnected = parsed.tvConnected, dispatched = parsed.dispatched)
    }

    suspend fun sendControlCommand(
        payload: ControlCommandPayload,
        deviceId: String,
        targetDeviceId: String? = null
    ) = withContext(Dispatchers.IO) {
        execute(
            path = "/api/media/control",
            method = "POST",
            bodyJson = json.encodeToString(
                BackendDispatchEnvelope(
                    type = "control.cmd",
                    deviceId = deviceId,
                    targetDeviceId = targetDeviceId,
                    payload = payload
                )
            )
        )
    }

    suspend fun sendSubtitleSwitch(
        payload: SubtitleSwitchPayload,
        deviceId: String,
        targetDeviceId: String? = null
    ) = withContext(Dispatchers.IO) {
        execute(
            path = "/api/media/subtitles/switch",
            method = "POST",
            bodyJson = json.encodeToString(
                BackendDispatchEnvelope(
                    type = "subtitle.switch",
                    deviceId = deviceId,
                    targetDeviceId = targetDeviceId,
                    payload = payload
                )
            )
        )
    }

    suspend fun getDevices(): List<MediaDeviceInfo> = withContext(Dispatchers.IO) {
        val body = execute(path = "/api/media/devices", method = "GET")
        val root = runCatching { json.parseToJsonElement(body) as? JsonObject }.getOrNull()
        val arr = root?.get("devices") as? JsonArray ?: return@withContext emptyList()
        arr.mapNotNull { elem ->
            val obj = elem as? JsonObject ?: return@mapNotNull null
            val deviceId = obj.str("device_id") ?: return@mapNotNull null
            val role = obj.str("role") ?: "unknown"
            val playbackObj = obj["playback"] as? JsonObject
            MediaDeviceInfo(
                deviceId = deviceId,
                role = role,
                playback = playbackObj?.let(::parsePlaybackStateObject)
            )
        }
    }

    suspend fun probeStream(
        url: String,
        imdbId: String? = null,
        mediaType: String? = null,
        season: Int? = null,
        episode: Int? = null,
        positionSeconds: Double? = null
    ): MediaProbeResult = withContext(Dispatchers.IO) {
        val params = buildMap {
            put("url", url)
            if (!imdbId.isNullOrBlank()) put("imdb_id", imdbId)
            if (!mediaType.isNullOrBlank()) put("type", mediaType)
            if (season != null && season > 0) put("season", season.toString())
            if (episode != null && episode > 0) put("episode", episode.toString())
            if (positionSeconds != null && positionSeconds > 0.0) put("position_seconds", positionSeconds.toString())
        }
        val body = execute(
            path = "/api/media/probe",
            method = "GET",
            queryParams = params
        )
        val probe = json.decodeFromString<BackendProbeResponse>(body)
        MediaProbeResult(
            durationMs = ((probe.durationSec ?: 0.0) * 1000.0).toLong().coerceAtLeast(0L),
            videoCodec = probe.videoCodec,
            audioTracks = probe.audioTracks.map { a ->
                val detail = listOfNotNull(
                    a.title.takeIf { it.isNotBlank() },
                    a.codec.uppercase().takeIf { it.isNotBlank() },
                    a.channels?.let { "${it}ch" }
                ).joinToString(" · ")
                AudioTrackInfo(
                    id = a.index,
                    lang = a.language.takeIf { it.isNotBlank() },
                    title = detail.ifBlank { null },
                    selected = a.index == 0
                )
            },
            subtitleTracks = probe.subtitleTracks.mapIndexed { idx, s ->
                SubtitleTrackInfo(
                    id = idx,
                    lang = s.language.takeIf { it.isNotBlank() },
                    title = s.title.takeIf { it.isNotBlank() },
                    codec = s.codec.takeIf { it.isNotBlank() },
                    streamIndex = s.streamIndex
                )
            },
            defaultSubtitle = probe.defaultSubtitle
        )
    }

    private fun parseBackendConfig(raw: String): MediaConfig {
        val root = runCatching { json.parseToJsonElement(raw) as? JsonObject }.getOrNull()
        val audioSync = root?.get("audio_sync") as? JsonObject
        if (audioSync != null) {
            cachedAudioSyncJson = audioSync
        }
        val prefSub = (audioSync?.get("default_subtitle_lang") as? kotlinx.serialization.json.JsonPrimitive)?.content
            ?.takeIf { it.isNotBlank() } ?: "en"
        val autoSub = (audioSync?.get("auto_select_subtitle") as? kotlinx.serialization.json.JsonPrimitive)?.content
            ?.toBooleanStrictOrNull() ?: true
        val rd = root?.get("real_debrid") as? JsonObject
        val rdEnabled = (rd?.get("enabled") as? kotlinx.serialization.json.JsonPrimitive)?.content
            ?.toBooleanStrictOrNull() ?: false
        return MediaConfig(
            preferredAudioLang = "original",
            preferredSubtitleLang = prefSub,
            subtitleAutoSync = autoSub,
            debridConfigured = rdEnabled
        )
    }

    private fun toSummary(item: BackendTitleItem): MediaTitleSummary = MediaTitleSummary(
        id = item.imdbId,
        imdbId = item.imdbId,
        type = item.mediaType,
        title = item.title,
        year = item.year,
        overview = item.overview,
        posterUrl = item.posterUrl,
        backdropUrl = item.backdropUrl,
        rating = item.rating,
        genres = item.genres
    )

    private suspend fun execute(
        path: String,
        method: String,
        queryParams: Map<String, String> = emptyMap(),
        bodyJson: String? = null
    ): String {
        val creds = authProvider.getCredentials()
        val baseUrl = creds.serverUrl.trimEnd('/')
        val urlBuilder = "$baseUrl$path".toHttpUrlOrNull()?.newBuilder()
            ?: throw MediaApiException(0, "URL do servidor inválida: $baseUrl")
        queryParams.forEach { (k, v) -> urlBuilder.addQueryParameter(k, v) }

        val requestBuilder = Request.Builder()
            .url(urlBuilder.build())
            .header("Accept", "application/json")

        creds.token?.takeIf { it.isNotBlank() }?.let { token ->
            requestBuilder.header("Authorization", "Bearer $token")
        }

        val requestBody = bodyJson?.toRequestBody(jsonMediaType)
        when (method.uppercase()) {
            "GET" -> requestBuilder.get()
            "POST" -> requestBuilder.post(requestBody ?: "".toRequestBody(jsonMediaType))
            "PATCH" -> requestBuilder.patch(requestBody ?: "{}".toRequestBody(jsonMediaType))
            "PUT" -> requestBuilder.put(requestBody ?: "{}".toRequestBody(jsonMediaType))
            "DELETE" -> requestBuilder.delete(requestBody)
            else -> requestBuilder.method(method.uppercase(), requestBody)
        }

        httpClient.newCall(requestBuilder.build()).execute().use { response ->
            val rawBody = response.body?.string().orEmpty()
            val contentType = response.header("Content-Type").orEmpty()
            if (contentType.contains("text/html", ignoreCase = true) ||
                rawBody.trimStart().startsWith("<html", ignoreCase = true)
            ) {
                throw MediaApiException(
                    statusCode = response.code,
                    message = "Servidor respondeu HTML em $path (verifique se está usando http://192.168.0.56:8090 na LAN)"
                )
            }
            if (!response.isSuccessful) {
                throw MediaApiException(
                    statusCode = response.code,
                    message = rawBody.take(240).ifBlank { "HTTP ${response.code} em $path" }
                )
            }
            return rawBody
        }
    }

    private inline fun <reified T> decodeList(raw: String, vararg wrapperKeys: String): List<T> {
        if (raw.isBlank()) return emptyList()
        val element = json.parseToJsonElement(raw)
        return when (element) {
            is JsonArray -> json.decodeFromJsonElement<List<T>>(element)
            is JsonObject -> {
                val array = wrapperKeys.firstNotNullOfOrNull { key -> element[key] as? JsonArray }
                if (array != null) {
                    json.decodeFromJsonElement<List<T>>(array)
                } else {
                    emptyList()
                }
            }
            else -> emptyList()
        }
    }
}
