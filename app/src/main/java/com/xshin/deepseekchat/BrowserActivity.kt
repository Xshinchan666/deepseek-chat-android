package com.xshin.deepseekchat

import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.view.View
import android.view.inputmethod.EditorInfo
import android.webkit.CookieManager
import android.webkit.DownloadListener
import android.webkit.URLUtil
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.EditText
import android.widget.ProgressBar
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import org.json.JSONTokener

/**
 * Tab Browser: WebView di dalam aplikasi.
 *
 * Aldi bisa login ke akun-akunnya (GitHub, Hugging Face, Google, dan situs
 * lainnya) langsung di sini. Cookie dan data login disimpan persisten oleh
 * WebView di HP ini, jadi sesi login tetap ada setelah aplikasi ditutup dan
 * dibuka lagi — seperti browser biasa di HP, bukan browser cloud.
 *
 * Fitur:
 * - Address bar (ketik alamat atau kata kunci, kata kunci dicari di Google)
 * - Kembali / maju / muat ulang
 * - Tautan cepat: Hugging Face, GitHub, Google
 * - "Tanya halaman": mengambil teks halaman yang sedang dibuka lalu
 *   mengirimkannya ke model lokal DeepSeek di tab Chat untuk diringkas
 * - "Simpan akun": mencatat situs ini di menu Akun
 * - Unduhan file (misalnya file GGUF dari Hugging Face) dialihkan ke
 *   DownloadManager dan tersimpan di folder Downloads HP
 */
class BrowserActivity : AppCompatActivity() {

