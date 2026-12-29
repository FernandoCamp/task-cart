package com.homecore.taskcart.media.ui

import com.homecore.taskcart.media.data.MediaStream
import com.homecore.taskcart.media.data.MediaSubtitle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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

    @Test
    fun isTvUnfriendlyStreamTextDetectsDts51AndAvoidsFalsePositives() {
        assertTrue(isTvUnfriendlyStreamText("2160p · HEVC", "Breaking Bad S05E01 2160p H265 DTS5.1_Marjenbo", null))
        assertTrue(isTvUnfriendlyStreamText("1080p", "The.Godfather.1080p.BluRay.DTS-HD.MA.TrueHD.5.1.mkv", null))
        assertTrue(isTvUnfriendlyStreamText("2160p", "Movie 2160p AV1", null))
        assertTrue(isTvUnfriendlyStreamText("1080p", "Show 1080p Opus", null))
        assertFalse(isTvUnfriendlyStreamText("2160p · HEVC", "Breaking Bad S05 (2160p WEBRip x265 HEVC 10bit AAC 5.1)", null))
        assertFalse(isTvUnfriendlyStreamText("1080p", "Credits Scene 1080p AAC 5.1", null))

        val streams = listOf(
            MediaStream(id = "dts", title = "Breaking Bad S05E01 2160p H265 DTS5.1_Marjenbo", quality = "2160p · HEVC", cached = true, seeders = 62),
            MediaStream(id = "aac", title = "Breaking Bad S05E01 2160p WEBRip x265 HEVC 10bit AAC 5.1", quality = "2160p · HEVC", cached = true, seeders = 19)
        )
        val ranked = rankStreamsForTarget(streams, targetTier = 2160, preferTvCompatibleCodecs = true)
        assertEquals(listOf("aac", "dts"), ranked.map { it.id })
    }

    @Test
    fun isTorrentioPlaceholderUrlDetectsDownloadingVideoOnly() {
        assertTrue(isTorrentioPlaceholderUrl("https://torrentio.strem.fun/videos/downloading_v3.mp4"))
        assertTrue(isTorrentioPlaceholderUrl("https://example.com/videos/not_cached.mp4"))
        assertFalse(isTorrentioPlaceholderUrl("https://43-4.download.real-debrid.com/d/3VADLXM4CFNZY/Breaking.Bad.S05E01.mkv"))
        assertFalse(isTorrentioPlaceholderUrl(null))
    }

    @Test
    fun parseStreamResolutionTierIgnoresTrackerFooter() {
        assertEquals(
            720,
            parseStreamResolutionTier(
                null,
                "Dexter Resurreccion [HDTV 720p][Cap.209]\n👤 64 💾 1.25 GB ⚙️ Wolfmax4k\n🇪🇸",
                "[RD+] Torrentio\n720p"
            )
        )
        assertEquals(
            1080,
            parseStreamResolutionTier(
                null,
                "Dexter Resurreccion [HDTV 1080p][Cap.209]\n👤 62 💾 3 GB ⚙️ Wolfmax4k\n🇪🇸",
                "[RD+] Torrentio\n1080p"
            )
        )
        assertEquals(
            2160,
            parseStreamResolutionTier(
                null,
                "Dexter Resurrection [4K 2160p][Cap.209]\n👤 32 💾 9.06 GB ⚙️ Wolfmax4k\n🇪🇸",
                "[RD+] Torrentio\n4k"
            )
        )
        assertEquals(
            1080,
            parseStreamResolutionTier(
                null,
                "Show.S01E01.1080p.WEB.mkv\n👤 10 💾 1.5 GB ⚙️ Super 4K Tracker",
                "[RD+] Torrentio\n1080p"
            )
        )
    }
}
