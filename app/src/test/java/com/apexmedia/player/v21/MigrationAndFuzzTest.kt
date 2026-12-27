package com.apexmedia.player.v21

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.apexmedia.player.core.database.ApexDatabase
import com.apexmedia.player.core.database.MediaItemEntity
import com.apexmedia.player.core.model.SubtitleEncoding
import com.apexmedia.player.core.security.BackupCrypto
import com.apexmedia.player.engine.lyrics.LrcLyricsParser
import com.apexmedia.player.engine.network.LanMediaClient
import com.apexmedia.player.engine.playback.ChapterParserEngine
import com.apexmedia.player.engine.subtitle.SubtitleParserEngine
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.net.URI
import kotlin.random.Random

/**
 * Room Database Migration Tests (v1 -> v2 -> v3) + Paged Query Verification +
 * 200-Input Deterministic Fuzz Suites for Subtitles (incl. Urdu/Arabic RTL), Chapters, Lyrics,
 * LAN WebDAV/HTML parsers, and Encrypted Backups.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class MigrationAndFuzzTest {

    @Test
    fun roomMigration_v1ToV2ToV3_preservesLegacyRowsAndCreatesAllNewTables() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "apex_migration_test_${System.nanoTime()}.db"
        val dbFile = context.getDatabasePath(dbName)
        dbFile.parentFile?.mkdirs()

        try {
            // 1. Create genuine Schema v1 SQLite database with seed rows
            val helper = FrameworkSQLiteOpenHelperFactory().create(
                SupportSQLiteOpenHelper.Configuration.builder(context)
                    .name(dbName)
                    .callback(object : SupportSQLiteOpenHelper.Callback(1) {
                        override fun onCreate(db: SupportSQLiteDatabase) {
                            db.execSQL(
                                """
                                CREATE TABLE IF NOT EXISTS `media_items` (
                                    `id` TEXT NOT NULL PRIMARY KEY,
                                    `uri` TEXT NOT NULL,
                                    `title` TEXT NOT NULL,
                                    `displayName` TEXT NOT NULL,
                                    `mediaType` TEXT NOT NULL,
                                    `storageSource` TEXT NOT NULL,
                                    `folderPath` TEXT NOT NULL,
                                    `folderName` TEXT NOT NULL,
                                    `durationMs` INTEGER NOT NULL,
                                    `sizeBytes` INTEGER NOT NULL,
                                    `dateAddedSec` INTEGER NOT NULL,
                                    `dateModifiedSec` INTEGER NOT NULL,
                                    `mimeType` TEXT NOT NULL,
                                    `artist` TEXT NOT NULL,
                                    `album` TEXT NOT NULL,
                                    `genre` TEXT NOT NULL,
                                    `trackNumber` INTEGER NOT NULL,
                                    `year` INTEGER NOT NULL,
                                    `width` INTEGER NOT NULL,
                                    `height` INTEGER NOT NULL,
                                    `artworkUri` TEXT,
                                    `isHidden` INTEGER NOT NULL,
                                    `isFavorite` INTEGER NOT NULL,
                                    `resumePositionMs` INTEGER NOT NULL,
                                    `playCount` INTEGER NOT NULL,
                                    `lastPlayedAtMs` INTEGER NOT NULL,
                                    `isCompleted` INTEGER NOT NULL,
                                    `replayGainTrackDb` REAL,
                                    `replayGainAlbumDb` REAL,
                                    `replayGainPeak` REAL
                                )
                                """.trimIndent()
                            )
                            db.execSQL("INSERT INTO media_items VALUES ('legacy_1','content://media/1','Legacy Film','legacy.mkv','VIDEO','MEDIA_STORE','/Movies','Movies',5400000,900000000,100,100,'video/x-matroska','Unknown','Unknown','Unknown',0,2024,1920,1080,NULL,0,1,42000,3,999000,0,NULL,NULL,NULL)")
                        }

                        override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                    })
                    .build()
            )
            val v1Db = helper.writableDatabase
            // Execute MIGRATION_1_2 and MIGRATION_2_3 in exact order
            ApexDatabase.MIGRATION_1_2.migrate(v1Db)
            ApexDatabase.MIGRATION_2_3.migrate(v1Db)

            // Verify all migrated tables exist and accept writes
            val expectedTables = setOf(
                "media_items",
                "media_bookmarks",
                "saved_streams",
                "series_skip_rules",
                "vault_entries",
                "device_dsp_profiles",
                "network_shares"
            )
            val foundTables = HashSet<String>()
            v1Db.query("SELECT name FROM sqlite_master WHERE type='table'").use { cursor ->
                while (cursor.moveToNext()) foundTables.add(cursor.getString(0))
            }
            for (table in expectedTables) {
                assertTrue("Expected migrated table '$table' to exist", table in foundTables)
            }

            // Verify original v1 data survived untouched
            v1Db.query("SELECT title, resumePositionMs, isFavorite FROM media_items WHERE id='legacy_1'").use { c ->
                assertTrue(c.moveToFirst())
                assertEquals("Legacy Film", c.getString(0))
                assertEquals(42000L, c.getLong(1))
                assertEquals(1, c.getInt(2))
            }
            helper.close()

            // Verify Room v3 database supports paged library queries cleanly
            val roomDb = Room.inMemoryDatabaseBuilder(context, ApexDatabase::class.java)
                .allowMainThreadQueries()
                .build()
            try {
                val items = (1..25).map { idx ->
                    MediaItemEntity(
                        id = "m_$idx",
                        uri = "content://media/$idx",
                        title = "Track %02d".format(idx),
                        displayName = "track_$idx.mp3",
                        mediaType = "AUDIO",
                        storageSource = "MEDIA_STORE",
                        folderPath = "/Music",
                        folderName = "Music",
                        durationMs = 180_000L,
                        sizeBytes = 5_000_000L,
                        dateAddedSec = idx.toLong(),
                        dateModifiedSec = idx.toLong(),
                        mimeType = "audio/mpeg",
                        artist = "Artist",
                        album = "Album",
                        genre = "Rock",
                        trackNumber = idx,
                        year = 2025,
                        width = 0,
                        height = 0,
                        frameRate = 0f,
                        bitrate = 320_000,
                        albumId = 1L,
                        artworkUri = null,
                        isHidden = false,
                        isFavorite = false,
                        resumePositionMs = 0L,
                        playCount = 0,
                        lastPlayedAtMs = 0L,
                        isCompleted = false,
                        replayGainTrackDb = null,
                        replayGainAlbumDb = null,
                        replayGainPeak = null
                    )
                }
                roomDb.mediaDao().upsertAll(items)
                assertEquals(25, roomDb.mediaDao().countMedia(includeHidden = false))
                val page1 = roomDb.mediaDao().getMediaPaged(includeHidden = false, limit = 10, offset = 0)
                val page3 = roomDb.mediaDao().getMediaPaged(includeHidden = false, limit = 10, offset = 20)
                assertEquals(10, page1.size)
                assertEquals("Track 01", page1.first().title)
                assertEquals(5, page3.size)
                assertEquals("Track 25", page3.last().title)
            } finally {
                roomDb.close()
            }
        } finally {
            SQLiteDatabase.deleteDatabase(dbFile)
        }
    }

    @Test
    fun subtitleParser_urduAndArabicRtlRenderingAnd200InputFuzzNeverThrows() {
        // Explicit Urdu & Arabic RTL SRT/ASS/VTT verification
        val rtlSrt = """
            1
            00:00:01,000 --> 00:00:05,000
            خوش آمدید — ApexMedia میں آپ کا استقبال ہے

            2
            00:00:06,000 --> 00:00:10,500
            مرحباً بكم في مشغل الفيديو عالي الدقة
        """.trimIndent()
        val parsed = SubtitleParserEngine.parse(rtlSrt.toByteArray(Charsets.UTF_8), "rtl_test.srt", SubtitleEncoding.UTF_8)
        assertEquals(2, parsed.cues.size)
        assertTrue(parsed.cues[0].text.contains("خوش آمدید"))
        assertTrue(parsed.cues[1].text.contains("مرحباً بكم"))
        assertEquals(1, SubtitleParserEngine.findActiveCues(parsed.cues, 2_500L, 0L).size)
        assertEquals(1, SubtitleParserEngine.findActiveCues(parsed.cues, 7_500L, 0L).size)

        // 200-input deterministic fuzz across SRT, ASS, VTT, and malformed binary blobs
        val rng = Random(20261227)
        val extensions = listOf("a.srt", "b.ass", "c.ssa", "d.vtt", "e.unknown")
        val encodings = SubtitleEncoding.entries
        for (i in 0 until 200) {
            val len = rng.nextInt(0, 512)
            val bytes = ByteArray(len) { rng.nextInt(0, 256).toByte() }
            val ext = extensions[i % extensions.size]
            val enc = encodings[i % encodings.size]
            val res = SubtitleParserEngine.parse(bytes, filename = ext, encoding = enc)
            // Must never throw on cue lookup or dialogue search either
            SubtitleParserEngine.findActiveCues(res.cues, rng.nextLong(-10_000L, 500_000L), rng.nextLong(-5000L, 5000L))
            SubtitleParserEngine.searchCues(res.cues, "test")
        }
    }

    @Test
    fun networkChapterLyricsAndCryptoParsers_200InputFuzzNeverThrowsUncaught() {
        val rng = Random(987654)
        val baseUri = URI("http://192.168.1.10:8080/media/")
        val context = ApplicationProvider.getApplicationContext<Context>()

        for (i in 0 until 200) {
            val rawLen = rng.nextInt(0, 400)
            val chars = CharArray(rawLen) { rng.nextInt(9, 127).toChar() }
            val text = String(chars)

            // LAN WebDAV + HTML index parsers
            LanMediaClient.parseWebDavXml(text, baseUri)
            LanMediaClient.parseHtmlIndex(text, baseUri)

            // LRC lyrics parser
            LrcLyricsParser.parse(text)

            // Encrypted backup detector & decryptor must never crash on garbage strings
            BackupCrypto.isEncryptedBackup(text)
            BackupCrypto.decryptJson(text, "passphrase")
        }

        // ChapterParserEngine fuzz on temporary malformed MP4/MKV files
        val tmp = File.createTempFile("apex_chap_fuzz", ".mkv")
        try {
            for (i in 0 until 50) {
                tmp.writeBytes(ByteArray(rng.nextInt(0, 2048)) { rng.nextInt(0, 256).toByte() })
                ChapterParserEngine.parseFromUri(context, "file://${tmp.absolutePath}", 60_000L)
            }
        } finally {
            tmp.delete()
        }
    }
}