    private lateinit var webView: WebView
    private lateinit var etUrl: EditText
    private lateinit var progressWeb: ProgressBar
    private lateinit var btnBack: Button
    private lateinit var btnForward: Button

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_browser)

        etUrl = findViewById(R.id.etUrl)
        progressWeb = findViewById(R.id.progressWeb)
        webView = findViewById(R.id.webView)
        btnBack = findViewById(R.id.btnBack)
        btnForward = findViewById(R.id.btnForward)
        val btnReload: Button = findViewById(R.id.btnReload)
        val btnGo: Button = findViewById(R.id.btnGo)
        val btnAskPage: Button = findViewById(R.id.btnAskPage)
        val btnSaveAccount: Button = findViewById(R.id.btnSaveAccount)
        val btnLinkHf: Button = findViewById(R.id.btnLinkHf)
        val btnLinkGithub: Button = findViewById(R.id.btnLinkGithub)
        val btnLinkGoogle: Button = findViewById(R.id.btnLinkGoogle)

        BottomNav.setup(this, BottomNav.TAB_BROWSER)

        val cookieManager = CookieManager.getInstance()
        cookieManager.setAcceptCookie(true)
        cookieManager.setAcceptThirdPartyCookies(webView, true)

        val settings: WebSettings = webView.settings
        settings.javaScriptEnabled = true
        settings.domStorageEnabled = true
        settings.databaseEnabled = true
        settings.mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
        settings.useWideViewPort = true
        settings.loadWithOverviewMode = true
        settings.builtInZoomControls = true
        settings.displayZoomControls = false

        webView.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(
                view: WebView,
                request: WebResourceRequest
            ): Boolean {
                return false
            }

            override fun onPageFinished(view: WebView, url: String?) {
                etUrl.setText(url ?: "")
                updateNavButtons()
                CookieManager.getInstance().flush()
            }
        }

        webView.webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView, newProgress: Int) {
                if (newProgress < 100) {
                    progressWeb.visibility = View.VISIBLE
                    progressWeb.progress = newProgress
                } else {
                    progressWeb.visibility = View.GONE
                }
            }
        }

        webView.setDownloadListener(
            DownloadListener { url, userAgent, contentDisposition, mimeType, _ ->
                val fileName = URLUtil.guessFileName(url, contentDisposition, mimeType)
                val request = DownloadManager.Request(Uri.parse(url))
                request.setMimeType(mimeType)
                request.addRequestHeader("User-Agent", userAgent)
                request.setTitle(fileName)
                request.setNotificationVisibility(
                    DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED
                )
                request.setDestinationInExternalPublicDir(
                    Environment.DIRECTORY_DOWNLOADS, fileName
                )
                val dm = getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
                dm.enqueue(request)
                Toast.makeText(this, "Unduhan dimulai: $fileName", Toast.LENGTH_LONG).show()
            }
        )

        btnGo.setOnClickListener { loadFromAddressBar() }
        etUrl.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_GO) {
                loadFromAddressBar()
                true
            } else {
                false
            }
        }
        btnBack.setOnClickListener { if (webView.canGoBack()) webView.goBack() }
        btnForward.setOnClickListener { if (webView.canGoForward()) webView.goForward() }
        btnReload.setOnClickListener { webView.reload() }
        btnAskPage.setOnClickListener { askAboutCurrentPage() }
        btnSaveAccount.setOnClickListener { saveCurrentSiteAsAccount() }
        btnLinkHf.setOnClickListener { loadUrl("https://huggingface.co") }
        btnLinkGithub.setOnClickListener { loadUrl("https://github.com") }
        btnLinkGoogle.setOnClickListener { loadUrl("https://www.google.com") }

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (webView.canGoBack()) {
                    webView.goBack()
                } else {
                    isEnabled = false
                    onBackPressedDispatcher.onBackPressed()
                }
            }
        })

        if (savedInstanceState == null) {
            val startUrl = intent.getStringExtra(EXTRA_START_URL)
            loadUrl(startUrl ?: "https://huggingface.co")
        }
        updateNavButtons()
    }

    private fun loadFromAddressBar() {
        val raw = etUrl.text.toString().trim()
        if (raw.isEmpty()) return
        loadUrl(normalizeUrl(raw))
    }

    private fun normalizeUrl(raw: String): String {
        if (raw.startsWith("http://") || raw.startsWith("https://")) return raw
        if (raw.contains(" ") || !raw.contains(".")) {
            return "https://www.google.com/search?q=" + Uri.encode(raw)
        }
        return "https://$raw"
    }

    private fun loadUrl(url: String) {
        etUrl.setText(url)
        webView.loadUrl(url)
    }

    private fun updateNavButtons() {
        btnBack.isEnabled = webView.canGoBack()
        btnForward.isEnabled = webView.canGoForward()
    }

    private fun saveCurrentSiteAsAccount() {
        val url = webView.url
        if (url.isNullOrBlank()) {
            Toast.makeText(this, "Belum ada halaman yang dibuka", Toast.LENGTH_SHORT).show()
            return
        }
        val host = Uri.parse(url).host
        if (host.isNullOrBlank()) {
            Toast.makeText(this, "Alamat halaman tidak valid", Toast.LENGTH_SHORT).show()
            return
        }
        WebAccountStore.add(this, host, url)
        Toast.makeText(this, "Akun web disimpan: $host", Toast.LENGTH_SHORT).show()
    }

    private fun askAboutCurrentPage() {
        val url = webView.url
        if (url.isNullOrBlank()) {
            Toast.makeText(this, "Belum ada halaman yang dibuka", Toast.LENGTH_SHORT).show()
            return
        }
        val js = "(function(){var t=document.body?document.body.innerText:'';return t;})();"
        webView.evaluateJavascript(js) { result ->
            val rawText = try {
                JSONTokener(result).nextValue() as? String ?: ""
            } catch (e: Exception) {
                ""
            }
            val cleaned = rawText.replace(Regex("\\s+"), " ").trim()
            if (cleaned.isEmpty()) {
                Toast.makeText(
                    this, "Halaman ini tidak punya teks yang bisa dibaca", Toast.LENGTH_LONG
                ).show()
                return@evaluateJavascript
            }
            val pageText = if (cleaned.length > 4000) cleaned.substring(0, 4000) else cleaned
            val intent = Intent(this, MainActivity::class.java)
            intent.putExtra(MainActivity.EXTRA_PAGE_URL, url)
            intent.putExtra(MainActivity.EXTRA_PAGE_TEXT, pageText)
            intent.addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
            startActivity(intent)
            overridePendingTransition(0, 0)
        }
    }

    override fun onPause() {
        super.onPause()
        CookieManager.getInstance().flush()
    }

    companion object {
        const val EXTRA_START_URL = "start_url"
    }
}
