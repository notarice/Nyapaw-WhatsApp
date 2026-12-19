package com.notarice.nyapawwhatsapp.ui.components

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.ui.graphics.TransformOrigin

internal const val POPOVER_ENTER_MS = 200
internal const val POPOVER_EXIT_MS = 180
internal const val POPOVER_SCRIM_ENTER_MS = 180
internal const val POPOVER_SCRIM_EXIT_MS = 160

/**
 * Shared motion for the top-right overflow menu and the top-left language
 * dropdown, so both popovers use the same lightweight fade/scale/slide timing.
 */
internal fun popoverEnterTransition(origin: TransformOrigin): EnterTransition =
    fadeIn(tween(POPOVER_ENTER_MS, easing = FastOutSlowInEasing)) +
        scaleIn(
            initialScale = 0.94f,
            animationSpec = tween(POPOVER_ENTER_MS, easing = FastOutSlowInEasing),
            transformOrigin = origin,
        ) +
        slideInVertically(
            initialOffsetY = { -it / 18 },
            animationSpec = tween(POPOVER_ENTER_MS, easing = FastOutSlowInEasing),
        )

internal fun popoverExitTransition(origin: TransformOrigin): ExitTransition =
    fadeOut(tween(POPOVER_EXIT_MS, easing = FastOutSlowInEasing)) +
        scaleOut(
            targetScale = 0.96f,
            animationSpec = tween(POPOVER_EXIT_MS, easing = FastOutSlowInEasing),
            transformOrigin = origin,
        ) +
        slideOutVertically(
            targetOffsetY = { -it / 22 },
            animationSpec = tween(POPOVER_EXIT_MS, easing = FastOutSlowInEasing),
        )
