package com.notarice.nyapawwhatsapp.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import androidx.core.content.ContextCompat

/**
 * Owns the persisted folder grant and the small amount of access state needed
 * to avoid repeatedly prompting the user.
 */
class StorageAccessStore(private val context: Context) {
    private val resolver = context.contentResolver
    private val preferences =
        context.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)

    fun validSavedTreeUri(): Uri? {
        val saved = preferences.getString(KEY_TREE_URI, null)?.let(Uri::parse) ?: return null
        if (hasPersistedAccess(saved)) {
            return saved
        }
        preferences.edit().remove(KEY_TREE_URI).apply()
        return null
    }

    fun hasPersistedAccess(uri: Uri): Boolean = try {
        resolver.persistedUriPermissions.any { permission ->
            permission.uri == uri &&
                permission.isReadPermission &&
                permission.isWritePermission
        }
    } catch (error: SecurityException) {
        Log.w(TAG, "Could not inspect persisted folder permissions", error)
        false
    }

    /**
     * Persists the read and write flags returned by the system folder picker.
     * Returns false when either flag is missing or the provider cannot offer a
     * persistable grant.
     */
    fun saveTreeGrant(uri: Uri, grantedFlags: Int): Boolean {
        val requiredFlags =
            Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        val persistFlags = grantedFlags and requiredFlags
        if (persistFlags != requiredFlags) {
            Log.w(TAG, "Folder grant did not include read and write access")
            return false
        }
        return try {
            resolver.takePersistableUriPermission(uri, persistFlags)
            val previous = preferences.getString(KEY_TREE_URI, null)?.let(Uri::parse)
            if (previous != null && previous != uri) {
                runCatching {
                    resolver.releasePersistableUriPermission(
                        previous,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION or
                            Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
                    )
                }
            }
            preferences.edit().putString(KEY_TREE_URI, uri.toString()).apply()
            true
        } catch (error: SecurityException) {
            Log.w(TAG, "Folder permission could not be persisted", error)
            false
        }
    }

    fun clearFolderAccess() {
        val saved = preferences.getString(KEY_TREE_URI, null)?.let(Uri::parse)
        if (saved != null) {
            runCatching {
                resolver.releasePersistableUriPermission(
                    saved,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or
                        Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
                )
            }
        }
        preferences.edit().remove(KEY_TREE_URI).apply()
    }

    fun hasLegacyPermissions(): Boolean =
        StorageLocations.legacyStoragePermissions.all { permission ->
            ContextCompat.checkSelfPermission(
                context,
                permission,
            ) == android.content.pm.PackageManager.PERMISSION_GRANTED
        }

    fun legacyDenial(): LegacyDenialState? = when (preferences.getString(KEY_LEGACY_DENIAL, null)) {
        LEGACY_CAN_ASK_AGAIN -> LegacyDenialState.CAN_ASK_AGAIN
        LEGACY_BLOCKED -> LegacyDenialState.BLOCKED
        else -> null
    }

    fun recordLegacyDenial(canAskAgain: Boolean) {
        preferences.edit()
            .putString(
                KEY_LEGACY_DENIAL,
                if (canAskAgain) LEGACY_CAN_ASK_AGAIN else LEGACY_BLOCKED,
            )
            .apply()
    }

    fun clearLegacyDenial() {
        preferences.edit().remove(KEY_LEGACY_DENIAL).apply()
    }

    private companion object {
        const val TAG = "StorageAccessStore"
        const val PREFERENCES_NAME = "storage_access"
        const val KEY_TREE_URI = "tree_uri"
        const val KEY_LEGACY_DENIAL = "legacy_denial"
        const val LEGACY_CAN_ASK_AGAIN = "can_ask_again"
        const val LEGACY_BLOCKED = "blocked"
    }
}
