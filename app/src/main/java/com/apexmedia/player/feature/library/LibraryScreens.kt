package com.apexmedia.player.feature.library

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.automirrored.filled.ViewList
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.apexmedia.player.core.common.FormatUtils
import com.apexmedia.player.core.model.LibraryInsights
import com.apexmedia.player.core.model.MediaItem
import com.apexmedia.player.core.model.MediaType
import com.apexmedia.player.core.model.Playlist
import com.apexmedia.player.core.model.SavedStream
import com.apexmedia.player.core.model.SeriesGroup
import com.apexmedia.player.core.model.SmartPlaylistKind
import com.apexmedia.player.core.model.SortOrder
import com.apexmedia.player.engine.playback.MediaMetadataExtractor
import com.apexmedia.player.ui.components.AsyncMediaThumbnail
import com.apexmedia.player.ui.components.GlassBadge
import com.apexmedia.player.ui.theme.EmeraldSuccess
import com.apexmedia.player.ui.theme.GlassBorder
import com.apexmedia.player.ui.theme.SkyAccent
import com.apexmedia.player.ui.theme.VioletAccent

@Composable
fun VideosLibraryScreen(
    uiState: LibraryUiState,
    isExpanded: Boolean,
    onSearchChanged: (String) -> Unit,
    onSortChanged: (SortOrder) -> Unit,
    onSync: () -> Unit,
    onPlayItem: (MediaItem, List<MediaItem>) -> Unit,
    onPlayNext: (MediaItem) -> Unit,
    onAddToQueue: (MediaItem) -> Unit,
    onToggleFavorite: (String) -> Unit,
    onOpenNetworkStream: (String, String?) -> Unit,
    modifier: Modifier = Modifier,
    metadataExtractor: MediaMetadataExtractor? = null,
    onToggleGridMode: () -> Unit = {},
    onToggleSeriesGroupedView: () -> Unit = {},
    onPlaySmartPlaylist: (SmartPlaylistKind) -> Unit = {},
    onSaveStream: (String, String) -> Unit = { _, _ -> },
    onDeleteSavedStream: (Long) -> Unit = {}
) {
    var showSortMenu by remember { mutableStateOf(false) }
    var showStreamDialog by remember { mutableStateOf(false) }
    var showInsightsDialog by remember { mutableStateOf(false) }
    var selectedFolderChip by remember { mutableStateOf<String?>(null) }

    val baseDisplayed = if (uiState.searchQuery.isNotBlank()) {
        uiState.searchResults.filter { it.mediaType == MediaType.VIDEO }
    } else {
        uiState.videos
    }
    val displayed = if (selectedFolderChip != null) {
        baseDisplayed.filter { it.folderName == selectedFolderChip }
    } else {
        baseDisplayed
    }
    val videoFolders = remember(uiState.videos) {
        uiState.videos.map { it.folderName }.filter { it.isNotBlank() }.distinct().sorted()
    }
    val continueItems = uiState.continueWatching
    val heroVideo = continueItems.firstOrNull() ?: uiState.videos.firstOrNull()

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
            .testTag("videos_screen")
    ) {
        // Branded Cinema Header + Insights + Series Toggle + Grid/List + Stream + Sort + Sync
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 12.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("ApexMedia", style = MaterialTheme.typography.headlineMedium)
                Text(
                    text = "${uiState.videos.size} Videos • ${uiState.songs.size} Audio • Pro Offline",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = { showInsightsDialog = true },
                    modifier = Modifier.testTag("library_insights_btn")
                ) {
                    Icon(Icons.Default.BarChart, contentDescription = "Offline Library Insights")
                }
                IconButton(
                    onClick = onToggleSeriesGroupedView,
                    modifier = Modifier.testTag("video_series_toggle_btn")
                ) {
                    Icon(
                        Icons.Default.VideoLibrary,
                        contentDescription = "Series Grouped View",
                        tint = if (uiState.isSeriesGroupedView) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                    )
                }
                IconButton(
                    onClick = onToggleGridMode,
                    modifier = Modifier.testTag("video_grid_toggle_btn")
                ) {
                    Icon(
                        imageVector = if (uiState.isVideoGridMode) Icons.AutoMirrored.Filled.ViewList else Icons.Default.GridView,
                        contentDescription = "Toggle Grid / List"
                    )
                }
                IconButton(
                    onClick = { showStreamDialog = true },
                    modifier = Modifier.testTag("open_stream_dialog_btn")
                ) {
                    Icon(Icons.Default.Link, contentDescription = "Open or Saved Streams")
                }
                Box {
                    IconButton(onClick = { showSortMenu = true }) {
                        Icon(Icons.AutoMirrored.Filled.Sort, contentDescription = "Sort Videos")
                    }
                    DropdownMenu(expanded = showSortMenu, onDismissRequest = { showSortMenu = false }) {
                        SortOrder.entries.forEach { order ->
                            DropdownMenuItem(
                                text = { Text(order.label) },
                                onClick = {
                                    onSortChanged(order)
                                    showSortMenu = false
                                }
                            )
                        }
                    }
                }
                IconButton(onClick = onSync) {
                    Icon(Icons.Default.Refresh, contentDescription = "Rescan Media")
                }
            }
        }

        OutlinedTextField(
            value = uiState.searchQuery,
            onValueChange = onSearchChanged,
            placeholder = { Text("Instant search videos, series, folders...") },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
            shape = RoundedCornerShape(16.dp),
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 8.dp)
                .testTag("videos_search_field")
        )

        // Smart Playlists & Folder Filter Chips
        if (uiState.searchQuery.isBlank()) {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(bottom = 8.dp)
            ) {
                item {
                    FilterChip(
                        selected = !uiState.isSeriesGroupedView && selectedFolderChip == null,
                        onClick = {
                            selectedFolderChip = null
                            if (uiState.isSeriesGroupedView) onToggleSeriesGroupedView()
                        },
                        label = { Text("All") }
                    )
                }
                if (uiState.seriesGroups.isNotEmpty()) {
                    item {
                        FilterChip(
                            selected = uiState.isSeriesGroupedView,
                            onClick = onToggleSeriesGroupedView,
                            label = { Text("Series (${uiState.seriesGroups.size})") },
                            modifier = Modifier.testTag("series_filter_chip")
                        )
                    }
                }
                items(SmartPlaylistKind.entries) { smartKind ->
                    FilterChip(
                        selected = false,
                        onClick = { onPlaySmartPlaylist(smartKind) },
                        leadingIcon = { Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(15.dp)) },
                        label = { Text(smartKind.label) },
                        modifier = Modifier.testTag("smart_playlist_${smartKind.name}")
                    )
                }
                if (videoFolders.size > 1) {
                    items(videoFolders) { folder ->
                        FilterChip(
                            selected = selectedFolderChip == folder,
                            onClick = { selectedFolderChip = if (selectedFolderChip == folder) null else folder },
                            label = { Text(folder) }
                        )
                    }
                }
            }
        }

        if (uiState.isSyncing) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp))
        }

        if (displayed.isEmpty()) {
            EmptyStateCard(
                title = "No local videos indexed yet",
                subtitle = "Grant media permission, mount an SD/USB folder via SAF in Folders, or tap the Stream icon to play HLS/DASH/RTSP feeds."
            )
        } else if (uiState.isSeriesGroupedView && uiState.seriesGroups.isNotEmpty() && uiState.searchQuery.isBlank()) {
            LazyColumn(
                contentPadding = PaddingValues(bottom = 104.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.testTag("series_groups_list")
            ) {
                items(uiState.seriesGroups, key = { it.seriesTitle }) { series ->
                    SeriesGroupCard(
                        group = series,
                        metadataExtractor = metadataExtractor,
                        onPlayEpisode = { ep -> onPlayItem(ep, series.episodes) }
                    )
                }
            }
        } else {
            val gridColumns = when {
                !uiState.isVideoGridMode -> GridCells.Fixed(1)
                isExpanded -> GridCells.Adaptive(230.dp)
                else -> GridCells.Fixed(2)
            }

            LazyVerticalGrid(
                columns = gridColumns,
                contentPadding = PaddingValues(bottom = 104.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Cinema Hero Spotlight Banner
                if (heroVideo != null && uiState.searchQuery.isBlank() && selectedFolderChip == null) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        CinemaHeroBanner(
                            item = heroVideo,
                            metadataExtractor = metadataExtractor,
                            onResume = { onPlayItem(heroVideo, displayed) }
                        )
                    }
                }

                // MX / Netflix-style Continue Watching Hero Carousel
                if (continueItems.isNotEmpty() && uiState.searchQuery.isBlank() && selectedFolderChip == null) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = "Continue Watching",
                                style = MaterialTheme.typography.titleLarge,
                                modifier = Modifier.testTag("continue_watching_section")
                            )
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                items(continueItems, key = { "cw_${it.id}" }) { cw ->
                                    ContinueWatchingCard(
                                        item = cw,
                                        metadataExtractor = metadataExtractor,
                                        onClick = { onPlayItem(cw, displayed) }
                                    )
                                }
                            }
                            Spacer(Modifier.height(4.dp))
                            Text("All Videos", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }

                items(displayed, key = { it.id }) { video ->
                    if (uiState.isVideoGridMode) {
                        VideoPosterGridCard(
                            item = video,
                            metadataExtractor = metadataExtractor,
                            onClick = { onPlayItem(video, displayed) },
                            onPlayNext = { onPlayNext(video) },
                            onAddToQueue = { onAddToQueue(video) },
                            onToggleFavorite = { onToggleFavorite(video.id) }
                        )
                    } else {
                        VideoDetailListCard(
                            item = video,
                            metadataExtractor = metadataExtractor,
                            onClick = { onPlayItem(video, displayed) },
                            onPlayNext = { onPlayNext(video) },
                            onAddToQueue = { onAddToQueue(video) },
                            onToggleFavorite = { onToggleFavorite(video.id) }
                        )
                    }
                }
            }
        }
    }

    if (showStreamDialog) {
        NetworkStreamDialog(
            offlineOnly = uiState.settings.offlineOnlyMode,
            savedStreams = uiState.savedStreams,
            onDismiss = { showStreamDialog = false },
            onPlayStream = { url, title ->
                showStreamDialog = false
                onOpenNetworkStream(url, title)
            },
            onSaveStream = onSaveStream,
            onDeleteSavedStream = onDeleteSavedStream
        )
    }

    if (showInsightsDialog) {
        LibraryInsightsDialog(
            insights = uiState.libraryInsights,
            onDismiss = { showInsightsDialog = false }
        )
    }
}

