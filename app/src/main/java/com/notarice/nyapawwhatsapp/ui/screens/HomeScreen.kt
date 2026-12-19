package com.notarice.nyapawwhatsapp.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CleaningServices
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.notarice.nyapawwhatsapp.R
import com.notarice.nyapawwhatsapp.data.AppLanguage
import com.notarice.nyapawwhatsapp.data.AppearanceMode
import com.notarice.nyapawwhatsapp.data.CleanResult
import com.notarice.nyapawwhatsapp.data.EmptyResultsKind
import com.notarice.nyapawwhatsapp.data.HomePhase
import com.notarice.nyapawwhatsapp.data.MediaCategory
import com.notarice.nyapawwhatsapp.data.UiPreferences
import com.notarice.nyapawwhatsapp.ui.CleanerUiState
import com.notarice.nyapawwhatsapp.ui.HomeTab
import com.notarice.nyapawwhatsapp.ui.components.AnimatedKaomoji
import com.notarice.nyapawwhatsapp.ui.components.CategoryCard
import com.notarice.nyapawwhatsapp.ui.components.FloatingNavHeight
import com.notarice.nyapawwhatsapp.ui.components.FloatingToolbar
import com.notarice.nyapawwhatsapp.ui.components.HomeMenu
import com.notarice.nyapawwhatsapp.ui.components.HomeTopMenus
import com.notarice.nyapawwhatsapp.ui.components.OutlinedPillButton
import com.notarice.nyapawwhatsapp.ui.components.PrimaryCapsuleButton
import com.notarice.nyapawwhatsapp.ui.components.StaticKaomoji
import com.notarice.nyapawwhatsapp.ui.formatBytes
import kotlin.math.roundToInt

private val FloatingNavBottomMargin = 18.dp
private val FloatingNavContentGap = 12.dp
private val FloatingNavContentInset =
    FloatingNavHeight + FloatingNavBottomMargin + FloatingNavContentGap
private val ActionNavGap = 10.dp
private val BottomActionClearance = 64.dp
private val StateKaomojiGap = 28.dp

