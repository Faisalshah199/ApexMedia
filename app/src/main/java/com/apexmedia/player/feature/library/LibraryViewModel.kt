package com.apexmedia.player.feature.library

import android.content.Intent
import android.content.IntentSender
import android.net.Uri
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.apexmedia.player.core.database.PlaybackHistoryEntity
import com.apexmedia.player.core.database.SafRootEntity
import com.apexmedia.player.core.datastore.SettingsRepository
import com.apexmedia.player.core.model.AppSettings
import com.apexmedia.player.core.model.DecoderMode
import com.apexmedia.player.core.model.FolderNode
import com.apexmedia.player.core.model.MediaItem
import com.apexmedia.player.core.model.MediaType
import com.apexmedia.player.core.model.Playlist
import com.apexmedia.player.core.model.SortOrder
import com.apexmedia.player.core.storage.FileOperationResult
import com.apexmedia.player.data.repository.AlbumSummary
import com.apexmedia.player.data.repository.ArtistSummary
import com.apexmedia.player.data.repository.GenreSummary
import com.apexmedia.player.data.repository.MediaLibraryRepository
import com.apexmedia.player.data.repository.SyncReport
import com.apexmedia.player.engine.playback.PlaybackController
import com.apexmedia.player.engine.playback.PlaybackSnapshot
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class MusicTab(val label: String) {
    SONGS("Songs"),
    ALBUMS("Albums"),
    ARTISTS("Artists"),
    GENRES("Genres"),
    PLAYLISTS("Playlists"),
    FAVORITES("Favorites"),
    RECENT("Recent"),
    MOST_PLAYED("Most Played")
}

enum class BrowserFilter(val label: String) {
    ALL("All"),
    VIDEO("Videos"),
    AUDIO("Audio")
}

sealed class LibraryEffect {
    data class ShowMessage(val message: String) : LibraryEffect()
    data class RequestSystemConfirmation(val intentSender: IntentSender, val pendingDeleteIds: List<String>) : LibraryEffect()
    data class LaunchShareIntent(val intent: Intent) : LibraryEffect()
    data object OpenVideoPlayer : LibraryEffect()
    data object OpenAudioPlayer : LibraryEffect()
}

data class LibraryUiState(
    val isSyncing: Boolean = false,
    val lastSyncReport: SyncReport? = null,
    val searchQuery: String = "",
    val sortOrder: SortOrder = SortOrder.NAME_ASC,
    val musicTab: MusicTab = MusicTab.SONGS,
    val browserFilter: BrowserFilter = BrowserFilter.ALL,
    val activeFolderPath: String? = null,
    val selectedIds: Set<String> = emptySet(),
    val videos: List<MediaItem> = emptyList(),
    val songs: List<MediaItem> = emptyList(),
    val albums: List<AlbumSummary> = emptyList(),
    val artists: List<ArtistSummary> = emptyList(),
    val genres: List<GenreSummary> = emptyList(),
    val folders: List<FolderNode> = emptyList(),
    val folderItems: List<MediaItem> = emptyList(),
    val playlists: List<Playlist> = emptyList(),
    val favorites: List<MediaItem> = emptyList(),
    val recentlyPlayed: List<MediaItem> = emptyList(),
    val mostPlayed: List<MediaItem> = emptyList(),
    val searchResults: List<MediaItem> = emptyList(),
    val history: List<PlaybackHistoryEntity> = emptyList(),
    val safRoots: List<SafRootEntity> = emptyList(),
    val savedStreams: List<com.apexmedia.player.core.model.SavedStream> = emptyList(),
    val isVideoGridMode: Boolean = true,
    val settings: AppSettings = AppSettings()
) {
    val isSelectionMode: Boolean
        get() = selectedIds.isNotEmpty()

    val continueWatching: List<MediaItem>
        get() = videos.filter { it.resumePositionMs > 3000L && !it.isCompleted }
            .sortedByDescending { it.lastPlayedAtMs }
            .take(10)
}

