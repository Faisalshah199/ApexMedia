package com.apexmedia.player.core.model

import kotlinx.serialization.Serializable

enum class MediaType {
    VIDEO,
    AUDIO
}

enum class StorageSource {
    MEDIA_STORE,
    SAF_TREE,
    NETWORK_STREAM,
    EXTERNAL_INTENT
}

enum class DecoderMode {
    AUTO,
    HARDWARE,
    SOFTWARE
}

enum class AspectRatioMode(val label: String) {
    FIT("Fit"),
    FILL("Fill"),
    ZOOM("Zoom"),
    STRETCH("Stretch"),
    RATIO_16_9("16:9"),
    RATIO_4_3("4:3"),
    RATIO_21_9("21:9")
}

enum class PlaybackMode {
    NORMAL,
    PIP,
    BACKGROUND_AUDIO,
    AB_LOOP
}

enum class OrientationMode(val label: String) {
    AUTO("Auto"),
    PORTRAIT("Portrait"),
    LANDSCAPE("Landscape"),
    LOCKED_CURRENT("Locked")
}

enum class RepeatMode {
    OFF,
    ONE,
    ALL
}

enum class SortOrder(val label: String) {
    NAME_ASC("Name (A-Z)"),
    NAME_DESC("Name (Z-A)"),
    DATE_DESC("Newest First"),
    DATE_ASC("Oldest First"),
    SIZE_DESC("Largest First"),
    DURATION_DESC("Longest First")
}

enum class AudioFocusState {
    GAIN,
    LOSS_TRANSIENT,
    LOSS_TRANSIENT_CAN_DUCK,
    LOSS
}

enum class AudioOutputRoute {
    SPEAKER,
    WIRED_HEADSET,
    BLUETOOTH,
    USB_AUDIO
}

enum class ReplayGainMode(val label: String) {
    OFF("Off"),
    TRACK("Track"),
    ALBUM("Album")
}

enum class SubtitleFontFamily(val label: String) {
    SANS_SERIF("Sans"),
    SERIF("Serif"),
    MONOSPACE("Mono"),
    SANS_BOLD("Bold")
}

enum class SubtitleEncoding(val label: String, val charsetName: String?) {
    AUTO("Auto-Detect", null),
    UTF_8("UTF-8", "UTF-8"),
    UTF_16("UTF-16", "UTF-16"),
    WINDOWS_1252("Windows-1252 (Western)", "windows-1252"),
    WINDOWS_1256("Windows-1256 (Arabic/Urdu)", "windows-1256"),
    ISO_8859_1("ISO-8859-1 (Latin-1)", "ISO-8859-1"),
    SHIFT_JIS("Shift-JIS (Japanese)", "Shift_JIS"),
    GBK("GBK (Chinese)", "GBK"),
    KOI8_R("KOI8-R (Cyrillic)", "KOI8-R")
}

data class MediaItem(
    val id: String,
    val uri: String,
    val title: String,
    val displayName: String,
    val mediaType: MediaType,
    val storageSource: StorageSource,
    val mimeType: String = "",
    val folderPath: String = "",
    val folderName: String = "",
    val durationMs: Long = 0L,
    val sizeBytes: Long = 0L,
    val dateAddedSec: Long = 0L,
    val dateModifiedSec: Long = 0L,
    val width: Int = 0,
    val height: Int = 0,
    val frameRate: Float = 0f,
    val bitrate: Int = 0,
    val artist: String = "Unknown Artist",
    val album: String = "Unknown Album",
    val genre: String = "Unknown Genre",
    val trackNumber: Int = 0,
    val year: Int = 0,
    val albumId: Long = 0L,
    val artworkUri: String? = null,
    val replayGainTrackDb: Float? = null,
    val replayGainAlbumDb: Float? = null,
    val replayGainPeak: Float? = null,
    val isFavorite: Boolean = false,
    val isHidden: Boolean = false,
    val resumePositionMs: Long = 0L,
    val playCount: Int = 0,
    val lastPlayedAtMs: Long = 0L,
    val isCompleted: Boolean = false
)

