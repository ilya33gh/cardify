package com.cardify.app.ui.screens.settings

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.cardify.app.BuildConfig
import com.cardify.app.R
import com.cardify.app.data.local.AiSettingsHelper
import com.cardify.app.data.local.ThemeMode
import com.cardify.app.ui.components.M3ExpressiveCollapsingHeader
import com.cardify.app.ui.theme.MaterialThemeAdaptive

@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    onNavigateBack: () -> Unit,
    onNavigateToAddCard: ((barcodeValue: String?, formatName: String?, title: String?, colorHex: String?, notes: String?, categoryName: String?) -> Unit)? = null
) {
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsState()
    val availableAiModels by viewModel.availableAiModels.collectAsState()
    val isLoadingAiModels by viewModel.isLoadingAiModels.collectAsState()

    var currentSubpage by rememberSaveable { mutableStateOf(SettingsSubpage.ROOT) }

    // Intercept system back button to pop subpage back to ROOT first
    BackHandler(enabled = currentSubpage != SettingsSubpage.ROOT) {
        currentSubpage = SettingsSubpage.ROOT
    }

    LaunchedEffect(uiState.message, uiState.messageResId) {
        val msg = uiState.messageResId?.let { resId ->
            context.getString(resId, *uiState.messageArgs.toTypedArray())
        } ?: uiState.message

        msg?.let {
            Toast.makeText(context, it, Toast.LENGTH_SHORT).show()
            viewModel.clearMessage()
        }
    }

    AnimatedContent(
        targetState = currentSubpage,
        transitionSpec = {
            if (targetState == SettingsSubpage.ROOT) {
                (slideInHorizontally(animationSpec = tween(280, easing = FastOutSlowInEasing)) { -it / 3 } + fadeIn(tween(200)))
                    .togetherWith(slideOutHorizontally(animationSpec = tween(260, easing = FastOutSlowInEasing)) { it } + fadeOut(tween(180)))
            } else {
                (slideInHorizontally(animationSpec = tween(300, easing = FastOutSlowInEasing)) { it } + fadeIn(tween(220)))
                    .togetherWith(slideOutHorizontally(animationSpec = tween(260, easing = FastOutSlowInEasing)) { -it / 3 } + fadeOut(tween(180)))
            }
        },
        label = "settingsSubpageTransition"
    ) { subpage ->
        when (subpage) {
            SettingsSubpage.ROOT -> {
                SettingsRootScreen(
                    uiState = uiState,
                    onNavigateBack = onNavigateBack,
                    onOpenSubpage = { currentSubpage = it }
                )
            }
            SettingsSubpage.APPEARANCE -> {
                AppearanceSettingsSubpage(
                    uiState = uiState,
                    viewModel = viewModel,
                    onNavigateBack = { currentSubpage = SettingsSubpage.ROOT }
                )
            }
            SettingsSubpage.SECURITY -> {
                SecuritySettingsSubpage(
                    uiState = uiState,
                    viewModel = viewModel,
                    onNavigateBack = { currentSubpage = SettingsSubpage.ROOT }
                )
            }
            SettingsSubpage.CATEGORIES -> {
                CategoriesSettingsSubpage(
                    uiState = uiState,
                    viewModel = viewModel,
                    onNavigateBack = { currentSubpage = SettingsSubpage.ROOT }
                )
            }
            SettingsSubpage.BACKUP -> {
                BackupSettingsSubpage(
                    uiState = uiState,
                    viewModel = viewModel,
                    onNavigateBack = { currentSubpage = SettingsSubpage.ROOT },
                    onNavigateToAddCard = onNavigateToAddCard
                )
            }
            SettingsSubpage.AI -> {
                AiSettingsSubpage(
                    uiState = uiState,
                    viewModel = viewModel,
                    availableAiModels = availableAiModels,
                    isLoadingAiModels = isLoadingAiModels,
                    onNavigateBack = { currentSubpage = SettingsSubpage.ROOT }
                )
            }
            SettingsSubpage.ABOUT -> {
                AboutSettingsSubpage(
                    onNavigateBack = { currentSubpage = SettingsSubpage.ROOT }
                )
            }
        }
    }
}

/**
 * Root Settings Screen displaying lightweight, high-performance M3 Expressive navigation cards.
 */
