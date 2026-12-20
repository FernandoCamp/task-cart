package com.homecore.taskcart

import com.homecore.taskcart.data.local.AesGcmCodec
import com.homecore.taskcart.data.local.isAllowedServerUrl
import com.homecore.taskcart.data.local.normalizeServerUrl
import com.homecore.taskcart.data.remote.MAX_SSE_FRAME_BYTES
import com.homecore.taskcart.data.remote.readSseFrames
import kotlinx.coroutines.test.runTest
import okio.Buffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import javax.crypto.KeyGenerator

class TaskCartSecurityTest {

    @Test
    fun aesGcmCodec_roundTripUsesUniqueIvAndDetectsTampering() {
        val generator = KeyGenerator.getInstance("AES").apply { init(256) }
        val key = generator.generateKey()

        val plaintext = "eyJhbGciOiJIUzI1NiJ9.payload.signature"
        val enc1 = AesGcmCodec.encrypt(plaintext, key)
        val enc2 = AesGcmCodec.encrypt(plaintext, key)

        assertTrue(enc1.startsWith("enc:v1:"))
        assertNotEquals(enc1, enc2)
        assertEquals(plaintext, AesGcmCodec.decrypt(enc1, key))
        assertEquals(plaintext, AesGcmCodec.decrypt(enc2, key))

        // Tamper last char
        val tampered = enc1.dropLast(1) + if (enc1.last() == 'A') 'B' else 'A'
        assertNull(AesGcmCodec.decrypt(tampered, key))
        assertNull(AesGcmCodec.decrypt("plaintext-without-prefix", key))
    }

    @Test
    fun serverUrlValidation_enforcesHttpsOrAllowedLanHosts() {
        assertTrue(isAllowedServerUrl("https://kazooie.tplinkdns.com"))
        assertTrue(isAllowedServerUrl("https://kazooie.tplinkdns.com:8443"))
        assertTrue(isAllowedServerUrl("http://192.168.0.56:8090"))
        assertTrue(isAllowedServerUrl("http://localhost:8090"))
        assertTrue(isAllowedServerUrl("http://127.0.0.1:8090"))
        assertTrue(isAllowedServerUrl("http://10.0.2.2:8090"))

        assertFalse(isAllowedServerUrl("http://evil.com"))
        assertFalse(isAllowedServerUrl("http://kazooie.tplinkdns.com"))
        assertFalse(isAllowedServerUrl("https://user:pass@kazooie.tplinkdns.com"))
        assertFalse(isAllowedServerUrl("javascript:alert(1)"))
        assertFalse(isAllowedServerUrl("ftp://192.168.0.56"))
        assertFalse(isAllowedServerUrl("https://kazooie.tplinkdns.com?leak=1"))

        assertEquals("https://kazooie.tplinkdns.com", normalizeServerUrl("http://evil.com"))
    }

    @Test
    fun readSseFrames_parsesUnauthorizedAndRejectsOversizedFrames() = runTest {
        val unauthRaw = "event: unauthorized\ndata: {\"error\":\"Session expired\"}\n\n"
        val frames = mutableListOf<Pair<String, String>>()
        readSseFrames(Buffer().writeUtf8(unauthRaw)) { ev, data ->
            frames.add(ev to data)
        }
        assertEquals(1, frames.size)
        assertEquals("unauthorized", frames[0].first)
        assertTrue(frames[0].second.contains("Session expired"))

        val chunk = "x".repeat(64 * 1024)
        val linesNeeded = (MAX_SSE_FRAME_BYTES / chunk.length) + 2
        val oversized = buildString {
            append("event: taskcart\n")
            repeat(linesNeeded) {
                append("data: ")
                append(chunk)
                append('\n')
            }
            append('\n')
        }
        var failed = false
        try {
            readSseFrames(Buffer().writeUtf8(oversized)) { _, _ -> }
        } catch (e: IOException) {
            failed = true
        }
        assertTrue("Oversized SSE frame should throw IOException", failed)
    }
}
