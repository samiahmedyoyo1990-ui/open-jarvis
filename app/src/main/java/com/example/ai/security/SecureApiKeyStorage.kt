package com.example.ai.security

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import android.util.Log
import com.example.ai.model.AiProviderType
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Android Keystore-backed AES-256 GCM Secure Storage for BYOK API Keys.
 * Encrypts API keys before storing in private app preferences.
 * At rest, credentials are protected by the hardware-backed keystore.
 */
class SecureApiKeyStorage(private val context: Context) {

    data class ApiKeyDiagnostic(
        val isSaved: Boolean,
        val isWellFormed: Boolean,
        val hasInternalWhitespace: Boolean,
        val trimmedLength: Int,
        val minExpectedLength: Int,
        val summary: String
    )

    private val TAG = "SecureApiKeyStorage"
    private val PREFS_NAME = "jarvis_secure_keystore_vault"
    private val KEY_ALIAS = "jarvis_byok_master_key"
    private val ANDROID_KEYSTORE = "AndroidKeyStore"
    private val TRANSFORMATION = "AES/GCM/NoPadding"
    private val GCM_IV_LENGTH = 12
    private val GCM_TAG_LENGTH = 128

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    init {
        ensureMasterKey()
    }

    private fun ensureMasterKey() {
        try {
            val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
            if (!keyStore.containsAlias(KEY_ALIAS)) {
                val keyGenerator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
                val keyGenParameterSpec = KeyGenParameterSpec.Builder(
                    KEY_ALIAS,
                    KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
                )
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(256)
                    .setRandomizedEncryptionRequired(true)
                    .build()

                keyGenerator.init(keyGenParameterSpec)
                keyGenerator.generateKey()
                Log.d(TAG, "Generated new Android Keystore AES-256 key")
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error ensuring keystore master key", e)
        }
    }

    private fun getSecretKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        return keyStore.getKey(KEY_ALIAS, null) as SecretKey
    }

