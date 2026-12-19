package com.notarice.nyapawwhatsapp.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.notarice.nyapawwhatsapp.R
import com.notarice.nyapawwhatsapp.data.AppLanguage
import com.notarice.nyapawwhatsapp.data.AppearanceMode
import com.notarice.nyapawwhatsapp.ui.preloadAboutImages

enum class HomeMenu {
    LANGUAGE,
    OVERFLOW,
}

/**
 * The two top-corner popovers used on Home. A single overlay owns both triggers
 * and one scrim so the language selector and the overflow menu never open at the
 * same time, while both reuse the same fade/scale/slide motion.
 */
@Composable
fun HomeTopMenus(
    openMenu: HomeMenu?,
    onMenuChange: (HomeMenu?) -> Unit,
    appearanceMode: AppearanceMode,
    appLanguage: AppLanguage,
    onAppearanceSelected: (AppearanceMode) -> Unit,
    onLanguageSelected: (AppLanguage) -> Unit,
    onAbout: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val locales = LocalConfiguration.current.locales
    val systemLocale = if (locales.size() > 0) locales[0] else null
    val effectiveLanguage = appLanguage.resolve(systemLocale)
    val context = LocalContext.current

    Box(modifier = modifier.fillMaxSize()) {
        AnimatedVisibility(
            visible = openMenu != null,
            enter = fadeIn(tween(POPOVER_SCRIM_ENTER_MS)),
            exit = fadeOut(tween(POPOVER_SCRIM_EXIT_MS)),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(Unit) {
                        detectTapGestures { onMenuChange(null) }
                    },
            )
        }

        LanguageTrigger(
            code = stringResource(effectiveLanguage.codeRes()),
            onClick = {
                onMenuChange(
                    if (openMenu == HomeMenu.LANGUAGE) null else HomeMenu.LANGUAGE,
                )
            },
            modifier = Modifier
                .align(Alignment.TopStart)
                .statusBarsPadding()
                .padding(top = 6.dp, start = 10.dp),
        )

        OverflowTrigger(
            onClick = {
                if (openMenu != HomeMenu.OVERFLOW) {
                    // Preload while the menu is opening, shortly before About
                    // can be tapped. This does not delay opening the menu.
                    preloadAboutImages(context)
                }
                onMenuChange(
                    if (openMenu == HomeMenu.OVERFLOW) null else HomeMenu.OVERFLOW,
                )
            },
            modifier = Modifier
                .align(Alignment.TopEnd)
                .statusBarsPadding()
                .padding(top = 6.dp, end = 10.dp),
        )

        AnimatedVisibility(
            visible = openMenu == HomeMenu.LANGUAGE,
            modifier = Modifier
                .align(Alignment.TopStart)
                .statusBarsPadding()
                .padding(top = 54.dp, start = 12.dp),
            enter = popoverEnterTransition(TransformOrigin(0f, 0f)),
            exit = popoverExitTransition(TransformOrigin(0f, 0f)),
        ) {
            LanguageMenuCard(
                effectiveLanguage = effectiveLanguage,
                onLanguageSelected = { language ->
                    onLanguageSelected(language)
                    onMenuChange(null)
                },
            )
        }

        AnimatedVisibility(
            visible = openMenu == HomeMenu.OVERFLOW,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .statusBarsPadding()
                .padding(top = 54.dp, end = 12.dp),
            enter = popoverEnterTransition(TransformOrigin(1f, 0f)),
            exit = popoverExitTransition(TransformOrigin(1f, 0f)),
        ) {
            OverflowMenuCard(
                appearanceMode = appearanceMode,
                onAppearanceSelected = { mode ->
                    onAppearanceSelected(mode)
                    onMenuChange(null)
                },
                onAbout = {
                    onMenuChange(null)
                    onAbout()
                },
            )
        }
    }
}

@Composable
private fun LanguageTrigger(
    code: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val contentColor = MaterialTheme.colorScheme.onBackground
    Box(
        modifier = modifier
            .height(44.dp)
            .clip(CircleShape)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = code,
            style = MaterialTheme.typography.titleMedium,
            color = contentColor,
            maxLines = 1,
        )
    }
}

@Composable
private fun OverflowTrigger(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val contentColor = MaterialTheme.colorScheme.onBackground
    Box(
        modifier = modifier
            .size(44.dp)
            .clip(CircleShape)
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = Icons.Outlined.MoreVert,
            contentDescription = stringResource(R.string.menu_more),
            tint = contentColor,
            modifier = Modifier.size(24.dp),
        )
    }
}

