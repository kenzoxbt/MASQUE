package kenzo.xbt.masque.core

import android.os.Build
import kenzo.xbt.masque.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

data class AppUpdate(
    val version: String,
    val releaseUrl: String,
    val downloadUrl: String,
)

object UpdateChecker {
    private const val LATEST_RELEASE_API =
        "https://api.github.com/repos/kenzoxbt/MASQUE/releases/latest"

    suspend fun check(): AppUpdate? = withContext(Dispatchers.IO) {
        val connection = URL(LATEST_RELEASE_API).openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = 8_000
            connection.readTimeout = 8_000
            connection.setRequestProperty("Accept", "application/vnd.github+json")
            connection.setRequestProperty("User-Agent", "MASQUE/${BuildConfig.VERSION_NAME}")
            if (connection.responseCode != HttpURLConnection.HTTP_OK) return@withContext null

            val json = JSONObject(connection.inputStream.bufferedReader().use { it.readText() })
            val latest = json.optString("tag_name").removePrefix("v").trim()
            val releaseUrl = json.optString("html_url").trim()
            if (latest.isBlank() || releaseUrl.isBlank()) return@withContext null
            val assets = json.optJSONArray("assets")
            var downloadUrl = releaseUrl
            if (assets != null) {
                val abi = Build.SUPPORTED_ABIS.firstOrNull().orEmpty()
                for (index in 0 until assets.length()) {
                    val asset = assets.optJSONObject(index) ?: continue
                    if (asset.optString("name").contains(abi)) {
                        downloadUrl = asset.optString("browser_download_url").ifBlank { releaseUrl }
                        break
                    }
                }
            }
            if (compareVersions(latest, BuildConfig.VERSION_NAME) > 0) {
                AppUpdate(latest, releaseUrl, downloadUrl)
            } else {
                null
            }
        } catch (_: Exception) {
            null
        } finally {
            connection.disconnect()
        }
    }

    private fun compareVersions(left: String, right: String): Int {
        val leftParts = left.split('.', '-').map { it.toIntOrNull() ?: 0 }
        val rightParts = right.split('.', '-').map { it.toIntOrNull() ?: 0 }
        for (index in 0 until maxOf(leftParts.size, rightParts.size)) {
            val difference = leftParts.getOrElse(index) { 0 } - rightParts.getOrElse(index) { 0 }
            if (difference != 0) return difference
        }
        return 0
    }
}
