package com.notarice.nyapawwhatsapp.ui.components

import android.content.Context
import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import android.util.Log
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.media3.common.MediaItem as ExoMediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerControlView
import androidx.media3.ui.PlayerView
import coil.compose.SubcomposeAsyncImage
import coil.request.ImageRequest
import com.notarice.nyapawwhatsapp.R
import com.notarice.nyapawwhatsapp.data.MediaItem
import com.notarice.nyapawwhatsapp.data.MediaSource
import com.notarice.nyapawwhatsapp.data.isAudio
import com.notarice.nyapawwhatsapp.data.isImage
import com.notarice.nyapawwhatsapp.data.isVideo
import com.notarice.nyapawwhatsapp.data.mediaUri
import com.notarice.nyapawwhatsapp.ui.formatBytes
import com.notarice.nyapawwhatsapp.ui.openMediaExternally
import com.notarice.nyapawwhatsapp.ui.typeLabel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import kotlin.math.roundToInt

private val PreviewBackground = Color(0xFF100F14)
private val PreviewText = Color.White
private val PreviewMuted = Color.White.copy(alpha = 0.62f)

/**
 * Full-window viewer. Images, videos and audio are rendered in-app; documents
 * get a real PDF/text preview when possible and an explicit Open action for
 * formats that need an installed viewer.
 */
@Composable
fun PreviewDialog(
    item: MediaItem,
    onDismiss: () -> Unit,
) {
    LocalizedDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = true,
            dismissOnBackPress = true,
            dismissOnClickOutside = false,
        ),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(PreviewBackground),
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                PreviewTopBar(item = item, onDismiss = onDismiss)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                ) {
                    // Dynamic folders can mix media types (Statuses, AI Media,
                    // Animated GIFs), so the renderer follows the file MIME
                    // rather than the folder name.
                    when {
                        item.isVideo -> VideoPreview(item)
                        item.isAudio -> AudioPreview(item)
                        item.isImage -> ImagePreview(item)
                        else -> DocumentPreview(item)
                    }
                }
            }
        }
    }
}

@Composable
private fun PreviewTopBar(
    item: MediaItem,
    onDismiss: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 20.dp, end = 8.dp, top = 8.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = item.name,
            color = PreviewText,
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        IconButton(onClick = onDismiss) {
            Icon(
                imageVector = Icons.Outlined.Close,
                contentDescription = stringResource(R.string.action_close),
                tint = PreviewText,
            )
        }
    }
}

@Composable
private fun ImagePreview(item: MediaItem) {
    val context = LocalContext.current
    val uri = item.mediaUri()
    val description = stringResource(R.string.preview_file_description, item.name)
    val model = remember(item.id) {
        ImageRequest.Builder(context)
            .data(uri)
            .build()
    }

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center,
    ) {
        if (uri == null) {
            PreviewUnavailable()
        } else {
            SubcomposeAsyncImage(
                model = model,
                contentDescription = description,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize(),
                loading = {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                    }
                },
                error = {
                    PreviewUnavailable()
                },
            )
        }
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun VideoPreview(item: MediaItem) {
    val context = LocalContext.current
    val uri = item.mediaUri()
    if (uri == null) {
        PreviewUnavailable()
        return
    }

    val exoPlayer = remember(item.id) {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(ExoMediaItem.fromUri(uri))
            playWhenReady = false
            prepare()
        }
    }
    DisposableEffect(exoPlayer) {
        onDispose { exoPlayer.release() }
    }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
        exoPlayer.pause()
    }

    var playerView by remember(item.id) { mutableStateOf<PlayerView?>(null) }
    DisposableEffect(exoPlayer, playerView) {
        val view = playerView
        if (view == null) {
            onDispose { }
        } else {
            val controlView = view.findViewById<PlayerControlView>(
                androidx.media3.ui.R.id.exo_controller,
            )
            val hideControlsOnPlay = object : Player.Listener {
                override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                    if (playWhenReady) {
                        controlView?.hideImmediately()
                    }
                }

                override fun onIsPlayingChanged(isPlaying: Boolean) {
                    if (isPlaying) {
                        controlView?.hideImmediately()
                    }
                }
            }
            exoPlayer.addListener(hideControlsOnPlay)
            onDispose {
                exoPlayer.removeListener(hideControlsOnPlay)
            }
        }
    }

    AndroidView(
        factory = { viewContext ->
            PlayerView(viewContext).apply {
                player = exoPlayer
                setUseController(true)
                setShowPreviousButton(false)
                setShowNextButton(false)
                setResizeMode(AspectRatioFrameLayout.RESIZE_MODE_FIT)
                setBackgroundColor(android.graphics.Color.BLACK)
                playerView = this
            }
        },
        update = { view ->
            view.player = exoPlayer
        },
        modifier = Modifier.fillMaxSize(),
    )
}