    fun saveApiKey(providerId: String, apiKey: String) {
        val cleanKey = normalizeKey(apiKey)
        if (cleanKey.isBlank()) {
            removeApiKey(providerId)
            return
        }
        if (hasInternalWhitespace(cleanKey)) {
            Log.w(TAG, "Refusing to store API key with internal whitespace for provider: $providerId")
            return
        }

        try {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, getSecretKey())
            val iv = cipher.iv
            val cipherText = cipher.doFinal(cleanKey.toByteArray(Charsets.UTF_8))

            // Combine IV + ciphertext
            val combined = ByteArray(iv.size + cipherText.size)
            System.arraycopy(iv, 0, combined, 0, iv.size)
            System.arraycopy(cipherText, 0, combined, iv.size, cipherText.size)

            val base64Payload = Base64.encodeToString(combined, Base64.NO_WRAP)
            prefs.edit().putString("key_$providerId", base64Payload).apply()
        } catch (e: Exception) {
            Log.e(TAG, "Failed to encrypt API key for provider: $providerId", e)
        }
    }

    fun getApiKey(providerId: String): String? {
        val base64Payload = prefs.getString("key_$providerId", null) ?: return null
        return try {
            val combined = Base64.decode(base64Payload, Base64.NO_WRAP)
            if (combined.size < GCM_IV_LENGTH) return null

            val iv = ByteArray(GCM_IV_LENGTH)
            val cipherText = ByteArray(combined.size - GCM_IV_LENGTH)
            System.arraycopy(combined, 0, iv, 0, GCM_IV_LENGTH)
            System.arraycopy(combined, GCM_IV_LENGTH, cipherText, 0, cipherText.size)

            val cipher = Cipher.getInstance(TRANSFORMATION)
            val spec = GCMParameterSpec(GCM_TAG_LENGTH, iv)
            cipher.init(Cipher.DECRYPT_MODE, getSecretKey(), spec)

            val decryptedBytes = cipher.doFinal(cipherText)
            String(decryptedBytes, Charsets.UTF_8).trim().takeIf { it.isNotEmpty() }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to decrypt API key for provider: $providerId", e)
            null
        }
    }

    fun hasApiKey(providerId: String): Boolean {
        val key = getApiKey(providerId)
        return !key.isNullOrBlank()
    }

    fun removeApiKey(providerId: String) {
        prefs.edit().remove("key_$providerId").apply()
    }

    companion object {
        fun normalizeKey(rawKey: String?): String {
            return rawKey?.trim().orEmpty()
        }

        fun hasInternalWhitespace(rawKey: String?): Boolean {
            val trimmed = normalizeKey(rawKey)
            return trimmed.any { it.isWhitespace() }
        }

        /**
         * Returns null when the key is valid, or an actionable Bengali error message when invalid.
         */
        fun validateApiKey(rawKey: String?, allowBlank: Boolean = false): String? {
            val trimmed = normalizeKey(rawKey)
            if (trimmed.isBlank()) {
                return if (allowBlank) null else "API Key প্রদান করা হয়নি।"
            }
            if (trimmed.any { it.isWhitespace() }) {
                return "API Key-এর ভেতরে স্পেস বা নতুন লাইন রয়েছে। অনুগ্রহ করে মাঝের স্পেস মুছে সঠিক কী পেস্ট করুন।"
            }
            return null
        }

        fun minExpectedLengthFor(providerType: AiProviderType): Int {
            return when (providerType) {
                AiProviderType.GOOGLE_GEMINI -> 20
                AiProviderType.OPEN_ROUTER -> 20
                AiProviderType.CUSTOM_OPENAI -> 8
                AiProviderType.FIREBASE_AI -> 0
            }
        }

        fun diagnoseKey(rawKey: String?, providerType: AiProviderType): ApiKeyDiagnostic {
            if (providerType == AiProviderType.FIREBASE_AI) {
                return ApiKeyDiagnostic(
                    isSaved = true,
                    isWellFormed = true,
                    hasInternalWhitespace = false,
                    trimmedLength = 0,
                    minExpectedLength = 0,
                    summary = "Built-in App Check Token (BYOK Key প্রয়োজন নেই)"
                )
            }

            val trimmed = normalizeKey(rawKey)
            val minLen = minExpectedLengthFor(providerType)
            if (trimmed.isEmpty()) {
                return ApiKeyDiagnostic(
                    isSaved = false,
                    isWellFormed = false,
                    hasInternalWhitespace = false,
                    trimmedLength = 0,
                    minExpectedLength = minLen,
                    summary = "Key সংরক্ষিত নেই"
                )
            }

            val internalWhitespace = trimmed.any { it.isWhitespace() }
            val plausibleLength = trimmed.length >= minLen
            val wellFormed = !internalWhitespace && plausibleLength

            val summary = when {
                internalWhitespace -> "ত্রুটিপূর্ণ ফরম্যাট: ভেতরে স্পেস বা নতুন লাইন আছে"
                !plausibleLength -> "সন্দেহজনক দৈর্ঘ্য (${trimmed.length} অক্ষর — অন্তত $minLen অক্ষর প্রত্যাশিত)"
                else -> "সঠিক ফরম্যাট (${trimmed.length} অক্ষর, কোনো স্পেস নেই)"
            }

            return ApiKeyDiagnostic(
                isSaved = true,
                isWellFormed = wellFormed,
                hasInternalWhitespace = internalWhitespace,
                trimmedLength = trimmed.length,
                minExpectedLength = minLen,
                summary = summary
            )
        }

        fun maskKey(key: String): String {
            val clean = key.trim()
            if (clean.length <= 8) return "••••••••"
            val prefix = clean.take(4)
            val suffix = clean.takeLast(4)
            return "$prefix••••••••$suffix"
        }
    }
}
