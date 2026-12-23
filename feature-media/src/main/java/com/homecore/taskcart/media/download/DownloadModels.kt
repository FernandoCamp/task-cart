package com.homecore.taskcart.media.download

import kotlinx.serialization.Serializable

@Serializable
enum class DownloadStatus {
    QUEUED,
    DOWNLOADING,
    PAUSED,
    COMPLETED,
    FAILED,
    CANCELLED
}

@Serializable
data class DownloadItem(
    val id: String,
    val titleId: String,
    val title: String,
    val mediaType: String = "movie",
    val season: Int? = null,
    val episode: Int? = null,
    val episodeTitle: String? = null,
    val posterUrl: String? = null,
    val backdropUrl: String? = null,
    val streamTitle: String = "",
    val streamUrl: String = "",
    val codec: String? = null,
    val resolution: String? = null,
    val expectedBytes: Long = 0L,
    val downloadedBytes: Long = 0L,
    val localVideoPath: String = "",
    val localSubtitlePath: String? = null,
    val subtitleLang: String? = null,
    val subtitleLabel: String? = null,
    val status: DownloadStatus = DownloadStatus.QUEUED,
    val errorMessage: String? = null,
    val queueOrder: Long = 0L,
    val speedBytesPerSec: Long = 0L,
    val createdAtMs: Long = System.currentTimeMillis(),
    val completedAtMs: Long? = null
) {
    val isActive: Boolean
        get() = status == DownloadStatus.DOWNLOADING || status == DownloadStatus.QUEUED

    val progressFraction: Float
        get() = when {
            status == DownloadStatus.COMPLETED -> 1f
            expectedBytes > 0L -> (downloadedBytes.toFloat() / expectedBytes.toFloat()).coerceIn(0f, 1f)
            else -> 0f
        }

    val progressPercent: Int
        get() = (progressFraction * 100f).toInt().coerceIn(0, 100)

    val displayEpisodeTag: String?
        get() = if (season != null && episode != null) "T${season}:E${episode}" else null
}

fun buildDownloadId(titleId: String, season: Int? = null, episode: Int? = null): String {
    val s = season?.takeIf { it > 0 } ?: 0
    val e = episode?.takeIf { it > 0 } ?: 0
    return "${titleId.trim()}:$s:$e"
}
