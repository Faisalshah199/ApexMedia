package com.apexmedia.player.engine.updater

import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.content.FileProvider
import com.apexmedia.player.BuildConfig
import com.apexmedia.player.core.common.DispatcherProvider
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import javax.inject.Inject
import javax.inject.Singleton

@Serializable
data class GitHubReleaseAsset(
    val name: String,
    @SerialName("browser_download_url") val downloadUrl: String,
    val size: Long = 0L
)

@Serializable
data class GitHubReleaseResponse(
    @SerialName("tag_name") val tagName: String,
    val name: String = "",
    val body: String = "",
    val assets: List<GitHubReleaseAsset> = emptyList()
)

data class AvailableRelease(
    val versionName: String,
    val title: String,
    val releaseNotes: String,
    val apkAsset: GitHubReleaseAsset,
    val checksumsAsset: GitHubReleaseAsset?
)

sealed interface SelfUpdateState {
    data object Idle : SelfUpdateState
    data object Checking : SelfUpdateState
    data class UpToDate(val currentVersion: String) : SelfUpdateState
    data class UpdateAvailable(val release: AvailableRelease) : SelfUpdateState
    data class Downloading(val release: AvailableRelease, val progressPercent: Int) : SelfUpdateState
    data class ReadyToInstall(val release: AvailableRelease, val apkFile: File, val sha256Verified: Boolean) : SelfUpdateState
    data class Error(val message: String) : SelfUpdateState
}

/**
 * Standing Dev Rule #1: Built-in One-Tap In-App Self-Update System connected to GitHub Releases.
 * - Strict user-initiated check (0 background polling, respects `offlineOnlyMode`).
 * - Compares SemVer tags (`v2.1.0` > `2.0.0`), selects matching ABI split (`arm64-v8a` / `armeabi-v7a` / `x86_64` / `universal`).
 * - Streams APK with progress, verifies SHA-256 against `SHA256SUMS.txt` when attached, and opens direct `FileProvider` install intent.
 */
