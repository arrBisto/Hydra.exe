package com.example.core

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.nio.charset.StandardCharsets
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Zero-knowledge local vault backed by Android Keystore AES-256-GCM.
 * Raw secret values are encrypted on device and never stored in Room or logged.
 */
class EncryptedVaultStore(context: Context) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private fun getOrCreateMasterKey(): SecretKey {
        val keyStore = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
        val existing = keyStore.getEntry(KEY_ALIAS, null) as? KeyStore.SecretKeyEntry
        if (existing != null) return existing.secretKey

        val keyGenerator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE_PROVIDER)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .setRandomizedEncryptionRequired(true)
            .build()
        keyGenerator.init(spec)
        return keyGenerator.generateKey()
    }

    /**
     * Encrypts [secretChars] using AES-GCM, persists ciphertext+IV, zeroes [secretChars],
     * and returns a redacted masked preview (e.g., "••••9f2a").
     */
    fun storeSecret(handleName: String, secretChars: CharArray): String {
        val safeHandle = sanitizeHandle(handleName)
        require(safeHandle.isNotEmpty()) { "Handle name must contain A-Z, 0-9, or _ characters." }
        require(secretChars.isNotEmpty()) { "Secret value cannot be empty." }

        val preview = buildMaskedPreview(secretChars)
        val plainBytes = String(secretChars).toByteArray(StandardCharsets.UTF_8)
        secretChars.fill('\u0000')

        return try {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, getOrCreateMasterKey())
            val iv = cipher.iv
            val cipherBytes = cipher.doFinal(plainBytes)

            val encodedIv = Base64.encodeToString(iv, Base64.NO_WRAP)
            val encodedCipher = Base64.encodeToString(cipherBytes, Base64.NO_WRAP)
            prefs.edit()
                .putString("iv_$safeHandle", encodedIv)
                .putString("ct_$safeHandle", encodedCipher)
                .commit()
            preview
        } finally {
            plainBytes.fill(0)
        }
    }

    fun deleteSecret(handleName: String) {
        val safeHandle = sanitizeHandle(handleName)
        prefs.edit()
            .remove("iv_$safeHandle")
            .remove("ct_$safeHandle")
            .commit()
    }

    fun hasSecret(handleName: String): Boolean {
        val safeHandle = sanitizeHandle(handleName)
        return prefs.contains("ct_$safeHandle") && prefs.contains("iv_$safeHandle")
    }

    /**
     * Decrypts a secret by handle name (case-insensitive alias lookup) strictly in memory
     * for outbound HTTPS API calls initiated by the user. Never log or display the return value.
     */
    fun readSecret(handleName: String): String? {
        val target = sanitizeHandle(handleName)
        if (target.isEmpty()) return null
        val matchedKey = when {
            prefs.contains("ct_$target") && prefs.contains("iv_$target") -> target
            else -> prefs.all.keys
                .asSequence()
                .filter { it.startsWith("ct_") }
                .map { it.removePrefix("ct_") }
                .firstOrNull { it.equals(target, ignoreCase = true) }
        } ?: return null

        val encodedIv = prefs.getString("iv_$matchedKey", null) ?: return null
        val encodedCipher = prefs.getString("ct_$matchedKey", null) ?: return null
        return try {
            val iv = Base64.decode(encodedIv, Base64.NO_WRAP)
            val ct = Base64.decode(encodedCipher, Base64.NO_WRAP)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateMasterKey(), GCMParameterSpec(GCM_TAG_BITS, iv))
            val plainBytes = cipher.doFinal(ct)
            val value = String(plainBytes, StandardCharsets.UTF_8)
            plainBytes.fill(0)
            value.trim().takeIf { it.isNotEmpty() }
        } catch (_: Exception) {
            null
        }
    }

    fun listHandles(): List<String> = prefs.all.keys
        .filter { it.startsWith("ct_") }
        .map { it.removePrefix("ct_") }
        .sorted()

    fun verifyKeystoreReady(): Boolean {
        return try {
            val key = getOrCreateMasterKey()
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, key)
            val probe = "hydra_probe".toByteArray(StandardCharsets.UTF_8)
            val iv = cipher.iv
            val ct = cipher.doFinal(probe)
            val dec = Cipher.getInstance(TRANSFORMATION)
            dec.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
            val out = dec.doFinal(ct)
            val ok = out.contentEquals(probe)
            probe.fill(0)
            out.fill(0)
            ok
        } catch (_: Exception) {
            false
        }
    }

    fun sanitizeHandle(raw: String): String {
        return raw.trim()
            .uppercase()
            .replace(Regex("[^A-Z0-9_]"), "_")
            .trim('_')
    }

    private fun buildMaskedPreview(chars: CharArray): String {
        return if (chars.size <= 4) {
            "••••"
        } else {
            val tail = String(chars, chars.size - 4, 4)
            "••••$tail"
        }
    }

    companion object {
        private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
        private const val KEY_ALIAS = "hydra_blackbox_master_key_v1"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val PREFS_NAME = "hydra_blackbox_cipher_store"
        private const val GCM_TAG_BITS = 128
    }
}
