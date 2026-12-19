package com.notarice.nyapawwhatsapp.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

/**
 * A precise 40dp toggle target around a 24dp check circle. Checked means the
 * file is selected for deletion. Callers place this as a sibling overlay on top
 * of a thumbnail, so tapping the rest of the thumbnail opens the preview
 * instead of changing the selection.
 */
@Composable
fun SelectionCheckbox(
    checked: Boolean,
    onCheckedChange: () -> Unit,
    contentDescription: String,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val interactionSource = remember { MutableInteractionSource() }
    val background = animateColorAsState(
        targetValue = if (checked) colors.primary else Color.Black.copy(alpha = 0.32f),
        animationSpec = tween(180),
        label = "selection-background",
    )
    val borderColor = animateColorAsState(
        targetValue = if (checked) colors.primary else Color.White.copy(alpha = 0.96f),
        animationSpec = tween(180),
        label = "selection-border",
    )

    Box(
        modifier = modifier
            .size(40.dp)
            .toggleable(
                value = checked,
                interactionSource = interactionSource,
                indication = null,
                role = Role.Checkbox,
                onValueChange = { onCheckedChange() },
            )
            .semantics { this.contentDescription = contentDescription },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(24.dp)
                .clip(CircleShape)
                .drawBehind {
                    val strokeWidth = 1.5.dp.toPx()
                    drawCircle(color = background.value)
                    drawCircle(
                        color = borderColor.value,
                        radius = (size.minDimension - strokeWidth) / 2f,
                        style = Stroke(width = strokeWidth),
                    )
                },
            contentAlignment = Alignment.Center,
        ) {
            AnimatedVisibility(
                visible = checked,
                enter = fadeIn(tween(140)) + scaleIn(tween(180), initialScale = 0.55f),
                exit = fadeOut(tween(100)) + scaleOut(tween(120), targetScale = 0.75f),
            ) {
                Icon(
                    imageVector = Icons.Outlined.Check,
                    contentDescription = null,
                    tint = colors.onPrimary,
                    modifier = Modifier.size(15.dp),
                )
            }
        }
    }
}
