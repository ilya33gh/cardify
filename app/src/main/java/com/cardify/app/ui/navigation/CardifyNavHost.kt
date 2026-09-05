package com.cardify.app.ui.navigation

import androidx.compose.animation.*
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.navArgument
import com.cardify.app.data.repository.BackupRepository
import com.cardify.app.data.repository.CardRepository
import com.cardify.app.data.repository.CategoryRepository
import com.cardify.app.ui.screens.addedit.AddEditCardScreen
import com.cardify.app.ui.screens.addedit.AddEditCardViewModel
import com.cardify.app.ui.screens.scanner.CameraScannerScreen
import android.widget.Toast
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import com.cardify.app.ui.screens.scanner.CameraScannerViewModel
import com.cardify.app.ui.screens.aicapture.AiCardCaptureScreen
import com.cardify.app.ui.screens.aicapture.AiCardCaptureViewModel
import com.cardify.app.ui.screens.settings.AboutSettingsSubpage
import com.cardify.app.ui.screens.settings.AiSettingsSubpage
import com.cardify.app.ui.screens.settings.AppearanceSettingsSubpage
import com.cardify.app.ui.screens.settings.BackupSettingsSubpage
import com.cardify.app.ui.screens.settings.CategoriesSettingsSubpage
import com.cardify.app.ui.screens.settings.SecuritySettingsSubpage
import com.cardify.app.ui.screens.settings.SettingsScreen
import com.cardify.app.ui.screens.settings.SettingsViewModel
import com.cardify.app.ui.screens.wallet.WalletScreen
import com.cardify.app.ui.screens.wallet.WalletViewModel

private var lastNavTime = 0L

/**
 * Debounced navigation to prevent opening multiple screens on rapid clicks.
 */
fun NavHostController.navigateDebounced(route: String) {
    val currentTime = System.currentTimeMillis()
    if (currentTime - lastNavTime > 350) {
        lastNavTime = currentTime
        navigate(route) { launchSingleTop = true }
    }
}

@Composable
private fun SettingsToastHandler(viewModel: SettingsViewModel) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val uiState by viewModel.uiState.collectAsState()
    LaunchedEffect(uiState.message, uiState.messageResId) {
        val msg = uiState.messageResId?.let { resId ->
            context.getString(resId, *uiState.messageArgs.toTypedArray())
        } ?: uiState.message

        msg?.let {
            Toast.makeText(context, it, Toast.LENGTH_SHORT).show()
            viewModel.clearMessage()
        }
    }
}

