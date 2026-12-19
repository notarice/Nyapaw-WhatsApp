package com.notarice.nyapawwhatsapp.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import com.notarice.nyapawwhatsapp.ui.findActivity

private val LightColors = lightColorScheme(
    primary = LightPink,
    onPrimary = Color.White,
    primaryContainer = LightPinkContainer,
    onPrimaryContainer = LightOnPinkContainer,
    secondary = Color(0xFFB45A7D),
    onSecondary = Color.White,
    background = LightBackground,
    onBackground = LightOnBackground,
    surface = LightSurface,
    onSurface = LightOnBackground,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = LightOnSurfaceVariant,
    outline = LightOutline,
    outlineVariant = LightOutline,
    error = LightError,
    onError = Color.White,
    errorContainer = LightErrorContainer,
    onErrorContainer = LightOnErrorContainer,
    scrim = Color.Black,
    surfaceTint = Color.Transparent,
)

private val DarkColors = darkColorScheme(
    primary = DarkPink,
    onPrimary = Color(0xFF320D1D),
    primaryContainer = DarkPinkContainer,
    onPrimaryContainer = DarkOnPinkContainer,
    secondary = Color(0xFFD3A3B7),
    onSecondary = Color(0xFF2E1420),
    background = DarkBackground,
    onBackground = DarkOnBackground,
    surface = DarkSurface,
    onSurface = DarkOnBackground,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = DarkOnSurfaceVariant,
    outline = DarkOutline,
    outlineVariant = DarkOutline,
    error = DarkError,
    onError = Color(0xFF3B0A17),
    errorContainer = DarkErrorContainer,
    onErrorContainer = DarkOnErrorContainer,
    scrim = Color.Black,
    surfaceTint = Color.Transparent,
)

@Composable
fun WhatsAppCleanerTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val colors = if (darkTheme) DarkColors else LightColors
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = view.context.findActivity()?.window ?: return@SideEffect
            // API 26 cannot render dark navigation-bar buttons, so the light
            // theme uses a translucent dark scrim there instead of a
            // transparent bar (which would leave white buttons on a light
            // background). API 27+ supports icon appearance control.
            val legacyLightNavigation = Build.VERSION.SDK_INT == Build.VERSION_CODES.O && !darkTheme
            window.statusBarColor = Color.Transparent.toArgb()
            window.navigationBarColor = if (legacyLightNavigation) {
                Color(0x991B1B1B).toArgb()
            } else {
                Color.Transparent.toArgb()
            }
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = !darkTheme
            controller.isAppearanceLightNavigationBars = !darkTheme && !legacyLightNavigation
        }
    }

    MaterialTheme(
        colorScheme = colors,
        typography = AppTypography,
        content = content,
    )
}