@Composable
private fun CinemaHeroBanner(
    item: MediaItem,
    metadataExtractor: MediaMetadataExtractor?,
    onResume: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
        modifier = Modifier
            .fillMaxWidth()
            .height(168.dp)
            .clickable(onClick = onResume)
            .testTag("cinema_hero_banner")
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            AsyncMediaThumbnail(
                item = item,
                metadataExtractor = metadataExtractor,
                cornerRadius = 0.dp,
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color.Black.copy(0.15f), Color.Black.copy(0.65f), Color.Black.copy(0.94f))
                        )
                    )
            )
            Column(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    GlassBadge(
                        text = if (item.resumePositionMs > 3000L) "RESUME" else "FEATURED",
                        tint = MaterialTheme.colorScheme.primary
                    )
                    if (item.height >= 2160) {
                        GlassBadge(text = "4K UHD", tint = EmeraldSuccess)
                    } else if (item.height >= 1080) {
                        GlassBadge(text = "1080p HD", tint = SkyAccent)
                    }
                }
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.titleLarge,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${item.folderName} • ${FormatUtils.formatDuration(item.durationMs)}",
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White.copy(alpha = 0.78f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Button(onClick = onResume, contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)) {
                        Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(if (item.resumePositionMs > 3000L) "Resume" else "Play")
                    }
                }
            }
        }
    }
}

