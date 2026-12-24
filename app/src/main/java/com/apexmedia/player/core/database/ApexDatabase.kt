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
        SavedStreamEntity::class
    ],
    version = 2,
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
    }
}