data class AudioTrackInfo(
    val id: String,
    val groupIndex: Int,
    val trackIndex: Int,
    val label: String,
    val language: String,
    val codec: String,
    val channelCount: Int,
    val sampleRate: Int,
    val isSelected: Boolean,
    val delayMs: Long = 0L
)

data class SubtitleTrackInfo(
    val id: String,
    val groupIndex: Int,
    val trackIndex: Int,
    val label: String,
    val language: String,
    val format: String,
    val isExternal: Boolean,
    val externalUri: String? = null,
    val isSelected: Boolean
)

data class AbLoopState(
    val pointAMs: Long? = null,
    val pointBMs: Long? = null
) {
    val isActive: Boolean
        get() = pointAMs != null && pointBMs != null && pointBMs > pointAMs

    fun shouldLoopAt(positionMs: Long): Boolean {
        val a = pointAMs ?: return false
        val b = pointBMs ?: return false
        return b > a && positionMs >= b
    }

    fun setPointA(positionMs: Long): AbLoopState {
        val clampedA = positionMs.coerceAtLeast(0L)
        val newB = pointBMs?.takeIf { it > clampedA }
        return AbLoopState(pointAMs = clampedA, pointBMs = newB)
    }

    fun setPointB(positionMs: Long): AbLoopState {
        val currentA = pointAMs ?: return AbLoopState(pointAMs = 0L, pointBMs = positionMs.coerceAtLeast(500L))
        return if (positionMs > currentA + 100L) {
            copy(pointBMs = positionMs)
        } else {
            copy(pointBMs = currentA + 500L)
        }
    }

    fun clear(): AbLoopState = AbLoopState()
}

@Serializable
data class SubtitleStyle(
    val fontFamily: SubtitleFontFamily = SubtitleFontFamily.SANS_SERIF,
    val fontSizeSp: Float = 20f,
    val verticalPositionPercent: Float = 88f,
    val textColorArgb: Long = 0xFFFFFFFFL,
    val outlineColorArgb: Long = 0xFF000000L,
    val outlineWidthDp: Float = 2f,
    val backgroundOpacity: Float = 0.45f,
    val encoding: SubtitleEncoding = SubtitleEncoding.AUTO
)

@Serializable
data class EqBand(
    val index: Int,
    val centerFreqHz: Int,
    val gainDb: Float = 0f,
    val qFactor: Float = 1.41f
)

enum class EqPreset(val label: String, val gainsDb: List<Float>) {
    FLAT("Flat", listOf(0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f)),
    BASS_BOOST("Bass Boost", listOf(6.5f, 5.5f, 4.0f, 1.5f, 0f, 0f, 0f, 0.5f, 1.0f, 1.0f)),
    ROCK("Rock", listOf(4.5f, 3.5f, 2.0f, -1.0f, -2.0f, 0.5f, 2.5f, 3.5f, 4.0f, 4.0f)),
    POP("Pop", listOf(-1.0f, 1.5f, 3.5f, 4.0f, 2.5f, 0f, -1.0f, -0.5f, 1.5f, 2.0f)),
    JAZZ("Jazz", listOf(2.5f, 1.5f, 0.5f, 1.5f, -1.5f, -1.5f, 0f, 1.5f, 2.5f, 3.0f)),
    CLASSICAL("Classical", listOf(3.5f, 2.5f, 1.5f, 0f, -1.0f, -1.0f, 0f, 2.0f, 3.0f, 4.0f)),
    VOCAL("Vocal", listOf(-2.0f, -1.5f, 0f, 2.5f, 4.5f, 4.5f, 2.5f, 0.5f, -1.0f, -1.5f)),
    ELECTRONIC("Electronic", listOf(5.0f, 4.0f, 1.5f, 0f, -2.0f, 1.5f, 1.0f, 2.5f, 4.0f, 4.5f)),
    TREBLE_BOOST("Treble", listOf(0f, 0f, 0f, 0f, 0.5f, 1.5f, 3.0f, 4.5f, 5.5f, 6.0f)),
    // AutoEQ Headphone / IEM Target Curves
    HARMAN_TARGET("AutoEQ Harman", listOf(4.2f, 3.5f, 1.8f, -0.8f, -0.5f, 0.5f, 2.4f, 3.2f, 1.5f, 0.5f)),
    STUDIO_REFERENCE("Studio Ref", listOf(0.5f, 0.3f, 0f, 0f, 0f, 0.2f, 0.5f, 0.4f, 0.3f, 0.2f)),
    WARM_IEM("Warm IEM", listOf(3.5f, 3.0f, 2.0f, 1.0f, 0.5f, -0.5f, -1.0f, -0.5f, 0.5f, 0f)),
    BASSHEAD("AutoEQ Bass", listOf(7.5f, 6.5f, 4.5f, 1.5f, -0.5f, 0f, 0.8f, 1.5f, 1.2f, 0.8f)),
    AIRY_TREBLE("Airy Hi-Fi", listOf(1.0f, 0.5f, 0f, -0.5f, 0f, 0.5f, 1.8f, 3.5f, 4.8f, 5.5f)),
    CUSTOM("Custom", listOf(0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f));

