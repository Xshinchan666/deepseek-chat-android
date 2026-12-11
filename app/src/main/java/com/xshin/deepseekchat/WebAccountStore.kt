package com.xshin.deepseekchat

import android.content.Context

/**
 * Daftar akun web yang loginnya tersimpan di tab Browser.
 *
 * Sesi login web itu sendiri tersimpan sebagai cookie di WebView (di HP ini),
 * bukan di sini. Objek ini hanya mencatat situs mana saja yang Aldi tandai
 * lewat tombol "Simpan akun" di tab Browser, supaya menu Akun bisa
 * menampilkan daftarnya dan membuka lagi situs itu dengan sekali ketuk.
 */
object WebAccountStore {

    private const val PREFS_NAME = "deepseek_web_accounts"
    private const val KEY_HOSTS = "hosts"

    fun getAccounts(context: Context): List<Pair<String, String>> {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val hosts = prefs.getStringSet(KEY_HOSTS, emptySet()) ?: emptySet()
        return hosts.sorted().map { host ->
            host to (prefs.getString("url_$host", "https://$host") ?: "https://$host")
        }
    }

    fun add(context: Context, host: String, url: String) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val hosts = (prefs.getStringSet(KEY_HOSTS, emptySet()) ?: emptySet()).toMutableSet()
        hosts.add(host)
        prefs.edit().putStringSet(KEY_HOSTS, hosts).putString("url_$host", url).apply()
    }

    fun remove(context: Context, host: String) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val hosts = (prefs.getStringSet(KEY_HOSTS, emptySet()) ?: emptySet()).toMutableSet()
        hosts.remove(host)
        prefs.edit().putStringSet(KEY_HOSTS, hosts).remove("url_$host").apply()
    }
}
