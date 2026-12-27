package com.apexmedia.player.feature.library

import android.content.Context
import android.content.Intent
import android.content.IntentSender
import android.net.Uri
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.apexmedia.player.core.common.FormatUtils
import com.apexmedia.player.core.database.PlaybackHistoryEntity
import com.apexmedia.player.core.database.SafRootEntity
import com.apexmedia.player.core.database.VaultEntryEntity
import com.apexmedia.player.core.datastore.SettingsRepository
import com.apexmedia.player.core.diagnostics.AppDiagnosticsLog
import com.apexmedia.player.core.model.AppLanguage
import com.apexmedia.player.core.model.AppSettings
import com.apexmedia.player.core.model.AudioOutputRoute
import com.apexmedia.player.core.model.BackBehaviorMode
import com.apexmedia.player.core.model.DecoderMode
import com.apexmedia.player.core.model.DeviceDspProfile
import com.apexmedia.player.core.model.FolderNode
import com.apexmedia.player.core.model.GestureHudConfig
import com.apexmedia.player.core.model.LibraryInsights
import com.apexmedia.player.core.model.MediaItem
import com.apexmedia.player.core.model.MediaType
import com.apexmedia.player.core.model.NetworkShare
import com.apexmedia.player.core.model.Playlist
import com.apexmedia.player.core.model.SavedStream
import com.apexmedia.player.core.model.SeriesGroup
import com.apexmedia.player.core.model.SmartPlaylistKind
import com.apexmedia.player.core.model.SortOrder
import com.apexmedia.player.core.model.ThemePreset
import com.apexmedia.player.core.model.UpdateChannel
import com.apexmedia.player.core.security.VaultAuthHelper
import com.apexmedia.player.core.security.VaultLockoutStatus
import com.apexmedia.player.core.storage.BackupRestoreManager
import com.apexmedia.player.core.storage.FileOperationResult
import com.apexmedia.player.core.storage.MetadataEditRequest
import com.apexmedia.player.core.storage.OfflineMetadataEditor
import com.apexmedia.player.data.repository.AlbumSummary
import com.apexmedia.player.data.repository.ArtistSummary
import com.apexmedia.player.data.repository.GenreSummary
import com.apexmedia.player.data.repository.MediaLibraryRepository
import com.apexmedia.player.data.repository.SyncReport
import com.apexmedia.player.engine.network.LanMediaClient
import com.apexmedia.player.engine.network.RemoteBrowseEntry
import com.apexmedia.player.engine.network.WifiDropServer
import com.apexmedia.player.engine.network.WifiDropState
import com.apexmedia.player.engine.playback.PlaybackController
import com.apexmedia.player.engine.playback.PlaybackSnapshot
import com.apexmedia.player.engine.playback.SeriesGrouper
import com.apexmedia.player.engine.updater.AvailableRelease
import com.apexmedia.player.engine.updater.GitHubSelfUpdater
import com.apexmedia.player.engine.updater.SelfUpdateState
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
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
    data class LaunchApkInstallIntent(val intent: Intent) : LibraryEffect()
    data class RequestBackupPassphrase(val uri: Uri) : LibraryEffect()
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
    val seriesGroups: List<SeriesGroup> = emptyList(),
    val isSeriesGroupedView: Boolean = false,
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
    val savedStreams: List<SavedStream> = emptyList(),
    val isVideoGridMode: Boolean = true,
    val libraryInsights: LibraryInsights = LibraryInsights(),
    val isVaultUnlocked: Boolean = false,
    val vaultLockoutStatus: VaultLockoutStatus = VaultLockoutStatus(),
    val vaultEntries: List<VaultEntryEntity> = emptyList(),
    val deviceDspProfiles: List<DeviceDspProfile> = emptyList(),
    val networkShares: List<NetworkShare> = emptyList(),
    val activeNetworkShare: NetworkShare? = null,
    val remoteBrowseEntries: List<RemoteBrowseEntry> = emptyList(),
    val isBrowsingLan: Boolean = false,
    val wifiDropState: WifiDropState = WifiDropState(),
    val selfUpdateState: SelfUpdateState = SelfUpdateState.Idle,
    val thumbnailCacheBytes: Long = 0L,
    val thumbnailCacheFiles: Int = 0,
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
    val playbackController: PlaybackController,
    private val backupRestoreManager: BackupRestoreManager,
    private val offlineMetadataEditor: OfflineMetadataEditor,
    private val wifiDropServer: WifiDropServer,
    private val selfUpdater: GitHubSelfUpdater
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
    private val _isSeriesGroupedView = MutableStateFlow(false)
    private val _activeNetworkShare = MutableStateFlow<NetworkShare?>(null)
    private val _remoteBrowseEntries = MutableStateFlow<List<RemoteBrowseEntry>>(emptyList())
    private val _isBrowsingLan = MutableStateFlow(false)
    private val _vaultLockoutStatus = MutableStateFlow(VaultLockoutStatus())
    private val _thumbCacheStats = MutableStateFlow(
        playbackController.metadataExtractor.getThumbnailCacheSizeBytes() to
            playbackController.metadataExtractor.getThumbnailCacheFileCount()
    )
    @Volatile
    private var vaultUnlockedAtMs: Long = 0L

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
    private val insightsFlow = showHiddenFlow.flatMapLatest { repository.observeLibraryInsights(it) }
    private val playlistsFlow = repository.observePlaylists()
    private val historyFlow = repository.observeHistory()
    private val safRootsFlow = repository.observeSafRoots()
    private val savedStreamsFlow = repository.observeSavedStreams()
    private val vaultEntriesFlow = repository.observeVaultEntries()
    private val deviceDspProfilesFlow = repository.observeDeviceDspProfiles()
    private val networkSharesFlow = repository.observeNetworkShares()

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
        val isSeriesGroupedView: Boolean,
        val settings: AppSettings
    )

    private data class ProExtensionsState(
        val insights: LibraryInsights,
        val isVaultUnlocked: Boolean,
        val vaultLockoutStatus: VaultLockoutStatus,
        val vaultEntries: List<VaultEntryEntity>,
        val deviceDspProfiles: List<DeviceDspProfile>,
        val networkShares: List<NetworkShare>,
        val activeNetworkShare: NetworkShare?,
        val remoteBrowseEntries: List<RemoteBrowseEntry>,
        val isBrowsingLan: Boolean,
        val wifiDropState: WifiDropState,
        val selfUpdateState: SelfUpdateState,
        val thumbCacheStats: Pair<Long, Int>
    )

    private val coreMetaFlow = combine(
        combine(_searchQuery, _sortOrder, _musicTab, _browserFilter, _activeFolderPath) { q, sort, tab, filter, folder ->
            listOf(q, sort, tab, filter, folder)
        },
        combine(_selectedIds, _isSyncing, _lastSyncReport, _isVideoGridMode, _isSeriesGroupedView) { sel, sync, report, grid, series ->
            listOf(sel, sync, report, grid, series)
        },
        settingsFlow
    ) { first, second, settings ->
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
            isSeriesGroupedView = second[4] as Boolean,
            settings = settings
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

    private val proExtensionsFlow = combine(
        combine(insightsFlow, repository.isVaultUnlocked, vaultEntriesFlow, deviceDspProfilesFlow, networkSharesFlow) { ins, unl, ve, dsp, shares ->
            listOf(ins, unl, ve, dsp, shares)
        },
        combine(_activeNetworkShare, _remoteBrowseEntries, _isBrowsingLan, wifiDropServer.state, selfUpdater.state) { activeShare, remote, browsing, wifi, upd ->
            listOf(activeShare, remote, browsing, wifi, upd)
        },
        combine(_vaultLockoutStatus, _thumbCacheStats) { lock, cache -> lock to cache }
    ) { p1, p2, p3 ->
        @Suppress("UNCHECKED_CAST")
        ProExtensionsState(
            insights = p1[0] as LibraryInsights,
            isVaultUnlocked = p1[1] as Boolean,
            vaultLockoutStatus = p3.first,
            vaultEntries = p1[2] as List<VaultEntryEntity>,
            deviceDspProfiles = p1[3] as List<DeviceDspProfile>,
            networkShares = p1[4] as List<NetworkShare>,
            activeNetworkShare = p2[0] as NetworkShare?,
            remoteBrowseEntries = p2[1] as List<RemoteBrowseEntry>,
            isBrowsingLan = p2[2] as Boolean,
            wifiDropState = p2[3] as WifiDropState,
            selfUpdateState = p2[4] as SelfUpdateState,
            thumbCacheStats = p3.second
        )
    }

    val uiState: StateFlow<LibraryUiState> = combine(coreMetaFlow, mediaListsFlow, proExtensionsFlow) { meta, lists, pro ->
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
        val sortedVideos = MediaLibraryRepository.sortMedia(rawVideos, meta.sortOrder)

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
            videos = sortedVideos,
            seriesGroups = SeriesGrouper.groupVideosIntoSeries(sortedVideos),
            isSeriesGroupedView = meta.isSeriesGroupedView,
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
            savedStreams = g3[4] as List<SavedStream>,
            isVideoGridMode = meta.isVideoGridMode,
            libraryInsights = pro.insights,
            isVaultUnlocked = pro.isVaultUnlocked,
            vaultLockoutStatus = pro.vaultLockoutStatus,
            vaultEntries = pro.vaultEntries,
            deviceDspProfiles = pro.deviceDspProfiles,
            networkShares = pro.networkShares,
            activeNetworkShare = pro.activeNetworkShare,
            remoteBrowseEntries = pro.remoteBrowseEntries,
            isBrowsingLan = pro.isBrowsingLan,
            wifiDropState = pro.wifiDropState,
            selfUpdateState = pro.selfUpdateState,
            thumbnailCacheBytes = pro.thumbCacheStats.first,
            thumbnailCacheFiles = pro.thumbCacheStats.second,
            settings = meta.settings
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), LibraryUiState())

    fun toggleVideoGridMode() {
        _isVideoGridMode.update { !it }
    }

    fun toggleSeriesGroupedView() {
        _isSeriesGroupedView.update { !it }
    }

    fun playSmartPlaylist(kind: SmartPlaylistKind) {
        viewModelScope.launch {
            val includeHidden = settingsFlow.value.showHiddenFiles
            val tracks = repository.observeSmartPlaylist(kind, includeHidden).first()
            if (tracks.isEmpty()) {
                _effects.emit(LibraryEffect.ShowMessage("No media matches \"${kind.label}\" yet."))
                return@launch
            }
            playbackController.playQueue(tracks, 0)
            val isVideo = tracks.first().mediaType == MediaType.VIDEO
            _effects.emit(if (isVideo) LibraryEffect.OpenVideoPlayer else LibraryEffect.OpenAudioPlayer)
        }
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

    // Private Media Vault (Hardened PBKDF2-HMAC-SHA256 + Lockout + Auto-Lock Timer)
    fun setVaultUnlocked(unlocked: Boolean) {
        repository.setVaultUnlocked(unlocked)
        if (unlocked) {
            vaultUnlockedAtMs = System.currentTimeMillis()
            _vaultLockoutStatus.value = VaultLockoutStatus()
        } else {
            vaultUnlockedAtMs = 0L
        }
        viewModelScope.launch {
            _effects.emit(
                LibraryEffect.ShowMessage(if (unlocked) "Private Vault unlocked for this session" else "Private Vault locked")
            )
        }
    }

    fun checkVaultAutoLock(forceLockIfImmediate: Boolean = false) {
        if (!repository.isVaultUnlocked.value) return
        val autoLockMin = settingsFlow.value.vaultAutoLockMinutes
        val shouldLock = (forceLockIfImmediate && autoLockMin == 0) ||
            VaultAuthHelper.isAutoLockExpired(vaultUnlockedAtMs, autoLockMin)
        if (shouldLock) {
            repository.setVaultUnlocked(false)
            vaultUnlockedAtMs = 0L
        }
    }

    fun lockTargetInVault(targetPath: String, isFolder: Boolean, label: String) {
        viewModelScope.launch {
            repository.lockInVault(targetPath, isFolder, label)
            _effects.emit(LibraryEffect.ShowMessage("Locked \"$label\" in Private Vault"))
        }
    }

    fun removeTargetFromVault(targetPath: String) {
        viewModelScope.launch {
            repository.removeFromVault(targetPath)
            _effects.emit(LibraryEffect.ShowMessage("Removed from Private Vault"))
        }
    }

    fun setVaultPin(pin: String) {
        if (pin.trim().length < 4) return
        viewModelScope.launch {
            settingsRepository.updateVaultPinHash(VaultAuthHelper.hashPin(pin))
            _vaultLockoutStatus.value = VaultLockoutStatus()
            _effects.emit(LibraryEffect.ShowMessage("Vault PIN protected with salted PBKDF2-HMAC-SHA256"))
        }
    }

    fun verifyVaultPin(candidatePin: String): Boolean {
        val now = System.currentTimeMillis()
        val lockout = _vaultLockoutStatus.value
        if (lockout.isLockedOut(now)) {
            return false
        }
        val storedHash = settingsFlow.value.vaultPinHash
        val ok = VaultAuthHelper.verifyPin(candidatePin, storedHash)
        if (ok) {
            _vaultLockoutStatus.value = VaultLockoutStatus()
            vaultUnlockedAtMs = now
            repository.setVaultUnlocked(true)
            // Transparently upgrade legacy v2.0.0 hash to per-user random salt PBKDF2
            if (VaultAuthHelper.needsHashUpgrade(storedHash)) {
                viewModelScope.launch {
                    settingsRepository.updateVaultPinHash(VaultAuthHelper.hashPin(candidatePin))
                }
            }
        } else {
            _vaultLockoutStatus.value = VaultAuthHelper.nextLockoutStatus(lockout, now)
        }
        return ok
    }

    // Offline Metadata & Cover Art Editor
    fun saveOfflineMetadata(
        item: MediaItem,
        title: String,
        artist: String,
        album: String,
        genre: String,
        year: Int,
        pickedArtworkUri: Uri? = null,
        customLyricsText: String? = null
    ) {
        viewModelScope.launch {
            val res = offlineMetadataEditor.applyEdits(
                item,
                MetadataEditRequest(
                    mediaId = item.id,
                    title = title,
                    artist = artist,
                    album = album,
                    genre = genre,
                    year = year,
                    pickedArtworkUri = pickedArtworkUri,
                    customLyricsText = customLyricsText
                )
            )
            if (res.success) {
                playbackController.refreshCurrentItemMetadata(item.id)
            }
            _effects.emit(LibraryEffect.ShowMessage(res.message))
        }
    }

    fun loadCustomLyricsText(mediaId: String): String =
        offlineMetadataEditor.getCustomLyrics(mediaId).orEmpty()

    // Per-Device DSP Profiles
    fun saveCurrentDspForRoute(route: AudioOutputRoute) {
        playbackController.saveCurrentDspForOutputRoute(route)
        viewModelScope.launch {
            _effects.emit(LibraryEffect.ShowMessage("Saved DSP profile for ${route.name}"))
        }
    }

    fun deleteDspProfileForRoute(route: AudioOutputRoute) {
        playbackController.clearDspProfileForOutputRoute(route)
        viewModelScope.launch {
            _effects.emit(LibraryEffect.ShowMessage("Cleared DSP profile for ${route.name}"))
        }
    }

    // LAN / WebDAV Network Shares & Hardened Wi-Fi File Drop Server
    fun addNetworkShare(name: String, protocol: String, baseUrl: String, username: String) {
        if (baseUrl.isBlank()) return
        viewModelScope.launch {
            repository.saveNetworkShare(
                NetworkShare(
                    name = name.trim().ifBlank { baseUrl.substringAfter("://").substringBefore('/') },
                    protocol = protocol,
                    baseUrl = baseUrl.trim(),
                    username = username.trim()
                )
            )
            _effects.emit(LibraryEffect.ShowMessage("Saved LAN share"))
        }
    }

    fun deleteNetworkShare(id: Long) {
        viewModelScope.launch { repository.deleteNetworkShare(id) }
    }

    fun browseNetworkShare(share: NetworkShare, targetUrl: String = share.baseUrl, password: String = "") {
        viewModelScope.launch {
            _activeNetworkShare.value = share
            _isBrowsingLan.value = true
            val result = LanMediaClient.browse(
                share = share,
                targetUrl = targetUrl,
                password = password,
                offlineOnlyMode = settingsFlow.value.offlineOnlyMode
            )
            _isBrowsingLan.value = false
            result.onSuccess { entries ->
                _remoteBrowseEntries.value = entries
            }.onFailure { err ->
                _remoteBrowseEntries.value = emptyList()
                AppDiagnosticsLog.record("LanBrowser", "Failed browsing LAN share: ${err.localizedMessage}", err)
                _effects.emit(LibraryEffect.ShowMessage(err.localizedMessage ?: "Unable to browse LAN share"))
            }
        }
    }

    fun closeLanBrowser() {
        _activeNetworkShare.value = null
        _remoteBrowseEntries.value = emptyList()
    }

    fun playRemoteEntry(entry: RemoteBrowseEntry) {
        if (entry.isDirectory) {
            val active = _activeNetworkShare.value ?: return
            browseNetworkShare(active, targetUrl = entry.url)
            return
        }
        val item = LanMediaClient.toPlayableMediaItem(entry)
        playItem(item, listOf(item))
    }

    fun toggleWifiDropServer() {
        if (wifiDropServer.state.value.isRunning) {
            wifiDropServer.stop()
            viewModelScope.launch { _effects.emit(LibraryEffect.ShowMessage("Wi-Fi Drop Server stopped (0% battery drain)")) }
        } else {
            if (settingsFlow.value.offlineOnlyMode) {
                viewModelScope.launch { _effects.emit(LibraryEffect.ShowMessage("Disable Offline-only mode to use Wi-Fi Drop")) }
                return
            }
            wifiDropServer.start(autoStopMinutes = settingsFlow.value.wifiDropAutoStopMinutes)
        }
    }

    fun approveWifiUpload(uploadId: String) {
        viewModelScope.launch {
            val saved = wifiDropServer.approveUpload(uploadId)
            _effects.emit(
                LibraryEffect.ShowMessage(
                    if (saved) "File approved and saved to Downloads/ApexMedia"
                    else "Unable to save staged file"
                )
            )
            if (saved) syncLibrary()
        }
    }

    fun rejectWifiUpload(uploadId: String) {
        wifiDropServer.rejectUpload(uploadId)
        viewModelScope.launch {
            _effects.emit(LibraryEffect.ShowMessage("Incoming upload rejected and deleted"))
        }
    }

    fun cancelActiveTransfers() {
        wifiDropServer.stop()
        selfUpdater.cancelActiveDownload()
    }

    fun isUpdateDownloadActive(): Boolean = selfUpdater.isDownloadActive()

    // Full Offline JSON / AES-256-GCM Encrypted Backup & Restore (SAF)
    fun exportBackupToUri(uri: Uri, passphrase: String? = null) {
        viewModelScope.launch {
            val report = backupRestoreManager.exportToUri(uri, passphrase = passphrase)
            _effects.emit(LibraryEffect.ShowMessage(report.summary))
        }
    }

    fun restoreBackupFromUri(uri: Uri, passphrase: String? = null) {
        viewModelScope.launch {
            val report = backupRestoreManager.restoreFromUri(uri, passphrase = passphrase)
            if (report.requiresPassphrase && passphrase.isNullOrEmpty()) {
                _effects.emit(LibraryEffect.RequestBackupPassphrase(uri))
            } else {
                _effects.emit(LibraryEffect.ShowMessage(report.summary))
            }
        }
    }

    // Thumbnail Disk Cache & Local Zero-Telemetry Diagnostics Export
    fun refreshThumbnailCacheStats() {
        _thumbCacheStats.value = playbackController.metadataExtractor.getThumbnailCacheSizeBytes() to
            playbackController.metadataExtractor.getThumbnailCacheFileCount()
    }

    fun clearThumbnailCache() {
        val reclaimed = playbackController.metadataExtractor.clearThumbnailCache()
        refreshThumbnailCacheStats()
        viewModelScope.launch {
            _effects.emit(LibraryEffect.ShowMessage("Cleared thumbnail cache (${FormatUtils.formatFileSize(reclaimed)} freed)"))
        }
    }

    fun exportDiagnosticsToUri(context: Context, uri: Uri) {
        viewModelScope.launch {
            val ok = AppDiagnosticsLog.exportToUri(context, uri)
            _effects.emit(
                LibraryEffect.ShowMessage(
                    if (ok) "Exported local diagnostics report (zero telemetry)"
                    else "Unable to export diagnostics report"
                )
            )
        }
    }

    // One-Tap Hardened GitHub Releases In-App Self-Updater (Standing Dev Rule #1)
    fun checkForAppUpdate() {
        viewModelScope.launch {
            val s = settingsFlow.value
            selfUpdater.checkForUpdate(
                repoSlug = s.githubUpdateRepo,
                offlineOnlyMode = s.offlineOnlyMode,
                channel = s.updateChannel
            )
        }
    }

    fun downloadAndInstallUpdate(release: AvailableRelease, allowRollback: Boolean = false) {
        viewModelScope.launch {
            val apk = selfUpdater.downloadAndVerifyUpdate(release, allowRollback = allowRollback)
            if (apk != null) {
                val intent = selfUpdater.buildInstallIntent(apk)
                _effects.emit(LibraryEffect.LaunchApkInstallIntent(intent))
            }
        }
    }

    fun launchReadyUpdateInstall(apkFile: java.io.File) {
        viewModelScope.launch {
            _effects.emit(LibraryEffect.LaunchApkInstallIntent(selfUpdater.buildInstallIntent(apkFile)))
        }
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
            val tracks = repository.observePlaylistTracks(playlistId).first()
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
    fun setThemePreset(preset: ThemePreset) = viewModelScope.launch { settingsRepository.updateThemePreset(preset) }
    fun setGlassOpacity(opacity: Float) = viewModelScope.launch { settingsRepository.updateGlassOpacity(opacity) }
    fun setCompactDensity(compact: Boolean) = viewModelScope.launch { settingsRepository.updateCompactDensity(compact) }
    fun setGestureHudConfig(config: GestureHudConfig) = viewModelScope.launch { settingsRepository.updateGestureHudConfig(config) }
    fun setAutoFrameRateMatch(enabled: Boolean) = viewModelScope.launch { settingsRepository.updateAutoFrameRateMatch(enabled) }
    fun setHardwareAudioOffload(enabled: Boolean) = viewModelScope.launch { settingsRepository.updateHardwareAudioOffload(enabled) }
    fun setLowBatteryGuard(enabled: Boolean) = viewModelScope.launch { settingsRepository.updateLowBatteryGuard(enabled) }
    fun setAudiobookAutoMode(enabled: Boolean) = viewModelScope.launch { settingsRepository.updateAudiobookAutoMode(enabled) }
    fun setGithubUpdateRepo(repo: String) = viewModelScope.launch { settingsRepository.updateGithubUpdateRepo(repo) }
    fun setBackgroundPlayEnabled(enabled: Boolean) = viewModelScope.launch { settingsRepository.updateBackgroundPlayEnabled(enabled) }
    fun setBackBehaviorMode(mode: BackBehaviorMode) = viewModelScope.launch { settingsRepository.updateBackBehaviorMode(mode) }
    fun setUpdateChannel(channel: UpdateChannel) = viewModelScope.launch { settingsRepository.updateUpdateChannel(channel) }
    fun setVaultAutoLockMinutes(minutes: Int) = viewModelScope.launch { settingsRepository.updateVaultAutoLockMinutes(minutes) }
    fun setWifiDropAutoStopMinutes(minutes: Int) = viewModelScope.launch { settingsRepository.updateWifiDropAutoStopMinutes(minutes) }
    fun setAppLanguage(language: AppLanguage) = viewModelScope.launch { settingsRepository.updateAppLanguage(language) }
    fun setHasCompletedOnboarding(completed: Boolean) = viewModelScope.launch { settingsRepository.updateHasCompletedOnboarding(completed) }

    override fun onCleared() {
        wifiDropServer.stop()
        selfUpdater.cancelActiveDownload()
        super.onCleared()
    }

    companion object {
        private const val KEY_SEARCH = "library_search_query"
        private const val KEY_SORT = "library_sort_order"
        private const val KEY_MUSIC_TAB = "library_music_tab"
        private const val KEY_FOLDER = "library_active_folder"
    }
}