    companion object {
        val STANDARD_FREQUENCIES_HZ: List<Int> = listOf(
            31, 62, 125, 250, 500, 1000, 2000, 4000, 8000, 16000
        )

        fun defaultBands(preset: EqPreset = FLAT): List<EqBand> =
            STANDARD_FREQUENCIES_HZ.mapIndexed { idx, freq ->
                EqBand(
                    index = idx,
                    centerFreqHz = freq,
                    gainDb = preset.gainsDb.getOrElse(idx) { 0f }
                )
            }
    }
}

@Serializable
data class DspConfig(
    val enabled: Boolean = false,
    val preset: EqPreset = EqPreset.FLAT,
    val bands: List<EqBand> = EqPreset.defaultBands(EqPreset.FLAT),
    val preampDb: Float = 0f,
    val bassBoostStrength: Int = 0,
    val virtualizerStrength: Int = 0,
    val stereoBalance: Float = 0f,
    val replayGainMode: ReplayGainMode = ReplayGainMode.TRACK,
    val crossfadeSeconds: Int = 0,
    val drcNightMode: Boolean = false,
    val headphoneCrossfeed: Boolean = false,
    val skipSilence: Boolean = false,
    val pitchSemitones: Float = 0f
) {
    fun withPreset(newPreset: EqPreset): DspConfig = copy(
        enabled = newPreset != EqPreset.FLAT || bassBoostStrength > 0 || virtualizerStrength > 0 || stereoBalance != 0f || drcNightMode || headphoneCrossfeed,
        preset = newPreset,
        bands = EqPreset.defaultBands(newPreset)
    )

    fun withBandGain(bandIndex: Int, gainDb: Float): DspConfig {
        val clamped = gainDb.coerceIn(-12f, 12f)
        val updated = bands.map { band ->
            if (band.index == bandIndex) band.copy(gainDb = clamped) else band
        }
        return copy(enabled = true, preset = EqPreset.CUSTOM, bands = updated)
    }

    fun withBandQFactor(bandIndex: Int, qFactor: Float): DspConfig {
        val clamped = qFactor.coerceIn(0.4f, 6.0f)
        val updated = bands.map { band ->
            if (band.index == bandIndex) band.copy(qFactor = clamped) else band
        }
        return copy(enabled = true, preset = EqPreset.CUSTOM, bands = updated)
    }

    fun isNeutralForOffload(): Boolean {
        val hasActiveBand = enabled && bands.any { kotlin.math.abs(it.gainDb) > 0.05f }
        return !hasActiveBand &&
            kotlin.math.abs(preampDb) < 0.05f &&
            bassBoostStrength == 0 &&
            virtualizerStrength == 0 &&
            kotlin.math.abs(stereoBalance) < 0.01f &&
            !drcNightMode &&
            !headphoneCrossfeed &&
            !skipSilence &&
            kotlin.math.abs(pitchSemitones) < 0.01f &&
            crossfadeSeconds == 0
    }
}

data class SleepTimerState(
    val isActive: Boolean = false,
    val remainingMs: Long = 0L,
    val stopAtEndOfTrack: Boolean = false
)

