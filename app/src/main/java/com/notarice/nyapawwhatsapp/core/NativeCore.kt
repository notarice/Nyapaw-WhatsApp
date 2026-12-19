package com.notarice.nyapawwhatsapp.core

/**
 * JNI bridge to the Rust core. Scanning and deletion are blocking disk
 * operations, so callers run them on [kotlinx.coroutines.Dispatchers.IO].
 * Selection updates are in-memory. The exact class and native method names are
 * kept by ProGuard.
 */
internal object NativeCore {
    init {
        System.loadLibrary("whatsapp_cleaner_core")
    }

    external fun scanDirect(rootsJson: String): String

    external fun scanManifest(entriesJson: String): String

    external fun getState(): String

    external fun setProtected(id: String, keep: Boolean): String

    external fun setGroupProtected(
        categoryKey: String,
        directionKey: String,
        keep: Boolean,
    ): String

    external fun getCleanupPlan(): String

    external fun deleteDirectBatch(idsJson: String): String

    external fun markSafDeleted(idsJson: String): String

    external fun resetSession(): String
}
