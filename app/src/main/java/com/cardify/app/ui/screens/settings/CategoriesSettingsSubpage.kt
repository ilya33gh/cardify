package com.cardify.app.ui.screens.settings

import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.zIndex
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cardify.app.R
import com.cardify.app.domain.model.CardCategory
import com.cardify.app.ui.components.M3ExpressiveCollapsingHeader
import com.cardify.app.ui.components.getCategoryIcon
import com.cardify.app.ui.components.getLocalizedCategoryRes
import com.cardify.app.ui.components.rememberHapticHelper
import com.cardify.app.ui.theme.ExpressiveButtonShape
import com.cardify.app.ui.theme.MaterialThemeAdaptive
import com.cardify.app.ui.theme.OnestFamily
import com.cardify.app.ui.theme.PillShape
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

@Composable
internal fun CategoriesSettingsSubpage(
    uiState: SettingsUiState,
    viewModel: SettingsViewModel,
    onNavigateBack: () -> Unit
) {
    val hapticHelper = rememberHapticHelper()
    val windowSizeInfo = MaterialThemeAdaptive
    val lazyListState = rememberLazyListState()

    var showAddCategoryDialog by remember { mutableStateOf(false) }
    var showResetCategoriesDialog by remember { mutableStateOf(false) }
    var categoryToEdit by remember { mutableStateOf<CardCategory?>(null) }
    var categoryToDelete by remember { mutableStateOf<CardCategory?>(null) }
    var revealedCategoryId by remember { mutableStateOf<Long?>(null) }

    LaunchedEffect(categoryToDelete) {
        if (categoryToDelete != null) {
            hapticHelper.performDestructiveWarning()
        }
    }

    LaunchedEffect(lazyListState.isScrollInProgress) {
        if (lazyListState.isScrollInProgress && revealedCategoryId != null) {
            revealedCategoryId = null
        }
    }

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
                            val maxOvershootPx = with(density) { 20.dp.toPx() }
                            while (isActive) {
                                var cur = localCategories.indexOfFirst { it.id == draggingCategoryId }
                                if (cur != -1) {
                                    // Stop scrolling if already at edge boundary in that direction
                                    if ((autoScrollSpeed < 0f && cur == 0) || (autoScrollSpeed > 0f && cur >= localCategories.size - 1)) {
                                        break
                                    }

                                    val consumed = lazyListState.scrollBy(autoScrollSpeed)
                                    if (consumed == 0f) {
                                        break
                                    }
                                    dragOffsetY += consumed

                                    val swapThreshold = effectiveSlotHeight * 0.65f
                                    while (cur < localCategories.size - 1 && dragOffsetY > swapThreshold) {
                                        val mutable = localCategories.toMutableList()
                                        val item = mutable.removeAt(cur)
                                        mutable.add(cur + 1, item)
                                        localCategories = mutable
                                        dragOffsetY -= effectiveSlotHeight
                                        cur++
                                        hapticHelper.performTick()
                                    }
                                    while (cur > 0 && dragOffsetY < -swapThreshold) {
                                        val mutable = localCategories.toMutableList()
                                        val item = mutable.removeAt(cur)
                                        mutable.add(cur - 1, item)
                                        localCategories = mutable
                                        dragOffsetY += effectiveSlotHeight
                                        cur--
                                        hapticHelper.performTick()
                                    }

                                    val minAllowed = -cur * effectiveSlotHeight - maxOvershootPx
                                    val maxAllowed = ((localCategories.size - 1) - cur) * effectiveSlotHeight + maxOvershootPx
                                    dragOffsetY = dragOffsetY.coerceIn(minAllowed, maxAllowed)
                                }
                                delay(16)
                            }
                        }
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        val categoriesCount = localCategories.size
                        localCategories.forEachIndexed { index, category ->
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
                                        var cur = localCategories.indexOfFirst { it.id == draggingCategoryId }
                                        if (cur != -1) {
                                            val maxOvershootPx = with(density) { 20.dp.toPx() }

                                            // Apply resistance if dragging past the top/bottom boundary
                                            val isAtTopLimit = (cur == 0 && dragOffsetY <= 0f)
                                            val isAtBottomLimit = (cur == localCategories.size - 1 && dragOffsetY >= 0f)
                                            val effectiveDeltaY = when {
                                                isAtTopLimit && deltaY < 0f -> deltaY * 0.15f
                                                isAtBottomLimit && deltaY > 0f -> deltaY * 0.15f
                                                else -> deltaY
                                            }

                                            dragOffsetY += effectiveDeltaY

                                            val swapThreshold = effectiveSlotHeight * 0.65f
                                            while (cur < localCategories.size - 1 && dragOffsetY > swapThreshold) {
                                                val mutable = localCategories.toMutableList()
                                                val item = mutable.removeAt(cur)
                                                mutable.add(cur + 1, item)
                                                localCategories = mutable
                                                dragOffsetY -= effectiveSlotHeight
                                                cur++
                                                hapticHelper.performTick()
                                            }
                                            while (cur > 0 && dragOffsetY < -swapThreshold) {
                                                val mutable = localCategories.toMutableList()
                                                val item = mutable.removeAt(cur)
                                                mutable.add(cur - 1, item)
                                                localCategories = mutable
                                                dragOffsetY += effectiveSlotHeight
                                                cur--
                                                hapticHelper.performTick()
                                            }

                                            val minAllowed = -cur * effectiveSlotHeight - maxOvershootPx
                                            val maxAllowed = ((localCategories.size - 1) - cur) * effectiveSlotHeight + maxOvershootPx
                                            dragOffsetY = dragOffsetY.coerceIn(minAllowed, maxAllowed)

                                            autoScrollSpeed = when {
                                                cur > 0 && pointerWindowY > 0f && pointerWindowY < topScrollThreshold -> {
                                                    val ratio = ((topScrollThreshold - pointerWindowY) / topScrollThreshold.coerceAtLeast(1f)).coerceIn(0.1f, 1f)
                                                    -with(density) { (12.dp * ratio).toPx() }
                                                }
                                                cur < localCategories.size - 1 && pointerWindowY > bottomScrollThreshold -> {
                                                    val span = (screenHeightPx - bottomScrollThreshold).coerceAtLeast(1f)
                                                    val ratio = ((pointerWindowY - bottomScrollThreshold) / span).coerceIn(0.1f, 1f)
                                                    with(density) { (12.dp * ratio).toPx() }
                                                }
                                                else -> 0f
                                            }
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
        }

        // Pinned Collapsing Header
        M3ExpressiveCollapsingHeader(
            title = stringResource(R.string.categories_section_title),
            onNavigateBack = onNavigateBack,
            collapseFractionProvider = collapseFractionProvider,
            modifier = Modifier.align(Alignment.TopCenter)
        )
    }

    // Add Category Dialog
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

    // Edit Category Dialog
    val categoryBeingEdited = categoryToEdit
    if (categoryBeingEdited != null) {
        var categoryName by remember(categoryBeingEdited) { mutableStateOf(categoryBeingEdited.name) }
        var selectedColorHex by remember(categoryBeingEdited) { mutableStateOf(categoryBeingEdited.colorHex) }
        val iconsList = remember {
            listOf(
                "shopping_cart", "checkroom", "local_pharmacy", "local_gas_station",
                "restaurant", "devices", "sports_esports", "fitness_center", "local_cafe", "card_giftcard"
            )
        }
        var selectedIcon by remember(categoryBeingEdited) { mutableStateOf(categoryBeingEdited.iconName) }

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
                        viewModel.updateCategory(categoryBeingEdited.copy(name = categoryName, colorHex = selectedColorHex, iconName = selectedIcon))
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

    // Delete Category Confirmation Dialog
    val categoryBeingDeleted = categoryToDelete
    if (categoryBeingDeleted != null) {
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
                    text = stringResource(R.string.delete_category_dialog_desc, categoryBeingDeleted.name),
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.deleteCategory(categoryBeingDeleted.id)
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

    // Reset Categories Confirmation Dialog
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
        animationSpec = spring(dampingRatio = 0.7f, stiffness = Spring.StiffnessMediumLow),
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
            .zIndex(if (isDragging) 10f else 0f)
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
            shadowElevation = if (isDragging) 14.dp else 0.dp,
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

                // Drag handle zone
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
                                    val windowY = dragHandleCoordinates?.positionInWindow()?.y ?: 0f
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

        // Outside Action Buttons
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