data class TrackPreferences(
    val mediaId: String,
    val resumePositionMs: Long = 0L,
    val audioTrackId: String? = null,
    val audioDelayByTrackMs: Map<String, Long> = emptyMap(),
    val subtitleTrackId: String? = null,
    val externalSubtitleUri: String? = null,
    val subtitleDelayMs: Long = 0L,
    val subtitleEncoding: SubtitleEncoding = SubtitleEncoding.AUTO,
    val playbackSpeed: Float = 1.0f,
    val pitchCorrection: Boolean = true,
    val decoderMode: DecoderMode = DecoderMode.AUTO,
    val aspectRatioMode: AspectRatioMode = AspectRatioMode.FIT
)

data class Playlist(
    val id: Long,
    val name: String,
    val createdAtMs: Long,
    val trackCount: Int = 0
)

data class FolderNode(
    val path: String,
    val name: String,
    val treeUri: String? = null,
    val storageSource: StorageSource,
    val videoCount: Int = 0,
    val audioCount: Int = 0,
    val subFolderCount: Int = 0,
    val isHidden: Boolean = false,
    val totalSizeBytes: Long = 0L
)

enum class VideoPicturePreset(
    val label: String,
    val brightnessOffset: Float,
    val contrast: Float,
    val saturation: Float,
    val warmTintAlpha: Float
) {
    STANDARD("Standard", 0f, 1.0f, 1.0f, 0f),
    CINEMA("Cinema", -0.04f, 1.12f, 1.08f, 0.06f),
    VIVID("Vivid", 0.04f, 1.18f, 1.28f, 0f),
    NIGHT("Night Care", -0.08f, 0.96f, 0.90f, 0.24f),
    MONO("Noir Mono", 0f, 1.15f, 0.0f, 0f)
}

data class VideoTransformState(
    val mirrorHorizontal: Boolean = false,
    val flipVertical: Boolean = false,
    val rotationDegrees: Int = 0, // 0, 90, 180, 270
    val picturePreset: VideoPicturePreset = VideoPicturePreset.STANDARD,
    val brightnessOffset: Float = 0f,   // -0.35f..+0.35f
    val contrast: Float = 1.0f,         // 0.6f..1.5f
    val saturation: Float = 1.0f,       // 0.0f..1.8f
    val warmTintAlpha: Float = 0f       // 0.0f..0.40f
) {
    fun withPreset(preset: VideoPicturePreset): VideoTransformState = copy(
        picturePreset = preset,
        brightnessOffset = preset.brightnessOffset,
        contrast = preset.contrast,
        saturation = preset.saturation,
        warmTintAlpha = preset.warmTintAlpha
    )

    fun rotate90(): VideoTransformState = copy(rotationDegrees = (rotationDegrees + 90) % 360)
}

enum class VisualizerStyle(val label: String) {
    BARS("Spectrum Bars"),
    MIRROR_WAVE("Mirror Wave"),
    RADIAL_PULSE("Pulse Ring")
}

data class MediaBookmark(
    val id: Long = 0L,
    val mediaId: String,
    val positionMs: Long,
    val label: String,
    val createdAtMs: Long = System.currentTimeMillis()
)

data class SavedStream(
    val id: Long = 0L,
    val url: String,
    val title: String,
    val category: String = "Stream",
    val createdAtMs: Long = System.currentTimeMillis()
)

@Serializable
enum class ThemePreset(val label: String) {
    OLED_BLACK("True OLED Black"),
    OBSIDIAN_CINEMA("Obsidian Cinema"),
    EMERALD_STUDIO("Emerald Studio"),
    CRIMSON_THEATER("Crimson Theater"),
    GOLD_ROYAL("Royal Gold"),
    DYNAMIC_YOU("Material You")
}

@Serializable
enum class GestureAction(val label: String) {
    BRIGHTNESS("Brightness"),
    VOLUME_BOOST("Volume + 200% Boost"),
    SCRUB("Seek / Scrub"),
    NONE("Disabled")
}

@Serializable
data class GestureHudConfig(
    val leftSwipeAction: GestureAction = GestureAction.BRIGHTNESS,
    val rightSwipeAction: GestureAction = GestureAction.VOLUME_BOOST,
    val doubleTapSeconds: Int = 10,
    val longPressSpeed: Float = 2.0f,
    val minimalHudMode: Boolean = false,
    val kidsLockMode: Boolean = false,
    val hapticFeedbackEnabled: Boolean = true,
    val largeControlsMode: Boolean = false
)

