package com.apexmedia.player.feature.browser

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DriveFileRenameOutline
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Lan
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.Wifi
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.apexmedia.player.R
import com.apexmedia.player.core.common.FormatUtils
import com.apexmedia.player.core.model.MediaItem
import com.apexmedia.player.core.model.MediaType
import com.apexmedia.player.core.model.NetworkShare
import com.apexmedia.player.core.security.VaultAuthHelper
import com.apexmedia.player.engine.network.CleartextHttpPolicy
import com.apexmedia.player.engine.network.RemoteBrowseEntry
import com.apexmedia.player.engine.network.WifiDropState
import com.apexmedia.player.feature.library.BrowserFilter
import com.apexmedia.player.feature.library.EmptyStateCard
import com.apexmedia.player.feature.library.LibraryUiState
import com.apexmedia.player.ui.components.SimpleQrCodeCanvas
import com.apexmedia.player.ui.theme.AmberHighlight
import com.apexmedia.player.ui.theme.EmeraldSuccess
import com.apexmedia.player.ui.theme.SkyAccent

enum class BrowserMode {
    LOCAL,
    VAULT,
    LAN,
    WIFI_DROP
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FileBrowserScreen(
    uiState: LibraryUiState,
    onPickSafFolder: () -> Unit,
    onOpenFolder: (String?) -> Unit,
    onFilterSelected: (BrowserFilter) -> Unit,
    onToggleHiddenFiles: (Boolean) -> Unit,
    onToggleSelection: (String) -> Unit,
    onClearSelection: () -> Unit,
    onPlayItem: (MediaItem, List<MediaItem>) -> Unit,
    onRenameItem: (MediaItem, String) -> Unit,
    onDeleteItems: (List<MediaItem>) -> Unit,
    onShareItems: (List<MediaItem>) -> Unit,
    modifier: Modifier = Modifier,
    initialMode: BrowserMode = BrowserMode.LOCAL,
    onLockInVault: (String, Boolean, String) -> Unit = { _, _, _ -> },
    onRemoveFromVault: (String) -> Unit = {},
    onSetVaultUnlocked: (Boolean) -> Unit = {},
    onSetVaultPin: (String) -> Unit = {},
    onVerifyVaultPin: (String) -> Boolean = { false },
    onAddNetworkShare: (String, String, String, String) -> Unit = { _, _, _, _ -> },
    onDeleteNetworkShare: (Long) -> Unit = {},
    onBrowseNetworkShare: (NetworkShare, String, String) -> Unit = { _, _, _ -> },
    onCloseLanBrowser: () -> Unit = {},
    onPlayRemoteEntry: (RemoteBrowseEntry) -> Unit = {},
    onToggleWifiDrop: () -> Unit = {},
    onApproveWifiUpload: (String) -> Unit = {},
    onRejectWifiUpload: (String) -> Unit = {}
) {
    val context = LocalContext.current
    var browserMode by remember { mutableStateOf(initialMode) }
    var confirmDeleteItems by remember { mutableStateOf<List<MediaItem>?>(null) }
    var renameTarget by remember { mutableStateOf<MediaItem?>(null) }
    var showPinDialog by remember { mutableStateOf(false) }
    var showAddShareDialog by remember { mutableStateOf(false) }
    var pinError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(initialMode) {
        browserMode = initialMode
    }

    val activeFolder = uiState.activeFolderPath
    val selectedItems = uiState.folderItems.filter { it.id in uiState.selectedIds }

    // Hierarchical Back inside Folders tab: close dialogs/selection/subfolder before letting root handle Quit
    val hasLocalBackTarget = confirmDeleteItems != null ||
        renameTarget != null ||
        showPinDialog ||
        showAddShareDialog ||
        (browserMode == BrowserMode.LOCAL && (uiState.isSelectionMode || activeFolder != null)) ||
        (browserMode == BrowserMode.LAN && uiState.activeNetworkShare != null)

    BackHandler(enabled = hasLocalBackTarget) {
        when {
            confirmDeleteItems != null -> confirmDeleteItems = null
            renameTarget != null -> renameTarget = null
            showPinDialog -> showPinDialog = false
            showAddShareDialog -> showAddShareDialog = false
            browserMode == BrowserMode.LOCAL && uiState.isSelectionMode -> onClearSelection()
            browserMode == BrowserMode.LOCAL && activeFolder != null -> onOpenFolder(null)
            browserMode == BrowserMode.LAN && uiState.activeNetworkShare != null -> onCloseLanBrowser()
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
            .testTag("file_browser_screen")
    ) {
        // Header or Batch Selection Action Bar
        if (uiState.isSelectionMode && browserMode == BrowserMode.LOCAL) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onClearSelection) {
                        Icon(Icons.Default.Close, contentDescription = stringResource(R.string.action_clear))
                    }
                    Text("${selectedItems.size} selected", style = MaterialTheme.typography.titleLarge)
                }
                Row {
                    if (selectedItems.size == 1) {
                        IconButton(onClick = { renameTarget = selectedItems.first() }) {
                            Icon(Icons.Default.DriveFileRenameOutline, contentDescription = stringResource(R.string.action_rename))
                        }
                    }
                    IconButton(onClick = {
                        selectedItems.forEach { onLockInVault(it.id, false, it.title) }
                        onClearSelection()
                    }) {
                        Icon(Icons.Default.Lock, contentDescription = stringResource(R.string.browser_vault_title), tint = AmberHighlight)
                    }
                    IconButton(onClick = { onShareItems(selectedItems) }) {
                        Icon(Icons.Default.Share, contentDescription = stringResource(R.string.action_share))
                    }
                    IconButton(onClick = { confirmDeleteItems = selectedItems }) {
                        Icon(Icons.Default.Delete, contentDescription = stringResource(R.string.action_delete), tint = MaterialTheme.colorScheme.error)
                    }
                }
            }
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    if (browserMode == BrowserMode.LOCAL && activeFolder != null) {
                        IconButton(onClick = { onOpenFolder(null) }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.cd_back))
                        }
                    } else if (browserMode == BrowserMode.LAN && uiState.activeNetworkShare != null) {
                        IconButton(onClick = onCloseLanBrowser) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.cd_back))
                        }
                    }
                    Text(
                        text = when {
                            browserMode == BrowserMode.LOCAL -> activeFolder?.substringAfterLast('/')?.ifBlank { activeFolder }
                                ?: stringResource(R.string.browser_folders_title)
                            browserMode == BrowserMode.VAULT -> stringResource(R.string.browser_vault_title)
                            browserMode == BrowserMode.LAN -> uiState.activeNetworkShare?.name ?: stringResource(R.string.browser_lan_title)
                            else -> stringResource(R.string.browser_wifi_title)
                        },
                        style = MaterialTheme.typography.headlineMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Row {
                    if (browserMode == BrowserMode.LOCAL) {
                        IconButton(
                            onClick = { onToggleHiddenFiles(!uiState.settings.showHiddenFiles) },
                            modifier = Modifier.testTag("toggle_hidden_files_btn")
                        ) {
                            Icon(
                                imageVector = if (uiState.settings.showHiddenFiles) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                                contentDescription = "Toggle Hidden Files"
                            )
                        }
                        IconButton(
                            onClick = onPickSafFolder,
                            modifier = Modifier.testTag("add_saf_folder_btn")
                        ) {
                            Icon(Icons.Default.CreateNewFolder, contentDescription = "Add SAF Folder")
                        }
                    } else if (browserMode == BrowserMode.LAN) {
                        IconButton(
                            onClick = { showAddShareDialog = true },
                            modifier = Modifier.testTag("add_lan_share_btn")
                        ) {
                            Icon(Icons.Default.Add, contentDescription = "Add LAN Share")
                        }
                    }
                }
            }
        }

        // Top Mode Strip: Local | Vault | LAN/NAS | Wi-Fi Drop
        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 8.dp)
        ) {
            BrowserMode.entries.forEach { mode ->
                val labelRes = when (mode) {
                    BrowserMode.LOCAL -> R.string.browser_mode_local
                    BrowserMode.VAULT -> R.string.browser_mode_vault
                    BrowserMode.LAN -> R.string.browser_mode_lan
                    BrowserMode.WIFI_DROP -> R.string.browser_mode_wifi
                }
                FilterChip(
                    selected = browserMode == mode,
                    onClick = { browserMode = mode },
                    label = { Text(stringResource(labelRes), maxLines = 1) },
                    modifier = Modifier.testTag("browser_mode_${mode.name}")
                )
            }
        }

        when (browserMode) {
            BrowserMode.LOCAL -> {
                if (activeFolder != null) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(bottom = 10.dp)
                    ) {
                        BrowserFilter.entries.forEach { filter ->
                            FilterChip(
                                selected = uiState.browserFilter == filter,
                                onClick = { onFilterSelected(filter) },
                                label = { Text(filter.label) }
                            )
                        }
                    }
                }

                if (activeFolder == null) {
                    if (uiState.folders.isEmpty()) {
                        EmptyStateCard(
                            title = "No media folders discovered",
                            subtitle = "Mount SD card / USB / external folders via Android SAF.",
                            primaryActionLabel = "Add SAF Folder",
                            onPrimaryAction = onPickSafFolder
                        )
                    } else {
                        LazyColumn(
                            contentPadding = PaddingValues(bottom = 96.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(uiState.folders, key = { it.path }) { folder ->
                                Card(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .combinedClickable(onClick = { onOpenFolder(folder.path) })
                                        .testTag("folder_node_${folder.name}"),
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(14.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            Icons.Default.Folder,
                                            contentDescription = stringResource(R.string.cd_folder_icon),
                                            tint = MaterialTheme.colorScheme.tertiary
                                        )
                                        Spacer(Modifier.width(12.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(folder.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text(
                                                "${folder.videoCount} videos • ${folder.audioCount} audio • ${FormatUtils.formatFileSize(folder.totalSizeBytes)}",
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            Text(
                                                folder.path,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        IconButton(
                                            onClick = { onLockInVault(folder.path, true, folder.name) },
                                            modifier = Modifier.testTag("vault_lock_folder_${folder.name}")
                                        ) {
                                            Icon(Icons.Default.Lock, contentDescription = "Lock Folder in Vault", tint = AmberHighlight)
                                        }
                                    }
                                }
                            }
                        }
                    }
                } else {
                    if (uiState.folderItems.isEmpty()) {
                        EmptyStateCard("Empty folder", "No media files match the active filter.")
                    } else {
                        LazyColumn(
                            contentPadding = PaddingValues(bottom = 96.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(uiState.folderItems, key = { it.id }) { item ->
                                val isSelected = item.id in uiState.selectedIds
                                Card(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .combinedClickable(
                                            onClick = {
                                                if (uiState.isSelectionMode) onToggleSelection(item.id)
                                                else onPlayItem(item, uiState.folderItems)
                                            },
                                            onLongClick = { onToggleSelection(item.id) }
                                        ),
                                    colors = CardDefaults.cardColors(
                                        containerColor = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface
                                    )
                                ) {
                                    Row(
                                        modifier = Modifier.padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            imageVector = when {
                                                isSelected -> Icons.Default.CheckCircle
                                                item.mediaType == MediaType.VIDEO -> Icons.Default.Movie
                                                else -> Icons.Default.MusicNote
                                            },
                                            contentDescription = when {
                                                isSelected -> stringResource(R.string.cd_selected_icon)
                                                item.mediaType == MediaType.VIDEO -> stringResource(R.string.cd_video_icon)
                                                else -> stringResource(R.string.cd_audio_icon)
                                            },
                                            tint = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Spacer(Modifier.width(12.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(item.displayName, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text(
                                                "${FormatUtils.formatDuration(item.durationMs)} • ${FormatUtils.formatFileSize(item.sizeBytes)} • ${item.storageSource.name}",
                                                style = MaterialTheme.typography.bodyMedium,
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

            BrowserMode.VAULT -> {
                PrivateVaultPane(
                    isUnlocked = uiState.isVaultUnlocked,
                    hasPin = !uiState.settings.vaultPinHash.isNullOrBlank(),
                    autoLockMinutes = uiState.settings.vaultAutoLockMinutes,
                    entries = uiState.vaultEntries,
                    onRequestUnlock = {
                        VaultAuthHelper.authenticateWithBiometric(
                            context = context,
                            onSuccess = { onSetVaultUnlocked(true) },
                            onFallbackToPin = {
                                pinError = null
                                showPinDialog = true
                            },
                            onError = { msg ->
                                pinError = msg
                                showPinDialog = true
                            }
                        )
                    },
                    onLockNow = { onSetVaultUnlocked(false) },
                    onConfigurePin = {
                        pinError = null
                        showPinDialog = true
                    },
                    onRemoveEntry = onRemoveFromVault
                )
            }

            BrowserMode.LAN -> {
                LanNetworkBrowserPane(
                    shares = uiState.networkShares,
                    activeShare = uiState.activeNetworkShare,
                    entries = uiState.remoteBrowseEntries,
                    isLoading = uiState.isBrowsingLan,
                    offlineOnly = uiState.settings.offlineOnlyMode,
                    onAddShare = { showAddShareDialog = true },
                    onOpenShare = { share -> onBrowseNetworkShare(share, share.baseUrl, "") },
                    onDeleteShare = onDeleteNetworkShare,
                    onPlayEntry = onPlayRemoteEntry
                )
            }

            BrowserMode.WIFI_DROP -> {
                WifiDropPane(
                    state = uiState.wifiDropState,
                    offlineOnly = uiState.settings.offlineOnlyMode,
                    onToggle = onToggleWifiDrop,
                    onApproveUpload = onApproveWifiUpload,
                    onRejectUpload = onRejectWifiUpload
                )
            }
        }
    }

    // SAF / Scoped Storage Batch Delete Confirmation Dialog
    confirmDeleteItems?.let { itemsToDelete ->
        AlertDialog(
            onDismissRequest = { confirmDeleteItems = null },
            title = { Text("Confirm Delete") },
            text = {
                Text(
                    "Permanently delete ${itemsToDelete.size} selected file(s)? " +
                        "Android SAF / MediaStore system confirmation will be requested if required."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    onDeleteItems(itemsToDelete)
                    confirmDeleteItems = null
                }) { Text(stringResource(R.string.action_delete), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { confirmDeleteItems = null }) { Text(stringResource(R.string.action_cancel)) }
            }
        )
    }

    // Rename Dialog
    renameTarget?.let { target ->
        var newName by remember(target.id) { mutableStateOf(target.displayName) }
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            title = { Text("Rename File") },
            text = {
                OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    label = { Text("New Filename") },
                    singleLine = true
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    if (newName.isNotBlank()) onRenameItem(target, newName.trim())
                    renameTarget = null
                }) { Text(stringResource(R.string.action_rename)) }
            },
            dismissButton = {
                TextButton(onClick = { renameTarget = null }) { Text(stringResource(R.string.action_cancel)) }
            }
        )
    }

    // Hardened Vault PIN Setup / Unlock Dialog (PBKDF2-HMAC-SHA256 + Wrong-Attempt Lockout)
    if (showPinDialog) {
        val hasExistingPin = !uiState.settings.vaultPinHash.isNullOrBlank()
        var pinInput by remember { mutableStateOf("") }
        val lockout = uiState.vaultLockoutStatus
        val remainingLockSec = ((lockout.remainingLockoutMs() + 999L) / 1000L).toInt()
        val isLockedOut = remainingLockSec > 0
        val lockoutMsg = if (isLockedOut) stringResource(R.string.vault_lockout_message, remainingLockSec) else null

        AlertDialog(
            onDismissRequest = { showPinDialog = false },
            title = { Text(if (hasExistingPin && !uiState.isVaultUnlocked) "Enter Vault PIN" else "Set Private Vault PIN") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = pinInput,
                        onValueChange = { pinInput = it.filter(Char::isDigit).take(8) },
                        label = { Text("4–8 Digit PIN") },
                        enabled = !isLockedOut,
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.testTag("vault_pin_input")
                    )
                    (lockoutMsg ?: pinError)?.let {
                        Text(
                            it,
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.testTag("vault_pin_error")
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = !isLockedOut,
                    onClick = {
                        if (pinInput.length < 4) {
                            pinError = "Enter at least 4 digits"
                            return@TextButton
                        }
                        if (hasExistingPin && !uiState.isVaultUnlocked) {
                            if (onVerifyVaultPin(pinInput)) {
                                showPinDialog = false
                                pinError = null
                            } else {
                                pinError = "Incorrect PIN (attempts tracked for security)"
                            }
                        } else {
                            onSetVaultPin(pinInput)
                            onSetVaultUnlocked(true)
                            showPinDialog = false
                            pinError = null
                        }
                    }
                ) { Text(if (hasExistingPin && !uiState.isVaultUnlocked) stringResource(R.string.action_unlock) else "Save PIN") }
            },
            dismissButton = {
                TextButton(onClick = { showPinDialog = false }) { Text(stringResource(R.string.action_cancel)) }
            }
        )
    }

    // Add LAN / WebDAV Share Dialog with Cleartext HTTP Warning
    if (showAddShareDialog) {
        var name by remember { mutableStateOf("") }
        var baseUrl by remember { mutableStateOf("https://192.168.1.") }
        var protocol by remember { mutableStateOf("WEBDAV") }
        var username by remember { mutableStateOf("") }
        val httpWarning = remember(baseUrl) { CleartextHttpPolicy.warningForUrl(baseUrl) }
        AlertDialog(
            onDismissRequest = { showAddShareDialog = false },
            title = { Text("Add LAN / NAS Share") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = protocol == "WEBDAV", onClick = { protocol = "WEBDAV" }, label = { Text("WebDAV") })
                        FilterChip(selected = protocol == "HTTP_INDEX", onClick = { protocol = "HTTP_INDEX" }, label = { Text("HTTP Index") })
                    }
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Share Name (e.g. Home NAS)") }, singleLine = true)
                    OutlinedTextField(value = baseUrl, onValueChange = { baseUrl = it }, label = { Text("Base URL (https:// or http:// LAN)") }, singleLine = true)
                    if (httpWarning != null) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = AmberHighlight.copy(alpha = 0.14f),
                            border = BorderStroke(0.8.dp, AmberHighlight.copy(alpha = 0.6f))
                        ) {
                            Row(
                                modifier = Modifier.padding(8.dp),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Default.Warning, contentDescription = stringResource(R.string.cd_warning), tint = AmberHighlight, modifier = Modifier.size(16.dp))
                                Text(httpWarning, style = MaterialTheme.typography.labelSmall, color = AmberHighlight)
                            }
                        }
                    }
                    OutlinedTextField(value = username, onValueChange = { username = it }, label = { Text("Username (optional)") }, singleLine = true)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    if (baseUrl.isNotBlank()) {
                        onAddNetworkShare(name, protocol, baseUrl, username)
                        showAddShareDialog = false
                    }
                }) { Text(stringResource(R.string.action_save)) }
            },
            dismissButton = {
                TextButton(onClick = { showAddShareDialog = false }) { Text(stringResource(R.string.action_cancel)) }
            }
        )
    }
}

@Composable
private fun PrivateVaultPane(
    isUnlocked: Boolean,
    hasPin: Boolean,
    autoLockMinutes: Int,
    entries: List<com.apexmedia.player.core.database.VaultEntryEntity>,
    onRequestUnlock: () -> Unit,
    onLockNow: () -> Unit,
    onConfigurePin: () -> Unit,
    onRemoveEntry: (String) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .testTag("private_vault_pane"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Icon(
                        imageVector = if (isUnlocked) Icons.Default.LockOpen else Icons.Default.Lock,
                        contentDescription = stringResource(R.string.cd_vault_status),
                        tint = if (isUnlocked) EmeraldSuccess else AmberHighlight
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            if (isUnlocked) "Vault Unlocked (Hidden Media Visible)" else "Vault Locked (${entries.size} Protected)",
                            style = MaterialTheme.typography.titleMedium
                        )
                        val autoLockLabel = if (autoLockMinutes == 0) "Locks immediately on app leave" else "Auto-locks after ${autoLockMinutes}m"
                        Text(
                            "Salted PBKDF2-HMAC-SHA256 + Biometrics • $autoLockLabel.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (isUnlocked) {
                        Button(onClick = onLockNow) { Text("Lock Vault Now") }
                    } else {
                        Button(onClick = onRequestUnlock, modifier = Modifier.testTag("vault_unlock_btn")) {
                            Text("Unlock (Biometric / PIN)")
                        }
                    }
                    OutlinedButton(onClick = onConfigurePin) {
                        Text(if (hasPin) "Change PIN" else "Set PIN")
                    }
                }
            }
        }

        if (isUnlocked) {
            if (entries.isEmpty()) {
                EmptyStateCard(
                    title = "Vault is empty",
                    subtitle = "Tap the Lock icon on any folder in Local view (or long-press files) to hide them inside the Private Vault."
                )
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(bottom = 96.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(entries, key = { it.targetPath }) { entry ->
                        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(entry.label, style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        "${if (entry.isFolder) "Folder" else "File"} • ${entry.targetPath}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                TextButton(onClick = { onRemoveEntry(entry.targetPath) }) {
                                    Text("Unhide")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LanNetworkBrowserPane(
    shares: List<NetworkShare>,
    activeShare: NetworkShare?,
    entries: List<RemoteBrowseEntry>,
    isLoading: Boolean,
    offlineOnly: Boolean,
    onAddShare: () -> Unit,
    onOpenShare: (NetworkShare) -> Unit,
    onDeleteShare: (Long) -> Unit,
    onPlayEntry: (RemoteBrowseEntry) -> Unit
) {
    Column(modifier = Modifier.fillMaxSize().testTag("lan_browser_pane")) {
        if (offlineOnly) {
            EmptyStateCard(
                title = "Offline-Only Mode Active",
                subtitle = "Disable Strict Offline-Only Mode in Settings to browse local LAN / NAS WebDAV shares."
            )
            return
        }
        if (isLoading) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp))
        }
        if (activeShare == null) {
            if (shares.isEmpty()) {
                EmptyStateCard(
                    title = "No LAN / NAS Shares Configured",
                    subtitle = "Connect a local WebDAV or HTTP media share from your PC, router, or NAS.",
                    primaryActionLabel = "Add LAN / WebDAV Share",
                    onPrimaryAction = onAddShare
                )
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(bottom = 96.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(shares, key = { it.id }) { share ->
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .combinedClickable(onClick = { onOpenShare(share) }),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Default.Lan, contentDescription = stringResource(R.string.cd_lan_share), tint = SkyAccent)
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(share.name, style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        "${share.protocol} • ${share.baseUrl}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                IconButton(onClick = { onDeleteShare(share.id) }) {
                                    Icon(Icons.Default.Delete, contentDescription = stringResource(R.string.action_delete))
                                }
                            }
                        }
                    }
                }
            }
        } else {
            if (entries.isEmpty() && !isLoading) {
                EmptyStateCard("No media found", "No folders or playable media files were returned by ${activeShare.baseUrl}.")
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(bottom = 96.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(entries, key = { it.url }) { entry ->
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .combinedClickable(onClick = { onPlayEntry(entry) }),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                        ) {
                            Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = when {
                                        entry.isDirectory -> Icons.Default.Folder
                                        entry.mediaType == MediaType.AUDIO -> Icons.Default.MusicNote
                                        else -> Icons.Default.Movie
                                    },
                                    contentDescription = when {
                                        entry.isDirectory -> stringResource(R.string.cd_folder_icon)
                                        entry.mediaType == MediaType.AUDIO -> stringResource(R.string.cd_audio_icon)
                                        else -> stringResource(R.string.cd_video_icon)
                                    },
                                    tint = if (entry.isDirectory) AmberHighlight else SkyAccent
                                )
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(entry.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    if (!entry.isDirectory && entry.sizeBytes > 0L) {
                                        Text(
                                            FormatUtils.formatFileSize(entry.sizeBytes),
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
    }
}

@Composable
private fun WifiDropPane(
    state: WifiDropState,
    offlineOnly: Boolean,
    onToggle: () -> Unit,
    onApproveUpload: (String) -> Unit,
    onRejectUpload: (String) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 96.dp)
            .testTag("wifi_drop_pane"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Icon(
                        Icons.Default.Wifi,
                        contentDescription = stringResource(R.string.cd_wifi_drop),
                        tint = if (state.isRunning) EmeraldSuccess else SkyAccent
                    )
                    Column {
                        Text(stringResource(R.string.browser_wifi_title), style = MaterialTheme.typography.titleLarge)
                        Text(
                            "Pairing-code protected local upload server with manual per-file approval & inactivity auto-stop.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                if (state.isRunning && state.url != null) {
                    val qrPayload = state.pairingUrl ?: state.url
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        SimpleQrCodeCanvas(
                            content = qrPayload,
                            contentDescription = stringResource(R.string.cd_qr_code),
                            modifier = Modifier.testTag("wifi_drop_qr_code")
                        )
                        Text(
                            stringResource(R.string.wifi_qr_caption),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Text(state.url, style = MaterialTheme.typography.titleMedium, color = EmeraldSuccess)

                    state.pairingCode?.let { code ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = SkyAccent.copy(alpha = 0.14f),
                            border = BorderStroke(1.dp, SkyAccent.copy(alpha = 0.5f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("wifi_drop_pairing_code")
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(stringResource(R.string.wifi_pairing_code_label), style = MaterialTheme.typography.labelSmall, color = SkyAccent)
                                Text(
                                    text = code.chunked(3).joinToString(" "),
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 24.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = SkyAccent
                                )
                            }
                        }
                    }

                    if (state.autoStopRemainingSec > 0) {
                        val mins = state.autoStopRemainingSec / 60
                        val secs = state.autoStopRemainingSec % 60
                        val timerLabel = "%d:%02d".format(mins, secs)
                        Text(
                            stringResource(R.string.wifi_auto_stop_remaining, timerLabel),
                            style = MaterialTheme.typography.labelMedium,
                            color = AmberHighlight,
                            modifier = Modifier.testTag("wifi_drop_auto_stop_timer")
                        )
                    }

                    Text(
                        "Approved files this session: ${state.receivedCount}" +
                            (state.lastReceivedFile?.let { " • Last: $it" } ?: ""),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                state.error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium) }
                Button(
                    onClick = onToggle,
                    enabled = !offlineOnly || state.isRunning,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("wifi_drop_toggle_btn")
                ) {
                    Text(
                        if (state.isRunning) stringResource(R.string.wifi_stop_server)
                        else stringResource(R.string.wifi_start_server)
                    )
                }
            }
        }

        // Per-file Incoming Upload Approval Queue
        if (state.pendingUploads.isNotEmpty()) {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, AmberHighlight.copy(alpha = 0.6f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("wifi_drop_pending_queue")
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        stringResource(R.string.wifi_pending_uploads_title, state.pendingUploads.size),
                        style = MaterialTheme.typography.titleMedium,
                        color = AmberHighlight
                    )
                    Text(
                        stringResource(R.string.wifi_pending_uploads_hint),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    state.pendingUploads.forEach { upload ->
                        HorizontalDivider()
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(upload.fileName, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                "${FormatUtils.formatFileSize(upload.sizeBytes)} • from ${upload.senderIp}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = { onApproveUpload(upload.id) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("wifi_approve_${upload.id}")
                                ) { Text(stringResource(R.string.action_approve)) }
                                OutlinedButton(
                                    onClick = { onRejectUpload(upload.id) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("wifi_reject_${upload.id}")
                                ) { Text(stringResource(R.string.action_reject)) }
                            }
                        }
                    }
                }
            }
        }
    }
}
