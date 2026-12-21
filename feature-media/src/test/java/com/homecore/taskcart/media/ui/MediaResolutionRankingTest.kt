package com.homecore.taskcart.media.ui

import com.homecore.taskcart.media.data.MediaStream
import com.homecore.taskcart.media.data.MediaSubtitle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaResolutionRankingTest {

    @Test
    fun castToTvPrefers4kHevcOver1080pAnd4kAv1() {
        val streams = listOf(
            MediaStream(id = "1080", title = "Movie 1080p H264", quality = "1080p · H264", cached = true, seeders = 100),
            MediaStream(id = "4k-av1", title = "Movie 2160p AV1 Opus", quality = "2160p · AV1", cached = true, seeders = 80),
            MediaStream(id = "4k-hevc", title = "Movie 2160p HDR HEVC", quality = "2160p · HDR · HEVC", cached = true, seeders = 20)
        )

        val forTv = rankStreamsForTarget(streams, targetTier = 2160, preferTvCompatibleCodecs = true)
        assertEquals(listOf("4k-hevc", "4k-av1", "1080"), forTv.map { it.id })

        val forPhone = rankStreamsForTarget(streams, targetTier = 1080, preferTvCompatibleCodecs = false)
        assertEquals("1080", forPhone.first().id)
    }

    @Test
    fun castFallsBackGracefullyWhenNo4kExists() {
        val streams = listOf(
            MediaStream(id = "720", title = "Ep 720p H264", quality = "720p", cached = true),
            MediaStream(id = "1080-av1", title = "Ep 1080p AV1 Opus", quality = "1080p · AV1", cached = true),
            MediaStream(id = "1080-hevc", title = "Ep 1080p HEVC", quality = "1080p · HEVC", cached = true)
        )

        val forTv = rankStreamsForTarget(streams, targetTier = 2160, preferTvCompatibleCodecs = true)
        assertEquals(listOf("1080-hevc", "1080-av1", "720"), forTv.map { it.id })
    }

    @Test
    fun scoreSubtitleCompatRanksReleaseNamedSubtitleAboveGenericLabel() {
        val generic = MediaSubtitle(
            id = "9774386",
            lang = "eng",
            label = "1-en.srt",
            url = "https://subs.example/1-en.srt",
            source = "stremio"
        )
        val releaseNamed = MediaSubtitle(
            id = "9775920",
            lang = "eng",
            label = "Attack.on.Titan.Final.Season.Part.3.Second.Half.WEBRip.NF.en.srt",
            url = "https://subs.example/nf-en.srt",
            source = "stremio"
        )
        val videoName = "[GbR] Shingeki no Kyojin - The Final Season Part 3 - 02 [2160p H.265].mkv"

        assertTrue(scoreSubtitleCompat(releaseNamed, videoName) > scoreSubtitleCompat(generic, videoName))
    }
}
