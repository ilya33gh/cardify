package com.cardify.app.ui.screens.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
    onNavigateToAppearance: () -> Unit,
    onNavigateToSecurity: () -> Unit,
    onNavigateToCategories: () -> Unit,
    onNavigateToBackup: () -> Unit,
    onNavigateToAi: () -> Unit,
    onNavigateToAbout: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsState()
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
                        onClick = onNavigateToAppearance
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
                        onClick = onNavigateToSecurity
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
                        onClick = onNavigateToCategories
                    )

                    SettingsNavigationCard(
                        title = stringResource(R.string.backup_section_title),
                        subtitle = stringResource(R.string.export_json_title) + " / " + stringResource(R.string.import_action_title),
                        icon = Icons.Rounded.CloudSync,
                        iconContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                        iconColor = MaterialTheme.colorScheme.onSecondaryContainer,
                        shape = getM3GroupedItemShape(index = 1, totalCount = 2),
                        onClick = onNavigateToBackup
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
                        onClick = onNavigateToAi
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
                    onClick = onNavigateToAbout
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
