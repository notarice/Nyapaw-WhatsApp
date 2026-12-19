package com.notarice.nyapawwhatsapp.ui

import android.content.Context
import androidx.compose.ui.unit.dp
import coil.imageLoader
import coil.request.ImageRequest
import com.notarice.nyapawwhatsapp.R
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.roundToInt

internal val AboutIconSize = 90.dp
internal val AboutArtSize = 176.dp
internal val AboutArtPadding = 5.dp

private val aboutPreloadStarted = AtomicBoolean(false)

internal fun aboutIconRequest(context: Context, iconPx: Int): ImageRequest =
    ImageRequest.Builder(context)
        .data(R.drawable.ic_whatsapp_cleaner)
        .size(iconPx)
        .crossfade(false)
        .build()

internal fun aboutArtRequest(context: Context, artPx: Int): ImageRequest =
    ImageRequest.Builder(context)
        .data(R.drawable.notarice_spica)
        .size(artPx)
        .crossfade(false)
        .build()

/**
 * Decodes the About artwork before the first slide so the transition does not
 * also have to initialize Coil and decode the 1.6 MB source bitmap. Both
 * requests mirror AboutScreen's requests, making the transition a memory-cache
 * hit. The guard prevents a startup warm-up and an overflow-menu tap from
 * scheduling the same decode twice.
 */
internal fun preloadAboutImages(context: Context) {
    if (!aboutPreloadStarted.compareAndSet(false, true)) return

    val density = context.resources.displayMetrics.density
    val iconPx = (AboutIconSize.value * density).roundToInt()
    val artPx = ((AboutArtSize - AboutArtPadding - AboutArtPadding).value * density).roundToInt()
    val loader = context.imageLoader
    loader.enqueue(aboutIconRequest(context, iconPx))
    loader.enqueue(aboutArtRequest(context, artPx))
}