@Singleton
class GitHubSelfUpdater @Inject constructor(
    @ApplicationContext private val context: Context,
    private val dispatchers: DispatcherProvider
) {

    private val _state = MutableStateFlow<SelfUpdateState>(SelfUpdateState.Idle)
    val state: StateFlow<SelfUpdateState> = _state.asStateFlow()

    suspend fun checkForUpdate(
        repoSlug: String = BuildConfig.GITHUB_UPDATE_REPO,
        currentVersion: String = BuildConfig.VERSION_NAME,
        offlineOnlyMode: Boolean = false
    ) = withContext(dispatchers.io) {
        if (offlineOnlyMode) {
            _state.value = SelfUpdateState.Error("Offline-only mode is enabled. Turn it off in Settings to check for updates.")
            return@withContext
        }
        val cleanSlug = repoSlug.trim().removePrefix("https://github.com/").trim('/')
        if (!cleanSlug.contains('/')) {
            _state.value = SelfUpdateState.Error("Invalid GitHub repository format. Expected owner/repo.")
            return@withContext
        }
        _state.value = SelfUpdateState.Checking
        runCatching {
            val apiUrl = "https://api.github.com/repos/$cleanSlug/releases/latest"
            val conn = (URL(apiUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "ApexMedia/${BuildConfig.VERSION_NAME}")
                connectTimeout = 10_000
                readTimeout = 10_000
            }
            try {
                val code = conn.responseCode
                if (code == 404) {
                    _state.value = SelfUpdateState.UpToDate(currentVersion)
                    return@withContext
                }
                if (code !in 200..299) {
                    throw IllegalStateException("GitHub API returned HTTP $code")
                }
                val body = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                val parsed = releaseJson.decodeFromString<GitHubReleaseResponse>(body)
                val remoteVersion = normalizeVersion(parsed.tagName)
                if (compareSemVer(remoteVersion, normalizeVersion(currentVersion)) <= 0) {
                    _state.value = SelfUpdateState.UpToDate(currentVersion)
                    return@withContext
                }
                val bestApk = selectBestAsset(parsed.assets, Build.SUPPORTED_ABIS.toList())
                    ?: throw IllegalStateException("No compatible APK asset found in release ${parsed.tagName}.")
                val sumsAsset = parsed.assets.firstOrNull {
                    it.name.contains("SHA256", ignoreCase = true) && it.name.endsWith(".txt", ignoreCase = true)
                }
                _state.value = SelfUpdateState.UpdateAvailable(
                    AvailableRelease(
                        versionName = remoteVersion,
                        title = parsed.name.ifBlank { "ApexMedia v$remoteVersion" },
                        releaseNotes = parsed.body.ifBlank { "Performance, playback, and feature updates." },
                        apkAsset = bestApk,
                        checksumsAsset = sumsAsset
                    )
                )
            } finally {
                conn.disconnect()
            }
        }.onFailure { err ->
            _state.value = SelfUpdateState.Error(err.localizedMessage ?: "Update check failed")
        }
    }

    suspend fun downloadAndVerifyUpdate(release: AvailableRelease): File? = withContext(dispatchers.io) {
        _state.value = SelfUpdateState.Downloading(release, 0)
        runCatching {
            val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
            // Remove older cached APKs
            updatesDir.listFiles()?.forEach { runCatching { it.delete() } }

            val targetFile = File(updatesDir, release.apkAsset.name.replace(Regex("[^a-zA-Z0-9._-]"), "_"))
            val conn = (URL(release.apkAsset.downloadUrl).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", "ApexMedia/${BuildConfig.VERSION_NAME}")
                connectTimeout = 15_000
                readTimeout = 30_000
            }
            val digest = MessageDigest.getInstance("SHA-256")
            try {
                if (conn.responseCode !in 200..299) {
                    throw IllegalStateException("APK download failed (HTTP ${conn.responseCode})")
                }
                val totalBytes = conn.contentLengthLong.takeIf { it > 0L } ?: release.apkAsset.size
                var downloaded = 0L
                conn.inputStream.use { input ->
                    FileOutputStream(targetFile).use { out ->
                        val buf = ByteArray(32 * 1024)
                        var lastPct = -1
                        while (true) {
                            val n = input.read(buf)
                            if (n <= 0) break
                            out.write(buf, 0, n)
                            digest.update(buf, 0, n)
                            downloaded += n
                            if (totalBytes > 0L) {
                                val pct = ((downloaded * 100L) / totalBytes).toInt().coerceIn(0, 100)
                                if (pct != lastPct) {
                                    lastPct = pct
                                    _state.value = SelfUpdateState.Downloading(release, pct)
                                }
                            }
                        }
                        out.flush()
                    }
                }
            } finally {
                conn.disconnect()
            }

            val actualSha256 = digest.digest().joinToString("") { "%02x".format(it) }
            var shaVerified = false
            val sumsAsset = release.checksumsAsset
            if (sumsAsset != null) {
                val expected = fetchExpectedSha256(sumsAsset.downloadUrl, release.apkAsset.name)
                if (expected != null) {
                    if (!expected.equals(actualSha256, ignoreCase = true)) {
                        runCatching { targetFile.delete() }
                        throw SecurityException("SHA-256 verification failed! Expected $expected, got $actualSha256")
                    }
                    shaVerified = true
                }
            }

            _state.value = SelfUpdateState.ReadyToInstall(release, targetFile, shaVerified)
            targetFile
        }.onFailure { err ->
            _state.value = SelfUpdateState.Error(err.localizedMessage ?: "Download failed")
        }.getOrNull()
    }

    fun buildInstallIntent(apkFile: File): Intent {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", apkFile)
        return Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    fun canRequestPackageInstalls(): Boolean = context.packageManager.canRequestPackageInstalls()

    fun reset() {
        _state.value = SelfUpdateState.Idle
    }

    private fun fetchExpectedSha256(url: String, assetFileName: String): String? = runCatching {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            instanceFollowRedirects = true
            connectTimeout = 8_000
            readTimeout = 8_000
        }
        try {
            if (conn.responseCode !in 200..299) return@runCatching null
            val content = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            parseSha256FromSums(content, assetFileName)
        } finally {
            conn.disconnect()
        }
    }.getOrNull()

    companion object {
        private val releaseJson = Json { ignoreUnknownKeys = true }

        fun normalizeVersion(raw: String): String =
            raw.trim().removePrefix("v").removePrefix("V").substringBefore('-')

        fun compareSemVer(a: String, b: String): Int {
            val partsA = normalizeVersion(a).split('.').map { it.toIntOrNull() ?: 0 }
            val partsB = normalizeVersion(b).split('.').map { it.toIntOrNull() ?: 0 }
            val maxLen = maxOf(partsA.size, partsB.size, 3)
            for (i in 0 until maxLen) {
                val va = partsA.getOrElse(i) { 0 }
                val vb = partsB.getOrElse(i) { 0 }
                if (va != vb) return va.compareTo(vb)
            }
            return 0
        }

        fun selectBestAsset(
            assets: List<GitHubReleaseAsset>,
            supportedAbis: List<String>
        ): GitHubReleaseAsset? {
            val apks = assets.filter { it.name.endsWith(".apk", ignoreCase = true) }
            if (apks.isEmpty()) return null
            for (abi in supportedAbis) {
                val normalized = abi.lowercase()
                val match = apks.firstOrNull { nameMatchesAbi(it.name, normalized) }
                if (match != null) return match
            }
            return apks.firstOrNull { it.name.contains("universal", ignoreCase = true) }
                ?: apks.firstOrNull { it.name.contains("release", ignoreCase = true) }
                ?: apks.first()
        }

        private fun nameMatchesAbi(assetName: String, abi: String): Boolean {
            val lower = assetName.lowercase()
            return when (abi) {
                "arm64-v8a" -> lower.contains("arm64-v8a") || lower.contains("arm64")
                "armeabi-v7a" -> lower.contains("armeabi-v7a") || lower.contains("armv7")
                "x86_64" -> lower.contains("x86_64") || lower.contains("x86-64")
                else -> lower.contains(abi)
            }
        }

        fun parseSha256FromSums(sumsText: String, targetFileName: String): String? {
            for (line in sumsText.lines()) {
                val trimmed = line.trim()
                if (trimmed.isEmpty()) continue
                val tokens = trimmed.split(Regex("""\s+"""))
                if (tokens.size >= 2) {
                    val hash = tokens[0].trim()
                    val fileRef = tokens.last().trim().removePrefix("*").substringAfterLast('/')
                    if (hash.length == 64 && fileRef.equals(targetFileName, ignoreCase = true)) {
                        return hash.lowercase()
                    }
                }
            }
            return null
        }
    }
}
