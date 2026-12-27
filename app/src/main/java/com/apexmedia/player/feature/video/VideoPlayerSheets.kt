package com.apexmedia.player.feature.video

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.ScreenRotation
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.apexmedia.player.core.common.FormatUtils
import com.apexmedia.player.core.model.AspectRatioMode
import com.apexmedia.player.core.model.DecoderMode
import com.apexmedia.player.core.model.MediaBookmark
import com.apexmedia.player.core.model.MediaChapter
import com.apexmedia.player.core.model.OrientationMode
import com.apexmedia.player.core.model.PlaybackMode
import com.apexmedia.player.core.model.SubtitleEncoding
import com.apexmedia.player.core.model.SubtitleFontFamily
import com.apexmedia.player.core.model.SubtitleStyle
import com.apexmedia.player.core.model.VideoPicturePreset
import com.apexmedia.player.core.model.VideoTransformState
import com.apexmedia.player.engine.playback.PlaybackSnapshot
import com.apexmedia.player.engine.subtitle.SubtitleParserEngine
import com.apexmedia.player.ui.theme.AmberHighlight
import com.apexmedia.player.ui.theme.EmeraldSuccess
import com.apexmedia.player.ui.theme.FlameBoost
import com.apexmedia.player.ui.theme.SkyAccent
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
internal fun AudioTracksAndDelaySheet(
    snapshot: PlaybackSnapshot,
    onSelectAudioTrack: (String) -> Unit,
    onSetAudioDelay: (Long) -> Unit,
    onSetVolumeBoost: (Int) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(20.dp)
            .testTag("audio_tracks_sheet"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Audio Tracks, Sync & Volume Boost", style = MaterialTheme.typography.titleLarge)
        if (snapshot.audioTracks.isEmpty()) {
            Text("Default audio track active", color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            snapshot.audioTracks.forEach { track ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onSelectAudioTrack(track.id) }
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RadioButton(selected = track.isSelected, onClick = { onSelectAudioTrack(track.id) })
                    Spacer(Modifier.width(8.dp))
                    Column {
                        Text(track.label, style = MaterialTheme.typography.bodyLarge)
                        Text(
                            "${track.language} • ${track.codec} • Delay ${FormatUtils.formatSignedDeltaMs(track.delayMs)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        HorizontalDivider()

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Software Volume Boost (Soft Limited)", style = MaterialTheme.typography.titleMedium)
            Text(
                "${snapshot.volumeBoostPercent}%",
                color = if (snapshot.volumeBoostPercent > 100) FlameBoost else SkyAccent
            )
        }
        Slider(
            value = snapshot.volumeBoostPercent.toFloat(),
            onValueChange = { onSetVolumeBoost(it.roundToInt()) },
            valueRange = 100f..200f
        )

        HorizontalDivider()

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Per-Track Audio Sync Delay", style = MaterialTheme.typography.titleMedium)
            Text(FormatUtils.formatSignedDeltaMs(snapshot.currentAudioDelayMs), color = SkyAccent)
        }
        Slider(
            value = snapshot.currentAudioDelayMs.toFloat(),
            onValueChange = { onSetAudioDelay((it / 50f).roundToInt() * 50L) },
            valueRange = -5000f..5000f
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { onSetAudioDelay(snapshot.currentAudioDelayMs - 50L) }) { Text("-50ms") }
            OutlinedButton(onClick = { onSetAudioDelay(0L) }) { Text("Reset") }
            OutlinedButton(onClick = { onSetAudioDelay(snapshot.currentAudioDelayMs + 50L) }) { Text("+50ms") }
        }
        Spacer(Modifier.height(16.dp))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PictureAndTransformSheet(
    transform: VideoTransformState,
    onSelectPreset: (VideoPicturePreset) -> Unit,
    onUpdateTransform: (VideoTransformState) -> Unit,
    onToggleMirror: () -> Unit,
    onToggleFlip: () -> Unit,
    onRotate90: () -> Unit,
    onReset: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(20.dp)
            .testTag("picture_transform_sheet"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Cinema Picture & Video Transform", style = MaterialTheme.typography.titleLarge)
            OutlinedButton(onClick = onReset) { Text("Reset") }
        }

        Text("Color & Eye-Care Presets", style = MaterialTheme.typography.titleMedium)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            VideoPicturePreset.entries.forEach { preset ->
                FilterChip(
                    selected = transform.picturePreset == preset,
                    onClick = { onSelectPreset(preset) },
                    label = { Text(preset.label) },
                    modifier = Modifier.testTag("picture_preset_${preset.name}")
                )
            }
        }

        Text("Night Warmth Filter: ${(transform.warmTintAlpha * 100).roundToInt()}%")
        Slider(
            value = transform.warmTintAlpha,
            onValueChange = { onUpdateTransform(transform.copy(warmTintAlpha = it)) },
            valueRange = 0f..0.40f
        )

        Text("Brightness Trim: ${(transform.brightnessOffset * 100).roundToInt()}%")
        Slider(
            value = transform.brightnessOffset,
            onValueChange = { onUpdateTransform(transform.copy(brightnessOffset = it)) },
            valueRange = -0.35f..0.35f
        )

        HorizontalDivider()

        Text("Geometry Transforms", style = MaterialTheme.typography.titleMedium)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = transform.mirrorHorizontal,
                onClick = onToggleMirror,
                label = { Text("Mirror Horizontal") }
            )
            FilterChip(
                selected = transform.flipVertical,
                onClick = onToggleFlip,
                label = { Text("Flip Vertical") }
            )
            FilterChip(
                selected = transform.rotationDegrees != 0,
                onClick = onRotate90,
                label = { Text("Rotate ${transform.rotationDegrees}°") }
            )
        }
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
internal fun BookmarksSheet(
    bookmarks: List<MediaBookmark>,
    currentPositionMs: Long,
    onAddBookmark: (String) -> Unit,
    onJump: (MediaBookmark) -> Unit,
    onDelete: (Long) -> Unit
) {
    var label by remember { mutableStateOf("") }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(20.dp)
            .testTag("bookmarks_sheet"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Scene Bookmarks & Chapters", style = MaterialTheme.typography.titleLarge)
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = label,
                onValueChange = { label = it },
                placeholder = { Text("Label at ${FormatUtils.formatDuration(currentPositionMs)}") },
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
            Button(onClick = {
                onAddBookmark(label)
                label = ""
            }) {
                Text("Add")
            }
        }

        if (bookmarks.isEmpty()) {
            Text(
                "No bookmarks saved for this media yet. Add timestamps to jump directly to favorite scenes or chapters.",
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            bookmarks.forEach { bm ->
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onJump(bm) }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.Bookmark, contentDescription = "Bookmark", tint = AmberHighlight)
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(bm.label, style = MaterialTheme.typography.titleMedium)
                            Text(
                                FormatUtils.formatDuration(bm.positionMs),
                                style = MaterialTheme.typography.labelMedium,
                                color = SkyAccent
                            )
                        }
                        IconButton(onClick = { onDelete(bm.id) }) {
                            Icon(Icons.Default.Delete, contentDescription = "Delete Bookmark")
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(16.dp))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SubtitlesSheet(
    snapshot: PlaybackSnapshot,
    onSelectTrack: (String?) -> Unit,
    onPickExternal: () -> Unit,
    onPickSecondary: () -> Unit,
    onClearSecondary: () -> Unit,
    onSetDelay: (Long) -> Unit,
    onSetSecondaryDelay: (Long) -> Unit,
    onSeekTo: (Long) -> Unit,
    onAutoSyncCue: (Int) -> Unit,
    onUpdateStyle: (SubtitleStyle) -> Unit
) {
    val style = snapshot.subtitleStyle
    var subSearchQuery by remember { mutableStateOf("") }
    val allCues = snapshot.externalSubtitles?.cues.orEmpty()
    val searchMatches = remember(subSearchQuery, allCues) {
        if (subSearchQuery.isBlank()) emptyList()
        else SubtitleParserEngine.searchCues(allCues, subSearchQuery, limit = 15)
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(20.dp)
            .testTag("subtitles_sheet"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Subtitles (.srt / .ass / .vtt)", style = MaterialTheme.typography.titleLarge)
            OutlinedButton(onClick = onPickExternal) { Text("Load 1st") }
        }

        // Dual Subtitles Section
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surfaceVariant
        ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Dual Subtitles (Top Overlay)", style = MaterialTheme.typography.titleMedium)
                        Text(
                            if (snapshot.secondarySubtitles != null) {
                                "Loaded ${snapshot.secondarySubtitles.cues.size} cues (${snapshot.secondarySubtitles.format.name})"
                            } else "Load a second language track simultaneously",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedButton(
                            onClick = onPickSecondary,
                            modifier = Modifier.testTag("load_secondary_sub_btn")
                        ) { Text("Load 2nd") }
                        if (snapshot.secondarySubtitles != null) {
                            TextButton(onClick = onClearSecondary) { Text("Clear") }
                        }
                    }
                }
                if (snapshot.secondarySubtitles != null) {
                    Text(
                        "2nd Subtitle Delay: ${FormatUtils.formatSignedDeltaMs(snapshot.secondarySubtitleDelayMs)}",
                        style = MaterialTheme.typography.labelMedium
                    )
                    Slider(
                        value = snapshot.secondarySubtitleDelayMs.toFloat(),
                        onValueChange = { onSetSecondaryDelay((it / 50f).roundToInt() * 50L) },
                        valueRange = -15_000f..15_000f
                    )
                }
            }
        }

        // Subtitle Search & Jump + One-Tap Auto-Sync
        if (allCues.isNotEmpty()) {
            OutlinedTextField(
                value = subSearchQuery,
                onValueChange = { subSearchQuery = it },
                placeholder = { Text("Search dialogue line to Jump or Auto-Sync...") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = "Search subtitles") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("subtitle_search_field")
            )
            if (searchMatches.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    searchMatches.forEach { (cueIdx, cue) ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onSeekTo((cue.startMs + snapshot.subtitleDelayMs).coerceAtLeast(0L)) }
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(cue.text, style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                    Text(
                                        FormatUtils.formatDuration(cue.startMs),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = SkyAccent
                                    )
                                }
                                TextButton(
                                    onClick = { onAutoSyncCue(cueIdx) },
                                    modifier = Modifier.testTag("subtitle_auto_sync_btn_$cueIdx")
                                ) { Text("Sync Here") }
                            }
                        }
                    }
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onSelectTrack(null) },
            verticalAlignment = Alignment.CenterVertically
        ) {
            RadioButton(selected = snapshot.selectedSubtitleTrackId == null, onClick = { onSelectTrack(null) })
            Text("Off (Disable Primary Subtitles)")
        }

        snapshot.subtitleTracks.forEach { track ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onSelectTrack(track.id) },
                verticalAlignment = Alignment.CenterVertically
            ) {
                RadioButton(selected = track.isSelected, onClick = { onSelectTrack(track.id) })
                Column {
                    Text(track.label)
                    Text(
                        "${if (track.isExternal) "External" else "Embedded"} • ${track.format} • ${track.language}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        HorizontalDivider()

        Text("Primary Subtitle Delay: ${FormatUtils.formatSignedDeltaMs(snapshot.subtitleDelayMs)}", style = MaterialTheme.typography.titleMedium)
        Slider(
            value = snapshot.subtitleDelayMs.toFloat(),
            onValueChange = { onSetDelay((it / 50f).roundToInt() * 50L) },
            valueRange = -15_000f..15_000f
        )

        Text("Encoding", style = MaterialTheme.typography.titleMedium)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            SubtitleEncoding.entries.forEach { enc ->
                FilterChip(
                    selected = style.encoding == enc,
                    onClick = { onUpdateStyle(style.copy(encoding = enc)) },
                    label = { Text(enc.label) }
                )
            }
        }

        Text("Font Family", style = MaterialTheme.typography.titleMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SubtitleFontFamily.entries.forEach { ff ->
                FilterChip(
                    selected = style.fontFamily == ff,
                    onClick = { onUpdateStyle(style.copy(fontFamily = ff)) },
                    label = { Text(ff.label) }
                )
            }
        }

        Text("Size: ${style.fontSizeSp.roundToInt()} sp")
        Slider(
            value = style.fontSizeSp,
            onValueChange = { onUpdateStyle(style.copy(fontSizeSp = it)) },
            valueRange = 12f..48f
        )

        Text("Vertical Position: ${style.verticalPositionPercent.roundToInt()}%")
        Slider(
            value = style.verticalPositionPercent,
            onValueChange = { onUpdateStyle(style.copy(verticalPositionPercent = it)) },
            valueRange = 10f..95f
        )

        Text("Outline Blur: ${style.outlineWidthDp.roundToInt()} dp")
        Slider(
            value = style.outlineWidthDp,
            onValueChange = { onUpdateStyle(style.copy(outlineWidthDp = it)) },
            valueRange = 0f..6f
        )

        Spacer(Modifier.height(16.dp))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SpeedAndAbLoopSheet(
    snapshot: PlaybackSnapshot,
    isExportingClip: Boolean,
    onSetSpeed: (Float) -> Unit,
    onSetPitchCorrection: (Boolean) -> Unit,
    onSetPointA: () -> Unit,
    onSetPointB: () -> Unit,
    onClearAbLoop: () -> Unit,
    onExportClip: (Boolean) -> Unit,
    onSaveSeriesSkipRule: (Int, Int, Boolean) -> Unit,
    onStepFrame: (Boolean) -> Unit
) {
    var introSec by remember(snapshot.activeSeriesSkipRule) {
        mutableIntStateOf(snapshot.activeSeriesSkipRule?.introSkipSec ?: 85)
    }
    var outroSec by remember(snapshot.activeSeriesSkipRule) {
        mutableIntStateOf(snapshot.activeSeriesSkipRule?.outroSkipSec ?: 0)
    }
    var autoSkip by remember(snapshot.activeSeriesSkipRule) {
        mutableStateOf(snapshot.activeSeriesSkipRule?.autoSkipEnabled ?: false)
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(20.dp)
            .testTag("speed_loop_sheet"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Playback Speed: ${FormatUtils.formatSpeed(snapshot.playbackSpeed)}", style = MaterialTheme.typography.titleLarge)
        Slider(
            value = snapshot.playbackSpeed,
            onValueChange = { onSetSpeed((it * 20f).roundToInt() / 20f) },
            valueRange = 0.25f..4.0f
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(0.25f, 0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f, 3.0f, 4.0f).forEach { spd ->
                FilterChip(
                    selected = abs(snapshot.playbackSpeed - spd) < 0.02f,
                    onClick = { onSetSpeed(spd) },
                    label = { Text(FormatUtils.formatSpeed(spd)) }
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Pitch Correction")
            Switch(checked = snapshot.pitchCorrection, onCheckedChange = onSetPitchCorrection)
        }

        HorizontalDivider()

        Text("A-B Loop & Lossless Clip Export", style = MaterialTheme.typography.titleMedium)
        val abText = buildString {
            append("A: ${snapshot.abLoop.pointAMs?.let { FormatUtils.formatDuration(it) } ?: "--:--"}")
            append("  •  ")
            append("B: ${snapshot.abLoop.pointBMs?.let { FormatUtils.formatDuration(it) } ?: "--:--"}")
            if (snapshot.abLoop.isActive) append(" (Active)")
        }
        Text(abText, color = SkyAccent)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = onSetPointA) { Text("Set A") }
            Button(onClick = onSetPointB) { Text("Set B") }
            OutlinedButton(onClick = onClearAbLoop) { Text("Clear") }
        }
        if (snapshot.abLoop.isActive) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = { onExportClip(false) },
                    enabled = !isExportingClip,
                    modifier = Modifier.testTag("export_ab_clip_btn")
                ) {
                    Icon(Icons.Default.ContentCut, contentDescription = "Export clip", modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (isExportingClip) "Exporting..." else "Export MP4 Clip")
                }
                OutlinedButton(
                    onClick = { onExportClip(true) },
                    enabled = !isExportingClip
                ) {
                    Text("Audio (.m4a)")
                }
            }
        }

        HorizontalDivider()

        // Per-Series Auto-Skip Intro & Outro Rules
        Text("Series Auto-Skip Intro / Outro Rule", style = MaterialTheme.typography.titleMedium)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Auto-Skip Intro on This Series")
            Switch(checked = autoSkip, onCheckedChange = { autoSkip = it })
        }
        Text("Intro Skip: ${introSec}s  •  Outro Up-Next Lead: ${outroSec}s", style = MaterialTheme.typography.labelMedium)
        Slider(
            value = introSec.toFloat(),
            onValueChange = { introSec = (it / 5f).roundToInt() * 5 },
            valueRange = 15f..180f
        )
        Slider(
            value = outroSec.toFloat(),
            onValueChange = { outroSec = (it / 5f).roundToInt() * 5 },
            valueRange = 0f..180f
        )
        OutlinedButton(
            onClick = { onSaveSeriesSkipRule(introSec, outroSec, autoSkip) },
            modifier = Modifier.testTag("save_series_skip_rule_btn")
        ) {
            Text("Save Skip Rule for Series")
        }

        HorizontalDivider()

        Text("Frame Step", style = MaterialTheme.typography.titleMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedButton(onClick = { onStepFrame(false) }) { Text("-1 Frame") }
            OutlinedButton(onClick = { onStepFrame(true) }) { Text("+1 Frame") }
        }
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
internal fun ChaptersSheet(
    chapters: List<MediaChapter>,
    currentChapterIndex: Int,
    onJump: (MediaChapter) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(20.dp)
            .testTag("chapters_sheet"),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text("Embedded Chapters (${chapters.size})", style = MaterialTheme.typography.titleLarge)
        if (chapters.isEmpty()) {
            Text(
                "No embedded MP4/MKV chapter metadata found in this file.",
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            chapters.forEach { ch ->
                val isCurrent = ch.index == currentChapterIndex
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (isCurrent) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onJump(ch) }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("${ch.index + 1}. ${ch.title}", style = MaterialTheme.typography.titleMedium)
                            Text(
                                "${FormatUtils.formatDuration(ch.startMs)} – ${FormatUtils.formatDuration(ch.endMs)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = SkyAccent
                            )
                        }
                        if (isCurrent) {
                            Text("Playing", style = MaterialTheme.typography.labelSmall, color = EmeraldSuccess)
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(16.dp))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun DecoderAspectOrientationSheet(
    snapshot: PlaybackSnapshot,
    onSetDecoderMode: (DecoderMode) -> Unit,
    onSetAspectRatio: (AspectRatioMode) -> Unit,
    onSetOrientation: (OrientationMode) -> Unit,
    onToggleBackgroundAudio: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(20.dp)
            .testTag("decoder_aspect_sheet"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Decoder Engine", style = MaterialTheme.typography.titleLarge)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            DecoderMode.entries.forEach { mode ->
                FilterChip(
                    selected = snapshot.decoderMode == mode,
                    onClick = { onSetDecoderMode(mode) },
                    label = {
                        Text(
                            when (mode) {
                                DecoderMode.AUTO -> "Auto (HW + FFmpeg)"
                                DecoderMode.HARDWARE -> "Hardware"
                                DecoderMode.SOFTWARE -> "Software / FFmpeg"
                            }
                        )
                    }
                )
            }
        }

        HorizontalDivider()

        Text("Aspect Ratio & Zoom (${(snapshot.zoomScale * 100).roundToInt()}%)", style = MaterialTheme.typography.titleMedium)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            AspectRatioMode.entries.forEach { mode ->
                FilterChip(
                    selected = snapshot.aspectRatioMode == mode,
                    onClick = { onSetAspectRatio(mode) },
                    label = { Text(mode.label) }
                )
            }
        }

        HorizontalDivider()

        Text("Orientation Lock", style = MaterialTheme.typography.titleMedium)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            OrientationMode.entries.forEach { mode ->
                FilterChip(
                    selected = snapshot.orientationMode == mode,
                    onClick = { onSetOrientation(mode) },
                    leadingIcon = { Icon(Icons.Default.ScreenRotation, contentDescription = "Orientation", modifier = Modifier.size(16.dp)) },
                    label = { Text(mode.label) }
                )
            }
        }

        HorizontalDivider()

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text("Background Audio-Only Mode", style = MaterialTheme.typography.bodyLarge)
                Text("Disables video track while continuing audio", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Switch(
                checked = snapshot.playbackMode == PlaybackMode.BACKGROUND_AUDIO,
                onCheckedChange = { onToggleBackgroundAudio() }
            )
        }
        Spacer(Modifier.height(16.dp))
    }
}
