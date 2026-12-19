package com.notarice.nyapawwhatsapp.data

import android.net.Uri
import androidx.annotation.StringRes
import com.notarice.nyapawwhatsapp.R
import java.io.File

/**
 * Media family used for icons, grids and direction tabs. The category itself
 * is the original WhatsApp folder name, not this fixed enum.
 */
enum class MediaCategoryKind(
    val key: String,
    @StringRes val labelRes: Int?,
) {
    IMAGES("images", R.string.category_images),
    VIDEOS("videos", R.string.category_videos),
    AUDIO("audio", R.string.category_audio),
    DOCUMENTS("documents", R.string.category_documents),
    STICKERS("stickers", R.string.category_stickers),
    STATUSES("statuses", R.string.category_statuses),
    ANIMATED_GIFS("animated_gifs", R.string.category_animated_gifs),
    VOICE_NOTES("voice_notes", R.string.category_voice_notes),
    VIDEO_NOTES("video_notes", R.string.category_video_notes),
    AI_MEDIA("ai_media", R.string.category_ai_media),
    BACKUP_EXCLUDED_STICKERS(
        "backup_excluded_stickers",
        R.string.category_backup_excluded_stickers,
    ),
    PROFILE_PHOTOS("profile_photos", R.string.category_profile_photos),
    OTHER("other", null);

    companion object {
        fun fromKey(key: String): MediaCategoryKind? =
            entries.firstOrNull { it.key == key.lowercase() }
    }
}

/**
 * A discovered WhatsApp media folder. [key] is the original folder name and is
 * the stable identity passed to Rust/JNI; [label] is the English display label
 * derived by stripping the `WhatsApp ` prefix and is the fallback for folders
 * without a localized label.
 */
data class MediaCategory(
    val key: String,
    val label: String,
    val kind: MediaCategoryKind,
) {
    val labelRes: Int? get() = kind.labelRes
}

enum class MediaSource {
    DIRECT,
    SAF,
}

/** Whether WhatsApp stored the file under the category's nested Sent folder. */
enum class MediaDirection(
    val key: String,
    @StringRes val labelRes: Int,
) {
    RECEIVED("received", R.string.direction_received),
    SENT("sent", R.string.direction_sent);

    companion object {
        fun fromKey(key: String): MediaDirection? =
            entries.firstOrNull { it.key == key.lowercase() }
    }
}

data class MediaItem(
    val id: String,
    val name: String,
    val category: MediaCategory,
    val direction: MediaDirection,
    val size: Long,
    val modified: Long,
    val mime: String,
    val source: MediaSource,
    val path: String?,
    val uri: String?,
    val protected: Boolean,
)

fun MediaItem.mediaUri(): Uri? =
    when (source) {
        MediaSource.DIRECT -> path?.let { Uri.fromFile(File(it)) }
        MediaSource.SAF -> uri?.let(Uri::parse)
    }

val MediaItem.isVideo: Boolean
    get() = mime.startsWith("video/", ignoreCase = true)

val MediaItem.isAudio: Boolean
    get() = mime.startsWith("audio/", ignoreCase = true)

val MediaItem.isImage: Boolean
    get() = mime.startsWith("image/", ignoreCase = true)

data class CategorySummary(
    val category: MediaCategory,
    val count: Int,
    val bytes: Long,
)

data class ScanSnapshot(
    val items: List<MediaItem>,
    val categories: List<CategorySummary>,
    val totalCount: Int,
    val totalBytes: Long,
    val protectedCount: Int,
    val protectedBytes: Long,
    val candidateCount: Int,
    val candidateBytes: Long,
)

data class CleanupPlan(
    val candidates: List<MediaItem>,
    val candidateCount: Int,
    val candidateBytes: Long,
    val protectedCount: Int,
    val protectedBytes: Long,
)

data class DeleteFailure(
    val id: String,
    val message: String,
)

data class DirectDeleteResult(
    val deleted: List<String>,
    val failed: List<DeleteFailure>,
    val freedBytes: Long,
    val deletedCount: Int,
)

enum class HomePhase {
    READY,
    SCANNING,
    RESULTS,
    CLEANING,
    CLEANED,
}

enum class EmptyResultsKind {
    SCAN,
    AFTER_CLEAN,
}

data class CleanResult(
    val freedBytes: Long,
    val deletedCount: Int,
    val failedCount: Int,
    val protectedRemainingCount: Int,
)

sealed interface AccessPrompt {
    data object ModernFolder : AccessPrompt
    data class LegacyPermission(val canAskAgain: Boolean) : AccessPrompt
}

/**
 * The storage mechanism that should be used for the next scan. Android 10 and
 * newer always use a persisted SAF tree; Android 8/9 prefer direct access with
 * runtime permission and keep SAF as a fallback.
 */
sealed interface StorageAccess {
    data class Saf(val treeUri: Uri) : StorageAccess
    data object Direct : StorageAccess
    data class LegacyPermission(val denial: LegacyDenialState?) : StorageAccess
    data object ModernFolder : StorageAccess
}

enum class LegacyDenialState {
    CAN_ASK_AGAIN,
    BLOCKED,
}
