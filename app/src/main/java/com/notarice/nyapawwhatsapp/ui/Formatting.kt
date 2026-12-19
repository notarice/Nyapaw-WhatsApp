package com.notarice.nyapawwhatsapp.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import com.notarice.nyapawwhatsapp.data.MediaItem
import java.text.NumberFormat
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

/** Human-readable storage size using the app's selected language. */
@Composable
fun formatBytes(bytes: Long): String {
    val locale = rememberLocale()
    return remember(bytes, locale) { formatBytes(bytes, locale) }
}

internal fun formatBytes(bytes: Long, locale: Locale): String {
    if (bytes < 1024) {
        return "${NumberFormat.getIntegerInstance(locale).format(bytes)} B"
    }
    var value = bytes.toDouble()
    var unitIndex = -1
    val units = listOf("KB", "MB", "GB", "TB")
    while (value >= 1024.0 && unitIndex < units.lastIndex) {
        value /= 1024.0
        unitIndex += 1
    }
    val format = NumberFormat.getNumberInstance(locale).apply {
        minimumFractionDigits = 0
        maximumFractionDigits = when {
            value >= 100 -> 0
            else -> 1
        }
    }
    return "${format.format(value)} ${units[unitIndex]}"
}

fun formatDate(seconds: Long, locale: Locale): String {
    if (seconds <= 0) return ""
    return Instant.ofEpochSecond(seconds)
        .atZone(ZoneId.systemDefault())
        .format(
            DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale),
        )
}

/** Upper-case extension is enough metadata for the list rows. */
fun typeLabel(item: MediaItem): String {
    val extension = item.name.substringAfterLast('.', "")
        .takeIf { it.isNotEmpty() && it.length <= 6 }
    if (extension != null) return extension.uppercase(Locale.getDefault())
    return item.mime.substringAfter('/', "FILE").uppercase(Locale.getDefault())
}

@Composable
fun rememberLocale(): Locale {
    val configuration = LocalConfiguration.current
    return remember(configuration) { configuration.locales[0] }
}