@Composable
fun HomeScreen(
    state: CleanerUiState,
    preferences: UiPreferences,
    onScan: () -> Unit,
    onClean: () -> Unit,
    onTabSelected: (HomeTab) -> Unit,
    onToggleAllSelection: () -> Unit,
    onAppearanceSelected: (AppearanceMode) -> Unit,
    onLanguageSelected: (AppLanguage) -> Unit,
    onAbout: () -> Unit,
    onCategoryClick: (MediaCategory) -> Unit,
    onChooseFolder: () -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var openMenu by remember { mutableStateOf<HomeMenu?>(null) }
    val cleanTabAvailable = state.phase == HomePhase.RESULTS ||
        state.phase == HomePhase.CLEANING
    val showScanAction = !state.showCleanConfirmation &&
        (state.phase == HomePhase.READY ||
            (state.phase == HomePhase.RESULTS && state.selectedTab == HomeTab.SCAN))
    val showCleanAction = state.phase == HomePhase.RESULTS &&
        state.selectedTab == HomeTab.CLEAN &&
        state.candidateCount > 0 &&
        !state.showCleanConfirmation
    val showBottomAction = showScanAction || showCleanAction
    // Language and overflow controls belong to the Scan side of Home only.
    val showTopMenus = state.phase == HomePhase.READY ||
        state.phase == HomePhase.SCANNING ||
        (state.phase == HomePhase.RESULTS && state.selectedTab == HomeTab.SCAN)

    LaunchedEffect(showTopMenus) {
        if (!showTopMenus) openMenu = null
    }

    BackHandler(
        enabled = openMenu != null ||
            state.phase == HomePhase.CLEANING ||
            state.phase == HomePhase.CLEANED,
    ) {
        when {
            openMenu != null -> openMenu = null
            state.phase == HomePhase.CLEANED -> onDone()
            // CLEANING intentionally keeps the user on the progress screen.
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(bottom = FloatingNavContentInset),
        ) {
            when (state.phase) {
                HomePhase.READY -> ReadyContent()
                HomePhase.SCANNING -> ScanningContent()
                HomePhase.RESULTS -> HomeTabPager(
                    state = state,
                    selectedTab = state.selectedTab,
                    onTabSelected = onTabSelected,
                    onToggleAllSelection = onToggleAllSelection,
                    onCategoryClick = onCategoryClick,
                    onChooseFolder = onChooseFolder,
                    reserveCleanActionSpace = showCleanAction,
                )
                HomePhase.CLEANING -> CleaningContent(state)
                HomePhase.CLEANED -> CleanedContent(state.cleanResult)
            }
        }

        if (state.phase != HomePhase.CLEANED) {
            // The navigation stays fixed at the bottom while action visibility
            // only grows the overlay upward; nav never shifts with selection.
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = FloatingNavBottomMargin),
            ) {
                FloatingToolbar(
                    showClean = cleanTabAvailable,
                    scanActive = state.selectedTab == HomeTab.SCAN || !cleanTabAvailable,
                    scanEnabled = state.phase == HomePhase.READY ||
                        state.phase == HomePhase.RESULTS,
                    onScanTab = { onTabSelected(HomeTab.SCAN) },
                    cleanActive = state.selectedTab == HomeTab.CLEAN && cleanTabAvailable,
                    cleanEnabled = state.phase == HomePhase.RESULTS,
                    onCleanTab = { onTabSelected(HomeTab.CLEAN) },
                    modifier = Modifier.align(Alignment.BottomCenter),
                )
                if (showBottomAction) {
                    OutlinedPillButton(
                        icon = if (showScanAction) {
                            Icons.Outlined.CleaningServices
                        } else {
                            Icons.Outlined.DeleteSweep
                        },
                        contentDescription = stringResource(
                            if (showScanAction) R.string.scan_button else R.string.clean_button,
                        ),
                        onClick = if (showScanAction) onScan else onClean,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = FloatingNavHeight + ActionNavGap),
                    )
                }
            }
        } else {
            PrimaryCapsuleButton(
                label = stringResource(R.string.done_button),
                onClick = onDone,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(top = 8.dp, bottom = 22.dp),
            )
        }

        if (showTopMenus) {
            HomeTopMenus(
                openMenu = openMenu,
                onMenuChange = { openMenu = it },
                appearanceMode = preferences.appearanceMode,
                appLanguage = preferences.appLanguage,
                onAppearanceSelected = onAppearanceSelected,
                onLanguageSelected = onLanguageSelected,
                onAbout = onAbout,
            )
        }
    }
}

@Composable
private fun HomeTabPager(
    state: CleanerUiState,
    selectedTab: HomeTab,
    onTabSelected: (HomeTab) -> Unit,
    onToggleAllSelection: () -> Unit,
    onCategoryClick: (MediaCategory) -> Unit,
    onChooseFolder: () -> Unit,
    reserveCleanActionSpace: Boolean,
) {
    val pagerState = rememberPagerState(
        initialPage = selectedTab.ordinal,
        pageCount = { HomeTab.entries.size },
    )
    LaunchedEffect(selectedTab) {
        val target = selectedTab.ordinal
        if (pagerState.currentPage != target) {
            pagerState.animateScrollToPage(target)
        }
    }
    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.settledPage }.collect { page ->
            onTabSelected(HomeTab.entries[page])
        }
    }

    HorizontalPager(
        state = pagerState,
        modifier = Modifier.fillMaxSize(),
        beyondViewportPageCount = 0,
        userScrollEnabled = state.phase == HomePhase.RESULTS,
    ) { page ->
        when (HomeTab.entries[page]) {
            HomeTab.SCAN -> ReadyContent()
            HomeTab.CLEAN -> ResultsContent(
                state = state,
                onCategoryClick = onCategoryClick,
                onChooseFolder = onChooseFolder,
                onToggleSelectAll = onToggleAllSelection,
                reserveActionSpace = reserveCleanActionSpace,
            )
        }
    }
}

