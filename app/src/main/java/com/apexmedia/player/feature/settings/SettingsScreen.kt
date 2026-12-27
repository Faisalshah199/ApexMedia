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
import androidx.compose.material3.AlertDialog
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
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.apexmedia.player.BuildConfig
import com.apexmedia.player.R
import com.apexmedia.player.core.common.FormatUtils
import com.apexmedia.player.core.database.SafRootEntity
import com.apexmedia.player.core.diagnostics.AppDiagnosticsLog
import com.apexmedia.player.core.model.AppLanguage
import com.apexmedia.player.core.model.AppSettings
import com.apexmedia.player.core.model.AudioOutputRoute
import com.apexmedia.player.core.model.BackBehaviorMode
import com.apexmedia.player.core.model.DecoderMode
import com.apexmedia.player.core.model.DeviceDspProfile
import com.apexmedia.player.core.model.GestureAction
import com.apexmedia.player.core.model.GestureHudConfig
import com.apexmedia.player.core.model.ThemePreset
import com.apexmedia.player.core.model.UpdateChannel
import com.apexmedia.player.engine.updater.AvailableRelease
import com.apexmedia.player.engine.updater.SelfUpdateState
import com.apexmedia.player.ui.theme.AmberHighlight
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
    thumbnailCacheBytes: Long = 0L,
    thumbnailCacheFiles: Int = 0,
    onThemePresetChanged: (ThemePreset) -> Unit = {},
    onGlassOpacityChanged: (Float) -> Unit = {},
    onCompactDensityChanged: (Boolean) -> Unit = {},
    onGestureHudConfigChanged: (GestureHudConfig) -> Unit = {},
    onAutoFrameRateMatchChanged: (Boolean) -> Unit = {},
    onHardwareAudioOffloadChanged: (Boolean) -> Unit = {},
    onLowBatteryGuardChanged: (Boolean) -> Unit = {},
    onAudiobookAutoModeChanged: (Boolean) -> Unit = {},
    onDeleteDeviceDspProfile: (AudioOutputRoute) -> Unit = {},
    onExportBackup: (String?) -> Unit = {},
    onRestoreBackup: () -> Unit = {},
    onGithubRepoChanged: (String) -> Unit = {},
    onUpdateChannelChanged: (UpdateChannel) -> Unit = {},
    onCheckForUpdate: () -> Unit = {},
    onDownloadAndInstallUpdate: (AvailableRelease, Boolean) -> Unit = { _, _ -> },
    onInstallReadyApk: (File) -> Unit = {},
    onBackgroundPlayChanged: (Boolean) -> Unit = {},
    onBackBehaviorChanged: (BackBehaviorMode) -> Unit = {},
    onAppLanguageChanged: (AppLanguage) -> Unit = {},
    onVaultAutoLockMinutesChanged: (Int) -> Unit = {},
    onWifiDropAutoStopMinutesChanged: (Int) -> Unit = {},
    onClearThumbnailCache: () -> Unit = {},
    onExportDiagnostics: () -> Unit = {}
) {
    val gestureCfg = settings.gestureHudConfig
    var repoInput by remember(settings.githubUpdateRepo) { mutableStateOf(settings.githubUpdateRepo) }
    var showEncryptExportDialog by remember { mutableStateOf(false) }
    var showDiagnosticsDialog by remember { mutableStateOf(false) }
    var showLicensesDialog by remember { mutableStateOf(false) }
    var showPrivacyDialog by remember { mutableStateOf(false) }
    var showChangelogDialog by remember { mutableStateOf(false) }

    val recentReleases = when (selfUpdateState) {
        is SelfUpdateState.UpdateAvailable -> selfUpdateState.recentReleases
        is SelfUpdateState.UpToDate -> selfUpdateState.recentReleases
        else -> emptyList()
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .testTag("settings_screen"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(stringResource(R.string.settings_title), style = MaterialTheme.typography.headlineMedium)

        // 1. Back Button & Background Play Behavior (Pillar 1)
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            modifier = Modifier.testTag("back_and_bg_card")
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.section_back_and_bg), style = MaterialTheme.typography.titleLarge)
                SettingsToggleRow(
                    title = stringResource(R.string.setting_bg_play_title),
                    subtitle = stringResource(R.string.setting_bg_play_subtitle),
                    checked = settings.backgroundPlayEnabled,
                    onCheckedChange = onBackgroundPlayChanged,
                    tag = "setting_background_play"
                )
                Text(stringResource(R.string.setting_back_behavior_title), style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    BackBehaviorMode.entries.forEach { mode ->
                        val labelRes = when (mode) {
                            BackBehaviorMode.SMART_DEFAULT -> R.string.back_mode_smart
                            BackBehaviorMode.ALWAYS_STOP -> R.string.back_mode_always_stop
                            BackBehaviorMode.MINIMIZE_TO_BG -> R.string.back_mode_minimize
                        }
                        FilterChip(
                            selected = settings.backBehaviorMode == mode,
                            onClick = { onBackBehaviorChanged(mode) },
                            label = { Text(stringResource(labelRes)) },
                            modifier = Modifier.testTag("back_mode_${mode.name}")
                        )
                    }
                }
            }
        }

        // 2. App Language (EN / Urdu / Arabic RTL) & Accessibility (Pillar 8)
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            modifier = Modifier.testTag("language_accessibility_card")
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.section_language_accessibility), style = MaterialTheme.typography.titleLarge)
                Text(stringResource(R.string.setting_app_language_title), style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    AppLanguage.entries.forEach { lang ->
                        val labelRes = when (lang) {
                            AppLanguage.SYSTEM -> R.string.lang_system
                            AppLanguage.ENGLISH -> R.string.lang_english
                            AppLanguage.URDU -> R.string.lang_urdu
                            AppLanguage.ARABIC -> R.string.lang_arabic
                        }
                        FilterChip(
                            selected = settings.appLanguage == lang,
                            onClick = { onAppLanguageChanged(lang) },
                            label = { Text(stringResource(labelRes)) },
                            modifier = Modifier.testTag("lang_${lang.name}")
                        )
                    }
                }
                SettingsToggleRow(
                    title = stringResource(R.string.setting_haptics_title),
                    subtitle = stringResource(R.string.setting_haptics_subtitle),
                    checked = gestureCfg.hapticFeedbackEnabled,
                    onCheckedChange = { onGestureHudConfigChanged(gestureCfg.copy(hapticFeedbackEnabled = it)) },
                    tag = "setting_haptics"
                )
                SettingsToggleRow(
                    title = stringResource(R.string.setting_large_controls_title),
                    subtitle = stringResource(R.string.setting_large_controls_subtitle),
                    checked = gestureCfg.largeControlsMode,
                    onCheckedChange = { onGestureHudConfigChanged(gestureCfg.copy(largeControlsMode = it)) },
                    tag = "setting_large_controls"
                )
            }
        }

        // 3. Security, Vault Auto-Lock & Wi-Fi Drop Auto-Stop (Pillar 2)
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            modifier = Modifier.testTag("security_timers_card")
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.section_security_privacy), style = MaterialTheme.typography.titleLarge)
                Text(stringResource(R.string.vault_auto_lock_title), style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(0 to "Immediate", 1 to "1m", 5 to "5m", 15 to "15m").forEach { (mins, label) ->
                        FilterChip(
                            selected = settings.vaultAutoLockMinutes == mins,
                            onClick = { onVaultAutoLockMinutesChanged(mins) },
                            label = { Text(label) }
                        )
                    }
                }
                Text(stringResource(R.string.wifi_auto_stop_title), style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(5, 10, 15, 30).forEach { mins ->
                        FilterChip(
                            selected = settings.wifiDropAutoStopMinutes == mins,
                            onClick = { onWifiDropAutoStopMinutesChanged(mins) },
                            label = { Text("${mins}m") }
                        )
                    }
                }
            }
        }

        // 4. Theme Studio (OLED True Black + Material You + Accents + Glass + Density)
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

        // 5. Ultra-Low Battery & Cinema Engine Core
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

        // 6. Gesture, HUD & Kids Lock Studio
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

        // 7. Core Playback, Privacy & Bluetooth Settings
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

        // 8. Saved Per-Device DSP Profiles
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

        // 9. Full Offline JSON / AES-256-GCM Encrypted Backup & Restore (SAF)
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            modifier = Modifier.testTag("backup_restore_card")
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.section_backup_restore), style = MaterialTheme.typography.titleLarge)
                Text(
                    "Export or restore playlists, bookmarks, skip rules, DSP profiles, streams, shares, and settings (plain JSON or AES-256-GCM encrypted).",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { showEncryptExportDialog = true },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("backup_export_btn")
                    ) { Text(stringResource(R.string.backup_export_btn)) }
                    OutlinedButton(
                        onClick = onRestoreBackup,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("backup_restore_btn")
                    ) { Text(stringResource(R.string.backup_restore_btn)) }
                }
            }
        }

        // 10. Thumbnail Disk Cache Budget & Local Zero-Telemetry Diagnostics (Pillars 2 & 9)
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            modifier = Modifier.testTag("storage_diagnostics_card")
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.section_storage_diagnostics), style = MaterialTheme.typography.titleLarge)
                Text(
                    stringResource(
                        R.string.thumbnail_cache_summary,
                        FormatUtils.formatFileSize(thumbnailCacheBytes),
                        thumbnailCacheFiles
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = onClearThumbnailCache, modifier = Modifier.testTag("clear_cache_btn")) {
                        Text(stringResource(R.string.action_clear_cache))
                    }
                    OutlinedButton(onClick = { showDiagnosticsDialog = true }, modifier = Modifier.testTag("view_diagnostics_btn")) {
                        Text(stringResource(R.string.action_view_diagnostics))
                    }
                    Button(onClick = onExportDiagnostics, modifier = Modifier.testTag("export_diagnostics_btn")) {
                        Text(stringResource(R.string.action_export_diagnostics))
                    }
                }
            }
        }

        // 11. Hardened One-Tap GitHub Releases Self-Updater (Enabled ONLY in `direct` flavor; hidden in `play`)
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            modifier = Modifier.testTag("self_updater_card")
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.section_updater), style = MaterialTheme.typography.titleLarge)
                Text(
                    "Installed: v${BuildConfig.VERSION_NAME} (code ${BuildConfig.VERSION_CODE}) [${BuildConfig.DISTRIBUTION_CHANNEL}]",
                    style = MaterialTheme.typography.labelMedium,
                    color = SkyAccent
                )
                if (!BuildConfig.ENABLE_SELF_UPDATER) {
                    Text(
                        stringResource(R.string.updater_play_managed),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    Text(stringResource(R.string.updater_channel_label), style = MaterialTheme.typography.labelMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = settings.updateChannel == UpdateChannel.STABLE,
                            onClick = { onUpdateChannelChanged(UpdateChannel.STABLE) },
                            label = { Text(stringResource(R.string.updater_channel_stable)) },
                            modifier = Modifier.testTag("updater_channel_STABLE")
                        )
                        FilterChip(
                            selected = settings.updateChannel == UpdateChannel.BETA,
                            onClick = { onUpdateChannelChanged(UpdateChannel.BETA) },
                            label = { Text(stringResource(R.string.updater_channel_beta)) },
                            modifier = Modifier.testTag("updater_channel_BETA")
                        )
                    }

                    OutlinedTextField(
                        value = if (BuildConfig.DEBUG) repoInput else BuildConfig.GITHUB_UPDATE_REPO,
                        onValueChange = {
                            if (BuildConfig.DEBUG) {
                                repoInput = it
                                onGithubRepoChanged(it)
                            }
                        },
                        enabled = BuildConfig.DEBUG,
                        label = { Text(if (BuildConfig.DEBUG) "GitHub Repo (Debug Override)" else "Official Signed Source (Locked)") },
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
                            ) { Text(stringResource(R.string.updater_check_btn)) }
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
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(onClick = onCheckForUpdate, modifier = Modifier.weight(1f)) {
                                    Text("Check Again")
                                }
                                if (recentReleases.isNotEmpty()) {
                                    OutlinedButton(
                                        onClick = { showChangelogDialog = true },
                                        modifier = Modifier.weight(1f)
                                    ) { Text(stringResource(R.string.updater_changelog_btn)) }
                                }
                            }
                        }
                        is SelfUpdateState.UpdateAvailable -> {
                            Text(
                                "New Version Available: v${selfUpdateState.release.versionName}" +
                                    if (selfUpdateState.release.isPrerelease) " (Beta)" else "",
                                color = EmeraldSuccess,
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                selfUpdateState.release.releaseNotes.take(260),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Button(
                                onClick = { onDownloadAndInstallUpdate(selfUpdateState.release, false) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("download_update_btn")
                            ) {
                                Text("Verify & Install (${selfUpdateState.release.apkAsset.name})")
                            }
                            if (recentReleases.isNotEmpty()) {
                                OutlinedButton(
                                    onClick = { showChangelogDialog = true },
                                    modifier = Modifier.fillMaxWidth()
                                ) { Text(stringResource(R.string.updater_changelog_btn)) }
                            }
                        }
                        is SelfUpdateState.Downloading -> {
                            Text("Downloading & Verifying v${selfUpdateState.release.versionName}... ${selfUpdateState.progressPercent}%")
                            LinearProgressIndicator(
                                progress = { selfUpdateState.progressPercent / 100f },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        is SelfUpdateState.ReadyToInstall -> {
                            Text(
                                "Verified v${selfUpdateState.release.versionName} (SHA-256 + Package + Signing Cert ✓)",
                                color = EmeraldSuccess
                            )
                            Button(
                                onClick = { onInstallReadyApk(selfUpdateState.apkFile) },
                                modifier = Modifier.fillMaxWidth()
                            ) { Text("Install Verified APK") }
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

        // 12. About, Open-Source Licenses (GPLv3 Source Offer) & Privacy Policy (Pillar 10)
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            modifier = Modifier.testTag("about_legal_card")
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.section_about_legal), style = MaterialTheme.typography.titleMedium)
                Text(
                    "ApexMedia v${BuildConfig.VERSION_NAME} • Media3 ExoPlayer 1.6.1 + Jellyfin FFmpeg (GPLv3). Zero telemetry, ads, or proprietary DRM blobs.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { showLicensesDialog = true },
                        modifier = Modifier.weight(1f).testTag("open_licenses_btn")
                    ) { Text(stringResource(R.string.action_view_licenses)) }
                    OutlinedButton(
                        onClick = { showPrivacyDialog = true },
                        modifier = Modifier.weight(1f).testTag("open_privacy_btn")
                    ) { Text(stringResource(R.string.action_view_privacy)) }
                }
            }
        }

        Spacer(Modifier.height(96.dp))
    }

    if (showEncryptExportDialog) {
        var passphrase by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showEncryptExportDialog = false },
            title = { Text(stringResource(R.string.backup_encrypt_dialog_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.backup_encrypt_hint), style = MaterialTheme.typography.bodyMedium)
                    OutlinedTextField(
                        value = passphrase,
                        onValueChange = { passphrase = it },
                        label = { Text(stringResource(R.string.backup_passphrase_label)) },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.testTag("backup_export_passphrase_input")
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    showEncryptExportDialog = false
                    onExportBackup(passphrase.takeIf { it.isNotEmpty() })
                }) { Text(stringResource(R.string.backup_export_btn)) }
            },
            dismissButton = {
                TextButton(onClick = { showEncryptExportDialog = false }) { Text(stringResource(R.string.action_cancel)) }
            }
        )
    }

    if (showDiagnosticsDialog) {
        val events = remember(showDiagnosticsDialog) { AppDiagnosticsLog.recentEvents(40) }
        AlertDialog(
            onDismissRequest = { showDiagnosticsDialog = false },
            title = { Text(stringResource(R.string.diagnostics_dialog_title)) },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (events.isEmpty()) {
                        Text(stringResource(R.string.diagnostics_empty))
                    } else {
                        events.forEach { ev ->
                            Text(
                                text = "[${ev.level}/${ev.tag}] ${ev.message}",
                                fontFamily = FontFamily.Monospace,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (ev.level == "ERROR" || ev.level == "FATAL") MaterialTheme.colorScheme.error else AmberHighlight
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    showDiagnosticsDialog = false
                    onExportDiagnostics()
                }) { Text(stringResource(R.string.action_export_diagnostics)) }
            },
            dismissButton = {
                TextButton(onClick = { showDiagnosticsDialog = false }) { Text(stringResource(R.string.action_close)) }
            }
        )
    }

    if (showChangelogDialog) {
        AlertDialog(
            onDismissRequest = { showChangelogDialog = false },
            title = { Text(stringResource(R.string.updater_changelog_btn)) },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    recentReleases.forEach { rel ->
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                "${rel.title}${if (rel.isPrerelease) " [Beta]" else ""}",
                                style = MaterialTheme.typography.titleMedium,
                                color = SkyAccent
                            )
                            Text(
                                rel.releaseNotes.take(280),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            OutlinedButton(
                                onClick = {
                                    showChangelogDialog = false
                                    onDownloadAndInstallUpdate(rel, true)
                                }
                            ) {
                                Text("Install / Rollback v${rel.versionName}")
                            }
                            HorizontalDivider()
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showChangelogDialog = false }) { Text(stringResource(R.string.action_close)) }
            }
        )
    }

    if (showLicensesDialog) {
        AlertDialog(
            onDismissRequest = { showLicensesDialog = false },
            title = { Text(stringResource(R.string.licenses_dialog_title)) },
            text = { Text(stringResource(R.string.licenses_dialog_body), style = MaterialTheme.typography.bodyMedium) },
            confirmButton = {
                TextButton(onClick = { showLicensesDialog = false }) { Text(stringResource(R.string.action_close)) }
            }
        )
    }

    if (showPrivacyDialog) {
        AlertDialog(
            onDismissRequest = { showPrivacyDialog = false },
            title = { Text(stringResource(R.string.privacy_dialog_title)) },
            text = { Text(stringResource(R.string.privacy_dialog_body), style = MaterialTheme.typography.bodyMedium) },
            confirmButton = {
                TextButton(onClick = { showPrivacyDialog = false }) { Text(stringResource(R.string.action_close)) }
            }
        )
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
