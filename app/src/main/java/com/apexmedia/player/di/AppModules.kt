package com.apexmedia.player.di

import android.content.Context
import androidx.room.Room
import com.apexmedia.player.core.common.DefaultDispatcherProvider
import com.apexmedia.player.core.common.DispatcherProvider
import com.apexmedia.player.core.database.ApexDatabase
import com.apexmedia.player.core.database.HistoryDao
import com.apexmedia.player.core.database.MediaDao
import com.apexmedia.player.core.database.PlaylistDao
import com.apexmedia.player.core.database.SafRootDao
import com.apexmedia.player.core.database.TrackPreferencesDao
import com.apexmedia.player.core.datastore.DataStoreSettingsRepository
import com.apexmedia.player.core.datastore.SettingsRepository
import com.apexmedia.player.core.storage.AndroidFileOperationsManager
import com.apexmedia.player.core.storage.AndroidMediaStorageScanner
import com.apexmedia.player.core.storage.FileOperationsManager
import com.apexmedia.player.core.storage.MediaStorageScanner
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    @Provides
    @Singleton
    fun provideApexDatabase(@ApplicationContext context: Context): ApexDatabase =
        Room.databaseBuilder(context, ApexDatabase::class.java, ApexDatabase.DATABASE_NAME)
            .addMigrations(ApexDatabase.MIGRATION_1_2, ApexDatabase.MIGRATION_2_3)
            .fallbackToDestructiveMigration()
            .build()

    @Provides
    fun provideMediaDao(db: ApexDatabase): MediaDao = db.mediaDao()

    @Provides
    fun provideTrackPreferencesDao(db: ApexDatabase): TrackPreferencesDao = db.trackPreferencesDao()

    @Provides
    fun provideHistoryDao(db: ApexDatabase): HistoryDao = db.historyDao()

    @Provides
    fun providePlaylistDao(db: ApexDatabase): PlaylistDao = db.playlistDao()

    @Provides
    fun provideSafRootDao(db: ApexDatabase): SafRootDao = db.safRootDao()

    @Provides
    fun provideBookmarkDao(db: ApexDatabase): com.apexmedia.player.core.database.BookmarkDao = db.bookmarkDao()

    @Provides
    fun provideSavedStreamDao(db: ApexDatabase): com.apexmedia.player.core.database.SavedStreamDao = db.savedStreamDao()

    @Provides
    fun provideSeriesSkipRuleDao(db: ApexDatabase): com.apexmedia.player.core.database.SeriesSkipRuleDao = db.seriesSkipRuleDao()

    @Provides
    fun provideVaultDao(db: ApexDatabase): com.apexmedia.player.core.database.VaultDao = db.vaultDao()

    @Provides
    fun provideDeviceDspProfileDao(db: ApexDatabase): com.apexmedia.player.core.database.DeviceDspProfileDao = db.deviceDspProfileDao()

    @Provides
    fun provideNetworkShareDao(db: ApexDatabase): com.apexmedia.player.core.database.NetworkShareDao = db.networkShareDao()
}

@Module
@InstallIn(SingletonComponent::class)
abstract class AppBindingsModule {

    @Binds
    @Singleton
    abstract fun bindDispatcherProvider(impl: DefaultDispatcherProvider): DispatcherProvider

    @Binds
    @Singleton
    abstract fun bindSettingsRepository(impl: DataStoreSettingsRepository): SettingsRepository

    @Binds
    @Singleton
    abstract fun bindMediaStorageScanner(impl: AndroidMediaStorageScanner): MediaStorageScanner

    @Binds
    @Singleton
    abstract fun bindFileOperationsManager(impl: AndroidFileOperationsManager): FileOperationsManager
}