@Composable
private fun SeriesGroupCard(
    group: SeriesGroup,
    metadataExtractor: MediaMetadataExtractor?,
    onPlayEpisode: (MediaItem) -> Unit
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(0.8.dp, GlassBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(group.seriesTitle, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        "${group.episodes.size} Episodes • ${group.watchedCount} Watched",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                group.nextUpEpisode?.let { nextEp ->
                    Button(onClick = { onPlayEpisode(nextEp) }) {
                        Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Next")
                    }
                }
            }
            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                items(group.episodes, key = { it.id }) { ep ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier
                            .width(172.dp)
                            .clickable { onPlayEpisode(ep) }
                    ) {
                        Column {
                            AsyncMediaThumbnail(
                                item = ep,
                                metadataExtractor = metadataExtractor,
                                cornerRadius = 0.dp,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(16f / 9f)
                            )
                            Column(modifier = Modifier.padding(8.dp)) {
                                Text(ep.title, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    FormatUtils.formatDuration(ep.durationMs),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LibraryInsightsDialog(
    insights: LibraryInsights,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Offline Library Insights") },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.testTag("library_insights_dialog")
            ) {
                Text("100% On-Device Analytics (Zero Cloud)", style = MaterialTheme.typography.labelMedium, color = EmeraldSuccess)
                Text("Videos Indexed: ${insights.totalVideos} (${insights.uhd4kVideoCount} in 4K UHD)")
                Text("Audio Tracks: ${insights.totalAudio} (${insights.losslessTrackCount} Lossless FLAC/ALAC/WAV)")
                Text("Total Local Storage: ${FormatUtils.formatFileSize(insights.totalStorageBytes)}")
                Text("Estimated Watch / Listen Time: ${FormatUtils.formatDuration(insights.totalWatchTimeMs)}")
                insights.topArtist?.let { Text("Top Artist: $it") }
                insights.topGenre?.let { Text("Top Genre: $it") }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}

@Composable
private fun ContinueWatchingCard(
    item: MediaItem,
    metadataExtractor: MediaMetadataExtractor?,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .width(235.dp)
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(0.8.dp, GlassBorder),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
            ) {
                AsyncMediaThumbnail(
                    item = item,
                    metadataExtractor = metadataExtractor,
                    cornerRadius = 0.dp,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(0.75f))))
                )
                Surface(
                    shape = CircleShape,
                    color = SkyAccent.copy(alpha = 0.9f),
                    modifier = Modifier
                        .align(Alignment.Center)
                        .size(40.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.Default.PlayArrow, contentDescription = "Resume", tint = Color(0xFF031926))
                    }
                }
                GlassBadge(
                    text = "Resume ${FormatUtils.formatDuration(item.resumePositionMs)}",
                    tint = Color.White,
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(8.dp)
                )
                if (item.durationMs > 0L) {
                    LinearProgressIndicator(
                        progress = { (item.resumePositionMs.toFloat() / item.durationMs.toFloat()).coerceIn(0f, 1f) },
                        color = SkyAccent,
                        trackColor = Color.White.copy(alpha = 0.25f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(3.dp)
                            .align(Alignment.BottomCenter)
                    )
                }
            }
            Text(
                text = item.title,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
            )
        }
    }
}

