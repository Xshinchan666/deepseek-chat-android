package com.xshin.deepseekchat

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.text.Editable
import android.text.TextWatcher
import android.view.View
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.SeekBar
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.math.roundToInt

class MainActivity : AppCompatActivity() {

    private lateinit var tvStatus: TextView
    private lateinit var tvModelInfo: TextView
    private lateinit var etHfToken: EditText
    private lateinit var btnDownload: Button
    private lateinit var progressDownload: ProgressBar
    private lateinit var tvProgress: TextView
    private lateinit var btnPickFile: Button
    private lateinit var btnLoadModel: Button
    private lateinit var layoutModelPanel: LinearLayout
    private lateinit var btnToggleModel: Button
    private lateinit var btnResetChat: Button
    private lateinit var rvChat: RecyclerView
    private lateinit var etInput: EditText
    private lateinit var btnSend: Button
    private lateinit var btnStop: Button
    private lateinit var sbTemp: SeekBar
    private lateinit var tvTempValue: TextView
    private lateinit var sbMaxTokens: SeekBar
    private lateinit var tvMaxTokensValue: TextView
    private lateinit var spinnerCtx: Spinner

    private val chatAdapter = ChatAdapter()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val downloader = ModelDownloader()

    private var modelPath: String? = null
    private var isGenerating = false
    private var isDownloading = false

    private val prefs by lazy { getSharedPreferences("deepseekchat", Context.MODE_PRIVATE) }

