package com.apexmedia.player.feature.library

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.apexmedia.player.core.common.FormatUtils
import com.apexmedia.player.core.model.MediaItem
import com.apexmedia.player.core.model.MediaType
import com.apexmedia.player.core.model.Playlist
import com.apexmedia.player.core.model.SortOrder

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
    modifier: Modifier = Modifier
) {
    var showSortMenu by remember { mutableStateOf(false) }
    var showStreamDialog by remember { mutableStateOf(false) }
    val displayed = if (uiState.searchQuery.isNotBlank()) {
        uiState.searchResults.filter { it.mediaType == MediaType.VIDEO }
    } else {
        uiState.videos
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
            .testTag("videos_screen")
    ) {
        // Header + Search + Stream + Sort + Sync
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 12.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("Videos", style = MaterialTheme.typography.headlineMedium)
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = { showStreamDialog = true },
                    modifier = Modifier.testTag("open_stream_dialog_btn")
                ) {
                    Icon(Icons.Default.Link, contentDescription = "Open Network Stream")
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
            placeholder = { Text("Instant search videos, folders, codecs...") },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 10.dp)
                .testTag("videos_search_field")
        )

        if (uiState.isSyncing) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp))
        }

        if (displayed.isEmpty()) {
            EmptyStateCard(
                title = "No local videos indexed yet",
                subtitle = "Grant media permission, add an external folder via SAF in Folders tab, or open an HLS/DASH/RTSP stream URL."
            )
        } else {
            val columns = if (isExpanded) GridCells.Adaptive(260.dp) else GridCells.Fixed(1)
            LazyVerticalGrid(
                columns = columns,
                contentPadding = PaddingValues(bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(displayed, key = { it.id }) { video ->
                    VideoItemCard(
                        item = video,
                        onClick = { onPlayItem(video, displayed) },
                        onPlayNext = { onPlayNext(video) },
                        onAddToQueue = { onAddToQueue(video) },
                        onToggleFavorite = { onToggleFavorite(video.id) }
                    )
                }
            }
        }
    }

    if (showStreamDialog) {
        NetworkStreamDialog(
            offlineOnly = uiState.settings.offlineOnlyMode,
            onDismiss = { showStreamDialog = false },
            onPlayStream = { url, title ->
                showStreamDialog = false
                onOpenNetworkStream(url, title)
            }
        )
    }
}

