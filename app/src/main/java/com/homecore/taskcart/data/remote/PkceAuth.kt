package com.homecore.taskcart.data.remote

import com.homecore.taskcart.data.local.SessionPreferences
import com.homecore.taskcart.data.local.normalizeServerUrl
import java.net.URI
import java.net.URLDecoder
import java.net.URLEncoder
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64

const val TASKCART_CALLBACK_URI = "taskcart://auth/callback"

data class PkceSession(
    val state: String,
    val codeVerifier: String,
    val codeChallenge: String,
    val serverUrl: String
)

data class AuthCallbackParams(
    val code: String?,
    val state: String?,
    val error: String?
)

object PkceAuth {
    private val secureRandom = SecureRandom()

    fun generatePkceSession(serverUrl: String): PkceSession {
        val verifierBytes = ByteArray(32)
        secureRandom.nextBytes(verifierBytes)
        val codeVerifier = base64UrlNoPad(verifierBytes)

        val stateBytes = ByteArray(16)
        secureRandom.nextBytes(stateBytes)
        val state = base64UrlNoPad(stateBytes)

        val codeChallenge = computeS256Challenge(codeVerifier)
        return PkceSession(
            state = state,
            codeVerifier = codeVerifier,
            codeChallenge = codeChallenge,
            serverUrl = normalizeServerUrl(serverUrl)
        )
    }

    fun computeS256Challenge(codeVerifier: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(codeVerifier.toByteArray(Charsets.US_ASCII))
        return base64UrlNoPad(digest)
    }

    fun buildAuthStartUrl(session: PkceSession): String {
        val normalized = normalizeServerUrl(session.serverUrl)
        val authBase = if (normalized.startsWith("https://")) normalized else SessionPreferences.DEFAULT_EXTERNAL_URL
        val cc = urlEncode(session.codeChallenge)
        val st = urlEncode(session.state)
        val redir = urlEncode(TASKCART_CALLBACK_URI)
        return "$authBase/api/taskcart/auth/start?code_challenge=$cc&code_challenge_method=S256&state=$st&redirect_uri=$redir"
    }

    fun parseCallbackUri(uriString: String?): AuthCallbackParams? {
        if (uriString.isNullOrBlank()) return null
        val uri = runCatching { URI(uriString.trim()) }.getOrNull() ?: return null
        if (uri.scheme != "taskcart" || uri.host != "auth" || uri.path != "/callback") {
            return null
        }
        val query = uri.rawQuery.orEmpty()
        val params = mutableMapOf<String, String>()
        for (pair in query.split('&')) {
            if (pair.isEmpty()) continue
            val idx = pair.indexOf('=')
            val rawKey = if (idx >= 0) pair.substring(0, idx) else pair
            val rawVal = if (idx >= 0) pair.substring(idx + 1) else ""
            val k = URLDecoder.decode(rawKey, "UTF-8")
            val v = URLDecoder.decode(rawVal, "UTF-8")
            params[k] = v
        }
        return AuthCallbackParams(
            code = params["code"]?.takeIf { it.isNotBlank() },
            state = params["state"]?.takeIf { it.isNotBlank() },
            error = params["error"]?.takeIf { it.isNotBlank() }
        )
    }

    private fun urlEncode(value: String): String =
        URLEncoder.encode(value, "UTF-8").replace("+", "%20")

    private fun base64UrlNoPad(bytes: ByteArray): String =
        Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
}