/**
 * Keeps the kaomoji at one fixed screen position for every centered state.
 * [content] flows underneath the kaomoji, so adding scan or clean details never
 * changes the kaomoji's position. The bias matches the original idle layout,
 * where the kaomoji and its caption were centered together.
 */
@Composable
private fun KaomojiStateLayout(
    modifier: Modifier = Modifier,
    kaomoji: @Composable () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    val density = LocalDensity.current
    val referenceCaptionHeight = with(density) {
        MaterialTheme.typography.headlineMedium.lineHeight.toDp()
    }
    val kaomojiCenterBias = with(density) {
        ((StateKaomojiGap + referenceCaptionHeight) / 2).toPx()
    }
    Layout(
        modifier = modifier,
        contents = listOf(
            kaomoji,
            {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    content = content,
                )
            },
        ),
    ) { (kaomojiMeasurables, contentMeasurables), constraints ->
        val width = constraints.maxWidth
        val childConstraints = Constraints(
            minWidth = 0,
            maxWidth = width,
            minHeight = 0,
            maxHeight = Constraints.Infinity,
        )
        val kaomojiPlaceable = kaomojiMeasurables.first().measure(childConstraints)
        val contentPlaceable = contentMeasurables.first().measure(childConstraints)
        val height = constraints.maxHeight
        val kaomojiY = ((height - kaomojiPlaceable.height) / 2f - kaomojiCenterBias)
            .roundToInt()
        val contentY = kaomojiY + kaomojiPlaceable.height + StateKaomojiGap.roundToPx()
        layout(width, height) {
            kaomojiPlaceable.place(
                x = (width - kaomojiPlaceable.width) / 2,
                y = kaomojiY,
            )
            contentPlaceable.place(
                x = (width - contentPlaceable.width) / 2,
                y = contentY,
            )
        }
    }
}

