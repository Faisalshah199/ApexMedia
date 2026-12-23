package com.apexmedia.player.feature.browser

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DriveFileRenameOutline
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.apexmedia.player.core.common.FormatUtils
import com.apexmedia.player.core.model.MediaItem
import com.apexmedia.player.core.model.MediaType
import com.apexmedia.player.feature.library.BrowserFilter
import com.apexmedia.player.feature.library.EmptyStateCard
import com.apexmedia.player.feature.library.LibraryUiState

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
    modifier: Modifier = Modifier
) {
    var confirmDeleteItems by remember { mutableStateOf<List<MediaItem>?>(null) }
    var renameTarget by remember { mutableStateOf<MediaItem?>(null) }

    val activeFolder = uiState.activeFolderPath
    val selectedItems = uiState.folderItems.filter { it.id in uiState.selectedIds }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
            .testTag("file_browser_screen")
    ) {
        // Header or Batch Selection Action Bar
        if (uiState.isSelectionMode) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onClearSelection) {
                        Icon(Icons.Default.Close, contentDescription = "Clear Selection")
                    }
                    Text("${selectedItems.size} selected", style = MaterialTheme.typography.titleLarge)
                }
                Row {
                    if (selectedItems.size == 1) {
                        IconButton(onClick = { renameTarget = selectedItems.first() }) {
                            Icon(Icons.Default.DriveFileRenameOutline, contentDescription = "Rename")
                        }
                    }
                    IconButton(onClick = { onShareItems(selectedItems) }) {
                        Icon(Icons.Default.Share, contentDescription = "Share")
                    }
                    IconButton(onClick = { confirmDeleteItems = selectedItems }) {
                        Icon(Icons.Default.Delete, contentDescription = "Delete", tint = MaterialTheme.colorScheme.error)
                    }
                }
            }
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    if (activeFolder != null) {
                        IconButton(onClick = { onOpenFolder(null) }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Up to Folders")
                        }
                    }
                    Text(
                        text = activeFolder?.substringAfterLast('/')?.ifBlank { activeFolder } ?: "Folders",
                        style = MaterialTheme.typography.headlineMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Row {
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
                }
            }
        }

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
            // Folder-first tree view
            if (uiState.folders.isEmpty()) {
                EmptyStateCard(
                    title = "No media folders discovered",
                    subtitle = "Tap the Add Folder icon to mount SD card / USB / external folders via Android SAF."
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
                                Icon(Icons.Default.Folder, contentDescription = null, tint = MaterialTheme.colorScheme.tertiary)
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
                            }
                        }
                    }
                }
            }
        } else {
            // Files inside selected folder (tap to play, long-press to batch select)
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
                                    contentDescription = null,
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
                }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { confirmDeleteItems = null }) { Text("Cancel") }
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
                }) { Text("Rename") }
            },
            dismissButton = {
                TextButton(onClick = { renameTarget = null }) { Text("Cancel") }
            }
        )
    }
}