@Composable
private fun VideoItemCard(
    item: MediaItem,
    onClick: () -> Unit,
    onPlayNext: () -> Unit,
    onAddToQueue: () -> Unit,
    onToggleFavorite: () -> Unit
) {
    var menuExpanded by remember { mutableStateOf(false) }
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("video_card_${item.id}"),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(width = 96.dp, height = 58.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Default.Movie, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    val res = FormatUtils.formatResolution(item.width, item.height)
                    if (res.isNotEmpty()) {
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer,
                            shape = RoundedCornerShape(4.dp),
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(4.dp)
                        ) {
                            Text(res, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp))
                        }
                    }
                    if (item.durationMs > 0L) {
                        Surface(
                            color = MaterialTheme.colorScheme.background.copy(alpha = 0.85f),
                            shape = RoundedCornerShape(4.dp),
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(4.dp)
                        ) {
                            Text(
                                FormatUtils.formatDuration(item.durationMs),
                                style = MaterialTheme.typography.labelSmall,
                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                            )
                        }
                    }
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(item.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        "${item.folderName} • ${FormatUtils.formatFileSize(item.sizeBytes)}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (item.resumePositionMs > 3000L && item.durationMs > 0L) {
                        Spacer(Modifier.height(6.dp))
                        LinearProgressIndicator(
                            progress = { (item.resumePositionMs.toFloat() / item.durationMs.toFloat()).coerceIn(0f, 1f) },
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
    modifier: Modifier = Modifier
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
            Text("Music", style = MaterialTheme.typography.headlineMedium)
            if (uiState.musicTab == MusicTab.PLAYLISTS) {
                IconButton(onClick = { showCreatePlaylist = true }) {
                    Icon(Icons.Default.Add, contentDescription = "Create Playlist")
                }
            }
        }

        OutlinedTextField(
            value = uiState.searchQuery,
            onValueChange = onSearchChanged,
            placeholder = { Text("Search songs, albums, artists, genres...") },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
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
                    onPlay = { onPlayItem(it, uiState.songs) },
                    onPlayNext = onPlayNext,
                    onAddToQueue = onAddToQueue,
                    onToggleFavorite = onToggleFavorite,
                    onAddToPlaylist = { playlistTargetTrack = it }
                )

                MusicTab.ALBUMS -> LazyColumn(
                    contentPadding = PaddingValues(bottom = 96.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(uiState.albums, key = { it.album }) { album ->
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    val tracks = uiState.songs.filter { it.album == album.album }
                                    tracks.firstOrNull()?.let { onPlayItem(it, tracks) }
                                }
                        ) {
                            Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Album, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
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
                    contentPadding = PaddingValues(bottom = 96.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(uiState.artists, key = { it.artist }) { artist ->
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    val tracks = uiState.songs.filter { it.artist == artist.artist }
                                    tracks.firstOrNull()?.let { onPlayItem(it, tracks) }
                                }
                        ) {
                            Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Person, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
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
                    contentPadding = PaddingValues(bottom = 96.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(uiState.genres, key = { it.genre }) { genre ->
                        Card(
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
                    onPlay = { onPlayItem(it, uiState.favorites) },
                    onPlayNext = onPlayNext,
                    onAddToQueue = onAddToQueue,
                    onToggleFavorite = onToggleFavorite,
                    onAddToPlaylist = { playlistTargetTrack = it }
                )

                MusicTab.RECENT -> AudioTrackList(
                    tracks = uiState.recentlyPlayed,
                    onPlay = { onPlayItem(it, uiState.recentlyPlayed) },
                    onPlayNext = onPlayNext,
                    onAddToQueue = onAddToQueue,
                    onToggleFavorite = onToggleFavorite,
                    onAddToPlaylist = { playlistTargetTrack = it }
                )

                MusicTab.MOST_PLAYED -> AudioTrackList(
                    tracks = uiState.mostPlayed,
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
    onPlay: (MediaItem) -> Unit,
    onPlayNext: (MediaItem) -> Unit,
    onAddToQueue: (MediaItem) -> Unit,
    onToggleFavorite: (String) -> Unit,
    onAddToPlaylist: (MediaItem) -> Unit
) {
    if (tracks.isEmpty()) {
        EmptyStateCard(
            title = "No audio tracks found",
            subtitle = "Supports FLAC, ALAC, WAV, OGG, Opus, AAC, and MP3 with gapless playback and ReplayGain."
        )
        return
    }
    LazyColumn(
        contentPadding = PaddingValues(bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        items(tracks, key = { it.id }) { track ->
            var menu by remember { mutableStateOf(false) }
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onPlay(track) }
                    .testTag("audio_card_${track.id}"),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Default.MusicNote, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(track.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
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
        contentPadding = PaddingValues(bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        items(playlists, key = { it.id }) { pl ->
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onPlay(pl.id) }
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.AutoMirrored.Filled.QueueMusic, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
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
    onDismiss: () -> Unit,
    onPlayStream: (String, String?) -> Unit
) {
    var url by remember { mutableStateOf("") }
    var title by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Open Network Stream") },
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
                    label = { Text("Optional Title") },
                    singleLine = true
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = !offlineOnly && url.isNotBlank(),
                onClick = { onPlayStream(url.trim(), title.trim().ifBlank { null }) }
            ) { Text("Play") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
fun EmptyStateCard(title: String, subtitle: String) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
