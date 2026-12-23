package com.apexmedia.player.core.datastore

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.apexmedia.player.core.model.AppSettings
import com.apexmedia.player.core.model.DecoderMode
import com.apexmedia.player.core.model.DspConfig
import com.apexmedia.player.core.model.SubtitleStyle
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
    }

    override val settings: Flow<AppSettings> = context.apexSettingsDataStore.data
        .catch { cause ->
            if (cause is IOException) emit(androidx.datastore.preferences.core.emptyPreferences())
            else throw cause
        }
        .map { prefs ->
            AppSettings(
                offlineOnlyMode = prefs[Keys.OFFLINE_ONLY] ?: false,
                defaultDecoderMode = prefs[Keys.DEFAULT_DECODER]
                    ?.let { runCatching { DecoderMode.valueOf(it) }.getOrNull() }
                    ?: DecoderMode.AUTO,
                doubleTapSeekSeconds = (prefs[Keys.DOUBLE_TAP_SEEK] ?: 10).coerceIn(5, 60),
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
                    ?: DspConfig()
            )
        }

    override suspend fun updateOfflineOnlyMode(enabled: Boolean) {
        context.apexSettingsDataStore.edit { it[Keys.OFFLINE_ONLY] = enabled }
    }

    override suspend fun updateDefaultDecoderMode(mode: DecoderMode) {
        context.apexSettingsDataStore.edit { it[Keys.DEFAULT_DECODER] = mode.name }
    }

    override suspend fun updateDoubleTapSeekSeconds(seconds: Int) {
        context.apexSettingsDataStore.edit { it[Keys.DOUBLE_TAP_SEEK] = seconds.coerceIn(5, 60) }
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
}
