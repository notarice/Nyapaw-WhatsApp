package com.notarice.nyapawwhatsapp.data

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import android.util.Log
import com.notarice.nyapawwhatsapp.core.CoreJson
import com.notarice.nyapawwhatsapp.core.NativeCore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/**
 * Coordinates the platform-specific storage pieces with the Rust core. File
 * decisions and calculations always come back from Rust; this class only does
 * the things Android's APIs require (folder enumeration and document deletion).
 */
class MediaRepository(context: Context) {
    private val appContext = context.applicationContext
    private val resolver = appContext.contentResolver
    private val accessStore = StorageAccessStore(appContext)
    private val safScanner = SafScanner(resolver)

    fun resolveAccess(): StorageAccess {
        accessStore.validSavedTreeUri()?.let { treeUri ->
            if (StorageLocations.isWhatsAppMediaTree(treeUri)) {
                return StorageAccess.Saf(treeUri)
            }
            // A grant saved by an older build for an unrelated folder is not
            // reusable; clear it so tapping Scan opens the picker again.
            accessStore.clearFolderAccess()
        }
        if (StorageLocations.usesLegacyStorage()) {
            if (accessStore.hasLegacyPermissions()) {
                // Permission can be granted from system settings without a
                // callback, so a stale denial is no longer relevant here.
                accessStore.clearLegacyDenial()
                return StorageAccess.Direct
            }
            return StorageAccess.LegacyPermission(accessStore.legacyDenial())
        }
        return StorageAccess.ModernFolder
    }

    fun hasPersistedAccess(treeUri: Uri): Boolean =
        accessStore.hasPersistedAccess(treeUri)

    fun hasLegacyPermissions(): Boolean =
        accessStore.hasLegacyPermissions()

    fun saveFolderAccess(treeUri: Uri, grantedFlags: Int): Boolean =
        accessStore.saveTreeGrant(treeUri, grantedFlags)

    fun clearFolderAccess() = accessStore.clearFolderAccess()

    fun clearLegacyDenial() = accessStore.clearLegacyDenial()

    fun recordLegacyDenial(canAskAgain: Boolean) =
        accessStore.recordLegacyDenial(canAskAgain)

    fun folderPickerInitialUri(): Uri =
        if (StorageLocations.usesLegacyStorage()) {
            StorageLocations.initialLegacySafFolder()
        } else {
            StorageLocations.initialSafFolder()
        }

    suspend fun scanDirect(): ScanSnapshot = withContext(Dispatchers.IO) {
        val roots = StorageLocations.readableDirectRoots().map { it.absolutePath }
        val snapshotJson = NativeCore.scanDirect(JSONArray(roots).toString())
        CoreJson.parseSnapshot(snapshotJson)
    }

    suspend fun scanSaf(treeUri: Uri): ScanSnapshot = withContext(Dispatchers.IO) {
        val entries = safScanner.scan(treeUri)
        val manifest = JSONArray()
        for (entry in entries) {
            val item = JSONObject()
                .put("uri", entry.uri)
                .put("name", entry.name)
                .put("relativePath", entry.relativePath)
                .put("size", entry.size)
                .put("modified", entry.modified)
            if (entry.mime != null) {
                item.put("mime", entry.mime)
            }
            manifest.put(item)
        }
        val snapshotJson = NativeCore.scanManifest(manifest.toString())
        CoreJson.parseSnapshot(snapshotJson)
    }

    /**
     * Individual selection is an in-memory O(1) operation in Rust. The UI
     * checkbox means "delete", while the core stores the inverse `keep` flag;
     * callers pass that inverted value. Kept synchronous so both sides agree
     * before the next frame is drawn.
     */
    fun setProtected(itemId: String, keep: Boolean): Boolean =
        CoreJson.parseSetProtected(NativeCore.setProtected(itemId, keep))

    /**
     * Select or unselect every file in one category group for deletion. A null
     * direction targets the whole category (Stickers and Statuses); otherwise
     * only the Sent or Received group changes. This is an in-memory batch
     * operation in Rust and returns the authoritative snapshot.
     */
    fun setGroupProtected(
        category: MediaCategory,
        direction: MediaDirection?,
        keep: Boolean,
    ): ScanSnapshot = CoreJson.parseSnapshot(
        NativeCore.setGroupProtected(
            categoryKey = category.key,
            directionKey = direction?.key ?: "all",
            keep = keep,
        ),
    )

    suspend fun getState(): ScanSnapshot = withContext(Dispatchers.IO) {
        CoreJson.parseSnapshot(NativeCore.getState())
    }

    suspend fun getCleanupPlan(): CleanupPlan = withContext(Dispatchers.IO) {
        CoreJson.parseCleanupPlan(NativeCore.getCleanupPlan())
    }

    suspend fun deleteDirectBatch(itemIds: List<String>): DirectDeleteResult =
        withContext(Dispatchers.IO) {
            CoreJson.parseDirectDeleteResult(
                NativeCore.deleteDirectBatch(JSONArray(itemIds).toString()),
            )
        }

    suspend fun markSafDeleted(itemIds: List<String>): Int = withContext(Dispatchers.IO) {
        CoreJson.parseRemovedCount(NativeCore.markSafDeleted(JSONArray(itemIds).toString()))
    }

    /**
     * Called on an IO dispatcher. The URI comes from a prior SAF scan, and the
     * Rust engine only exposes unprotected files in a cleanup plan.
     */
    fun deleteSaf(item: MediaItem): Boolean {
        if (item.source != MediaSource.SAF) {
            return false
        }
        val uri = item.uri?.let(Uri::parse) ?: return false
        return try {
            DocumentsContract.deleteDocument(resolver, uri) ||
                resolver.delete(uri, null, null) > 0
        } catch (error: SecurityException) {
            Log.w(TAG, "The folder grant no longer allows deleting ${item.id}", error)
            false
        } catch (error: Exception) {
            Log.w(TAG, "Could not delete ${item.id}", error)
            false
        }
    }

    private companion object {
        const val TAG = "MediaRepository"
    }
}
