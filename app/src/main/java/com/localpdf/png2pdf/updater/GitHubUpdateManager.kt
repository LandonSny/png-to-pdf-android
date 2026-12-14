package com.localpdf.png2pdf.updater

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import com.localpdf.png2pdf.BuildConfig
import com.localpdf.png2pdf.logging.AppLogger
import com.localpdf.png2pdf.logging.LogTag
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

@Serializable
data class GitHubAsset(
    val name: String,
    @SerialName("browser_download_url") val browserDownloadUrl: String,
    val size: Long = 0L,
)

@Serializable
data class GitHubRelease(
    @SerialName("tag_name") val tagName: String,
    val name: String = "",
    val body: String = "",
    @SerialName("html_url") val htmlUrl: String = "",
    val prerelease: Boolean = false,
    val draft: Boolean = false,
    val assets: List<GitHubAsset> = emptyList(),
)

data class UpdateInfo(
    val versionName: String,
    val releaseNotes: String,
    val apkUrl: String,
    val apkFileName: String,
    val apkSizeBytes: Long,
    val expectedSha256: String?,
    val htmlUrl: String,
)

sealed class UpdateStatus {
    data object Idle : UpdateStatus()
    data object Checking : UpdateStatus()
    data class UpToDate(val currentVersion: String) : UpdateStatus()
    data class Available(val info: UpdateInfo) : UpdateStatus()
    data class Downloading(val progressPercent: Int) : UpdateStatus()
    data class ReadyToInstall(val apkFile: File) : UpdateStatus()
    data class Error(val message: String) : UpdateStatus()
}

object SemverComparator {
    fun isRemoteNewer(currentVersion: String, remoteTag: String): Boolean {
        val cur = parseParts(currentVersion) ?: return false
        val rem = parseParts(remoteTag) ?: return false

        for (i in 0 until 3) {
            if (rem.core[i] != cur.core[i]) {
                return rem.core[i] > cur.core[i]
            }
        }
        // Stable release is newer than prerelease with same X.Y.Z
        return cur.isPreRelease && !rem.isPreRelease
    }

    fun extractTagFromReleaseUrl(url: String): String? {
        val marker = "/releases/tag/"
        val idx = url.indexOf(marker)
        if (idx < 0) return null
        val tail = url.substring(idx + marker.length)
            .substringBefore('?')
            .substringBefore('#')
            .trim('/')
        return tail.ifBlank { null }
    }

    private data class ParsedSemver(val core: List<Int>, val isPreRelease: Boolean)

    private fun parseParts(raw: String): ParsedSemver? {
        val cleaned = raw.trim().removePrefix("v").removePrefix("V")
        val mainPart = cleaned.substringBefore('-').substringBefore('+')
        val isPre = cleaned.contains('-')
        val segments = mainPart.split('.')
        if (segments.isEmpty()) return null
        val nums = (0 until 3).map { idx ->
            segments.getOrNull(idx)?.toIntOrNull() ?: if (idx == 0) return null else 0
        }
        return ParsedSemver(nums, isPre)
    }
}

class GitHubUpdateManager(private val context: Context) {

    private val json = Json { ignoreUnknownKeys = true }

    suspend fun checkLatestRelease(): Result<UpdateInfo?> = withContext(Dispatchers.IO) {
        runCatching {
            val repo = BuildConfig.GITHUB_REPO
            if (repo.isBlank() || repo.startsWith("local-user/")) {
                AppLogger.debug(LogTag.UPDATER, "Skipping update check: placeholder repo '$repo'")
                return@runCatching null
            }

            AppLogger.info(LogTag.UPDATER, "Checking latest release on GitHub: $repo")
            val latestTag = resolveLatestTagViaRedirect(repo)
                ?: resolveLatestTagViaApi(repo)
                ?: return@runCatching null

            val remoteVersion = latestTag.trim().removePrefix("v").removePrefix("V")
            if (!SemverComparator.isRemoteNewer(BuildConfig.VERSION_NAME, latestTag)) {
                AppLogger.info(
                    LogTag.UPDATER,
                    "Up to date (current=${BuildConfig.VERSION_NAME}, remote=$latestTag)"
                )
                return@runCatching null
            }

            val apkFileName = "PNG2PDF-$latestTag.apk"
            val apkUrl = "https://github.com/$repo/releases/download/$latestTag/$apkFileName"
            val checksumsUrl = "https://github.com/$repo/releases/download/$latestTag/checksums.txt"
            val htmlUrl = "https://github.com/$repo/releases/tag/$latestTag"

            val expectedSha = runCatching {
                val txt = httpGetString(checksumsUrl)
                parseSha256ForFile(txt, apkFileName)
            }.getOrNull()

            UpdateInfo(
                versionName = remoteVersion,
                releaseNotes = "",
                apkUrl = apkUrl,
                apkFileName = apkFileName,
                apkSizeBytes = 0L,
                expectedSha256 = expectedSha,
                htmlUrl = htmlUrl,
            )
        }.onFailure {
            AppLogger.warn(LogTag.UPDATER, "Update check failed: ${it.message}")
        }
    }

