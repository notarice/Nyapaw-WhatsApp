package com.notarice.nyapawwhatsapp.ui.screens

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.compose.AsyncImagePainter
import coil.imageLoader
import coil.request.Disposable
import coil.request.ImageRequest
import com.notarice.nyapawwhatsapp.R
import com.notarice.nyapawwhatsapp.data.CategorySummary
import com.notarice.nyapawwhatsapp.data.MediaCategory
import com.notarice.nyapawwhatsapp.data.MediaCategoryKind
import com.notarice.nyapawwhatsapp.data.MediaDirection
import com.notarice.nyapawwhatsapp.data.MediaItem
import com.notarice.nyapawwhatsapp.data.isAudio
import com.notarice.nyapawwhatsapp.data.isImage
import com.notarice.nyapawwhatsapp.data.isVideo
import com.notarice.nyapawwhatsapp.data.mediaUri
import com.notarice.nyapawwhatsapp.ui.CleanerUiState
import com.notarice.nyapawwhatsapp.ui.FileSortMode
import com.notarice.nyapawwhatsapp.ui.components.FloatingGlassCapsule
import com.notarice.nyapawwhatsapp.ui.components.PreviewDialog
import com.notarice.nyapawwhatsapp.ui.components.SegmentedChoice
import com.notarice.nyapawwhatsapp.ui.components.SelectionCheckbox
import com.notarice.nyapawwhatsapp.ui.components.displayLabel
import com.notarice.nyapawwhatsapp.ui.components.icon
import com.notarice.nyapawwhatsapp.ui.formatBytes
import com.notarice.nyapawwhatsapp.ui.rememberLocale
import com.notarice.nyapawwhatsapp.ui.typeLabel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

private const val MEDIA_THUMBNAIL_REQUEST_SIZE = 320
private const val PREFETCH_IDLE_DELAY_MS = 1_000L
private const val PREFETCH_STEP_DELAY_MS = 50L
private const val PREFETCH_MIN_ITEMS = 6
private const val PREFETCH_MAX_ITEMS = 18

@Composable
fun CategoryScreen(
    category: MediaCategory,
    state: CleanerUiState,
    onToggleSelection: (String) -> Unit,
    onSetGroupSelection: (MediaDirection?, Boolean) -> Unit,
    onSortModeChange: (FileSortMode) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val items = remember(state.items, category) {
        state.items.filter { it.category == category }
    }
    // Sticker folders and Statuses do not have WhatsApp's Sent/Received split.
    val hasDirections = category.kind != MediaCategoryKind.STICKERS &&
        category.kind != MediaCategoryKind.BACKUP_EXCLUDED_STICKERS &&
        category.kind != MediaCategoryKind.STATUSES
    val categorySummary = state.categories.firstOrNull { it.category == category }
        ?: CategorySummary(category, items.size, items.sumOf { it.size })

    // Start on Received when possible (most WhatsApp media is received), but
    // do not open on an empty group when only Sent files exist.
    val initialDirection = remember(items) {
        if (items.any { it.direction == MediaDirection.RECEIVED }) {
            MediaDirection.RECEIVED
        } else {
            MediaDirection.SENT
        }
    }
    var selectedDirectionOrdinal by rememberSaveable(category) {
        mutableIntStateOf(initialDirection.ordinal)
    }
    val selectedDirection = MediaDirection.entries.getOrElse(selectedDirectionOrdinal) {
        MediaDirection.RECEIVED
    }

    val visibleItems = remember(items, hasDirections, selectedDirection, state.sortMode) {
        val filtered = if (hasDirections) {
            items.filter { it.direction == selectedDirection }
        } else {
            items
        }
        filtered.sortedWith(fileComparator(state.sortMode))
    }
    val displayedSummary = if (hasDirections) {
        CategorySummary(category, visibleItems.size, visibleItems.sumOf { it.size })
    } else {
        categorySummary
    }
    // Checked means "selected for deletion", so checked media is unprotected.
    val allSelected = visibleItems.isNotEmpty() && visibleItems.all { !it.protected }
    var previewItem by remember { mutableStateOf<MediaItem?>(null) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(bottom = 78.dp),
        ) {
            CategoryHeader(
                category = category,
                summary = displayedSummary,
                showSelectAll = visibleItems.isNotEmpty(),
                allSelected = allSelected,
                onToggleSelectAll = {
                    onSetGroupSelection(
                        if (hasDirections) selectedDirection else null,
                        !allSelected,
                    )
                },
            )
            if (items.isNotEmpty()) {
                CategoryControls(
                    showDirections = hasDirections,
                    showSorting = visibleItems.isNotEmpty(),
                    selectedDirection = selectedDirection,
                    onDirectionChange = { selectedDirectionOrdinal = it.ordinal },
                    sortMode = state.sortMode,
                    onSortModeChange = onSortModeChange,
                )
            }
            if (visibleItems.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = stringResource(
                            if (items.isEmpty()) R.string.category_empty else R.string.section_empty,
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                // Recreate the lazy list state when the filter or sort changes
                // so a reorder starts at the top; selecting a file keeps the
                // current scroll position.
                key(selectedDirection, state.sortMode) {
                    if (category.isGridCategory()) {
                        MediaGrid(
                            items = visibleItems,
                            onPreview = { previewItem = it },
                            onToggleSelection = onToggleSelection,
                        )
                    } else {
                        MediaList(
                            items = visibleItems,
                            onPreview = { previewItem = it },
                            onToggleSelection = onToggleSelection,
                        )
                    }
                }
            }
        }

        FloatingGlassCapsule(
            label = stringResource(R.string.back_button),
            icon = Icons.AutoMirrored.Outlined.ArrowBack,
            onClick = onBack,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(top = 8.dp, bottom = 18.dp),
        )
    }

    previewItem?.let { item ->
        PreviewDialog(
            item = item,
            onDismiss = { previewItem = null },
        )
    }
}

