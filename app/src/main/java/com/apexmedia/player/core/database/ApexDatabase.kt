package com.apexmedia.player.core.database

import androidx.room.Database
import androidx.room.RoomDatabase

@Database(
    entities = [
        MediaItemEntity::class,
        TrackPreferencesEntity::class,
        PlaybackHistoryEntity::class,
        PlaylistEntity::class,
        PlaylistTrackCrossRef::class,
        SafRootEntity::class
    ],
    version = 1,
    exportSchema = true
)
abstract class ApexDatabase : RoomDatabase() {
    abstract fun mediaDao(): MediaDao
    abstract fun trackPreferencesDao(): TrackPreferencesDao
    abstract fun historyDao(): HistoryDao
    abstract fun playlistDao(): PlaylistDao
    abstract fun safRootDao(): SafRootDao

    companion object {
        const val DATABASE_NAME = "apex_media.db"
    }
}
