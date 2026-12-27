package com.apexmedia.player.engine.updater

import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.FileProvider
import com.apexmedia.player.BuildConfig
import com.apexmedia.player.core.common.DispatcherProvider
import com.apexmedia.player.core.diagnostics.AppDiagnosticsLog
import com.apexmedia.player.core.model.UpdateChannel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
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
import java.net.URI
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
    val prerelease: Boolean = false,
    val draft: Boolean = false,
    val assets: List<GitHubReleaseAsset> = emptyList()
)

data class AvailableRelease(
    val versionName: String,
    val title: String,
    val releaseNotes: String,
    val isPrerelease: Boolean = false,
    val apkAsset: GitHubReleaseAsset,
    val checksumsAsset: GitHubReleaseAsset?
)

data class ApkVerificationResult(
    val valid: Boolean,
    val errorReason: String? = null
)

sealed interface SelfUpdateState {
    data object Idle : SelfUpdateState
    data object Checking : SelfUpdateState
    data class UpToDate(
        val currentVersion: String,
        val recentReleases: List<AvailableRelease> = emptyList()
    ) : SelfUpdateState
    data class UpdateAvailable(
        val release: AvailableRelease,
        val recentReleases: List<AvailableRelease> = emptyList()
    ) : SelfUpdateState
    data class Downloading(val release: AvailableRelease, val progressPercent: Int) : SelfUpdateState
    data class ReadyToInstall(val release: AvailableRelease, val apkFile: File, val sha256Verified: Boolean) : SelfUpdateState
    data class Error(val message: String) : SelfUpdateState
}

/**
 * Hardened One-Tap GitHub Releases In-App Self-Updater (enabled only in `direct` flavor):
 * - Locks official repository source in release builds & enforces strict HTTPS GitHub hosts only.
 * - Supports Stable & Beta channels, in-app release changelog viewing, and verified Rollback list.
 * - Requires mandatory SHA-256 verification against attached `SHA256SUMS.txt`.
 * - Verifies downloaded APK packageName, versionCode (anti-downgrade unless rollback), and
 *   matching signing certificate SHA-256 before launching `FileProvider` install intent.
 */
