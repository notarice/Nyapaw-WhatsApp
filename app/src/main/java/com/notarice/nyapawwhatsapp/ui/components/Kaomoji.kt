package com.notarice.nyapawwhatsapp.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

/**
 * Kaomoji that gently cycles between frames and sways while a long-running
 * operation is visible. The frames are string resources, so both languages
 * stay in the resource system.
 */
@Composable
fun AnimatedKaomoji(
    frames: List<String>,
    modifier: Modifier = Modifier,
    intervalMillis: Long = 760L,
) {
    var frameIndex by remember(frames) { mutableIntStateOf(0) }
    LaunchedEffect(frames) {
        if (frames.size <= 1) return@LaunchedEffect
        while (true) {
            delay(intervalMillis)
            frameIndex = (frameIndex + 1) % frames.size
        }
    }

    val transition = rememberInfiniteTransition(label = "kaomoji-sway")
    val rotation = transition.animateFloat(
        initialValue = -1.6f,
        targetValue = 1.6f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1500, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "kaomoji-rotation",
    )

    AnimatedContent(
        targetState = frames.getOrElse(frameIndex) { "" },
        transitionSpec = {
            (fadeIn(tween(240)) + slideInVertically(tween(260)) { height -> height / 5 }) togetherWith
                (fadeOut(tween(150)) + slideOutVertically(tween(180)) { height -> -height / 6 }) using
                SizeTransform(
                    clip = false,
                    sizeAnimationSpec = { _, _ -> snap() },
                )
        },
        label = "kaomoji-frame",
        contentAlignment = Alignment.Center,
        modifier = modifier.graphicsLayer { rotationZ = rotation.value },
    ) { frame ->
        Text(
            text = frame,
            style = MaterialTheme.typography.displaySmall.copy(
                fontWeight = FontWeight.Medium,
                letterSpacing = 0.6.sp,
            ),
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
fun StaticKaomoji(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = MaterialTheme.typography.displaySmall.copy(
            fontWeight = FontWeight.Medium,
            letterSpacing = 0.6.sp,
        ),
        color = MaterialTheme.colorScheme.onBackground,
        textAlign = TextAlign.Center,
        modifier = modifier,
    )
}