    private val pickFileLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) copyPickedFile(uri)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        tvStatus = findViewById(R.id.tvStatus)
        tvModelInfo = findViewById(R.id.tvModelInfo)
        etHfToken = findViewById(R.id.etHfToken)
        btnDownload = findViewById(R.id.btnDownload)
        progressDownload = findViewById(R.id.progressDownload)
        tvProgress = findViewById(R.id.tvProgress)
        btnPickFile = findViewById(R.id.btnPickFile)
        btnLoadModel = findViewById(R.id.btnLoadModel)
        layoutModelPanel = findViewById(R.id.layoutModelPanel)
        btnToggleModel = findViewById(R.id.btnToggleModel)
        btnResetChat = findViewById(R.id.btnResetChat)
        rvChat = findViewById(R.id.rvChat)
        etInput = findViewById(R.id.etInput)
        btnSend = findViewById(R.id.btnSend)
        btnStop = findViewById(R.id.btnStop)
        sbTemp = findViewById(R.id.sbTemp)
        tvTempValue = findViewById(R.id.tvTempValue)
        sbMaxTokens = findViewById(R.id.sbMaxTokens)
        tvMaxTokensValue = findViewById(R.id.tvMaxTokensValue)
        spinnerCtx = findViewById(R.id.spinnerCtx)

        try {
            LlamaBridge.nativeInit()
        } catch (e: UnsatisfiedLinkError) {
            tvStatus.text = "Gagal memuat library native: ${e.message}"
        }

        rvChat.layoutManager = LinearLayoutManager(this)
        rvChat.adapter = chatAdapter

        tvModelInfo.text = "Model: ${ModelCatalog.displayName}\n" +
            "RAM disarankan: ${ModelCatalog.RAM_RECOMMENDED_GB} GB ke atas"

        // Token Hugging Face lama (kalau masih tersimpan di SharedPreferences
        // biasa) dipindahkan sekali ke penyimpanan terenkripsi.
        SecureTokenStore.migrateHfTokenFromLegacy(this, prefs)

        BottomNav.setup(this, BottomNav.TAB_CHAT)

        etHfToken.setText(SecureTokenStore.getHfToken(this) ?: "")
        etHfToken.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                SecureTokenStore.setHfToken(this@MainActivity, s?.toString() ?: "")
            }
        })

        val ctxOptions = listOf("1024", "2048", "4096")
        spinnerCtx.adapter = ArrayAdapter(
            this, android.R.layout.simple_spinner_dropdown_item, ctxOptions
        )
        val savedCtx = prefs.getInt("n_ctx", 2048)
        spinnerCtx.setSelection(ctxOptions.indexOf(savedCtx.toString()).coerceAtLeast(1))
        spinnerCtx.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(
                parent: AdapterView<*>?, view: View?, position: Int, id: Long
            ) {
                prefs.edit().putInt("n_ctx", ctxOptions[position].toInt()).apply()
            }

            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }

        sbTemp.max = 150
        sbTemp.progress = (prefs.getFloat("temperature", 0.7f) * 100).roundToInt()
        updateTempLabel()
        sbTemp.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                prefs.edit().putFloat("temperature", progress / 100f).apply()
                updateTempLabel()
            }

            override fun onStartTrackingTouch(seekBar: SeekBar?) {}
            override fun onStopTrackingTouch(seekBar: SeekBar?) {}
        })

        sbMaxTokens.max = 15
        sbMaxTokens.progress = ((prefs.getInt("max_tokens", 256) - 64) / 64).coerceIn(0, 15)
        updateMaxTokensLabel()
        sbMaxTokens.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                prefs.edit().putInt("max_tokens", 64 + progress * 64).apply()
                updateMaxTokensLabel()
            }

            override fun onStartTrackingTouch(seekBar: SeekBar?) {}
            override fun onStopTrackingTouch(seekBar: SeekBar?) {}
        })

        btnDownload.setOnClickListener { startDownload() }
        btnPickFile.setOnClickListener { pickFileLauncher.launch(arrayOf("*/*")) }
        btnLoadModel.setOnClickListener { onLoadModelClicked() }
        btnSend.setOnClickListener { onSendClicked() }
        btnStop.setOnClickListener { LlamaBridge.nativeStop() }
        btnToggleModel.setOnClickListener {
            setModelPanelExpanded(layoutModelPanel.visibility != View.VISIBLE)
        }
        btnResetChat.setOnClickListener {
            if (isGenerating) {
                Toast.makeText(this, "Tunggu jawaban selesai dulu", Toast.LENGTH_SHORT).show()
            } else {
                chatAdapter.clearAll()
            }
        }

        modelPath = prefs.getString("model_path", null)
        refreshModelPathFromDisk()
        updateStatus()
        handlePageIntent(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handlePageIntent(intent)
    }

    /**
     * Menerima teks halaman dari tab Browser (tombol "Tanya halaman") lalu
     * langsung mengirimkannya ke model lokal untuk diringkas. Dipanggil dari
     * onCreate dan onNewIntent; extra dihapus setelah dibaca supaya tidak
     * terkirim dua kali saat activity dibuat ulang.
     */
    private fun handlePageIntent(intent: Intent?) {
        val incoming = intent ?: return
        val pageUrl = incoming.getStringExtra(EXTRA_PAGE_URL) ?: return
        val pageText = incoming.getStringExtra(EXTRA_PAGE_TEXT) ?: return
        incoming.removeExtra(EXTRA_PAGE_URL)
        incoming.removeExtra(EXTRA_PAGE_TEXT)
        sendPageQuestion(pageUrl, pageText)
    }

    private fun sendPageQuestion(pageUrl: String, pageText: String) {
        if (isGenerating) {
            Toast.makeText(this, "Model sedang menjawab, tunggu sebentar", Toast.LENGTH_SHORT)
                .show()
            return
        }
        if (!LlamaBridge.nativeIsLoaded()) {
            Toast.makeText(
                this, "Muat model dulu sebelum bertanya soal halaman", Toast.LENGTH_LONG
            ).show()
            return
        }
        chatAdapter.addMessage(ChatMessage("user", "📄 Ringkas halaman: $pageUrl"))
        val history = chatAdapter.getMessages()
        val roles = arrayOf("system") + history.map { it.role }.toTypedArray()
        val pagePrompt = "Berikut isi halaman web $pageUrl " +
            "(dipotong ke 4000 karakter pertama):\n\n$pageText\n\n" +
            "Tolong ringkas halaman ini dalam Bahasa Indonesia: sebutkan poin-poin " +
            "pentingnya, lalu tanyakan apakah saya mau bertanya lebih lanjut tentang halaman ini."
        val contents = arrayOf(
            "Kamu adalah asisten AI yang membantu. Jawablah dengan jelas dan ringkas."
        ) + history.dropLast(1).map { it.content }.toTypedArray() + arrayOf(pagePrompt)
        chatAdapter.addMessage(ChatMessage("assistant", ""))
        scrollToBottom()
        runGeneration(roles, contents)
    }

    /**
     * Panel Model & Pengaturan: terbuka kalau belum ada file model,
     * tertutup (chat lega) kalau model sudah siap.
     */
    private fun setModelPanelExpanded(expanded: Boolean) {
        layoutModelPanel.visibility = if (expanded) View.VISIBLE else View.GONE
        btnToggleModel.text = if (expanded) "Model ▾" else "Model ▸"
    }

    private fun updateTempLabel() {
        tvTempValue.text = "Temperature: %.2f".format(sbTemp.progress / 100f)
    }

    private fun updateMaxTokensLabel() {
        tvMaxTokensValue.text = "Max token: ${64 + sbMaxTokens.progress * 64}"
    }

    private fun modelsDir(): File {
        return File(getExternalFilesDir(null), "DeepSeekChat/models").apply { mkdirs() }
    }

    private fun defaultModelFile(): File {
        return File(modelsDir(), ModelCatalog.FILE_NAME)
    }

    private fun refreshModelPathFromDisk() {
        val file = defaultModelFile()
        if (file.exists()) {
            modelPath = file.absolutePath
            prefs.edit().putString("model_path", modelPath).apply()
            tvStatus.text =
                "Model ${ModelCatalog.QUANT} sudah terunduh (${ModelCatalog.FILE_SIZE_LABEL}). Siap dimuat."
        } else if (modelPath != null && File(modelPath!!).exists()) {
            tvStatus.text = "Model lokal siap: ${File(modelPath!!).name}"
        } else {
            tvStatus.text = "Belum ada model. Unduh model di atas atau pilih file GGUF lokal."
        }
        setModelPanelExpanded(modelPath == null || !File(modelPath!!).exists())
        updateLoadButton()
    }

    private fun updateStatus() {
        if (LlamaBridge.nativeIsLoaded()) {
            tvStatus.text = "Model dimuat: ${LlamaBridge.nativeModelInfo()}"
            btnLoadModel.text = "Lepas model"
        } else {
            btnLoadModel.text = "Muat model"
        }
    }

    private fun updateLoadButton() {
        btnLoadModel.isEnabled = modelPath != null && File(modelPath!!).exists()
    }

    private fun startDownload() {
        if (isDownloading) {
            Toast.makeText(this, "Unduhan sedang berjalan", Toast.LENGTH_SHORT).show()
            return
        }
        val dest = defaultModelFile()
        if (dest.exists()) {
            Toast.makeText(this, "Model sudah terunduh", Toast.LENGTH_SHORT).show()
            return
        }
        val token = SecureTokenStore.getHfToken(this)?.takeIf { it.isNotBlank() }
        isDownloading = true
        btnDownload.isEnabled = false
        progressDownload.visibility = View.VISIBLE
        scope.launch(Dispatchers.IO) {
            try {
                val listener = object : ModelDownloader.ProgressListener {
                    override fun onProgress(
                        fileName: String, downloadedBytes: Long, totalBytes: Long
                    ) {
                        runOnUiThread {
                            if (totalBytes > 0) {
                                val percent = (downloadedBytes * 100 / totalBytes).toInt()
                                progressDownload.progress = percent
                                tvProgress.text = "$fileName: $percent% " +
                                    "(${formatBytes(downloadedBytes)} / ${formatBytes(totalBytes)})"
                            } else {
                                tvProgress.text = "$fileName: ${formatBytes(downloadedBytes)} terunduh"
                            }
                        }
                    }

                    override fun onFileDone(fileName: String) {
                        runOnUiThread { tvProgress.text = "$fileName selesai." }
                    }
                }
                downloader.download(ModelCatalog.DOWNLOAD_URL, dest, listener, token)
                withContext(Dispatchers.Main) {
                    modelPath = dest.absolutePath
                    prefs.edit().putString("model_path", modelPath).apply()
                    tvStatus.text =
                        "Model ${ModelCatalog.QUANT} selesai diunduh (${ModelCatalog.FILE_SIZE_LABEL}). Siap dimuat."
                    Toast.makeText(this@MainActivity, "Unduhan selesai", Toast.LENGTH_SHORT).show()
                    updateLoadButton()
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    val hint = if (e.message?.contains("401") == true) {
                        " Repo ini gated di Hugging Face — isi token Hugging Face di atas atau minta akses di halaman repo."
                    } else {
                        " File parsial tersimpan dan bisa dilanjutkan."
                    }
                    tvStatus.text = "Unduhan gagal: ${e.message}.$hint"
                    Toast.makeText(
                        this@MainActivity, "Unduhan gagal: ${e.message}", Toast.LENGTH_LONG
                    ).show()
                }
            } finally {
                withContext(Dispatchers.Main) {
                    isDownloading = false
                    btnDownload.isEnabled = true
                }
            }
        }
    }

    private fun copyPickedFile(uri: Uri) {
        val displayName = queryDisplayName(uri) ?: "model.gguf"
        val destDir = File(modelsDir(), "local").apply { mkdirs() }
        val dest = File(destDir, displayName)
        tvStatus.text = "Menyalin $displayName ..."
        scope.launch(Dispatchers.IO) {
            try {
                contentResolver.openInputStream(uri)?.use { input ->
                    FileOutputStream(dest).use { output ->
                        val buffer = ByteArray(1024 * 256)
                        var read: Int
                        while (input.read(buffer).also { read = it } != -1) {
                            output.write(buffer, 0, read)
                        }
                        output.flush()
                    }
                } ?: throw IllegalStateException("Tidak bisa membuka file")
                withContext(Dispatchers.Main) {
                    modelPath = dest.absolutePath
                    prefs.edit().putString("model_path", modelPath).apply()
                    tvStatus.text = "File lokal siap: $displayName"
                    updateLoadButton()
                    Toast.makeText(this@MainActivity, "File disalin", Toast.LENGTH_SHORT).show()
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    tvStatus.text = "Gagal menyalin file: ${e.message}"
                }
            }
        }
    }

    private fun queryDisplayName(uri: Uri): String? {
        contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (index >= 0) return cursor.getString(index)
                }
            }
        return null
    }

    private fun onLoadModelClicked() {
        if (LlamaBridge.nativeIsLoaded()) {
            LlamaBridge.nativeUnload()
            tvStatus.text = "Model dilepas."
            updateStatus()
            return
        }
        val path = modelPath
        if (path == null || !File(path).exists()) {
            Toast.makeText(this, "Pilih atau unduh model dulu", Toast.LENGTH_SHORT).show()
            return
        }
        val nCtx = prefs.getInt("n_ctx", 2048)
        val nThreads = Runtime.getRuntime().availableProcessors().coerceIn(2, 8)
        btnLoadModel.isEnabled = false
        tvStatus.text = "Memuat model, mohon tunggu (file besar bisa memakan waktu) ..."
        scope.launch(Dispatchers.Default) {
            val ok = try {
                LlamaBridge.nativeLoadModel(path, nCtx, nThreads)
            } catch (e: Exception) {
                false
            }
            withContext(Dispatchers.Main) {
                btnLoadModel.isEnabled = true
                if (ok) {
                    tvStatus.text = "Model dimuat: ${LlamaBridge.nativeModelInfo()}"
                    btnLoadModel.text = "Lepas model"
                    setModelPanelExpanded(false)
                    Toast.makeText(this@MainActivity, "Model berhasil dimuat", Toast.LENGTH_SHORT)
                        .show()
                } else {
                    tvStatus.text =
                        "Gagal memuat model. Kemungkinan RAM HP tidak cukup atau file rusak."
                    Toast.makeText(this@MainActivity, "Gagal memuat model", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    private fun onSendClicked() {
        if (isGenerating) return
        if (!LlamaBridge.nativeIsLoaded()) {
            Toast.makeText(this, "Muat model dulu sebelum chat", Toast.LENGTH_SHORT).show()
            return
        }
        val text = etInput.text.toString().trim()
        if (text.isEmpty()) return
        etInput.setText("")

        // Tangkap riwayat SEBELUM menambahkan balasan kosong, supaya pesan
        // asisten yang masih kosong tidak ikut terkirim ke model.
        chatAdapter.addMessage(ChatMessage("user", text))
        val history = chatAdapter.getMessages()
        val roles = arrayOf("system") + history.map { it.role }.toTypedArray()
        val contents = arrayOf(
            "Kamu adalah asisten AI yang membantu. Jawablah dengan jelas dan ringkas."
        ) + history.map { it.content }.toTypedArray()

        chatAdapter.addMessage(ChatMessage("assistant", ""))
        scrollToBottom()
        runGeneration(roles, contents)
    }

    /**
     * Menjalankan satu generasi ke model lokal dengan riwayat yang diberikan.
     * Dipakai bersama oleh kirim chat biasa dan "Tanya soal halaman".
     */
    private fun runGeneration(roles: Array<String>, contents: Array<String>) {
        if (isGenerating) return
        isGenerating = true
        btnSend.isEnabled = false

        val maxTokens = prefs.getInt("max_tokens", 256)
        val temperature = prefs.getFloat("temperature", 0.7f)

        scope.launch(Dispatchers.Default) {
            val callback = object : LlamaBridge.GenerationCallback {
                override fun onToken(piece: String) {
                    runOnUiThread {
                        chatAdapter.appendToLast(piece)
                        scrollToBottom()
                    }
                }

                override fun onDone() {
                    runOnUiThread { finishGeneration() }
                }

                override fun onError(message: String) {
                    runOnUiThread {
                        chatAdapter.appendToLast("\n[Gagal: $message]")
                        finishGeneration()
                    }
                }
            }
            try {
                LlamaBridge.nativeGenerate(
                    roles, contents, maxTokens, temperature, 0.9f, 40, callback
                )
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    chatAdapter.appendToLast("\n[Error: ${e.message}]")
                    finishGeneration()
                }
            }
        }
    }

    private fun finishGeneration() {
        isGenerating = false
        btnSend.isEnabled = true
        scrollToBottom()
    }

    private fun scrollToBottom() {
        val count = chatAdapter.itemCount
        if (count > 0) rvChat.smoothScrollToPosition(count - 1)
    }

    private fun formatBytes(bytes: Long): String {
        if (bytes < 1024) return "$bytes B"
        val kb = bytes / 1024.0
        if (kb < 1024) return "%.1f KB".format(kb)
        val mb = kb / 1024.0
        if (mb < 1024) return "%.1f MB".format(mb)
        val gb = mb / 1024.0
        return "%.2f GB".format(gb)
    }

    override fun onDestroy() {
        scope.cancel()
        try {
            LlamaBridge.nativeUnload()
        } catch (e: Exception) {
            // Abaikan: aplikasi sedang ditutup.
        }
        super.onDestroy()
    }

    companion object {
        const val EXTRA_PAGE_URL = "page_url"
        const val EXTRA_PAGE_TEXT = "page_text"
    }
}