@Singleton
class GitHubSelfUpdater @Inject constructor(
    @ApplicationContext private val context: Context,
    private val dispatchers: DispatcherProvider
) {

    private val _state = MutableStateFlow<SelfUpdateState>(SelfUpdateState.Idle)
    val state: StateFlow<SelfUpdateState> = _state.asStateFlow()

    @Volatile
    private var activeDownloadJob: Job? = null

    fun isDownloadActive(): Boolean = _state.value is SelfUpdateState.Downloading

    fun cancelActiveDownload() {
        activeDownloadJob?.cancel(CancellationException("Cancelled by user"))
        activeDownloadJob = null
        if (_state.value is SelfUpdateState.Downloading) {
            _state.value = SelfUpdateState.Idle
        }
    }

    suspend fun checkForUpdate(
        repoSlug: String = BuildConfig.GITHUB_UPDATE_REPO,
        currentVersion: String = BuildConfig.VERSION_NAME,
        offlineOnlyMode: Boolean = false,
        channel: UpdateChannel = UpdateChannel.STABLE
    ) = withContext(dispatchers.io) {
        if (!BuildConfig.ENABLE_SELF_UPDATER) {
            _state.value = SelfUpdateState.Error("In-app self-updates are managed by Google Play in this build.")
            return@withContext
        }
        if (offlineOnlyMode) {
            _state.value = SelfUpdateState.Error("Offline-only mode is enabled. Turn it off in Settings to check for updates.")
            return@withContext
        }
        // Release builds strictly lock the official update source
        val effectiveSlug = if (BuildConfig.DEBUG && repoSlug.isNotBlank()) {
            repoSlug.trim().removePrefix("https://github.com/").trim('/')
        } else {
            BuildConfig.GITHUB_UPDATE_REPO.trim().removePrefix("https://github.com/").trim('/')
        }
        if (!effectiveSlug.contains('/')) {
            _state.value = SelfUpdateState.Error("Invalid GitHub repository format. Expected owner/repo.")
            return@withContext
        }
        _state.value = SelfUpdateState.Checking
        try {
            val apiUrl = "https://api.github.com/repos/$effectiveSlug/releases?per_page=10"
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
                val rawReleases = releaseJson.decodeFromString<List<GitHubReleaseResponse>>(body)
                    .filter { !it.draft }
                    .filter { channel == UpdateChannel.BETA || !it.prerelease }

                val mapped = rawReleases.mapNotNull { rel ->
                    val bestApk = selectBestAsset(rel.assets, Build.SUPPORTED_ABIS.toList()) ?: return@mapNotNull null
                    val sumsAsset = rel.assets.firstOrNull {
                        it.name.contains("SHA256", ignoreCase = true) && it.name.endsWith(".txt", ignoreCase = true)
                    }
                    AvailableRelease(
                        versionName = normalizeVersion(rel.tagName),
                        title = rel.name.ifBlank { "ApexMedia v${normalizeVersion(rel.tagName)}" },
                        releaseNotes = rel.body.ifBlank { "Performance, playback, and security updates." },
                        isPrerelease = rel.prerelease,
                        apkAsset = bestApk,
                        checksumsAsset = sumsAsset
                    )
                }

                val latest = mapped.firstOrNull()
                if (latest == null || compareSemVer(latest.versionName, normalizeVersion(currentVersion)) <= 0) {
                    _state.value = SelfUpdateState.UpToDate(currentVersion, recentReleases = mapped)
                    return@withContext
                }
                _state.value = SelfUpdateState.UpdateAvailable(latest, recentReleases = mapped)
            } finally {
                conn.disconnect()
            }
        } catch (err: Throwable) {
            AppDiagnosticsLog.record("SelfUpdater", "Update check failed", err, "WARN")
            _state.value = SelfUpdateState.Error(err.localizedMessage ?: "Update check failed")
        }
    }

    suspend fun downloadAndVerifyUpdate(
        release: AvailableRelease,
        allowRollback: Boolean = false
    ): File? = withContext(dispatchers.io) {
        if (!BuildConfig.ENABLE_SELF_UPDATER) {
            _state.value = SelfUpdateState.Error("In-app APK downloads are disabled in this flavor.")
            return@withContext null
        }
        if (!isTrustedReleaseUrl(release.apkAsset.downloadUrl)) {
            _state.value = SelfUpdateState.Error("Blocked untrusted download host. Only official HTTPS GitHub Releases are allowed.")
            return@withContext null
        }
        val sumsAsset = release.checksumsAsset
        if (sumsAsset == null || !isTrustedReleaseUrl(sumsAsset.downloadUrl)) {
            _state.value = SelfUpdateState.Error("Update rejected: signed SHA256SUMS.txt checksum manifest is required.")
            return@withContext null
        }

        _state.value = SelfUpdateState.Downloading(release, 0)
        try {
            val expectedSha = fetchExpectedSha256(sumsAsset.downloadUrl, release.apkAsset.name)
                ?: throw SecurityException("Checksum entry missing for ${release.apkAsset.name} in SHA256SUMS.txt.")

            val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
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
                val finalUrl = conn.url?.toString().orEmpty()
                if (finalUrl.isNotBlank() && !isTrustedReleaseUrl(finalUrl)) {
                    throw SecurityException("Blocked redirect to untrusted host.")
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

            // 1. Mandatory SHA-256 integrity check
            val actualSha256 = digest.digest().joinToString("") { "%02x".format(it) }
            if (!expectedSha.equals(actualSha256, ignoreCase = true)) {
                runCatching { targetFile.delete() }
                throw SecurityException("SHA-256 verification failed! Package corrupted or tampered.")
            }

            // 2. Verify APK packageName, versionCode, and matching signing certificate
            val apkCheck = verifyDownloadedApkIntegrity(targetFile, allowRollback = allowRollback)
            if (!apkCheck.valid) {
                runCatching { targetFile.delete() }
                throw SecurityException(apkCheck.errorReason ?: "APK signature/package verification failed.")
            }

            _state.value = SelfUpdateState.ReadyToInstall(release, targetFile, sha256Verified = true)
            targetFile
        } catch (ce: CancellationException) {
            _state.value = SelfUpdateState.Idle
            throw ce
        } catch (err: Throwable) {
            AppDiagnosticsLog.record("SelfUpdater", "Download/verify failed", err, "ERROR")
            _state.value = SelfUpdateState.Error(err.localizedMessage ?: "Download verification failed")
            null
        }
    }

    fun verifyDownloadedApkIntegrity(apkFile: File, allowRollback: Boolean = false): ApkVerificationResult {
        val pm = context.packageManager
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            PackageManager.GET_SIGNING_CERTIFICATES
        } else {
            @Suppress("DEPRECATION")
            PackageManager.GET_SIGNATURES
        }
        val archiveInfo: PackageInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.getPackageArchiveInfo(apkFile.absolutePath, PackageManager.PackageInfoFlags.of(flags.toLong()))
        } else {
            @Suppress("DEPRECATION")
            pm.getPackageArchiveInfo(apkFile.absolutePath, flags)
        } ?: return ApkVerificationResult(false, "Unable to parse downloaded APK archive.")

        val installedInfo: PackageInfo? = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageInfo(context.packageName, PackageManager.PackageInfoFlags.of(flags.toLong()))
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageInfo(context.packageName, flags)
            }
        }.getOrNull()

        val archiveVersionCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            archiveInfo.longVersionCode
        } else {
            @Suppress("DEPRECATION")
            archiveInfo.versionCode.toLong()
        }
        val installedVersionCode = BuildConfig.VERSION_CODE.toLong()

        val archiveCerts = extractCertSha256Set(archiveInfo)
        val installedCerts = installedInfo?.let { extractCertSha256Set(it) }.orEmpty()

        return evaluateApkMetadata(
            expectedPackageName = context.packageName,
            archivePackageName = archiveInfo.packageName,
            installedVersionCode = installedVersionCode,
            archiveVersionCode = archiveVersionCode,
            installedCertSha256s = installedCerts,
            archiveCertSha256s = archiveCerts,
            allowRollback = allowRollback
        )
    }

    private fun extractCertSha256Set(info: PackageInfo): Set<String> {
        val rawSigs = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            info.signingInfo?.apkContentsSigners?.toList().orEmpty()
        } else {
            @Suppress("DEPRECATION")
            info.signatures?.toList().orEmpty()
        }
        val sha = MessageDigest.getInstance("SHA-256")
        return rawSigs.map { sig ->
            sha.digest(sig.toByteArray()).joinToString("") { "%02x".format(it) }
        }.toSet()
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

    private fun fetchExpectedSha256(url: String, assetFileName: String): String? = try {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            instanceFollowRedirects = true
            connectTimeout = 8_000
            readTimeout = 8_000
        }
        try {
            if (conn.responseCode !in 200..299) null
            else {
                val content = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                parseSha256FromSums(content, assetFileName)
            }
        } finally {
            conn.disconnect()
        }
    } catch (err: Throwable) {
        AppDiagnosticsLog.record("SelfUpdater", "Failed fetching SHA256SUMS.txt", err, "WARN")
        null
    }

    companion object {
        private val releaseJson = Json { ignoreUnknownKeys = true }

        private val ALLOWED_HOSTS = setOf(
            "github.com",
            "api.github.com",
            "objects.githubusercontent.com",
            "release-assets.githubusercontent.com"
        )

        fun isTrustedReleaseUrl(url: String): Boolean {
            val uri = runCatching { URI(url.trim()) }.getOrNull() ?: return false
            if (!uri.scheme.equals("https", ignoreCase = true)) return false
            val host = uri.host?.lowercase() ?: return false
            return host in ALLOWED_HOSTS || host.endsWith(".githubusercontent.com")
        }

        fun evaluateApkMetadata(
            expectedPackageName: String,
            archivePackageName: String?,
            installedVersionCode: Long,
            archiveVersionCode: Long,
            installedCertSha256s: Set<String>,
            archiveCertSha256s: Set<String>,
            allowRollback: Boolean = false
        ): ApkVerificationResult {
            val baseExpected = expectedPackageName.removeSuffix(".debug")
            if (archivePackageName != expectedPackageName && archivePackageName != baseExpected) {
                return ApkVerificationResult(
                    false,
                    "Package ID mismatch: expected $expectedPackageName, got $archivePackageName."
                )
            }
            if (!allowRollback && archiveVersionCode <= installedVersionCode) {
                return ApkVerificationResult(
                    false,
                    "Downgrade blocked: archive versionCode ($archiveVersionCode) <= installed ($installedVersionCode)."
                )
            }
            if (installedCertSha256s.isNotEmpty()) {
                if (archiveCertSha256s.isEmpty() || archiveCertSha256s.intersect(installedCertSha256s).isEmpty()) {
                    return ApkVerificationResult(
                        false,
                        "Signing certificate mismatch: downloaded APK was not signed by the official release key."
                    )
                }
            }
            return ApkVerificationResult(true)
        }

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