@Composable
fun CardifyNavHost(
    navController: NavHostController,
    cardRepository: CardRepository,
    categoryRepository: CategoryRepository,
    backupRepository: BackupRepository,
    modifier: Modifier = Modifier
) {
    // Pre-warm ViewModels so state (e.g. categories, cards) is pre-loaded BEFORE transition for 120 FPS smoothness
    val walletViewModel: WalletViewModel = viewModel(
        factory = WalletViewModel.Factory(cardRepository, categoryRepository)
    )

    val settingsViewModel: SettingsViewModel = viewModel(
        factory = SettingsViewModel.Factory(categoryRepository, backupRepository)
    )

    val onNavigateToScanner = remember(navController) { { navController.navigateDebounced(NavRoute.Scanner.route) } }
    val onNavigateToAddCard = remember(navController) { { navController.navigateDebounced(NavRoute.AddCard.createRoute()) } }
    val onNavigateToAiCapture = remember(navController) {
        if (com.cardify.app.data.local.AiSettingsHelper.isAiSupported) {
            { navController.navigateDebounced(NavRoute.AiCapture.route) }
        } else {
            null
        }
    }
    val onNavigateToEditCard = remember(navController) { { cardId: Long -> navController.navigateDebounced(NavRoute.EditCard.createRoute(cardId)) } }
    val onNavigateToSettings = remember(navController) { { navController.navigateDebounced(NavRoute.Settings.route) } }
    val onNavigateToSettingsAppearance = remember(navController) { { navController.navigateDebounced(NavRoute.SettingsAppearance.route) } }
    val onNavigateToSettingsSecurity = remember(navController) { { navController.navigateDebounced(NavRoute.SettingsSecurity.route) } }
    val onNavigateToSettingsCategories = remember(navController) { { navController.navigateDebounced(NavRoute.SettingsCategories.route) } }
    val onNavigateToSettingsBackup = remember(navController) { { navController.navigateDebounced(NavRoute.SettingsBackup.route) } }
    val onNavigateToSettingsAi = remember(navController) {
        if (com.cardify.app.data.local.AiSettingsHelper.isAiSupported) {
            { navController.navigateDebounced(NavRoute.SettingsAi.route) }
        } else {
            {}
        }
    }
    val onNavigateToSettingsAbout = remember(navController) { { navController.navigateDebounced(NavRoute.SettingsAbout.route) } }
    val onPopBack: () -> Unit = remember(navController) { { navController.popBackStack(); Unit } }

    SettingsToastHandler(viewModel = settingsViewModel)

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route
    val isWalletTop = currentRoute == null || currentRoute == NavRoute.Wallet.route

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surfaceContainer)
    ) {
        // Base Layer: WalletScreen is permanently rendered underneath sub-screens
        WalletScreen(
            viewModel = walletViewModel,
            isWalletTop = isWalletTop,
            backupRepository = backupRepository,
            onNavigateToScanner = onNavigateToScanner,
            onNavigateToAddCard = onNavigateToAddCard,
            onNavigateToAiCapture = onNavigateToAiCapture,
            onNavigateToEditCard = onNavigateToEditCard,
            onNavigateToSettings = onNavigateToSettings,
            modifier = Modifier.fillMaxSize()
        )

        // Overlay Navigation Host for sub-screens
        NavHost(
            navController = navController,
            startDestination = NavRoute.Wallet.route,
            modifier = Modifier.fillMaxSize(),
            enterTransition = {
                slideInHorizontally(
                    animationSpec = tween(durationMillis = 300, easing = FastOutSlowInEasing),
                    initialOffsetX = { fullWidth -> fullWidth }
                )
            },
            exitTransition = { ExitTransition.None },
            popEnterTransition = { EnterTransition.None },
            popExitTransition = {
                slideOutHorizontally(
                    animationSpec = tween(durationMillis = 300, easing = FastOutSlowInEasing),
                    targetOffsetX = { fullWidth -> fullWidth }
                )
            }
        ) {
            composable(NavRoute.Wallet.route) {
                // Transparent placeholder while WalletScreen is drawn at base layer
                Spacer(modifier = Modifier.fillMaxSize())
            }

            composable(NavRoute.Scanner.route) {
                val scannerViewModel: CameraScannerViewModel = viewModel()
                CameraScannerScreen(
                    viewModel = scannerViewModel,
                    onNavigateBack = onPopBack,
                    onBarcodeScanned = { value, format ->
                        navController.navigate(NavRoute.AddCard.createRoute(value, format)) {
                            popUpTo(NavRoute.Scanner.route) { inclusive = true }
                        }
                    },
                    onNavigateToManualAdd = {
                        navController.navigate(NavRoute.AddCard.createRoute()) {
                            popUpTo(NavRoute.Scanner.route) { inclusive = true }
                        }
                    }
                )
            }

            if (com.cardify.app.data.local.AiSettingsHelper.isAiSupported) {
                composable(NavRoute.AiCapture.route) {
                    val aiCaptureViewModel: AiCardCaptureViewModel = viewModel(
                        factory = AiCardCaptureViewModel.Factory(categoryRepository)
                    )
                    AiCardCaptureScreen(
                        viewModel = aiCaptureViewModel,
                        onNavigateBack = onPopBack,
                        onCardRecognized = { result, barcodeValue, barcodeFormat ->
                            navController.navigate(
                                NavRoute.AddCard.createRoute(
                                    barcodeValue = barcodeValue,
                                    formatName = barcodeFormat,
                                    title = result.title,
                                    colorHex = result.colorHex,
                                    notes = result.notes,
                                    categoryName = result.categoryName,
                                    supportPhone = result.supportPhone,
                                    linkedPhone = result.linkedPhone,
                                    website = result.website
                                )
                            ) {
                                popUpTo(NavRoute.AiCapture.route) { inclusive = true }
                            }
                        },
                        onContinueManual = { barcodeValue, barcodeFormat ->
                            navController.navigate(
                                NavRoute.AddCard.createRoute(
                                    barcodeValue = barcodeValue,
                                    formatName = barcodeFormat
                                )
                            ) {
                                popUpTo(NavRoute.AiCapture.route) { inclusive = true }
                            }
                        }
                    )
                }
            }

            composable(
                route = NavRoute.AddCard.route,
                arguments = listOf(
                    navArgument("barcodeValue") {
                        type = NavType.StringType
                        defaultValue = ""
                    },
                    navArgument("formatName") {
                        type = NavType.StringType
                        defaultValue = ""
                    },
                    navArgument("title") {
                        type = NavType.StringType
                        defaultValue = ""
                    },
                    navArgument("colorHex") {
                        type = NavType.StringType
                        defaultValue = ""
                    },
                    navArgument("notes") {
                        type = NavType.StringType
                        defaultValue = ""
                    },
                    navArgument("categoryName") {
                        type = NavType.StringType
                        defaultValue = ""
                    },
                    navArgument("supportPhone") {
                        type = NavType.StringType
                        defaultValue = ""
                    },
                    navArgument("linkedPhone") {
                        type = NavType.StringType
                        defaultValue = ""
                    },
                    navArgument("website") {
                        type = NavType.StringType
                        defaultValue = ""
                    },
                    navArgument("expiryDate") {
                        type = NavType.StringType
                        defaultValue = ""
                    }
                )
            ) { backStackEntry ->
                val barcodeValue = backStackEntry.arguments?.getString("barcodeValue")?.takeIf { it.isNotBlank() }
                val formatName = backStackEntry.arguments?.getString("formatName")?.takeIf { it.isNotBlank() }
                val title = backStackEntry.arguments?.getString("title")?.takeIf { it.isNotBlank() }
                val colorHex = backStackEntry.arguments?.getString("colorHex")?.takeIf { it.isNotBlank() }
                val notes = backStackEntry.arguments?.getString("notes")?.takeIf { it.isNotBlank() }
                val categoryName = backStackEntry.arguments?.getString("categoryName")?.takeIf { it.isNotBlank() }
                val supportPhone = backStackEntry.arguments?.getString("supportPhone")?.takeIf { it.isNotBlank() }
                val linkedPhone = backStackEntry.arguments?.getString("linkedPhone")?.takeIf { it.isNotBlank() }
                val website = backStackEntry.arguments?.getString("website")?.takeIf { it.isNotBlank() }
                val expiryDate = backStackEntry.arguments?.getString("expiryDate")?.takeIf { it.isNotBlank() }

                val addEditViewModel: AddEditCardViewModel = viewModel(
                    factory = AddEditCardViewModel.Factory(
                        cardRepository = cardRepository,
                        categoryRepository = categoryRepository,
                        initialCardId = null,
                        initialBarcodeValue = barcodeValue,
                        initialFormatName = formatName,
                        initialTitle = title,
                        initialColorHex = colorHex,
                        initialNotes = notes,
                        initialCategoryName = categoryName,
                        initialSupportPhone = supportPhone,
                        initialLinkedPhone = linkedPhone,
                        initialWebsite = website,
                        initialExpiryDate = expiryDate
                    )
                )
                AddEditCardScreen(
                    viewModel = addEditViewModel,
                    onNavigateBack = onPopBack
                )
            }

            composable(
                route = NavRoute.EditCard.route,
                arguments = listOf(
                    navArgument("cardId") {
                        type = NavType.LongType
                    }
                )
            ) { backStackEntry ->
                val cardId = backStackEntry.arguments?.getLong("cardId") ?: 0L

                val addEditViewModel: AddEditCardViewModel = viewModel(
                    factory = AddEditCardViewModel.Factory(
                        cardRepository = cardRepository,
                        categoryRepository = categoryRepository,
                        initialCardId = cardId,
                        initialBarcodeValue = null,
                        initialFormatName = null
                    )
                )
                AddEditCardScreen(
                    viewModel = addEditViewModel,
                    onNavigateBack = onPopBack
                )
            }

            composable(NavRoute.Settings.route) {
                SettingsScreen(
                    viewModel = settingsViewModel,
                    onNavigateBack = onPopBack,
                    onNavigateToAppearance = onNavigateToSettingsAppearance,
                    onNavigateToSecurity = onNavigateToSettingsSecurity,
                    onNavigateToCategories = onNavigateToSettingsCategories,
                    onNavigateToBackup = onNavigateToSettingsBackup,
                    onNavigateToAi = onNavigateToSettingsAi,
                    onNavigateToAbout = onNavigateToSettingsAbout
                )
            }

            composable(NavRoute.SettingsAppearance.route) {
                val settingsUiState by settingsViewModel.uiState.collectAsState()
                AppearanceSettingsSubpage(
                    uiState = settingsUiState,
                    viewModel = settingsViewModel,
                    onNavigateBack = onPopBack
                )
            }

            composable(NavRoute.SettingsSecurity.route) {
                val settingsUiState by settingsViewModel.uiState.collectAsState()
                SecuritySettingsSubpage(
                    uiState = settingsUiState,
                    viewModel = settingsViewModel,
                    onNavigateBack = onPopBack
                )
            }

            composable(NavRoute.SettingsCategories.route) {
                val settingsUiState by settingsViewModel.uiState.collectAsState()
                CategoriesSettingsSubpage(
                    uiState = settingsUiState,
                    viewModel = settingsViewModel,
                    onNavigateBack = onPopBack
                )
            }

            composable(NavRoute.SettingsBackup.route) {
                val settingsUiState by settingsViewModel.uiState.collectAsState()
                BackupSettingsSubpage(
                    uiState = settingsUiState,
                    viewModel = settingsViewModel,
                    onNavigateBack = onPopBack,
                    onNavigateToAddCard = { barcodeValue, formatName, title, colorHex, notes, categoryName ->
                        navController.navigate(
                            NavRoute.AddCard.createRoute(
                                barcodeValue = barcodeValue,
                                formatName = formatName,
                                title = title,
                                colorHex = colorHex,
                                notes = notes,
                                categoryName = categoryName
                            )
                        )
                    }
                )
            }

            if (com.cardify.app.data.local.AiSettingsHelper.isAiSupported) {
                composable(NavRoute.SettingsAi.route) {
                    val settingsUiState by settingsViewModel.uiState.collectAsState()
                    val availableAiModels by settingsViewModel.availableAiModels.collectAsState()
                    val isLoadingAiModels by settingsViewModel.isLoadingAiModels.collectAsState()
                    AiSettingsSubpage(
                        uiState = settingsUiState,
                        viewModel = settingsViewModel,
                        availableAiModels = availableAiModels,
                        isLoadingAiModels = isLoadingAiModels,
                        onNavigateBack = onPopBack
                    )
                }
            }

            composable(NavRoute.SettingsAbout.route) {
                AboutSettingsSubpage(
                    onNavigateBack = onPopBack
                )
            }
        }
    }
}
