package com.xshin.deepseekchat

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.webkit.CookieManager
import android.webkit.WebStorage
import android.webkit.WebView
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Menu Akun: semua akun yang terhubung ke aplikasi.
 *
 * - Token Hugging Face: dipakai untuk mengunduh model dari repo gated.
 *   Disimpan terenkripsi (EncryptedSharedPreferences). Kolom yang sama juga
 *   ada di tab Chat; keduanya membaca dan menulis tempat yang sama.
 * - Token GitHub: Personal Access Token (github.com/settings/tokens).
 *   Dipakai hanya untuk membaca (read-only): memeriksa token dan melihat
 *   daftar repo milik pengguna lewat GitHub API.
 * - Akun web: situs yang loginnya tersimpan di tab Browser. Login ke situs
 *   apa pun di tab Browser, tekan "Simpan akun", situs itu tercatat di sini
 *   dan bisa dibuka lagi dengan sekali ketuk. Sesi loginnya sendiri tersimpan
 *   sebagai cookie WebView di HP ini.
 */
class AccountsActivity : AppCompatActivity() {

    private lateinit var etHfTokenAccount: EditText
    private lateinit var tvHfStatus: TextView
    private lateinit var etGithubToken: EditText
    private lateinit var tvGithubStatus: TextView
    private lateinit var tvRepos: TextView
    private lateinit var llWebAccounts: LinearLayout
    private lateinit var tvWebAccountsEmpty: TextView

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_accounts)

        BottomNav.setup(this, BottomNav.TAB_ACCOUNTS)

        etHfTokenAccount = findViewById(R.id.etHfTokenAccount)
        tvHfStatus = findViewById(R.id.tvHfStatus)
        etGithubToken = findViewById(R.id.etGithubToken)
        tvGithubStatus = findViewById(R.id.tvGithubStatus)
        tvRepos = findViewById(R.id.tvRepos)
        llWebAccounts = findViewById(R.id.llWebAccounts)
        tvWebAccountsEmpty = findViewById(R.id.tvWebAccountsEmpty)
        val btnSaveHf: Button = findViewById(R.id.btnSaveHf)
        val btnSaveGithub: Button = findViewById(R.id.btnSaveGithub)
        val btnVerifyGithub: Button = findViewById(R.id.btnVerifyGithub)
        val btnListRepos: Button = findViewById(R.id.btnListRepos)
        val btnClearBrowserData: Button = findViewById(R.id.btnClearBrowserData)

        etHfTokenAccount.setText(SecureTokenStore.getHfToken(this) ?: "")
        etGithubToken.setText(SecureTokenStore.getGithubToken(this) ?: "")
        updateHfStatus()
        updateGithubStatus()
        refreshWebAccounts()

        btnSaveHf.setOnClickListener {
            SecureTokenStore.setHfToken(this, etHfTokenAccount.text.toString().trim())
            updateHfStatus()
            Toast.makeText(
                this, "Token Hugging Face disimpan (terenkripsi)", Toast.LENGTH_SHORT
            ).show()
        }
        btnSaveGithub.setOnClickListener {
            SecureTokenStore.setGithubToken(this, etGithubToken.text.toString().trim())
            updateGithubStatus()
            Toast.makeText(this, "Token GitHub disimpan (terenkripsi)", Toast.LENGTH_SHORT).show()
        }
        btnVerifyGithub.setOnClickListener { verifyGithubToken() }
        btnListRepos.setOnClickListener { loadGithubRepos() }
        btnClearBrowserData.setOnClickListener { clearBrowserData() }
    }

    private fun updateHfStatus() {
        val has = !SecureTokenStore.getHfToken(this).isNullOrBlank()
        tvHfStatus.text = if (has) {
            "Token Hugging Face: tersimpan."
        } else {
            "Token Hugging Face: belum diisi."
        }
    }

    private fun updateGithubStatus() {
        val has = !SecureTokenStore.getGithubToken(this).isNullOrBlank()
        tvGithubStatus.text = if (has) {
            "Token GitHub: tersimpan."
        } else {
            "Token GitHub: belum diisi."
        }
    }

    private fun verifyGithubToken() {
        val token = SecureTokenStore.getGithubToken(this)
        if (token.isNullOrBlank()) {
            Toast.makeText(this, "Isi dan simpan token GitHub dulu", Toast.LENGTH_SHORT).show()
            return
        }
        tvGithubStatus.text = "Memeriksa token GitHub ..."
        scope.launch(Dispatchers.IO) {
            try {
                val login = GitHubClient.verifyToken(token)
                withContext(Dispatchers.Main) {
                    tvGithubStatus.text = "Token GitHub valid. Terhubung sebagai: $login"
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    tvGithubStatus.text = "Token GitHub tidak valid: ${e.message}"
                }
            }
        }
    }

    private fun loadGithubRepos() {
        val token = SecureTokenStore.getGithubToken(this)
        if (token.isNullOrBlank()) {
            Toast.makeText(this, "Isi dan simpan token GitHub dulu", Toast.LENGTH_SHORT).show()
            return
        }
        tvRepos.text = "Memuat daftar repo ..."
        scope.launch(Dispatchers.IO) {
            try {
                val repos = GitHubClient.listRepos(token)
                withContext(Dispatchers.Main) {
                    if (repos.isEmpty()) {
                        tvRepos.text = "Tidak ada repo."
                    } else {
                        val lines = repos.joinToString("\n") { repo ->
                            val visibility = if (repo.isPrivate) "privat" else "publik"
                            "• ${repo.name} ($visibility)"
                        }
                        tvRepos.text = "Repo GitHub (${repos.size}):\n$lines"
                    }
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    tvRepos.text = "Gagal memuat repo: ${e.message}"
                }
            }
        }
    }

    private fun refreshWebAccounts() {
        llWebAccounts.removeAllViews()
        val accounts = WebAccountStore.getAccounts(this)
        tvWebAccountsEmpty.visibility = if (accounts.isEmpty()) View.VISIBLE else View.GONE
        for ((host, url) in accounts) {
            val row = layoutInflater.inflate(R.layout.item_web_account, llWebAccounts, false)
            val tvHost: TextView = row.findViewById(R.id.tvWebAccountHost)
            val btnOpen: Button = row.findViewById(R.id.btnWebAccountOpen)
            val btnRemove: Button = row.findViewById(R.id.btnWebAccountRemove)
            tvHost.text = host
            btnOpen.setOnClickListener {
                val intent = Intent(this, BrowserActivity::class.java)
                intent.putExtra(BrowserActivity.EXTRA_START_URL, url)
                intent.addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
                startActivity(intent)
                overridePendingTransition(0, 0)
            }
            btnRemove.setOnClickListener {
                WebAccountStore.remove(this, host)
                refreshWebAccounts()
                Toast.makeText(this, "Akun $host dihapus dari daftar", Toast.LENGTH_SHORT).show()
            }
            llWebAccounts.addView(row)
        }
    }

    private fun clearBrowserData() {
        try {
            val webView = WebView(this)
            webView.clearCache(true)
            webView.clearHistory()
        } catch (e: Exception) {
            // Abaikan: WebView tidak tersedia di perangkat ini, lanjut hapus cookie.
        }
        try {
            WebStorage.getInstance().deleteAllData()
        } catch (e: Exception) {
            // Abaikan: penyimpanan WebView tidak tersedia.
        }
        CookieManager.getInstance().removeAllCookies(null)
        CookieManager.getInstance().flush()
        Toast.makeText(
            this,
            "Data browser aplikasi dihapus: cache, riwayat, dan semua cookie " +
                "(semua akun web ikut keluar). Token Hugging Face dan GitHub tidak ikut terhapus.",
            Toast.LENGTH_LONG
        ).show()
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }
}
