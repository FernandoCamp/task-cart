package com.homecore.taskcart.media.download

import android.media.MediaCodecList
import android.os.Build
import com.homecore.taskcart.media.data.MediaStream
import com.homecore.taskcart.media.ui.parseStreamResolutionTier

/**
 * Hardware video decode capabilities of the current Android device.
 */
data class DeviceCodecCapabilities(
    val modelName: String = "Dispositivo",
    val supportsAv1Hw: Boolean = false,
    val supportsHevcHw: Boolean = true,
    val supportsVp9Hw: Boolean = true,
    val supportsAvcHw: Boolean = true,
    val preferredMaxResolution: Int = 1080
) {
    val ruleSummary: String
        get() {
            val codecs = buildList {
                if (supportsAv1Hw) add("AV1")
                if (supportsHevcHw) add("H.265")
                if (supportsVp9Hw && !supportsAv1Hw && !supportsHevcHw) add("VP9")
                if (isEmpty()) add("H.264")
            }.joinToString(" → ")
            return "$codecs • ${preferredMaxResolution}p • Menor tamanho"
        }
}

enum class DownloadVideoCodec(val label: String) {
    AV1("AV1"),
    HEVC("H.265"),
    VP9("VP9"),
    AVC("H.264"),
    UNKNOWN("Outro")
}

object DownloadCodecPolicy {

    @Volatile
    private var cachedCapabilities: DeviceCodecCapabilities? = null

    /**
     * Detects hardware video decoders on the current device (e.g., Galaxy S26 supports HW AV1 + HEVC).
     */
    fun detectDeviceCapabilities(): DeviceCodecCapabilities {
        cachedCapabilities?.let { return it }
        val detected = runCatching {
            val codecList = MediaCodecList(MediaCodecList.REGULAR_CODECS)
            var av1Hw = false
            var hevcHw = false
            var vp9Hw = false
            var avcHw = false
            for (info in codecList.codecInfos) {
                if (info.isEncoder) continue
                val isHw = info.isHardwareAccelerated && !info.isSoftwareOnly
                if (!isHw) continue
                for (mime in info.supportedTypes) {
                    when (mime.lowercase()) {
                        "video/av01" -> av1Hw = true
                        "video/hevc" -> hevcHw = true
                        "video/x-vnd.on2.vp9" -> vp9Hw = true
                        "video/avc" -> avcHw = true
                    }
                }
            }
            val model = listOfNotNull(
                Build.MANUFACTURER?.takeIf { it.isNotBlank() },
                Build.MODEL?.takeIf { it.isNotBlank() }
            ).joinToString(" ").ifBlank { "Android" }
            DeviceCodecCapabilities(
                modelName = model,
                supportsAv1Hw = av1Hw,
                supportsHevcHw = hevcHw,
                supportsVp9Hw = vp9Hw,
                supportsAvcHw = avcHw,
                preferredMaxResolution = 1080
            )
        }.getOrElse {
            DeviceCodecCapabilities(
                modelName = "Android",
                supportsAv1Hw = false,
                supportsHevcHw = true,
                supportsVp9Hw = true,
                supportsAvcHw = true,
                preferredMaxResolution = 1080
            )
        }
        cachedCapabilities = detected
        return detected
    }

    /**
     * Identifies the video codec from stream metadata/release name.
     */
    fun detectStreamCodec(stream: MediaStream): DownloadVideoCodec {
        val raw = "${stream.quality.orEmpty()} ${stream.title} ${stream.name.orEmpty()}".lowercase()
        return when {
            Regex("\\b(av1|av01)\\b").containsMatchIn(raw) -> DownloadVideoCodec.AV1
            Regex("\\b(hevc|h\\.?265|x265|10bit\\.hevc)\\b").containsMatchIn(raw) -> DownloadVideoCodec.HEVC
            Regex("\\b(vp9)\\b").containsMatchIn(raw) -> DownloadVideoCodec.VP9
            Regex("\\b(h\\.?264|x264|avc)\\b").containsMatchIn(raw) -> DownloadVideoCodec.AVC
            else -> DownloadVideoCodec.UNKNOWN
        }
    }

