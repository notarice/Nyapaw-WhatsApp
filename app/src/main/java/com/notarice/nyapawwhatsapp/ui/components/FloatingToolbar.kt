package com.notarice.nyapawwhatsapp.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.notarice.nyapawwhatsapp.R

private val NavItemHeight = 46.dp
private val NavContainerPadding = 4.dp

/** Height of the wrapped pill, shared with the layout that places actions above it. */
internal val FloatingNavHeight = NavItemHeight + NavContainerPadding + NavContainerPadding

/**
 * Compact floating bottom navigation. The wrapped navigation pills stay centered
 * above the bottom insets, inside a filled capsule that matches the supplied
 * floating-bar reference: a dark/light surface with a soft edge, a pink active
 * tab, and no per-tab outlines. Navigation never triggers scanning or cleaning;
 * those remain explicit action buttons.
 */
@Composable
fun FloatingToolbar(
    showClean: Boolean,
    scanActive: Boolean,
    scanEnabled: Boolean,
    onScanTab: () -> Unit,
    cleanActive: Boolean,
    cleanEnabled: Boolean,
    onCleanTab: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val configuration = LocalConfiguration.current
    val fontScale = LocalDensity.current.fontScale
    val compact = configuration.screenWidthDp < 360 || fontScale > 1.05f
    val horizontalPadding = if (compact) 14.dp else 20.dp

    val colors = MaterialTheme.colorScheme
    val outline = colors.outline.copy(alpha = 0.45f)

    Box(
        modifier = modifier
            .shadow(
                elevation = 6.dp,
                shape = CircleShape,
                clip = false,
                ambientColor = Color.Black.copy(alpha = 0.08f),
                spotColor = Color.Black.copy(alpha = 0.12f),
            )
            .clip(CircleShape)
            .background(colors.surface)
            .border(1.dp, outline, CircleShape)
            .padding(NavContainerPadding),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PillButton(
                label = stringResource(R.string.scan_button),
                icon = null,
                onClick = onScanTab,
                active = scanActive,
                enabled = scanEnabled,
                horizontalPadding = horizontalPadding,
                height = NavItemHeight,
                showBorder = false,
            )
            AnimatedVisibility(
                visible = showClean,
                enter = fadeIn(tween(200)) +
                    expandHorizontally(
                        animationSpec = tween(340, easing = FastOutSlowInEasing),
                        expandFrom = Alignment.Start,
                    ),
                exit = fadeOut(tween(140)) +
                    shrinkHorizontally(
                        animationSpec = tween(260, easing = FastOutSlowInEasing),
                        shrinkTowards = Alignment.Start,
                    ),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Spacer(Modifier.width(10.dp))
                    PillButton(
                        label = stringResource(R.string.clean_button),
                        icon = null,
                        onClick = onCleanTab,
                        active = cleanActive,
                        enabled = cleanEnabled,
                        horizontalPadding = horizontalPadding,
                        height = NavItemHeight,
                        showBorder = false,
                    )
                }
            }
        }
    }
}
