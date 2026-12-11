package com.xshin.deepseekchat

/**
 * Model default aplikasi: DeepSeek-V4-Pro-Qwen3.5-4B-UNCENSORED-heretic, Q4_K_M.
 *
 * Data diverifikasi dari Hugging Face API
 * pastdc/DeepSeek-V4-Pro-Qwen3.5-4B-UNCENSORED-heretic-GGUF (diperiksa 11 Desember 2026):
 * - arsitektur qwen35, total 4.326.350.848 parameter, context length native 262.144 token
 * - chat template ChatML (<|im_start|> ... <|im_end|>) dengan blok penalaran <think>
 * - token akhir generasi: <|im_end|>
 * - file Q4_K_M: 2.783.449.152 byte (2,59 GiB / 2,78 GB)
 * - lisensi Apache 2.0; model dasar xtools-at/DeepSeek-V4-Pro-Qwen3.5-4B-UNCENSORED-heretic,
 *   kuantisasi oleh mradermacher (unsloth)
 * - repo berstatus gated di Hugging Face (akses manual); unduhan anonim bisa gagal
 *   dengan HTTP 401 kalau akun belum diberi akses — aplikasi menyediakan kolom
 *   token Hugging Face opsional untuk kasus itu.
 *
 * Kuantisasi lain yang tersedia di repo yang sama (ukuran persis dari API):
 * Q2_K 1,96 GB — Q3_K_S 2,12 GB — Q3_K_M 2,32 GB — Q3_K_L 2,48 GB — IQ4_XS 2,59 GB —
 * Q4_K_S 2,63 GB — Q5_K_S 3,07 GB — Q5_K_M 3,16 GB — Q6_K 3,56 GB — Q8_0 4,61 GB —
 * f16 8,67 GB. Aplikasi ini memakai Q4_K_M sebagai default karena seimbang
 * antara kualitas dan ukuran untuk HP.
 */
object ModelCatalog {
    const val HF_REPO = "pastdc/DeepSeek-V4-Pro-Qwen3.5-4B-UNCENSORED-heretic-GGUF"
    const val BASE_MODEL = "xtools-at/DeepSeek-V4-Pro-Qwen3.5-4B-UNCENSORED-heretic"
    const val MODEL_NAME = "DeepSeek-V4-Pro-Qwen3.5-4B-UNCENSORED-heretic"
    const val QUANT = "Q4_K_M"
    const val FILE_NAME = "DeepSeek-V4-Pro-Qwen3.5-4B-UNCENSORED-heretic-Q4_K_M.gguf"
    const val FILE_SIZE_BYTES = 2783449152L
    const val FILE_SIZE_LABEL = "2,78 GB (2,59 GiB)"
    const val PARAMS = 4326350848L
    const val NATIVE_CONTEXT_LENGTH = 262144
    const val DOWNLOAD_URL =
        "https://huggingface.co/pastdc/DeepSeek-V4-Pro-Qwen3.5-4B-UNCENSORED-heretic-GGUF/resolve/main/DeepSeek-V4-Pro-Qwen3.5-4B-UNCENSORED-heretic-Q4_K_M.gguf"

    // Perkiraan RAM: bobot 2,59 GiB (mmap) + KV cache ±0,3 GB pada konteks 2048
    // (±0,6 GB pada 4096) + overhead runtime. HP 6 GB ke atas disarankan.
    const val RAM_RECOMMENDED_GB = 6
    const val RAM_MINIMUM_GB = 4

    val displayName: String
        get() = "$MODEL_NAME ($QUANT) — $FILE_SIZE_LABEL"
}
