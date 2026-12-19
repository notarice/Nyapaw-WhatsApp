package com.notarice.nyapawwhatsapp.data

import android.Manifest
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.DocumentsContract
import java.io.File
import java.util.Locale

/**
 * Known WhatsApp media locations and the hints used to open the system folder
 * picker close to the right place.
 *
 * Direct filesystem access is only used on Android 8/9. From Android 10 onward
 * the app always goes through a persisted SAF tree so reads and deletions use
 * the platform's scoped-storage contract.
 */
object StorageLocations {
    const val MAX_LEGACY_SDK = 28
    const val EXTERNAL_STORAGE_DOCUMENTS_AUTHORITY =
        "com.android.externalstorage.documents"
    const val MODERN_WHATSAPP_DIRECTORY = "Android/media/com.whatsapp"

    private const val ANDROID_MEDIA_DIRECTORY = "android/media"
    private val WHATSAPP_PACKAGE_DIRECTORIES = listOf(
        "$ANDROID_MEDIA_DIRECTORY/com.whatsapp",
        "$ANDROID_MEDIA_DIRECTORY/com.whatsapp.w4b",
    )
    private val LEGACY_WHATSAPP_DIRECTORIES = listOf("whatsapp", "whatsapp business")

    val legacyStoragePermissions: Array<String> = arrayOf(
        Manifest.permission.READ_EXTERNAL_STORAGE,
        Manifest.permission.WRITE_EXTERNAL_STORAGE,
    )

    fun usesLegacyStorage(): Boolean = Build.VERSION.SDK_INT <= MAX_LEGACY_SDK

    /**
     * Known Messenger and Business media roots. Only directories that exist
     * and are readable are passed to the Rust scanner.
     */
    @Suppress("DEPRECATION")
    fun directMediaRoots(): List<File> {
        val primary = Environment.getExternalStorageDirectory() ?: return emptyList()
        return listOf(
            File(primary, "WhatsApp/Media"),
            File(primary, "WhatsApp Business/Media"),
            File(primary, "Android/media/com.whatsapp/WhatsApp/Media"),
            File(primary, "Android/media/com.whatsapp.w4b/WhatsApp Business/Media"),
            File(primary, "Android/media/com.whatsapp.w4b/WhatsApp/Media"),
        ).distinctBy { it.absolutePath }
    }

    fun readableDirectRoots(): List<File> =
        directMediaRoots().filter { it.isDirectory && it.canRead() }

    /**
     * Start the modern picker at the WhatsApp package directory so pressing
     * Use this folder only requires the final confirmation. Android may ignore
     * DocumentsContract.EXTRA_INITIAL_URI; the selected tree is validated
     * before scanning, and the user can still navigate to a legacy WhatsApp
     * folder as a fallback.
     */
    fun initialSafFolder(): Uri =
        DocumentsContract.buildDocumentUri(
            EXTERNAL_STORAGE_DOCUMENTS_AUTHORITY,
            "primary:$MODERN_WHATSAPP_DIRECTORY",
        )

    /**
     * Checks both the document provider and tree path. This rejects cloud or
     * other providers and an unrelated local folder before any scan begins.
     */
    fun isWhatsAppMediaTree(uri: Uri): Boolean {
        if (!DocumentsContract.isTreeUri(uri) ||
            uri.authority != EXTERNAL_STORAGE_DOCUMENTS_AUTHORITY
        ) {
            return false
        }
        val documentId = runCatching {
            DocumentsContract.getTreeDocumentId(uri)
        }.getOrNull() ?: return false
        return isWhatsAppMediaTreeDocumentId(documentId)
    }

    /**
     * Accepts the modern package directory (plus its ancestor that the picker
     * may open when DocumentsContract.EXTRA_INITIAL_URI is ignored) and the
     * legacy top-level WhatsApp directories. This is deliberately path-based
     * so an unrelated folder that happens to be named "WhatsApp" is not
     * treated as media.
     */
    fun isWhatsAppMediaTreeDocumentId(documentId: String): Boolean {
        val path = documentTreePath(documentId)
        if (path.isEmpty()) {
            return false
        }
        if (path == ANDROID_MEDIA_DIRECTORY) {
            return true
        }
        return (WHATSAPP_PACKAGE_DIRECTORIES + LEGACY_WHATSAPP_DIRECTORIES).any { root ->
            path == root || path.startsWith("$root/")
        }
    }

    private fun documentTreePath(documentId: String): String {
        val raw = documentId.substringAfter(':', documentId).replace('\\', '/')
        return raw.split('/')
            .filter { it.isNotEmpty() }
            .joinToString("/")
            .lowercase(Locale.ROOT)
    }

    fun initialLegacySafFolder(): Uri =
        DocumentsContract.buildDocumentUri(
            EXTERNAL_STORAGE_DOCUMENTS_AUTHORITY,
            "primary:WhatsApp",
        )
}
