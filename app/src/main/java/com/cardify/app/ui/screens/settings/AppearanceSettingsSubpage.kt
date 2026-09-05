package com.cardify.app.ui.screens.settings

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BrightnessAuto
import androidx.compose.material.icons.rounded.Contrast
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cardify.app.R
import com.cardify.app.data.local.ThemeMode
import com.cardify.app.ui.components.M3ExpressiveCollapsingHeader
import com.cardify.app.ui.components.M3SettingsSegmentedSwitcher
import com.cardify.app.ui.components.SegmentItem
import com.cardify.app.ui.components.rememberHapticHelper
import com.cardify.app.ui.theme.MaterialThemeAdaptive

@Composable
internal fun AppearanceSettingsSubpage(
    uiState: SettingsUiState,
    viewModel: SettingsViewModel,
    onNavigateBack: () -> Unit
) {
    val context = LocalContext.current
    val hapticHelper = rememberHapticHelper()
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
            verticalArrangement = Arrangement.spacedBy(20.dp),
            contentPadding = PaddingValues(top = statusBarHeight + 56.dp, bottom = 48.dp)
        ) {
            item(key = "header_spacer", contentType = "header_spacer") {
                Spacer(modifier = Modifier.height(88.dp))
            }

            // Theme Mode Section
            item(key = "theme_section", contentType = "switcher_section") {
                Column {
                    Text(
                        text = stringResource(R.string.theme_section_title),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(start = 14.dp, bottom = 4.dp)
                    )
                    Spacer(modifier = Modifier.height(10.dp))

                    val themeItems = remember {
                        listOf(
                            SegmentItem(ThemeMode.AUTO, "Auto", Icons.Rounded.BrightnessAuto),
                            SegmentItem(ThemeMode.LIGHT, "Light", Icons.Rounded.LightMode),
                            SegmentItem(ThemeMode.DARK, "Dark", Icons.Rounded.DarkMode),
                            SegmentItem(ThemeMode.OLED, "OLED", Icons.Rounded.Contrast)
                        )
                    }

                    M3SettingsSegmentedSwitcher(
                        items = themeItems,
                        selectedValue = uiState.currentThemeMode,
                        showLabels = false,
                        onSelect = { viewModel.setThemeMode(context, it) }
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    // Dynamic Color Setting Row (Material You Monet Android 12+)
                    val isSupported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
                    Surface(
                        onClick = {
                            if (isSupported) {
                                hapticHelper.performClick()
                                viewModel.setDynamicColorEnabled(context, !uiState.isDynamicColorEnabled)
                            }
                        },
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHighest,
                        border = null,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.primaryContainer,
                                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(40.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(Icons.Rounded.Palette, contentDescription = null, modifier = Modifier.size(22.dp))
                                }
                            }
                            Spacer(modifier = Modifier.width(16.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.dynamic_color_title),
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 16.sp
                                    ),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = if (isSupported)
                                        stringResource(R.string.dynamic_color_subtitle)
                                    else
                                        stringResource(R.string.dynamic_color_unsupported),
                                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Switch(
                                checked = uiState.isDynamicColorEnabled && isSupported,
                                onCheckedChange = {
                                    if (isSupported) {
                                        hapticHelper.performClick()
                                        viewModel.setDynamicColorEnabled(context, it)
                                    }
                                },
                                enabled = isSupported
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    // Vibration / Haptic Feedback Setting Row
                    Surface(
                        onClick = {
                            if (!uiState.isHapticEnabled) {
                                hapticHelper.performClick()
                            }
                            viewModel.setHapticEnabled(context, !uiState.isHapticEnabled)
                        },
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHighest,
                        border = null,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.primaryContainer,
                                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(40.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(Icons.Rounded.Vibration, contentDescription = null, modifier = Modifier.size(22.dp))
                                }
                            }
                            Spacer(modifier = Modifier.width(16.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.haptic_feedback_title),
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 16.sp
                                    ),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = stringResource(R.string.haptic_feedback_subtitle),
                                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Switch(
                                checked = uiState.isHapticEnabled,
                                onCheckedChange = {
                                    if (it) {
                                        hapticHelper.performClick()
                                    }
                                    viewModel.setHapticEnabled(context, it)
                                }
                            )
                        }
                    }
                }
            }

            // Language Selector Section
            item(key = "language_section", contentType = "switcher_section") {
                Column {
                    Text(
                        text = stringResource(R.string.language_section_title),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(start = 14.dp, bottom = 4.dp)
                    )
                    Spacer(modifier = Modifier.height(10.dp))

                    val langItems = remember {
                        listOf(
                            SegmentItem("system", "AUTO", Icons.Rounded.Language),
                            SegmentItem("ru", "RU"),
                            SegmentItem("en", "EN")
                        )
                    }

                    M3SettingsSegmentedSwitcher(
                        items = langItems,
                        selectedValue = uiState.currentLanguage,
                        showLabels = true,
                        onSelect = { viewModel.setLanguage(context, it) }
                    )
                }
            }
        }

        // Pinned Collapsing Header
        M3ExpressiveCollapsingHeader(
            title = stringResource(R.string.theme_section_title),
            onNavigateBack = onNavigateBack,
            collapseFractionProvider = collapseFractionProvider,
            modifier = Modifier.align(Alignment.TopCenter)
        )
    }
}