    suspend fun downloadAndVerifyApk(
        info: UpdateInfo,
        onProgress: (Int) -> Unit,
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
            updatesDir.listFiles()?.forEach { it.delete() }
            val outFile = File(updatesDir, info.apkFileName)

            AppLogger.info(LogTag.UPDATER, "Downloading update APK from ${info.apkUrl}")
            val conn = (URL(info.apkUrl).openConnection() as HttpURLConnection).apply {
                connectTimeout = 15_000
                readTimeout = 30_000
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", "PNG2PDF-Android/${BuildConfig.VERSION_NAME}")
            }

            try {
                val code = conn.responseCode
                if (code !in 200..299) {
                    throw IllegalStateException("HTTP $code while downloading APK")
                }
                val total = conn.contentLengthLong.takeIf { it > 0 } ?: info.apkSizeBytes
                var downloaded = 0L
                val digest = MessageDigest.getInstance("SHA-256")

                conn.inputStream.use { input ->
                    FileOutputStream(outFile).use { output ->
                        val buf = ByteArray(16 * 1024)
                        while (true) {
                            val read = input.read(buf)
                            if (read <= 0) break
                            output.write(buf, 0, read)
                            digest.update(buf, 0, read)
                            downloaded += read
                            if (total > 0L) {
                                onProgress(((downloaded * 100L) / total).toInt().coerceIn(0, 100))
                            }
                        }
                    }
                }

                val actualSha = digest.digest().joinToString("") { "%02x".format(it) }
                if (!info.expectedSha256.isNullOrBlank() &&
                    !actualSha.equals(info.expectedSha256, ignoreCase = true)
                ) {
                    outFile.delete()
                    throw SecurityException(
                        "SHA-256 mismatch: expected ${info.expectedSha256}, got $actualSha"
                    )
                }

                AppLogger.info(LogTag.UPDATER, "Downloaded & verified ${outFile.name} (sha256=$actualSha)")
                outFile
            } finally {
                conn.disconnect()
            }
        }.onFailure {
            AppLogger.error(LogTag.UPDATER, "Update download failed", it)
        }
    }

    fun createInstallApkIntent(apkFile: File): Intent {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", apkFile)
        return Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    private fun resolveLatestTagViaRedirect(repo: String): String? {
        val latestWebUrl = "https://github.com/$repo/releases/latest"
        return runCatching {
            val conn = (URL(latestWebUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "HEAD"
                connectTimeout = 12_000
                readTimeout = 15_000
                instanceFollowRedirects = false
                setRequestProperty("User-Agent", "PNG2PDF-Android/${BuildConfig.VERSION_NAME}")
            }
            try {
                val code = conn.responseCode
                val location = conn.getHeaderField("Location")
                if (code in 300..399 && !location.isNullOrBlank()) {
                    SemverComparator.extractTagFromReleaseUrl(location)
                } else {
                    SemverComparator.extractTagFromReleaseUrl(conn.url.toString())
                }
            } finally {
                conn.disconnect()
            }
        }.onFailure { err ->
            AppLogger.debug(LogTag.UPDATER, "Web redirect check failed: ${err.message}")
        }.getOrNull()
    }

    private fun resolveLatestTagViaApi(repo: String): String? {
        val apiUrl = "https://api.github.com/repos/$repo/releases/latest"
        val body = httpGetString(apiUrl)
        val release = json.decodeFromString<GitHubRelease>(body)
        if (release.draft || release.prerelease) return null
        return release.tagName
    }

    private fun httpGetString(url: String): String {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 12_000
            readTimeout = 15_000
            instanceFollowRedirects = true
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("User-Agent", "PNG2PDF-Android/${BuildConfig.VERSION_NAME}")
        }
        return try {
            val code = conn.responseCode
            if (code !in 200..299) {
                throw IllegalStateException("GitHub HTTP $code")
            }
            conn.inputStream.bufferedReader().use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }

    private fun parseSha256ForFile(checksumsText: String, fileName: String): String? {
        return checksumsText.lineSequence()
            .map { it.trim() }
            .firstOrNull { line -> line.endsWith(fileName) }
            ?.split(Regex("\\s+"))
            ?.firstOrNull()
            ?.takeIf { it.length == 64 }
    }
}
