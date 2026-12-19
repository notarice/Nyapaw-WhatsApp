package com.notarice.nyapawwhatsapp.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Single glass capsule used for the category detail Back action. */
@Composable
fun FloatingGlassCapsule(
    label: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val light = colors.surface.luminance() > 0.5f
    val background = colors.surface.copy(alpha = if (light) 0.86f else 0.92f)
    val border = if (light) Color.White.copy(alpha = 0.88f) else colors.outline.copy(alpha = 0.55f)
    CapsuleButton(
        label = label,
        icon = icon,
        onClick = onClick,
        background = background,
        foreground = colors.onSurface,
        border = border,
        modifier = modifier,
    )
}

/** Solid pink capsule for a primary action such as Done or Choose folder. */
@Composable
fun PrimaryCapsuleButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
) {
    val colors = MaterialTheme.colorScheme
    CapsuleButton(
        label = label,
        icon = icon,
        onClick = onClick,
        background = colors.primary,
        foreground = colors.onPrimary,
        border = null,
        modifier = modifier,
    )
}

/**
 * Compact outlined icon action used by Scan and Clean. The visible label is
 * intentionally omitted; [contentDescription] keeps the action accessible.
 */
@Composable
fun OutlinedPillButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    PillButton(
        label = null,
        icon = icon,
        onClick = onClick,
        modifier = modifier,
        contentDescription = contentDescription,
        horizontalPadding = 16.dp,
        height = 50.dp,
    )
}

@Composable
internal fun PillButton(
    label: String?,
    icon: ImageVector?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
    active: Boolean = false,
    enabled: Boolean = true,
    horizontalPadding: Dp = 20.dp,
    height: Dp = 46.dp,
    showBorder: Boolean = true,
) {
    val colors = MaterialTheme.colorScheme
    val dark = colors.background.luminance() < 0.5f
    val neutral = if (dark) Color.White else colors.onBackground
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val pressedActive = enabled && pressed
    val filled = active || pressedActive
    val background by animateColorAsState(
        targetValue = if (filled) colors.primary else Color.Transparent,
        animationSpec = tween(PILL_COLOR_ANIMATION_MS),
        label = "pill-background",
    )
    val foreground by animateColorAsState(
        targetValue = when {
            filled -> Color.White
            enabled -> neutral
            else -> neutral.copy(alpha = 0.38f)
        },
        animationSpec = tween(PILL_COLOR_ANIMATION_MS),
        label = "pill-foreground",
    )
    val outline by animateColorAsState(
        targetValue = when {
            filled -> colors.primary
            enabled -> neutral
            else -> neutral.copy(alpha = 0.30f)
        },
        animationSpec = tween(PILL_COLOR_ANIMATION_MS),
        label = "pill-outline",
    )
    val scale = animateFloatAsState(
        targetValue = if (pressedActive) 0.97f else 1f,
        animationSpec = tween(120),
        label = "pill-scale",
    )

    Box(
        modifier = modifier
            .graphicsLayer {
                scaleX = scale.value
                scaleY = scale.value
            }
            .clip(CircleShape)
            .background(background)
            .then(
                if (showBorder) {
                    Modifier.border(1.dp, outline, CircleShape)
                } else {
                    Modifier
                },
            )
            .then(
                if (label == null && contentDescription != null) {
                    Modifier.semantics { this.contentDescription = contentDescription }
                } else {
                    Modifier
                },
            )
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
            )
            .padding(horizontal = horizontalPadding)
            .height(height),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = foreground,
                    modifier = Modifier.size(18.dp),
                )
                if (label != null) {
                    Spacer(Modifier.width(7.dp))
                }
            }
            if (label != null) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelLarge,
                    color = foreground,
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
    }
}

private const val PILL_COLOR_ANIMATION_MS = 170

@Composable
private fun CapsuleButton(
    label: String,
    icon: ImageVector?,
    onClick: () -> Unit,
    background: Color,
    foreground: Color,
    border: Color?,
    modifier: Modifier = Modifier,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale = animateFloatAsState(
        targetValue = if (pressed) 0.96f else 1f,
        animationSpec = tween(120),
        label = "capsule-button-scale",
    )

    Box(
        modifier = modifier
            .graphicsLayer {
                scaleX = scale.value
                scaleY = scale.value
            }
            .shadow(
                elevation = 18.dp,
                shape = CircleShape,
                clip = false,
                ambientColor = Color.Black.copy(alpha = 0.10f),
                spotColor = Color.Black.copy(alpha = 0.16f),
            )
            .clip(CircleShape)
            .background(background)
            .then(if (border != null) Modifier.border(1.dp, border, CircleShape) else Modifier)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick,
            )
            .padding(horizontal = 26.dp)
            .height(50.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = foreground,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(8.dp))
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = foreground,
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}
