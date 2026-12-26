package com.apexmedia.player.feature.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.apexmedia.player.BuildConfig
import com.apexmedia.player.core.database.SafRootEntity
import com.apexmedia.player.core.model.AppSettings
import com.apexmedia.player.core.model.AudioOutputRoute
import com.apexmedia.player.core.model.DecoderMode
import com.apexmedia.player.core.model.DeviceDspProfile
import com.apexmedia.player.core.model.GestureAction
import com.apexmedia.player.core.model.GestureHudConfig
import com.apexmedia.player.core.model.ThemePreset
import com.apexmedia.player.engine.updater.AvailableRelease
import com.apexmedia.player.engine.updater.SelfUpdateState
import com.apexmedia.player.ui.theme.EmeraldSuccess
import com.apexmedia.player.ui.theme.SkyAccent
import java.io.File
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    settings: AppSettings,
    safRoots: List<SafRootEntity>,
    onOfflineOnlyChanged: (Boolean) -> Unit,
    onDefaultDecoderChanged: (DecoderMode) -> Unit,
    onDoubleTapSeekChanged: (Int) -> Unit,
    onResumeOnConnectChanged: (Boolean) -> Unit,
    onShowHiddenFilesChanged: (Boolean) -> Unit,
    onAutoResumeVideosChanged: (Boolean) -> Unit,
    onGaplessPlaybackChanged: (Boolean) -> Unit,
    onKeepScreenOnChanged: (Boolean) -> Unit,
    onRemoveSafRoot: (String) -> Unit,
    onRescanLibrary: () -> Unit,
    modifier: Modifier = Modifier,
    deviceDspProfiles: List<DeviceDspProfile> = emptyList(),
    selfUpdateState: SelfUpdateState = SelfUpdateState.Idle,
    onThemePresetChanged: (ThemePreset) -> Unit = {},
    onGlassOpacityChanged: (Float) -> Unit = {},
    onCompactDensityChanged: (Boolean) -> Unit = {},
    onGestureHudConfigChanged: (GestureHudConfig) -> Unit = {},
    onAutoFrameRateMatchChanged: (Boolean) -> Unit = {},
    onHardwareAudioOffloadChanged: (Boolean) -> Unit = {},
    onLowBatteryGuardChanged: (Boolean) -> Unit = {},
    onAudiobookAutoModeChanged: (Boolean) -> Unit = {},
    onDeleteDeviceDspProfile: (AudioOutputRoute) -> Unit = {},
    onExportBackup: () -> Unit = {},
    onRestoreBackup: () -> Unit = {},
    onGithubRepoChanged: (String) -> Unit = {},
    onCheckForUpdate: () -> Unit = {},
    onDownloadAndInstallUpdate: (AvailableRelease) -> Unit = {},
    onInstallReadyApk: (File) -> Unit = {}
) {
    val gestureCfg = settings.gestureHudConfig
    var repoInput by remember(settings.githubUpdateRepo) { mutableStateOf(settings.githubUpdateRepo) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .testTag("settings_screen"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Settings & Pro Studio", style = MaterialTheme.typography.headlineMedium)

        // 1. Theme Studio (OLED True Black + Material You + Accents + Glass + Density)
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            modifier = Modifier.testTag("theme_studio_card")
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Theme Studio & OLED Power", style = MaterialTheme.typography.titleLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    ThemePreset.entries.forEach { preset ->
                        FilterChip(
                            selected = settings.themePreset == preset,
                            onClick = { onThemePresetChanged(preset) },
                            label = { Text(preset.label) },
                            modifier = Modifier.testTag("theme_preset_${preset.name}")
                        )
                    }
                }
                Text("HUD Glass Opacity: ${(settings.glassOpacity * 100).roundToInt()}%", style = MaterialTheme.typography.labelMedium)
                Slider(
                    value = settings.glassOpacity,
                    onValueChange = onGlassOpacityChanged,
                    valueRange = 0.35f..0.96f
                )
                SettingsToggleRow(
                    title = "Compact List Density",
                    subtitle = "Show more library entries per screen",
                    checked = settings.compactDensity,
                    onCheckedChange = onCompactDensityChanged,
                    tag = "setting_compact_density"
                )
            }
        }

        // 2. Ultra-Low Battery & Cinema Engine Core
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            modifier = Modifier.testTag("battery_core_card")
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Ultra-Low Battery & Performance Core", style = MaterialTheme.typography.titleLarge)
                SettingsToggleRow(
                    title = "Hardware Audio Offload",
                    subtitle = "Routes flat/neutral music straight to hardware DSP so the main CPU sleeps",
                    checked = settings.hardwareAudioOffload,
                    onCheckedChange = onHardwareAudioOffloadChanged,
                    tag = "setting_hw_offload"
                )
                SettingsToggleRow(
                    title = "Low-Battery Guard (≤15% / Power Saver)",
                    subtitle = "Automatically pauses spectrum FFT & slows HUD ticks when battery is low",
                    checked = settings.lowBatteryGuard,
                    onCheckedChange = onLowBatteryGuardChanged,
                    tag = "setting_low_battery_guard"
                )
                SettingsToggleRow(
                    title = "Auto Display Refresh-Rate Match",
                    subtitle = "Matches 24/25/30/60fps cinema cadence on Android 11+ displays",
                    checked = settings.autoFrameRateMatch,
                    onCheckedChange = onAutoFrameRateMatchChanged,
                    tag = "setting_auto_refresh_rate"
                )
                SettingsToggleRow(
                    title = "Auto Audiobook & Podcast Mode",
                    subtitle = "Switches to ±15s/±30s skip & Skip Silence for long tracks (25m+) or audiobook folders",
                    checked = settings.audiobookAutoMode,
                    onCheckedChange = onAudiobookAutoModeChanged,
                    tag = "setting_audiobook_auto"
                )
            }
        }

        // 3. Gesture, HUD & Kids Lock Studio
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            modifier = Modifier.testTag("gesture_hud_studio_card")
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Gesture, HUD & Kids Lock Studio", style = MaterialTheme.typography.titleLarge)
                Text("Left Vertical Swipe", style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    GestureAction.entries.forEach { act ->
                        FilterChip(
                            selected = gestureCfg.leftSwipeAction == act,
                            onClick = { onGestureHudConfigChanged(gestureCfg.copy(leftSwipeAction = act)) },
                            label = { Text(act.label) }
                        )
                    }
                }
                Text("Right Vertical Swipe", style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    GestureAction.entries.forEach { act ->
                        FilterChip(
                            selected = gestureCfg.rightSwipeAction == act,
                            onClick = { onGestureHudConfigChanged(gestureCfg.copy(rightSwipeAction = act)) },
                            label = { Text(act.label) }
                        )
                    }
                }
                Text("Long-Press Hold Boost Speed: ${"%.2f".format(gestureCfg.longPressSpeed)}x", style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(1.5f, 2.0f, 2.5f, 3.0f).forEach { spd ->
                        FilterChip(
                            selected = kotlin.math.abs(gestureCfg.longPressSpeed - spd) < 0.05f,
                            onClick = { onGestureHudConfigChanged(gestureCfg.copy(longPressSpeed = spd)) },
                            label = { Text("${spd}x") }
                        )
                    }
                }
                SettingsToggleRow(
                    title = "Minimal Cinema HUD Mode",
                    subtitle = "Hides extra quick-tool pills during playback for distraction-free viewing",
                    checked = gestureCfg.minimalHudMode,
                    onCheckedChange = { onGestureHudConfigChanged(gestureCfg.copy(minimalHudMode = it)) },
                    tag = "setting_minimal_hud"
                )
                SettingsToggleRow(
                    title = "Kids Lock Mode (4-Tap / Long-Press Unlock)",
                    subtitle = "Prevents accidental touches or exiting video when handing phone to kids",
                    checked = gestureCfg.kidsLockMode,
                    onCheckedChange = { onGestureHudConfigChanged(gestureCfg.copy(kidsLockMode = it)) },
                    tag = "setting_kids_lock"
                )
            }
        }

        // 4. Core Playback, Privacy & Bluetooth Settings
        SettingsToggleRow(
            title = "Strict Offline-Only Mode",
            subtitle = "Blocks all network streams, LAN shares, Wi-Fi Drop, and manual update checks. Zero telemetry.",
            checked = settings.offlineOnlyMode,
            onCheckedChange = onOfflineOnlyChanged,
            tag = "setting_offline_only"
        )

        SettingsToggleRow(
            title = "Resume on Bluetooth / Headset Connect",
            subtitle = "Off by default. When enabled, connecting Bluetooth/wired audio resumes paused media.",
            checked = settings.resumeOnConnect,
            onCheckedChange = onResumeOnConnectChanged,
            tag = "setting_resume_on_connect"
        )

        SettingsToggleRow(
            title = "Auto-Resume Videos",
            subtitle = "Remember per-file resume position, audio delay, subtitle track, and speed.",
            checked = settings.autoResumeVideos,
            onCheckedChange = onAutoResumeVideosChanged,
            tag = "setting_auto_resume"
        )

        SettingsToggleRow(
            title = "Gapless Audio Playback",
            subtitle = "Eliminate silence between consecutive album tracks (FLAC, ALAC, MP3, AAC, Opus).",
            checked = settings.gaplessPlayback,
            onCheckedChange = onGaplessPlaybackChanged,
            tag = "setting_gapless"
        )

        SettingsToggleRow(
            title = "Show Hidden Files & Folders",
            subtitle = "Include dot-prefixed folders and media files during browsing.",
            checked = settings.showHiddenFiles,
            onCheckedChange = onShowHiddenFilesChanged,
            tag = "setting_show_hidden"
        )

        SettingsToggleRow(
            title = "Keep Screen On During Video",
            subtitle = "Prevents screen timeout while video is actively playing (disabled in audio-only mode).",
            checked = settings.keepScreenOnVideo,
            onCheckedChange = onKeepScreenOnChanged,
            tag = "setting_keep_screen_on"
        )

        HorizontalDivider()

        Text("Default Video/Audio Decoder", style = MaterialTheme.typography.titleMedium)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            DecoderMode.entries.forEach { mode ->
                FilterChip(
                    selected = settings.defaultDecoderMode == mode,
                    onClick = { onDefaultDecoderChanged(mode) },
                    label = { Text(mode.name) }
                )
            }
        }

        Text("Double-Tap Seek Duration", style = MaterialTheme.typography.titleMedium)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(5, 10, 15, 30).forEach { sec ->
                FilterChip(
                    selected = settings.doubleTapSeekSeconds == sec,
                    onClick = { onDoubleTapSeekChanged(sec) },
                    label = { Text("${sec}s") }
                )
            }
        }

        // 5. Saved Per-Device DSP Profiles
        if (deviceDspProfiles.isNotEmpty()) {
            HorizontalDivider()
            Text("Saved Per-Device DSP Profiles (${deviceDspProfiles.size})", style = MaterialTheme.typography.titleMedium)
            deviceDspProfiles.forEach { profile ->
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text(profile.outputRoute.name, style = MaterialTheme.typography.titleMedium)
                            Text(
                                "Preset: ${profile.dspConfig.preset.label}" +
                                    (if (profile.dspConfig.drcNightMode) " • DRC" else "") +
                                    (if (profile.dspConfig.headphoneCrossfeed) " • BS2B" else ""),
                                style = MaterialTheme.typography.labelSmall,
                                color = SkyAccent
                            )
                        }
                        IconButton(onClick = { onDeleteDeviceDspProfile(profile.outputRoute) }) {
                            Icon(Icons.Default.Delete, contentDescription = "Remove Device DSP Profile")
                        }
                    }
                }
            }
        }

        HorizontalDivider()

        // 6. Full Offline JSON Backup & Restore (SAF)
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            modifier = Modifier.testTag("backup_restore_card")
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Offline Backup & Restore (JSON)", style = MaterialTheme.typography.titleLarge)
                Text(
                    "Export or restore all playlists, bookmarks, series skip rules, per-device DSP curves, streams, LAN shares, and settings to a local JSON file.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = onExportBackup,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("backup_export_btn")
                    ) { Text("Export JSON") }
                    OutlinedButton(
                        onClick = onRestoreBackup,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("backup_restore_btn")
                    ) { Text("Restore JSON") }
                }
            }
        }

        // 7. Built-In One-Tap GitHub Releases Self-Updater (Standing Dev Rule #1)
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            modifier = Modifier.testTag("self_updater_card")
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("In-App Self-Updater (GitHub Releases)", style = MaterialTheme.typography.titleLarge)
                Text(
                    "Installed: v${BuildConfig.VERSION_NAME} (code ${BuildConfig.VERSION_CODE}) • User-initiated only (zero background checks)",
                    style = MaterialTheme.typography.labelMedium,
                    color = SkyAccent
                )
                OutlinedTextField(
                    value = repoInput,
                    onValueChange = {
                        repoInput = it
                        onGithubRepoChanged(it)
                    },
                    label = { Text("GitHub Repo (owner/repo)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                when (selfUpdateState) {
                    SelfUpdateState.Idle -> {
                        Button(
                            onClick = onCheckForUpdate,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("check_updates_btn")
                        ) { Text("Check for Updates") }
                    }
                    SelfUpdateState.Checking -> {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        Text("Checking GitHub Releases...", style = MaterialTheme.typography.bodyMedium)
                    }
                    is SelfUpdateState.UpToDate -> {
                        Text(
                            "ApexMedia v${selfUpdateState.currentVersion} is up to date!",
                            color = EmeraldSuccess,
                            style = MaterialTheme.typography.bodyMedium
                        )
                        OutlinedButton(onClick = onCheckForUpdate, modifier = Modifier.fillMaxWidth()) {
                            Text("Check Again")
                        }
                    }
                    is SelfUpdateState.UpdateAvailable -> {
                        Text(
                            "New Version Available: v${selfUpdateState.release.versionName}",
                            color = EmeraldSuccess,
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            selfUpdateState.release.releaseNotes.take(240),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Button(
                            onClick = { onDownloadAndInstallUpdate(selfUpdateState.release) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("download_update_btn")
                        ) {
                            Text("Download & Install (${selfUpdateState.release.apkAsset.name})")
                        }
                    }
                    is SelfUpdateState.Downloading -> {
                        Text("Downloading v${selfUpdateState.release.versionName}... ${selfUpdateState.progressPercent}%")
                        LinearProgressIndicator(
                            progress = { selfUpdateState.progressPercent / 100f },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    is SelfUpdateState.ReadyToInstall -> {
                        Text(
                            "Ready to install v${selfUpdateState.release.versionName}" +
                                if (selfUpdateState.sha256Verified) " (SHA-256 Verified ✓)" else "",
                            color = EmeraldSuccess
                        )
                        Button(
                            onClick = { onInstallReadyApk(selfUpdateState.apkFile) },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("Install APK Now") }
                    }
                    is SelfUpdateState.Error -> {
                        Text(selfUpdateState.message, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                        OutlinedButton(onClick = onCheckForUpdate, modifier = Modifier.fillMaxWidth()) {
                            Text("Retry Check")
                        }
                    }
                }
            }
        }

        HorizontalDivider()

        Text("SAF Mounted Folders (${safRoots.size})", style = MaterialTheme.typography.titleMedium)
        if (safRoots.isEmpty()) {
            Text(
                "No external SAF folders added. Use the Folders tab to mount SD cards or custom folders.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            safRoots.forEach { root ->
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(root.displayName, style = MaterialTheme.typography.titleMedium)
                            Text(root.treeUri, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        IconButton(onClick = { onRemoveSafRoot(root.treeUri) }) {
                            Icon(Icons.Default.Delete, contentDescription = "Remove SAF Root")
                        }
                    }
                }
            }
        }

        Button(onClick = onRescanLibrary, modifier = Modifier.fillMaxWidth()) {
            Text("Rescan Storage & Cleanup Orphans")
        }

        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("ApexMedia v${BuildConfig.VERSION_NAME} Engine & Codec Disclosure", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Media3 ExoPlayer 1.6.1 + open-source FFmpeg software audio extension (org.jellyfin.media3:media3-ffmpeg-decoder, GPLv3) " +
                        "for FLAC, ALAC, Opus, Vorbis, AC3, E-AC3, DTS, TrueHD, MP3, AAC + Android software MediaCodec fallback. " +
                        "Proprietary DRM/Dolby Vision vendor blobs are excluded. Zero analytics, ads, or background network telemetry.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Spacer(Modifier.height(96.dp))
    }
}

@Composable
private fun SettingsToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    tag: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(tag)
        )
    }
}
