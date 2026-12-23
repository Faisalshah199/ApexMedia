package com.apexmedia.player.core.storage

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.IntentSender
import android.net.Uri
import android.os.Build
import android.provider.DocumentsContract
import android.provider.MediaStore
import androidx.core.content.FileProvider
import androidx.documentfile.provider.DocumentFile
import com.apexmedia.player.core.model.MediaItem
import com.apexmedia.player.core.model.StorageSource
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

sealed class FileOperationResult {
    data class Success(val affectedIds: List<String>, val updatedUris: Map<String, String> = emptyMap()) : FileOperationResult()
    data class RequiresUserConfirmation(val intentSender: IntentSender, val pendingIds: List<String>) : FileOperationResult()
    data class Failure(val message: String) : FileOperationResult()
}

interface FileOperationsManager {
    suspend fun renameItem(item: MediaItem, newDisplayName: String): FileOperationResult
    suspend fun deleteItems(items: List<MediaItem>): FileOperationResult
    fun buildShareIntent(items: List<MediaItem>): Intent?
}

@Singleton
class AndroidFileOperationsManager @Inject constructor(
    @ApplicationContext private val context: Context
) : FileOperationsManager {

    override suspend fun renameItem(item: MediaItem, newDisplayName: String): FileOperationResult {
        val sanitized = newDisplayName.trim().replace('/', '_').replace('\\', '_')
        if (sanitized.isBlank()) {
            return FileOperationResult.Failure("Filename cannot be blank")
        }
        val uri = runCatching { Uri.parse(item.uri) }.getOrNull()
            ?: return FileOperationResult.Failure("Invalid media URI")

        return when (item.storageSource) {
            StorageSource.SAF_TREE -> {
                runCatching {
                    val renamedUri = DocumentsContract.renameDocument(context.contentResolver, uri, sanitized)
                        ?: run {
                            val doc = DocumentFile.fromSingleUri(context, uri)
                            if (doc != null && doc.renameTo(sanitized)) doc.uri else null
                        }
                    if (renamedUri != null) {
                        FileOperationResult.Success(
                            affectedIds = listOf(item.id),
                            updatedUris = mapOf(item.id to renamedUri.toString())
                        )
                    } else {
                        FileOperationResult.Failure("SAF provider rejected rename for ${item.displayName}")
                    }
                }.getOrElse { FileOperationResult.Failure(it.message ?: "Rename failed") }
            }

            StorageSource.MEDIA_STORE -> {
                runCatching {
                    val values = ContentValues().apply {
                        put(MediaStore.MediaColumns.DISPLAY_NAME, sanitized)
                    }
                    val updated = context.contentResolver.update(uri, values, null, null)
                    if (updated > 0) {
                        FileOperationResult.Success(
                            affectedIds = listOf(item.id),
                            updatedUris = mapOf(item.id to uri.toString())
                        )
                    } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                        val pending = MediaStore.createWriteRequest(context.contentResolver, listOf(uri))
                        FileOperationResult.RequiresUserConfirmation(pending.intentSender, listOf(item.id))
                    } else {
                        FileOperationResult.Failure("Unable to rename ${item.displayName}")
                    }
                }.getOrElse { err ->
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                        runCatching {
                            val pending = MediaStore.createWriteRequest(context.contentResolver, listOf(uri))
                            FileOperationResult.RequiresUserConfirmation(pending.intentSender, listOf(item.id))
                        }.getOrElse { FileOperationResult.Failure(err.message ?: "Rename denied") }
                    } else {
                        FileOperationResult.Failure(err.message ?: "Rename denied")
                    }
                }
            }

            StorageSource.EXTERNAL_INTENT -> {
                if (uri.scheme == "file" && uri.path != null) {
                    val sourceFile = File(uri.path!!)
                    val targetFile = File(sourceFile.parentFile, sanitized)
                    if (sourceFile.renameTo(targetFile)) {
                        FileOperationResult.Success(
                            affectedIds = listOf(item.id),
                            updatedUris = mapOf(item.id to Uri.fromFile(targetFile).toString())
                        )
                    } else {
                        FileOperationResult.Failure("Filesystem rename failed")
                    }
                } else {
                    FileOperationResult.Failure("External URI cannot be renamed")
                }
            }

            StorageSource.NETWORK_STREAM -> FileOperationResult.Failure("Network streams cannot be renamed")
        }
    }

    override suspend fun deleteItems(items: List<MediaItem>): FileOperationResult {
        if (items.isEmpty()) return FileOperationResult.Success(emptyList())

        val mediaStoreItems = items.filter { it.storageSource == StorageSource.MEDIA_STORE }
        if (mediaStoreItems.isNotEmpty() && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val uris = mediaStoreItems.mapNotNull { runCatching { Uri.parse(it.uri) }.getOrNull() }
            if (uris.isNotEmpty()) {
                return runCatching {
                    val pending = MediaStore.createDeleteRequest(context.contentResolver, uris)
                    FileOperationResult.RequiresUserConfirmation(
                        intentSender = pending.intentSender,
                        pendingIds = mediaStoreItems.map { it.id }
                    )
                }.getOrElse { FileOperationResult.Failure(it.message ?: "Delete request failed") }
            }
        }

        val deletedIds = ArrayList<String>()
        val errors = ArrayList<String>()
        for (item in items) {
            val uri = runCatching { Uri.parse(item.uri) }.getOrNull()
            if (uri == null) {
                errors.add("Invalid URI: ${item.displayName}")
                continue
            }
            val ok = when (item.storageSource) {
                StorageSource.SAF_TREE -> runCatching {
                    DocumentsContract.deleteDocument(context.contentResolver, uri)
                }.getOrElse {
                    DocumentFile.fromSingleUri(context, uri)?.delete() == true
                }
                StorageSource.MEDIA_STORE -> runCatching {
                    context.contentResolver.delete(uri, null, null) > 0
                }.getOrDefault(false)
                StorageSource.EXTERNAL_INTENT -> {
                    if (uri.scheme == "file" && uri.path != null) File(uri.path!!).delete() else false
                }
                StorageSource.NETWORK_STREAM -> false
            }
            if (ok) deletedIds.add(item.id) else errors.add(item.displayName)
        }

        return if (errors.isEmpty()) {
            FileOperationResult.Success(deletedIds)
        } else if (deletedIds.isNotEmpty()) {
            FileOperationResult.Success(deletedIds)
        } else {
            FileOperationResult.Failure("Could not delete: ${errors.joinToString()}")
        }
    }

    override fun buildShareIntent(items: List<MediaItem>): Intent? {
        val shareUris = items.mapNotNull { item ->
            val uri = runCatching { Uri.parse(item.uri) }.getOrNull() ?: return@mapNotNull null
            if (uri.scheme == "file" && uri.path != null) {
                runCatching {
                    FileProvider.getUriForFile(
                        context,
                        "${context.packageName}.fileprovider",
                        File(uri.path!!)
                    )
                }.getOrNull()
            } else if (uri.scheme == "content") {
                uri
            } else {
                null
            }
        }
        if (shareUris.isEmpty()) return null

        return if (shareUris.size == 1) {
            Intent(Intent.ACTION_SEND).apply {
                type = items.first().mimeType.ifBlank { "*/*" }
                putExtra(Intent.EXTRA_STREAM, shareUris.first())
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        } else {
            Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                type = "*/*"
                putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(shareUris))
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        }
    }
}
