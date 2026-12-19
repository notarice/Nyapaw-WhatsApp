package com.notarice.nyapawwhatsapp.ui.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.StickyNote2
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material.icons.outlined.WebStories
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import com.notarice.nyapawwhatsapp.data.MediaCategory
import com.notarice.nyapawwhatsapp.data.MediaCategoryKind

fun MediaCategory.icon(): ImageVector = when (kind) {
    MediaCategoryKind.IMAGES,
    MediaCategoryKind.PROFILE_PHOTOS,
    MediaCategoryKind.ANIMATED_GIFS,
    MediaCategoryKind.AI_MEDIA -> Icons.Outlined.PhotoLibrary

    MediaCategoryKind.VIDEOS,
    MediaCategoryKind.VIDEO_NOTES -> Icons.Outlined.Videocam

    MediaCategoryKind.AUDIO,
    MediaCategoryKind.VOICE_NOTES -> Icons.Outlined.MusicNote

    MediaCategoryKind.DOCUMENTS -> Icons.Outlined.Description
    MediaCategoryKind.STICKERS,
    MediaCategoryKind.BACKUP_EXCLUDED_STICKERS -> Icons.Outlined.StickyNote2

    MediaCategoryKind.STATUSES -> Icons.Outlined.WebStories
    MediaCategoryKind.OTHER -> Icons.Outlined.MoreHoriz
}

/**
 * Localized name for known WhatsApp folders, falling back to the prefix-stripped
 * label derived by Rust for future or custom folders.
 */
@Composable
fun MediaCategory.displayLabel(): String {
    val res = labelRes
    return if (res != null) stringResource(res) else label
}
