package com.apexmedia.player.v2

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.apexmedia.player.FakeSettingsRepository
import com.apexmedia.player.core.common.DispatcherProvider
import com.apexmedia.player.core.database.ApexDatabase
import com.apexmedia.player.core.model.AudioOutputRoute
import com.apexmedia.player.core.model.DspConfig
import com.apexmedia.player.core.model.EqPreset
import com.apexmedia.player.core.model.MediaItem
import com.apexmedia.player.core.model.MediaType
import com.apexmedia.player.core.model.NetworkShare
import com.apexmedia.player.core.model.SeriesSkipRule
import com.apexmedia.player.core.model.SmartPlaylistKind
import com.apexmedia.player.core.model.StorageSource
import com.apexmedia.player.core.model.ThemePreset
import com.apexmedia.player.core.security.VaultAuthHelper
import com.apexmedia.player.core.storage.ApexBackupPayload
import com.apexmedia.player.core.storage.BackupRestoreManager
import com.apexmedia.player.core.storage.FileOperationResult
import com.apexmedia.player.core.storage.FileOperationsManager
import com.apexmedia.player.core.storage.MediaStorageScanner
import com.apexmedia.player.createTestRepository
import com.apexmedia.player.data.repository.MediaLibraryRepository
import com.apexmedia.player.engine.dsp.ApexDspAudioProcessor
import com.apexmedia.player.engine.network.LanMediaClient
import com.apexmedia.player.engine.playback.ChapterParserEngine
import com.apexmedia.player.engine.playback.QueueMath
import com.apexmedia.player.engine.playback.SeriesGrouper
import com.apexmedia.player.engine.subtitle.SubtitleParserEngine
import com.apexmedia.player.engine.updater.GitHubReleaseAsset
import com.apexmedia.player.engine.updater.GitHubSelfUpdater
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream
import java.net.URI
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Deterministic unit & integration verification for all ApexMedia v2.0.0 Pro engines:
 * - Movie Night DRC & BS2B Crossfeed PCM DSP + Offload Bypass & 0% FFT CPU gate
 * - Subtitle Full-Text Search & One-Tap Auto-Sync delay math
 * - Binary MP4 (`chpl`) & Matroska/MKV EBML embedded chapter parsing
 * - Smart Series Grouper & Next-Episode resolution
 * - Full Offline JSON Backup & Restore (with Vault PIN stripping)
 * - GitHub Releases One-Tap Self-Updater (SemVer, ABI selector, SHA-256 sums)
 * - LAN WebDAV PROPFIND & HTTP directory index parser
 * - Private Media Vault SHA-256 PIN + Room v3 visibility isolation
 * - Smart Playlists, Library Insights, Semitone Pitch Math & Audiobook detection
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
class ApexProEnginesV2Test {

    private lateinit var context: Context
    private lateinit var db: ApexDatabase
    private lateinit var settingsRepo: FakeSettingsRepository
    private lateinit var repository: MediaLibraryRepository
    private lateinit var backupManager: BackupRestoreManager

