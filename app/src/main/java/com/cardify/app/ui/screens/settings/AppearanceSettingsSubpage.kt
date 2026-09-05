package com.cardify.app.ui.screens.settings

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.BrightnessAuto
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Contrast
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cardify.app.R
import com.cardify.app.data.local.LocaleHelper
import com.cardify.app.data.local.ThemeMode
import com.cardify.app.ui.components.M3ExpressiveCollapsingHeader
import com.cardify.app.ui.components.M3SettingsSegmentedSwitcher
import com.cardify.app.ui.components.SegmentItem
import com.cardify.app.ui.components.rememberHapticHelper
import com.cardify.app.ui.theme.BottomSheetTopShape
import com.cardify.app.ui.theme.MaterialThemeAdaptive
import com.cardify.app.ui.theme.OnestFamily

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
    var showLanguageBottomSheet by remember { mutableStateOf(false) }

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
            item(key = "language_section", contentType = "language_section") {
                Column {
                    Text(
                        text = stringResource(R.string.language_section_title),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(start = 14.dp, bottom = 4.dp)
                    )
                    Spacer(modifier = Modifier.height(10.dp))

                    val currentLanguageDisplayName = remember(uiState.currentLanguage, context) {
                        LocaleHelper.getLanguageDisplayName(uiState.currentLanguage, context)
                    }

                    Surface(
                        onClick = {
                            hapticHelper.performClick()
                            showLanguageBottomSheet = true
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
                                    Icon(
                                        imageVector = Icons.Rounded.Language,
                                        contentDescription = null,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.width(16.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.language_section_title),
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 16.sp
                                    ),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = currentLanguageDisplayName,
                                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Icon(
                                imageVector = Icons.Rounded.ChevronRight,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                            )
                        }
                    }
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

    if (showLanguageBottomSheet) {
        LanguageSelectionBottomSheet(
            currentLanguage = uiState.currentLanguage,
            onDismiss = { showLanguageBottomSheet = false },
            onSelectLanguage = { langCode ->
                showLanguageBottomSheet = false
                viewModel.setLanguage(context, langCode)
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LanguageSelectionBottomSheet(
    currentLanguage: String,
    onDismiss: () -> Unit,
    onSelectLanguage: (String) -> Unit
) {
    val context = LocalContext.current
    val hapticHelper = rememberHapticHelper()
    val isDark = isSystemInDarkTheme()
    val isOled = MaterialTheme.colorScheme.surface == Color.Black

    val bottomSheetContainerColor = when {
        isOled -> Color.Black
        isDark -> MaterialTheme.colorScheme.surfaceContainerLow
        else -> MaterialTheme.colorScheme.surfaceContainerHigh
    }

    val languages = remember { LocaleHelper.supportedLanguages }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = BottomSheetTopShape,
        containerColor = bottomSheetContainerColor,
        contentColor = MaterialTheme.colorScheme.onSurface,
        dragHandle = {
            BottomSheetDefaults.DragHandle(
                color = MaterialTheme.colorScheme.outlineVariant
            )
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .wrapContentWidth(Alignment.CenterHorizontally)
                .widthIn(max = 620.dp)
                .padding(horizontal = 20.dp)
                .padding(top = 4.dp, bottom = 32.dp)
        ) {
            Text(
                text = stringResource(R.string.language_dialog_title),
                style = MaterialTheme.typography.headlineSmall.copy(
                    fontFamily = OnestFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 24.sp
                ),
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(bottom = 16.dp)
            )

            // Supported languages list
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                languages.forEachIndexed { index, lang ->
                    val isSelected = lang.code == currentLanguage
                    val shape = when {
                        languages.size == 1 -> RoundedCornerShape(24.dp)
                        index == 0 -> RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp, bottomStart = 6.dp, bottomEnd = 6.dp)
                        index == languages.lastIndex -> RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp, bottomStart = 24.dp, bottomEnd = 24.dp)
                        else -> RoundedCornerShape(6.dp)
                    }

                    val title = if (lang.nativeName.isNotEmpty()) lang.nativeName else stringResource(lang.titleRes)
                    val subtitle = lang.subtitleRes?.let { stringResource(it) }

                    Surface(
                        onClick = {
                            hapticHelper.performClick()
                            onSelectLanguage(lang.code)
                        },
                        shape = shape,
                        color = if (isSelected) {
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerHighest
                        },
                        contentColor = MaterialTheme.colorScheme.onSurface,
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
                                color = if (isSelected) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.surfaceVariant
                                },
                                contentColor = if (isSelected) {
                                    MaterialTheme.colorScheme.onPrimary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                modifier = Modifier.size(40.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    if (lang.code == "system") {
                                        Icon(
                                            imageVector = Icons.Rounded.BrightnessAuto,
                                            contentDescription = null,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    } else {
                                        Text(
                                            text = lang.code.uppercase(),
                                            style = MaterialTheme.typography.labelLarge.copy(
                                                fontFamily = OnestFamily,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 14.sp
                                            )
                                        )
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.width(16.dp))

                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = title,
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontFamily = OnestFamily,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 16.sp
                                    ),
                                    color = if (isSelected) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurface
                                    }
                                )
                                if (subtitle != null) {
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = subtitle,
                                        style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.5.sp),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                            if (isSelected) {
                                Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // System settings language action card
            Surface(
                onClick = {
                    hapticHelper.performClick()
                    onDismiss()
                    LocaleHelper.openSystemLanguageSettings(context)
                },
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHighest,
                contentColor = MaterialTheme.colorScheme.onSurface,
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
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.size(40.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.Settings,
                                contentDescription = null,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(16.dp))

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.language_system_settings_action),
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontFamily = OnestFamily,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 15.sp
                            )
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = stringResource(R.string.language_system_settings_subtitle),
                            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}
