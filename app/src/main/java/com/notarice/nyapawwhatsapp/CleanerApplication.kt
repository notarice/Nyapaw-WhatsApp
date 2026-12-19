package com.notarice.nyapawwhatsapp

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.decode.VideoFrameDecoder

/**
 * Coil is configured with the video frame decoder so video thumbnails are
 * produced lazily and cached by the same image pipeline as photos.
 */
class CleanerApplication : Application(), ImageLoaderFactory {
    override fun newImageLoader(): ImageLoader =
        ImageLoader.Builder(this)
            .components {
                add(VideoFrameDecoder.Factory())
            }
            .crossfade(true)
            .build()
}
