# DeepSeek Chat — Android

Aplikasi Android **native Kotlin** untuk menjalankan model bahasa GGUF **secara lokal di HP** memakai
[llama.cpp](https://github.com/ggml-org/llama.cpp) (v1.1.1) lewat JNI/CMake. Inferensi berjalan
sepenuhnya di perangkat, tanpa server dan tanpa API key.

Sejak versi 1.1, aplikasi ini juga punya **tab Browser** (WebView) dan **menu Akun**, supaya
fungsinya lebih mirip asisten seperti Muse: bisa menjelajah web, login ke akun-akunmu, lalu
bertanya ke model lokal tentang halaman yang sedang dibuka.

Model default: **DeepSeek-V4-Pro-Qwen3.5-4B-UNCENSORED-heretic, Q4_K_M** dari
[pastdc/DeepSeek-V4-Pro-Qwen3.5-4B-UNCENSORED-heretic-GGUF](https://huggingface.co/pastdc/DeepSeek-V4-Pro-Qwen3.5-4B-UNCENSORED-heretic-GGUF),
kuantisasi (oleh mradermacher/unsloth) dari model dasar
[xtools-at/DeepSeek-V4-Pro-Qwen3.5-4B-UNCENSORED-heretic](https://huggingface.co/xtools-at/DeepSeek-V4-Pro-Qwen3.5-4B-UNCENSORED-heretic),
berarsitektur **qwen35** dengan **4.326.350.848 parameter** dan context length native **262.144 token**.

## Jujur soal kebutuhan perangkat

Model ini jauh lebih ringan daripada model 35B — file defaultnya hanya **2,78 GB**. Data di bawah
diverifikasi dari Hugging Face API repo modelnya (diperiksa 11 Desember 2026):

| Kuantisasi | Ukuran file (satu file) |
|---|---:|
| Q2_K | 1,96 GB |
| Q3_K_S | 2,12 GB |
| Q3_K_M | 2,32 GB |
| Q3_K_L | 2,48 GB |
| IQ4_XS | 2,59 GB |
| Q4_K_S | 2,63 GB |
| **Q4_K_M (default)** | **2,78 GB (2.783.449.152 byte)** |
| Q5_K_S | 3,07 GB |
| Q5_K_M | 3,16 GB |
| Q6_K | 3,56 GB |
| Q8_0 | 4,61 GB |
| f16 | 8,67 GB |

**Kebutuhan untuk file default (Q4_K_M):**

- **Penyimpanan:** 2,78 GB ruang kosong (file tunggal, bukan shard).
- **RAM:** bobot model 2,59 GiB (dimuat dengan mmap) + KV cache sekitar ±0,3 GB pada konteks 2048
  (±0,6 GB pada konteks 4096) + overhead runtime. Total sekitar **4 GB** saat jalan.
  - HP dengan RAM **8 GB ke atas: aman**.
  - HP dengan RAM **6 GB: bisa**, tapi tutup aplikasi lain dulu.
  - HP dengan RAM **4 GB: mepet** — kemungkinan gagal memuat atau aplikasi ditutup sistem.
- Inferensi berjalan di **CPU saja** (tanpa GPU), jadi kecepatan tergantung prosesor HP.
  Perkiraan kasar: beberapa token per detik di HP kelas menengah.
- Context length native model adalah 262.144 token, tetapi aplikasi membatasi pilihan konteks
  ke 1024/2048/4096 supaya KV cache tetap muat di RAM HP.

Aplikasi ini juga bisa memuat **file GGUF lain yang lebih kecil** (misalnya model 0,5B–7B yang hanya
ratusan MB sampai beberapa GB) lewat tombol "Pilih file GGUF lokal". Aplikasi tidak mengunci ke satu
model saja.

**Catatan penting — repo gated:** repo model ini berstatus **gated** (akses manual) di Hugging Face.
Unduhan langsung dari aplikasi bisa gagal dengan **HTTP 401** kalau akunmu belum diberi akses oleh
pemilik repo. Kalau itu terjadi: isi kolom **Token Hugging Face** di aplikasi (token dibuat di
huggingface.co/settings/tokens setelah akunmu disetujui), atau minta akses di halaman repo, atau
unduh file GGUF-nya lewat browser lalu pilih lewat "Pilih file GGUF lokal".

**Catatan soal jawaban model:** model ini memakai template chat ChatML (`<|im_start|>` …
`<|im_end|>`) dan secara bawaan **berpikir dulu dalam blok `<think> … </think>`** sebelum menjawab.
Jadi balasan streaming akan menampilkan penalaran model terlebih dahulu, baru jawaban akhirnya.
Token akhir generasi adalah `<|im_end|>`. Model ini berlabel *uncensored* (ablasi penolakan):
jawaban bisa mengandung konten yang tidak disaring — gunakan dengan tanggung jawab.

## Fitur

### Tab Chat (utama)

- Unduh model default (Q4_K_M, 2,78 GB) dari Hugging Face dengan progress dan dukungan lanjutkan
  unduhan (*resume* via HTTP Range) kalau terputus. Kolom token Hugging Face opsional untuk repo gated.
- Pilih file GGUF lokal dari penyimpanan HP (disalin ke folder aplikasi).
- Layar chat: kirim pesan, jawaban model tampil **streaming** token demi token, tombol Stop.
- Pengaturan: temperature (0,00–1,50), max token (64–1024), ukuran konteks (1024/2048/4096).
- Template chat diambil dari model itu sendiri (`llama_chat_apply_template`); kalau model tidak
  punya template, dipakai format chat Qwen/ChatML (`<|im_start|>` … `<|im_end|>`).

### Tab Browser

Browser di dalam aplikasi (WebView) dengan address bar, tombol kembali/maju/muat ulang, dan
tautan cepat ke Hugging Face, GitHub, dan Google. Kata kunci yang diketik di address bar dicari
di Google. Unduhan file (misalnya file GGUF dari Hugging Face) dialihkan ke DownloadManager dan
tersimpan di folder Downloads HP.

Login ke akun-akunmu (GitHub, Hugging Face, Google, dan situs lainnya) langsung di tab ini.
Cookie dan data login disimpan persisten oleh WebView di HP, jadi kamu tetap login setelah
aplikasi ditutup dan dibuka lagi — seperti browser biasa di HP.

- **Tanya halaman:** tombol ini mengambil teks halaman yang sedang dibuka (dipotong ke 4000
  karakter pertama) lalu mengirimkannya ke model lokal di tab Chat untuk diringkas dalam
  Bahasa Indonesia. Model harus sudah dimuat dulu.
- **Simpan akun:** mencatat situs yang sedang dibuka ke menu Akun, supaya bisa dibuka lagi
  dengan sekali ketuk.

### Menu Akun

- **Token Hugging Face:** dipakai untuk mengunduh model dari repo gated. Disimpan terenkripsi
  (EncryptedSharedPreferences, kunci di Keystore HP). Kolom yang sama juga ada di tab Chat;
  keduanya membaca dan menulis tempat yang sama. Token lama yang masih tersimpan di
  SharedPreferences biasa dipindahkan otomatis ke penyimpanan terenkripsi saat aplikasi dibuka.
- **Token GitHub:** Personal Access Token (dibuat di github.com/settings/tokens, classic,
  scope `repo`). Dipakai aplikasi **hanya untuk membaca**: memeriksa apakah token valid dan
  menampilkan nama login GitHub-mu, serta melihat daftar repo milikmu. Aplikasi tidak membuat,
  mengubah, atau menghapus apa pun di GitHub lewat token ini.
- **Akun web:** daftar situs yang kamu simpan dari tab Browser. Setiap baris bisa dibuka lagi
  di tab Browser atau dihapus dari daftar.
- **Hapus semua data browser:** menghapus cache, riwayat, dan semua cookie browser di aplikasi
  ini — semua akun web ikut keluar. Token Hugging Face dan GitHub tidak ikut terhapus.

## Batasan yang jujur — ini bukan browser cloud seperti Muse

Aplikasi ini **bukan** Muse dan tidak punya server cloud di belakangnya:

- Browser di aplikasi ini adalah WebView yang berjalan **lokal di HP-mu**. Browsing, login,
  dan cookie semuanya tersimpan di HP, bukan di server mana pun.
- Aplikasi ini **tidak bisa** membuka browser di komputer lain, tidak bisa mengotomatisasi
  situs yang memakai verifikasi rumit, dan tidak bisa menjalankan tugas berjadwal di latar
  belakang seperti yang dilakukan Muse di cloud.
- Model lokal hanya tahu isi halaman yang kamu kirim lewat "Tanya halaman" — dia tidak bisa
  menjelajah web sendiri, tidak bisa mengklik, dan tidak bisa login sendiri. Semua login
  dilakukan manual olehmu di tab Browser.
- Kalau HP dimatikan atau aplikasi dihapus, sesi login web dan model yang terunduh ikut hilang
  (file model tersimpan di folder privat aplikasi).

## Cara pakai

1. Instal APK hasil build (lihat bawah).
2. Buka aplikasi, tekan **Unduh model**. Biarkan aplikasi tetap terbuka selama mengunduh. Kalau
   unduhan terputus, tekan lagi tombol yang sama — unduhan dilanjutkan dari posisi terakhir, bukan
   dari nol. Kalau unduhan gagal dengan HTTP 401, isi token Hugging Face di kolom yang tersedia
   (atau di menu Akun).
3. Setelah selesai, tekan **Muat model**. Kalau gagal, kemungkinan RAM HP tidak cukup atau file
   rusak (coba unduh ulang atau pakai kuantisasi yang lebih kecil).
4. Ketik pesan, tekan **Kirim**. Jawaban muncul streaming. Tekan **Stop** untuk menghentikan
   generasi di tengah jalan.
5. Pindah ke tab **Browser** untuk login ke akun-akunmu (misalnya Hugging Face supaya bisa
   mengunduh model gated, atau GitHub). Tekan **Simpan akun** untuk mencatat situs itu di
   menu Akun. Di menu **Akun**, isi token GitHub kalau mau memeriksa token dan melihat daftar
   repomu, dan token Hugging Face kalau unduhan model butuh token.
6. Untuk bertanya soal halaman web: buka halamannya di tab Browser, tekan **Tanya halaman** —
   aplikasi pindah ke tab Chat dan model langsung meringkas halaman itu.

File model tersimpan di folder privat aplikasi:
`Android/data/com.xshin.deepseekchat/files/DeepSeekChat/models/`.

## Build

Dibangun otomatis oleh GitHub Actions (`.github/workflows/build.yml`) setiap push ke `main`:

- Gradle 8.7, Android Gradle Plugin 8.5.2, Kotlin 2.0.21, NDK 27.0.12077973, CMake 3.22.1.
- llama.cpp **v1.1.1** diambil otomatis lewat CMake FetchContent (shallow clone).
- Hanya ABI `arm64-v8a` (HP Android 64-bit modern).
- Artefak: `app-debug` berisi `app-debug.apk`.

Build lokal:

```bash
./gradlew :app:assembleDebug
```

APK ada di `app/build/outputs/apk/debug/app-debug.apk`.

## Struktur proyek

```text
app/
  build.gradle.kts            # namespace com.xshin.deepseekchat, NDK/CMake, arm64-v8a,
                              # security-crypto (EncryptedSharedPreferences)
  src/main/
    AndroidManifest.xml       # INTERNET + largeHeap; MainActivity, BrowserActivity,
                              # AccountsActivity
    cpp/
      CMakeLists.txt          # FetchContent llama.cpp v1.1.1, library deepseekchat
      llama_jni.cpp           # JNI: init/load/unload/isLoaded/modelInfo/stop/generate
    java/com/xshin/deepseekchat/
      MainActivity.kt         # UI: unduh, pilih file, chat streaming, pengaturan,
                              # terima teks halaman dari tab Browser
      LlamaBridge.kt          # deklarasi JNI + callback generasi
      ModelCatalog.kt         # data model default (URL, ukuran, kebutuhan RAM)
      ModelDownloader.kt      # unduh HTTP dengan resume + token HF opsional
      ChatAdapter.kt          # RecyclerView pesan chat
      ChatMessage.kt          # data pesan (role + content)
      BrowserActivity.kt      # tab Browser: WebView, address bar, cookie persisten,
                              # Tanya halaman, Simpan akun, unduhan via DownloadManager
      AccountsActivity.kt     # menu Akun: token HF/GitHub, daftar repo, akun web,
                              # hapus data browser
      SecureTokenStore.kt     # token terenkripsi (EncryptedSharedPreferences)
      WebAccountStore.kt      # daftar situs akun web yang disimpan
      GitHubClient.kt         # GitHub API read-only (verifikasi token, daftar repo)
      BottomNav.kt            # bilah navigasi bawah Chat/Browser/Akun
    res/                      # layout (activity_main, activity_browser,
                              # activity_accounts, bottom_nav, item_web_account),
                              # string, tema, drawable gelembung chat
.github/workflows/build.yml  # CI GitHub Actions
```

## Catatan teknis

- Model dimuat dengan `mmap` (`LLAMA_LOAD_MODE_MMAP`), tanpa lapisan GPU (`n_gpu_layers = 0`).
- Prompt didekode dalam potongan 512 token lewat `llama_batch_ext` + `llama_process(DECODE)`
  (API llama.cpp v1.1.1; `llama_decode` sudah deprecated dan tidak dipakai).
- Sampler: top_k 40, top_p 0.9, min_p default, temperature dari pengaturan; greedy tidak dipakai
  kecuali temperature 0.
- Riwayat chat dikirim lengkap setiap kali (system prompt + semua pesan sebelumnya). Makin panjang
  riwayat, makin besar pemakaian KV cache — lepas dan muat ulang model kalau konteks terasa penuh.
- "Tanya halaman" memakai `WebView.evaluateJavascript` untuk membaca `document.body.innerText`
  halaman yang sedang dibuka; teks dibersihkan (spasi ganda digabung) dan dipotong ke 4000 karakter
  pertama supaya muat di konteks model. Halaman yang isinya hampir semua gambar/video atau yang
  memblokir JavaScript tidak punya teks yang bisa dibaca.
- Token disimpan dengan `EncryptedSharedPreferences` (AES256-SIV untuk kunci, AES256-GCM untuk
  nilai, kunci master AES256-GCM di Android Keystore). Kalau Keystore tidak tersedia di perangkat,
  dipakai SharedPreferences biasa sebagai cadangan.
- Pindah tab memakai `FLAG_ACTIVITY_REORDER_TO_FRONT`, jadi activity yang sudah ada dibawa ke
  depan — riwayat chat dan halaman browser tidak hilang saat pindah tab.
- Lisensi model: Apache 2.0.