@Composable
private fun CategoryControls(
    showDirections: Boolean,
    showSorting: Boolean,
    selectedDirection: MediaDirection,
    onDirectionChange: (MediaDirection) -> Unit,
    sortMode: FileSortMode,
    onSortModeChange: (FileSortMode) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, top = 4.dp),
    ) {
        if (showDirections) {
            SegmentedChoice(
                options = listOf(MediaDirection.RECEIVED, MediaDirection.SENT),
                selected = selectedDirection,
                labelRes = { it.labelRes },
                onSelect = onDirectionChange,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(8.dp))
        }
        if (showSorting) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.sort_by),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                SegmentedChoice(
                    options = FileSortMode.entries.toList(),
                    selected = sortMode,
                    labelRes = { it.labelRes },
                    onSelect = onSortModeChange,
                    fillWidth = false,
                )
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
private fun CategoryHeader(
    category: MediaCategory,
    summary: CategorySummary,
    showSelectAll: Boolean,
    allSelected: Boolean,
    onToggleSelectAll: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val files = pluralStringResource(R.plurals.file_count, summary.count, summary.count)
    val meta = stringResource(R.string.category_meta, files, formatBytes(summary.bytes))

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 22.dp, end = 22.dp, top = 12.dp, bottom = 8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = category.icon(),
                contentDescription = null,
                tint = colors.primary,
                modifier = Modifier.size(24.dp),
            )
            Spacer(Modifier.width(10.dp))
            Text(
                text = category.displayLabel(),
                style = MaterialTheme.typography.headlineMedium,
                color = colors.onBackground,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            // Keep the button in the layout at all times so switching to an
            // empty Sent/Received section cannot move the title, size meta or
            // description. No files means hidden, not disabled.
            TextButton(
                onClick = { if (showSelectAll) onToggleSelectAll() },
                contentPadding = PaddingValues(horizontal = 8.dp),
                modifier = Modifier.alpha(if (showSelectAll) 1f else 0f),
            ) {
                Text(
                    text = stringResource(
                        if (allSelected) R.string.clear_selection else R.string.select_all,
                    ),
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(
            text = meta,
            style = MaterialTheme.typography.bodySmall,
            color = colors.onSurfaceVariant,
            modifier = Modifier.padding(start = 34.dp),
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = stringResource(R.string.selection_hint),
            style = MaterialTheme.typography.bodySmall,
            color = colors.onSurfaceVariant.copy(alpha = 0.86f),
            modifier = Modifier.padding(start = 34.dp),
        )
    }
}

@Composable
private fun MediaGrid(
    items: List<MediaItem>,
    onPreview: (MediaItem) -> Unit,
    onToggleSelection: (String) -> Unit,
) {
    val context = LocalContext.current
    val gridState = rememberLazyGridState()
    val activeRequests = remember { ArrayList<Disposable>() }

    // Like a game's view distance, keep the visible row hot and only preload a
    // bounded band ahead of it. The 1-second idle gate avoids loading images
    // while a fast swipe is still passing over them.
    LaunchedEffect(gridState, items) {
        var prefetchJob: Job? = null
        try {
            snapshotFlow { gridState.isScrollInProgress }
                .distinctUntilChanged()
                .collect { scrolling ->
                    prefetchJob?.cancel()
                    activeRequests.forEach { it.dispose() }
                    activeRequests.clear()
                    prefetchJob = if (scrolling) {
                        null
                    } else {
                        launch {
                            delay(PREFETCH_IDLE_DELAY_MS)
                            prefetchNearbyMedia(context, items, gridState, activeRequests)
                        }
                    }
                }
        } finally {
            prefetchJob?.cancel()
            activeRequests.forEach { it.dispose() }
            activeRequests.clear()
        }
    }

    LazyVerticalGrid(
        state = gridState,
        columns = GridCells.Adaptive(minSize = 104.dp),
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        items(
            items = items,
            key = { item -> item.id },
        ) { item ->
            MediaThumbnail(
                item = item,
                onPreview = { onPreview(item) },
                onToggleSelection = { onToggleSelection(item.id) },
            )
        }
    }
}

/**
 * Warms the next screen of thumbnails after the swipe has been idle for a
 * second. Requests are spaced apart and cancelled when scrolling resumes so a
 * fast swipe does not start a burst of image decoding.
 */
private suspend fun prefetchNearbyMedia(
    context: Context,
    items: List<MediaItem>,
    gridState: LazyGridState,
    requests: MutableList<Disposable>,
) {
    val visible = gridState.layoutInfo.visibleItemsInfo
    if (visible.isEmpty() || items.isEmpty()) return

    val lastVisibleIndex = visible.maxOf { it.index }
    val aheadCount = visible.size.coerceIn(PREFETCH_MIN_ITEMS, PREFETCH_MAX_ITEMS)
    val first = lastVisibleIndex + 1
    val last = minOf(items.lastIndex, first + aheadCount - 1)
    if (first > last) return

    val loader = context.imageLoader
    requests.clear()
    try {
        for (index in first..last) {
            val uri = items[index].mediaUri() ?: continue
            requests += loader.enqueue(
                ImageRequest.Builder(context)
                    .data(uri)
                    .size(MEDIA_THUMBNAIL_REQUEST_SIZE)
                    .build(),
            )
            delay(PREFETCH_STEP_DELAY_MS)
        }
    } catch (cancelled: CancellationException) {
        requests.forEach { it.dispose() }
        requests.clear()
        throw cancelled
    }
}

@Composable
private fun MediaThumbnail(
    item: MediaItem,
    onPreview: () -> Unit,
    onToggleSelection: () -> Unit,
) {
    val context = LocalContext.current
    val shape = RoundedCornerShape(14.dp)
    val previewDescription = stringResource(R.string.preview_file_description, item.name)
    val selectionDescription = stringResource(R.string.selection_description, item.name)
    val isVideo = item.isVideo
    val uri = item.mediaUri()
    val request = remember(item.id, context) {
        ImageRequest.Builder(context)
            .data(uri)
            .size(MEDIA_THUMBNAIL_REQUEST_SIZE)
            .build()
    }
    var failed by remember(item.id) { mutableStateOf(uri == null) }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onPreview,
            )
            .semantics { contentDescription = previewDescription },
    ) {
        AsyncImage(
            model = request,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
            onState = { state ->
                failed = state is AsyncImagePainter.State.Error
            },
        )
        if (failed) {
            Icon(
                imageVector = if (isVideo) {
                    Icons.Outlined.Videocam
                } else {
                    Icons.Outlined.PhotoLibrary
                },
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(38.dp),
            )
        }
        if (isVideo) {
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.34f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Outlined.PlayArrow,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.92f),
                    modifier = Modifier.size(22.dp),
                )
            }
        }
        SelectionCheckbox(
            checked = !item.protected,
            onCheckedChange = { onToggleSelection() },
            contentDescription = selectionDescription,
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(2.dp),
        )
    }
}

