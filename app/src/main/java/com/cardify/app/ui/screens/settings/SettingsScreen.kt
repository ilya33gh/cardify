package com.cardify.app.ui.screens.settings

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import kotlin.math.roundToInt
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import com.cardify.app.ui.theme.GoogleSansFlexSlantedBadge
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.zIndex
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalConfiguration
import com.cardify.app.ui.components.M3ExpressiveCollapsingHeader
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cardify.app.R
import com.cardify.app.data.local.ThemeMode
import com.cardify.app.data.local.AiProvider
import com.cardify.app.data.local.AiSettingsHelper
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import com.cardify.app.domain.model.CardCategory
import com.cardify.app.ui.components.*
import com.cardify.app.ui.components.M3SettingsSegmentedSwitcher
import com.cardify.app.ui.components.SegmentItem
import com.cardify.app.ui.components.getCategoryIcon
import com.cardify.app.ui.components.getLocalizedCategoryRes
import com.cardify.app.ui.components.rememberHapticHelper
import com.cardify.app.ui.theme.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Helper to compute M3 Expressive Connected Grouped Item Shapes (6.dp inner seams)
 */
private fun getM3GroupedItemShape(index: Int, totalCount: Int, cornerRadius: Dp = 24.dp, seamRadius: Dp = 6.dp): Shape {
    if (totalCount <= 1) return RoundedCornerShape(cornerRadius)
    return when (index) {
        0 -> RoundedCornerShape(topStart = cornerRadius, topEnd = cornerRadius, bottomStart = seamRadius, bottomEnd = seamRadius)
        totalCount - 1 -> RoundedCornerShape(topStart = seamRadius, topEnd = seamRadius, bottomStart = cornerRadius, bottomEnd = cornerRadius)
        else -> RoundedCornerShape(seamRadius)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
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
    val hapticHelper = rememberHapticHelper()

    var showAddCategoryDialog by remember { mutableStateOf(false) }
    var showResetCategoriesDialog by remember { mutableStateOf(false) }
    var showImportLinkDialog by remember { mutableStateOf(false) }
    var showExportBottomSheet by remember { mutableStateOf(false) }
    var showAiProviderBottomSheet by remember { mutableStateOf(false) }
    var showAiModelBottomSheet by remember { mutableStateOf(false) }
    var categoryToEdit by remember { mutableStateOf<CardCategory?>(null) }
    var categoryToDelete by remember { mutableStateOf<CardCategory?>(null) }
    var revealedCategoryId by remember { mutableStateOf<Long?>(null) }
    val coroutineScope = rememberCoroutineScope()

    LaunchedEffect(categoryToDelete) {
        if (categoryToDelete != null) {
            hapticHelper.performDestructiveWarning()
        }
    }

    // JSON Export Launcher
    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            viewModel.exportBackup(uri)
        }
    }

    // JSON Import Launcher
    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.importBackup(uri)
        }
    }

    // Catima Import Launcher (.zip, .csv, .txt)
    val catimaImportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.importCatimaBackup(uri)
        }
    }

    var showImportBottomSheet by remember { mutableStateOf(false) }

    LaunchedEffect(uiState.message, uiState.messageResId) {
        val msg = uiState.messageResId?.let { resId ->
            context.getString(resId, *uiState.messageArgs.toTypedArray())
        } ?: uiState.message

        msg?.let {
            Toast.makeText(context, it, Toast.LENGTH_SHORT).show()
            viewModel.clearMessage()
        }
    }

    val windowSizeInfo = MaterialThemeAdaptive

    val lazyListState = rememberLazyListState()

    LaunchedEffect(lazyListState.isScrollInProgress) {
        if (lazyListState.isScrollInProgress && revealedCategoryId != null) {
            revealedCategoryId = null
        }
    }

    val statusBarHeight = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val density = LocalDensity.current
    val maxCollapsePx = with(density) { 88.dp.toPx() }
    val collapseFraction by remember {
        derivedStateOf {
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
                .padding(horizontal = windowSizeInfo.horizontalPadding)
                .pointerInput(revealedCategoryId) {
                    if (revealedCategoryId != null) {
                        detectTapGestures {
                            revealedCategoryId = null
                        }
                    }
                },
            verticalArrangement = Arrangement.spacedBy(20.dp),
            contentPadding = PaddingValues(top = statusBarHeight + 56.dp, bottom = 48.dp)
        ) {
            // Header Expanded Space Item
            item(key = "header_spacer", contentType = "header_spacer") {
                Spacer(modifier = Modifier.height(88.dp))
            }

            // 1. Theme Mode Selector Section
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

            // 2. Language Selector Section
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

            // 3. Security & Privacy Section
            item(key = "security_section", contentType = "surface_blocks") {
                Column {
                    Text(
                        text = stringResource(R.string.security_section_title),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(start = 14.dp, bottom = 4.dp)
                    )
                    Spacer(modifier = Modifier.height(10.dp))

                    Column {
                        val appSecurityBottomCorner by animateDpAsState(
                            targetValue = if (uiState.isBiometricEnabled) 24.dp else 6.dp,
                            animationSpec = tween(durationMillis = 280, easing = FastOutSlowInEasing),
                            label = "appSecurityBottomCorner"
                        )
                        val recentAppsTopCorner by animateDpAsState(
                            targetValue = if (uiState.isBiometricEnabled) 24.dp else 6.dp,
                            animationSpec = tween(durationMillis = 280, easing = FastOutSlowInEasing),
                            label = "recentAppsTopCorner"
                        )

                        // Biometric App Lock Block (Top Item)
                        val appLockShape = RoundedCornerShape(
                            topStart = 24.dp,
                            topEnd = 24.dp,
                            bottomStart = appSecurityBottomCorner,
                            bottomEnd = appSecurityBottomCorner
                        )

                        Surface(
                            onClick = {
                                hapticHelper.performClick()
                                viewModel.setBiometricEnabled(context, !uiState.isBiometricEnabled)
                            },
                            shape = appLockShape,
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
                                        Icon(Icons.Rounded.Fingerprint, contentDescription = null, modifier = Modifier.size(22.dp))
                                    }
                                }
                                Spacer(modifier = Modifier.width(16.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = stringResource(R.string.app_lock_title),
                                        style = MaterialTheme.typography.titleMedium.copy(
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 17.sp
                                        )
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = stringResource(R.string.app_lock_subtitle),
                                        style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                Switch(
                                    checked = uiState.isBiometricEnabled,
                                    onCheckedChange = {
                                        hapticHelper.performClick()
                                        viewModel.setBiometricEnabled(context, it)
                                    }
                                )
                            }
                        }

                        // Auto-lock Timeout Styled in Theme Mode / Language Switcher Style
                        AnimatedVisibility(
                            visible = uiState.isBiometricEnabled,
                            enter = expandVertically(animationSpec = tween(280, easing = FastOutSlowInEasing)) + fadeIn(animationSpec = tween(280)),
                            exit = shrinkVertically(animationSpec = tween(280, easing = FastOutSlowInEasing)) + fadeOut(animationSpec = tween(280))
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 10.dp, bottom = 8.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.lock_timeout_title),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(start = 14.dp, bottom = 8.dp)
                                )

                                val timeoutItems = listOf(
                                    SegmentItem(0, stringResource(R.string.lock_timeout_immediately), Icons.Rounded.Bolt),
                                    SegmentItem(60, stringResource(R.string.lock_timeout_1min), Icons.Rounded.Timer),
                                    SegmentItem(300, stringResource(R.string.lock_timeout_5min), Icons.Rounded.HourglassBottom)
                                )

                                M3SettingsSegmentedSwitcher(
                                    items = timeoutItems,
                                    selectedValue = uiState.lockTimeoutSeconds,
                                    showLabels = true,
                                    onSelect = { viewModel.setLockTimeoutSeconds(context, it) }
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(2.dp))

                        // Flag Secure Protection Block (Bottom Item)
                        val recentAppsShape = RoundedCornerShape(
                            topStart = recentAppsTopCorner,
                            topEnd = recentAppsTopCorner,
                            bottomStart = 24.dp,
                            bottomEnd = 24.dp
                        )

                        Surface(
                            onClick = {
                                hapticHelper.performClick()
                                viewModel.setFlagSecureEnabled(context, !uiState.isFlagSecureEnabled)
                            },
                            shape = recentAppsShape,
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
                                        Icon(Icons.Rounded.VisibilityOff, contentDescription = null, modifier = Modifier.size(22.dp))
                                    }
                                }
                                Spacer(modifier = Modifier.width(16.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = stringResource(R.string.recent_apps_title),
                                        style = MaterialTheme.typography.titleMedium.copy(
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 16.sp
                                        )
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = stringResource(R.string.recent_apps_subtitle),
                                        style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                Switch(
                                    checked = uiState.isFlagSecureEnabled,
                                    onCheckedChange = {
                                        hapticHelper.performClick()
                                        viewModel.setFlagSecureEnabled(context, it)
                                    }
                                )
                            }
                        }
                    }
                }
            }

            // AI & Smart Autofill Section (Available only in Google distribution)
            if (AiSettingsHelper.isAiSupported) {
                item(key = "ai_section", contentType = "surface_blocks") {
                    Column {
                        Text(
                            text = stringResource(R.string.ai_section_title),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(start = 14.dp, bottom = 4.dp)
                        )
                        Spacer(modifier = Modifier.height(10.dp))

                        // Card Tracking Setting Row
                        Surface(
                            onClick = {
                                hapticHelper.performClick()
                                viewModel.setCardTrackingEnabled(context, !uiState.isCardTrackingEnabled)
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
                                        Icon(Icons.Rounded.ViewInAr, contentDescription = null, modifier = Modifier.size(22.dp))
                                    }
                                }
                                Spacer(modifier = Modifier.width(16.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = stringResource(R.string.card_tracking_title),
                                            style = MaterialTheme.typography.titleMedium.copy(
                                                fontWeight = FontWeight.SemiBold,
                                                fontSize = 16.sp
                                            ),
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Surface(
                                            shape = RoundedCornerShape(6.dp),
                                            color = MaterialTheme.colorScheme.primaryContainer,
                                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                                        ) {
                                            Text(
                                                text = "β",
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 11.sp
                                                ),
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = stringResource(R.string.card_tracking_subtitle),
                                        style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                Switch(
                                    checked = uiState.isCardTrackingEnabled,
                                    onCheckedChange = {
                                        hapticHelper.performClick()
                                        viewModel.setCardTrackingEnabled(context, it)
                                    }
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                    val aiMainBottomCorner by animateDpAsState(
                        targetValue = if (uiState.isAiEnabled) 6.dp else 24.dp,
                        animationSpec = tween(durationMillis = 280, easing = FastOutSlowInEasing),
                        label = "aiMainBottomCorner"
                    )

                    // 1. Master AI Toggle Card
                    Surface(
                        onClick = {
                            hapticHelper.performClick()
                            viewModel.setAiEnabled(context, !uiState.isAiEnabled)
                        },
                        shape = RoundedCornerShape(
                            topStart = 24.dp,
                            topEnd = 24.dp,
                            bottomStart = aiMainBottomCorner,
                            bottomEnd = aiMainBottomCorner
                        ),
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
                                color = MaterialTheme.colorScheme.tertiaryContainer,
                                contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                                modifier = Modifier.size(40.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(22.dp))
                                }
                            }
                            Spacer(modifier = Modifier.width(16.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = stringResource(R.string.ai_enable_title),
                                        style = MaterialTheme.typography.titleMedium.copy(
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 17.sp
                                        )
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = MaterialTheme.colorScheme.tertiaryContainer,
                                        contentColor = MaterialTheme.colorScheme.onTertiaryContainer
                                    ) {
                                        Text(
                                            text = "β",
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 11.sp
                                            ),
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = stringResource(R.string.ai_enable_subtitle),
                                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Switch(
                                checked = uiState.isAiEnabled,
                                onCheckedChange = {
                                    hapticHelper.performClick()
                                    viewModel.setAiEnabled(context, it)
                                }
                            )
                        }
                    }

                    // 2. Expandable AI Configuration Panel
                    AnimatedVisibility(
                        visible = uiState.isAiEnabled,
                        enter = expandVertically(animationSpec = tween(300, easing = FastOutSlowInEasing)) + fadeIn(tween(250)),
                        exit = shrinkVertically(animationSpec = tween(260, easing = FastOutSlowInEasing)) + fadeOut(tween(200))
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 2.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            // 1. AI Provider Row (Export/Import style)
                            Surface(
                                onClick = {
                                    hapticHelper.performClick()
                                    showAiProviderBottomSheet = true
                                },
                                shape = RoundedCornerShape(6.dp),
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
                                            Icon(Icons.Rounded.Hub, contentDescription = null, modifier = Modifier.size(22.dp))
                                        }
                                    }
                                    Spacer(modifier = Modifier.width(16.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = stringResource(R.string.ai_provider_title),
                                            style = MaterialTheme.typography.titleMedium.copy(
                                                fontWeight = FontWeight.SemiBold,
                                                fontSize = 16.sp
                                            ),
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Spacer(modifier = Modifier.height(2.dp))
                                        Text(
                                            text = when (uiState.aiProvider) {
                                                AiProvider.GEMINI -> stringResource(R.string.ai_provider_gemini)
                                                AiProvider.OPENAI -> stringResource(R.string.ai_provider_openai)
                                                AiProvider.OPENROUTER -> stringResource(R.string.ai_provider_openrouter)
                                            },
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

                            // 2. AI Model Row (Export/Import style)
                            Surface(
                                onClick = {
                                    hapticHelper.performClick()
                                    showAiModelBottomSheet = true
                                },
                                shape = RoundedCornerShape(6.dp),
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
                                            Icon(Icons.Rounded.Bolt, contentDescription = null, modifier = Modifier.size(22.dp))
                                        }
                                    }
                                    Spacer(modifier = Modifier.width(16.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = stringResource(R.string.ai_model_title),
                                            style = MaterialTheme.typography.titleMedium.copy(
                                                fontWeight = FontWeight.SemiBold,
                                                fontSize = 16.sp
                                            ),
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Spacer(modifier = Modifier.height(2.dp))
                                        Text(
                                            text = AiSettingsHelper.getModelDisplayName(uiState.aiModel),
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

                            // 3. Token Saver Mode Row
                            Surface(
                                onClick = {
                                    hapticHelper.performClick()
                                    viewModel.setTokenSaverEnabled(context, !uiState.isTokenSaverEnabled)
                                },
                                shape = RoundedCornerShape(6.dp),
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
                                            Icon(Icons.Rounded.Savings, contentDescription = null, modifier = Modifier.size(22.dp))
                                        }
                                    }
                                    Spacer(modifier = Modifier.width(16.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = stringResource(R.string.ai_token_saver_title),
                                            style = MaterialTheme.typography.titleMedium.copy(
                                                fontWeight = FontWeight.SemiBold,
                                                fontSize = 16.sp
                                            ),
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Spacer(modifier = Modifier.height(2.dp))
                                        Text(
                                            text = stringResource(R.string.ai_token_saver_subtitle),
                                            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Switch(
                                        checked = uiState.isTokenSaverEnabled,
                                        onCheckedChange = {
                                            hapticHelper.performClick()
                                            viewModel.setTokenSaverEnabled(context, it)
                                        }
                                    )
                                }
                            }

                            // 4. API Key Block
                            var isKeyVisible by remember { mutableStateOf(false) }
                            val clipboardManager = LocalClipboardManager.current

                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHighest,
                                border = null,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(16.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = stringResource(R.string.ai_api_key_title),
                                            style = MaterialTheme.typography.titleMedium.copy(
                                                fontWeight = FontWeight.SemiBold,
                                                fontSize = 16.sp
                                            ),
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        // Link to get API key
                                        TextButton(
                                            onClick = {
                                                val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://aistudio.google.com/app/apikey"))
                                                context.startActivity(intent)
                                            },
                                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)
                                        ) {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Text(
                                                    text = stringResource(R.string.ai_api_key_help),
                                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                                    color = MaterialTheme.colorScheme.primary
                                                )
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Icon(
                                                    imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(14.dp),
                                                    tint = MaterialTheme.colorScheme.primary
                                                )
                                            }
                                        }
                                    }

                                    Spacer(modifier = Modifier.height(10.dp))

                                    OutlinedTextField(
                                        value = uiState.aiApiKey,
                                        onValueChange = {
                                            viewModel.setAiApiKey(context, it)
                                            viewModel.clearAiTestResult()
                                        },
                                        placeholder = {
                                            Text(
                                                text = stringResource(R.string.ai_api_key_hint),
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                                            )
                                        },
                                        visualTransformation = if (isKeyVisible) VisualTransformation.None else PasswordVisualTransformation(),
                                        singleLine = true,
                                        shape = RoundedCornerShape(14.dp),
                                        leadingIcon = {
                                            Icon(Icons.Rounded.Key, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                        },
                                        trailingIcon = {
                                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(end = 4.dp)) {
                                                if (uiState.aiApiKey.isBlank()) {
                                                    IconButton(onClick = {
                                                        val clipText = clipboardManager.getText()?.text
                                                        if (!clipText.isNullOrBlank()) {
                                                            hapticHelper.performClick()
                                                            viewModel.setAiApiKey(context, clipText)
                                                        }
                                                    }) {
                                                        Icon(Icons.Rounded.ContentPaste, contentDescription = "Paste", modifier = Modifier.size(20.dp))
                                                    }
                                                } else {
                                                    IconButton(onClick = { isKeyVisible = !isKeyVisible }) {
                                                        Icon(
                                                            imageVector = if (isKeyVisible) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                                            contentDescription = "Toggle visibility",
                                                            modifier = Modifier.size(20.dp)
                                                        )
                                                    }
                                                }
                                            }
                                        },
                                        colors = OutlinedTextFieldDefaults.colors(
                                            focusedBorderColor = MaterialTheme.colorScheme.primary,
                                            unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                                            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                                        ),
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                            }

                            // Test Connection & Status Block (Bottom Connected Item)
                            Surface(
                                shape = RoundedCornerShape(
                                    topStart = 6.dp,
                                    topEnd = 6.dp,
                                    bottomStart = 24.dp,
                                    bottomEnd = 24.dp
                                ),
                                color = MaterialTheme.colorScheme.surfaceContainerHighest,
                                border = null,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(16.dp)
                                ) {
                                    Button(
                                        onClick = {
                                            hapticHelper.performClick()
                                            viewModel.testAiConnection(uiState.aiApiKey, uiState.aiModel)
                                        },
                                        enabled = uiState.aiApiKey.isNotBlank() && !uiState.isTestingAiConnection,
                                        shape = PillShape,
                                        modifier = Modifier.fillMaxWidth(),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = MaterialTheme.colorScheme.primary,
                                            contentColor = MaterialTheme.colorScheme.onPrimary
                                        )
                                    ) {
                                        if (uiState.isTestingAiConnection) {
                                            CircularProgressIndicator(
                                                color = MaterialTheme.colorScheme.onPrimary,
                                                modifier = Modifier.size(18.dp),
                                                strokeWidth = 2.dp
                                            )
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text(stringResource(R.string.ai_test_connection_loading))
                                        } else {
                                            Icon(Icons.Rounded.NetworkCheck, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text(stringResource(R.string.ai_test_connection_action))
                                        }
                                    }

                                    // Status Banner
                                    uiState.aiTestConnectionResult?.let { result ->
                                        Spacer(modifier = Modifier.height(10.dp))
                                        val isSuccess = result.isSuccess
                                        val bannerColor = if (isSuccess) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.errorContainer
                                        val bannerContentColor = if (isSuccess) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onErrorContainer

                                        Surface(
                                            shape = RoundedCornerShape(12.dp),
                                            color = bannerColor,
                                            contentColor = bannerContentColor,
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(12.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Icon(
                                                    imageVector = if (isSuccess) Icons.Rounded.CheckCircle else Icons.Rounded.ErrorOutline,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(20.dp)
                                                )
                                                Spacer(modifier = Modifier.width(10.dp))
                                                Text(
                                                    text = if (isSuccess) {
                                                        stringResource(R.string.ai_test_connection_success, result.getOrNull() ?: "")
                                                    } else {
                                                        stringResource(R.string.ai_test_connection_error, result.exceptionOrNull()?.message ?: "Unknown error")
                                                    },
                                                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium)
                                                )
                                            }
                                        }
                                    }

                                    Spacer(modifier = Modifier.height(8.dp))

                                    // Privacy Note
                                    Row(
                                        verticalAlignment = Alignment.Top,
                                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Security,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = stringResource(R.string.ai_privacy_note),
                                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // 4. Backup and Restore Section
            item(key = "backup_section", contentType = "surface_blocks") {
                Column {
                    Text(
                        text = stringResource(R.string.backup_section_title),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(start = 14.dp, bottom = 4.dp)
                    )
                    Spacer(modifier = Modifier.height(10.dp))

                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        // Export JSON Block
                        Surface(
                            onClick = {
                                showExportBottomSheet = true
                            },
                            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp, bottomStart = 6.dp, bottomEnd = 6.dp),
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
                                        Icon(Icons.Rounded.FileUpload, contentDescription = null, modifier = Modifier.size(22.dp))
                                    }
                                }
                                Spacer(modifier = Modifier.width(16.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = stringResource(R.string.export_json_title),
                                        style = MaterialTheme.typography.titleMedium.copy(
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 16.sp
                                        )
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = stringResource(R.string.export_json_subtitle),
                                        style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2,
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

                        // Import Block
                        Surface(
                            onClick = {
                                showImportBottomSheet = true
                            },
                            shape = RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp, bottomStart = 24.dp, bottomEnd = 24.dp),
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
                                        Icon(Icons.Rounded.FileDownload, contentDescription = null, modifier = Modifier.size(22.dp))
                                    }
                                }
                                Spacer(modifier = Modifier.width(16.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = stringResource(R.string.import_action_title),
                                        style = MaterialTheme.typography.titleMedium.copy(
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 16.sp
                                        )
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = stringResource(R.string.import_action_subtitle),
                                        style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2,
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

            // 5. Categories Section (M3 Expressive Connected Group with 2.dp Seams)
            item(key = "categories_section", contentType = "categories_list") {
                Column {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.categories_section_title),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(start = 14.dp)
                        )

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            FilledTonalButton(
                                onClick = {
                                    hapticHelper.performDestructiveWarning()
                                    showResetCategoriesDialog = true
                                },
                                shape = PillShape,
                                colors = ButtonDefaults.filledTonalButtonColors(
                                    containerColor = MaterialTheme.colorScheme.errorContainer,
                                    contentColor = MaterialTheme.colorScheme.onErrorContainer
                                ),
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                            ) {
                                Icon(Icons.Rounded.RestartAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = stringResource(R.string.reset_categories_action),
                                    style = MaterialTheme.typography.labelLarge
                                )
                            }

                            FilledTonalButton(
                                onClick = { showAddCategoryDialog = true },
                                shape = PillShape,
                                colors = ButtonDefaults.filledTonalButtonColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp)
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = stringResource(R.string.add_category_action),
                                    style = MaterialTheme.typography.labelLarge
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    // Connected Category Rows with 2.dp inner seams and Drag & Drop Reordering with Edge Auto-Scroll
                    val density = LocalDensity.current
                    val seamPx = with(density) { 2.dp.toPx() }
                    var measuredItemHeightPx by remember { mutableFloatStateOf(0f) }
                    val effectiveSlotHeight = if (measuredItemHeightPx > 0f) measuredItemHeightPx + seamPx else with(density) { 72.dp.toPx() }

                    var localCategories by remember(uiState.categories) { mutableStateOf(uiState.categories) }
                    var draggingCategoryId by remember { mutableStateOf<Long?>(null) }
                    var dragOffsetY by remember { mutableFloatStateOf(0f) }
                    var autoScrollSpeed by remember { mutableFloatStateOf(0f) }

                    val configuration = LocalConfiguration.current
                    val screenHeightDp = configuration.screenHeightDp.dp
                    val screenHeightPx = with(density) { screenHeightDp.toPx() }
                    val topScrollThreshold = with(density) { (statusBarHeight + 120.dp).toPx() }
                    val bottomScrollThreshold = screenHeightPx - with(density) { 90.dp.toPx() }

                    LaunchedEffect(uiState.categories) {
                        if (draggingCategoryId == null) {
                            localCategories = uiState.categories
                        }
                    }

                    // Auto-scroll loop while dragging category near screen boundaries
                    LaunchedEffect(draggingCategoryId, autoScrollSpeed) {
                        if (draggingCategoryId != null && autoScrollSpeed != 0f) {
                            while (isActive) {
                                lazyListState.scrollBy(autoScrollSpeed)
                                dragOffsetY += autoScrollSpeed

                                val cur = localCategories.indexOfFirst { it.id == draggingCategoryId }
                                if (cur != -1) {
                                    val swapThreshold = effectiveSlotHeight * 0.65f
                                    if (dragOffsetY > swapThreshold && cur < localCategories.size - 1) {
                                        val mutable = localCategories.toMutableList()
                                        val item = mutable.removeAt(cur)
                                        mutable.add(cur + 1, item)
                                        localCategories = mutable
                                        dragOffsetY -= effectiveSlotHeight
                                        hapticHelper.performTick()
                                    } else if (dragOffsetY < -swapThreshold && cur > 0) {
                                        val mutable = localCategories.toMutableList()
                                        val item = mutable.removeAt(cur)
                                        mutable.add(cur - 1, item)
                                        localCategories = mutable
                                        dragOffsetY += effectiveSlotHeight
                                        hapticHelper.performTick()
                                    }
                                }
                                delay(16)
                            }
                        }
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        val categoriesCount = localCategories.size
                        localCategories.forEachIndexed { index, category ->
                            val itemShape = remember(index, categoriesCount) {
                                getM3GroupedItemShape(index = index, totalCount = categoriesCount)
                            }
                            val isThisDragging = (draggingCategoryId == category.id)
                            val isAnyDragging = (draggingCategoryId != null)

                            key(category.id) {
                                M3SwipeableCategoryRow(
                                    category = category,
                                    index = index,
                                    totalCount = categoriesCount,
                                    isRevealed = (revealedCategoryId == category.id),
                                    isDragging = isThisDragging,
                                    isAnyDragging = isAnyDragging,
                                    dragOffsetY = if (isThisDragging) dragOffsetY else 0f,
                                    onMeasuredHeight = { h ->
                                        if (measuredItemHeightPx == 0f && h > 0f) {
                                            measuredItemHeightPx = h
                                        }
                                    },
                                    onStartDrag = {
                                        revealedCategoryId = null
                                        draggingCategoryId = category.id
                                        dragOffsetY = 0f
                                        autoScrollSpeed = 0f
                                        hapticHelper.performHeavyClick()
                                    },
                                    onDrag = { deltaY, pointerWindowY ->
                                        dragOffsetY += deltaY
                                        val cur = localCategories.indexOfFirst { it.id == draggingCategoryId }
                                        if (cur != -1) {
                                            val swapThreshold = effectiveSlotHeight * 0.65f
                                            if (dragOffsetY > swapThreshold && cur < localCategories.size - 1) {
                                                val mutable = localCategories.toMutableList()
                                                val item = mutable.removeAt(cur)
                                                mutable.add(cur + 1, item)
                                                localCategories = mutable
                                                dragOffsetY -= effectiveSlotHeight
                                                hapticHelper.performTick()
                                            } else if (dragOffsetY < -swapThreshold && cur > 0) {
                                                val mutable = localCategories.toMutableList()
                                                val item = mutable.removeAt(cur)
                                                mutable.add(cur - 1, item)
                                                localCategories = mutable
                                                dragOffsetY += effectiveSlotHeight
                                                hapticHelper.performTick()
                                            }
                                        }

                                        // Determine auto-scroll speed based on distance to screen edges
                                        autoScrollSpeed = when {
                                            pointerWindowY > 0f && pointerWindowY < topScrollThreshold -> {
                                                val ratio = ((topScrollThreshold - pointerWindowY) / topScrollThreshold.coerceAtLeast(1f)).coerceIn(0.1f, 1f)
                                                -with(density) { (12.dp * ratio).toPx() }
                                            }
                                            pointerWindowY > bottomScrollThreshold -> {
                                                val span = (screenHeightPx - bottomScrollThreshold).coerceAtLeast(1f)
                                                val ratio = ((pointerWindowY - bottomScrollThreshold) / span).coerceIn(0.1f, 1f)
                                                with(density) { (12.dp * ratio).toPx() }
                                            }
                                            else -> 0f
                                        }
                                    },
                                    onEndDrag = {
                                        autoScrollSpeed = 0f
                                        draggingCategoryId = null
                                        dragOffsetY = 0f
                                        hapticHelper.performClick()
                                        viewModel.reorderCategories(localCategories)
                                    },
                                    onCancelDrag = {
                                        autoScrollSpeed = 0f
                                        draggingCategoryId = null
                                        dragOffsetY = 0f
                                        localCategories = uiState.categories
                                    },
                                    onToggleReveal = {
                                        revealedCategoryId = if (revealedCategoryId == category.id) null else category.id
                                    },
                                    onEdit = {
                                        categoryToEdit = category
                                        revealedCategoryId = null
                                    },
                                    onDelete = {
                                        categoryToDelete = category
                                        revealedCategoryId = null
                                    }
                                )
                            }
                        }
                    }
                }
            }

            // App About Section
            item(key = "about_section", contentType = "about_card") {
                Column {
                    Surface(
                        shape = RoundedCornerShape(24.dp),
                        color = MaterialTheme.colorScheme.primaryContainer,
                        border = null,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = "Cardify",
                                style = MaterialTheme.typography.titleLarge.copy(
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 24.sp
                                ),
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )

                            Spacer(modifier = Modifier.height(4.dp))

                            Surface(
                                shape = PillShape,
                                color = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            ) {
                                val distributionTag = if (com.cardify.app.BuildConfig.FLAVOR.equals("google", ignoreCase = true)) "google" else "foss"
                                Text(
                                    text = "v${com.cardify.app.BuildConfig.VERSION_NAME.removePrefix("v")} • $distributionTag",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = GoogleSansFlexSlantedBadge,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 11.sp
                                    ),
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                                )
                            }

                            Spacer(modifier = Modifier.height(8.dp))

                            Text(
                                text = "Ultra-Expressive M3 • Offline-First",
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                            )

                            Spacer(modifier = Modifier.height(14.dp))

                            // GitHub Repository Link Button
                            Surface(
                                onClick = {
                                    hapticHelper.performClick()
                                    val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/ilya33gh/cardify"))
                                    try {
                                        context.startActivity(intent)
                                    } catch (e: Exception) {
                                        Toast.makeText(context, "Could not open browser", Toast.LENGTH_SHORT).show()
                                    }
                                },
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = null,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Code,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp),
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                        Text(
                                            text = "github.com/ilya33gh/cardify",
                                            style = MaterialTheme.typography.labelMedium.copy(
                                                fontFamily = GoogleSansFlexDisplay,
                                                fontWeight = FontWeight.SemiBold
                                            ),
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(24.dp))
                }
            }
        }

        // Pinned Collapsing Header on top
        M3ExpressiveCollapsingHeader(
            title = stringResource(R.string.settings_title),
            onNavigateBack = onNavigateBack,
            collapseFraction = collapseFraction,
            modifier = Modifier.align(Alignment.TopCenter)
        )
    }

    if (showExportBottomSheet) {
        ExportSourceBottomSheet(
            onDismiss = { showExportBottomSheet = false },
            onSelectLink = {
                showExportBottomSheet = false
                coroutineScope.launch {
                    val link = viewModel.generateAllCardsDeepLink()
                    if (link != null) {
                        val sendIntent = Intent().apply {
                            action = Intent.ACTION_SEND
                            putExtra(Intent.EXTRA_TEXT, link)
                            type = "text/plain"
                        }
                        context.startActivity(Intent.createChooser(sendIntent, context.getString(R.string.export_dialog_title)))
                    } else {
                        Toast.makeText(context, context.getString(R.string.no_cards_to_export), Toast.LENGTH_SHORT).show()
                    }
                }
            },
            onSelectJson = {
                showExportBottomSheet = false
                val timestamp = System.currentTimeMillis()
                exportLauncher.launch("cardify_backup_$timestamp.json")
            }
        )
    }

    if (showImportBottomSheet) {
        ImportSourceBottomSheet(
            onDismiss = { showImportBottomSheet = false },
            onSelectCardifyJson = {
                showImportBottomSheet = false
                importLauncher.launch(arrayOf("application/json", "*/*"))
            },
            onSelectCatima = {
                showImportBottomSheet = false
                catimaImportLauncher.launch(arrayOf("*/*"))
            },
            onSelectLink = {
                showImportBottomSheet = false
                showImportLinkDialog = true
            }
        )
    }

    if (showAiProviderBottomSheet) {
        AiProviderBottomSheet(
            currentProvider = uiState.aiProvider,
            onDismiss = { showAiProviderBottomSheet = false },
            onSelectProvider = { provider ->
                showAiProviderBottomSheet = false
                viewModel.setAiProvider(context, provider)
            }
        )
    }

    if (showAiModelBottomSheet) {
        AiModelBottomSheet(
            currentModel = uiState.aiModel,
            models = availableAiModels,
            isLoading = isLoadingAiModels,
            hasApiKey = uiState.aiApiKey.isNotBlank(),
            onRefresh = {
                viewModel.refreshAiModels(context)
            },
            onDismiss = { showAiModelBottomSheet = false },
            onSelectModel = { model ->
                viewModel.setAiModel(context, model)
                viewModel.clearAiTestResult()
                showAiModelBottomSheet = false
            }
        )
    }

    if (showImportLinkDialog) {
        ImportFromLinkDialog(
            onDismiss = { showImportLinkDialog = false },
            onImportSingle = { payload ->
                showImportLinkDialog = false
                onNavigateToAddCard?.invoke(
                    payload.barcodeValue,
                    payload.barcodeFormat,
                    payload.title,
                    payload.colorHex,
                    payload.notes,
                    payload.categoryName
                )
            },
            onImportBatch = { cards ->
                showImportLinkDialog = false
                viewModel.batchImportCards(cards)
            }
        )
    }

    if (showAddCategoryDialog) {
        var categoryName by remember { mutableStateOf("") }
        var selectedColorHex by remember { mutableStateOf("blue") }
        val iconsList = listOf(
            "shopping_cart", "checkroom", "local_pharmacy", "local_gas_station",
            "restaurant", "devices", "sports_esports", "fitness_center", "local_cafe", "card_giftcard"
        )
        var selectedIcon by remember { mutableStateOf(iconsList.first()) }

        AlertDialog(
            onDismissRequest = { showAddCategoryDialog = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
            shape = RoundedCornerShape(24.dp),
            title = {
                Text(
                    text = stringResource(R.string.new_category_title),
                    fontWeight = FontWeight.Black,
                    fontFamily = OnestFamily,
                    maxLines = 1,
                    softWrap = false
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    OutlinedTextField(
                        value = categoryName,
                        onValueChange = { categoryName = it },
                        label = { Text(stringResource(R.string.category_name_label)) },
                        singleLine = true,
                        shape = ExpressiveButtonShape,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Text(
                        text = stringResource(R.string.category_icon_label),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Black
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        iconsList.take(5).forEach { iconName ->
                            val isSelected = selectedIcon == iconName
                            Surface(
                                onClick = { selectedIcon = iconName },
                                shape = CircleShape,
                                color = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                                contentColor = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(40.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(getCategoryIcon(iconName), contentDescription = null, modifier = Modifier.size(22.dp))
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.addCategory(categoryName, selectedColorHex, selectedIcon)
                        showAddCategoryDialog = false
                    },
                    shape = PillShape
                ) {
                    Text(
                        text = stringResource(R.string.create_action),
                        fontWeight = FontWeight.Black,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddCategoryDialog = false }) {
                    Text(
                        text = stringResource(R.string.cancel_action),
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        )
    }

    categoryToEdit?.let { category ->
        var categoryName by remember { mutableStateOf(category.name) }
        var selectedColorHex by remember { mutableStateOf(category.colorHex) }
        val iconsList = listOf(
            "shopping_cart", "checkroom", "local_pharmacy", "local_gas_station",
            "restaurant", "devices", "sports_esports", "fitness_center", "local_cafe", "card_giftcard"
        )
        var selectedIcon by remember { mutableStateOf(category.iconName) }

        AlertDialog(
            onDismissRequest = { categoryToEdit = null },
            containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
            shape = RoundedCornerShape(24.dp),
            title = {
                Text(
                    text = stringResource(R.string.edit_category_title),
                    fontWeight = FontWeight.Black,
                    fontFamily = OnestFamily,
                    maxLines = 1,
                    softWrap = false
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    OutlinedTextField(
                        value = categoryName,
                        onValueChange = { categoryName = it },
                        label = { Text(stringResource(R.string.category_name_label)) },
                        singleLine = true,
                        shape = ExpressiveButtonShape,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Text(
                        text = stringResource(R.string.category_icon_label),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Black
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        iconsList.take(5).forEach { iconName ->
                            val isSelected = selectedIcon == iconName
                            Surface(
                                onClick = { selectedIcon = iconName },
                                shape = CircleShape,
                                color = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                                contentColor = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(40.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(getCategoryIcon(iconName), contentDescription = null, modifier = Modifier.size(22.dp))
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.updateCategory(category.copy(name = categoryName, colorHex = selectedColorHex, iconName = selectedIcon))
                        categoryToEdit = null
                    },
                    shape = PillShape
                ) {
                    Text(
                        text = stringResource(R.string.save_action),
                        fontWeight = FontWeight.Black,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { categoryToEdit = null }) {
                    Text(
                        text = stringResource(R.string.cancel_action),
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        )
    }

    categoryToDelete?.let { category ->
        AlertDialog(
            onDismissRequest = { categoryToDelete = null },
            containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
            shape = RoundedCornerShape(24.dp),
            title = {
                Text(
                    text = stringResource(R.string.delete_category_dialog_title),
                    fontWeight = FontWeight.Black,
                    fontFamily = OnestFamily,
                    maxLines = 1,
                    softWrap = false
                )
            },
            text = {
                Text(
                    text = stringResource(R.string.delete_category_dialog_desc, category.name),
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.deleteCategory(category.id)
                        categoryToDelete = null
                    },
                    shape = PillShape,
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text(
                        text = stringResource(R.string.delete_action),
                        fontWeight = FontWeight.Black,
                        color = MaterialTheme.colorScheme.onError,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { categoryToDelete = null }) {
                    Text(
                        text = stringResource(R.string.cancel_action),
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        )
    }

    if (showResetCategoriesDialog) {
        AlertDialog(
            onDismissRequest = { showResetCategoriesDialog = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
            shape = RoundedCornerShape(24.dp),
            title = {
                Text(
                    text = stringResource(R.string.reset_categories_dialog_title),
                    fontWeight = FontWeight.Black,
                    fontFamily = OnestFamily,
                    maxLines = 1,
                    softWrap = false
                )
            },
            text = {
                Text(
                    text = stringResource(R.string.reset_categories_dialog_message),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        hapticHelper.performDestructiveWarning()
                        viewModel.resetCategories()
                        showResetCategoriesDialog = false
                    },
                    shape = PillShape,
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text(
                        text = stringResource(R.string.reset_categories_action),
                        fontWeight = FontWeight.Black,
                        color = MaterialTheme.colorScheme.onError,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showResetCategoriesDialog = false }) {
                    Text(
                        text = stringResource(R.string.cancel_action),
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        )
    }
}

/**
 * Material 3 Expressive Category Row with Slope-Checked Gesture Detection for 120 FPS Fluid Scrolling
 */
@Composable
private fun M3SwipeableCategoryRow(
    category: CardCategory,
    index: Int,
    totalCount: Int,
    isRevealed: Boolean,
    isDragging: Boolean = false,
    isAnyDragging: Boolean = false,
    dragOffsetY: Float = 0f,
    onMeasuredHeight: (Float) -> Unit = {},
    onStartDrag: () -> Unit = {},
    onDrag: (deltaY: Float, pointerWindowY: Float) -> Unit = { _, _ -> },
    onEndDrag: () -> Unit = {},
    onCancelDrag: () -> Unit = {},
    onToggleReveal: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val dynamicCornerRadius by animateDpAsState(
        targetValue = if (isDragging || isRevealed) 24.dp else 6.dp,
        animationSpec = spring<Dp>(dampingRatio = 0.7f, stiffness = Spring.StiffnessMediumLow),
        label = "categoryRowCornerAnim"
    )

    val itemShape = remember(index, totalCount, dynamicCornerRadius) {
        if (totalCount <= 1) {
            RoundedCornerShape(24.dp)
        } else when (index) {
            0 -> RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp, bottomStart = dynamicCornerRadius, bottomEnd = dynamicCornerRadius)
            totalCount - 1 -> RoundedCornerShape(topStart = dynamicCornerRadius, topEnd = dynamicCornerRadius, bottomStart = 24.dp, bottomEnd = 24.dp)
            else -> RoundedCornerShape(dynamicCornerRadius)
        }
    }
    val density = LocalDensity.current
    val maxRevealPx = remember(density) { with(density) { 106.dp.toPx() } }
    val revealOffset = remember { Animatable(0f) }
    val coroutineScope = rememberCoroutineScope()

    val fastTweenSpec = remember { tween<Float>(durationMillis = 210, easing = FastOutSlowInEasing) }

    val horizontalEdgeSpring = remember {
        spring<Float>(
            dampingRatio = 0.65f,
            stiffness = Spring.StiffnessMediumLow
        )
    }

    val buttonScaleX by animateFloatAsState(
        targetValue = if (isRevealed) 1f else 0.82f,
        animationSpec = horizontalEdgeSpring,
        label = "buttonScaleX"
    )

    LaunchedEffect(isRevealed, maxRevealPx) {
        val targetPx = if (isRevealed) -maxRevealPx else 0f
        if (revealOffset.targetValue != targetPx) {
            revealOffset.animateTo(targetPx, fastTweenSpec)
        }
    }

    val hapticHelper = rememberHapticHelper()
    var lastSwipeHapticPx by remember { mutableFloatStateOf(0f) }

    val revealFraction = (-revealOffset.value / maxRevealPx).coerceIn(0f, 1f)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .zIndex(if (isDragging) 10f else 1f)
            .graphicsLayer {
                translationY = dragOffsetY
                scaleX = if (isDragging) 1.03f else 1.0f
                scaleY = if (isDragging) 1.03f else 1.0f
                shadowElevation = if (isDragging) 24f else 0f
            }
            .pointerInput(category.id, isRevealed, isAnyDragging) {
                if (isAnyDragging) return@pointerInput
                var isHorizontalDrag = false
                detectHorizontalDragGestures(
                    onDragStart = { isHorizontalDrag = false },
                    onDragEnd = {
                        if (isHorizontalDrag) {
                            coroutineScope.launch {
                                val currentPx = revealOffset.value
                                val shouldBeRevealed = currentPx < -maxRevealPx * 0.35f
                                if (shouldBeRevealed != isRevealed) {
                                    hapticHelper.performClick()
                                    onToggleReveal()
                                } else {
                                    val targetPx = if (isRevealed) -maxRevealPx else 0f
                                    revealOffset.animateTo(targetPx, fastTweenSpec)
                                }
                            }
                        }
                    },
                    onDragCancel = {
                        coroutineScope.launch {
                            val targetPx = if (isRevealed) -maxRevealPx else 0f
                            revealOffset.animateTo(targetPx, fastTweenSpec)
                        }
                    },
                    onHorizontalDrag = { change, dragAmount ->
                        val dx = kotlin.math.abs(change.positionChange().x)
                        val dy = kotlin.math.abs(change.positionChange().y)
                        if (dx > dy * 1.2f || isHorizontalDrag) {
                            isHorizontalDrag = true
                            change.consume()
                            coroutineScope.launch {
                                val newPx = (revealOffset.value + dragAmount).coerceIn(-maxRevealPx, 0f)
                                if (kotlin.math.abs(newPx - lastSwipeHapticPx) >= 24f) {
                                    hapticHelper.performTick()
                                    lastSwipeHapticPx = newPx
                                }
                                revealOffset.snapTo(newPx)
                            }
                        }
                    }
                )
            },
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Main Category Surface
        Surface(
            shape = itemShape,
            color = MaterialTheme.colorScheme.surfaceContainerHighest,
            border = null,
            shadowElevation = if (isDragging) 8.dp else 0.dp,
            modifier = Modifier
                .weight(1f)
                .onGloballyPositioned { coords ->
                    if (coords.size.height > 0) {
                        onMeasuredHeight(coords.size.height.toFloat())
                    }
                },
            onClick = {
                if (isRevealed) {
                    onToggleReveal()
                }
            }
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .clipToBounds()
                ) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(40.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = getCategoryIcon(category.iconName),
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }

                    val localizedRes = getLocalizedCategoryRes(category.name)
                    val displayName = if (localizedRes != null) stringResource(localizedRes) else category.name

                    Text(
                        text = displayName,
                        style = MaterialTheme.typography.bodyLarge.copy(
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 16.sp
                        ),
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Clip
                    )
                }

                // Solid background zone next to drag handle (=) that covers the text cleanly on swipe
                var dragHandleCoordinates by remember { mutableStateOf<androidx.compose.ui.layout.LayoutCoordinates?>(null) }
                Box(
                    modifier = Modifier
                        .onGloballyPositioned { dragHandleCoordinates = it }
                        .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                        .padding(start = 12.dp)
                        .size(40.dp)
                        .pointerInput(category.id) {
                            detectDragGesturesAfterLongPress(
                                onDragStart = { onStartDrag() },
                                onDrag = { change, dragAmount ->
                                    change.consume()
                                    val windowY = dragHandleCoordinates?.localToWindow(change.position)?.y ?: 0f
                                    onDrag(dragAmount.y, windowY)
                                },
                                onDragEnd = { onEndDrag() },
                                onDragCancel = { onCancelDrag() }
                            )
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DragHandle,
                        contentDescription = stringResource(R.string.reorder_action),
                        tint = if (isDragging) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }
        }

        // Outside Action Buttons Container
        if (revealFraction > 0f) {
            val totalWidth = 106.dp * revealFraction
            val gapWidth = 6.dp * revealFraction

            Spacer(modifier = Modifier.width(gapWidth))

            Box(
                modifier = Modifier
                    .width(totalWidth)
                    .clipToBounds(),
                contentAlignment = Alignment.CenterEnd
            ) {
                Row(
                    modifier = Modifier.graphicsLayer {
                        alpha = revealFraction.coerceIn(0f, 1f)
                        scaleX = buttonScaleX
                        scaleY = 1.0f
                    },
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Edit Action Button (Vertical Stadium Capsule)
                    Surface(
                        onClick = onEdit,
                        shape = RoundedCornerShape(24.dp),
                        color = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier
                            .width(50.dp)
                            .height(68.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.Edit,
                                contentDescription = stringResource(R.string.edit_action),
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }

                    // Delete Action Button (Vertical Stadium Capsule)
                    Surface(
                        onClick = onDelete,
                        shape = RoundedCornerShape(24.dp),
                        color = MaterialTheme.colorScheme.errorContainer,
                        contentColor = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier
                            .width(50.dp)
                            .height(68.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.Delete,
                                contentDescription = stringResource(R.string.delete_action),
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ImportSourceBottomSheet(
    onDismiss: () -> Unit,
    onSelectCardifyJson: () -> Unit,
    onSelectCatima: () -> Unit,
    onSelectLink: () -> Unit
) {
    val hapticHelper = rememberHapticHelper()
    val isDark = isSystemInDarkTheme()
    val isOled = MaterialTheme.colorScheme.surface == Color.Black

    val bottomSheetContainerColor = when {
        isOled -> Color.Black
        isDark -> MaterialTheme.colorScheme.surfaceContainerLow
        else -> MaterialTheme.colorScheme.surfaceContainerHigh
    }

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
                text = stringResource(R.string.import_dialog_title),
                style = MaterialTheme.typography.headlineSmall.copy(
                    fontFamily = OnestFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 24.sp
                ),
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(bottom = 16.dp)
            )

            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                // Cardify JSON Option (Top item with 24.dp top corners and 6.dp micro-corners at bottom)
                Surface(
                    onClick = {
                        hapticHelper.performClick()
                        onSelectCardifyJson()
                    },
                    shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp, bottomStart = 6.dp, bottomEnd = 6.dp),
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
                            color = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(40.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.AccountBalanceWallet,
                                    contentDescription = null,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(16.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.import_source_cardify_title),
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontFamily = OnestFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 16.sp
                                )
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = stringResource(R.string.import_source_cardify_subtitle),
                                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.5.sp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Icon(
                            imageVector = Icons.Rounded.ChevronRight,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                        )
                    }
                }

                // Link / Clipboard Option (Middle item with 6.dp rounded corners)
                Surface(
                    onClick = {
                        hapticHelper.performClick()
                        onSelectLink()
                    },
                    shape = RoundedCornerShape(6.dp),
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
                            color = MaterialTheme.colorScheme.tertiaryContainer,
                            contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                            modifier = Modifier.size(40.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.Link,
                                    contentDescription = null,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(16.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.import_source_link_title),
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontFamily = OnestFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 16.sp
                                )
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = stringResource(R.string.import_source_link_subtitle),
                                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.5.sp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Icon(
                            imageVector = Icons.Rounded.ChevronRight,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                        )
                    }
                }

                // Catima Option (Bottom item with 6.dp top and 24.dp bottom corners)
                Surface(
                    onClick = {
                        hapticHelper.performClick()
                        onSelectCatima()
                    },
                    shape = RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp, bottomStart = 24.dp, bottomEnd = 24.dp),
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
                                    imageVector = Icons.Rounded.SwapHoriz,
                                    contentDescription = null,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(16.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.import_source_catima_title),
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontFamily = OnestFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 16.sp
                                )
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = stringResource(R.string.import_source_catima_subtitle),
                                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.5.sp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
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
}

@Composable
private fun ImportFromLinkDialog(
    onDismiss: () -> Unit,
    onImportSingle: (com.cardify.app.domain.util.SharedCardPayload) -> Unit,
    onImportBatch: (List<com.cardify.app.domain.util.SharedCardPayload>) -> Unit
) {
    val context = LocalContext.current
    val hapticHelper = rememberHapticHelper()
    var rawInput by remember { mutableStateOf("") }
    var isError by remember { mutableStateOf(false) }

    // Auto-read clipboard on appear if valid
    LaunchedEffect(Unit) {
        try {
            val clipboard = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
            val clipText = clipboard.primaryClip?.getItemAt(0)?.text?.toString() ?: ""
            if (clipText.isNotBlank()) {
                val payload = com.cardify.app.domain.util.CardDeepLinkHelper.parseRawText(clipText)
                if (payload != null) {
                    rawInput = clipText
                }
            }
        } catch (_: Throwable) { }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
        shape = RoundedCornerShape(24.dp),
        title = {
            Text(
                text = stringResource(R.string.import_link_dialog_title),
                fontWeight = FontWeight.Bold,
                fontFamily = OnestFamily,
                fontSize = 20.sp
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = stringResource(R.string.import_link_dialog_desc),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                OutlinedTextField(
                    value = rawInput,
                    onValueChange = {
                        rawInput = it
                        isError = false
                    },
                    placeholder = { Text(stringResource(R.string.import_link_placeholder)) },
                    isError = isError,
                    supportingText = if (isError) {
                        { Text(stringResource(R.string.import_link_not_found), color = MaterialTheme.colorScheme.error) }
                    } else null,
                    trailingIcon = {
                        IconButton(
                            onClick = {
                                hapticHelper.performClick()
                                try {
                                    val clipboard = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                                    val clipText = clipboard.primaryClip?.getItemAt(0)?.text?.toString() ?: ""
                                    if (clipText.isNotBlank()) {
                                        rawInput = clipText
                                        isError = false
                                    }
                                } catch (_: Throwable) { }
                            }
                        ) {
                            Icon(Icons.Rounded.ContentPaste, contentDescription = stringResource(R.string.import_link_paste_action))
                        }
                    },
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth(),
                    maxLines = 3
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val cards = com.cardify.app.domain.util.CardDeepLinkHelper.parseRawTextCards(rawInput)
                    if (cards.size > 1) {
                        hapticHelper.performClick()
                        onImportBatch(cards)
                    } else if (cards.size == 1) {
                        hapticHelper.performClick()
                        onImportSingle(cards.first())
                    } else {
                        hapticHelper.performDestructiveWarning()
                        isError = true
                    }
                },
                shape = RoundedCornerShape(14.dp)
            ) {
                Text(stringResource(R.string.import_link_open_action))
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                shape = RoundedCornerShape(14.dp)
            ) {
                Text(stringResource(R.string.cancel_action))
            }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ExportSourceBottomSheet(
    onDismiss: () -> Unit,
    onSelectLink: () -> Unit,
    onSelectJson: () -> Unit
) {
    val hapticHelper = rememberHapticHelper()
    val isDark = isSystemInDarkTheme()
    val isOled = MaterialTheme.colorScheme.surface == Color.Black

    val bottomSheetContainerColor = when {
        isOled -> Color.Black
        isDark -> MaterialTheme.colorScheme.surfaceContainerLow
        else -> MaterialTheme.colorScheme.surfaceContainerHigh
    }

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
                text = stringResource(R.string.export_dialog_title),
                style = MaterialTheme.typography.headlineSmall.copy(
                    fontFamily = OnestFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 24.sp
                ),
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(bottom = 16.dp)
            )

            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                // Option 1: Link (Top item)
                Surface(
                    onClick = {
                        hapticHelper.performClick()
                        onSelectLink()
                    },
                    shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp, bottomStart = 6.dp, bottomEnd = 6.dp),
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
                            color = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(40.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.Link,
                                    contentDescription = null,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(16.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.export_all_link_option),
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontFamily = OnestFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 16.sp
                                )
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = stringResource(R.string.export_all_link_subtitle),
                                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.5.sp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Icon(
                            imageVector = Icons.Rounded.ChevronRight,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                        )
                    }
                }

                // Option 2: JSON (Bottom item)
                Surface(
                    onClick = {
                        hapticHelper.performClick()
                        onSelectJson()
                    },
                    shape = RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp, bottomStart = 24.dp, bottomEnd = 24.dp),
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
                                    imageVector = Icons.Rounded.FileDownload,
                                    contentDescription = null,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(16.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.export_all_json_option),
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontFamily = OnestFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 16.sp
                                )
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = stringResource(R.string.export_all_json_subtitle),
                                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.5.sp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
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
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AiProviderBottomSheet(
    currentProvider: AiProvider,
    onDismiss: () -> Unit,
    onSelectProvider: (AiProvider) -> Unit
) {
    val hapticHelper = rememberHapticHelper()
    val context = LocalContext.current
    val isDark = isSystemInDarkTheme()
    val isOled = MaterialTheme.colorScheme.surface == Color.Black

    val bottomSheetContainerColor = when {
        isOled -> Color.Black
        isDark -> MaterialTheme.colorScheme.surfaceContainerLow
        else -> MaterialTheme.colorScheme.surfaceContainerHigh
    }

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
                text = stringResource(R.string.ai_provider_sheet_title),
                style = MaterialTheme.typography.headlineSmall.copy(
                    fontFamily = OnestFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 24.sp
                ),
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(bottom = 16.dp)
            )

            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                // 1. Google Gemini (Top item)
                val isGemini = currentProvider == AiProvider.GEMINI
                Surface(
                    onClick = {
                        hapticHelper.performClick()
                        onSelectProvider(AiProvider.GEMINI)
                    },
                    shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp, bottomStart = 6.dp, bottomEnd = 6.dp),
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
                            color = if (isGemini) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                            contentColor = if (isGemini) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(40.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(22.dp))
                            }
                        }
                        Spacer(modifier = Modifier.width(16.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.ai_provider_gemini),
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontFamily = OnestFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 16.sp
                                )
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = stringResource(R.string.ai_provider_gemini_subtitle),
                                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.5.sp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (isGemini) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                }

                // 2. OpenAI (Middle item)
                Surface(
                    onClick = {
                        hapticHelper.performClick()
                        Toast.makeText(context, context.getString(R.string.ai_provider_openai_subtitle), Toast.LENGTH_SHORT).show()
                    },
                    shape = RoundedCornerShape(6.dp),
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
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            contentColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                            modifier = Modifier.size(40.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Rounded.SmartToy, contentDescription = null, modifier = Modifier.size(22.dp))
                            }
                        }
                        Spacer(modifier = Modifier.width(16.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.ai_provider_openai),
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontFamily = OnestFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 16.sp
                                )
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = stringResource(R.string.ai_provider_openai_subtitle),
                                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.5.sp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier.padding(start = 8.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.ai_coming_soon_badge),
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }

                // 3. OpenRouter (Bottom item)
                Surface(
                    onClick = {
                        hapticHelper.performClick()
                        Toast.makeText(context, context.getString(R.string.ai_provider_openrouter_subtitle), Toast.LENGTH_SHORT).show()
                    },
                    shape = RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp, bottomStart = 24.dp, bottomEnd = 24.dp),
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
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            contentColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                            modifier = Modifier.size(40.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Rounded.Hub, contentDescription = null, modifier = Modifier.size(22.dp))
                            }
                        }
                        Spacer(modifier = Modifier.width(16.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.ai_provider_openrouter),
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontFamily = OnestFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 16.sp
                                )
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = stringResource(R.string.ai_provider_openrouter_subtitle),
                                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.5.sp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier.padding(start = 8.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.ai_coming_soon_badge),
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AiModelBottomSheet(
    currentModel: String,
    models: List<AiSettingsHelper.AiModelInfo>,
    isLoading: Boolean,
    hasApiKey: Boolean,
    onRefresh: () -> Unit,
    onDismiss: () -> Unit,
    onSelectModel: (String) -> Unit
) {
    val hapticHelper = rememberHapticHelper()
    val isDark = isSystemInDarkTheme()
    val isOled = MaterialTheme.colorScheme.surface == Color.Black
    val configuration = LocalConfiguration.current
    val screenHeight = configuration.screenHeightDp.dp

    val bottomSheetContainerColor = when {
        isOled -> Color.Black
        isDark -> MaterialTheme.colorScheme.surfaceContainerLow
        else -> MaterialTheme.colorScheme.surfaceContainerHigh
    }

    LaunchedEffect(hasApiKey) {
        if (hasApiKey) {
            onRefresh()
        }
    }

    // Defensive UI filtering to ensure no empty rows, Nana Banana, or non-vision models appear
    val validModels = remember(models) {
        models.filter { model ->
            val id = model.id.trim()
            val name = model.displayName.trim()
            if (id.isBlank() || name.isBlank()) return@filter false
            val lower = (id + " " + name).lowercase()
            if (lower.contains("banana") || lower.contains("nana") || lower.contains("image") || lower.contains("nano")) return@filter false
            lower.contains("flash") || lower.contains("pro")
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = false),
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
                .statusBarsPadding()
                .navigationBarsPadding()
                .heightIn(min = screenHeight * 0.52f)
                .padding(horizontal = 20.dp)
                .padding(top = 4.dp, bottom = 24.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.ai_model_sheet_title),
                    style = MaterialTheme.typography.headlineSmall.copy(
                        fontFamily = OnestFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 22.sp
                    ),
                    color = MaterialTheme.colorScheme.onSurface
                )

                if (isLoading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(22.dp),
                        strokeWidth = 2.5.dp,
                        color = MaterialTheme.colorScheme.primary
                    )
                } else if (hasApiKey) {
                    IconButton(
                        onClick = {
                            hapticHelper.performClick()
                            onRefresh()
                        },
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = stringResource(R.string.ai_models_refresh),
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }

            if (validModels.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .padding(vertical = 32.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (isLoading) stringResource(R.string.ai_models_loading) else stringResource(R.string.ai_models_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    itemsIndexed(validModels, key = { _, item -> item.id }) { index, item ->
                        val isSelected = currentModel == item.id
                        val shape = when {
                            validModels.size == 1 -> RoundedCornerShape(24.dp)
                            index == 0 -> RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp, bottomStart = 6.dp, bottomEnd = 6.dp)
                            index == validModels.lastIndex -> RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp, bottomStart = 24.dp, bottomEnd = 24.dp)
                            else -> RoundedCornerShape(6.dp)
                        }

                        Surface(
                            onClick = {
                                hapticHelper.performClick()
                                onSelectModel(item.id)
                            },
                            shape = shape,
                            color = MaterialTheme.colorScheme.surfaceContainerHighest,
                            contentColor = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 54.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 54.dp)
                                    .padding(horizontal = 18.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    modifier = Modifier.weight(1f),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = item.displayName,
                                        style = MaterialTheme.typography.titleMedium.copy(
                                            fontFamily = OnestFamily,
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 16.sp,
                                            lineHeight = 22.sp
                                        ),
                                        color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (item.isRecommended) {
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Surface(
                                            shape = RoundedCornerShape(6.dp),
                                            color = MaterialTheme.colorScheme.primaryContainer,
                                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                                        ) {
                                            Text(
                                                text = stringResource(R.string.ai_model_recommended_badge),
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 11.sp
                                                ),
                                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                            )
                                        }
                                    }
                                }

                                // Fixed 24dp slot so selection never alters row dimensions
                                Box(
                                    modifier = Modifier.size(24.dp),
                                    contentAlignment = Alignment.Center
                                ) {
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
                }
            }
        }
    }
}

