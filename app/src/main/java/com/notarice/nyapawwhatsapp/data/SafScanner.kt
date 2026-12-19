package com.notarice.nyapawwhatsapp.data

import android.content.ContentResolver
import android.database.Cursor
import android.net.Uri
import android.provider.DocumentsContract
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.util.Locale

class SafAccessLostException(cause: Throwable? = null) : Exception(cause)

class SafScanException(message: String, cause: Throwable? = null) : Exception(message, cause)

class SafInvalidFolderException : Exception()

class SafMissingMediaFolderException : Exception()

data class SafScanEntry(
    val uri: String,
    val name: String,
    val relativePath: String,
    val size: Long,
    val modified: Long,
    val mime: String?,
)

/**
 * Efficient Storage Access Framework traversal.
 *
 * Android owns the ContentResolver/SAF API, so it must enumerate documents.
 * It deliberately asks for metadata only; all allow-listing, categorisation,
 * size accumulation and protection rules still happen in the Rust core.
 */
class SafScanner(private val resolver: ContentResolver) {
    suspend fun scan(treeUri: Uri): List<SafScanEntry> = withContext(Dispatchers.IO) {
        currentCoroutineContext().ensureActive()

        if (!StorageLocations.isWhatsAppMediaTree(treeUri)) {
            throw SafInvalidFolderException()
        }
        val rootDocumentId = DocumentsContract.getTreeDocumentId(treeUri)
        val rootName = queryDisplayName(treeUri, rootDocumentId)
            ?: fallbackName(rootDocumentId)
        val rootChildren = queryChildren(treeUri, rootDocumentId, required = true)
        val lowerRootName = rootName.lowercase(Locale.ROOT)
        val childDirectoryNames = rootChildren
            .asSequence()
            .filter { it.isDirectory }
            .map { it.name.lowercase(Locale.ROOT) }
            .toSet()

        // Android/media and com.whatsapp are containers; their children lead
        // to the actual Media directory. A folder selected inside a WhatsApp
        // Media tree (Media itself or a WhatsApp * folder / .Statuses) is
        // scanned directly. The original folder name is kept in the prefix so
        // Rust can use it as the category identity.
        val mediaContainer = lowerRootName == "media" &&
            childDirectoryNames.any {
                it in WHATSAPP_PACKAGE_NAMES || it in WHATSAPP_FOLDER_NAMES
            }
        val directPrefix = when {
            mediaContainer -> null
            lowerRootName == "media" -> "Media"
            isCategoryFolderName(rootName) -> "Media/$rootName"
            else -> null
        }

        val targets = LinkedHashMap<String, ScanTarget>()
        if (directPrefix != null) {
            if (directPrefix == "Media") {
                // Media is normally the root the picker lands on. Split its
                // WhatsApp category folders into separate targets so they can
                // be enumerated in parallel instead of walking them one by one.
                addMediaCategoryTargets(
                    mediaChildren = rootChildren,
                    targets = targets,
                    fallbackDocumentId = rootDocumentId,
                    fallbackPrefix = directPrefix,
                    fallbackChildren = rootChildren,
                )
            } else {
                targets[rootDocumentId] = ScanTarget(
                    documentId = rootDocumentId,
                    prefix = directPrefix,
                    prefetchedChildren = rootChildren,
                )
            }
        } else {
            discoverMediaTargets(
                treeUri = treeUri,
                rootDocumentId = rootDocumentId,
                rootName = rootName,
                rootChildren = rootChildren,
                targets = targets,
            )
        }

        if (targets.isEmpty()) {
            throw SafMissingMediaFolderException()
        }

        // Each WhatsApp media folder has its own document subtree. Enumerate
        // those subtrees on a bounded parallel IO pool; Rust still applies the
        // final allow-list and ordering after the manifest is merged.
        val targetParallelism = minOf(
            targets.size,
            Runtime.getRuntime().availableProcessors().coerceIn(1, MAX_PARALLEL_TARGET_SCANS),
        )
        val permits = Semaphore(targetParallelism)
        coroutineScope {
            targets.values.map { target ->
                async(Dispatchers.IO) {
                    permits.withPermit {
                        val entries = ArrayList<SafScanEntry>()
                        enumerateTarget(
                            treeUri = treeUri,
                            target = target,
                            entries = entries,
                        )
                        entries
                    }
                }
            }.awaitAll().flatten()
        }
    }