    private val immediateDispatchers = object : DispatcherProvider {
        override val main: CoroutineDispatcher = Dispatchers.Unconfined
        override val io: CoroutineDispatcher = Dispatchers.Unconfined
        override val default: CoroutineDispatcher = Dispatchers.Unconfined
    }

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, ApexDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        settingsRepo = FakeSettingsRepository()
        val scanner = object : MediaStorageScanner {
            override suspend fun scanMediaStore(): List<MediaItem> = emptyList()
            override suspend fun scanSafTree(treeUri: Uri): List<MediaItem> = emptyList()
            override fun findAdjacentSubtitles(mediaItem: MediaItem): List<Pair<String, Uri>> = emptyList()
        }
        val fileOps = object : FileOperationsManager {
            override suspend fun renameItem(item: MediaItem, newDisplayName: String) = FileOperationResult.Success(listOf(item.id))
            override suspend fun deleteItems(items: List<MediaItem>) = FileOperationResult.Success(items.map { it.id })
            override fun buildShareIntent(items: List<MediaItem>): Intent? = null
        }
        repository = createTestRepository(db, scanner, fileOps, immediateDispatchers)
        backupManager = BackupRestoreManager(
            context = context,
            settingsRepository = settingsRepo,
            playlistDao = db.playlistDao(),
            bookmarkDao = db.bookmarkDao(),
            savedStreamDao = db.savedStreamDao(),
            seriesSkipRuleDao = db.seriesSkipRuleDao(),
            deviceDspProfileDao = db.deviceDspProfileDao(),
            networkShareDao = db.networkShareDao(),
            trackPreferencesDao = db.trackPreferencesDao(),
            dispatchers = immediateDispatchers
        )
    }

    @After
    fun tearDown() {
        db.close()
    }

    private fun rms(samples: ShortArray, ch: Int): Double {
        var sum = 0.0
        var count = 0
        for (f in 400 until (samples.size / 2)) {
            val v = samples[f * 2 + ch] / 32768.0
            sum += v * v
            count++
        }
        return sqrt(sum / count.coerceAtLeast(1))
    }

    @Test
    fun dspMovieNightDrc_boostsQuietDialogueAndTamesLoudExplosions() {
        val sr = 48_000
        val frames = 4800
        val quiet = ShortArray(frames * 2)
        val loud = ShortArray(frames * 2)
        for (f in 0 until frames) {
            val s = sin(2.0 * PI * 1000.0 * f / sr)
            val q = (s * 0.05 * 32767.0).toInt().toShort()
            val l = (s * 0.85 * 32767.0).toInt().toShort()
            quiet[f * 2] = q; quiet[f * 2 + 1] = q
            loud[f * 2] = l; loud[f * 2 + 1] = l
        }
        val quietBase = rms(quiet, 0)
        val loudBase = rms(loud, 0)

        val proc = ApexDspAudioProcessor()
        proc.updateConfig(DspConfig(enabled = false, drcNightMode = true))
        assertFalse("Active DRC must disable offload bypass", proc.isDspBypassed())

        val quietOut = quiet.copyOf()
        proc.processPcm16InPlace(quietOut, sr, 2)
        val loudOut = loud.copyOf()
        proc.processPcm16InPlace(loudOut, sr, 2)

        val quietGainRatio = rms(quietOut, 0) / quietBase
        val loudGainRatio = rms(loudOut, 0) / loudBase
        assertTrue("Quiet dialogue should be lifted by DRC makeup (got $quietGainRatio)", quietGainRatio > 1.45)
        assertTrue("Loud peaks should be compressed relative to quiet lift (quiet=$quietGainRatio, loud=$loudGainRatio)", loudGainRatio < quietGainRatio * 0.72)
        assertTrue("Peak output stays strictly within PCM16 ceiling", loudOut.maxOf { abs(it.toInt()) } <= Short.MAX_VALUE)
    }

    @Test
    fun dspBs2bCrossfeed_bleedsLowFrequencyLeftIntoSilentRightChannel() {
        val sr = 48_000
        val frames = 3200
        // Hard-left 250 Hz sine, right channel completely silent
        val hardLeft = ShortArray(frames * 2)
        for (f in 0 until frames) {
            hardLeft[f * 2] = (sin(2.0 * PI * 250.0 * f / sr) * 0.6 * 32767.0).toInt().toShort()
            hardLeft[f * 2 + 1] = 0
        }
        assertEquals(0.0, rms(hardLeft, 1), 0.0001)

        val proc = ApexDspAudioProcessor()
        proc.updateConfig(DspConfig(enabled = false, headphoneCrossfeed = true))
        assertFalse(proc.isDspBypassed())
        proc.processPcm16InPlace(hardLeft, sr, 2)

        val leftRms = rms(hardLeft, 0)
        val rightRms = rms(hardLeft, 1)
        assertTrue("BS2B crossfeed must feed natural low-end bleed into right ear (right=$rightRms)", rightRms > 0.05)
        assertTrue("Primary left channel remains dominant over crossfed right", leftRms > rightRms * 1.5)
    }

    @Test
    fun dspOffloadBypassAndZeroCpuSpectrumGate_workDeterministically() {
        val proc = ApexDspAudioProcessor()
        assertTrue("Default flat DSP must allow hardware audio offload", proc.isDspBypassed())

        proc.updateConfig(DspConfig(enabled = true).withPreset(EqPreset.HARMAN_TARGET))
        assertFalse(proc.isDspBypassed())

        proc.updateConfig(DspConfig(enabled = false))
        assertTrue(proc.isDspBypassed())

        proc.setVolumeBoostPercent(150)
        assertFalse(proc.isDspBypassed())
        proc.setVolumeBoostPercent(100)
        assertTrue(proc.isDspBypassed())

        // Zero-CPU spectrum gate resets bands to 0 when disabled
        proc.setSpectrumEnabled(false)
        assertFalse(proc.isSpectrumEnabled())
        assertTrue(proc.spectrumBands.value.all { it == 0f })
    }

    @Test
    fun subtitleSearchAndAutoSync_findsDialogueAndComputesExactOffset() {
        val srt = """
            1
            00:00:10,000 --> 00:00:14,000
            Welcome to Arrakis, desert planet.

            2
            00:01:05,500 --> 00:01:09,000
            The spice must flow forever.
        """.trimIndent()
        val parsed = SubtitleParserEngine.parse(srt.toByteArray(Charsets.UTF_8), filename = "dune.srt")
        val hits = SubtitleParserEngine.searchCues(parsed.cues, "SPICE")
        assertEquals(1, hits.size)
        assertEquals(1, hits.first().first)

        // Spoken dialogue heard at 01:08.000 (68_000ms), while cue starts at 65_500ms -> delay = +2500ms
        val delayMs = SubtitleParserEngine.computeAutoSyncDelayMs(
            cues = parsed.cues,
            currentPlaybackPositionMs = 68_000L,
            cueIndex = hits.first().first
        )!!
        assertEquals(2_500L, delayMs)

        // With computed delay applied, cue is immediately active at 68_000ms!
        val activeAtNow = SubtitleParserEngine.findActiveCues(parsed.cues, positionMs = 68_000L, delayMs = delayMs)
        assertEquals(1, activeAtNow.size)
        assertTrue(activeAtNow.first().text.contains("spice"))
    }

    @Test
    fun chapterParser_parsesSynthesizedMp4ChplAndMatroskaEbmlBytes() {
        // 1. Synthesize MP4 `chpl` Nero v1 box with 2 chapters: 0ms "Prologue" and 90_000ms "Act One"
        val ch1Title = "Prologue".toByteArray(Charsets.UTF_8)
        val ch2Title = "Act One".toByteArray(Charsets.UTF_8)
        val bodySize = 4 + 4 + 1 + (8 + 1 + ch1Title.size) + (8 + 1 + ch2Title.size)
        val totalBoxSize = 8 + bodySize
        val mp4Buf = ByteBuffer.allocate(totalBoxSize + 8).order(ByteOrder.BIG_ENDIAN)
        mp4Buf.putInt(8).put("ftyp".toByteArray())
        mp4Buf.putInt(totalBoxSize)
        mp4Buf.put("chpl".toByteArray())
        mp4Buf.put(1.toByte()).put(0).put(0).put(0) // version 1 + flags
        mp4Buf.putInt(0) // reserved v1
        mp4Buf.put(2.toByte()) // 2 chapters
        mp4Buf.putLong(0L).put(ch1Title.size.toByte()).put(ch1Title)
        mp4Buf.putLong(90_000L * 10_000L).put(ch2Title.size.toByte()).put(ch2Title)

        val mp4Chapters = ChapterParserEngine.parseBytes(mp4Buf.array(), totalDurationMs = 300_000L)
        assertEquals(2, mp4Chapters.size)
        assertEquals("Prologue", mp4Chapters[0].title)
        assertEquals(0L, mp4Chapters[0].startMs)
        assertEquals(90_000L, mp4Chapters[0].endMs)
        assertEquals("Act One", mp4Chapters[1].title)
        assertEquals(90_000L, mp4Chapters[1].startMs)
        assertEquals(300_000L, mp4Chapters[1].endMs)

        // 2. Synthesize Matroska/MKV EBML Chapters (`0x1043A770` -> EditionEntry `0x45B9` -> ChapterAtom `0xB6`)
        fun ebmlElem(idBytes: ByteArray, payload: ByteArray): ByteArray {
            val out = ByteArrayOutputStream()
            out.write(idBytes)
            assertTrue(payload.size < 127)
            out.write(0x80 or payload.size)
            out.write(payload)
            return out.toByteArray()
        }
        fun u64Bytes(v: Long): ByteArray = ByteBuffer.allocate(8).order(ByteOrder.BIG_ENDIAN).putLong(v).array()

        val atom1Payload = ByteArrayOutputStream().apply {
            write(ebmlElem(byteArrayOf(0x91.toByte()), u64Bytes(0L)))
            write(ebmlElem(byteArrayOf(0x80.toByte()), ebmlElem(byteArrayOf(0x85.toByte()), "Intro".toByteArray())))
        }.toByteArray()
        val atom2Payload = ByteArrayOutputStream().apply {
            write(ebmlElem(byteArrayOf(0x91.toByte()), u64Bytes(120_000L * 1_000_000L)))
            write(ebmlElem(byteArrayOf(0x80.toByte()), ebmlElem(byteArrayOf(0x85.toByte()), "Climax".toByteArray())))
        }.toByteArray()

        val editionPayload = ByteArrayOutputStream().apply {
            write(ebmlElem(byteArrayOf(0xB6.toByte()), atom1Payload))
            write(ebmlElem(byteArrayOf(0xB6.toByte()), atom2Payload))
        }.toByteArray()
        val chaptersPayload = ebmlElem(byteArrayOf(0x45, 0xB9.toByte()), editionPayload)
        val mkvStream = ByteArrayOutputStream().apply {
            write(byteArrayOf(0x1A, 0x45, 0xDF.toByte(), 0xA3.toByte())) // EBML header magic
            write(ebmlElem(byteArrayOf(0x10, 0x43, 0xA7.toByte(), 0x70), chaptersPayload))
        }.toByteArray()

        val mkvChapters = ChapterParserEngine.parseBytes(mkvStream, totalDurationMs = 240_000L)
        assertEquals(2, mkvChapters.size)
        assertEquals("Intro", mkvChapters[0].title)
        assertEquals(0L, mkvChapters[0].startMs)
        assertEquals("Climax", mkvChapters[1].title)
        assertEquals(120_000L, mkvChapters[1].startMs)
        assertEquals(240_000L, mkvChapters[1].endMs)
    }

    @Test
    fun seriesGrouper_groupsEpisodesAndResolvesNextEpisodeAndRuleKey() {
        val ep2 = MediaItem(id = "e2", uri = "u2", title = "Dark.S01E02.Lies", displayName = "Dark.S01E02.mkv", mediaType = MediaType.VIDEO, storageSource = StorageSource.MEDIA_STORE, folderPath = "TV/Dark", folderName = "Dark")
        val ep1 = MediaItem(id = "e1", uri = "u1", title = "Dark.S01E01.Secrets", displayName = "Dark.S01E01.mkv", mediaType = MediaType.VIDEO, storageSource = StorageSource.MEDIA_STORE, folderPath = "TV/Dark", folderName = "Dark", isCompleted = true)
        val ep3 = MediaItem(id = "e3", uri = "u3", title = "Dark 1x03 Past and Present", displayName = "Dark_1x03.mkv", mediaType = MediaType.VIDEO, storageSource = StorageSource.MEDIA_STORE, folderPath = "TV/Dark", folderName = "Dark")
        val standalone = MediaItem(id = "m1", uri = "u4", title = "Interstellar", displayName = "Interstellar.mkv", mediaType = MediaType.VIDEO, storageSource = StorageSource.MEDIA_STORE, folderPath = "Movies", folderName = "Movies")

        val groups = SeriesGrouper.groupVideosIntoSeries(listOf(ep2, ep3, ep1, standalone))
        assertEquals(1, groups.size)
        val dark = groups.first()
        assertEquals("Dark", dark.seriesTitle)
        assertEquals(listOf("e1", "e2", "e3"), dark.episodes.map { it.id })
        assertEquals(1, dark.watchedCount)
        assertEquals("e2", dark.nextUpEpisode?.id)

        assertEquals("e2", SeriesGrouper.findNextEpisode(ep1, listOf(ep2, ep3, ep1))?.id)
        assertEquals("e3", SeriesGrouper.findNextEpisode(ep2, listOf(ep2, ep3, ep1))?.id)
        assertNull(SeriesGrouper.findNextEpisode(ep3, listOf(ep2, ep3, ep1)))
        assertEquals("series:dark", SeriesGrouper.folderRuleKeyFor(ep1))
    }

    @Test
    fun backupRestoreManager_roundTripsFullDatabaseAndStripsVaultPinSecret() = runTest {
        settingsRepo.updateThemePreset(ThemePreset.OLED_BLACK)
        settingsRepo.updateVaultPinHash(VaultAuthHelper.hashPin("4321"))
        repository.saveSeriesSkipRule(SeriesSkipRule("series:dark", introSkipSec = 95, outroSkipSec = 45, autoSkipEnabled = true))
        repository.saveDeviceDspProfile(
            AudioOutputRoute.BLUETOOTH,
            DspConfig(enabled = true, drcNightMode = true).withPreset(EqPreset.HARMAN_TARGET)
        )
        repository.saveNetworkShare(NetworkShare(name = "Home NAS", protocol = "WEBDAV", baseUrl = "http://192.168.1.50/media/", username = "media"))
        repository.saveStream("https://local.test/live.m3u8", "Live Sports")
        repository.addBookmark("vid_99", 42_000L, "Climax")

        val payload = backupManager.buildBackupPayload()
        assertNull("Backup JSON must NEVER export vaultPinHash secret", payload.settings.vaultPinHash)
        assertEquals(ThemePreset.OLED_BLACK, payload.settings.themePreset)
        assertEquals(1, payload.seriesSkipRules.size)
        assertEquals(1, payload.deviceDspProfiles.size)
        assertEquals(1, payload.networkShares.size)

        val encoded = BackupRestoreManager.serialize(payload)
        assertFalse("Vault PIN hash must not appear in serialized backup JSON", encoded.contains(VaultAuthHelper.hashPin("4321")))
        val decoded: ApexBackupPayload? = BackupRestoreManager.deserialize(encoded)
        assertNotNull(decoded)

        // Wipe settings and verify applyPayload restores everything cleanly
        settingsRepo.updateThemePreset(ThemePreset.OBSIDIAN_CINEMA)
        backupManager.applyPayload(decoded!!)
        assertEquals(ThemePreset.OLED_BLACK, settingsRepo.settings.first().themePreset)
        assertEquals(95, repository.getSeriesSkipRule("series:dark")?.introSkipSec)
        assertEquals(EqPreset.HARMAN_TARGET, repository.getDeviceDspProfile(AudioOutputRoute.BLUETOOTH)?.dspConfig?.preset)
    }

    @Test
    fun gitHubSelfUpdater_comparesSemVerSelectsMatchingAbiAndParsesSha256() {
        assertTrue(GitHubSelfUpdater.compareSemVer("v2.1.0", "2.0.0") > 0)
        assertTrue(GitHubSelfUpdater.compareSemVer("2.0.0", "2.0.0") == 0)
        assertTrue(GitHubSelfUpdater.compareSemVer("1.9.9", "2.0.0") < 0)

        val assets = listOf(
            GitHubReleaseAsset("ApexMedia-v2.1.0-armeabi-v7a-release.apk", "https://example.invalid/v7.apk", 4_100_000),
            GitHubReleaseAsset("ApexMedia-v2.1.0-arm64-v8a-release.apk", "https://example.invalid/v8.apk", 4_300_000),
            GitHubReleaseAsset("ApexMedia-v2.1.0-universal-release.apk", "https://example.invalid/uni.apk", 8_400_000)
        )
        assertEquals("ApexMedia-v2.1.0-arm64-v8a-release.apk", GitHubSelfUpdater.selectBestAsset(assets, listOf("arm64-v8a", "armeabi-v7a"))?.name)
        assertEquals("ApexMedia-v2.1.0-armeabi-v7a-release.apk", GitHubSelfUpdater.selectBestAsset(assets, listOf("armeabi-v7a"))?.name)
        assertEquals("ApexMedia-v2.1.0-universal-release.apk", GitHubSelfUpdater.selectBestAsset(assets, listOf("riscv64"))?.name)

        val fakeHash = "a".repeat(64)
        val sums = """
            $fakeHash  ApexMedia-v2.1.0-arm64-v8a-release.apk
            ${"b".repeat(64)}  ApexMedia-v2.1.0-armeabi-v7a-release.apk
        """.trimIndent()
        assertEquals(fakeHash, GitHubSelfUpdater.parseSha256FromSums(sums, "ApexMedia-v2.1.0-arm64-v8a-release.apk"))
    }

    @Test
    fun lanMediaClient_parsesWebDavXmlAndHtmlDirectoryIndexes() {
        val base = URI("http://192.168.1.10/media/")
        val webdavXml = """
            <d:multistatus xmlns:d="DAV:">
              <d:response><d:href>/media/</d:href><d:propstat><d:prop><d:resourcetype><d:collection/></d:resourcetype></d:prop></d:propstat></d:response>
              <d:response><d:href>/media/Movies/</d:href><d:propstat><d:prop><d:resourcetype><d:collection/></d:resourcetype></d:prop></d:propstat></d:response>
              <d:response><d:href>/media/Concert%204K.mkv</d:href><d:propstat><d:prop><d:getcontentlength>1048576</d:getcontentlength></d:prop></d:propstat></d:response>
              <d:response><d:href>/media/readme.txt</d:href><d:propstat><d:prop><d:getcontentlength>50</d:getcontentlength></d:prop></d:propstat></d:response>
            </d:multistatus>
        """.trimIndent()
        val davEntries = LanMediaClient.parseWebDavXml(webdavXml, base)
        assertEquals(2, davEntries.size) // readme.txt filtered out; self /media/ skipped
        assertTrue(davEntries[0].isDirectory)
        assertEquals("Movies", davEntries[0].name)
        assertEquals("Concert 4K.mkv", davEntries[1].name)
        assertEquals(MediaType.VIDEO, davEntries[1].mediaType)

        val html = """
            <html><body>
              <a href="../">Parent</a>
              <a href="Albums/">Albums/</a>
              <a href="Symphony.flac">Symphony.flac</a>
              <a href="notes.pdf">notes.pdf</a>
            </body></html>
        """.trimIndent()
        val htmlEntries = LanMediaClient.parseHtmlIndex(html, base)
        assertEquals(2, htmlEntries.size)
        assertEquals("Albums", htmlEntries[0].name)
        assertEquals("Symphony.flac", htmlEntries[1].name)
        assertEquals(MediaType.AUDIO, htmlEntries[1].mediaType)
    }

    @Test
    fun vaultPinSecuritySmartPlaylistsInsightsAndPitchAudiobookMath_verifyDeterministically() {
        val hash = VaultAuthHelper.hashPin("2468")
        assertTrue(VaultAuthHelper.verifyPin("2468", hash))
        assertFalse(VaultAuthHelper.verifyPin("0000", hash))
        assertFalse(VaultAuthHelper.verifyPin("12", hash))

        // Semitone pitch math: +12 = 2.0x (octave up), -12 = 0.5x (octave down), 0 = 1.0x
        assertEquals(1.0f, QueueMath.semitonesToPitchMultiplier(0f), 0.001f)
        assertEquals(2.0f, QueueMath.semitonesToPitchMultiplier(12f), 0.001f)
        assertEquals(0.5f, QueueMath.semitonesToPitchMultiplier(-12f), 0.001f)

        val podcast = MediaItem(id = "ab1", uri = "u", title = "Lex Podcast", displayName = "ep1.mp3", mediaType = MediaType.AUDIO, storageSource = StorageSource.MEDIA_STORE, durationMs = 40 * 60_000L, genre = "Podcast")
        val flacSong = MediaItem(id = "s1", uri = "u2", title = "Time", displayName = "time.flac", mediaType = MediaType.AUDIO, storageSource = StorageSource.MEDIA_STORE, artist = "Hans Zimmer", genre = "OST", durationMs = 240_000L, sizeBytes = 40_000_000L, playCount = 5)
        val movie4k = MediaItem(id = "v1", uri = "u3", title = "Dune 4K", displayName = "dune.mkv", mediaType = MediaType.VIDEO, storageSource = StorageSource.MEDIA_STORE, durationMs = 155 * 60_000L, width = 3840, height = 2160, sizeBytes = 8_000_000_000L)

        assertTrue(QueueMath.isAudiobookCandidate(podcast))
        assertFalse(QueueMath.isAudiobookCandidate(flacSong))
        assertFalse(QueueMath.isAudiobookCandidate(movie4k))

        val all = listOf(podcast, flacSong, movie4k)
        assertEquals(listOf("s1"), MediaLibraryRepository.filterSmartPlaylist(all, SmartPlaylistKind.LOSSLESS_AUDIO).map { it.id })
        assertEquals(listOf("v1"), MediaLibraryRepository.filterSmartPlaylist(all, SmartPlaylistKind.FEATURE_MOVIES).map { it.id })
        assertEquals(listOf("v1"), MediaLibraryRepository.filterSmartPlaylist(all, SmartPlaylistKind.UNWATCHED_VIDEOS).map { it.id })

        val insights = MediaLibraryRepository.computeLibraryInsights(all)
        assertEquals(1, insights.totalVideos)
        assertEquals(2, insights.totalAudio)
        assertEquals(1, insights.losslessTrackCount)
        assertEquals(1, insights.uhd4kVideoCount)
        assertEquals("Hans Zimmer", insights.topArtist)
    }
}