@Serializable
enum class BackBehaviorMode(val label: String) {
    SMART_DEFAULT("Stop when BG play off (Default)"),
    ALWAYS_STOP("Always stop on Back"),
    MINIMIZE_TO_BG("Minimize to background")
}

@Serializable
enum class AppLanguage(val label: String, val tag: String?) {
    SYSTEM("System Default", null),
    ENGLISH("English", "en"),
    URDU("اردو (Urdu)", "ur"),
    ARABIC("العربية (Arabic)", "ar")
}

@Serializable
enum class UpdateChannel(val label: String) {
    STABLE("Stable"),
    BETA("Beta / Pre-release")
}

data class MediaChapter(
    val index: Int,
    val title: String,
    val startMs: Long,
    val endMs: Long
)

@Serializable
data class SeriesSkipRule(
    val folderKey: String,
    val introSkipSec: Int = 85,
    val outroSkipSec: Int = 0,
    val autoSkipEnabled: Boolean = false
)

data class SeriesGroup(
    val seriesTitle: String,
    val folderPath: String,
    val episodes: List<MediaItem>,
    val watchedCount: Int,
    val nextUpEpisode: MediaItem?
)

@Serializable
data class NetworkShare(
    val id: Long = 0L,
    val name: String,
    val protocol: String = "WEBDAV", // WEBDAV, HTTP_INDEX
    val baseUrl: String,
    val username: String = "",
    val createdAtMs: Long = System.currentTimeMillis()
)

@Serializable
data class DeviceDspProfile(
    val outputRoute: AudioOutputRoute,
    val dspConfig: DspConfig
)

enum class SmartPlaylistKind(val label: String) {
    LOSSLESS_AUDIO("Lossless Hi-Res Audio"),
    FEATURE_MOVIES("Feature Movies (45m+)"),
    UNWATCHED_VIDEOS("Unwatched Videos"),
    SHORT_CLIPS("Quick Clips (< 5m)"),
    TOP_PLAYED("Most Played"),
    RECENTLY_ADDED("Recently Added")
}

data class LibraryInsights(
    val totalVideos: Int = 0,
    val totalAudio: Int = 0,
    val totalStorageBytes: Long = 0L,
    val totalWatchTimeMs: Long = 0L,
    val losslessTrackCount: Int = 0,
    val uhd4kVideoCount: Int = 0,
    val topArtist: String? = null,
    val topGenre: String? = null
)

@Serializable
data class AppSettings(
    val offlineOnlyMode: Boolean = false,
    val defaultDecoderMode: DecoderMode = DecoderMode.AUTO,
    val doubleTapSeekSeconds: Int = 10,
    val resumeOnConnect: Boolean = false, // Strict default: OFF unless explicitly enabled
    val backgroundPlayEnabled: Boolean = false, // Strict default: OFF unless explicitly enabled
    val backBehaviorMode: BackBehaviorMode = BackBehaviorMode.SMART_DEFAULT,
    val showHiddenFiles: Boolean = false,
    val autoResumeVideos: Boolean = true,
    val gaplessPlayback: Boolean = true,
    val keepScreenOnVideo: Boolean = true,
    val subtitleStyle: SubtitleStyle = SubtitleStyle(),
    val dspConfig: DspConfig = DspConfig(),
    val themePreset: ThemePreset = ThemePreset.OBSIDIAN_CINEMA,
    val glassOpacity: Float = 0.72f,
    val compactDensity: Boolean = false,
    val gestureHudConfig: GestureHudConfig = GestureHudConfig(),
    val autoFrameRateMatch: Boolean = true,
    val hardwareAudioOffload: Boolean = true,
    val lowBatteryGuard: Boolean = true,
    val audiobookAutoMode: Boolean = true,
    val githubUpdateRepo: String = "",
    val updateChannel: UpdateChannel = UpdateChannel.STABLE,
    val vaultPinHash: String? = null,
    val vaultAutoLockMinutes: Int = 5,
    val wifiDropAutoStopMinutes: Int = 10,
    val appLanguage: AppLanguage = AppLanguage.SYSTEM,
    val hasCompletedOnboarding: Boolean = false
)