    private suspend fun discoverMediaTargets(
        treeUri: Uri,
        rootDocumentId: String,
        rootName: String,
        rootChildren: List<DocumentRow>,
        targets: MutableMap<String, ScanTarget>,
    ) {
        data class Pending(
            val documentId: String,
            val pathNames: List<String>,
            val depth: Int,
            val prefetched: List<DocumentRow>?,
        )

        val queue = ArrayDeque<Pending>()
        val visited = HashSet<String>()
        queue.add(Pending(rootDocumentId, listOf(rootName), 0, rootChildren))
        visited.add(rootDocumentId)

        while (queue.isNotEmpty()) {
            currentCoroutineContext().ensureActive()
            val pending = queue.removeFirst()
            val children = pending.prefetched
                ?: queryChildren(treeUri, pending.documentId, required = true)

            for (child in children) {
                if (!child.isDirectory) {
                    continue
                }
                val lowerName = child.name.lowercase(Locale.ROOT)
                if (lowerName in BLOCKED_DIRECTORY_NAMES) {
                    continue
                }
                val parentName = pending.pathNames.lastOrNull()?.lowercase(Locale.ROOT)

                if (lowerName == "media" && parentName in WHATSAPP_FOLDER_NAMES) {
                    val mediaChildren = queryChildren(
                        treeUri,
                        child.documentId,
                        required = true,
                    )
                    addMediaCategoryTargets(
                        mediaChildren = mediaChildren,
                        targets = targets,
                        fallbackDocumentId = child.documentId,
                        fallbackPrefix = "Media",
                        fallbackChildren = mediaChildren,
                    )
                    continue
                }

                if (lowerName in DISCOVERY_DIRECTORY_NAMES && pending.depth < MAX_DISCOVERY_DEPTH) {
                    if (visited.add(child.documentId)) {
                        queue.add(
                            Pending(
                                documentId = child.documentId,
                                pathNames = pending.pathNames + child.name,
                                depth = pending.depth + 1,
                                prefetched = null,
                            ),
                        )
                    }
                }
            }
        }
    }

    /**
     * Turns the children of a WhatsApp Media folder into one target per
     * category. WhatsApp's Media folder has many independent category
     * subtrees, so splitting here lets the target pool use more than one
     * ContentResolver query at a time.
     *
     * If there are no category folders the original Media target is kept as a
     * fallback. That preserves the old result (an empty scan) instead of
     * reporting the selected Media folder as missing.
     */
    private fun addMediaCategoryTargets(
        mediaChildren: List<DocumentRow>,
        targets: MutableMap<String, ScanTarget>,
        fallbackDocumentId: String,
        fallbackPrefix: String,
        fallbackChildren: List<DocumentRow>,
    ) {
        var added = false
        for (child in mediaChildren) {
            if (!child.isDirectory || !isCategoryFolderName(child.name)) {
                continue
            }
            targets[child.documentId] = ScanTarget(
                documentId = child.documentId,
                prefix = "Media/${child.name}",
            )
            added = true
        }
        if (!added) {
            targets[fallbackDocumentId] = ScanTarget(
                documentId = fallbackDocumentId,
                prefix = fallbackPrefix,
                prefetchedChildren = fallbackChildren,
            )
        }
    }

