package com.apexmedia.player

import com.apexmedia.player.core.common.DispatcherProvider
import com.apexmedia.player.core.database.ApexDatabase
import com.apexmedia.player.core.datastore.SettingsRepository
import com.apexmedia.player.core.model.AppLanguage
import com.apexmedia.player.core.model.AppSettings
import com.apexmedia.player.core.model.BackBehaviorMode
import com.apexmedia.player.core.model.DecoderMode
import com.apexmedia.player.core.model.DspConfig
import com.apexmedia.player.core.model.GestureHudConfig
import com.apexmedia.player.core.model.SubtitleStyle
import com.apexmedia.player.core.model.ThemePreset
import com.apexmedia.player.core.model.UpdateChannel
import com.apexmedia.player.core.storage.FileOperationsManager
import com.apexmedia.player.core.storage.MediaStorageScanner
import com.apexmedia.player.data.repository.MediaLibraryRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

class FakeSettingsRepository(
    initial: AppSettings = AppSettings()
) : SettingsRepository {
    val stateFlow = MutableStateFlow(initial)
    override val settings: Flow<AppSettings> = stateFlow

    override suspend fun updateOfflineOnlyMode(enabled: Boolean) = stateFlow.update { it.copy(offlineOnlyMode = enabled) }
    override suspend fun updateDefaultDecoderMode(mode: DecoderMode) = stateFlow.update { it.copy(defaultDecoderMode = mode) }
    override suspend fun updateDoubleTapSeekSeconds(seconds: Int) = stateFlow.update { it.copy(doubleTapSeekSeconds = seconds) }
    override suspend fun updateResumeOnConnect(enabled: Boolean) = stateFlow.update { it.copy(resumeOnConnect = enabled) }
    override suspend fun updateBackgroundPlayEnabled(enabled: Boolean) = stateFlow.update { it.copy(backgroundPlayEnabled = enabled) }
    override suspend fun updateBackBehaviorMode(mode: BackBehaviorMode) = stateFlow.update { it.copy(backBehaviorMode = mode) }
    override suspend fun updateShowHiddenFiles(show: Boolean) = stateFlow.update { it.copy(showHiddenFiles = show) }
    override suspend fun updateAutoResumeVideos(enabled: Boolean) = stateFlow.update { it.copy(autoResumeVideos = enabled) }
    override suspend fun updateGaplessPlayback(enabled: Boolean) = stateFlow.update { it.copy(gaplessPlayback = enabled) }
    override suspend fun updateKeepScreenOnVideo(enabled: Boolean) = stateFlow.update { it.copy(keepScreenOnVideo = enabled) }
    override suspend fun updateSubtitleStyle(style: SubtitleStyle) = stateFlow.update { it.copy(subtitleStyle = style) }
    override suspend fun updateDspConfig(config: DspConfig) = stateFlow.update { it.copy(dspConfig = config) }
    override suspend fun updateThemePreset(preset: ThemePreset) = stateFlow.update { it.copy(themePreset = preset) }
    override suspend fun updateGlassOpacity(opacity: Float) = stateFlow.update { it.copy(glassOpacity = opacity) }
    override suspend fun updateCompactDensity(compact: Boolean) = stateFlow.update { it.copy(compactDensity = compact) }
    override suspend fun updateGestureHudConfig(config: GestureHudConfig) = stateFlow.update { it.copy(gestureHudConfig = config) }
    override suspend fun updateAutoFrameRateMatch(enabled: Boolean) = stateFlow.update { it.copy(autoFrameRateMatch = enabled) }
    override suspend fun updateHardwareAudioOffload(enabled: Boolean) = stateFlow.update { it.copy(hardwareAudioOffload = enabled) }
    override suspend fun updateLowBatteryGuard(enabled: Boolean) = stateFlow.update { it.copy(lowBatteryGuard = enabled) }
    override suspend fun updateAudiobookAutoMode(enabled: Boolean) = stateFlow.update { it.copy(audiobookAutoMode = enabled) }
    override suspend fun updateGithubUpdateRepo(repo: String) = stateFlow.update { it.copy(githubUpdateRepo = repo) }
    override suspend fun updateUpdateChannel(channel: UpdateChannel) = stateFlow.update { it.copy(updateChannel = channel) }
    override suspend fun updateVaultPinHash(pinHash: String?) = stateFlow.update { it.copy(vaultPinHash = pinHash) }
    override suspend fun updateVaultAutoLockMinutes(minutes: Int) = stateFlow.update { it.copy(vaultAutoLockMinutes = minutes) }
    override suspend fun updateWifiDropAutoStopMinutes(minutes: Int) = stateFlow.update { it.copy(wifiDropAutoStopMinutes = minutes) }
    override suspend fun updateAppLanguage(language: AppLanguage) = stateFlow.update { it.copy(appLanguage = language) }
    override suspend fun updateHasCompletedOnboarding(completed: Boolean) = stateFlow.update { it.copy(hasCompletedOnboarding = completed) }
    override suspend fun restoreAllSettings(settings: AppSettings) {
        stateFlow.value = settings
    }
}

fun createTestRepository(
    db: ApexDatabase,
    scanner: MediaStorageScanner,
    fileOps: FileOperationsManager,
    dispatchers: DispatcherProvider
): MediaLibraryRepository = MediaLibraryRepository(
    mediaDao = db.mediaDao(),
    trackPreferencesDao = db.trackPreferencesDao(),
    historyDao = db.historyDao(),
    playlistDao = db.playlistDao(),
    safRootDao = db.safRootDao(),
    bookmarkDao = db.bookmarkDao(),
    savedStreamDao = db.savedStreamDao(),
    seriesSkipRuleDao = db.seriesSkipRuleDao(),
    vaultDao = db.vaultDao(),
    deviceDspProfileDao = db.deviceDspProfileDao(),
    networkShareDao = db.networkShareDao(),
    scanner = scanner,
    fileOps = fileOps,
    dispatchers = dispatchers
)
