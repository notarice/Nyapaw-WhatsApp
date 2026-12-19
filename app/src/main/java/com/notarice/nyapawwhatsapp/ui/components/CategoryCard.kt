package com.notarice.nyapawwhatsapp.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.notarice.nyapawwhatsapp.R
import com.notarice.nyapawwhatsapp.data.CategorySummary
import com.notarice.nyapawwhatsapp.data.MediaCategory
import com.notarice.nyapawwhatsapp.ui.formatBytes
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun CategoryCard(
    categories: List<CategorySummary>,
    onCategoryClick: (MediaCategory) -> Unit,
    modifier: Modifier = Modifier,
    animateEntrance: Boolean = true,
) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(24.dp)
    val dark = colors.surface.luminance() < 0.5f

    // Rows fade and drift up one after another without changing the final
    // card height, so the page never jumps while the categories arrive.
    val progress = remember(categories) {
        List(categories.size) { Animatable(if (animateEntrance) 0f else 1f) }
    }
    LaunchedEffect(categories, animateEntrance) {
        if (!animateEntrance) return@LaunchedEffect
        progress.forEachIndexed { index, animation ->
            launch {
                delay(index * 55L)
                animation.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(
                        durationMillis = 340,
                        easing = FastOutSlowInEasing,
                    ),
                )
            }
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .shadow(
                elevation = if (dark) 2.dp else 5.dp,
                shape = shape,
                clip = false,
                ambientColor = Color.Black.copy(alpha = 0.07f),
                spotColor = Color.Black.copy(alpha = 0.10f),
            )
            .clip(shape)
            .background(colors.surface),
    ) {
        categories.forEachIndexed { index, summary ->
            val revealAnimation = progress.getOrNull(index)
            Column(
                modifier = if (revealAnimation != null) {
                    Modifier.graphicsLayer {
                        val reveal = revealAnimation.value
                        alpha = reveal
                        translationY = (1f - reveal) * 18.dp.toPx()
                    }
                } else {
                    Modifier
                },
            ) {
                if (index > 0) {
                    HorizontalDivider(
                        modifier = Modifier.padding(start = 56.dp, end = 20.dp),
                        thickness = 0.8.dp,
                        color = colors.outline.copy(alpha = 0.55f),
                    )
                }
                CategoryRow(
                    summary = summary,
                    onClick = { onCategoryClick(summary.category) },
                )
            }
        }
    }
}

@Composable
private fun CategoryRow(
    summary: CategorySummary,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val pressedBackground = animateColorAsState(
        targetValue = if (pressed) colors.surfaceVariant.copy(alpha = 0.65f) else Color.Transparent,
        animationSpec = tween(140),
        label = "category-row-press",
    )
    val files = pluralStringResource(R.plurals.file_count, summary.count, summary.count)
    val meta = stringResource(
        R.string.category_meta,
        files,
        formatBytes(summary.bytes),
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .drawBehind { drawRect(pressedBackground.value) }
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
            )
            .padding(horizontal = 18.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = summary.category.icon(),
            contentDescription = null,
            tint = colors.onSurface.copy(alpha = 0.9f),
            modifier = Modifier.size(23.dp),
        )
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = summary.category.displayLabel(),
                style = MaterialTheme.typography.titleMedium,
                color = colors.onSurface,
            )
            Spacer(Modifier.size(2.dp))
            Text(
                text = meta,
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
            )
        }
        Icon(
            imageVector = Icons.Outlined.ChevronRight,
            contentDescription = null,
            tint = colors.onSurfaceVariant.copy(alpha = 0.72f),
            modifier = Modifier.size(20.dp),
        )
    }
}