    /**
     * Parses a stream size string like `"1.45 GB"` or `"850 MB"` into gigabytes.
     */
    fun parseStreamSizeGb(sizeText: String?, title: String = "", name: String? = null): Double? {
        val candidates = listOfNotNull(sizeText, title, name)
        val regex = Regex("(\\d+(?:[.,]\\d+)?)\\s*(gb|gib|mb|mib)", RegexOption.IGNORE_CASE)
        for (raw in candidates) {
            val match = regex.find(raw) ?: continue
            val value = match.groupValues[1].replace(',', '.').toDoubleOrNull() ?: continue
            val unit = match.groupValues[2].lowercase()
            return if (unit.startsWith("m")) value / 1024.0 else value
        }
        return null
    }

    /**
     * Scores a stream for offline mobile download.
     *
     * Rules (optimized for modern mobile like Galaxy S26):
     * 1. Cached RD+ / direct URL streams are strongly preferred so downloads start instantly.
     * 2. Codec efficiency (hardware-accelerated on device): AV1 (+40) > H.265/HEVC (+35) > VP9 (+20) > H.264 (+5).
     *    Software-only AV1 on older devices is penalized (-20) so they pick H.265 instead.
     * 3. Resolution fit: 1080p (+30) > 720p (+22) > 1440p (+5) > 480p (-10) > 2160p/4K (-25).
     * 4. Lightweight file size bonus: smaller files get higher scores; huge remuxes (>15 GB) are penalized.
     */
    fun scoreStreamForDownload(
        stream: MediaStream,
        capabilities: DeviceCodecCapabilities
    ): Int {
        var score = 0
        val raw = "${stream.quality.orEmpty()} ${stream.title} ${stream.name.orEmpty()}".lowercase()

        // 1. Cached / directly downloadable
        if (stream.cached == true || !stream.url.isNullOrBlank()) {
            score += 200
        }

        // 2. Codec preference based on device HW capabilities
        val codec = detectStreamCodec(stream)
        score += when (codec) {
            DownloadVideoCodec.AV1 -> if (capabilities.supportsAv1Hw) 40 else -20
            DownloadVideoCodec.HEVC -> if (capabilities.supportsHevcHw) 35 else 5
            DownloadVideoCodec.VP9 -> if (capabilities.supportsVp9Hw) 20 else 0
            DownloadVideoCodec.AVC -> 5
            DownloadVideoCodec.UNKNOWN -> 0
        }

        // 3. Resolution preference for mobile screen
        val tier = parseStreamResolutionTier(stream.quality, stream.title, stream.name)
        score += when {
            tier == capabilities.preferredMaxResolution -> 30
            tier == 720 -> 22
            tier == 1440 -> 5
            tier == 2160 -> -25
            tier == 480 -> -10
            else -> 0
        }

        // 4. Lightweight file size bonus (avoid bloated remuxes on mobile storage)
        if (Regex("\\b(remux|bd50|bd25|iso)\\b").containsMatchIn(raw)) {
            score -= 30
        }
        val sizeGb = parseStreamSizeGb(stream.size, stream.title, stream.name)
        if (sizeGb != null) {
            score += when {
                sizeGb <= 2.5 -> 25
                sizeGb <= 4.5 -> 18
                sizeGb <= 8.0 -> 8
                sizeGb <= 15.0 -> -5
                else -> -20
            }
        }

        // 5. Avoid cam/ts/screener junk
        if (Regex("\\b(cam|hdcam|ts|telesync|tc|telecine|scr|dvdscr)\\b").containsMatchIn(raw)) {
            score -= 100
        }

        return score
    }

    /**
     * Ranks streams best-first for offline mobile download according to device capabilities.
     */
    fun rankStreamsForDownload(
        streams: List<MediaStream>,
        capabilities: DeviceCodecCapabilities = detectDeviceCapabilities()
    ): List<MediaStream> {
        return streams.sortedWith(
            compareByDescending<MediaStream> { scoreStreamForDownload(it, capabilities) }
                .thenBy { parseStreamSizeGb(it.size, it.title, it.name) ?: 999.0 }
                .thenByDescending { it.seeders ?: 0 }
        )
    }
}