@OptIn(UnstableApi::class)
@Composable
private fun AudioPreview(item: MediaItem) {
    val context = LocalContext.current
    val uri = item.mediaUri()
    if (uri == null) {
        PreviewUnavailable()
        return
    }

    var isPlaying by remember { mutableStateOf(false) }
    var position by remember { mutableLongStateOf(0L) }
    var duration by remember { mutableLongStateOf(0L) }
    var failed by remember { mutableStateOf(false) }
    var dragging by remember { mutableStateOf(false) }
    var dragValue by remember { mutableFloatStateOf(0f) }

    val player = remember(item.id) {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(ExoMediaItem.fromUri(uri))
            playWhenReady = false
            prepare()
        }
    }

    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_READY) {
                    duration = player.duration.coerceAtLeast(0L)
                }
                if (playbackState == Player.STATE_ENDED) {
                    position = player.duration.coerceAtLeast(0L)
                    isPlaying = false
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                failed = true
                isPlaying = false
            }
        }
        player.addListener(listener)
        if (player.playbackState == Player.STATE_READY) {
            duration = player.duration.coerceAtLeast(0L)
        }
        onDispose {
            player.removeListener(listener)
            player.release()
        }
    }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
        player.pause()
    }
    LaunchedEffect(isPlaying) {
        while (isPlaying) {
            position = player.currentPosition.coerceAtLeast(0L)
            delay(250L)
        }
    }

    val maxDuration = duration.coerceAtLeast(1L)
    val displayedPosition = when {
        dragging -> dragValue
        position > 0L -> position.toFloat()
        else -> 0f
    }.coerceIn(0f, maxDuration.toFloat())
    val meta = stringResource(
        R.string.category_meta,
        typeLabel(item),
        formatBytes(item.size),
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 30.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            modifier = Modifier
                .size(128.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Outlined.MusicNote,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(52.dp),
            )
        }
        Spacer(Modifier.height(24.dp))
        Text(
            text = item.name,
            color = PreviewText,
            style = MaterialTheme.typography.titleLarge,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = meta,
            color = PreviewMuted,
            style = MaterialTheme.typography.bodySmall,
        )
        Spacer(Modifier.height(28.dp))

        if (failed) {
            Text(
                text = stringResource(R.string.preview_unavailable),
                color = PreviewMuted,
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center,
            )
        } else {
            Slider(
                value = displayedPosition,
                onValueChange = {
                    dragging = true
                    dragValue = it
                },
                onValueChangeFinished = {
                    player.seekTo(dragValue.toLong())
                    dragging = false
                },
                enabled = duration > 0L,
                valueRange = 0f..maxDuration.toFloat(),
                colors = SliderDefaults.colors(
                    thumbColor = MaterialTheme.colorScheme.primary,
                    activeTrackColor = MaterialTheme.colorScheme.primary,
                    inactiveTrackColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.26f),
                    disabledThumbColor = PreviewMuted,
                    disabledActiveTrackColor = PreviewMuted,
                    disabledInactiveTrackColor = PreviewMuted.copy(alpha = 0.3f),
                ),
                modifier = Modifier.fillMaxWidth(),
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = formatDuration(displayedPosition.toLong()),
                    color = PreviewMuted,
                    style = MaterialTheme.typography.labelSmall,
                )
                Text(
                    text = formatDuration(duration),
                    color = PreviewMuted,
                    style = MaterialTheme.typography.labelSmall,
                )
            }
            Spacer(Modifier.height(18.dp))
            FilledIconButton(
                onClick = {
                    if (player.isPlaying) {
                        player.pause()
                    } else {
                        if (player.playbackState == Player.STATE_ENDED) {
                            player.seekTo(0L)
                        }
                        player.play()
                    }
                },
                modifier = Modifier.size(64.dp),
                colors = IconButtonDefaults.filledIconButtonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                ),
            ) {
                Icon(
                    imageVector = if (isPlaying) Icons.Outlined.Pause else Icons.Outlined.PlayArrow,
                    contentDescription = stringResource(
                        if (isPlaying) R.string.action_pause else R.string.action_play,
                    ),
                    modifier = Modifier.size(30.dp),
                )
            }
        }
    }
}

