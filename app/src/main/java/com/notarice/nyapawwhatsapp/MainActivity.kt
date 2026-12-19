package com.notarice.nyapawwhatsapp

import android.content.res.Configuration
import android.content.res.Resources
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.notarice.nyapawwhatsapp.ui.CleanerViewModel
import com.notarice.nyapawwhatsapp.ui.WhatsAppCleanerApp
import com.notarice.nyapawwhatsapp.ui.theme.WhatsAppCleanerTheme
import com.notarice.nyapawwhatsapp.ui.withAppLanguage

class MainActivity : ComponentActivity() {
    private val viewModel: CleanerViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val darkMode = { resources: Resources ->
            resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK ==
                Configuration.UI_MODE_NIGHT_YES
        }
        // Android 8.0 does not support dark navigation-bar icons. Keep a
        // translucent dark scrim behind the white system buttons there; newer
        // versions can draw a transparent bar with dark (light theme) or light
        // (dark theme) icons. API 27+ receives real dark/light icon control.
        val lightNavigationScrim = if (Build.VERSION.SDK_INT == Build.VERSION_CODES.O) {
            Color.argb(0x99, 0x1B, 0x1B, 0x1B)
        } else {
            Color.TRANSPARENT
        }
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(
                lightScrim = Color.TRANSPARENT,
                darkScrim = Color.TRANSPARENT,
                detectDarkMode = darkMode,
            ),
            navigationBarStyle = SystemBarStyle.auto(
                lightScrim = lightNavigationScrim,
                darkScrim = Color.TRANSPARENT,
                detectDarkMode = darkMode,
            ),
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.isNavigationBarContrastEnforced = false
        }

        setContent {
            val preferences by viewModel.uiPreferences.collectAsStateWithLifecycle()
            val baseContext = LocalContext.current
            val systemLocales = LocalConfiguration.current.locales
            val systemLocale = if (systemLocales.size() > 0) systemLocales[0] else null
            val effectiveLanguage = preferences.appLanguage.resolve(systemLocale)
            val localizedContext = remember(baseContext, effectiveLanguage) {
                baseContext.withAppLanguage(effectiveLanguage)
            }
            val darkTheme = preferences.appearanceMode.resolveDark(isSystemInDarkTheme())

            CompositionLocalProvider(
                LocalContext provides localizedContext,
                LocalConfiguration provides localizedContext.resources.configuration,
            ) {
                WhatsAppCleanerTheme(darkTheme = darkTheme) {
                    WhatsAppCleanerApp(viewModel = viewModel)
                }
            }
        }
    }
}
