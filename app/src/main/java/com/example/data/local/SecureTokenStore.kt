package com.example.data.local

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import com.example.config.SupabaseConfig
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

data class AuthSession(
    val accessToken: String,
    val refreshToken: String,
    val userId: String,
    val email: String,
    val role: String, // "gym_admin" or "super_admin"
    val activeGymId: String?,
    val expiresAtEpochSec: Long
)

/**
 * Encrypts Supabase JWT access/refresh tokens using Android Keystore AES-256-GCM
 * before storing in private SharedPreferences. Never stores credentials in plain text
 * and never logs tokens.
 */
class SecureTokenStore(context: Context) {
    private val prefs = context.getSharedPreferences("gst_secure_session", Context.MODE_PRIVATE)
    private val keyAlias = "gst_session_aes_key_v1"

    private fun getOrCreateKey(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        val existing = ks.getKey(keyAlias, null) as? SecretKey
        if (existing != null) return existing

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        val spec = KeyGenParameterSpec.Builder(
            keyAlias,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        generator.init(spec)
        return generator.generateKey()
    }

    private fun encrypt(plainText: String): String {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        val iv = cipher.iv
        val encrypted = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))
        val combined = ByteArray(iv.size + encrypted.size)
        System.arraycopy(iv, 0, combined, 0, iv.size)
        System.arraycopy(encrypted, 0, combined, iv.size, encrypted.size)
        return Base64.encodeToString(combined, Base64.NO_WRAP)
    }

    private fun decrypt(encoded: String?): String? {
        if (encoded.isNullOrBlank()) return null
        return try {
            val combined = Base64.decode(encoded, Base64.NO_WRAP)
            if (combined.size <= 12) return null
            val iv = combined.copyOfRange(0, 12)
            val cipherText = combined.copyOfRange(12, combined.size)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(128, iv))
            String(cipher.doFinal(cipherText), Charsets.UTF_8)
        } catch (_: Exception) {
            null
        }
    }

    fun saveSession(session: AuthSession) {
        prefs.edit()
            .putString(KEY_ACCESS, encrypt(session.accessToken))
            .putString(KEY_REFRESH, encrypt(session.refreshToken))
            .putString(KEY_USER_ID, session.userId)
            .putString(KEY_EMAIL, session.email)
            .putString(KEY_ROLE, session.role)
            .putString(KEY_GYM_ID, session.activeGymId)
            .putLong(KEY_EXPIRES_AT, session.expiresAtEpochSec)
            .putString(KEY_PROJECT_URL, SupabaseConfig.SUPABASE_URL.trimEnd('/'))
            .apply()
    }

    fun getSession(): AuthSession? {
        val hasStoredTokens = prefs.contains(KEY_ACCESS) || prefs.contains(KEY_USER_ID)
        val savedProjectUrl = prefs.getString(KEY_PROJECT_URL, null)
        if (hasStoredTokens && !isProjectUrlCompatible(savedProjectUrl, SupabaseConfig.SUPABASE_URL)) {
            clearSession()
            return null
        }
        val access = decrypt(prefs.getString(KEY_ACCESS, null)) ?: return null
        val refresh = decrypt(prefs.getString(KEY_REFRESH, null)) ?: return null
        val userId = prefs.getString(KEY_USER_ID, null) ?: return null
        val email = prefs.getString(KEY_EMAIL, "") ?: ""
        val role = prefs.getString(KEY_ROLE, "gym_admin") ?: "gym_admin"
        val gymId = prefs.getString(KEY_GYM_ID, null)
        val expiresAt = prefs.getLong(KEY_EXPIRES_AT, 0L)
        return AuthSession(access, refresh, userId, email, role, gymId, expiresAt)
    }

    fun updateActiveGymId(gymId: String?) {
        prefs.edit().putString(KEY_GYM_ID, gymId).apply()
    }

    fun updateRole(role: String) {
        prefs.edit().putString(KEY_ROLE, role).apply()
    }

    fun clearSession() {
        prefs.edit().clear().apply()
    }

    companion object {
        private const val KEY_ACCESS = "enc_access"
        private const val KEY_REFRESH = "enc_refresh"
        private const val KEY_USER_ID = "user_id"
        private const val KEY_EMAIL = "user_email"
        private const val KEY_ROLE = "user_role"
        private const val KEY_GYM_ID = "active_gym_id"
        private const val KEY_EXPIRES_AT = "expires_at"
        private const val KEY_PROJECT_URL = "supabase_project_url"

        fun isProjectUrlCompatible(savedProjectUrl: String?, currentProjectUrl: String): Boolean {
            val saved = savedProjectUrl?.trim()?.trimEnd('/') ?: return false
            val current = currentProjectUrl.trim().trimEnd('/')
            return saved.isNotEmpty() && saved == current
        }
    }
}
