package com.notarice.nyapawwhatsapp.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.StartOffset
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.notarice.nyapawwhatsapp.BuildConfig
import com.notarice.nyapawwhatsapp.R
import com.notarice.nyapawwhatsapp.ui.AboutArtPadding
import com.notarice.nyapawwhatsapp.ui.AboutArtSize
import com.notarice.nyapawwhatsapp.ui.AboutIconSize
import com.notarice.nyapawwhatsapp.ui.aboutArtRequest
import com.notarice.nyapawwhatsapp.ui.aboutIconRequest
import kotlinx.coroutines.delay

private const val AboutBubbleEnterFadeMs = 180
private const val AboutBubbleExitFadeMs = 100

@Composable
fun AboutScreen(
    onBack: () -> Unit,
    transitionDurationMs: Int,
    modifier: Modifier = Modifier,
) {
    var bubblesVisible by remember { mutableStateOf(false) }
    var leaving by remember { mutableStateOf(false) }
    LaunchedEffect(transitionDurationMs) {
        delay(transitionDurationMs.toLong())
        if (!leaving) {
            bubblesVisible = true
        }
    }
    val requestBack: () -> Unit = {
        if (!leaving) {
            leaving = true
            bubblesVisible = false
            onBack()
        }
    }
    BackHandler(enabled = true) {
        if (!leaving) {
            requestBack()
        }
    }

    val colors = MaterialTheme.colorScheme
    val context = LocalContext.current
    val density = LocalDensity.current
    val iconPx = with(density) { AboutIconSize.roundToPx() }
    val artPx = with(density) {
        (AboutArtSize - AboutArtPadding - AboutArtPadding).roundToPx()
    }
    val appIconRequest = remember(context, iconPx) {
        aboutIconRequest(context, iconPx)
    }
    val artRequest = remember(context, artPx) {
        aboutArtRequest(context, artPx)
    }
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background),
    ) {
        AnimatedVisibility(
            visible = bubblesVisible,
            modifier = Modifier.fillMaxSize(),
            enter = fadeIn(tween(AboutBubbleEnterFadeMs)),
            exit = fadeOut(tween(AboutBubbleExitFadeMs)),
        ) {
            BubbleField(modifier = Modifier.fillMaxSize())
        }
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
                    .padding(start = 8.dp, end = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = requestBack, enabled = !leaving) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                        contentDescription = stringResource(R.string.back_button),
                        tint = colors.onBackground,
                    )
                }
                Text(
                    text = stringResource(R.string.about_title),
                    style = MaterialTheme.typography.titleLarge,
                    color = colors.onBackground,
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 28.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Spacer(Modifier.height(6.dp))
                AsyncImage(
                    model = appIconRequest,
                    contentDescription = null,
                    modifier = Modifier
                        .size(AboutIconSize)
                        .shadow(
                            elevation = 16.dp,
                            shape = RoundedCornerShape(24.dp),
                            clip = false,
                            ambientColor = Color.Black.copy(alpha = 0.12f),
                            spotColor = Color.Black.copy(alpha = 0.16f),
                        ),
                    contentScale = ContentScale.Fit,
                )
                Spacer(Modifier.height(16.dp))
                Text(
                    text = stringResource(R.string.app_name),
                    style = MaterialTheme.typography.headlineSmall,
                    color = colors.onBackground,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(22.dp))

                Box(
                    modifier = Modifier
                        .size(AboutArtSize)
                        .shadow(
                            elevation = 20.dp,
                            shape = RoundedCornerShape(26.dp),
                            clip = false,
                            ambientColor = Color.Black.copy(alpha = 0.13f),
                            spotColor = Color.Black.copy(alpha = 0.18f),
                        )
                        .clip(RoundedCornerShape(26.dp))
                        .background(Color(0xFFFFFEFE))
                        .padding(AboutArtPadding),
                ) {
                    AsyncImage(
                        model = artRequest,
                        contentDescription = stringResource(R.string.about_art_description),
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize(),
                    )
                }

                Spacer(Modifier.height(24.dp))
                CreditBlock(
                    title = stringResource(R.string.about_by),
                    subtitle = stringResource(R.string.about_by_subtitle),
                )
                Spacer(Modifier.height(16.dp))
                CreditBlock(
                    title = stringResource(R.string.about_crafted),
                    subtitle = stringResource(R.string.about_crafted_subtitle),
                )
                Spacer(Modifier.height(16.dp))
                CreditBlock(
                    title = stringResource(R.string.about_tanuki),
                    subtitle = stringResource(R.string.about_tanuki_subtitle),
                    extraSubtitle = stringResource(R.string.about_tanuki_help),
                )
                Spacer(Modifier.height(16.dp))
                CreditBlock(
                    title = stringResource(R.string.about_built),
                    subtitle = stringResource(R.string.about_built_subtitle),
                )
                Spacer(Modifier.height(24.dp))
                Text(
                    text = stringResource(R.string.about_version, BuildConfig.VERSION_NAME),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(7.dp))
                Text(
                    text = stringResource(R.string.about_copyright),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(28.dp))
            }
        }
    }
}

