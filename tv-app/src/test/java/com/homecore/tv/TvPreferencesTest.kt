package com.homecore.tv

import org.junit.Assert.assertEquals
import org.junit.Test

class TvPreferencesTest {

    @Test
    fun normalizeServerUrlHandlesMissingSchemeAndTrailingSlash() {
        assertEquals("http://192.168.0.56:8090", normalizeServerUrl("http://192.168.0.56:8090/"))
        assertEquals("http://192.168.0.56:8090", normalizeServerUrl("192.168.0.56:8090/"))
        assertEquals("https://kazooie.tplinkdns.com", normalizeServerUrl("https://kazooie.tplinkdns.com/"))
        assertEquals("http://192.168.0.56:8090", normalizeServerUrl("   "))
    }

    @Test
    fun resolveTvConfigFallsBackToDefaultsWhenUnset() {
        val cfg = resolveTvConfig(
            storedUrl = null,
            storedToken = "",
            storedDeviceId = "  ",
            storedAudio = null,
            storedSub = null,
            storedAutoPlay = null,
            defaultUrl = "http://192.168.0.56:8090/",
            defaultToken = "placeholder-build-token"
        )
        assertEquals("http://192.168.0.56:8090", cfg.serverUrl)
        assertEquals("placeholder-build-token", cfg.tvToken)
        assertEquals("chromecast-tv-lan", cfg.deviceId)
        assertEquals("original", cfg.preferredAudioLang)
        assertEquals("pt-BR", cfg.preferredSubtitleLang)
        assertEquals(1.0f, cfg.subtitleScale, 0.001f)
        assertEquals(true, cfg.autoPlayNext)
    }

    @Test
    fun resolveTvConfigPrefersUserOverridesOverDefaults() {
        val cfg = resolveTvConfig(
            storedUrl = "http://192.168.0.99:8090",
            storedToken = "user-override",
            storedDeviceId = "sala-chromecast",
            storedAudio = "pt-BR",
            storedSub = "en",
            storedSubtitleScale = 1.25f,
            storedAutoPlay = false,
            defaultUrl = "http://192.168.0.56:8090",
            defaultToken = "default-token"
        )
        assertEquals("http://192.168.0.99:8090", cfg.serverUrl)
        assertEquals("user-override", cfg.tvToken)
        assertEquals("sala-chromecast", cfg.deviceId)
        assertEquals("pt-BR", cfg.preferredAudioLang)
        assertEquals("en", cfg.preferredSubtitleLang)
        assertEquals(1.25f, cfg.subtitleScale, 0.001f)
        assertEquals(false, cfg.autoPlayNext)
    }

    @Test
    fun normalizeSubtitleScaleClampsBoundsAndHandlesNonFinite() {
        assertEquals(0.85f, normalizeSubtitleScale(0.85f), 0.001f)
        assertEquals(1.0f, normalizeSubtitleScale(1.0f), 0.001f)
        assertEquals(1.25f, normalizeSubtitleScale(1.25f), 0.001f)
        assertEquals(0.6f, normalizeSubtitleScale(0.2f), 0.001f)
        assertEquals(2.0f, normalizeSubtitleScale(3.5f), 0.001f)
        assertEquals(1.0f, normalizeSubtitleScale(Float.NaN), 0.001f)
    }

    @Test
    fun tokenStatusLabelNeverLeaksTokenContents() {
        assertEquals("Ausente", tokenStatusLabel(""))
        assertEquals("Ausente", tokenStatusLabel("   "))
        assertEquals("Configurado", tokenStatusLabel("super-secret-value"))
    }

    @Test
    fun mergeProvisioningExtrasOverridesOnlyProvidedFields() {
        val base = TvConfig(
            serverUrl = "http://192.168.0.56:8090",
            tvToken = "initial",
            deviceId = "chromecast-tv-lan"
        )
        val merged = mergeProvisioningExtras(
            current = base,
            extraUrl = "192.168.0.70:8090/",
            extraToken = null,
            extraDeviceId = "tv-quarto"
        )
        assertEquals("http://192.168.0.70:8090", merged.serverUrl)
        assertEquals("initial", merged.tvToken)
        assertEquals("tv-quarto", merged.deviceId)
    }
}
