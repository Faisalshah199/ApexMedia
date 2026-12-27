package com.apexmedia.player.feature.audio

import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.AutoStories
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Equalizer
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.Forward30
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Lyrics
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.Replay30
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.apexmedia.player.core.common.FormatUtils
import com.apexmedia.player.core.model.AudioOutputRoute
import com.apexmedia.player.core.model.DspConfig
import com.apexmedia.player.core.model.EqPreset
import com.apexmedia.player.core.model.MediaItem
import com.apexmedia.player.core.model.RepeatMode
import com.apexmedia.player.core.model.VisualizerStyle
import com.apexmedia.player.engine.dsp.ApexDspAudioProcessor
import com.apexmedia.player.engine.playback.PlaybackSnapshot
import com.apexmedia.player.ui.components.AdaptivePaletteExtractor
import com.apexmedia.player.ui.components.AudioSpectrumVisualizer
import com.apexmedia.player.ui.components.GlassBadge
import com.apexmedia.player.ui.theme.EmeraldSuccess
import com.apexmedia.player.ui.theme.ObsidianBg
import com.apexmedia.player.ui.theme.RoseDanger
import com.apexmedia.player.ui.theme.SkyAccent
import com.apexmedia.player.ui.theme.VioletAccent

@Composable
fun AudioPlayerScreen(
    snapshot: PlaybackSnapshot,
    artworkBitmap: Bitmap?,
    onBack: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onSkipNext: () -> Unit,
    onSkipPrevious: () -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onToggleFavorite: (String) -> Unit,
    onUpdateDsp: (DspConfig) -> Unit,
    onSelectEqPreset: (EqPreset) -> Unit,
    onUpdateEqBand: (Int, Float) -> Unit,
    onStartSleepTimer: (Int, Boolean) -> Unit,
    onCancelSleepTimer: () -> Unit,
    onCycleSpeed: () -> Unit,
    onOpenQueue: () -> Unit,
    modifier: Modifier = Modifier,
    spectrumBands: FloatArray = FloatArray(ApexDspAudioProcessor.SPECTRUM_BAND_COUNT),
    onToggleAudiobookMode: () -> Unit = {},
    onSaveDspForRoute: (AudioOutputRoute) -> Unit = {},
    onPickCustomArtwork: () -> Unit = {},
    pendingPickedArtworkUri: Uri? = null,
    onSaveMetadata: (MediaItem, String, String, String, String, Int, Uri?, String?) -> Unit = { _, _, _, _, _, _, _, _ -> },
    initialCustomLyrics: String = ""
) {
    var showLyrics by remember { mutableStateOf(false) }
    var showDspSheet by remember { mutableStateOf(false) }
    var showSleepSheet by remember { mutableStateOf(false) }
    var showMetadataEditor by remember { mutableStateOf(false) }
    var visualizerStyle by remember { mutableStateOf(VisualizerStyle.BARS) }
    val item = snapshot.currentItem

    // Hierarchical Back: close active modal sheet/lyrics first, then delegate to BackAndQuitPolicy
    BackHandler {
        when {
            showMetadataEditor -> showMetadataEditor = false
            showDspSheet -> showDspSheet = false
            showSleepSheet -> showSleepSheet = false
            showLyrics -> showLyrics = false
            else -> onBack()
        }
    }

    // Pure-Kotlin adaptive dominant color extraction from album artwork
    val ambientAccent = remember(artworkBitmap) {
        AdaptivePaletteExtractor.extractAccentColor(artworkBitmap, fallback = SkyAccent)
    }

    val backdropGradient = Brush.verticalGradient(
        colors = listOf(
            ambientAccent.copy(alpha = 0.30f),
            Color(0xFF0C1220),
            ObsidianBg
        )
    )

    Scaffold(
        modifier = modifier
            .background(backdropGradient)
            .testTag("audio_player_screen"),
        containerColor = Color.Transparent,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
                title = {
                    Column {
                        Text(
                            text = item?.album ?: "Now Playing",
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val hiResMeta = buildString {
                            val ext = item?.displayName?.substringAfterLast('.', "")?.uppercase().orEmpty()
                            if (ext.isNotBlank()) append("$ext • ")
                            append("${snapshot.audioSampleRateHz / 1000}kHz")
                            if (snapshot.isHardwareOffloadActive) append(" • HW Offload")
                            else if (snapshot.dspConfig.enabled) append(" • EQ ${snapshot.dspConfig.preset.label}")
                            else append(" • Bit-Direct")
                            if (snapshot.dspConfig.drcNightMode) append(" • DRC")
                            if (snapshot.dspConfig.headphoneCrossfeed) append(" • BS2B")
                            if (snapshot.dspConfig.skipSilence) append(" • SkipSil")
                        }
                        Text(
                            text = hiResMeta,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (snapshot.isHardwareOffloadActive) EmeraldSuccess else ambientAccent,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(
                        onClick = onToggleAudiobookMode,
                        modifier = Modifier.testTag("audiobook_mode_toggle")
                    ) {
                        Icon(
                            Icons.Default.AutoStories,
                            contentDescription = "Audiobook / Podcast Mode",
                            tint = if (snapshot.isAudiobookMode) ambientAccent else MaterialTheme.colorScheme.onSurface
                        )
                    }
                    if (item != null) {
                        IconButton(
                            onClick = { showMetadataEditor = true },
                            modifier = Modifier.testTag("audio_edit_metadata_btn")
                        ) {
                            Icon(Icons.Default.Edit, contentDescription = "Edit Tags & Cover Art")
                        }
                    }
                    IconButton(
                        onClick = { showLyrics = !showLyrics },
                        modifier = Modifier.testTag("audio_lyrics_toggle")
                    ) {
                        Icon(
                            Icons.Default.Lyrics,
                            contentDescription = "Lyrics",
                            tint = if (showLyrics) ambientAccent else MaterialTheme.colorScheme.onSurface
                        )
                    }
                    IconButton(
                        onClick = { showDspSheet = true },
                        modifier = Modifier.testTag("audio_eq_button")
                    ) {
                        Icon(
                            Icons.Default.Equalizer,
                            contentDescription = "Equalizer & DSP",
                            tint = if (snapshot.dspConfig.enabled) ambientAccent else MaterialTheme.colorScheme.onSurface
                        )
                    }
                    IconButton(onClick = onOpenQueue) {
                        Icon(Icons.AutoMirrored.Filled.QueueMusic, contentDescription = "Queue")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 24.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Artwork with Glowing Ambient Frame OR Synced LRC / Plain Lyrics View
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                if (showLyrics) {
                    LyricsPanel(
                        snapshot = snapshot,
                        accentColor = ambientAccent,
                        onSeekTo = onSeekTo,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth(0.74f)
                                .aspectRatio(1f),
                            shape = RoundedCornerShape(28.dp),
                            border = BorderStroke(1.5.dp, ambientAccent.copy(alpha = 0.45f)),
                            shadowElevation = 18.dp,
                            tonalElevation = 8.dp
                        ) {
                            if (artworkBitmap != null) {
                                Image(
                                    bitmap = artworkBitmap.asImageBitmap(),
                                    contentDescription = item?.title ?: "Album Art",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(
                                            Brush.linearGradient(
                                                listOf(Color(0xFF141B34), Color(0xFF23194B), Color(0xFF0E2942))
                                            )
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        Icons.Default.MusicNote,
                                        contentDescription = item?.title ?: "Audio artwork",
                                        modifier = Modifier.size(92.dp),
                                        tint = ambientAccent
                                    )
                                }
                            }
                        }

                        // Real-Time 24-Band PCM Spectrum Visualizer (auto-paused in Low-Battery / Offload)
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(58.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(Color.White.copy(alpha = 0.04f))
                                .clickable {
                                    val all = VisualizerStyle.entries
                                    visualizerStyle = all[(all.indexOf(visualizerStyle) + 1) % all.size]
                                }
                                .padding(horizontal = 12.dp, vertical = 8.dp)
                                .testTag("audio_spectrum_visualizer")
                        ) {
                            AudioSpectrumVisualizer(
                                bands = spectrumBands,
                                isPlaying = snapshot.isPlaying &&
                                    !snapshot.isLowBatteryMode &&
                                    !snapshot.isHardwareOffloadActive &&
                                    !showMetadataEditor &&
                                    !showDspSheet &&
                                    !showSleepSheet,
                                style = visualizerStyle,
                                accentColor = ambientAccent,
                                secondaryColor = VioletAccent,
                                modifier = Modifier.fillMaxSize()
                            )
                            Text(
                                text = when {
                                    snapshot.isLowBatteryMode -> "Eco Guard (0% FFT)"
                                    snapshot.isHardwareOffloadActive -> "HW Audio Offload"
                                    else -> visualizerStyle.label
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.55f),
                                modifier = Modifier.align(Alignment.TopEnd)
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(8.dp))

            // Track title, artist, current chapter, favorite
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item?.title ?: "No Track Selected",
                        style = MaterialTheme.typography.headlineMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = buildString {
                            append(item?.artist ?: "Unknown Artist")
                            append(" • ")
                            append(snapshot.currentChapter?.title ?: item?.album ?: "Unknown Album")
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (item != null) {
                    IconButton(onClick = { onToggleFavorite(item.id) }) {
                        Icon(
                            imageVector = if (item.isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                            contentDescription = "Favorite",
                            tint = if (item.isFavorite) RoseDanger else MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            // Adaptive-tinted Scrubber
            val maxDur = snapshot.durationMs.coerceAtLeast(1L)
            Slider(
                value = snapshot.positionMs.coerceIn(0L, maxDur).toFloat(),
                onValueChange = { onSeekTo(it.toLong()) },
                valueRange = 0f..maxDur.toFloat(),
                colors = SliderDefaults.colors(
                    thumbColor = ambientAccent,
                    activeTrackColor = ambientAccent,
                    inactiveTrackColor = Color.White.copy(alpha = 0.16f)
                ),
                modifier = Modifier.fillMaxWidth()
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(FormatUtils.formatDuration(snapshot.positionMs), style = MaterialTheme.typography.labelMedium)
                Text(FormatUtils.formatDuration(snapshot.durationMs), style = MaterialTheme.typography.labelMedium)
            }

            // Audiobook / Podcast Transport Controls vs Standard Music Transport
            if (snapshot.isAudiobookMode) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 6.dp)
                        .testTag("audiobook_controls_bar"),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = { onSeekTo((snapshot.positionMs - 30_000L).coerceAtLeast(0L)) }) {
                        Icon(Icons.Default.Replay30, contentDescription = "Rewind 30s", modifier = Modifier.size(30.dp))
                    }
                    IconButton(onClick = { onSeekTo((snapshot.positionMs - 15_000L).coerceAtLeast(0L)) }) {
                        Icon(Icons.Default.Replay10, contentDescription = "Rewind 15s", modifier = Modifier.size(30.dp))
                    }
                    FilledIconButton(
                        onClick = onTogglePlayPause,
                        colors = IconButtonDefaults.filledIconButtonColors(
                            containerColor = ambientAccent,
                            contentColor = Color(0xFF041421)
                        ),
                        modifier = Modifier
                            .size(68.dp)
                            .clip(CircleShape)
                            .testTag("audio_play_pause_button")
                    ) {
                        Icon(
                            imageVector = if (snapshot.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                            contentDescription = if (snapshot.isPlaying) "Pause" else "Play",
                            modifier = Modifier.size(38.dp)
                        )
                    }
                    IconButton(onClick = { onSeekTo((snapshot.positionMs + 15_000L).coerceAtMost(maxDur)) }) {
                        Icon(Icons.Default.Forward10, contentDescription = "Forward 15s", modifier = Modifier.size(30.dp))
                    }
                    IconButton(onClick = { onSeekTo((snapshot.positionMs + 30_000L).coerceAtMost(maxDur)) }) {
                        Icon(Icons.Default.Forward30, contentDescription = "Forward 30s", modifier = Modifier.size(30.dp))
                    }
                }
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onToggleShuffle) {
                        Icon(
                            Icons.Default.Shuffle,
                            contentDescription = "Shuffle",
                            tint = if (snapshot.isShuffleEnabled) ambientAccent else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(onClick = onSkipPrevious) {
                        Icon(Icons.Default.SkipPrevious, contentDescription = "Previous", modifier = Modifier.size(36.dp))
                    }
                    FilledIconButton(
                        onClick = onTogglePlayPause,
                        colors = IconButtonDefaults.filledIconButtonColors(
                            containerColor = ambientAccent,
                            contentColor = Color(0xFF041421)
                        ),
                        modifier = Modifier
                            .size(68.dp)
                            .clip(CircleShape)
                            .testTag("audio_play_pause_button")
                    ) {
                        Icon(
                            imageVector = if (snapshot.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                            contentDescription = if (snapshot.isPlaying) "Pause" else "Play",
                            modifier = Modifier.size(38.dp)
                        )
                    }
                    IconButton(onClick = onSkipNext) {
                        Icon(Icons.Default.SkipNext, contentDescription = "Next", modifier = Modifier.size(36.dp))
                    }
                    IconButton(onClick = onCycleRepeat) {
                        val icon = if (snapshot.repeatMode == RepeatMode.ONE) Icons.Default.RepeatOne else Icons.Default.Repeat
                        Icon(
                            icon,
                            contentDescription = "Repeat",
                            tint = if (snapshot.repeatMode != RepeatMode.OFF) ambientAccent else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Glass Utility Pills: Speed, Skip Silence (Audiobook), EQ / Parametric DSP, Sleep Timer
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp, bottom = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                GlassBadge(
                    text = FormatUtils.formatSpeed(snapshot.playbackSpeed),
                    icon = Icons.Default.Speed,
                    onClick = onCycleSpeed
                )
                if (snapshot.isAudiobookMode) {
                    GlassBadge(
                        text = if (snapshot.dspConfig.skipSilence) "Skip Sil ON" else "Skip Silence",
                        tint = if (snapshot.dspConfig.skipSilence) EmeraldSuccess else Color.White,
                        onClick = { onUpdateDsp(snapshot.dspConfig.copy(skipSilence = !snapshot.dspConfig.skipSilence)) }
                    )
                }
                GlassBadge(
                    text = if (snapshot.dspConfig.enabled) "EQ: ${snapshot.dspConfig.preset.label}" else "Parametric EQ",
                    icon = Icons.Default.GraphicEq,
                    tint = if (snapshot.dspConfig.enabled) ambientAccent else Color.White,
                    onClick = { showDspSheet = true }
                )
                GlassBadge(
                    text = if (snapshot.sleepTimer.isActive) "Sleep On" else "Sleep",
                    icon = Icons.Default.Bedtime,
                    tint = if (snapshot.sleepTimer.isActive) MaterialTheme.colorScheme.tertiary else Color.White,
                    onClick = { showSleepSheet = true }
                )
            }
        }
    }

    if (showDspSheet) {
        ModalBottomSheet(
            onDismissRequest = { showDspSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ) {
            DspEqualizerContent(
                dspConfig = snapshot.dspConfig,
                onUpdateDsp = onUpdateDsp,
                onSelectPreset = onSelectEqPreset,
                onUpdateBand = onUpdateEqBand,
                activeOutputRoute = snapshot.outputRoute,
                activeDeviceProfileLabel = snapshot.activeDeviceProfileLabel,
                onSaveProfileForRoute = onSaveDspForRoute
            )
        }
    }

    if (showSleepSheet) {
        ModalBottomSheet(
            onDismissRequest = { showSleepSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ) {
            SleepTimerContent(
                sleepTimer = snapshot.sleepTimer,
                onStartTimer = { mins, endOfTrack ->
                    onStartSleepTimer(mins, endOfTrack)
                    showSleepSheet = false
                },
                onCancelTimer = {
                    onCancelSleepTimer()
                    showSleepSheet = false
                }
            )
        }
    }

    if (showMetadataEditor && item != null) {
        OfflineMetadataEditorDialog(
            item = item,
            initialLyrics = initialCustomLyrics,
            pickedArtworkUri = pendingPickedArtworkUri,
            onPickArtwork = onPickCustomArtwork,
            onDismiss = { showMetadataEditor = false },
            onSave = { title, artist, album, genre, year, artUri, lyrics ->
                onSaveMetadata(item, title, artist, album, genre, year, artUri, lyrics)
                showMetadataEditor = false
            }
        )
    }
}

@Composable
private fun OfflineMetadataEditorDialog(
    item: MediaItem,
    initialLyrics: String,
    pickedArtworkUri: Uri?,
    onPickArtwork: () -> Unit,
    onDismiss: () -> Unit,
    onSave: (String, String, String, String, Int, Uri?, String?) -> Unit
) {
    var title by remember(item.id) { mutableStateOf(item.title) }
    var artist by remember(item.id) { mutableStateOf(item.artist) }
    var album by remember(item.id) { mutableStateOf(item.album) }
    var genre by remember(item.id) { mutableStateOf(item.genre) }
    var yearStr by remember(item.id) { mutableStateOf(if (item.year > 0) item.year.toString() else "") }
    var lyricsText by remember(item.id, initialLyrics) { mutableStateOf(initialLyrics) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp)
                .testTag("metadata_editor_dialog"),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text("Offline Tag, Cover & Lyrics Editor", style = MaterialTheme.typography.titleLarge)
            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                label = { Text("Title") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = artist,
                onValueChange = { artist = it },
                label = { Text("Artist") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = album,
                onValueChange = { album = it },
                label = { Text("Album") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = genre,
                    onValueChange = { genre = it },
                    label = { Text("Genre") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = yearStr,
                    onValueChange = { yearStr = it.filter(Char::isDigit).take(4) },
                    label = { Text("Year") },
                    singleLine = true,
                    modifier = Modifier.weight(0.6f)
                )
            }
            OutlinedButton(onClick = onPickArtwork, modifier = Modifier.fillMaxWidth()) {
                Text(if (pickedArtworkUri != null) "Cover Art Selected ✓" else "Pick Custom Cover Art Image")
            }
            OutlinedTextField(
                value = lyricsText,
                onValueChange = { lyricsText = it },
                label = { Text("Lyrics / .LRC Synced Text (Optional)") },
                minLines = 3,
                maxLines = 5,
                modifier = Modifier.fillMaxWidth()
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                TextButton(onClick = onDismiss) { Text("Cancel") }
                TextButton(onClick = {
                    onSave(
                        title,
                        artist,
                        album,
                        genre,
                        yearStr.toIntOrNull() ?: 0,
                        pickedArtworkUri,
                        lyricsText
                    )
                }) { Text("Save") }
            }
            Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable
private fun LyricsPanel(
    snapshot: PlaybackSnapshot,
    accentColor: Color,
    onSeekTo: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val lyrics = snapshot.lyrics
    val listState = rememberLazyListState()

    if (lyrics == null || (lyrics.lines.isEmpty() && lyrics.plainText.isBlank())) {
        Box(modifier = modifier, contentAlignment = Alignment.Center) {
            Text(
                text = "No embedded or sidecar .lrc/.txt lyrics found for this track.\nPlace a matching .lrc file alongside the audio file for synced karaoke lyrics.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(24.dp)
            )
        }
        return
    }

    if (lyrics.isSynced) {
        val activeIndex = lyrics.activeLineIndex(snapshot.positionMs)
        LaunchedEffect(activeIndex) {
            if (activeIndex >= 0) {
                listState.animateScrollToItem((activeIndex - 2).coerceAtLeast(0))
            }
        }
        LazyColumn(
            state = listState,
            modifier = modifier.testTag("synced_lyrics_list"),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            itemsIndexed(lyrics.lines) { idx, line ->
                val isActive = idx == activeIndex
                Text(
                    text = line.text.ifBlank { "♪" },
                    style = if (isActive) MaterialTheme.typography.titleLarge else MaterialTheme.typography.bodyLarge,
                    fontWeight = if (isActive) FontWeight.Bold else FontWeight.Normal,
                    color = if (isActive) accentColor else MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onSeekTo(line.timestampMs) }
                        .padding(horizontal = 12.dp, vertical = 4.dp)
                )
            }
        }
    } else {
        LazyColumn(
            modifier = modifier.testTag("plain_lyrics_list"),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            item {
                Text(
                    text = lyrics.plainText,
                    style = MaterialTheme.typography.bodyLarge,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(16.dp)
                )
            }
        }
    }
}
