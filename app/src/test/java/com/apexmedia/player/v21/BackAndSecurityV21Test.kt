package com.apexmedia.player.v21

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.apexmedia.player.core.common.DispatcherProvider
import com.apexmedia.player.core.diagnostics.AppDiagnosticsLog
import com.apexmedia.player.core.model.BackBehaviorMode
import com.apexmedia.player.core.model.PlaybackMode
import com.apexmedia.player.core.security.BackupCrypto
import com.apexmedia.player.core.security.VaultAuthHelper
import com.apexmedia.player.core.security.VaultLockoutStatus
import com.apexmedia.player.engine.network.CleartextHttpPolicy
import com.apexmedia.player.engine.network.WifiDropServer
import com.apexmedia.player.engine.playback.BackAndQuitPolicy
import com.apexmedia.player.engine.playback.MainScreenBackAction
import com.apexmedia.player.engine.playback.MediaMetadataExtractor
import com.apexmedia.player.engine.playback.PlayerBackAction
import com.apexmedia.player.engine.updater.GitHubSelfUpdater
import com.apexmedia.player.ui.components.SimpleQrEncoder
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class BackAndSecurityV21Test {

    private val testDispatchers = object : DispatcherProvider {
        override val main: CoroutineDispatcher = Dispatchers.Unconfined
        override val io: CoroutineDispatcher = Dispatchers.IO
        override val default: CoroutineDispatcher = Dispatchers.Default
    }

    @Test
    fun backAndQuitPolicy_exhaustiveMatrixEnforces3StepBackFlowAndTransferWarnings() {
        // Tap 1 in player while playing (SMART_DEFAULT) -> MINIMIZE_PLAYER
        assertEquals(
            PlayerBackAction.MINIMIZE_PLAYER,
            BackAndQuitPolicy.resolvePlayerBackAction(
                BackBehaviorMode.SMART_DEFAULT,
                isPlaying = true,
                backgroundPlayEnabled = false,
                playbackMode = PlaybackMode.NORMAL
            )
        )
        // Tap 1 in player while paused (SMART_DEFAULT) -> STOP_AND_EXIT_TO_LIBRARY
        assertEquals(
            PlayerBackAction.STOP_AND_EXIT_TO_LIBRARY,
            BackAndQuitPolicy.resolvePlayerBackAction(
                BackBehaviorMode.SMART_DEFAULT,
                isPlaying = false,
                backgroundPlayEnabled = false,
                playbackMode = PlaybackMode.NORMAL
            )
        )
        // Always Stop overrides even while playing
        assertEquals(
            PlayerBackAction.STOP_AND_EXIT_TO_LIBRARY,
            BackAndQuitPolicy.resolvePlayerBackAction(
                BackBehaviorMode.ALWAYS_STOP,
                isPlaying = true,
                backgroundPlayEnabled = true,
                playbackMode = PlaybackMode.BACKGROUND_AUDIO
            )
        )
        // Minimize mode always minimizes
        assertEquals(
            PlayerBackAction.MINIMIZE_PLAYER,
            BackAndQuitPolicy.resolvePlayerBackAction(
                BackBehaviorMode.MINIMIZE_TO_BG,
                isPlaying = false,
                backgroundPlayEnabled = false,
                playbackMode = PlaybackMode.NORMAL
            )
        )

        // Tap 2 on main screen while media is playing or minimized -> STOP_MEDIA_COMPLETELY
        assertEquals(
            MainScreenBackAction.STOP_MEDIA_COMPLETELY,
            BackAndQuitPolicy.resolveMainScreenBackAction(
                isQuitDialogOpen = false,
                isFloatingVideoVisible = true,
                isPlaying = true,
                hasActiveMediaSession = true
            )
        )
        assertEquals(
            MainScreenBackAction.STOP_MEDIA_COMPLETELY,
            BackAndQuitPolicy.resolveMainScreenBackAction(
                isQuitDialogOpen = false,
                isFloatingVideoVisible = false,
                isPlaying = true,
                hasActiveMediaSession = true
            )
        )
        // Tap 3 on main screen once media is stopped -> SHOW_QUIT_CONFIRMATION
        assertEquals(
            MainScreenBackAction.SHOW_QUIT_CONFIRMATION,
            BackAndQuitPolicy.resolveMainScreenBackAction(
                isQuitDialogOpen = false,
                isFloatingVideoVisible = false,
                isPlaying = false,
                hasActiveMediaSession = false
            )
        )
        // Back while exit confirmation dialog is open -> EXIT_APP_IMMEDIATELY
        assertEquals(
            MainScreenBackAction.EXIT_APP_IMMEDIATELY,
            BackAndQuitPolicy.resolveMainScreenBackAction(
                isQuitDialogOpen = true,
                isFloatingVideoVisible = false,
                isPlaying = false,
                hasActiveMediaSession = false
            )
        )

        // PiP auto-enter on Home strictly requires backgroundPlayEnabled == true
        assertFalse(
            BackAndQuitPolicy.shouldAutoEnterPipOnHome(
                isInVideoPlayer = true,
                isPlaying = true,
                backgroundPlayEnabled = false,
                playbackMode = PlaybackMode.NORMAL
            )
        )
        assertTrue(
            BackAndQuitPolicy.shouldAutoEnterPipOnHome(
                isInVideoPlayer = true,
                isPlaying = true,
                backgroundPlayEnabled = true,
                playbackMode = PlaybackMode.NORMAL
            )
        )
        assertFalse(
            BackAndQuitPolicy.shouldAutoEnterPipOnHome(
                isInVideoPlayer = true,
                isPlaying = true,
                backgroundPlayEnabled = true,
                playbackMode = PlaybackMode.BACKGROUND_AUDIO
            )
        )

        // Leaving via Home while BG Play is OFF pauses playback cleanly
        assertTrue(
            BackAndQuitPolicy.shouldPauseOnLeaveToHome(
                isPlaying = true,
                backgroundPlayEnabled = false,
                playbackMode = PlaybackMode.NORMAL
            )
        )
        assertFalse(
            BackAndQuitPolicy.shouldPauseOnLeaveToHome(
                isPlaying = true,
                backgroundPlayEnabled = true,
                playbackMode = PlaybackMode.NORMAL
            )
        )

        // Quit dialog state: shows Keep playing only when playing in BG mode, warns on active transfers
        val quietQuit = BackAndQuitPolicy.buildQuitDialogState(
            isPlaying = false,
            backgroundPlayEnabled = false,
            playbackMode = PlaybackMode.NORMAL,
            isWifiDropRunning = false,
            pendingWifiUploads = 0,
            isUpdateDownloading = false
        )
        assertFalse(quietQuit.showKeepPlayingOption)
        assertFalse(quietQuit.hasActiveTransfer)
        assertNull(quietQuit.transferWarningDetail)

        val activeTransferQuit = BackAndQuitPolicy.buildQuitDialogState(
            isPlaying = true,
            backgroundPlayEnabled = true,
            playbackMode = PlaybackMode.NORMAL,
            isWifiDropRunning = true,
            pendingWifiUploads = 2,
            isUpdateDownloading = true
        )
        assertTrue(activeTransferQuit.showKeepPlayingOption)
        assertTrue(activeTransferQuit.hasActiveTransfer)
        assertTrue(activeTransferQuit.transferWarningDetail!!.contains("Wi-Fi Drop"))
        assertTrue(activeTransferQuit.transferWarningDetail!!.contains("2 pending"))
        assertTrue(activeTransferQuit.transferWarningDetail!!.contains("update"))
    }

    @Test
    fun vaultAuthHelper_saltedPbkdf2LegacyUpgradeLockoutAndAutoLock() {
        val hash1 = VaultAuthHelper.hashPin("2580", iterations = 10_000)
        val hash2 = VaultAuthHelper.hashPin("2580", iterations = 10_000)
        assertNotEquals("Each hash must have a unique random salt", hash1, hash2)
        assertTrue(hash1.startsWith("pbkdf2$"))
        assertTrue(VaultAuthHelper.verifyPin("2580", hash1))
        assertFalse(VaultAuthHelper.verifyPin("0000", hash1))
        assertFalse(VaultAuthHelper.needsHashUpgrade(hash1))

        // Legacy v2.0.0 SHA-256 compatibility + upgrade trigger
        val legacyHash = MessageDigest.getInstance("SHA-256")
            .digest("apexmedia_vault_v2_offline_salt:1357".toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
        assertTrue(VaultAuthHelper.verifyPin("1357", legacyHash))
        assertTrue(VaultAuthHelper.needsHashUpgrade(legacyHash))

        // Progressive wrong-attempt lockout delays
        val t0 = 1_000_000L
        var st = VaultLockoutStatus()
        st = VaultAuthHelper.nextLockoutStatus(st, t0) // 1
        assertFalse(st.isLockedOut(t0))
        st = VaultAuthHelper.nextLockoutStatus(st, t0) // 2
        assertFalse(st.isLockedOut(t0))
        st = VaultAuthHelper.nextLockoutStatus(st, t0) // 3 -> 15s
        assertEquals(15_000L, st.remainingLockoutMs(t0))
        st = VaultAuthHelper.nextLockoutStatus(st, t0) // 4 -> 15s
        st = VaultAuthHelper.nextLockoutStatus(st, t0) // 5 -> 60s
        assertEquals(60_000L, st.remainingLockoutMs(t0))
        st = VaultAuthHelper.nextLockoutStatus(st, t0) // 6 -> 60s
        st = VaultAuthHelper.nextLockoutStatus(st, t0) // 7 -> 300s
        assertEquals(300_000L, st.remainingLockoutMs(t0))

        // Auto-lock timer expiry
        assertTrue(VaultAuthHelper.isAutoLockExpired(unlockedAtMs = t0, autoLockMinutes = 0, nowMs = t0 + 1L))
        assertFalse(VaultAuthHelper.isAutoLockExpired(unlockedAtMs = t0, autoLockMinutes = 5, nowMs = t0 + 60_000L))
        assertTrue(VaultAuthHelper.isAutoLockExpired(unlockedAtMs = t0, autoLockMinutes = 5, nowMs = t0 + 5 * 60_000L))
    }

    @Test
    fun backupCrypto_aes256GcmRoundTripWrongPassphraseAndTamperRejection() {
        val secretJson = """{"schemaVersion":2,"playlists":[{"name":"Audiophile"}]}"""
        val encrypted = BackupCrypto.encryptJson(secretJson, "MyUltraStrongPass!42", iterations = 10_000)
        assertTrue(BackupCrypto.isEncryptedBackup(encrypted))
        assertFalse(BackupCrypto.isEncryptedBackup(secretJson))

        val decrypted = BackupCrypto.decryptJson(encrypted, "MyUltraStrongPass!42").getOrThrow()
        assertEquals(secretJson, decrypted)

        // Wrong passphrase must fail GCM authentication
        val wrongResult = BackupCrypto.decryptJson(encrypted, "WrongPass")
        assertTrue(wrongResult.isFailure)

        // Tampered ciphertext character must fail GCM authentication
        val tampered = encrypted.replace("ciphertextB64\": \"", "ciphertextB64\": \"AAAA")
        val tamperResult = BackupCrypto.decryptJson(tampered, "MyUltraStrongPass!42")
        assertTrue(tamperResult.isFailure)
    }

    @Test
    fun wifiDropServer_liveSocketEnforcesPairingCodeAndManualPerFileApproval() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val server = WifiDropServer(context, testDispatchers)
        try {
            server.start(port = 0, autoStopMinutes = 5)
            val st = server.state.value
            assertTrue(st.isRunning)
            val code = st.pairingCode
            assertNotNull(code)
            assertEquals(6, code!!.length)
            assertTrue(st.pairingUrl!!.contains("code=$code"))
            val port = URL(st.url).port

            // 1. Upload WITHOUT pairing code -> HTTP 403
            val unauthConn = (URL("http://127.0.0.1:$port/upload?name=evil.mp4").openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                setRequestProperty("Content-Length", "5")
            }
            unauthConn.outputStream.use { it.write("hello".toByteArray()) }
            assertEquals(403, unauthConn.responseCode)
            unauthConn.disconnect()
            assertTrue(server.state.value.pendingUploads.isEmpty())

            // 2. Upload WITH wrong pairing code -> HTTP 403
            val badCode = if (code == "000000") "999999" else "000000"
            val wrongConn = (URL("http://127.0.0.1:$port/upload?name=evil2.mp4").openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                setRequestProperty("X-Apex-Code", badCode)
                setRequestProperty("Content-Length", "5")
            }
            wrongConn.outputStream.use { it.write("hello".toByteArray()) }
            assertEquals(403, wrongConn.responseCode)
            wrongConn.disconnect()
            assertTrue(server.state.value.pendingUploads.isEmpty())

            // 3. Upload WITH valid pairing code -> HTTP 202 staged awaiting manual approval
            val validConn = (URL("http://127.0.0.1:$port/upload?name=movie_clip.mp4").openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                setRequestProperty("X-Apex-Code", code)
                setRequestProperty("Content-Length", "11")
            }
            validConn.outputStream.use { it.write("mp4-payload".toByteArray()) }
            assertEquals(202, validConn.responseCode)
            validConn.disconnect()

            val pending = server.state.value.pendingUploads
            assertEquals(1, pending.size)
            assertEquals("movie_clip.mp4", pending.first().fileName)
            assertTrue(File(pending.first().stagedFilePath).exists())

            // Reject deletes staged file cleanly without saving
            val stagedPath = pending.first().stagedFilePath
            server.rejectUpload(pending.first().id)
            assertTrue(server.state.value.pendingUploads.isEmpty())
            assertFalse(File(stagedPath).exists())
        } finally {
            server.stop()
        }
    }

    @Test
    fun selfUpdater_enforcesTrustedHttpsHostsPackageVersionAndSigningCert() {
        assertTrue(GitHubSelfUpdater.isTrustedReleaseUrl("https://github.com/Faisalshah199/ApexMedia/releases/download/v2.1.0/app.apk"))
        assertTrue(GitHubSelfUpdater.isTrustedReleaseUrl("https://objects.githubusercontent.com/github-production-release-asset/foo.apk"))
        assertFalse(GitHubSelfUpdater.isTrustedReleaseUrl("http://github.com/Faisalshah199/ApexMedia/app.apk"))
        assertFalse(GitHubSelfUpdater.isTrustedReleaseUrl("https://evil-mirror.example.com/app.apk"))

        val certA = setOf("854a4e44b0c2bef21051b22ab9e47588bd843449c1eb8944ca02376140b78b16")
        val certEvil = setOf("deadbeefdeadbeefdeadbeefdeadbeefdeadbeefdeadbeefdeadbeefdeadbeef")

        // Valid upgrade
        assertTrue(
            GitHubSelfUpdater.evaluateApkMetadata(
                expectedPackageName = "com.apexmedia.player",
                archivePackageName = "com.apexmedia.player",
                installedVersionCode = 20000L,
                archiveVersionCode = 20100L,
                installedCertSha256s = certA,
                archiveCertSha256s = certA
            ).valid
        )
        // Package mismatch blocked
        assertFalse(
            GitHubSelfUpdater.evaluateApkMetadata(
                expectedPackageName = "com.apexmedia.player",
                archivePackageName = "com.evil.impostor",
                installedVersionCode = 20000L,
                archiveVersionCode = 20100L,
                installedCertSha256s = certA,
                archiveCertSha256s = certA
            ).valid
        )
        // Downgrade blocked unless rollback explicitly allowed
        assertFalse(
            GitHubSelfUpdater.evaluateApkMetadata(
                expectedPackageName = "com.apexmedia.player",
                archivePackageName = "com.apexmedia.player",
                installedVersionCode = 20100L,
                archiveVersionCode = 20000L,
                installedCertSha256s = certA,
                archiveCertSha256s = certA,
                allowRollback = false
            ).valid
        )
        assertTrue(
            GitHubSelfUpdater.evaluateApkMetadata(
                expectedPackageName = "com.apexmedia.player",
                archivePackageName = "com.apexmedia.player",
                installedVersionCode = 20100L,
                archiveVersionCode = 20000L,
                installedCertSha256s = certA,
                archiveCertSha256s = certA,
                allowRollback = true
            ).valid
        )
        // Signing cert mismatch blocked
        assertFalse(
            GitHubSelfUpdater.evaluateApkMetadata(
                expectedPackageName = "com.apexmedia.player",
                archivePackageName = "com.apexmedia.player",
                installedVersionCode = 20000L,
                archiveVersionCode = 20100L,
                installedCertSha256s = certA,
                archiveCertSha256s = certEvil
            ).valid
        )
    }

    @Test
    fun cleartextPolicy_diagnosticsRedaction_lruDiskCacheCap_andQrEncoder() {
        assertNull(CleartextHttpPolicy.warningForUrl("https://stream.example.com/live.m3u8"))
        val lanWarn = CleartextHttpPolicy.warningForUrl("http://192.168.1.50:8080/media/")
        assertNotNull(lanWarn)
        assertTrue(lanWarn!!.contains("LAN", ignoreCase = true))
        val inetWarn = CleartextHttpPolicy.warningForUrl("http://public.example.com/video.mp4")
        assertNotNull(inetWarn)
        assertTrue(inetWarn!!.contains("internet", ignoreCase = true))

        // Diagnostics redaction (zero PII / secrets)
        AppDiagnosticsLog.clear()
        AppDiagnosticsLog.record("Test", "user=alice@example.com code=998877 token=secret123")
        val latest = AppDiagnosticsLog.recentEvents(1).first()
        assertFalse(latest.message.contains("alice@example.com"))
        assertFalse(latest.message.contains("998877"))
        assertFalse(latest.message.contains("secret123"))
        assertTrue(latest.message.contains("<redacted-email>"))
        assertTrue(latest.message.contains("code=<redacted>"))

        // LRU disk thumbnail cache cap eviction
        val tmpDir = File.createTempFile("apex_lru_test", "").apply {
            delete()
            mkdirs()
        }
        try {
            for (i in 1..6) {
                val f = File(tmpDir, "thumb_$i.webp")
                f.writeBytes(ByteArray(1024))
                f.setLastModified(1000L * i)
            }
            val evicted = MediaMetadataExtractor.enforceDiskCacheBudget(tmpDir, maxBytes = 3 * 1024L, maxFiles = 3)
            assertEquals(3, evicted)
            val remainingNames = tmpDir.listFiles()!!.map { it.name }.sorted()
            assertEquals(listOf("thumb_4.webp", "thumb_5.webp", "thumb_6.webp"), remainingNames)
        } finally {
            tmpDir.deleteRecursively()
        }

        // Pure-Kotlin QR code matrix verification
        val qr = SimpleQrEncoder.encode("http://192.168.1.12:8765/?code=482910")
        assertTrue(qr.size in 21..37)
        assertEquals(qr.size, qr[0].size)
        // Top-left 7x7 finder corners must be dark
        assertTrue(qr[0][0] && qr[0][6] && qr[6][0] && qr[6][6] && qr[3][3])
    }
}
