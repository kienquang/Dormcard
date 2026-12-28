package com.dormcard.android.data

import android.content.Context
import com.google.gson.Gson

/**
 * Lưu phiên đăng nhập: accessToken và refreshToken được mã hóa bằng Android Keystore (AES-GCM).
 * Tuyệt đối không lưu mã PIN của thẻ.
 */
class TokenStore(context: Context) {
    private val prefs = context.getSharedPreferences("dorm_card_prefs_v2", Context.MODE_PRIVATE)
    private val gson = Gson()

    var baseUrl: String
        get() {
            val saved = prefs.getString(KEY_BASE_URL, DEFAULT_BASE_URL) ?: DEFAULT_BASE_URL
            return if (saved.endsWith("/api/v1/") || saved == "http://10.0.2.2:8080/api/") DEFAULT_BASE_URL else saved
        }
        set(value) {
            val normalized = value.trim().let { if (it.endsWith("/")) it else "$it/" }
            prefs.edit().putString(KEY_BASE_URL, normalized).apply()
        }

    var accessToken: String?
        get() = prefs.getString(KEY_ACCESS_TOKEN_ENC, null)?.let { KeystoreCrypto.decrypt(it) }
        set(value) {
            val enc = value?.let { KeystoreCrypto.encrypt(it) }
            prefs.edit().putString(KEY_ACCESS_TOKEN_ENC, enc).apply()
        }

    var refreshToken: String?
        get() = prefs.getString(KEY_REFRESH_TOKEN_ENC, null)?.let { KeystoreCrypto.decrypt(it) }
        set(value) {
            val enc = value?.let { KeystoreCrypto.encrypt(it) }
            prefs.edit().putString(KEY_REFRESH_TOKEN_ENC, enc).apply()
        }

    var user: UserDto?
        get() {
            val raw = prefs.getString(KEY_USER, null) ?: return null
            return runCatching { gson.fromJson(raw, UserDto::class.java) }.getOrNull()
        }
        set(value) {
            if (value == null) {
                prefs.edit().remove(KEY_USER).apply()
            } else {
                prefs.edit().putString(KEY_USER, gson.toJson(value)).apply()
            }
        }

    fun saveSession(auth: AuthResponse) {
        prefs.edit()
            .putString(KEY_ACCESS_TOKEN_ENC, KeystoreCrypto.encrypt(auth.accessToken))
            .putString(KEY_REFRESH_TOKEN_ENC, KeystoreCrypto.encrypt(auth.refreshToken))
            .putString(KEY_USER, gson.toJson(auth.user))
            .apply()
    }

    fun clearSession() {
        prefs.edit()
            .remove(KEY_ACCESS_TOKEN_ENC)
            .remove(KEY_REFRESH_TOKEN_ENC)
            .remove(KEY_USER)
            .apply()
    }

    fun hasSession(): Boolean = !accessToken.isNullOrBlank() && user != null

    companion object {
        const val DEFAULT_BASE_URL = "http://10.0.2.2:8081/api/"
        private const val KEY_BASE_URL = "base_url"
        private const val KEY_ACCESS_TOKEN_ENC = "access_token_ks_enc"
        private const val KEY_REFRESH_TOKEN_ENC = "refresh_token_ks_enc"
        private const val KEY_USER = "user_json"
    }
}