@Composable
private fun PopoverSurface(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(24.dp),
        color = colors.background,
        border = BorderStroke(1.dp, colors.outline.copy(alpha = 0.36f)),
    ) {
        Column(
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .padding(vertical = 8.dp),
            content = content,
        )
    }
}

private fun AppLanguage.codeRes(): Int = when (this) {
    AppLanguage.INDONESIAN -> R.string.language_code_indonesian
    else -> R.string.language_code_english
}

@Composable
private fun LanguageMenuCard(
    effectiveLanguage: AppLanguage,
    onLanguageSelected: (AppLanguage) -> Unit,
) {
    PopoverSurface(modifier = Modifier.width(160.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp)
                .selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            LanguageOption(
                code = stringResource(R.string.language_code_indonesian),
                selected = effectiveLanguage == AppLanguage.INDONESIAN,
                onClick = { onLanguageSelected(AppLanguage.INDONESIAN) },
                modifier = Modifier.weight(1f),
            )
            LanguageOption(
                code = stringResource(R.string.language_code_english),
                selected = effectiveLanguage == AppLanguage.ENGLISH,
                onClick = { onLanguageSelected(AppLanguage.ENGLISH) },
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun LanguageOption(
    code: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val contentColor = if (selected) Color.White else colors.onSurface
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(if (selected) colors.primary else Color.Transparent)
            .selectable(
                selected = selected,
                onClick = onClick,
                role = Role.RadioButton,
            )
            .padding(horizontal = 4.dp, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = code,
            style = MaterialTheme.typography.titleLarge,
            color = contentColor,
            maxLines = 1,
        )
    }
}

@Composable
private fun OverflowMenuCard(
    appearanceMode: AppearanceMode,
    onAppearanceSelected: (AppearanceMode) -> Unit,
    onAbout: () -> Unit,
) {
    val currentDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val selectedDark = appearanceMode.resolveDark(currentDark)
    PopoverSurface(
        modifier = Modifier
            .width(260.dp)
            .heightIn(max = 360.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp)
                .selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            ThemeModeOption(
                label = stringResource(R.string.menu_light_mode),
                icon = Icons.Outlined.LightMode,
                selected = !selectedDark,
                onClick = { onAppearanceSelected(AppearanceMode.LIGHT) },
                modifier = Modifier.weight(1f),
            )
            ThemeModeOption(
                label = stringResource(R.string.menu_dark_mode),
                icon = Icons.Outlined.DarkMode,
                selected = selectedDark,
                onClick = { onAppearanceSelected(AppearanceMode.DARK) },
                modifier = Modifier.weight(1f),
            )
        }
        Spacer(Modifier.height(6.dp))
        MenuDivider()
        MenuRow(
            label = stringResource(R.string.about_button),
            icon = Icons.Outlined.Info,
            onClick = onAbout,
        )
    }
}

@Composable
private fun ThemeModeOption(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val contentColor = if (selected) Color.White else colors.onSurface
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .background(if (selected) colors.primary else Color.Transparent)
            .selectable(
                selected = selected,
                onClick = onClick,
                role = Role.RadioButton,
            )
            .padding(horizontal = 8.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = contentColor,
            modifier = Modifier.size(24.dp),
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = contentColor,
            maxLines = 1,
        )
    }
}

@Composable
private fun MenuDivider() {
    HorizontalDivider(
        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
        thickness = 0.8.dp,
        color = MaterialTheme.colorScheme.outline.copy(alpha = 0.42f),
    )
}

@Composable
private fun MenuRow(
    label: String,
    icon: ImageVector,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val background = animateColorAsState(
        targetValue = if (pressed) {
            colors.surfaceVariant.copy(alpha = 0.55f)
        } else {
            Color.Transparent
        },
        animationSpec = tween(120),
        label = "menu-row-press",
    )

    Row(
        modifier = Modifier
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick,
            )
            .drawBehind { drawRect(background.value) }
            .padding(horizontal = 14.dp)
            .height(46.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = colors.onSurfaceVariant,
            modifier = Modifier.size(20.dp),
        )
        Spacer(Modifier.width(12.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = colors.onSurface,
            modifier = Modifier.weight(1f),
            maxLines = 1,
        )
    }
}