@Composable
private fun DocumentPreview(item: MediaItem) {
    val context = LocalContext.current
    val state by produceState<DocumentPreviewState>(
        initialValue = DocumentPreviewState.Loading,
        key1 = item.id,
    ) {
        value = withContext(Dispatchers.IO) {
            loadDocumentPreview(context.applicationContext, item)
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            contentAlignment = Alignment.Center,
        ) {
            when (val current = state) {
                DocumentPreviewState.Loading -> {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.height(14.dp))
                        Text(
                            text = stringResource(R.string.preview_loading),
                            color = PreviewMuted,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
                is DocumentPreviewState.Pdf -> {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Image(
                            bitmap = current.bitmap,
                            contentDescription = stringResource(
                                R.string.preview_file_description,
                                item.name,
                            ),
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(
                                    current.bitmap.width.toFloat() /
                                        current.bitmap.height.coerceAtLeast(1).toFloat(),
                                )
                                .clip(RoundedCornerShape(12.dp)),
                        )
                        Spacer(Modifier.height(12.dp))
                        Text(
                            text = stringResource(
                                R.string.preview_page_of,
                                1,
                                current.pageCount,
                            ),
                            color = PreviewMuted,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
                is DocumentPreviewState.Text -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 20.dp, vertical = 12.dp),
                    ) {
                        SelectionContainer {
                            Text(
                                text = current.text,
                                color = PreviewText.copy(alpha = 0.92f),
                                fontFamily = FontFamily.Monospace,
                                fontSize = 13.sp,
                                lineHeight = 19.sp,
                            )
                        }
                    }
                }
                DocumentPreviewState.Unavailable -> DocumentUnavailable(item)
            }
        }
        PrimaryCapsuleButton(
            label = stringResource(R.string.action_open),
            onClick = { openMediaExternally(context, item) },
            modifier = Modifier
                .align(Alignment.CenterHorizontally)
                .padding(bottom = 22.dp),
        )
    }
}

@Composable
private fun DocumentUnavailable(item: MediaItem) {
    val icon = if (typeLabel(item) == "PDF") {
        Icons.Outlined.PictureAsPdf
    } else {
        Icons.Outlined.Description
    }
    Column(
        modifier = Modifier.padding(horizontal = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = PreviewMuted,
            modifier = Modifier.size(52.dp),
        )
        Spacer(Modifier.height(16.dp))
        Text(
            text = stringResource(R.string.preview_unavailable),
            color = PreviewText.copy(alpha = 0.86f),
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = stringResource(
                R.string.category_meta,
                typeLabel(item),
                formatBytes(item.size),
            ),
            color = PreviewMuted,
            style = MaterialTheme.typography.bodySmall,
        )
    }
}

@Composable
private fun PreviewUnavailable() {
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(horizontal = 28.dp),
        ) {
            Icon(
                imageVector = Icons.Outlined.PhotoLibrary,
                contentDescription = null,
                tint = PreviewMuted,
                modifier = Modifier.size(52.dp),
            )
            Spacer(Modifier.height(16.dp))
            Text(
                text = stringResource(R.string.preview_unavailable),
                color = PreviewText.copy(alpha = 0.86f),
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center,
            )
        }
    }
}

private sealed interface DocumentPreviewState {
    data object Loading : DocumentPreviewState
    data class Pdf(val bitmap: ImageBitmap, val pageCount: Int) : DocumentPreviewState
    data class Text(val text: String) : DocumentPreviewState
    data object Unavailable : DocumentPreviewState
}

private fun loadDocumentPreview(context: Context, item: MediaItem): DocumentPreviewState {
    return try {
        val extension = item.name.substringAfterLast('.', "").lowercase()
        when {
            extension == "pdf" || item.mime == "application/pdf" -> loadPdfPreview(context, item)
            extension in TEXT_PREVIEW_EXTENSIONS -> loadTextPreview(context, item)
            else -> DocumentPreviewState.Unavailable
        }
    } catch (error: Exception) {
        Log.w(TAG, "Could not preview ${item.name}", error)
        DocumentPreviewState.Unavailable
    }
}

