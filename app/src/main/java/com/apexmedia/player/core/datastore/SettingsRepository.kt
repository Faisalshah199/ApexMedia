package com.apexmedia.player.core.datastore

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.apexmedia.player.BuildConfig
import com.apexmedia.player.core.model.AppSettings
import com.apexmedia.player.core.model.DecoderMode
import com.apexmedia.player.core.model.DspConfig
import com.apexmedia.player.core.model.GestureHudConfig
import com.apexmedia.player.core.model.SubtitleStyle
import com.apexmedia.player.core.model.ThemePreset
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

private val Context.apexSettingsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "apex_media_settings"
)

interface SettingsRepository {
    val settings: Flow<AppSettings>
    suspend fun updateOfflineOnlyMode(enabled: Boolean)
    suspend fun updateDefaultDecoderMode(mode: DecoderMode)
    suspend fun updateDoubleTapSeekSeconds(seconds: Int)
    suspend fun updateResumeOnConnect(enabled: Boolean)
    suspend fun updateShowHiddenFiles(show: Boolean)
    suspend fun updateAutoResumeVideos(enabled: Boolean)
    suspend fun updateGaplessPlayback(enabled: Boolean)
    suspend fun updateKeepScreenOnVideo(enabled: Boolean)
    suspend fun updateSubtitleStyle(style: SubtitleStyle)
    suspend fun updateDspConfig(config: DspConfig)
    suspend fun updateThemePreset(preset: ThemePreset)
    suspend fun updateGlassOpacity(opacity: Float)
    suspend fun updateCompactDensity(compact: Boolean)
    suspend fun updateGestureHudConfig(config: GestureHudConfig)
    suspend fun updateAutoFrameRateMatch(enabled: Boolean)
    suspend fun updateHardwareAudioOffload(enabled: Boolean)
    suspend fun updateLowBatteryGuard(enabled: Boolean)
    suspend fun updateAudiobookAutoMode(enabled: Boolean)
    suspend fun updateGithubUpdateRepo(repo: String)
    suspend fun updateVaultPinHash(pinHash: String?)
    suspend fun restoreAllSettings(settings: AppSettings)
}