@Composable
private fun ReadyContent() {
    KaomojiStateLayout(
        modifier = Modifier
            .fillMaxSize()
            .padding(bottom = BottomActionClearance),
        kaomoji = { StaticKaomoji(stringResource(R.string.kaomoji_ready)) },
    ) {
        Text(
            text = stringResource(R.string.ready_title),
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun ScanningContent() {
    val first = stringResource(R.string.kaomoji_scanning_a)
    val second = stringResource(R.string.kaomoji_scanning_b)
    KaomojiStateLayout(
        modifier = Modifier
            .fillMaxSize()
            .padding(bottom = BottomActionClearance),
        kaomoji = { AnimatedKaomoji(frames = listOf(first, second)) },
    ) {
        Text(
            text = stringResource(R.string.scanning_title),
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = stringResource(R.string.scanning_subtitle),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(26.dp))
        LinearProgressIndicator(
            modifier = Modifier
                .width(176.dp)
                .height(4.dp)
                .clip(CircleShape),
            color = MaterialTheme.colorScheme.primary,
            trackColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
            strokeCap = StrokeCap.Round,
        )
    }
}

@Composable
private fun CleaningContent(state: CleanerUiState) {
    val first = stringResource(R.string.kaomoji_cleaning_a)
    val second = stringResource(R.string.kaomoji_cleaning_b)
    val progress = if (state.cleanTotal > 0) {
        state.cleanProcessed.toFloat() / state.cleanTotal.toFloat()
    } else {
        0f
    }
    KaomojiStateLayout(
        modifier = Modifier
            .fillMaxSize()
            .padding(bottom = BottomActionClearance),
        kaomoji = { AnimatedKaomoji(frames = listOf(first, second)) },
    ) {
        Text(
            text = stringResource(R.string.cleaning_title),
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(26.dp))
        LinearProgressIndicator(
            progress = { progress.coerceIn(0f, 1f) },
            modifier = Modifier
                .width(176.dp)
                .height(4.dp)
                .clip(CircleShape),
            color = MaterialTheme.colorScheme.primary,
            trackColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
            strokeCap = StrokeCap.Round,
        )
        Spacer(Modifier.height(12.dp))
        Text(
            text = pluralStringResource(
                R.plurals.processing_files,
                state.cleanTotal,
                state.cleanProcessed,
                state.cleanTotal,
            ),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun CleanedContent(result: CleanResult?) {
    if (result == null) return
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            StaticKaomoji(stringResource(R.string.kaomoji_success))
            Spacer(Modifier.height(22.dp))
            Text(
                text = stringResource(R.string.cleaned_title),
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onBackground,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(26.dp))
            Text(
                text = stringResource(
                    R.string.cleaned_amount_label,
                    formatBytes(result.freedBytes),
                ),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = formatBytes(result.freedBytes),
                style = MaterialTheme.typography.displaySmall.copy(
                    fontSize = 36.sp,
                    lineHeight = 42.sp,
                ),
                color = MaterialTheme.colorScheme.onBackground,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(10.dp))
            Text(
                text = pluralStringResource(
                    R.plurals.files_removed,
                    result.deletedCount,
                    result.deletedCount,
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            if (result.protectedRemainingCount > 0) {
                Spacer(Modifier.height(3.dp))
                Text(
                    text = pluralStringResource(
                        R.plurals.files_kept,
                        result.protectedRemainingCount,
                        result.protectedRemainingCount,
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
            if (result.failedCount > 0) {
                Spacer(Modifier.height(12.dp))
                Text(
                    text = pluralStringResource(
                        R.plurals.files_failed,
                        result.failedCount,
                        result.failedCount,
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

@Composable
private fun ResultsContent(
    state: CleanerUiState,
    onCategoryClick: (MediaCategory) -> Unit,
    onChooseFolder: () -> Unit,
    onToggleSelectAll: () -> Unit,
    reserveActionSpace: Boolean,
) {
    val categories = state.categories.filter { it.count > 0 }
    if (categories.isEmpty()) {
        EmptyResultsContent(
            kind = state.emptyResultsKind ?: EmptyResultsKind.SCAN,
            onChooseFolder = onChooseFolder,
            reserveActionSpace = reserveActionSpace,
        )
        return
    }
    val allSelected = state.totalCount > 0 && state.candidateCount == state.totalCount

    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
        ) {
            // Keeps the top-right overflow trigger clear of the list controls.
            Spacer(Modifier.height(56.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(
                    onClick = onToggleSelectAll,
                    contentPadding = PaddingValues(horizontal = 8.dp),
                ) {
                    Text(
                        text = stringResource(
                            if (allSelected) R.string.clear_selection else R.string.select_all,
                        ),
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }
            Spacer(Modifier.height(4.dp))
            CategoryCard(
                categories = categories,
                onCategoryClick = onCategoryClick,
            )
            Spacer(Modifier.height(if (reserveActionSpace) BottomActionClearance else 8.dp))
        }
    }
}

@Composable
private fun EmptyResultsContent(
    kind: EmptyResultsKind,
    onChooseFolder: () -> Unit,
    reserveActionSpace: Boolean,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(bottom = if (reserveActionSpace) BottomActionClearance else 0.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 34.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (kind == EmptyResultsKind.SCAN) {
                StaticKaomoji(stringResource(R.string.kaomoji_empty_scan))
                Spacer(Modifier.height(22.dp))
                Text(
                    text = stringResource(R.string.empty_scan_title),
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onBackground,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    text = stringResource(R.string.empty_scan_body),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(24.dp))
                PrimaryCapsuleButton(
                    label = stringResource(R.string.choose_folder),
                    onClick = onChooseFolder,
                )
            } else {
                Text(
                    text = stringResource(R.string.empty_clean_title),
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onBackground,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    text = stringResource(R.string.empty_clean_body),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}
