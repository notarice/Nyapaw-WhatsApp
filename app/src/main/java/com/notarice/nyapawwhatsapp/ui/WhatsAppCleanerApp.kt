package com.notarice.nyapawwhatsapp.ui

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.notarice.nyapawwhatsapp.R
import com.notarice.nyapawwhatsapp.data.StorageLocations
import com.notarice.nyapawwhatsapp.ui.components.AccessDialog
import com.notarice.nyapawwhatsapp.ui.components.CleanConfirmDialog
import com.notarice.nyapawwhatsapp.ui.screens.AboutScreen
import com.notarice.nyapawwhatsapp.ui.screens.CategoryScreen
import com.notarice.nyapawwhatsapp.ui.screens.HomeScreen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val ROUTE_HOME = "home"
private const val ROUTE_ABOUT = "about"
private const val ROUTE_CATEGORY = "category/{categoryKey}"
private const val ABOUT_TRANSITION_MS = 260

@Composable
fun WhatsAppCleanerApp(viewModel: CleanerViewModel) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val preferences by viewModel.uiPreferences.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()

    // Warm Coil and the About artwork once the Home frame has been presented,
    // so the first About transition only moves ready bitmaps. The overflow
    // trigger also calls this immediately if the menu opens sooner.
    LaunchedEffect(Unit) {
        withFrameNanos { }
        delay(300)
        withContext(Dispatchers.IO) {
            preloadAboutImages(context)
        }
    }

    val legacyPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) { result ->
        val granted = StorageLocations.legacyStoragePermissions.all { permission ->
            result[permission] == true
        }
        val canAskAgain = context.findActivity()?.let { activity ->
            StorageLocations.legacyStoragePermissions.any { permission ->
                activity.shouldShowRequestPermissionRationale(permission)
            }
        } ?: false
        viewModel.onLegacyPermissionResult(granted = granted, canAskAgain = canAskAgain)
    }

    val folderPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        val uri = result.data?.data
        when {
            result.resultCode != Activity.RESULT_OK -> viewModel.onFolderPickCanceled()
            uri == null -> viewModel.onFolderPickFailed()
            else -> viewModel.onFolderPicked(uri, result.data?.flags ?: 0)
        }
    }

    LaunchedEffect(Unit) {
        viewModel.events.collect { event ->
            when (event) {
                is CleanerEvent.RequestLegacyPermissions -> {
                    legacyPermissionLauncher.launch(event.permissions.toTypedArray())
                }
                is CleanerEvent.OpenFolderPicker -> {
                    val pickerIntent = Intent(Intent.ACTION_OPEN_DOCUMENT_TREE).apply {
                        event.initialUri?.let { initialUri ->
                            putExtra(DocumentsContract.EXTRA_INITIAL_URI, initialUri)
                        }
                    }
                    try {
                        folderPickerLauncher.launch(pickerIntent)
                    } catch (error: ActivityNotFoundException) {
                        viewModel.onFolderPickerUnavailable()
                    } catch (error: SecurityException) {
                        viewModel.onFolderPickerUnavailable()
                    }
                }
                CleanerEvent.OpenAppSettings -> openAppSettings(context)
                is CleanerEvent.ShowMessage -> {
                    coroutineScope.launch {
                        snackbarHostState.currentSnackbarData?.dismiss()
                        snackbarHostState.showSnackbar(
                            message = context.getString(event.messageRes),
                            duration = SnackbarDuration.Short,
                        )
                    }
                }
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        NavHost(
            navController = navController,
            startDestination = ROUTE_HOME,
            modifier = Modifier.fillMaxSize(),
        ) {
            composable(
                route = ROUTE_HOME,
                exitTransition = {
                    if (targetState.destination.route == ROUTE_ABOUT) {
                        slideOutOfContainer(
                            towards = AnimatedContentTransitionScope.SlideDirection.Left,
                            animationSpec = tween(
                                ABOUT_TRANSITION_MS,
                                easing = FastOutSlowInEasing,
                            ),
                        )
                    } else {
                        null
                    }
                },
                popEnterTransition = {
                    if (initialState.destination.route == ROUTE_ABOUT) {
                        slideIntoContainer(
                            towards = AnimatedContentTransitionScope.SlideDirection.Right,
                            animationSpec = tween(
                                ABOUT_TRANSITION_MS,
                                easing = FastOutSlowInEasing,
                            ),
                        )
                    } else {
                        null
                    }
                },
            ) {
                HomeScreen(
                    state = state,
                    preferences = preferences,
                    onScan = viewModel::onScanTapped,
                    onClean = viewModel::onCleanTapped,
                    onTabSelected = viewModel::selectTab,
                    onToggleAllSelection = viewModel::toggleAllSelection,
                    onAppearanceSelected = viewModel::setAppearanceMode,
                    onLanguageSelected = viewModel::setAppLanguage,
                    onAbout = { navController.navigate(ROUTE_ABOUT) },
                    onCategoryClick = { category ->
                        navController.navigate("category/${Uri.encode(category.key)}")
                    },
                    onChooseFolder = viewModel::onChooseFolderFromEmptyState,
                    onDone = viewModel::onDoneAfterClean,
                )
            }
            composable(
                route = ROUTE_CATEGORY,
                arguments = listOf(
                    navArgument("categoryKey") {
                        type = NavType.StringType
                    },
                ),
            ) { entry ->
                val categoryArgument = entry.arguments
                    ?.getString("categoryKey")
                    .orEmpty()
                val category = state.categories
                    .firstOrNull {
                        it.category.key == categoryArgument ||
                            Uri.encode(it.category.key) == categoryArgument
                    }
                    ?.category
                    ?: state.items.firstOrNull {
                        it.category.key == categoryArgument ||
                            Uri.encode(it.category.key) == categoryArgument
                    }?.category
                if (category != null) {
                    CategoryScreen(
                        category = category,
                        state = state,
                        onToggleSelection = viewModel::toggleSelection,
                        onSetGroupSelection = { direction, selected ->
                            viewModel.setGroupSelection(category, direction, selected)
                        },
                        onSortModeChange = viewModel::setSortMode,
                        onBack = { navController.popBackStack() },
                    )
                }
            }
            composable(
                route = ROUTE_ABOUT,
                enterTransition = {
                    slideIntoContainer(
                        towards = AnimatedContentTransitionScope.SlideDirection.Left,
                        animationSpec = tween(
                            ABOUT_TRANSITION_MS,
                            easing = FastOutSlowInEasing,
                        ),
                    )
                },
                exitTransition = {
                    slideOutOfContainer(
                        towards = AnimatedContentTransitionScope.SlideDirection.Left,
                        animationSpec = tween(
                            ABOUT_TRANSITION_MS,
                            easing = FastOutSlowInEasing,
                        ),
                    )
                },
                popEnterTransition = {
                    slideIntoContainer(
                        towards = AnimatedContentTransitionScope.SlideDirection.Right,
                        animationSpec = tween(
                            ABOUT_TRANSITION_MS,
                            easing = FastOutSlowInEasing,
                        ),
                    )
                },
                popExitTransition = {
                    slideOutOfContainer(
                        towards = AnimatedContentTransitionScope.SlideDirection.Right,
                        animationSpec = tween(
                            ABOUT_TRANSITION_MS,
                            easing = FastOutSlowInEasing,
                        ),
                    )
                },
            ) {
                AboutScreen(
                    onBack = { navController.popBackStack() },
                    transitionDurationMs = ABOUT_TRANSITION_MS,
                )
            }
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 92.dp),
        )
    }

    if (state.showCleanConfirmation) {
        CleanConfirmDialog(
            protectedCount = state.protectedCount,
            protectedBytes = state.protectedBytes,
            candidateCount = state.candidateCount,
            candidateBytes = state.candidateBytes,
            onConfirm = viewModel::confirmClean,
            onDismiss = viewModel::dismissCleanConfirmation,
        )
    }

    state.accessPrompt?.let { prompt ->
        AccessDialog(
            prompt = prompt,
            onPrimary = viewModel::onAccessPrimaryAction,
            onChooseFolder = viewModel::onAccessChooseFolder,
            onDismiss = viewModel::dismissAccessPrompt,
        )
    }
}

private fun openAppSettings(context: Context) {
    val intent = Intent(
        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
        Uri.fromParts("package", context.packageName, null),
    )
    try {
        context.startActivity(intent)
    } catch (error: ActivityNotFoundException) {
        // The settings app is present on every supported Android version. If
        // it is missing in a stripped-down build, there is nothing else to do.
    }
}