@Composable
private fun CreditBlock(
    title: String,
    subtitle: String,
    extraSubtitle: String? = null,
) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
        color = MaterialTheme.colorScheme.onBackground,
        textAlign = TextAlign.Center,
    )
    Spacer(Modifier.height(4.dp))
    HeartAccentText(subtitle)
    if (extraSubtitle != null) {
        Spacer(Modifier.height(2.dp))
        HeartAccentText(extraSubtitle)
    }
}

/** Keep the pink heart accent that was previously part of the Serica credit. */
@Composable
private fun HeartAccentText(text: String) {
    val accent = MaterialTheme.colorScheme.primary
    val styled = remember(text, accent) {
        buildAnnotatedString {
            val marker = text.lastIndexOf("<3")
            if (marker >= 0) {
                append(text.substring(0, marker))
                withStyle(SpanStyle(color = accent, fontWeight = FontWeight.SemiBold)) {
                    append(text.substring(marker))
                }
            } else {
                append(text)
            }
        }
    }
    Text(
        text = styled,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
    )
}

private data class BubbleSpec(
    val centerX: Float,
    val centerY: Float,
    val size: Dp,
    val driftX: Dp,
    val driftY: Dp,
    val durationX: Int,
    val durationY: Int,
    val startOffsetMs: Int,
    val alpha: Float,
)

/** Exactly five flat, translucent pink bubbles behind the About content. */
@Composable
private fun BubbleField(modifier: Modifier = Modifier) {
    val specs = remember {
        listOf(
            BubbleSpec(0.90f, 0.18f, 64.dp, 28.dp, 38.dp, 11_000, 14_500, 350, 0.13f),
            BubbleSpec(0.06f, 0.35f, 92.dp, 26.dp, 44.dp, 14_000, 10_500, 1_500, 0.10f),
            BubbleSpec(0.92f, 0.62f, 46.dp, 22.dp, 40.dp, 9_000, 12_500, 700, 0.17f),
            BubbleSpec(0.14f, 0.78f, 82.dp, 34.dp, 28.dp, 15_000, 13_000, 2_400, 0.10f),
            BubbleSpec(0.82f, 0.94f, 104.dp, 40.dp, 30.dp, 17_000, 11_500, 900, 0.11f),
        )
    }
    val transition = rememberInfiniteTransition(label = "about-bubbles")
    val color = MaterialTheme.colorScheme.primary

    BoxWithConstraints(modifier = modifier) {
        specs.forEachIndexed { index, spec ->
            val driftX = transition.animateFloat(
                initialValue = -1f,
                targetValue = 1f,
                animationSpec = infiniteRepeatable(
                    animation = tween(spec.durationX, easing = LinearEasing),
                    repeatMode = RepeatMode.Reverse,
                    initialStartOffset = StartOffset(spec.startOffsetMs),
                ),
                label = "bubble-x-$index",
            )
            val driftY = transition.animateFloat(
                initialValue = -1f,
                targetValue = 1f,
                animationSpec = infiniteRepeatable(
                    animation = tween(spec.durationY, easing = LinearEasing),
                    repeatMode = RepeatMode.Reverse,
                    initialStartOffset = StartOffset(spec.startOffsetMs + 300),
                ),
                label = "bubble-y-$index",
            )
            val baseX = maxWidth * spec.centerX - spec.size / 2
            val baseY = maxHeight * spec.centerY - spec.size / 2
            Box(
                modifier = Modifier
                    .offset(x = baseX, y = baseY)
                    .size(spec.size)
                    .graphicsLayer {
                        translationX = spec.driftX.toPx() * driftX.value
                        translationY = spec.driftY.toPx() * driftY.value
                    }
                    .background(color.copy(alpha = spec.alpha), CircleShape),
            )
        }
    }
}