@Composable
private fun MediaList(
    items: List<MediaItem>,
    onPreview: (MediaItem) -> Unit,
    onToggleSelection: (String) -> Unit,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 12.dp, end = 18.dp, top = 8.dp, bottom = 20.dp),
    ) {
        items(
            items = items,
            key = { item -> item.id },
        ) { item ->
            MediaListRow(
                item = item,
                onPreview = { onPreview(item) },
                onToggleSelection = { onToggleSelection(item.id) },
            )
            HorizontalDivider(
                modifier = Modifier.padding(start = 4.dp, end = 4.dp),
                thickness = 0.8.dp,
                color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f),
            )
        }
    }
}

@Composable
private fun MediaListRow(
    item: MediaItem,
    onPreview: () -> Unit,
    onToggleSelection: () -> Unit,
) {
    val locale = rememberLocale()
    val selectionDescription = stringResource(R.string.selection_description, item.name)
    val previewDescription = stringResource(R.string.preview_file_description, item.name)
    val meta = stringResource(
        R.string.detail_meta,
        typeLabel(item),
        formatBytes(item.size),
        com.notarice.nyapawwhatsapp.ui.formatDate(item.modified, locale),
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onPreview,
            )
            .semantics { contentDescription = previewDescription }
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SelectionCheckbox(
            checked = !item.protected,
            onCheckedChange = { onToggleSelection() },
            contentDescription = selectionDescription,
        )
        Spacer(Modifier.width(2.dp))
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.78f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = listIcon(item),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.size(22.dp),
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = item.name,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = meta,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

private fun fileComparator(mode: FileSortMode): Comparator<MediaItem> = when (mode) {
    FileSortMode.DATE -> compareByDescending<MediaItem> { it.modified }
        .thenByDescending { it.size }
        .thenBy { it.name }
        .thenBy { it.id }

    FileSortMode.SIZE -> compareByDescending<MediaItem> { it.size }
        .thenByDescending { it.modified }
        .thenBy { it.name }
        .thenBy { it.id }
}

private fun MediaCategory.isGridCategory(): Boolean = when (kind) {
    MediaCategoryKind.IMAGES,
    MediaCategoryKind.VIDEOS,
    MediaCategoryKind.STICKERS,
    MediaCategoryKind.STATUSES,
    MediaCategoryKind.ANIMATED_GIFS,
    MediaCategoryKind.VIDEO_NOTES,
    MediaCategoryKind.AI_MEDIA,
    MediaCategoryKind.BACKUP_EXCLUDED_STICKERS,
    MediaCategoryKind.PROFILE_PHOTOS -> true

    MediaCategoryKind.AUDIO,
    MediaCategoryKind.DOCUMENTS,
    MediaCategoryKind.VOICE_NOTES,
    MediaCategoryKind.OTHER -> false
}

private fun listIcon(item: MediaItem): ImageVector = when {
    item.isAudio -> Icons.Outlined.MusicNote
    typeLabel(item) == "PDF" -> Icons.Outlined.PictureAsPdf
    item.isVideo -> Icons.Outlined.Videocam
    item.isImage -> Icons.Outlined.PhotoLibrary
    item.category.kind == MediaCategoryKind.DOCUMENTS -> Icons.Outlined.Description
    else -> Icons.Outlined.MoreHoriz
}
