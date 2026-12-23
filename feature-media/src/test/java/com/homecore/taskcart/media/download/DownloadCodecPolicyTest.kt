package com.homecore.taskcart.media.download

import com.homecore.taskcart.media.data.MediaStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DownloadCodecPolicyTest {

    private val s26Caps = DeviceCodecCapabilities(
        modelName = "Samsung Galaxy S26",
        supportsAv1Hw = true,
        supportsHevcHw = true,
        supportsVp9Hw = true,
        supportsAvcHw = true,
        preferredMaxResolution = 1080
    )

    private val legacyCaps = DeviceCodecCapabilities(
        modelName = "Older Phone",
        supportsAv1Hw = false,
        supportsHevcHw = true,
        supportsVp9Hw = true,
        supportsAvcHw = true,
        preferredMaxResolution = 1080
    )

    @Test
    fun `s26 prefers lightweight AV1 1080p over H265 H264 and 4K remux`() {
        val streams = listOf(
            MediaStream(id = "remux", title = "Movie.2025.2160p.UHD.BluRay.REMUX.HEVC", size = "48.0 GB", cached = true),
            MediaStream(id = "h264", title = "Movie.2025.1080p.WEB-DL.x264", size = "6.2 GB", cached = true),
            MediaStream(id = "hevc", title = "Movie.2025.1080p.WEB-DL.H265", size = "2.1 GB", cached = true),
            MediaStream(id = "av1", title = "Movie.2025.1080p.WEB-DL.AV1.10bit", size = "1.4 GB", cached = true)
        )
        val ranked = DownloadCodecPolicy.rankStreamsForDownload(streams, s26Caps)
        assertEquals(listOf("av1", "hevc", "h264", "remux"), ranked.map { it.id })
    }

    @Test
    fun `older device without hw AV1 prefers H265 over AV1`() {
        val streams = listOf(
            MediaStream(id = "av1", title = "Movie.2025.1080p.WEB-DL.AV1", size = "1.4 GB", cached = true),
            MediaStream(id = "hevc", title = "Movie.2025.1080p.WEB-DL.x265", size = "2.0 GB", cached = true)
        )
        val ranked = DownloadCodecPolicy.rankStreamsForDownload(streams, legacyCaps)
        assertEquals("hevc", ranked.first().id)
    }

    @Test
    fun `smaller H265 wins tie over much larger H265`() {
        val streams = listOf(
            MediaStream(id = "heavy", title = "Movie.2025.1080p.BluRay.HEVC", size = "12.5 GB", cached = true),
            MediaStream(id = "light", title = "Movie.2025.1080p.WEB-DL.HEVC", size = "1.9 GB", cached = true)
        )
        val ranked = DownloadCodecPolicy.rankStreamsForDownload(streams, s26Caps)
        assertEquals("light", ranked.first().id)
    }

    @Test
    fun `parseStreamSizeGb handles GB and MB`() {
        val gb = DownloadCodecPolicy.parseStreamSizeGb("2.35 GB")
        val mb = DownloadCodecPolicy.parseStreamSizeGb("512 MB")
        assertTrue(gb != null && gb in 2.34..2.36)
        assertTrue(mb != null && mb in 0.49..0.51)
    }

    @Test
    fun `cached stream always ranks ahead of uncached`() {
        val streams = listOf(
            MediaStream(id = "uncached", title = "Movie.2025.1080p.AV1", size = "1.2 GB", cached = false, url = null),
            MediaStream(id = "cached", title = "Movie.2025.1080p.x264", size = "3.5 GB", cached = true, url = "https://rd/video.mkv")
        )
        val ranked = DownloadCodecPolicy.rankStreamsForDownload(streams, s26Caps)
        assertEquals("cached", ranked.first().id)
    }
}
