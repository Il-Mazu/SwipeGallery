package com.ilmazu.swipegallery.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

data class ReleaseInfo(
    val tagName: String,
    val notes: String,
    val apkDownloadUrl: String,
    val htmlUrl: String,
)

sealed class UpdateCheckResult {
    data class Available(val release: ReleaseInfo) : UpdateCheckResult()
    data object UpToDate : UpdateCheckResult()
    data class Error(val message: String) : UpdateCheckResult()
}

enum class InstallResult {
    LAUNCHED,
    NEEDS_PERMISSION,
    FAILED,
}

fun isNewerVersion(remoteTag: String, currentVersion: String): Boolean {
    fun parseParts(raw: String): List<Int> {
        val cleaned = raw.trim()
            .removePrefix("v")
            .removePrefix("V")
            .substringBefore('-')
            .substringBefore('+')
        if (cleaned.isBlank()) return emptyList()
        return cleaned.split('.').map { it.toIntOrNull() ?: 0 }
    }

    val remote = parseParts(remoteTag)
    val current = parseParts(currentVersion)
    if (remote.isEmpty() || current.isEmpty()) return false

    val maxLen = maxOf(remote.size, current.size)
    for (i in 0 until maxLen) {
        val r = remote.getOrElse(i) { 0 }
        val c = current.getOrElse(i) { 0 }
        if (r != c) return r > c
    }
    return false
}

object AppUpdater {
    private const val GITHUB_OWNER = "Il-Mazu"
    private const val GITHUB_REPO = "SwipeGallery"

    suspend fun checkLatestRelease(
        currentVersion: String,
        owner: String = GITHUB_OWNER,
        repo: String = GITHUB_REPO,
    ): UpdateCheckResult = withContext(Dispatchers.IO) {
        val endpoint = "https://api.github.com/repos/$owner/$repo/releases/latest"
        val connection = (URL(endpoint).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 8_000
            readTimeout = 10_000
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("User-Agent", "SwipeGallery-Android")
        }

        try {
            val code = connection.responseCode
            if (code == HttpURLConnection.HTTP_NOT_FOUND) {
                return@withContext UpdateCheckResult.UpToDate
            }
            if (code !in 200..299) {
                return@withContext UpdateCheckResult.Error("HTTP $code")
            }

            val body = connection.inputStream.bufferedReader().use { it.readText() }
            val json = JSONObject(body)
            val tagName = json.optString("tag_name")
            if (tagName.isBlank() || !isNewerVersion(tagName, currentVersion)) {
                return@withContext UpdateCheckResult.UpToDate
            }

            val assets = json.optJSONArray("assets")
            var apkUrl = ""
            if (assets != null) {
                for (i in 0 until assets.length()) {
                    val asset = assets.optJSONObject(i) ?: continue
                    val name = asset.optString("name")
                    if (name.endsWith(".apk", ignoreCase = true)) {
                        apkUrl = asset.optString("browser_download_url")
                        break
                    }
                }
            }
            if (apkUrl.isBlank()) {
                return@withContext UpdateCheckResult.UpToDate
            }

            UpdateCheckResult.Available(
                ReleaseInfo(
                    tagName = tagName,
                    notes = json.optString("body").ifBlank { "Nuova versione disponibile." },
                    apkDownloadUrl = apkUrl,
                    htmlUrl = json.optString("html_url"),
                )
            )
        } catch (e: Exception) {
            UpdateCheckResult.Error(e.message ?: "Errore di rete")
        } finally {
            connection.disconnect()
        }
    }

    suspend fun downloadApk(
        context: Context,
        downloadUrl: String,
        onProgress: (Float) -> Unit,
    ): File = withContext(Dispatchers.IO) {
        val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
        val targetFile = File(updatesDir, "SwipeGallery-update.apk")
        if (targetFile.exists()) {
            targetFile.delete()
        }

        val connection = (URL(downloadUrl).openConnection() as HttpURLConnection).apply {
            instanceFollowRedirects = true
            connectTimeout = 10_000
            readTimeout = 30_000
            setRequestProperty("User-Agent", "SwipeGallery-Android")
        }

        try {
            val code = connection.responseCode
            if (code !in 200..299) {
                throw IllegalStateException("Download fallito (HTTP $code)")
            }

            val totalBytes = connection.contentLengthLong
            var downloaded = 0L
            val buffer = ByteArray(16 * 1024)

            connection.inputStream.use { input ->
                FileOutputStream(targetFile).use { output ->
                    while (true) {
                        val read = input.read(buffer)
                        if (read <= 0) break
                        output.write(buffer, 0, read)
                        downloaded += read
                        if (totalBytes > 0L) {
                            onProgress((downloaded.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f))
                        } else {
                            onProgress(-1f)
                        }
                    }
                }
            }
            onProgress(1f)
            targetFile
        } finally {
            connection.disconnect()
        }
    }

    fun launchApkInstaller(context: Context, apkFile: File): InstallResult {
        if (!context.packageManager.canRequestPackageInstalls()) {
            val settingsIntent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}"),
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(settingsIntent)
            return InstallResult.NEEDS_PERMISSION
        }

        return try {
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                apkFile,
            )
            val installIntent = Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(installIntent)
            InstallResult.LAUNCHED
        } catch (_: Exception) {
            InstallResult.FAILED
        }
    }
}
