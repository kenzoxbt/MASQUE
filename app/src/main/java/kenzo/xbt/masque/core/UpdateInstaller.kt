package kenzo.xbt.masque.core

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import kenzo.xbt.masque.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

object UpdateInstaller {
    suspend fun downloadAndInstall(context: Context, update: AppUpdate): Boolean {
        if (!context.packageManager.canRequestPackageInstalls()) {
            context.startActivity(
                Intent(
                    Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:${context.packageName}"),
                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
            return false
        }
        val apk = withContext(Dispatchers.IO) {
            val dir = File(context.cacheDir, "updates").apply { mkdirs() }
            // Drop stale downloads so an older APK can never be installed.
            dir.listFiles()?.forEach { if (it.name != update.fileName) it.delete() }
            val file = File(dir, update.fileName)
            val partial = File(dir, update.fileName + ".part")
            partial.delete()
            val connection = URL(update.downloadUrl).openConnection() as HttpURLConnection
            try {
                connection.connectTimeout = 15_000
                connection.readTimeout = 60_000
                connection.useCaches = false
                connection.setRequestProperty("User-Agent", "MASQUE/${BuildConfig.VERSION_NAME}")
                if (connection.responseCode !in 200..299) return@withContext null
                val digest = MessageDigest.getInstance("SHA-256")
                connection.inputStream.use { input ->
                    partial.outputStream().use { output ->
                        val buffer = ByteArray(64 * 1024)
                        while (true) {
                            val read = input.read(buffer)
                            if (read < 0) break
                            digest.update(buffer, 0, read)
                            output.write(buffer, 0, read)
                        }
                    }
                }
                if (update.sizeBytes > 0 && partial.length() != update.sizeBytes) {
                    partial.delete()
                    return@withContext null
                }
                val actualSha256 = digest.digest().joinToString("") { "%02x".format(it) }
                if (update.sha256 != null && !actualSha256.equals(update.sha256, ignoreCase = true)) {
                    partial.delete()
                    return@withContext null
                }
                if (!isInstallableUpdate(context, partial, update)) {
                    partial.delete()
                    return@withContext null
                }
                file.delete()
                if (!partial.renameTo(file)) {
                    partial.copyTo(file, overwrite = true)
                    partial.delete()
                }
                file
            } catch (_: Exception) {
                partial.delete()
                null
            } finally {
                connection.disconnect()
            }
        } ?: return false

        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", apk)
        context.startActivity(
            Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK),
        )
        return true
    }

    /** The downloaded file must be a newer MASQUE APK for this device. */
    private fun isInstallableUpdate(context: Context, apk: File, update: AppUpdate): Boolean {
        if (update.abi !in Build.SUPPORTED_ABIS) return false
        val flags = PackageManager.GET_SIGNING_CERTIFICATES
        val archive = context.packageManager.getPackageArchiveInfo(apk.absolutePath, flags)
            ?: return false
        if (archive.packageName != context.packageName) return false
        val archiveVersionCode = archive.longVersionCode
        if (archiveVersionCode <= BuildConfig.VERSION_CODE) return false
        if (archive.versionName != update.version) return false
        // Same signing certificate as the installed app, so Android accepts
        // it as an update of MASQUE rather than a different app.
        val installed = context.packageManager.getPackageInfo(context.packageName, flags)
        val archiveSigners = archive.signingInfo?.apkContentsSigners?.map { it.toByteArray().contentHashCode() }
        val installedSigners = installed.signingInfo?.apkContentsSigners?.map { it.toByteArray().contentHashCode() }
        return !archiveSigners.isNullOrEmpty() && archiveSigners == installedSigners
    }
}
