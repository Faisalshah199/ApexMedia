package com.apexmedia.player.core.database

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        MediaItemEntity::class,
        TrackPreferencesEntity::class,
        PlaybackHistoryEntity::class,
        PlaylistEntity::class,
        PlaylistTrackCrossRef::class,
        SafRootEntity::class,
        MediaBookmarkEntity::class,
        SavedStreamEntity::class,
        SeriesSkipRuleEntity::class,
        VaultEntryEntity::class,
        DeviceDspProfileEntity::class,
        NetworkShareEntity::class
    ],
    version = 3,
    exportSchema = true
)
abstract class ApexDatabase : RoomDatabase() {
    abstract fun mediaDao(): MediaDao
    abstract fun trackPreferencesDao(): TrackPreferencesDao
    abstract fun historyDao(): HistoryDao
    abstract fun playlistDao(): PlaylistDao
    abstract fun safRootDao(): SafRootDao
    abstract fun bookmarkDao(): BookmarkDao
    abstract fun savedStreamDao(): SavedStreamDao
    abstract fun seriesSkipRuleDao(): SeriesSkipRuleDao
    abstract fun vaultDao(): VaultDao
    abstract fun deviceDspProfileDao(): DeviceDspProfileDao
    abstract fun networkShareDao(): NetworkShareDao

    companion object {
        const val DATABASE_NAME = "apex_media.db"

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `media_bookmarks` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `mediaId` TEXT NOT NULL,
                        `positionMs` INTEGER NOT NULL,
                        `label` TEXT NOT NULL,
                        `createdAtMs` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_media_bookmarks_mediaId_positionMs` ON `media_bookmarks` (`mediaId`, `positionMs`)"
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `saved_streams` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `url` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `category` TEXT NOT NULL,
                        `createdAtMs` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS `index_saved_streams_url` ON `saved_streams` (`url`)"
                )
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `series_skip_rules` (
                        `folderKey` TEXT PRIMARY KEY NOT NULL,
                        `introSkipSec` INTEGER NOT NULL,
                        `outroSkipSec` INTEGER NOT NULL,
                        `autoSkipEnabled` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `vault_entries` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `targetPath` TEXT NOT NULL,
                        `isFolder` INTEGER NOT NULL,
                        `label` TEXT NOT NULL,
                        `lockedAtMs` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS `index_vault_entries_targetPath` ON `vault_entries` (`targetPath`)"
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `device_dsp_profiles` (
                        `outputRoute` TEXT PRIMARY KEY NOT NULL,
                        `dspConfigJson` TEXT NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `network_shares` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `name` TEXT NOT NULL,
                        `protocol` TEXT NOT NULL,
                        `baseUrl` TEXT NOT NULL,
                        `username` TEXT NOT NULL,
                        `createdAtMs` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS `index_network_shares_baseUrl` ON `network_shares` (`baseUrl`)"
                )
            }
        }
    }
}
