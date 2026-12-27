package com.homecore.taskcart.media.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MediaApiHelpersTest {

    @Test
    fun buildMediaStreamIdIsUniqueEvenForDuplicateHashOrNullHash() {
        val a = buildMediaStreamId("Torrentio", "abc123", 0, 0)
        val b = buildMediaStreamId("Torrentio", "abc123", 0, 1)
        val c = buildMediaStreamId("Torrentio", null, null, 2)
        val d = buildMediaStreamId("Torrentio", null, null, 3)

        assertNotEquals(a, b)
        assertNotEquals(c, d)
        assertEquals("Torrentio-abc123-0-0", a)
        assertEquals("Torrentio-direct-2-2", c)
    }

    @Test
    fun mergeMediaConfigWithLocalPreservesLocalOverridesAndClearing() {
        val remote = MediaConfig(
            preferredQuality = "1080p",
            preferredAudioLang = "original",
            preferredSubtitleLang = "pt-BR",
            autoPlayNext = true,
            subtitleAutoSync = true,
            tvDeviceId = "remote-tv"
        )
        val local = LocalMediaPreferencesData(
            preferredQuality = "4k",
            preferredAudioLang = "eng",
            autoPlayNext = false,
            hasTvDeviceId = true,
            tvDeviceId = "living-room-tv"
        )
        val merged = mergeMediaConfigWithLocal(remote, local)
        assertEquals("4k", merged.preferredQuality)
        assertEquals("eng", merged.preferredAudioLang)
        assertEquals(false, merged.autoPlayNext)
        assertEquals("living-room-tv", merged.tvDeviceId)
        assertEquals("pt-BR", merged.preferredSubtitleLang)

        val cleared = mergeMediaConfigWithLocal(
            remote,
            LocalMediaPreferencesData(hasTvDeviceId = true, tvDeviceId = null)
        )
        assertNull(cleared.tvDeviceId)
    }
}