    private suspend fun enumerateTarget(
        treeUri: Uri,
        target: ScanTarget,
        entries: MutableList<SafScanEntry>,
    ) {
        data class Pending(
            val documentId: String,
            val path: String,
            val prefetched: List<DocumentRow>?,
            val requiredContents: Boolean,
        )

        val queue = ArrayDeque<Pending>()
        queue.add(
            Pending(
                documentId = target.documentId,
                path = target.prefix,
                prefetched = target.prefetchedChildren,
                requiredContents = true,
            ),
        )
        val visited = HashSet<String>()
        visited.add(target.documentId)

        while (queue.isNotEmpty()) {
            currentCoroutineContext().ensureActive()
            val pending = queue.removeFirst()
            val children = pending.prefetched
                ?: queryChildren(
                    treeUri,
                    pending.documentId,
                    required = pending.requiredContents,
                )

            for (child in children) {
                val lowerName = child.name.lowercase(Locale.ROOT)
                if (child.isDirectory) {
                    if (lowerName in BLOCKED_DIRECTORY_NAMES) {
                        continue
                    }
                    val isStatusFolder = pending.path.equals("Media", ignoreCase = true) &&
                        lowerName == ".statuses"
                    if (child.name.startsWith(".") && !isStatusFolder) {
                        continue
                    }
                    if (visited.add(child.documentId)) {
                        val requiredChild = pathInsideCategory(pending.path) ||
                            (pending.path.equals("Media", ignoreCase = true) &&
                                isCategoryFolderName(child.name))
                        queue.add(
                            Pending(
                                documentId = child.documentId,
                                path = "${pending.path}/${child.name}",
                                prefetched = null,
                                requiredContents = requiredChild,
                            ),
                        )
                    }
                    continue
                }
                if (child.name.isEmpty() || child.name.startsWith(".")) {
                    continue
                }
                entries.add(
                    SafScanEntry(
                        uri = DocumentsContract
                            .buildDocumentUriUsingTree(treeUri, child.documentId)
                            .toString(),
                        name = child.name,
                        relativePath = "${pending.path}/${child.name}",
                        size = child.size,
                        modified = if (child.lastModified > 0) child.lastModified / 1000 else 0,
                        mime = child.mime,
                    ),
                )
            }
        }
    }

    private fun queryChildren(
        treeUri: Uri,
        parentDocumentId: String,
        required: Boolean,
    ): List<DocumentRow> {
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(
            treeUri,
            parentDocumentId,
        )
        val cursor = try {
            resolver.query(childrenUri, PROJECTION, null, null, null)
        } catch (error: SecurityException) {
            throw SafAccessLostException(error)
        } catch (error: Exception) {
            if (required) {
                throw SafScanException("Could not read folder contents.", error)
            }
            Log.w(TAG, "Skipping an unreadable folder", error)
            return emptyList()
        }
        if (cursor == null) {
            if (required) {
                throw SafScanException("The folder provider returned no contents.")
            }
            Log.w(TAG, "Skipping a folder with no readable contents")
            return emptyList()
        }

        return try {
            cursor.use { result ->
                // Resolve the projected column positions once instead of
                // searching the cursor columns for every single media row.
                val documentIdColumn = result.getColumnIndex(
                    DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                )
                val displayNameColumn = result.getColumnIndex(
                    DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                )
                val mimeColumn = result.getColumnIndex(
                    DocumentsContract.Document.COLUMN_MIME_TYPE,
                )
                val sizeColumn = result.getColumnIndex(
                    DocumentsContract.Document.COLUMN_SIZE,
                )
                val lastModifiedColumn = result.getColumnIndex(
                    DocumentsContract.Document.COLUMN_LAST_MODIFIED,
                )
                val rows = ArrayList<DocumentRow>(result.count.coerceAtLeast(0))
                while (result.moveToNext()) {
                    val documentId = result.stringOrNull(documentIdColumn) ?: continue
                    val mime = result.stringOrNull(mimeColumn)
                    rows.add(
                        DocumentRow(
                            documentId = documentId,
                            name = result.stringOrNull(displayNameColumn).orEmpty(),
                            mime = mime,
                            isDirectory = mime == DocumentsContract.Document.MIME_TYPE_DIR,
                            size = result.longOrZero(sizeColumn),
                            lastModified = result.longOrZero(lastModifiedColumn),
                        ),
                    )
                }
                rows
            }
        } catch (error: SecurityException) {
            throw SafAccessLostException(error)
        }
    }

