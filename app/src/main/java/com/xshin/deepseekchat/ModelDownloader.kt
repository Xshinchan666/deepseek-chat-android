package com.xshin.deepseekchat

import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/**
 * Pengunduh file besar dengan dukungan lanjutkan unduhan (HTTP Range).
 *
 * Unduhan ditulis ke file "<nama>.part"; kalau terputus atau aplikasi ditutup,
 * pemanggilan download() berikutnya melanjutkan dari byte terakhir, bukan dari nol.
 * File tujuan baru dianggap selesai setelah ".part" diganti namanya menjadi nama akhir.
 * Harus dipanggil dari thread background.
 */
class ModelDownloader {

    interface ProgressListener {
        fun onProgress(fileName: String, downloadedBytes: Long, totalBytes: Long)
        fun onFileDone(fileName: String)
    }

    @Volatile
    var cancelled = false

    fun cancel() {
        cancelled = true
    }

    @Throws(IOException::class)
    fun download(
        url: String,
        destFile: File,
        listener: ProgressListener,
        authToken: String? = null
    ) {
        cancelled = false
        val partFile = File(destFile.absolutePath + ".part")
        var downloaded = if (partFile.exists()) partFile.length() else 0L

        var connection = openConnection(url, downloaded, authToken)
        var code = connection.responseCode
        if (code == 416) { // HTTP 416 Requested Range Not Satisfiable (tidak ada konstanta ini di HttpURLConnection)
            // File di server lebih kecil dari posisi lanjutkan: mulai dari nol.
            partFile.delete()
            downloaded = 0L
            connection.disconnect()
            connection = openConnection(url, 0L, authToken)
            code = connection.responseCode
        }
        if (code != HttpURLConnection.HTTP_OK && code != HttpURLConnection.HTTP_PARTIAL) {
            connection.disconnect()
            throw IOException("HTTP $code saat mengunduh $url")
        }
        val resumeSupported = code == HttpURLConnection.HTTP_PARTIAL
        if (!resumeSupported && downloaded > 0L) {
            // Server mengabaikan Range dan mengirim ulang dari awal.
            partFile.delete()
            downloaded = 0L
        }
        val contentLength = connection.contentLengthLong
        val total = if (contentLength > 0) contentLength + downloaded else -1L

        try {
            connection.inputStream.use { input ->
                FileOutputStream(partFile, downloaded > 0L).use { output ->
                    val buffer = ByteArray(1024 * 256)
                    var read: Int
                    var lastReport = System.currentTimeMillis()
                    while (true) {
                        if (cancelled) throw IOException("Unduhan dibatalkan")
                        read = input.read(buffer)
                        if (read == -1) break
                        output.write(buffer, 0, read)
                        downloaded += read
                        val now = System.currentTimeMillis()
                        if (now - lastReport > 400) {
                            lastReport = now
                            listener.onProgress(destFile.name, downloaded, total)
                        }
                    }
                    output.flush()
                }
            }
        } finally {
            connection.disconnect()
        }

        listener.onProgress(destFile.name, downloaded, total)
        if (!partFile.renameTo(destFile)) {
            partFile.copyTo(destFile, overwrite = true)
            partFile.delete()
        }
        listener.onFileDone(destFile.name)
    }

    private fun openConnection(
        url: String,
        fromBytes: Long,
        authToken: String? = null
    ): HttpURLConnection {
        val connection = URL(url).openConnection() as HttpURLConnection
        connection.connectTimeout = 30000
        connection.readTimeout = 60000
        connection.setRequestProperty("User-Agent", "DeepSeekChat-Android/1.0")
        connection.setRequestProperty("Accept", "*/*")
        if (!authToken.isNullOrBlank()) {
            connection.setRequestProperty("Authorization", "Bearer ${authToken.trim()}")
        }
        if (fromBytes > 0) {
            connection.setRequestProperty("Range", "bytes=$fromBytes-")
        }
        return connection
    }
}
