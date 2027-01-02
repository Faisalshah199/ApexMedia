package com.apexmedia.player.feature.library

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.apexmedia.player.R
import com.apexmedia.player.core.common.FormatUtils
import com.apexmedia.player.core.model.MediaItem
import com.apexmedia.player.core.model.MediaType
import com.apexmedia.player.core.model.Playlist
import com.apexmedia.player.engine.playback.MediaMetadataExtractor
import com.apexmedia.player.ui.components.AsyncMediaThumbnail
import com.apexmedia.player.ui.components.GlassBadge
import com.apexmedia.player.ui.theme.EmeraldSuccess
import com.apexmedia.player.ui.theme.GlassBorder
import com.apexmedia.player.ui.theme.SkyAccent
import com.apexmedia.player.ui.theme.VioletAccent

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
            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                Text(
                    text = stringResource(R.string.music_studio_title),
                    style = MaterialTheme.typography.headlineMedium,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = stringResource(R.string.music_header_stats, uiState.songs.size),
                    style = MaterialTheme.typography.labelMedium,
                    color = VioletAccent,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (uiState.songs.isNotEmpty() && uiState.musicTab == MusicTab.SONGS) {
                    GlassBadge(
                        text = stringResource(R.string.action_shuffle_all),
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
                        Icon(Icons.Default.Add, contentDescription = stringResource(R.string.cd_create_playlist))
                    }
                }
            }
        }

        OutlinedTextField(
            value = uiState.searchQuery,
            onValueChange = onSearchChanged,
            placeholder = {
                Text(
                    text = stringResource(R.string.search_music_placeholder),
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
                                    Icon(
                                        Icons.Default.Album,
                                        contentDescription = album.album,
                                        tint = SkyAccent,
                                        modifier = Modifier.size(44.dp)
                                    )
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
                                        Icon(Icons.Default.Person, contentDescription = artist.artist, tint = VioletAccent)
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
                                Icon(Icons.Default.MusicNote, contentDescription = genre.genre, tint = MaterialTheme.colorScheme.tertiary)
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
                    onDelete = onDeletePlaylist,
                    onCreateNew = { showCreatePlaylist = true }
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
            title = { Text(stringResource(R.string.playlist_new_title)) },
            text = {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(stringResource(R.string.playlist_name_label)) },
                    singleLine = true
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    if (name.isNotBlank()) onCreatePlaylist(name)
                    showCreatePlaylist = false
                }) { Text(stringResource(R.string.action_create)) }
            },
            dismissButton = {
                TextButton(onClick = { showCreatePlaylist = false }) { Text(stringResource(R.string.action_cancel)) }
            }
        )
    }

    playlistTargetTrack?.let { track ->
        AlertDialog(
            onDismissRequest = { playlistTargetTrack = null },
            title = { Text(stringResource(R.string.playlist_add_track_title, track.title)) },
            text = {
                if (uiState.playlists.isEmpty()) {
                    Text(stringResource(R.string.playlist_create_first_hint))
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
                TextButton(onClick = { playlistTargetTrack = null }) { Text(stringResource(R.string.action_close)) }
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
            title = stringResource(R.string.empty_audio_title),
            subtitle = stringResource(R.string.empty_audio_subtitle)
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
                            contentDescription = stringResource(R.string.cd_favorite),
                            tint = if (track.isFavorite) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Box {
                        IconButton(onClick = { menu = true }) {
                            Icon(Icons.Default.MoreVert, contentDescription = stringResource(R.string.cd_track_options))
                        }
                        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.action_play_next)) },
                                leadingIcon = { Icon(Icons.Default.PlayArrow, contentDescription = stringResource(R.string.action_play_next)) },
                                onClick = { menu = false; onPlayNext(track) }
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.action_add_to_queue)) },
                                leadingIcon = { Icon(Icons.AutoMirrored.Filled.QueueMusic, contentDescription = stringResource(R.string.action_add_to_queue)) },
                                onClick = { menu = false; onAddToQueue(track) }
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.action_add_to_playlist)) },
                                leadingIcon = { Icon(Icons.AutoMirrored.Filled.PlaylistAdd, contentDescription = stringResource(R.string.action_add_to_playlist)) },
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
    onDelete: (Long) -> Unit,
    onCreateNew: () -> Unit
) {
    if (playlists.isEmpty()) {
        EmptyStateCard(
            title = stringResource(R.string.empty_playlists_title),
            subtitle = stringResource(R.string.empty_playlists_subtitle),
            primaryActionLabel = stringResource(R.string.cd_create_playlist),
            onPrimaryAction = onCreateNew
        )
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
                    Icon(
                        Icons.AutoMirrored.Filled.QueueMusic,
                        contentDescription = pl.name,
                        tint = SkyAccent
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(pl.name, style = MaterialTheme.typography.titleMedium)
                        Text("${pl.trackCount} tracks", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    IconButton(onClick = { onDelete(pl.id) }) {
                        Icon(Icons.Default.Delete, contentDescription = stringResource(R.string.cd_delete_playlist))
                    }
                }
            }
        }
    }
}
