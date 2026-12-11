package com.xshin.deepseekchat

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

/**
 * Penyimpanan token yang aman (EncryptedSharedPreferences).
 *
 * Token Hugging Face dan token GitHub disimpan terenkripsi dengan kunci yang
 * dikelola Android Keystore. Kalau perangkat tidak mendukung enkripsi (misalnya
 * Keystore tidak tersedia), dipakai SharedPreferences biasa sebagai cadangan
 * supaya aplikasi tetap jalan — token tetap hanya tersimpan di HP ini dan
 * tidak pernah dikirim ke mana pun kecuali ke layanan pemiliknya.
 *
 * Token Hugging Face lama yang masih tersimpan di SharedPreferences biasa
 * ("deepseekchat", kunci "hf_token") dipindahkan sekali ke penyimpanan aman
 * lewat migrateHfTokenFromLegacy(), lalu kunci lamanya dihapus.
 */
object SecureTokenStore {

    private const val SECURE_PREFS_NAME = "deepseek_secure_tokens"
    private const val FALLBACK_PREFS_NAME = "deepseek_tokens_fallback"
    private const val KEY_HF_TOKEN = "hf_token"
    private const val KEY_GITHUB_TOKEN = "github_token"

    fun prefs(context: Context): SharedPreferences {
        return try {
            val masterKey = MasterKey.Builder(context)
                .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                .build()
            EncryptedSharedPreferences.create(
                context,
                SECURE_PREFS_NAME,
                masterKey,
                EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
            )
        } catch (e: Exception) {
            context.getSharedPreferences(FALLBACK_PREFS_NAME, Context.MODE_PRIVATE)
        }
    }

    fun getHfToken(context: Context): String? {
        return prefs(context).getString(KEY_HF_TOKEN, null)?.takeIf { it.isNotBlank() }
    }

    fun setHfToken(context: Context, token: String) {
        prefs(context).edit().putString(KEY_HF_TOKEN, token).apply()
    }

    fun getGithubToken(context: Context): String? {
        return prefs(context).getString(KEY_GITHUB_TOKEN, null)?.takeIf { it.isNotBlank() }
    }

    fun setGithubToken(context: Context, token: String) {
        prefs(context).edit().putString(KEY_GITHUB_TOKEN, token).apply()
    }

    fun migrateHfTokenFromLegacy(context: Context, legacyPrefs: SharedPreferences) {
        val secure = prefs(context)
        if (secure.getString(KEY_HF_TOKEN, null).isNullOrBlank()) {
            val legacy = legacyPrefs.getString("hf_token", null)
            if (!legacy.isNullOrBlank()) {
                secure.edit().putString(KEY_HF_TOKEN, legacy).apply()
                legacyPrefs.edit().remove("hf_token").apply()
            }
        }
    }
}
