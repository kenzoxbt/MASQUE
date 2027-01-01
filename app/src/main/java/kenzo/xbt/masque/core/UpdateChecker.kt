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
    val abi: String,
    val fileName: String,
    val sizeBytes: Long,
    val sha256: String?,
)

object UpdateChecker {
    // Always the newest published (non-draft, non-prerelease) GitHub release.
    private const val LATEST_RELEASE_API =
        "https://api.github.com/repos/kenzoxbt/MASQUE/releases/latest"

    private val RELEASE_ABIS = setOf("armeabi-v7a", "arm64-v8a", "x86", "x86_64")

    suspend fun check(): AppUpdate? = withContext(Dispatchers.IO) {
        val connection = URL(LATEST_RELEASE_API).openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = 8_000
            connection.readTimeout = 8_000
            connection.useCaches = false
            connection.setRequestProperty("Accept", "application/vnd.github+json")
            connection.setRequestProperty("Cache-Control", "no-cache")
            connection.setRequestProperty("User-Agent", "MASQUE/${BuildConfig.VERSION_NAME}")
            if (connection.responseCode != HttpURLConnection.HTTP_OK) return@withContext null

            val json = JSONObject(connection.inputStream.bufferedReader().use { it.readText() })
            if (json.optBoolean("draft") || json.optBoolean("prerelease")) return@withContext null
            val latest = json.optString("tag_name").removePrefix("v").trim()
            val releaseUrl = json.optString("html_url").trim()
            if (latest.isBlank() || releaseUrl.isBlank()) return@withContext null
            if (compareVersions(latest, BuildConfig.VERSION_NAME) <= 0) return@withContext null

            val assets = json.optJSONArray("assets") ?: return@withContext null
            // Walk the device's ABI preference order and require an exact
            // MASQUE_<version>_[Full_]<abi>.apk asset for this edition. Exact matching matters:
            // "x86" is a substring of "x86_64", so contains() could pick
            // the wrong APK. Never fall back to the release page or another ABI.
            for (abi in Build.SUPPORTED_ABIS) {
                if (abi !in RELEASE_ABIS) continue
                val expectedName = if (BuildConfig.FULL_EDITION) "MASQUE_${latest}_Full_$abi.apk" else "MASQUE_${latest}_$abi.apk"
                for (index in 0 until assets.length()) {
                    val asset = assets.optJSONObject(index) ?: continue
                    if (!asset.optString("name").equals(expectedName, ignoreCase = true)) continue
                    val downloadUrl = asset.optString("browser_download_url").trim()
                    if (downloadUrl.isBlank()) continue
                    val digest = asset.optString("digest").trim()
                        .removePrefix("sha256:")
                        .takeIf { it.matches(Regex("[0-9a-fA-F]{64}")) }
                        ?.lowercase()
                    return@withContext AppUpdate(
                        version = latest,
                        releaseUrl = releaseUrl,
                        downloadUrl = downloadUrl,
                        abi = abi,
                        fileName = expectedName,
                        sizeBytes = asset.optLong("size", -1L),
                        sha256 = digest,
                    )
                }
            }
            null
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