@Composable
private fun SettingsRootScreen(
    uiState: SettingsUiState,
    onNavigateBack: () -> Unit,
    onOpenSubpage: (SettingsSubpage) -> Unit
) {
    val windowSizeInfo = MaterialThemeAdaptive
    val lazyListState = rememberLazyListState()

    val statusBarHeight = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val density = LocalDensity.current
    val maxCollapsePx = with(density) { 88.dp.toPx() }
    val collapseFractionProvider = remember(lazyListState, maxCollapsePx) {
        {
            if (lazyListState.firstVisibleItemIndex == 0) {
                (lazyListState.firstVisibleItemScrollOffset / maxCollapsePx).coerceIn(0f, 1f)
            } else {
                1f
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            state = lazyListState,
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 760.dp)
                .padding(horizontal = windowSizeInfo.horizontalPadding),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            contentPadding = PaddingValues(top = statusBarHeight + 56.dp, bottom = 48.dp)
        ) {
            item(key = "header_spacer", contentType = "header_spacer") {
                Spacer(modifier = Modifier.height(88.dp))
            }

            // Group 1: Appearance & Security (Personalization)
            item(key = "group_personalization") {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    val themeSummary = when (uiState.currentThemeMode) {
                        ThemeMode.AUTO -> "Auto"
                        ThemeMode.LIGHT -> "Light"
                        ThemeMode.DARK -> "Dark"
                        ThemeMode.OLED -> "OLED"
                    }
                    val appearanceSubtitle = if (uiState.isDynamicColorEnabled) {
                        "$themeSummary • Dynamic Colors"
                    } else {
                        themeSummary
                    }

                    SettingsNavigationCard(
                        title = stringResource(R.string.theme_section_title),
                        subtitle = appearanceSubtitle,
                        icon = Icons.Rounded.Palette,
                        iconContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        iconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        shape = getM3GroupedItemShape(index = 0, totalCount = 2),
                        onClick = { onOpenSubpage(SettingsSubpage.APPEARANCE) }
                    )

                    val securitySubtitle = if (uiState.isBiometricEnabled) {
                        stringResource(R.string.app_lock_title)
                    } else {
                        stringResource(R.string.recent_apps_title)
                    }

                    SettingsNavigationCard(
                        title = stringResource(R.string.security_section_title),
                        subtitle = securitySubtitle,
                        icon = Icons.Rounded.Security,
                        iconContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        iconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        shape = getM3GroupedItemShape(index = 1, totalCount = 2),
                        onClick = { onOpenSubpage(SettingsSubpage.SECURITY) }
                    )
                }
            }

            // Group 2: Categories & Backup (Data)
            item(key = "group_data") {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    val categoriesCount = uiState.categories.size
                    val categoriesSubtitle = "$categoriesCount ${if (categoriesCount == 1) "category" else "categories"}"

                    SettingsNavigationCard(
                        title = stringResource(R.string.categories_section_title),
                        subtitle = categoriesSubtitle,
                        icon = Icons.Rounded.Category,
                        iconContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                        iconColor = MaterialTheme.colorScheme.onSecondaryContainer,
                        shape = getM3GroupedItemShape(index = 0, totalCount = 2),
                        onClick = { onOpenSubpage(SettingsSubpage.CATEGORIES) }
                    )

                    SettingsNavigationCard(
                        title = stringResource(R.string.backup_section_title),
                        subtitle = stringResource(R.string.export_json_title) + " / " + stringResource(R.string.import_action_title),
                        icon = Icons.Rounded.CloudSync,
                        iconContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                        iconColor = MaterialTheme.colorScheme.onSecondaryContainer,
                        shape = getM3GroupedItemShape(index = 1, totalCount = 2),
                        onClick = { onOpenSubpage(SettingsSubpage.BACKUP) }
                    )
                }
            }

            // Group 3: AI Assistant (If supported in Google flavor)
            if (AiSettingsHelper.isAiSupported) {
                item(key = "group_ai") {
                    val aiSubtitle = if (uiState.isAiEnabled) {
                        AiSettingsHelper.getModelDisplayName(uiState.aiModel)
                    } else {
                        stringResource(R.string.ai_enable_subtitle)
                    }

                    SettingsNavigationCard(
                        title = stringResource(R.string.ai_section_title),
                        subtitle = aiSubtitle,
                        icon = Icons.Rounded.AutoAwesome,
                        iconContainerColor = MaterialTheme.colorScheme.tertiaryContainer,
                        iconColor = MaterialTheme.colorScheme.onTertiaryContainer,
                        badge = "β",
                        shape = getM3GroupedItemShape(index = 0, totalCount = 1),
                        onClick = { onOpenSubpage(SettingsSubpage.AI) }
                    )
                }
            }

            // Group 4: About
            item(key = "group_about") {
                val versionTitle = "Cardify v${BuildConfig.VERSION_NAME.removePrefix("v")}"

                SettingsNavigationCard(
                    title = "Cardify",
                    subtitle = versionTitle,
                    icon = Icons.Rounded.Info,
                    iconContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    iconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    shape = getM3GroupedItemShape(index = 0, totalCount = 1),
                    onClick = { onOpenSubpage(SettingsSubpage.ABOUT) }
                )
            }
        }

        // Pinned Collapsing Header on top
        M3ExpressiveCollapsingHeader(
            title = stringResource(R.string.settings_title),
            onNavigateBack = onNavigateBack,
            collapseFractionProvider = collapseFractionProvider,
            modifier = Modifier.align(Alignment.TopCenter)
        )
    }
}
