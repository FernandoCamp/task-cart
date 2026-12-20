package com.homecore.taskcart.data.local

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.security.KeyStore
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

private const val CIPHER_PREFIX = "enc:v1:"

internal object AesGcmCodec {
    private const val TRANSFORMATION = "AES/GCM/NoPadding"
    private const val IV_BYTES = 12
    private const val TAG_BITS = 128

    private val secureRandom = SecureRandom()

    fun encrypt(plaintext: String, key: SecretKey): String {
        val iv = ByteArray(IV_BYTES)
        secureRandom.nextBytes(iv)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(TAG_BITS, iv))
        val encrypted = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))
        val encoder = Base64.getUrlEncoder().withoutPadding()
        return "$CIPHER_PREFIX${encoder.encodeToString(iv)}:${encoder.encodeToString(encrypted)}"
    }

    fun decrypt(encoded: String, key: SecretKey): String? {
        if (!encoded.startsWith(CIPHER_PREFIX)) return null
        val payload = encoded.removePrefix(CIPHER_PREFIX)
        val parts = payload.split(':')
        if (parts.size != 2) return null
        return runCatching {
            val decoder = Base64.getUrlDecoder()
            val iv = decoder.decode(parts[0])
            val ciphertext = decoder.decode(parts[1])
            if (iv.size != IV_BYTES || ciphertext.isEmpty()) return null
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(TAG_BITS, iv))
            String(cipher.doFinal(ciphertext), Charsets.UTF_8)
        }.getOrNull()
    }
}

object AndroidKeyStoreTokenCipher {
    private const val ANDROID_KEYSTORE = "AndroidKeyStore"
    private const val KEY_ALIAS = "taskcart_session_aes_gcm_v1"

    private fun getOrCreateKey(): SecretKey? = runCatching {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = (keyStore.getEntry(KEY_ALIAS, null) as? KeyStore.SecretKeyEntry)?.secretKey
        if (existing != null) return@runCatching existing

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        generator.init(spec)
        generator.generateKey()
    }.getOrNull()

    fun encrypt(plaintext: String): String {
        val key = getOrCreateKey() ?: return plaintext
        return runCatching { AesGcmCodec.encrypt(plaintext, key) }.getOrDefault(plaintext)
    }

    fun decryptOrLegacyPlaintext(raw: String): Pair<String?, Boolean> {
        if (!raw.startsWith(CIPHER_PREFIX)) {
            return raw to true
        }
        val key = getOrCreateKey() ?: return null to false
        val decrypted = AesGcmCodec.decrypt(raw, key)
        return decrypted to false
    }
}
