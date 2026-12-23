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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.apexmedia.player.core.database.SafRootEntity
import com.apexmedia.player.core.model.AppSettings
import com.apexmedia.player.core.model.DecoderMode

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
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .testTag("settings_screen"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Settings", style = MaterialTheme.typography.headlineMedium)

        SettingsToggleRow(
            title = "Strict Offline-Only Mode",
            subtitle = "Blocks even manual HTTP/HLS/DASH/RTSP stream URLs. Zero telemetry or ads by design.",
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
                Text("ApexMedia Engine & Codec Disclosure", style = MaterialTheme.typography.titleMedium)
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