@HiltViewModel
class LibraryViewModel @Inject constructor(
    private val savedStateHandle: SavedStateHandle,
    private val repository: MediaLibraryRepository,
    private val settingsRepository: SettingsRepository,
    val playbackController: PlaybackController
) : ViewModel() {

    private val _searchQuery = MutableStateFlow(savedStateHandle.get<String>(KEY_SEARCH) ?: "")
    private val _sortOrder = MutableStateFlow(
        savedStateHandle.get<String>(KEY_SORT)?.let { runCatching { SortOrder.valueOf(it) }.getOrNull() }
            ?: SortOrder.NAME_ASC
    )
    private val _musicTab = MutableStateFlow(
        savedStateHandle.get<String>(KEY_MUSIC_TAB)?.let { runCatching { MusicTab.valueOf(it) }.getOrNull() }
            ?: MusicTab.SONGS
    )
    private val _browserFilter = MutableStateFlow(BrowserFilter.ALL)
    private val _activeFolderPath = MutableStateFlow(savedStateHandle.get<String>(KEY_FOLDER))
    private val _selectedIds = MutableStateFlow<Set<String>>(emptySet())
    private val _isSyncing = MutableStateFlow(false)
    private val _lastSyncReport = MutableStateFlow<SyncReport?>(null)
    private val _isVideoGridMode = MutableStateFlow(true)

    private val _effects = MutableSharedFlow<LibraryEffect>()
    val effects: SharedFlow<LibraryEffect> = _effects.asSharedFlow()

    val playbackState: StateFlow<PlaybackSnapshot> = playbackController.state

    private val settingsFlow: StateFlow<AppSettings> = settingsRepository.settings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), AppSettings())

    private val showHiddenFlow = settingsFlow
        .map { it.showHiddenFiles }
        .distinctUntilChanged()

    private val videosFlow = showHiddenFlow.flatMapLatest { repository.observeVideos(it) }
    private val songsFlow = showHiddenFlow.flatMapLatest { repository.observeAudio(it) }
    private val albumsFlow = showHiddenFlow.flatMapLatest { repository.observeAlbums(it) }
    private val artistsFlow = showHiddenFlow.flatMapLatest { repository.observeArtists(it) }
    private val genresFlow = showHiddenFlow.flatMapLatest { repository.observeGenres(it) }
    private val foldersFlow = showHiddenFlow.flatMapLatest { repository.observeFolders(it) }
    private val favoritesFlow = showHiddenFlow.flatMapLatest { repository.observeFavorites(it) }
    private val recentFlow = showHiddenFlow.flatMapLatest { repository.observeRecentlyPlayed(it) }
    private val mostPlayedFlow = showHiddenFlow.flatMapLatest { repository.observeMostPlayed(it) }
    private val playlistsFlow = repository.observePlaylists()
    private val historyFlow = repository.observeHistory()
    private val safRootsFlow = repository.observeSafRoots()
    private val savedStreamsFlow = repository.observeSavedStreams()

    private val folderItemsFlow = combine(_activeFolderPath, showHiddenFlow) { path, hidden ->
        path to hidden
    }.flatMapLatest { (path, hidden) ->
        if (path == null) MutableStateFlow(emptyList()) else repository.observeByFolder(path, hidden)
    }

    private val searchResultsFlow = combine(_searchQuery, showHiddenFlow) { q, hidden ->
        q to hidden
    }.flatMapLatest { (q, hidden) ->
        if (q.isBlank()) MutableStateFlow(emptyList()) else repository.search(q, hidden)
    }

    private data class CoreMeta(
        val searchQuery: String,
        val sortOrder: SortOrder,
        val musicTab: MusicTab,
        val browserFilter: BrowserFilter,
        val activeFolderPath: String?,
        val selectedIds: Set<String>,
        val isSyncing: Boolean,
        val lastSyncReport: SyncReport?,
        val isVideoGridMode: Boolean,
        val settings: AppSettings
    )

    private val coreMetaFlow = combine(
        combine(_searchQuery, _sortOrder, _musicTab, _browserFilter, _activeFolderPath) { q, sort, tab, filter, folder ->
            listOf(q, sort, tab, filter, folder)
        },
        combine(_selectedIds, _isSyncing, _lastSyncReport, _isVideoGridMode, settingsFlow) { sel, sync, report, grid, settings ->
            listOf(sel, sync, report, grid, settings)
        }
    ) { first, second ->
        @Suppress("UNCHECKED_CAST")
        CoreMeta(
            searchQuery = first[0] as String,
            sortOrder = first[1] as SortOrder,
            musicTab = first[2] as MusicTab,
            browserFilter = first[3] as BrowserFilter,
            activeFolderPath = first[4] as String?,
            selectedIds = second[0] as Set<String>,
            isSyncing = second[1] as Boolean,
            lastSyncReport = second[2] as SyncReport?,
            isVideoGridMode = second[3] as Boolean,
            settings = second[4] as AppSettings
        )
    }

    private val mediaListsFlow = combine(
        combine(videosFlow, songsFlow, albumsFlow, artistsFlow, genresFlow) { v, s, al, ar, g ->
            listOf(v, s, al, ar, g)
        },
        combine(foldersFlow, folderItemsFlow, playlistsFlow, favoritesFlow, recentFlow) { f, fi, pl, fav, rec ->
            listOf(f, fi, pl, fav, rec)
        },
        combine(mostPlayedFlow, searchResultsFlow, historyFlow, safRootsFlow, savedStreamsFlow) { mp, sr, hist, roots, streams ->
            listOf(mp, sr, hist, roots, streams)
        }
    ) { g1, g2, g3 ->
        Triple(g1, g2, g3)
    }

    val uiState: StateFlow<LibraryUiState> = combine(coreMetaFlow, mediaListsFlow) { meta, lists ->
        val (g1, g2, g3) = lists
        @Suppress("UNCHECKED_CAST")
        val rawVideos = g1[0] as List<MediaItem>
        @Suppress("UNCHECKED_CAST")
        val rawSongs = g1[1] as List<MediaItem>
        @Suppress("UNCHECKED_CAST")
        val rawFolderItems = g2[1] as List<MediaItem>

        val filteredFolderItems = when (meta.browserFilter) {
            BrowserFilter.ALL -> rawFolderItems
            BrowserFilter.VIDEO -> rawFolderItems.filter { it.mediaType == MediaType.VIDEO }
            BrowserFilter.AUDIO -> rawFolderItems.filter { it.mediaType == MediaType.AUDIO }
        }

        @Suppress("UNCHECKED_CAST")
        LibraryUiState(
            isSyncing = meta.isSyncing,
            lastSyncReport = meta.lastSyncReport,
            searchQuery = meta.searchQuery,
            sortOrder = meta.sortOrder,
            musicTab = meta.musicTab,
            browserFilter = meta.browserFilter,
            activeFolderPath = meta.activeFolderPath,
            selectedIds = meta.selectedIds,
            videos = MediaLibraryRepository.sortMedia(rawVideos, meta.sortOrder),
            songs = MediaLibraryRepository.sortMedia(rawSongs, meta.sortOrder),
            albums = g1[2] as List<AlbumSummary>,
            artists = g1[3] as List<ArtistSummary>,
            genres = g1[4] as List<GenreSummary>,
            folders = g2[0] as List<FolderNode>,
            folderItems = MediaLibraryRepository.sortMedia(filteredFolderItems, meta.sortOrder),
            playlists = g2[2] as List<Playlist>,
            favorites = g2[3] as List<MediaItem>,
            recentlyPlayed = g2[4] as List<MediaItem>,
            mostPlayed = g3[0] as List<MediaItem>,
            searchResults = g3[1] as List<MediaItem>,
            history = g3[2] as List<PlaybackHistoryEntity>,
            safRoots = g3[3] as List<SafRootEntity>,
            savedStreams = g3[4] as List<com.apexmedia.player.core.model.SavedStream>,
            isVideoGridMode = meta.isVideoGridMode,
            settings = meta.settings
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), LibraryUiState())

    fun toggleVideoGridMode() {
        _isVideoGridMode.update { !it }
    }

    fun saveStream(url: String, title: String) {
        if (url.isBlank()) return
        viewModelScope.launch {
            repository.saveStream(url, title)
            _effects.emit(LibraryEffect.ShowMessage("Saved stream bookmark"))
        }
    }

    fun deleteSavedStream(id: Long) {
        viewModelScope.launch { repository.deleteSavedStream(id) }
    }

    fun syncLibrary() {
        if (_isSyncing.value) return
        viewModelScope.launch {
            _isSyncing.value = true
            runCatching { repository.syncAllStorage() }
                .onSuccess { report ->
                    _lastSyncReport.value = report
                    _effects.emit(
                        LibraryEffect.ShowMessage(
                            "Indexed ${report.upsertedCount} updated, ${report.unchangedCount} cached, ${report.orphansRemoved} orphans removed"
                        )
                    )
                }
                .onFailure { err ->
                    _effects.emit(LibraryEffect.ShowMessage("Sync failed: ${err.localizedMessage}"))
                }
            _isSyncing.value = false
        }
    }

    fun onSearchQueryChanged(query: String) {
        _searchQuery.value = query
        savedStateHandle[KEY_SEARCH] = query
    }

    fun onSortOrderSelected(order: SortOrder) {
        _sortOrder.value = order
        savedStateHandle[KEY_SORT] = order.name
    }

    fun onMusicTabSelected(tab: MusicTab) {
        _musicTab.value = tab
        savedStateHandle[KEY_MUSIC_TAB] = tab.name
    }

    fun onBrowserFilterSelected(filter: BrowserFilter) {
        _browserFilter.value = filter
    }

    fun openFolder(folderPath: String?) {
        _activeFolderPath.value = folderPath
        _selectedIds.value = emptySet()
        savedStateHandle[KEY_FOLDER] = folderPath
    }

    fun toggleSelection(mediaId: String) {
        _selectedIds.update { current ->
            if (mediaId in current) current - mediaId else current + mediaId
        }
    }

    fun clearSelection() {
        _selectedIds.value = emptySet()
    }

    fun playItem(item: MediaItem, contextQueue: List<MediaItem> = listOf(item)) {
        viewModelScope.launch {
            val idx = contextQueue.indexOfFirst { it.id == item.id }.takeIf { it >= 0 } ?: 0
            playbackController.playQueue(contextQueue, startIndex = idx)
            if (item.mediaType == MediaType.VIDEO) {
                _effects.emit(LibraryEffect.OpenVideoPlayer)
            } else {
                _effects.emit(LibraryEffect.OpenAudioPlayer)
            }
        }
    }

    fun playNetworkStream(url: String, title: String? = null) {
        if (url.isBlank()) return
        viewModelScope.launch {
            playbackController.playNetworkStream(url, title)
            _effects.emit(LibraryEffect.OpenVideoPlayer)
        }
    }

    fun playNext(item: MediaItem) {
        playbackController.playNext(item)
        viewModelScope.launch { _effects.emit(LibraryEffect.ShowMessage("Playing next: ${item.title}")) }
    }

    fun addToQueue(item: MediaItem) {
        playbackController.addToQueue(item)
        viewModelScope.launch { _effects.emit(LibraryEffect.ShowMessage("Added to queue: ${item.title}")) }
    }

    fun toggleFavorite(mediaId: String) {
        viewModelScope.launch { repository.toggleFavorite(mediaId) }
    }

    fun createPlaylist(name: String, trackIds: List<String> = emptyList()) {
        viewModelScope.launch {
            repository.createPlaylist(name, trackIds)
            _effects.emit(LibraryEffect.ShowMessage("Created playlist \"$name\""))
        }
    }

    fun addTrackToPlaylist(playlistId: Long, mediaId: String) {
        viewModelScope.launch {
            repository.addTrackToPlaylist(playlistId, mediaId)
            _effects.emit(LibraryEffect.ShowMessage("Added to playlist"))
        }
    }

    fun deletePlaylist(playlistId: Long) {
        viewModelScope.launch { repository.deletePlaylist(playlistId) }
    }

    fun saveCurrentQueueAsPlaylist(name: String) {
        val ids = playbackController.state.value.queue.map { it.id }
        if (ids.isEmpty()) return
        createPlaylist(name, ids)
    }

    fun playPlaylist(playlistId: Long) {
        viewModelScope.launch {
            val tracks = repository.observePlaylistTracks(playlistId).stateIn(viewModelScope).value
            if (tracks.isNotEmpty()) {
                playbackController.playQueue(tracks, 0)
                val isVideo = tracks.first().mediaType == MediaType.VIDEO
                _effects.emit(if (isVideo) LibraryEffect.OpenVideoPlayer else LibraryEffect.OpenAudioPlayer)
            }
        }
    }

    fun addSafFolder(treeUri: Uri, displayName: String) {
        viewModelScope.launch {
            _isSyncing.value = true
            val report = repository.addSafRoot(treeUri, displayName)
            _lastSyncReport.value = report
            _isSyncing.value = false
            _effects.emit(LibraryEffect.ShowMessage("Added folder \"$displayName\" (${report.upsertedCount} files indexed)"))
        }
    }

    fun removeSafFolder(treeUri: String) {
        viewModelScope.launch {
            repository.removeSafRoot(treeUri)
            _effects.emit(LibraryEffect.ShowMessage("Removed SAF folder and cleaned orphans"))
        }
    }

    fun renameSelectedItem(item: MediaItem, newName: String) {
        viewModelScope.launch {
            when (val res = repository.renameMediaItem(item, newName)) {
                is FileOperationResult.Success -> {
                    clearSelection()
                    _effects.emit(LibraryEffect.ShowMessage("Renamed to $newName"))
                }
                is FileOperationResult.RequiresUserConfirmation -> {
                    _effects.emit(LibraryEffect.RequestSystemConfirmation(res.intentSender, emptyList()))
                }
                is FileOperationResult.Failure -> {
                    _effects.emit(LibraryEffect.ShowMessage(res.message))
                }
            }
        }
    }

    fun deleteSelectedItems(items: List<MediaItem>) {
        viewModelScope.launch {
            when (val res = repository.deleteMediaItems(items)) {
                is FileOperationResult.Success -> {
                    clearSelection()
                    _effects.emit(LibraryEffect.ShowMessage("Deleted ${res.affectedIds.size} item(s)"))
                }
                is FileOperationResult.RequiresUserConfirmation -> {
                    _effects.emit(LibraryEffect.RequestSystemConfirmation(res.intentSender, res.pendingIds))
                }
                is FileOperationResult.Failure -> {
                    _effects.emit(LibraryEffect.ShowMessage(res.message))
                }
            }
        }
    }

    fun onSystemDeleteConfirmed(ids: List<String>) {
        viewModelScope.launch {
            repository.confirmDeletedIds(ids)
            clearSelection()
            _effects.emit(LibraryEffect.ShowMessage("Removed ${ids.size} item(s)"))
        }
    }

    fun shareSelectedItems(items: List<MediaItem>) {
        viewModelScope.launch {
            val intent = repository.buildShareIntent(items)
            if (intent != null) {
                _effects.emit(LibraryEffect.LaunchShareIntent(intent))
            } else {
                _effects.emit(LibraryEffect.ShowMessage("Selected items cannot be shared"))
            }
        }
    }

    fun clearHistory() {
        viewModelScope.launch {
            repository.clearHistory()
            _effects.emit(LibraryEffect.ShowMessage("Playback history cleared"))
        }
    }

    // Settings mutations
    fun setOfflineOnlyMode(enabled: Boolean) = viewModelScope.launch { settingsRepository.updateOfflineOnlyMode(enabled) }
    fun setDefaultDecoderMode(mode: DecoderMode) = viewModelScope.launch { settingsRepository.updateDefaultDecoderMode(mode) }
    fun setDoubleTapSeekSeconds(sec: Int) = viewModelScope.launch { settingsRepository.updateDoubleTapSeekSeconds(sec) }
    fun setResumeOnConnect(enabled: Boolean) = viewModelScope.launch { settingsRepository.updateResumeOnConnect(enabled) }
    fun setShowHiddenFiles(show: Boolean) = viewModelScope.launch { settingsRepository.updateShowHiddenFiles(show) }
    fun setAutoResumeVideos(enabled: Boolean) = viewModelScope.launch { settingsRepository.updateAutoResumeVideos(enabled) }
    fun setGaplessPlayback(enabled: Boolean) = viewModelScope.launch { settingsRepository.updateGaplessPlayback(enabled) }
    fun setKeepScreenOnVideo(enabled: Boolean) = viewModelScope.launch { settingsRepository.updateKeepScreenOnVideo(enabled) }

    companion object {
        private const val KEY_SEARCH = "library_search_query"
        private const val KEY_SORT = "library_sort_order"
        private const val KEY_MUSIC_TAB = "library_music_tab"
        private const val KEY_FOLDER = "library_active_folder"
    }
}
