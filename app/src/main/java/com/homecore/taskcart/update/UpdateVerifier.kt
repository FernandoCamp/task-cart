package com.homecore.taskcart.update

import java.io.File
import java.io.FileInputStream
import java.security.MessageDigest
import kotlinx.serialization.json.Json

internal object UpdateVerifier {
    private const val MIN_BUFFER_BYTES = 16 * 1024
    private const val EXTRA_SPACE_MARGIN_BYTES = 10L * 1024L * 1024L // 10 MB

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    fun parseVersionJson(rawJson: String): RemoteVersionInfo? {
        return runCatching {
            val info = json.decodeFromString<RemoteVersionInfo>(rawJson)
            if (info.versionCode <= 0) return null
            if (info.versionName.isBlank()) return null
            if (!info.apkUrl.startsWith("https://")) return null
            if (!isValidSha256Format(info.sha256)) return null
            info.copy(sha256 = info.sha256.lowercase())
        }.getOrNull()
    }

    fun isNewerVersion(remoteVersionCode: Int, currentVersionCode: Int): Boolean {
        return remoteVersionCode > currentVersionCode
    }

    fun isValidSha256Format(hash: String): Boolean {
        if (hash.length != 64) return false
        return hash.all { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' }
    }

    fun computeSha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(MIN_BUFFER_BYTES)
        FileInputStream(file).use { input ->
            while (true) {
                val read = input.read(buffer)
                if (read <= 0) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    fun verifySha256(file: File, expectedSha256: String): Boolean {
        if (!file.exists() || !file.isFile || !isValidSha256Format(expectedSha256)) return false
        return runCatching {
            computeSha256(file).equals(expectedSha256.trim(), ignoreCase = true)
        }.getOrDefault(false)
    }

    fun hasEnoughSpace(targetDir: File, contentLengthBytes: Long): Boolean {
        val required = if (contentLengthBytes > 0L) {
            contentLengthBytes + EXTRA_SPACE_MARGIN_BYTES
        } else {
            EXTRA_SPACE_MARGIN_BYTES * 2
        }
        return targetDir.usableSpace >= required
    }

    fun cleanOldUpdates(updatesDir: File, keepFileName: String? = null) {
        if (!updatesDir.exists()) return
        updatesDir.listFiles()?.forEach { file ->
            if (keepFileName == null || file.name != keepFileName) {
                runCatching { file.delete() }
            }
        }
    }
}

/**
 * In-memory per-session tracker that prevents re-opening the Android package
 * installer in a loop after the user cancels or dismisses a version prompt.
 */
internal class SessionIgnoreTracker {
    @Volatile
    private var ignoredMaxVersionCode: Int? = null

    fun markIgnored(versionCode: Int) {
        synchronized(this) {
            val current = ignoredMaxVersionCode
            if (current == null || versionCode > current) {
                ignoredMaxVersionCode = versionCode
            }
        }
    }

    fun isIgnored(versionCode: Int): Boolean {
        val ignored = ignoredMaxVersionCode ?: return false
        return versionCode <= ignored
    }

    fun reset() {
        synchronized(this) {
            ignoredMaxVersionCode = null
        }
    }
}