private fun loadPdfPreview(context: Context, item: MediaItem): DocumentPreviewState {
    val descriptor = openDescriptor(context, item) ?: return DocumentPreviewState.Unavailable
    return descriptor.use { fileDescriptor ->
        PdfRenderer(fileDescriptor).use { renderer ->
            if (renderer.pageCount <= 0) {
                DocumentPreviewState.Unavailable
            } else {
                renderer.openPage(0).use { page ->
                    var width = PDF_PREVIEW_WIDTH.toFloat()
                    var height = width * page.height.toFloat() / page.width.coerceAtLeast(1).toFloat()
                    if (height > PDF_PREVIEW_MAX_HEIGHT) {
                        val scale = PDF_PREVIEW_MAX_HEIGHT / height
                        width *= scale
                        height = PDF_PREVIEW_MAX_HEIGHT
                    }
                    val bitmap = Bitmap.createBitmap(
                        width.roundToInt().coerceAtLeast(1),
                        height.roundToInt().coerceAtLeast(1),
                        Bitmap.Config.ARGB_8888,
                    )
                    bitmap.eraseColor(android.graphics.Color.WHITE)
                    page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    DocumentPreviewState.Pdf(
                        bitmap = bitmap.asImageBitmap(),
                        pageCount = renderer.pageCount,
                    )
                }
            }
        }
    }
}

private fun loadTextPreview(context: Context, item: MediaItem): DocumentPreviewState {
    val input = openInput(context, item) ?: return DocumentPreviewState.Unavailable
    return input.use { stream ->
        val text = readLimited(stream, TEXT_PREVIEW_LIMIT_BYTES)
        if (text.isEmpty()) {
            DocumentPreviewState.Unavailable
        } else {
            DocumentPreviewState.Text(text)
        }
    }
}

private fun openDescriptor(
    context: Context,
    item: MediaItem,
): ParcelFileDescriptor? {
    return try {
        when (item.source) {
            MediaSource.DIRECT -> item.path?.let { path ->
                ParcelFileDescriptor.open(
                    File(path),
                    ParcelFileDescriptor.MODE_READ_ONLY,
                )
            }
            MediaSource.SAF -> item.uri?.let { uri ->
                context.contentResolver.openFileDescriptor(
                    android.net.Uri.parse(uri),
                    "r",
                )
            }
        }
    } catch (error: Exception) {
        Log.w(TAG, "Could not open ${item.name}", error)
        null
    }
}

private fun openInput(
    context: Context,
    item: MediaItem,
): InputStream? {
    return try {
        when (item.source) {
            MediaSource.DIRECT -> item.path?.let { path -> File(path).inputStream() }
            MediaSource.SAF -> item.uri?.let { uri ->
                context.contentResolver.openInputStream(android.net.Uri.parse(uri))
            }
        }
    } catch (error: Exception) {
        Log.w(TAG, "Could not open ${item.name}", error)
        null
    }
}

private fun readLimited(input: InputStream, limit: Int): String {
    val output = ByteArrayOutputStream()
    val buffer = ByteArray(8 * 1024)
    var remaining = limit
    while (remaining > 0) {
        val read = input.read(buffer, 0, minOf(buffer.size, remaining))
        if (read < 0) break
        output.write(buffer, 0, read)
        remaining -= read
    }
    return output.toString(Charsets.UTF_8.name())
}

private fun formatDuration(milliseconds: Long): String {
    val totalSeconds = (milliseconds.coerceAtLeast(0L)) / 1000L
    val hours = totalSeconds / 3600L
    val minutes = (totalSeconds % 3600L) / 60L
    val seconds = totalSeconds % 60L
    return if (hours > 0) {
        "%d:%02d:%02d".format(hours, minutes, seconds)
    } else {
        "%d:%02d".format(minutes, seconds)
    }
}

private const val TAG = "PreviewDialog"
private const val PDF_PREVIEW_WIDTH = 1024
private const val PDF_PREVIEW_MAX_HEIGHT = 2048f
private const val TEXT_PREVIEW_LIMIT_BYTES = 96 * 1024
private val TEXT_PREVIEW_EXTENSIONS = setOf("txt", "csv", "ics", "vcf")