@Singleton
class DataStoreSettingsRepository @Inject constructor(
    @ApplicationContext private val context: Context
) : SettingsRepository {

    private val json = Json { ignoreUnknownKeys = true }

    private object Keys {
        val OFFLINE_ONLY = booleanPreferencesKey("offline_only_mode")
        val DEFAULT_DECODER = stringPreferencesKey("default_decoder_mode")
        val DOUBLE_TAP_SEEK = intPreferencesKey("double_tap_seek_seconds")
        val RESUME_ON_CONNECT = booleanPreferencesKey("resume_on_connect")
        val SHOW_HIDDEN_FILES = booleanPreferencesKey("show_hidden_files")
        val AUTO_RESUME_VIDEOS = booleanPreferencesKey("auto_resume_videos")
        val GAPLESS_PLAYBACK = booleanPreferencesKey("gapless_playback")
        val KEEP_SCREEN_ON = booleanPreferencesKey("keep_screen_on_video")
        val SUBTITLE_STYLE_JSON = stringPreferencesKey("subtitle_style_json")
        val DSP_CONFIG_JSON = stringPreferencesKey("dsp_config_json")
        val THEME_PRESET = stringPreferencesKey("theme_preset")
        val GLASS_OPACITY = floatPreferencesKey("glass_opacity")
        val COMPACT_DENSITY = booleanPreferencesKey("compact_density")
        val GESTURE_HUD_JSON = stringPreferencesKey("gesture_hud_json")
        val AUTO_FRAME_RATE = booleanPreferencesKey("auto_frame_rate_match")
        val HW_AUDIO_OFFLOAD = booleanPreferencesKey("hardware_audio_offload")
        val LOW_BATTERY_GUARD = booleanPreferencesKey("low_battery_guard")
        val AUDIOBOOK_AUTO_MODE = booleanPreferencesKey("audiobook_auto_mode")
        val GITHUB_UPDATE_REPO = stringPreferencesKey("github_update_repo")
        val VAULT_PIN_HASH = stringPreferencesKey("vault_pin_hash")
    }

    override val settings: Flow<AppSettings> = context.apexSettingsDataStore.data
        .catch { cause ->
            if (cause is IOException) emit(androidx.datastore.preferences.core.emptyPreferences())
            else throw cause
        }
        .map { prefs ->
            val doubleTap = (prefs[Keys.DOUBLE_TAP_SEEK] ?: 10).coerceIn(5, 60)
            val parsedGestureHud = prefs[Keys.GESTURE_HUD_JSON]
                ?.let { runCatching { json.decodeFromString<GestureHudConfig>(it) }.getOrNull() }
                ?: GestureHudConfig(doubleTapSeconds = doubleTap)

            AppSettings(
                offlineOnlyMode = prefs[Keys.OFFLINE_ONLY] ?: false,
                defaultDecoderMode = prefs[Keys.DEFAULT_DECODER]
                    ?.let { runCatching { DecoderMode.valueOf(it) }.getOrNull() }
                    ?: DecoderMode.AUTO,
                doubleTapSeekSeconds = doubleTap,
                resumeOnConnect = prefs[Keys.RESUME_ON_CONNECT] ?: false,
                showHiddenFiles = prefs[Keys.SHOW_HIDDEN_FILES] ?: false,
                autoResumeVideos = prefs[Keys.AUTO_RESUME_VIDEOS] ?: true,
                gaplessPlayback = prefs[Keys.GAPLESS_PLAYBACK] ?: true,
                keepScreenOnVideo = prefs[Keys.KEEP_SCREEN_ON] ?: true,
                subtitleStyle = prefs[Keys.SUBTITLE_STYLE_JSON]
                    ?.let { runCatching { json.decodeFromString<SubtitleStyle>(it) }.getOrNull() }
                    ?: SubtitleStyle(),
                dspConfig = prefs[Keys.DSP_CONFIG_JSON]
                    ?.let { runCatching { json.decodeFromString<DspConfig>(it) }.getOrNull() }
                    ?: DspConfig(),
                themePreset = prefs[Keys.THEME_PRESET]
                    ?.let { runCatching { ThemePreset.valueOf(it) }.getOrNull() }
                    ?: ThemePreset.OBSIDIAN_CINEMA,
                glassOpacity = (prefs[Keys.GLASS_OPACITY] ?: 0.72f).coerceIn(0.35f, 0.96f),
                compactDensity = prefs[Keys.COMPACT_DENSITY] ?: false,
                gestureHudConfig = parsedGestureHud.copy(doubleTapSeconds = doubleTap),
                autoFrameRateMatch = prefs[Keys.AUTO_FRAME_RATE] ?: true,
                hardwareAudioOffload = prefs[Keys.HW_AUDIO_OFFLOAD] ?: true,
                lowBatteryGuard = prefs[Keys.LOW_BATTERY_GUARD] ?: true,
                audiobookAutoMode = prefs[Keys.AUDIOBOOK_AUTO_MODE] ?: true,
                githubUpdateRepo = prefs[Keys.GITHUB_UPDATE_REPO]
                    ?.takeIf { it.isNotBlank() }
                    ?: BuildConfig.GITHUB_UPDATE_REPO,
                vaultPinHash = prefs[Keys.VAULT_PIN_HASH]?.takeIf { it.isNotBlank() }
            )
        }

    override suspend fun updateOfflineOnlyMode(enabled: Boolean) {
        context.apexSettingsDataStore.edit { it[Keys.OFFLINE_ONLY] = enabled }
    }

    override suspend fun updateDefaultDecoderMode(mode: DecoderMode) {
        context.apexSettingsDataStore.edit { it[Keys.DEFAULT_DECODER] = mode.name }
    }

    override suspend fun updateDoubleTapSeekSeconds(seconds: Int) {
        val clamped = seconds.coerceIn(5, 60)
        context.apexSettingsDataStore.edit { it[Keys.DOUBLE_TAP_SEEK] = clamped }
    }

    override suspend fun updateResumeOnConnect(enabled: Boolean) {
        context.apexSettingsDataStore.edit { it[Keys.RESUME_ON_CONNECT] = enabled }
    }

    override suspend fun updateShowHiddenFiles(show: Boolean) {
        context.apexSettingsDataStore.edit { it[Keys.SHOW_HIDDEN_FILES] = show }
    }

    override suspend fun updateAutoResumeVideos(enabled: Boolean) {
        context.apexSettingsDataStore.edit { it[Keys.AUTO_RESUME_VIDEOS] = enabled }
    }

    override suspend fun updateGaplessPlayback(enabled: Boolean) {
        context.apexSettingsDataStore.edit { it[Keys.GAPLESS_PLAYBACK] = enabled }
    }

    override suspend fun updateKeepScreenOnVideo(enabled: Boolean) {
        context.apexSettingsDataStore.edit { it[Keys.KEEP_SCREEN_ON] = enabled }
    }

    override suspend fun updateSubtitleStyle(style: SubtitleStyle) {
        context.apexSettingsDataStore.edit { it[Keys.SUBTITLE_STYLE_JSON] = json.encodeToString(style) }
    }

    override suspend fun updateDspConfig(config: DspConfig) {
        context.apexSettingsDataStore.edit { it[Keys.DSP_CONFIG_JSON] = json.encodeToString(config) }
    }

    override suspend fun updateThemePreset(preset: ThemePreset) {
        context.apexSettingsDataStore.edit { it[Keys.THEME_PRESET] = preset.name }
    }

    override suspend fun updateGlassOpacity(opacity: Float) {
        context.apexSettingsDataStore.edit { it[Keys.GLASS_OPACITY] = opacity.coerceIn(0.35f, 0.96f) }
    }

    override suspend fun updateCompactDensity(compact: Boolean) {
        context.apexSettingsDataStore.edit { it[Keys.COMPACT_DENSITY] = compact }
    }

    override suspend fun updateGestureHudConfig(config: GestureHudConfig) {
        context.apexSettingsDataStore.edit {
            it[Keys.GESTURE_HUD_JSON] = json.encodeToString(config)
            it[Keys.DOUBLE_TAP_SEEK] = config.doubleTapSeconds.coerceIn(5, 60)
        }
    }

    override suspend fun updateAutoFrameRateMatch(enabled: Boolean) {
        context.apexSettingsDataStore.edit { it[Keys.AUTO_FRAME_RATE] = enabled }
    }

    override suspend fun updateHardwareAudioOffload(enabled: Boolean) {
        context.apexSettingsDataStore.edit { it[Keys.HW_AUDIO_OFFLOAD] = enabled }
    }

    override suspend fun updateLowBatteryGuard(enabled: Boolean) {
        context.apexSettingsDataStore.edit { it[Keys.LOW_BATTERY_GUARD] = enabled }
    }

    override suspend fun updateAudiobookAutoMode(enabled: Boolean) {
        context.apexSettingsDataStore.edit { it[Keys.AUDIOBOOK_AUTO_MODE] = enabled }
    }

    override suspend fun updateGithubUpdateRepo(repo: String) {
        context.apexSettingsDataStore.edit { it[Keys.GITHUB_UPDATE_REPO] = repo.trim() }
    }

    override suspend fun updateVaultPinHash(pinHash: String?) {
        context.apexSettingsDataStore.edit { prefs ->
            if (pinHash.isNullOrBlank()) prefs.remove(Keys.VAULT_PIN_HASH)
            else prefs[Keys.VAULT_PIN_HASH] = pinHash
        }
    }

    override suspend fun restoreAllSettings(settings: AppSettings) {
        context.apexSettingsDataStore.edit { prefs ->
            prefs[Keys.OFFLINE_ONLY] = settings.offlineOnlyMode
            prefs[Keys.DEFAULT_DECODER] = settings.defaultDecoderMode.name
            prefs[Keys.DOUBLE_TAP_SEEK] = settings.doubleTapSeekSeconds.coerceIn(5, 60)
            prefs[Keys.RESUME_ON_CONNECT] = settings.resumeOnConnect
            prefs[Keys.SHOW_HIDDEN_FILES] = settings.showHiddenFiles
            prefs[Keys.AUTO_RESUME_VIDEOS] = settings.autoResumeVideos
            prefs[Keys.GAPLESS_PLAYBACK] = settings.gaplessPlayback
            prefs[Keys.KEEP_SCREEN_ON] = settings.keepScreenOnVideo
            prefs[Keys.SUBTITLE_STYLE_JSON] = json.encodeToString(settings.subtitleStyle)
            prefs[Keys.DSP_CONFIG_JSON] = json.encodeToString(settings.dspConfig)
            prefs[Keys.THEME_PRESET] = settings.themePreset.name
            prefs[Keys.GLASS_OPACITY] = settings.glassOpacity.coerceIn(0.35f, 0.96f)
            prefs[Keys.COMPACT_DENSITY] = settings.compactDensity
            prefs[Keys.GESTURE_HUD_JSON] = json.encodeToString(settings.gestureHudConfig)
            prefs[Keys.AUTO_FRAME_RATE] = settings.autoFrameRateMatch
            prefs[Keys.HW_AUDIO_OFFLOAD] = settings.hardwareAudioOffload
            prefs[Keys.LOW_BATTERY_GUARD] = settings.lowBatteryGuard
            prefs[Keys.AUDIOBOOK_AUTO_MODE] = settings.audiobookAutoMode
            if (settings.githubUpdateRepo.isNotBlank()) {
                prefs[Keys.GITHUB_UPDATE_REPO] = settings.githubUpdateRepo
            }
            if (!settings.vaultPinHash.isNullOrBlank()) {
                prefs[Keys.VAULT_PIN_HASH] = settings.vaultPinHash
            }
        }
    }
}
