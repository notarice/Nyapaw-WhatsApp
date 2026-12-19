package com.notarice.nyapawwhatsapp.ui

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.core.content.FileProvider
import com.notarice.nyapawwhatsapp.BuildConfig
import com.notarice.nyapawwhatsapp.R
import com.notarice.nyapawwhatsapp.data.MediaItem
import com.notarice.nyapawwhatsapp.data.MediaSource
import com.notarice.nyapawwhatsapp.data.mediaUri
import java.io.File

/**
 * Hands a document or other file to an installed viewer. Direct-scan files are
 * shared read-only through the FileProvider; SAF files already have a grant.
 */
fun openMediaExternally(context: Context, item: MediaItem) {
    val uri: Uri = when (item.source) {
        MediaSource.DIRECT -> {
            val path = item.path
            if (path == null) {
                Toast.makeText(context, R.string.open_failed, Toast.LENGTH_SHORT).show()
                return
            }
            try {
                FileProvider.getUriForFile(
                    context,
                    "${BuildConfig.APPLICATION_ID}.fileprovider",
                    File(path),
                )
            } catch (error: IllegalArgumentException) {
                Toast.makeText(context, R.string.open_failed, Toast.LENGTH_SHORT).show()
                return
            }
        }
        MediaSource.SAF -> item.mediaUri()
    } ?: run {
        Toast.makeText(context, R.string.open_failed, Toast.LENGTH_SHORT).show()
        return
    }

    val intent = Intent(Intent.ACTION_VIEW).apply {
        setDataAndType(uri, item.mime.ifBlank { "*/*" })
        clipData = ClipData.newRawUri(item.name, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    try {
        context.startActivity(intent)
    } catch (error: ActivityNotFoundException) {
        Toast.makeText(context, R.string.open_no_app, Toast.LENGTH_SHORT).show()
    } catch (error: Exception) {
        Toast.makeText(context, R.string.open_failed, Toast.LENGTH_SHORT).show()
    }
}
