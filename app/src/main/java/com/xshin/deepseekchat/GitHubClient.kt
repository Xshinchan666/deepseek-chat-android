package com.xshin.deepseekchat

import java.io.BufferedReader
import java.net.HttpURLConnection
import java.net.URL
import org.json.JSONArray
import org.json.JSONObject

/**
 * Klien GitHub API (read-only) memakai Personal Access Token yang tersimpan
 * di SecureTokenStore.
 *
 * Hanya dua operasi: memeriksa token (GET /user, mengembalikan nama login)
 * dan mengambil daftar repo milik pengguna (GET /user/repos). Tidak ada
 * operasi tulis — aplikasi ini tidak membuat, mengubah, atau menghapus apa
 * pun di GitHub lewat token ini.
 */
object GitHubClient {

    data class RepoInfo(val name: String, val isPrivate: Boolean, val htmlUrl: String)

    private const val CONNECT_TIMEOUT_MS = 15000
    private const val READ_TIMEOUT_MS = 15000

    @Throws(Exception::class)
    fun verifyToken(token: String): String {
        val body = get("https://api.github.com/user", token)
        val login = JSONObject(body).optString("login", "")
        if (login.isBlank()) throw Exception("Respons GitHub tidak berisi nama login")
        return login
    }

    @Throws(Exception::class)
    fun listRepos(token: String): List<RepoInfo> {
        val body = get("https://api.github.com/user/repos?per_page=100&sort=updated", token)
        val array = JSONArray(body)
        val repos = mutableListOf<RepoInfo>()
        for (i in 0 until array.length()) {
            val obj = array.getJSONObject(i)
            repos.add(
                RepoInfo(
                    name = obj.optString("name", "?"),
                    isPrivate = obj.optBoolean("private", false),
                    htmlUrl = obj.optString("html_url", "")
                )
            )
        }
        return repos
    }

    @Throws(Exception::class)
    private fun get(urlString: String, token: String): String {
        val url = URL(urlString)
        val connection = url.openConnection() as HttpURLConnection
        try {
            connection.requestMethod = "GET"
            connection.connectTimeout = CONNECT_TIMEOUT_MS
            connection.readTimeout = READ_TIMEOUT_MS
            connection.setRequestProperty("Accept", "application/vnd.github+json")
            connection.setRequestProperty("Authorization", "Bearer $token")
            connection.setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val body = stream?.bufferedReader()?.use(BufferedReader::readText) ?: ""
            if (code !in 200..299) {
                val message = try {
                    JSONObject(body).optString("message", body)
                } catch (e: Exception) {
                    body
                }
                throw Exception("HTTP $code: $message")
            }
            return body
        } finally {
            connection.disconnect()
        }
    }
}
