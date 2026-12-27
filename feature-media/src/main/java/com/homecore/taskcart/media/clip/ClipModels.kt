package com.homecore.taskcart.media.clip

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

enum class ClipExportStage {
    IDLE,
    PREPARING,
    ENCODING,
    DOWNLOADING,
    SAVING,
    COMPLETED,
    FAILED
}

data class ClipExportState(
    val stage: ClipExportStage = ClipExportStage.IDLE,
    val progressFraction: Float = 0f,
    val statusText: String = "",
    val jobId: String? = null,
    val savedUriString: String? = null,
    val savedFileName: String? = null,
    val savedSizeBytes: Long = 0L,
    val burnedSubtitles: Boolean = false,
    val subtitleWarning: String? = null,
    val errorMessage: String? = null
) {
    val isBusy: Boolean
        get() = stage == ClipExportStage.PREPARING ||
            stage == ClipExportStage.ENCODING ||
            stage == ClipExportStage.DOWNLOADING ||
            stage == ClipExportStage.SAVING
}

data class SavedClipResult(
    val uriString: String,
    val fileName: String,
    val sizeBytes: Long,
    val warning: String? = null
)

data class ClipExportRequestParams(
    val sourceUrl: String,
    val isHttp: Boolean,
    val selection: ClipSelection,
    val audioIndex: Int,
    val title: String?,
    val season: Int?,
    val episode: Int?,
    val burnSubtitles: Boolean,
    val embeddedSubIndex: Int?,
    val subtitleUrl: String?,
    val subtitleOffsetMs: Long?,
    val subtitleLabel: String?,
    val fallbackFileName: String
)

@Serializable
data class CreateClipApiRequest(
    val url: String,
    @SerialName("start_ms") val startMs: Long,
    @SerialName("end_ms") val endMs: Long,
    @SerialName("audio_index") val audioIndex: Int? = null,
    val title: String? = null,
    val season: Int? = null,
    val episode: Int? = null,
    @SerialName("burn_subtitles") val burnSubtitles: Boolean? = null,
    @SerialName("subtitle_url") val subtitleUrl: String? = null,
    @SerialName("subtitle_offset_ms") val subtitleOffsetMs: Long? = null,
    @SerialName("embedded_sub_index") val embeddedSubIndex: Int? = null,
    @SerialName("max_height") val maxHeight: Int? = null
)

@Serializable
data class ClipJobStatusResponse(
    @SerialName("job_id") val jobId: String = "",
    val status: String = "",
    @SerialName("progress_pct") val progressPct: Int = 0,
    val stage: String = "",
    val filename: String = "",
    @SerialName("size_bytes") val sizeBytes: Long = 0L,
    @SerialName("burned_subtitles") val burnedSubtitles: Boolean = false,
    @SerialName("subtitle_warning") val subtitleWarning: String? = null,
    val error: String? = null
)
