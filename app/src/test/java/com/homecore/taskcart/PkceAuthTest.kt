package com.homecore.taskcart

import com.homecore.taskcart.data.remote.PkceAuth
import com.homecore.taskcart.data.remote.PkceSession
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PkceAuthTest {

    @Test
    fun computeS256Challenge_matchesRfc7636Vector() {
        val verifier = "dBjftJeZ4CVP-mB92K27uhbUJU1p1r_wW1gFWFOEjXk"
        val expectedChallenge = "E9Melhoa2OwvFrEMTJguCHaoeK1t8URWbuGJSstw-cM"
        assertEquals(expectedChallenge, PkceAuth.computeS256Challenge(verifier))
    }

    @Test
    fun buildAuthStartUrl_andParseCallbackUri_roundTripCleanly() {
        val session = PkceSession(
            state = "state123",
            codeVerifier = "dBjftJeZ4CVP-mB92K27uhbUJU1p1r_wW1gFWFOEjXk",
            codeChallenge = "E9Melhoa2OwvFrEMTJguCHaoeK1t8URWbuGJSstw-cM",
            serverUrl = "https://kazooie.tplinkdns.com/"
        )
        val url = PkceAuth.buildAuthStartUrl(session)
        assertTrue(url.startsWith("https://kazooie.tplinkdns.com/api/taskcart/auth/start?"))
        assertTrue(url.contains("code_challenge=E9Melhoa2OwvFrEMTJguCHaoeK1t8URWbuGJSstw-cM"))
        assertTrue(url.contains("code_challenge_method=S256"))
        assertTrue(url.contains("state=state123"))
        assertTrue(url.contains("redirect_uri=taskcart%3A%2F%2Fauth%2Fcallback"))

        val parsed = PkceAuth.parseCallbackUri("taskcart://auth/callback?code=code999&state=state123")
        assertNotNull(parsed)
        assertEquals("code999", parsed?.code)
        assertEquals("state123", parsed?.state)
        assertNull(parsed?.error)

        assertNull(PkceAuth.parseCallbackUri("https://evil.com/callback?code=1"))
    }

    @Test
    fun buildAuthStartUrl_forcesHttpsExternalWhenLanServerSaved() {
        val session = PkceSession(
            state = "state_lan",
            codeVerifier = "dBjftJeZ4CVP-mB92K27uhbUJU1p1r_wW1gFWFOEjXk",
            codeChallenge = "E9Melhoa2OwvFrEMTJguCHaoeK1t8URWbuGJSstw-cM",
            serverUrl = "http://192.168.0.56:8090"
        )
        val url = PkceAuth.buildAuthStartUrl(session)
        assertTrue(url.startsWith("https://kazooie.tplinkdns.com/api/taskcart/auth/start?"))
    }
}
