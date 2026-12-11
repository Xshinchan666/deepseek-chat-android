package com.xshin.deepseekchat

import android.content.Intent
import android.widget.Button
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat

/**
 * Bilah navigasi bawah yang dipakai bersama oleh MainActivity (Chat),
 * BrowserActivity (Browser), dan AccountsActivity (Akun).
 *
 * Pindah tab memakai FLAG_ACTIVITY_REORDER_TO_FRONT supaya activity yang
 * sudah ada dibawa ke depan, bukan dibuat baru — riwayat chat dan halaman
 * browser yang sedang dibuka tidak hilang saat pindah tab.
 */
object BottomNav {

    const val TAB_CHAT = 0
    const val TAB_BROWSER = 1
    const val TAB_ACCOUNTS = 2

    fun setup(activity: AppCompatActivity, currentTab: Int) {
        val btnChat = activity.findViewById<Button>(R.id.btnNavChat)
        val btnBrowser = activity.findViewById<Button>(R.id.btnNavBrowser)
        val btnAccounts = activity.findViewById<Button>(R.id.btnNavAccounts)
        btnChat.isEnabled = currentTab != TAB_CHAT
        btnBrowser.isEnabled = currentTab != TAB_BROWSER
        btnAccounts.isEnabled = currentTab != TAB_ACCOUNTS
        // Tab aktif tampil dengan warna aksen, tab lain abu-abu.
        val active = ContextCompat.getColor(activity, R.color.primary)
        val inactive = ContextCompat.getColor(activity, R.color.text_secondary)
        btnChat.setTextColor(if (currentTab == TAB_CHAT) active else inactive)
        btnBrowser.setTextColor(if (currentTab == TAB_BROWSER) active else inactive)
        btnAccounts.setTextColor(if (currentTab == TAB_ACCOUNTS) active else inactive)
        btnChat.setOnClickListener { goTo(activity, MainActivity::class.java) }
        btnBrowser.setOnClickListener { goTo(activity, BrowserActivity::class.java) }
        btnAccounts.setOnClickListener { goTo(activity, AccountsActivity::class.java) }
    }

    private fun goTo(activity: AppCompatActivity, target: Class<*>) {
        val intent = Intent(activity, target)
        intent.addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
        activity.startActivity(intent)
        activity.overridePendingTransition(0, 0)
    }
}