@Composable
private fun VideoPosterGridCard(
    item: MediaItem,
    metadataExtractor: MediaMetadataExtractor?,
    onClick: () -> Unit,
    onPlayNext: () -> Unit,
    onAddToQueue: () -> Unit,
    onToggleFavorite: () -> Unit
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val ext = item.displayName.substringAfterLast('.', "").uppercase()
    val res = FormatUtils.formatResolution(item.width, item.height)

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("video_card_${item.id}"),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(0.8.dp, GlassBorder),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 10f)
            ) {
                AsyncMediaThumbnail(
                    item = item,
                    metadataExtractor = metadataExtractor,
                    cornerRadius = 0.dp,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Brush.verticalGradient(listOf(Color.Black.copy(0.35f), Color.Transparent, Color.Black.copy(0.75f))))
                )
                Row(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(6.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (res.isNotEmpty()) {
                        GlassBadge(text = res, tint = SkyAccent)
                    }
                    if (ext.isNotBlank()) {
                        GlassBadge(text = ext, tint = Color.White.copy(alpha = 0.9f))
                    }
                }
                if (item.playCount == 0) {
                    GlassBadge(
                        text = "NEW",
                        tint = EmeraldSuccess,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(6.dp)
                    )
                }
                if (item.durationMs > 0L) {
                    GlassBadge(
                        text = FormatUtils.formatDuration(item.durationMs),
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(6.dp)
                    )
                }
                if (item.resumePositionMs > 3000L && item.durationMs > 0L) {
                    LinearProgressIndicator(
                        progress = { (item.resumePositionMs.toFloat() / item.durationMs.toFloat()).coerceIn(0f, 1f) },
                        color = SkyAccent,
                        trackColor = Color.White.copy(alpha = 0.22f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(3.dp)
                            .align(Alignment.BottomCenter)
                    )
                }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 10.dp, top = 8.dp, bottom = 8.dp, end = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(item.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        "${item.folderName} • ${FormatUtils.formatFileSize(item.sizeBytes)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Box {
                    IconButton(onClick = { menuExpanded = true }, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Default.MoreVert, contentDescription = "More", modifier = Modifier.size(18.dp))
                    }
                    DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                        DropdownMenuItem(text = { Text("Play Next") }, onClick = { menuExpanded = false; onPlayNext() })
                        DropdownMenuItem(text = { Text("Add to Queue") }, onClick = { menuExpanded = false; onAddToQueue() })
                        DropdownMenuItem(
                            text = { Text(if (item.isFavorite) "Remove Favorite" else "Add Favorite") },
                            onClick = { menuExpanded = false; onToggleFavorite() }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun VideoDetailListCard(
    item: MediaItem,
    metadataExtractor: MediaMetadataExtractor?,
    onClick: () -> Unit,
    onPlayNext: () -> Unit,
    onAddToQueue: () -> Unit,
    onToggleFavorite: () -> Unit
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val res = FormatUtils.formatResolution(item.width, item.height)

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("video_card_${item.id}"),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(0.8.dp, GlassBorder),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(modifier = Modifier.size(width = 116.dp, height = 68.dp)) {
                AsyncMediaThumbnail(
                    item = item,
                    metadataExtractor = metadataExtractor,
                    cornerRadius = 10.dp,
                    modifier = Modifier.fillMaxSize()
                )
                if (res.isNotEmpty()) {
                    GlassBadge(
                        text = res,
                        tint = SkyAccent,
                        modifier = Modifier.align(Alignment.TopStart).padding(4.dp)
                    )
                }
                if (item.durationMs > 0L) {
                    GlassBadge(
                        text = FormatUtils.formatDuration(item.durationMs),
                        modifier = Modifier.align(Alignment.BottomEnd).padding(4.dp)
                    )
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(item.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    "${item.folderName} • ${FormatUtils.formatFileSize(item.sizeBytes)} • ${item.displayName.substringAfterLast('.', "").uppercase()}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (item.resumePositionMs > 3000L && item.durationMs > 0L) {
                    Spacer(Modifier.height(6.dp))
                    LinearProgressIndicator(
                        progress = { (item.resumePositionMs.toFloat() / item.durationMs.toFloat()).coerceIn(0f, 1f) },
                        color = SkyAccent,
                        modifier = Modifier.fillMaxWidth().height(3.dp)
                    )
                }
            }
            Box {
                IconButton(onClick = { menuExpanded = true }) {
                    Icon(Icons.Default.MoreVert, contentDescription = "More")
                }
                DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                    DropdownMenuItem(text = { Text("Play Next") }, onClick = { menuExpanded = false; onPlayNext() })
                    DropdownMenuItem(text = { Text("Add to Queue") }, onClick = { menuExpanded = false; onAddToQueue() })
                    DropdownMenuItem(
                        text = { Text(if (item.isFavorite) "Remove Favorite" else "Add Favorite") },
                        onClick = { menuExpanded = false; onToggleFavorite() }
                    )
                }
            }
        }
    }
}

@Composable
fun MusicLibraryScreen(
    uiState: LibraryUiState,
    onTabSelected: (MusicTab) -> Unit,
    onSearchChanged: (String) -> Unit,
    onPlayItem: (MediaItem, List<MediaItem>) -> Unit,
    onPlayNext: (MediaItem) -> Unit,
    onAddToQueue: (MediaItem) -> Unit,
    onToggleFavorite: (String) -> Unit,
    onCreatePlaylist: (String) -> Unit,
    onDeletePlaylist: (Long) -> Unit,
    onAddTrackToPlaylist: (Long, String) -> Unit,
    onPlayPlaylist: (Long) -> Unit,
    modifier: Modifier = Modifier,
    metadataExtractor: MediaMetadataExtractor? = null
) {
    var showCreatePlaylist by remember { mutableStateOf(false) }
    var playlistTargetTrack by remember { mutableStateOf<MediaItem?>(null) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
            .testTag("music_screen")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 12.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text("Music Studio", style = MaterialTheme.typography.headlineMedium)
                Text(
                    text = "${uiState.songs.size} Tracks • Hi-Res & Gapless DSP",
                    style = MaterialTheme.typography.labelMedium,
                    color = VioletAccent
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (uiState.songs.isNotEmpty() && uiState.musicTab == MusicTab.SONGS) {
                    GlassBadge(
                        text = "Shuffle All",
                        icon = Icons.Default.Shuffle,
                        tint = SkyAccent,
                        onClick = {
                            val shuffled = uiState.songs.shuffled()
                            shuffled.firstOrNull()?.let { onPlayItem(it, shuffled) }
                        }
                    )
                }
                if (uiState.musicTab == MusicTab.PLAYLISTS) {
                    IconButton(onClick = { showCreatePlaylist = true }) {
                        Icon(Icons.Default.Add, contentDescription = "Create Playlist")
                    }
                }
            }
        }

        OutlinedTextField(
            value = uiState.searchQuery,
            onValueChange = onSearchChanged,
            placeholder = { Text("Search songs, albums, artists, genres...") },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
            shape = RoundedCornerShape(16.dp),
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 8.dp)
                .testTag("music_search_field")
        )

        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(bottom = 10.dp)
        ) {
            items(MusicTab.entries) { tab ->
                FilterChip(
                    selected = uiState.musicTab == tab,
                    onClick = { onTabSelected(tab) },
                    label = { Text(tab.label) },
                    modifier = Modifier.testTag("music_tab_${tab.name}")
                )
            }
        }

        if (uiState.searchQuery.isNotBlank()) {
            val matches = uiState.searchResults.filter { it.mediaType == MediaType.AUDIO }
            AudioTrackList(
                tracks = matches,
                metadataExtractor = metadataExtractor,
                onPlay = { onPlayItem(it, matches) },
                onPlayNext = onPlayNext,
                onAddToQueue = onAddToQueue,
                onToggleFavorite = onToggleFavorite,
                onAddToPlaylist = { playlistTargetTrack = it }
            )
        } else {
            when (uiState.musicTab) {
                MusicTab.SONGS -> AudioTrackList(
                    tracks = uiState.songs,
                    metadataExtractor = metadataExtractor,
                    onPlay = { onPlayItem(it, uiState.songs) },
                    onPlayNext = onPlayNext,
                    onAddToQueue = onAddToQueue,
                    onToggleFavorite = onToggleFavorite,
                    onAddToPlaylist = { playlistTargetTrack = it }
                )

                MusicTab.ALBUMS -> LazyColumn(
                    contentPadding = PaddingValues(bottom = 104.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(uiState.albums, key = { it.album }) { album ->
                        val sampleTrack = uiState.songs.firstOrNull { it.album == album.album }
                        Card(
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(0.8.dp, GlassBorder),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    val tracks = uiState.songs.filter { it.album == album.album }
                                    tracks.firstOrNull()?.let { onPlayItem(it, tracks) }
                                }
                        ) {
                            Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                if (sampleTrack != null) {
                                    AsyncMediaThumbnail(
                                        item = sampleTrack,
                                        metadataExtractor = metadataExtractor,
                                        cornerRadius = 10.dp,
                                        modifier = Modifier.size(52.dp)
                                    )
                                } else {
                                    Icon(Icons.Default.Album, contentDescription = null, tint = SkyAccent, modifier = Modifier.size(44.dp))
                                }
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(album.album, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(
                                        "${album.artist} • ${album.trackCount} tracks • ${FormatUtils.formatDuration(album.totalDurationMs)}",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }

                MusicTab.ARTISTS -> LazyColumn(
                    contentPadding = PaddingValues(bottom = 104.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(uiState.artists, key = { it.artist }) { artist ->
                        Card(
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(0.8.dp, GlassBorder),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    val tracks = uiState.songs.filter { it.artist == artist.artist }
                                    tracks.firstOrNull()?.let { onPlayItem(it, tracks) }
                                }
                        ) {
                            Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                                Surface(shape = CircleShape, color = VioletAccent.copy(alpha = 0.18f), modifier = Modifier.size(44.dp)) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(Icons.Default.Person, contentDescription = null, tint = VioletAccent)
                                    }
                                }
                                Spacer(Modifier.width(12.dp))
                                Column {
                                    Text(artist.artist, style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        "${artist.albumCount} albums • ${artist.trackCount} tracks",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }

                MusicTab.GENRES -> LazyColumn(
                    contentPadding = PaddingValues(bottom = 104.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(uiState.genres, key = { it.genre }) { genre ->
                        Card(
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(0.8.dp, GlassBorder),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    val tracks = uiState.songs.filter { it.genre == genre.genre }
                                    tracks.firstOrNull()?.let { onPlayItem(it, tracks) }
                                }
                        ) {
                            Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.MusicNote, contentDescription = null, tint = MaterialTheme.colorScheme.tertiary)
                                Spacer(Modifier.width(12.dp))
                                Column {
                                    Text(genre.genre, style = MaterialTheme.typography.titleMedium)
                                    Text("${genre.trackCount} tracks", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }

                MusicTab.PLAYLISTS -> PlaylistsList(
                    playlists = uiState.playlists,
                    onPlay = onPlayPlaylist,
                    onDelete = onDeletePlaylist
                )

                MusicTab.FAVORITES -> AudioTrackList(
                    tracks = uiState.favorites,
                    metadataExtractor = metadataExtractor,
                    onPlay = { onPlayItem(it, uiState.favorites) },
                    onPlayNext = onPlayNext,
                    onAddToQueue = onAddToQueue,
                    onToggleFavorite = onToggleFavorite,
                    onAddToPlaylist = { playlistTargetTrack = it }
                )

                MusicTab.RECENT -> AudioTrackList(
                    tracks = uiState.recentlyPlayed,
                    metadataExtractor = metadataExtractor,
                    onPlay = { onPlayItem(it, uiState.recentlyPlayed) },
                    onPlayNext = onPlayNext,
                    onAddToQueue = onAddToQueue,
                    onToggleFavorite = onToggleFavorite,
                    onAddToPlaylist = { playlistTargetTrack = it }
                )

                MusicTab.MOST_PLAYED -> AudioTrackList(
                    tracks = uiState.mostPlayed,
                    metadataExtractor = metadataExtractor,
                    onPlay = { onPlayItem(it, uiState.mostPlayed) },
                    onPlayNext = onPlayNext,
                    onAddToQueue = onAddToQueue,
                    onToggleFavorite = onToggleFavorite,
                    onAddToPlaylist = { playlistTargetTrack = it }
                )
            }
        }
    }

    if (showCreatePlaylist) {
        var name by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showCreatePlaylist = false },
            title = { Text("New Playlist") },
            text = {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Playlist Name") },
                    singleLine = true
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    if (name.isNotBlank()) onCreatePlaylist(name)
                    showCreatePlaylist = false
                }) { Text("Create") }
            },
            dismissButton = {
                TextButton(onClick = { showCreatePlaylist = false }) { Text("Cancel") }
            }
        )
    }

    playlistTargetTrack?.let { track ->
        AlertDialog(
            onDismissRequest = { playlistTargetTrack = null },
            title = { Text("Add \"${track.title}\" to Playlist") },
            text = {
                if (uiState.playlists.isEmpty()) {
                    Text("Create a playlist first in the Playlists tab.")
                } else {
                    Column {
                        uiState.playlists.forEach { pl ->
                            TextButton(
                                onClick = {
                                    onAddTrackToPlaylist(pl.id, track.id)
                                    playlistTargetTrack = null
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("${pl.name} (${pl.trackCount})")
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { playlistTargetTrack = null }) { Text("Close") }
            }
        )
    }
}

@Composable
private fun AudioTrackList(
    tracks: List<MediaItem>,
    metadataExtractor: MediaMetadataExtractor?,
    onPlay: (MediaItem) -> Unit,
    onPlayNext: (MediaItem) -> Unit,
    onAddToQueue: (MediaItem) -> Unit,
    onToggleFavorite: (String) -> Unit,
    onAddToPlaylist: (MediaItem) -> Unit
) {
    if (tracks.isEmpty()) {
        EmptyStateCard(
            title = "No audio tracks found",
            subtitle = "Supports lossless FLAC, ALAC, WAV, plus Opus, OGG, AAC, and MP3 with 10-band biquad EQ and live spectrum visualizer."
        )
        return
    }
    LazyColumn(
        contentPadding = PaddingValues(bottom = 104.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        items(tracks, key = { it.id }) { track ->
            var menu by remember { mutableStateOf(false) }
            val ext = track.displayName.substringAfterLast('.', "").uppercase()
            val isLossless = ext in setOf("FLAC", "ALAC", "WAV", "AIFF")

            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onPlay(track) }
                    .testTag("audio_card_${track.id}"),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(0.8.dp, GlassBorder),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AsyncMediaThumbnail(
                        item = track,
                        metadataExtractor = metadataExtractor,
                        cornerRadius = 10.dp,
                        iconSize = 24.dp,
                        modifier = Modifier.size(48.dp)
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                track.title,
                                style = MaterialTheme.typography.titleMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            if (isLossless) {
                                Text(
                                    text = ext,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = EmeraldSuccess
                                )
                            }
                        }
                        Text(
                            "${track.artist} • ${track.album} • ${FormatUtils.formatDuration(track.durationMs)}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(onClick = { onToggleFavorite(track.id) }) {
                        Icon(
                            if (track.isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                            contentDescription = "Favorite",
                            tint = if (track.isFavorite) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Box {
                        IconButton(onClick = { menu = true }) {
                            Icon(Icons.Default.MoreVert, contentDescription = "Track Options")
                        }
                        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                            DropdownMenuItem(
                                text = { Text("Play Next") },
                                leadingIcon = { Icon(Icons.Default.PlayArrow, null) },
                                onClick = { menu = false; onPlayNext(track) }
                            )
                            DropdownMenuItem(
                                text = { Text("Add to Queue") },
                                leadingIcon = { Icon(Icons.AutoMirrored.Filled.QueueMusic, null) },
                                onClick = { menu = false; onAddToQueue(track) }
                            )
                            DropdownMenuItem(
                                text = { Text("Add to Playlist") },
                                leadingIcon = { Icon(Icons.AutoMirrored.Filled.PlaylistAdd, null) },
                                onClick = { menu = false; onAddToPlaylist(track) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PlaylistsList(
    playlists: List<Playlist>,
    onPlay: (Long) -> Unit,
    onDelete: (Long) -> Unit
) {
    if (playlists.isEmpty()) {
        EmptyStateCard("No playlists yet", "Tap + to create a playlist or save your active Queue as a playlist.")
        return
    }
    LazyColumn(
        contentPadding = PaddingValues(bottom = 104.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        items(playlists, key = { it.id }) { pl ->
            Card(
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(0.8.dp, GlassBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onPlay(pl.id) }
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.AutoMirrored.Filled.QueueMusic, contentDescription = null, tint = SkyAccent)
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(pl.name, style = MaterialTheme.typography.titleMedium)
                        Text("${pl.trackCount} tracks", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    IconButton(onClick = { onDelete(pl.id) }) {
                        Icon(Icons.Default.Delete, contentDescription = "Delete Playlist")
                    }
                }
            }
        }
    }
}

@Composable
private fun NetworkStreamDialog(
    offlineOnly: Boolean,
    savedStreams: List<SavedStream>,
    onDismiss: () -> Unit,
    onPlayStream: (String, String?) -> Unit,
    onSaveStream: (String, String) -> Unit,
    onDeleteSavedStream: (Long) -> Unit
) {
    var url by remember { mutableStateOf("") }
    var title by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Network & Saved Streams") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (offlineOnly) {
                    Text(
                        "Offline-Only Mode is active in Settings. Disable it to open HTTP/HLS/DASH/RTSP streams.",
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it },
                    label = { Text("Stream URL (HLS / DASH / RTSP / HTTP)") },
                    singleLine = true,
                    modifier = Modifier.testTag("stream_url_input")
                )
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Stream Title (Optional)") },
                    singleLine = true
                )
                if (url.isNotBlank()) {
                    OutlinedButton(
                        onClick = { onSaveStream(url.trim(), title.trim()) },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.BookmarkAdd, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Save Stream Bookmark")
                    }
                }
                if (savedStreams.isNotEmpty()) {
                    Text("Saved Streams", style = MaterialTheme.typography.titleMedium)
                    savedStreams.take(5).forEach { s ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(enabled = !offlineOnly) { onPlayStream(s.url, s.title) }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(s.title, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(s.url, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                IconButton(onClick = { onDeleteSavedStream(s.id) }, modifier = Modifier.size(28.dp)) {
                                    Icon(Icons.Default.Delete, contentDescription = "Delete Stream", modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = !offlineOnly && url.isNotBlank(),
                onClick = { onPlayStream(url.trim(), title.trim().ifBlank { null }) }
            ) { Text("Play") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}

@Composable
fun EmptyStateCard(title: String, subtitle: String) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 24.dp),
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(0.8.dp, GlassBorder),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
