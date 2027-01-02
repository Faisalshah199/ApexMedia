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
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.automirrored.filled.ViewList
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material.icons.filled.Warning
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.apexmedia.player.R
import com.apexmedia.player.core.common.FormatUtils
import com.apexmedia.player.core.model.LibraryInsights
import com.apexmedia.player.core.model.MediaItem
import com.apexmedia.player.core.model.MediaType
import com.apexmedia.player.core.model.SavedStream
import com.apexmedia.player.core.model.SeriesGroup
import com.apexmedia.player.core.model.SmartPlaylistKind
import com.apexmedia.player.core.model.SortOrder
import com.apexmedia.player.engine.network.CleartextHttpPolicy
import com.apexmedia.player.engine.playback.MediaMetadataExtractor
import com.apexmedia.player.ui.components.AsyncMediaThumbnail
import com.apexmedia.player.ui.components.GlassBadge
import com.apexmedia.player.ui.theme.AmberHighlight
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

    val displayed = remember(uiState.videos, uiState.searchResults, uiState.searchQuery, selectedFolderChip) {
        val base = if (uiState.searchQuery.isNotBlank()) {
            uiState.searchResults.filter { it.mediaType == MediaType.VIDEO }
        } else {
            uiState.videos
        }
        if (selectedFolderChip != null) base.filter { it.folderName == selectedFolderChip } else base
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
        // Clean Brand Header: spacious single-line title + only 2 primary actions so title NEVER wraps
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 12.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(11.dp))
                        .background(Brush.linearGradient(listOf(SkyAccent, VioletAccent))),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.PlayArrow,
                        contentDescription = stringResource(R.string.app_name),
                        tint = Color(0xFF04131E),
                        modifier = Modifier.size(22.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.app_name),
                        style = MaterialTheme.typography.headlineMedium,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = stringResource(R.string.library_header_stats, uiState.videos.size, uiState.songs.size),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Box {
                    IconButton(onClick = { showSortMenu = true }) {
                        Icon(Icons.AutoMirrored.Filled.Sort, contentDescription = stringResource(R.string.cd_sort_videos))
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
                    Icon(Icons.Default.Refresh, contentDescription = stringResource(R.string.cd_rescan_media))
                }
            }
        }

        // Compact single-line pill Search Bar with 1-tap Clear button
        OutlinedTextField(
            value = uiState.searchQuery,
            onValueChange = onSearchChanged,
            placeholder = {
                Text(
                    text = stringResource(R.string.search_videos_placeholder),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = stringResource(R.string.cd_search)) },
            trailingIcon = {
                if (uiState.searchQuery.isNotEmpty()) {
                    IconButton(onClick = { onSearchChanged("") }) {
                        Icon(Icons.Default.Close, contentDescription = stringResource(R.string.action_clear))
                    }
                }
            },
            shape = RoundedCornerShape(16.dp),
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 8.dp)
                .testTag("videos_search_field")
        )

        // Sleek 4-pill Quick Tools bar (always visible, clearly labeled, zero header crowding)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            LibraryQuickToolPill(
                icon = if (uiState.isVideoGridMode) Icons.AutoMirrored.Filled.ViewList else Icons.Default.GridView,
                label = if (uiState.isVideoGridMode) "List" else "Grid",
                contentDescription = stringResource(R.string.cd_toggle_grid_list),
                active = uiState.isVideoGridMode,
                onClick = onToggleGridMode,
                modifier = Modifier
                    .weight(1f)
                    .testTag("video_grid_toggle_btn")
            )
            LibraryQuickToolPill(
                icon = Icons.Default.VideoLibrary,
                label = stringResource(R.string.filter_series),
                contentDescription = stringResource(R.string.cd_series_view),
                active = uiState.isSeriesGroupedView,
                onClick = onToggleSeriesGroupedView,
                modifier = Modifier
                    .weight(1f)
                    .testTag("video_series_toggle_btn")
            )
            LibraryQuickToolPill(
                icon = Icons.Default.Link,
                label = "Stream",
                contentDescription = stringResource(R.string.cd_open_stream),
                active = false,
                onClick = { showStreamDialog = true },
                modifier = Modifier
                    .weight(1f)
                    .testTag("open_stream_dialog_btn")
            )
            LibraryQuickToolPill(
                icon = Icons.Default.BarChart,
                label = "Stats",
                contentDescription = stringResource(R.string.cd_library_insights),
                active = false,
                onClick = { showInsightsDialog = true },
                modifier = Modifier
                    .weight(1f)
                    .testTag("library_insights_btn")
            )
        }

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
                        label = { Text(stringResource(R.string.filter_all)) }
                    )
                }
                if (uiState.seriesGroups.isNotEmpty()) {
                    item {
                        FilterChip(
                            selected = uiState.isSeriesGroupedView,
                            onClick = onToggleSeriesGroupedView,
                            label = { Text("${stringResource(R.string.filter_series)} (${uiState.seriesGroups.size})") },
                            modifier = Modifier.testTag("series_filter_chip")
                        )
                    }
                }
                items(SmartPlaylistKind.entries) { smartKind ->
                    FilterChip(
                        selected = false,
                        onClick = { onPlaySmartPlaylist(smartKind) },
                        leadingIcon = {
                            Icon(
                                Icons.Default.AutoAwesome,
                                contentDescription = smartKind.label,
                                modifier = Modifier.size(15.dp)
                            )
                        },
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
                title = stringResource(R.string.empty_videos_title),
                subtitle = stringResource(R.string.empty_videos_subtitle),
                primaryActionLabel = stringResource(R.string.action_rescan_library),
                onPrimaryAction = onSync,
                secondaryActionLabel = stringResource(R.string.action_open_stream),
                onSecondaryAction = { showStreamDialog = true }
            )
        } else if (uiState.isSeriesGroupedView && uiState.seriesGroups.isNotEmpty() && uiState.searchQuery.isBlank()) {
            LazyColumn(
                contentPadding = PaddingValues(bottom = 104.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.testTag("series_groups_list")
            ) {
                items(uiState.seriesGroups, key = { it.seriesTitle }, contentType = { "series_card" }) { series ->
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
                if (heroVideo != null && uiState.searchQuery.isBlank() && selectedFolderChip == null) {
                    item(span = { GridItemSpan(maxLineSpan) }, contentType = "hero") {
                        CinemaHeroBanner(
                            item = heroVideo,
                            metadataExtractor = metadataExtractor,
                            onResume = { onPlayItem(heroVideo, displayed) }
                        )
                    }
                }

                if (continueItems.isNotEmpty() && uiState.searchQuery.isBlank() && selectedFolderChip == null) {
                    item(span = { GridItemSpan(maxLineSpan) }, contentType = "continue_watching") {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = stringResource(R.string.continue_watching),
                                style = MaterialTheme.typography.titleLarge,
                                modifier = Modifier.testTag("continue_watching_section")
                            )
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                items(continueItems, key = { "cw_${it.id}" }, contentType = { "cw_card" }) { cw ->
                                    ContinueWatchingCard(
                                        item = cw,
                                        metadataExtractor = metadataExtractor,
                                        onClick = { onPlayItem(cw, displayed) }
                                    )
                                }
                            }
                            Spacer(Modifier.height(4.dp))
                            Text(
                                stringResource(R.string.all_videos),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                items(
                    items = displayed,
                    key = { it.id },
                    contentType = { if (uiState.isVideoGridMode) "video_grid" else "video_list" }
                ) { video ->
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
private fun LibraryQuickToolPill(
    icon: ImageVector,
    label: String,
    contentDescription: String,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = if (active) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = if (active) 1.dp else 0.8.dp,
            color = if (active) MaterialTheme.colorScheme.primary.copy(alpha = 0.7f) else GlassBorder
        ),
        modifier = modifier.height(36.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(15.dp)
            )
            Spacer(Modifier.width(4.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = if (active) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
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
                        Icon(
                            Icons.Default.PlayArrow,
                            contentDescription = stringResource(R.string.action_play),
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(if (item.resumePositionMs > 3000L) stringResource(R.string.action_resume) else stringResource(R.string.action_play))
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
                        Icon(
                            Icons.Default.PlayArrow,
                            contentDescription = stringResource(R.string.action_next),
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(stringResource(R.string.action_next))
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
        title = { Text(stringResource(R.string.cd_library_insights)) },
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
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_close)) }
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
                        Icon(Icons.Default.PlayArrow, contentDescription = stringResource(R.string.action_resume), tint = Color(0xFF031926))
                    }
                }
                GlassBadge(
                    text = "${stringResource(R.string.action_resume)} ${FormatUtils.formatDuration(item.resumePositionMs)}",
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
                        Icon(Icons.Default.MoreVert, contentDescription = stringResource(R.string.cd_more_options), modifier = Modifier.size(18.dp))
                    }
                    DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                        DropdownMenuItem(text = { Text(stringResource(R.string.action_play_next)) }, onClick = { menuExpanded = false; onPlayNext() })
                        DropdownMenuItem(text = { Text(stringResource(R.string.action_add_to_queue)) }, onClick = { menuExpanded = false; onAddToQueue() })
                        DropdownMenuItem(
                            text = { Text(if (item.isFavorite) stringResource(R.string.action_remove_favorite) else stringResource(R.string.action_add_favorite)) },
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
                    Icon(Icons.Default.MoreVert, contentDescription = stringResource(R.string.cd_more_options))
                }
                DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                    DropdownMenuItem(text = { Text(stringResource(R.string.action_play_next)) }, onClick = { menuExpanded = false; onPlayNext() })
                    DropdownMenuItem(text = { Text(stringResource(R.string.action_add_to_queue)) }, onClick = { menuExpanded = false; onAddToQueue() })
                    DropdownMenuItem(
                        text = { Text(if (item.isFavorite) stringResource(R.string.action_remove_favorite) else stringResource(R.string.action_add_favorite)) },
                        onClick = { menuExpanded = false; onToggleFavorite() }
                    )
                }
            }
        }
    }
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
internal fun NetworkStreamDialog(
    offlineOnly: Boolean,
    savedStreams: List<SavedStream>,
    onDismiss: () -> Unit,
    onPlayStream: (String, String?) -> Unit,
    onSaveStream: (String, String) -> Unit,
    onDeleteSavedStream: (Long) -> Unit,
    initialUrl: String = ""
) {
    var url by remember { mutableStateOf(initialUrl) }
    var title by remember { mutableStateOf("") }
    val cleartextWarning = remember(url) { CleartextHttpPolicy.warningForUrl(url) }

    androidx.compose.material3.ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(stringResource(R.string.stream_dialog_title), style = MaterialTheme.typography.titleLarge)
            if (offlineOnly) {
                Text(
                    stringResource(R.string.stream_offline_only_warning),
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium
                )
            }
            OutlinedTextField(
                value = url,
                onValueChange = { url = it },
                placeholder = { Text(stringResource(R.string.stream_url_label)) },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("stream_url_input")
            )
            if (cleartextWarning != null) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = AmberHighlight.copy(alpha = 0.14f),
                    border = BorderStroke(0.8.dp, AmberHighlight.copy(alpha = 0.6f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("cleartext_http_warning")
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.Warning, contentDescription = stringResource(R.string.cd_warning), tint = AmberHighlight, modifier = Modifier.size(18.dp))
                        Text(cleartextWarning, style = MaterialTheme.typography.labelSmall, color = AmberHighlight)
                    }
                }
            }
            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                placeholder = { Text(stringResource(R.string.stream_title_optional)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            if (url.isNotBlank()) {
                OutlinedButton(
                    onClick = { onSaveStream(url.trim(), title.trim()) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(
                        Icons.Default.BookmarkAdd,
                        contentDescription = stringResource(R.string.action_save_stream),
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.action_save_stream))
                }
            }
            if (savedStreams.isNotEmpty()) {
                Text(stringResource(R.string.saved_streams_heading), style = MaterialTheme.typography.titleMedium)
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
                                Icon(Icons.Default.Delete, contentDescription = stringResource(R.string.cd_delete_stream), modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 16.dp),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_close)) }
                Spacer(Modifier.width(8.dp))
                Button(
                    enabled = !offlineOnly && url.isNotBlank(),
                    onClick = { onPlayStream(url.trim(), title.trim().ifBlank { null }) }
                ) { Text(stringResource(R.string.action_play)) }
            }
        }
    }
}

@Composable
fun EmptyStateCard(
    title: String,
    subtitle: String,
    primaryActionLabel: String? = null,
    onPrimaryAction: (() -> Unit)? = null,
    secondaryActionLabel: String? = null,
    onSecondaryAction: (() -> Unit)? = null
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 24.dp),
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(0.8.dp, GlassBorder),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (primaryActionLabel != null && onPrimaryAction != null) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = onPrimaryAction) { Text(primaryActionLabel) }
                    if (secondaryActionLabel != null && onSecondaryAction != null) {
                        OutlinedButton(onClick = onSecondaryAction) { Text(secondaryActionLabel) }
                    }
                }
            }
        }
    }
}