    private fun queryDisplayName(treeUri: Uri, documentId: String): String? {
        val documentUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, documentId)
        return try {
            resolver.query(
                documentUri,
                arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME),
                null,
                null,
                null,
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    cursor.stringOrNull(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                } else {
                    null
                }
            }
        } catch (error: SecurityException) {
            throw SafAccessLostException(error)
        } catch (error: Exception) {
            Log.w(TAG, "Could not read the selected folder name", error)
            null
        }
    }

    private fun fallbackName(documentId: String): String =
        documentId.substringAfterLast('/')
            .substringAfterLast(':')
            .ifBlank { "storage" }

    private fun Cursor.stringOrNull(columnName: String): String? {
        val index = getColumnIndex(columnName)
        return stringOrNull(index)
    }

    private fun Cursor.longOrZero(columnName: String): Long {
        val index = getColumnIndex(columnName)
        return longOrZero(index)
    }

    private fun Cursor.stringOrNull(columnIndex: Int): String? =
        if (columnIndex >= 0 && !isNull(columnIndex)) getString(columnIndex) else null

    private fun Cursor.longOrZero(columnIndex: Int): Long =
        if (columnIndex >= 0 && !isNull(columnIndex)) getLong(columnIndex) else 0L

    /**
     * Mirrors the Rust recognition rule for folder selection and for deciding
     * which unreadable folders must fail the scan instead of looking empty.
     * Rust remains the authority for the final classification.
     */
    private fun isCategoryFolderName(name: String): Boolean {
        val lower = name.lowercase(Locale.ROOT)
        if (lower == ".statuses") return true
        if (lower == "whatsapp business") return false
        if (!lower.startsWith("whatsapp ")) return false
        return lower.removePrefix("whatsapp ").isNotBlank()
    }

    private fun pathInsideCategory(path: String): Boolean {
        val segments = path.split('/')
        if (segments.size < 2) return false
        return segments[0].equals("Media", ignoreCase = true) &&
            isCategoryFolderName(segments[1])
    }

    private data class DocumentRow(
        val documentId: String,
        val name: String,
        val mime: String?,
        val isDirectory: Boolean,
        val size: Long,
        val lastModified: Long,
    )

    private data class ScanTarget(
        val documentId: String,
        val prefix: String,
        val prefetchedChildren: List<DocumentRow>? = null,
    )

    private companion object {
        const val TAG = "SafScanner"
        const val MAX_DISCOVERY_DEPTH = 6
        const val MAX_PARALLEL_TARGET_SCANS = 4

        val PROJECTION = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
            DocumentsContract.Document.COLUMN_SIZE,
            DocumentsContract.Document.COLUMN_LAST_MODIFIED,
        )

        val BLOCKED_DIRECTORY_NAMES = setOf(
            "databases",
            "database",
            "backups",
            "backup",
            "cache",
            "caches",
            "tmp",
            "temp",
            "trash",
            ".trash",
            "thumbnails",
            ".thumbnails",
            "wallpaper",
            "wallpapers",
            ".links",
        )

        val WHATSAPP_PACKAGE_NAMES = setOf(
            "com.whatsapp",
            "com.whatsapp.w4b",
            "whatsapp",
            "whatsapp business",
        )

        val WHATSAPP_FOLDER_NAMES = setOf("whatsapp", "whatsapp business")

        val DISCOVERY_DIRECTORY_NAMES = setOf(
            "android",
            "media",
            "com.whatsapp",
            "com.whatsapp.w4b",
            "whatsapp",
            "whatsapp business",
        )

    }
}
