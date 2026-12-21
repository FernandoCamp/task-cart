package com.homecore.taskcart.media.ui

import com.homecore.taskcart.media.data.MediaEpisode
import com.homecore.taskcart.media.data.MediaTitleDetail
import com.homecore.taskcart.media.data.PlaybackStatePayload
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaBrowsingPlaybackSeparationTest {

    @Test
    fun resolveDetailActiveSeasonFallsBackWhenPreferredSeasonIsOutOfRangeOrNull() {
        val twoSeasons = listOf(1, 2)
        val outOfRangeEp = MediaEpisode(id = "tt2560140:4:5", season = 4, episode = 5, title = "Ep 5")
        val validEp = MediaEpisode(id = "tt0409591:2:3", season = 2, episode = 3, title = "Ep 3")

        assertEquals(1, resolveDetailActiveSeason(twoSeasons, null))
        assertEquals(1, resolveDetailActiveSeason(twoSeasons, outOfRangeEp))
        assertEquals(2, resolveDetailActiveSeason(twoSeasons, validEp))
        assertEquals(4, resolveDetailActiveSeason(emptyList(), outOfRangeEp))
        assertEquals(1, resolveDetailActiveSeason(emptyList(), null))
    }

    @Test
    fun castHeartbeatMatchesActivePlaybackAndIgnoresBrowsingTitle() {
        val aot = MediaTitleDetail(id = "tt2560140", title = "Attack on Titan", type = "series")
        val aotEp = MediaEpisode(id = "tt2560140:4:5", season = 4, episode = 5, title = "Declaration of War")
        val naruto = MediaTitleDetail(id = "tt0409591", title = "Naruto", type = "series")
        val narutoEp = MediaEpisode(id = "tt0409591:1:1", season = 1, episode = 1, title = "Enter")

        val state = MediaUiState(
            screen = MediaScreen.DETAIL,
            isCastRemoteMode = true,
            selectedTitle = aot,
            selectedEpisode = aotEp,
            browsingTitle = naruto,
            browsingEpisode = narutoEp
        )

        val sameTvHeartbeat = PlaybackStatePayload(
            titleId = "tt2560140",
            title = "Attack on Titan",
            type = "series",
            season = 4,
            episode = 5,
            streamUrl = "https://example.com/aot.mkv",
            isPlaying = true
        )
        assertFalse(shouldSyncCastPlaybackMetadata(state, sameTvHeartbeat))

        val changedEpisodeHeartbeat = sameTvHeartbeat.copy(episode = 6)
        assertTrue(shouldSyncCastPlaybackMetadata(state, changedEpisodeHeartbeat))

        val changedTitleHeartbeat = sameTvHeartbeat.copy(titleId = "tt0944947", season = 1, episode = 1)
        assertTrue(shouldSyncCastPlaybackMetadata(state, changedTitleHeartbeat))
    }
}
