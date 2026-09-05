package com.cardify.app.ui.components

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import kotlin.math.roundToInt
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import com.cardify.app.ui.theme.GoogleSansFlexCardTitle
import com.cardify.app.ui.theme.CardNumberFontFamily
import androidx.compose.runtime.*
import androidx.compose.foundation.Canvas
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.zIndex
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.Velocity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cardify.app.R
import com.cardify.app.domain.model.CardCategory
import com.cardify.app.domain.model.CardColorPalette
import com.cardify.app.domain.model.LoyaltyCard
import com.cardify.app.ui.theme.*

fun buildHighlightedText(
    text: String,
    query: String,
    highlightColor: Color = Color(0xFFFFD54F),
    highlightTextColor: Color = Color(0xFF1B1B1F)
): AnnotatedString {
    if (query.isBlank() || !text.contains(query, ignoreCase = true)) {
        return AnnotatedString(text)
    }
    return buildAnnotatedString {
        var currentIndex = 0
        val lowerText = text.lowercase()
        val lowerQuery = query.trim().lowercase()
        val queryLen = lowerQuery.length

        while (currentIndex < text.length) {
            val matchIndex = lowerText.indexOf(lowerQuery, currentIndex)
            if (matchIndex == -1) {
                append(text.substring(currentIndex))
                break
            }
            if (matchIndex > currentIndex) {
                append(text.substring(currentIndex, matchIndex))
            }
            withStyle(
                style = SpanStyle(
                    background = highlightColor,
                    color = highlightTextColor,
                    fontWeight = FontWeight.Black
                )
            ) {
                append(text.substring(matchIndex, matchIndex + queryLen))
            }
            currentIndex = matchIndex + queryLen
        }
    }
}

@Composable
fun CardSelectionBadge(
    isSelectionMode: Boolean,
    isSelected: Boolean,
    storeInitial: String,
    contentColor: Color,
    badgeContainerColor: Color,
    modifier: Modifier = Modifier,
    size: androidx.compose.ui.unit.Dp = 36.dp,
    shape: Shape = CircleShape
) {
    Surface(
        shape = shape,
        color = when {
            isSelectionMode && isSelected -> MaterialTheme.colorScheme.primary
            isSelectionMode && !isSelected -> Color.Transparent
            else -> badgeContainerColor
        },
        contentColor = when {
            isSelectionMode && isSelected -> MaterialTheme.colorScheme.onPrimary
            isSelectionMode && !isSelected -> contentColor
            else -> contentColor
        },
        border = if (isSelectionMode && !isSelected) BorderStroke(2.dp, contentColor.copy(alpha = 0.55f)) else null,
        modifier = modifier.size(size)
    ) {
        Box(contentAlignment = Alignment.Center) {
            AnimatedContent(
                targetState = if (isSelectionMode) (if (isSelected) "selected" else "unselected") else "initial",
                transitionSpec = {
                    (fadeIn(animationSpec = tween(200, easing = FastOutSlowInEasing)) + scaleIn(initialScale = 0.8f, animationSpec = tween(200, easing = FastOutSlowInEasing)))
                        .togetherWith(fadeOut(animationSpec = tween(150, easing = FastOutSlowInEasing)) + scaleOut(targetScale = 0.8f, animationSpec = tween(150, easing = FastOutSlowInEasing)))
                },
                label = "badgeState"
            ) { state ->
                when (state) {
                    "selected" -> {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(size * 0.58f)
                        )
                    }
                    "unselected" -> {
                        Spacer(modifier = Modifier.fillMaxSize())
                    }
                    else -> {
                        Text(
                            text = storeInitial,
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontFamily = OnestFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = if (size > 40.dp) 20.sp else 16.sp,
                                color = contentColor
                            )
                        )
                    }
                }
            }
        }
    }
}

/**
 * Google Material 3 Expressive Cardfolio Pass Card (Google Pay / Google Wallet Style)
 * Symmetrical 24.dp shape, harmonious 16.dp barcode island, clean brand monogram,
 * high-contrast solid colors, and tactile Google press physics (scale = 0.96f).
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ExpressiveLoyaltyCard(
    card: LoyaltyCard,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    shape: Shape = ExpressiveCardShape,
    searchQuery: String = "",
    isSelectionMode: Boolean = false,
    isSelected: Boolean = false,
    onLongClick: (() -> Unit)? = null
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    // Google Smooth Press Physics (scale = 0.96f)
    val scale by animateFloatAsState(
        targetValue = if (isPressed) ExpressiveMotion.PressScale else 1f,
        animationSpec = ExpressiveMotion.GoogleSmooth,
        label = "cardScale"
    )

    val solidCardColor = CardColorPalette.getAdaptiveColor(card.colorHex)
    val cardContentColor = CardColorPalette.getCardContentColor(card.colorHex)
    val cardBadgeContainerColor = CardColorPalette.getCardBadgeContainerColor()

    val storeInitial = remember(card.title) {
        card.title.trim().take(1).uppercase()
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .scale(scale)
            .clip(shape)
            .combinedClickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
                onLongClick = onLongClick
            ),
        shape = shape,
        color = solidCardColor,
        contentColor = cardContentColor,
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
        border = null
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp)
        ) {
            // 1. Top Header: Minimal Monogram Badge + Category Pill (Left) + Favorite Squircle (Right)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Brand Monogram / Selection Circle
                    CardSelectionBadge(
                        isSelectionMode = isSelectionMode,
                        isSelected = isSelected,
                        storeInitial = storeInitial,
                        contentColor = cardContentColor,
                        badgeContainerColor = cardBadgeContainerColor,
                        size = 36.dp
                    )

                    if (!card.categoryName.isNullOrBlank()) {
                        val localizedRes = getLocalizedCategoryRes(card.categoryName)
                        val displayCatName = if (localizedRes != null) stringResource(localizedRes) else card.categoryName
                        Surface(
                            shape = PillShape,
                            color = cardBadgeContainerColor,
                            contentColor = cardContentColor
                        ) {
                            Text(
                                text = displayCatName,
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontFamily = OnestFamily,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 13.sp,
                                    color = cardContentColor
                                ),
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                // Favorite Round Pink Badge with Light Pink Border
                if (card.isFavorite) {
                    Surface(
                        shape = CircleShape,
                        color = ExpressivePink,
                        contentColor = Color.White,
                        border = BorderStroke(2.dp, ExpressiveLightPink),
                        tonalElevation = 0.dp,
                        shadowElevation = 0.dp,
                        modifier = Modifier.size(28.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.Favorite,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(15.dp)
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // 2. Merchant / Card Title
            Text(
                text = buildHighlightedText(card.title, searchQuery),
                style = MaterialTheme.typography.titleLarge.copy(
                    fontFamily = GoogleSansFlexCardTitle,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 22.sp,
                    lineHeight = 26.sp
                ),
                color = cardContentColor,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )

            Spacer(modifier = Modifier.height(14.dp))

            // 3. Floating White Barcode Island with Real Scannable Barcode Canvas
            BarcodeDisplay(
                value = card.barcodeValue,
                format = card.barcodeFormat,
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

fun getGroupedShape(
    index: Int,
    count: Int,
    cornerRadius: androidx.compose.ui.unit.Dp = 22.dp,
    microCorner: androidx.compose.ui.unit.Dp = 5.dp
): Shape {
    return when {
        count <= 1 -> RoundedCornerShape(cornerRadius)
        index == 0 -> RoundedCornerShape(
            topStart = cornerRadius,
            topEnd = cornerRadius,
            bottomStart = microCorner,
            bottomEnd = microCorner
        )
        index == count - 1 -> RoundedCornerShape(
            topStart = microCorner,
            topEnd = microCorner,
            bottomStart = cornerRadius,
            bottomEnd = cornerRadius
        )
        else -> RoundedCornerShape(microCorner)
    }
}

/**
 * Material 3 Expressive Grouped Card Row (Photo 4 Stacked Style)
 * Supports dynamic Pixel UI micro-rounded corner shapes based on position in group.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun CompactCardifyCardItem(
    card: LoyaltyCard,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    searchQuery: String = "",
    index: Int = 0,
    totalCount: Int = 1,
    isSelectionMode: Boolean = false,
    isSelected: Boolean = false,
    onLongClick: (() -> Unit)? = null,
    matchReason: String? = null
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.98f else 1f,
        animationSpec = ExpressiveMotion.GoogleSmooth,
        label = "rowScale"
    )

    val solidCardColor = CardColorPalette.getAdaptiveColor(card.colorHex)
    val cardContentColor = CardColorPalette.getCardContentColor(card.colorHex)

    val storeInitial = remember(card.title) {
        card.title.trim().take(1).uppercase()
    }

    val rowShape = remember(index, totalCount) {
        getGroupedShape(index, totalCount, cornerRadius = 24.dp, microCorner = 5.dp)
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .scale(scale)
            .clip(rowShape)
            .combinedClickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
                onLongClick = onLongClick
            ),
        shape = rowShape,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        contentColor = MaterialTheme.colorScheme.onSurface,
        tonalElevation = 1.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Expressive Scalloped / Squircle Monogram / Selection Badge
            CardSelectionBadge(
                isSelectionMode = isSelectionMode,
                isSelected = isSelected,
                storeInitial = storeInitial,
                contentColor = cardContentColor,
                badgeContainerColor = solidCardColor,
                shape = RoundedCornerShape(16.dp),
                size = 46.dp
            )

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = buildHighlightedText(card.title, searchQuery),
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontFamily = ManropeFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = buildHighlightedText(card.barcodeValue, searchQuery),
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontFamily = CardNumberFontFamily,
                        fontSize = 14.sp
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                AnimatedVisibility(
                    visible = !matchReason.isNullOrBlank(),
                    enter = fadeIn(animationSpec = tween(180, easing = FastOutSlowInEasing)) +
                            expandVertically(animationSpec = tween(180, easing = FastOutSlowInEasing)),
                    exit = fadeOut(animationSpec = tween(140, easing = FastOutSlowInEasing)) +
                            shrinkVertically(animationSpec = tween(140, easing = FastOutSlowInEasing))
                ) {
                    Column {
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = matchReason.orEmpty(),
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = OnestFamily,
                                fontWeight = FontWeight.Medium,
                                fontSize = 12.sp
                            ),
                            color = MaterialTheme.colorScheme.tertiary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            if (card.isFavorite) {
                Surface(
                    shape = CircleShape,
                    color = ExpressivePink.copy(alpha = 0.15f),
                    contentColor = ExpressivePink,
                    modifier = Modifier.size(32.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Favorite,
                            contentDescription = null,
                            tint = ExpressivePink,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            } else if (!card.categoryName.isNullOrBlank()) {
                val localizedRes = getLocalizedCategoryRes(card.categoryName)
                val displayCatName = if (localizedRes != null) stringResource(localizedRes) else card.categoryName
                Surface(
                    shape = PillShape,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                ) {
                    Text(
                        text = displayCatName,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = OnestFamily,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 12.sp
                        ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun ExpressiveLoyaltyCardRow(
    card: LoyaltyCard,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    searchQuery: String = "",
    index: Int = 0,
    totalCount: Int = 1,
    matchReason: String? = null
) {
    CompactCardifyCardItem(
        card = card,
        onClick = onClick,
        modifier = modifier,
        searchQuery = searchQuery,
        index = index,
        totalCount = totalCount,
        matchReason = matchReason
    )
}

/**
 * 2-Column Compact Grid Card View for Loyalty Cards (Google Wallet Grid Style)
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ExpressiveLoyaltyCardGrid(
    card: LoyaltyCard,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    searchQuery: String = "",
    isSelectionMode: Boolean = false,
    isSelected: Boolean = false,
    onLongClick: (() -> Unit)? = null
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.96f else 1f,
        animationSpec = ExpressiveMotion.GoogleSmooth,
        label = "gridScale"
    )

    val solidCardColor = CardColorPalette.getAdaptiveColor(card.colorHex)
    val cardContentColor = CardColorPalette.getCardContentColor(card.colorHex)
    val cardSecondaryColor = CardColorPalette.getCardSecondaryContentColor(card.colorHex)
    val cardBadgeContainerColor = CardColorPalette.getCardBadgeContainerColor()

    val storeInitial = remember(card.title) {
        card.title.trim().take(1).uppercase()
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .height(130.dp)
            .scale(scale)
            .clip(ExpressiveGridCardShape)
            .combinedClickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
                onLongClick = onLongClick
            ),
        shape = ExpressiveGridCardShape,
        color = solidCardColor,
        contentColor = cardContentColor
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(14.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Brand Monogram / Selection Circle
                CardSelectionBadge(
                    isSelectionMode = isSelectionMode,
                    isSelected = isSelected,
                    storeInitial = storeInitial,
                    contentColor = cardContentColor,
                    badgeContainerColor = cardBadgeContainerColor,
                    size = 34.dp
                )

                if (card.isFavorite) {
                    Surface(
                        shape = CircleShape,
                        color = ExpressivePink,
                        contentColor = Color.White,
                        border = BorderStroke(2.dp, ExpressiveLightPink),
                        tonalElevation = 0.dp,
                        shadowElevation = 0.dp,
                        modifier = Modifier.size(28.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.Favorite,
                                contentDescription = "Favorite",
                                tint = Color.White,
                                modifier = Modifier.size(15.dp)
                            )
                        }
                    }
                }
            }

            Column {
                Text(
                    text = buildHighlightedText(card.title, searchQuery),
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontFamily = GoogleSansFlexCardTitle,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 17.sp,
                        lineHeight = 20.sp
                    ),
                    color = cardContentColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = buildHighlightedText(card.barcodeValue, searchQuery),
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontFamily = CardNumberFontFamily,
                        fontWeight = FontWeight.Medium,
                        fontSize = 13.sp,
                        letterSpacing = 0.5.sp
                    ),
                    color = cardSecondaryColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/**
 * M3 Expressive Connected Button Group (Segmented Pill Switcher)
 * Features smooth sliding active pill indicator with Google spring physics.
 */
@Composable
fun M3SegmentedTabGroup(
    allCount: Int,
    favoritesCount: Int,
    onlyFavorites: Boolean,
    onSelectAll: () -> Unit,
    onSelectFavorites: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isDark = isSystemInDarkTheme()

    val sharedColorSpec = remember { tween<Color>(durationMillis = 210, easing = FastOutSlowInEasing) }
    val sharedDpSpec = remember { tween<Dp>(durationMillis = 210, easing = FastOutSlowInEasing) }

    // Dynamic Pill Indicator Color (Primary for All Cards, TertiaryContainer for Favorites)
    val indicatorColor by animateColorAsState(
        targetValue = if (!onlyFavorites) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.tertiaryContainer
        },
        animationSpec = sharedColorSpec,
        label = "tabIndicatorColor"
    )

    // Dynamic Favorites Text/Icon Color (Theme-aware dynamic token)
    val favoritesContentColor by animateColorAsState(
        targetValue = if (onlyFavorites) {
            MaterialTheme.colorScheme.onTertiaryContainer
        } else {
            MaterialTheme.colorScheme.tertiary
        },
        animationSpec = sharedColorSpec,
        label = "favoritesContentColor"
    )

    val favoritesBadgeBgColor by animateColorAsState(
        targetValue = if (onlyFavorites) {
            MaterialTheme.colorScheme.tertiary.copy(alpha = 0.22f)
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        },
        animationSpec = sharedColorSpec,
        label = "favoritesBadgeBgColor"
    )

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = PillShape,
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
        border = null
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .padding(4.dp)
        ) {
            val tabWidth = maxWidth / 2
            val indicatorOffset by animateDpAsState(
                targetValue = if (!onlyFavorites) 0.dp else tabWidth,
                animationSpec = sharedDpSpec,
                label = "tabIndicatorOffset"
            )

            // Smooth Sliding Active Pill Indicator
            Surface(
                modifier = Modifier
                    .offset(x = indicatorOffset)
                    .width(tabWidth)
                    .height(38.dp),
                shape = PillShape,
                color = indicatorColor,
                shadowElevation = 0.dp
            ) {}

            // Interactive Tab Touch Targets
            Row(modifier = Modifier.fillMaxWidth()) {
                // "All Cards" Segment
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(38.dp)
                        .clip(PillShape)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = onSelectAll
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AccountBalanceWallet,
                            contentDescription = null,
                            tint = if (!onlyFavorites) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.all_cards_tab),
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontWeight = if (!onlyFavorites) FontWeight.Black else FontWeight.Bold
                            ),
                            color = if (!onlyFavorites) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            softWrap = false
                        )
                        if (allCount > 0) {
                            Spacer(modifier = Modifier.width(6.dp))
                            Surface(
                                shape = PillShape,
                                color = if (!onlyFavorites) MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.22f) else MaterialTheme.colorScheme.surfaceContainerHigh,
                                contentColor = if (!onlyFavorites) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                            ) {
                                Text(
                                    text = "$allCount",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Black),
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                }

                // "Favorites" Segment
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(38.dp)
                        .clip(PillShape)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = onSelectFavorites
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Favorite,
                            contentDescription = null,
                            tint = favoritesContentColor,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.favorites_tab),
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontWeight = if (onlyFavorites) FontWeight.Black else FontWeight.Bold
                            ),
                            color = favoritesContentColor,
                            maxLines = 1,
                            softWrap = false
                        )
                        if (favoritesCount > 0) {
                            Spacer(modifier = Modifier.width(6.dp))
                            Surface(
                                shape = PillShape,
                                color = favoritesBadgeBgColor,
                                contentColor = favoritesContentColor
                            ) {
                                Text(
                                    text = "$favoritesCount",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Black),
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

data class SegmentItem<T>(
    val value: T,
    val label: String,
    val icon: ImageVector? = null
)

/**
 * Material 3 Expressive Segmented Switcher (Photo 3 Geometry & Monet Integration)
 * Selected item is an independent full capsule pill with checkmark and dynamic Monet primary color.
 * Inactive items have micro-rounded inner corners (6.dp) with soft Monet surfaceContainerHighest tint.
 */
@Composable
fun <T> M3SettingsSegmentedSwitcher(
    items: List<SegmentItem<T>>,
    selectedValue: T,
    onSelect: (T) -> Unit,
    showLabels: Boolean = true,
    modifier: Modifier = Modifier
) {
    val hapticHelper = rememberHapticHelper()

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        val count = items.size
        items.forEachIndexed { index, item ->
            val isSelected = item.value == selectedValue

            // Animated micro-to-pill shape transition for 120 FPS fluid morphing
            val topStartRadius by animateDpAsState(
                targetValue = if (isSelected) 31.dp else if (index == 0) 24.dp else 6.dp,
                animationSpec = spring<Dp>(dampingRatio = 0.7f, stiffness = Spring.StiffnessMediumLow),
                label = "switcherTopStart"
            )
            val bottomStartRadius by animateDpAsState(
                targetValue = if (isSelected) 31.dp else if (index == 0) 24.dp else 6.dp,
                animationSpec = spring<Dp>(dampingRatio = 0.7f, stiffness = Spring.StiffnessMediumLow),
                label = "switcherBottomStart"
            )
            val topEndRadius by animateDpAsState(
                targetValue = if (isSelected) 31.dp else if (index == count - 1) 24.dp else 6.dp,
                animationSpec = spring<Dp>(dampingRatio = 0.7f, stiffness = Spring.StiffnessMediumLow),
                label = "switcherTopEnd"
            )
            val bottomEndRadius by animateDpAsState(
                targetValue = if (isSelected) 31.dp else if (index == count - 1) 24.dp else 6.dp,
                animationSpec = spring<Dp>(dampingRatio = 0.7f, stiffness = Spring.StiffnessMediumLow),
                label = "switcherBottomEnd"
            )

            val segmentShape = remember(topStartRadius, bottomStartRadius, topEndRadius, bottomEndRadius) {
                RoundedCornerShape(
                    topStart = topStartRadius,
                    bottomStart = bottomStartRadius,
                    topEnd = topEndRadius,
                    bottomEnd = bottomEndRadius
                )
            }

            val containerColor by animateColorAsState(
                targetValue = if (isSelected)
                    MaterialTheme.colorScheme.primary
                else
                    MaterialTheme.colorScheme.surfaceContainerHighest,
                animationSpec = spring(dampingRatio = 0.75f, stiffness = Spring.StiffnessMediumLow),
                label = "segmentContainerColor"
            )

            val contentColor by animateColorAsState(
                targetValue = if (isSelected)
                    MaterialTheme.colorScheme.onPrimary
                else
                    MaterialTheme.colorScheme.onSurface,
                animationSpec = tween(durationMillis = 200, easing = FastOutSlowInEasing),
                label = "segmentContentColor"
            )

            Surface(
                onClick = {
                    hapticHelper.performClick()
                    onSelect(item.value)
                },
                modifier = Modifier
                    .weight(1f)
                    .height(62.dp),
                shape = segmentShape,
                color = containerColor,
                contentColor = contentColor,
                tonalElevation = if (isSelected) 2.dp else 0.dp,
                shadowElevation = 0.dp,
                border = null
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    if (item.icon != null) {
                        Icon(
                            imageVector = item.icon,
                            contentDescription = item.label,
                            modifier = Modifier.size(22.dp),
                            tint = contentColor
                        )
                        if (showLabels && item.label.isNotBlank()) {
                            Spacer(modifier = Modifier.width(6.dp))
                        }
                    }

                    if (showLabels && item.label.isNotBlank()) {
                        Text(
                            text = item.label,
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.Bold,
                                fontSize = 17.sp
                            ),
                            color = contentColor,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

/**
 * Material 3 Expressive Large Adaptive Floating Split Button
 * Connected dual-segment pill button with adaptive theme-aware colors for left & right segments.
 * Height is 68.dp (2x larger) with direct action handling.
 */
@Composable
fun ExpressiveSplitButton(
    primaryText: String,
    primaryIcon: ImageVector,
    primaryColor: Color = MaterialTheme.colorScheme.secondaryContainer,
    primaryContentColor: Color = MaterialTheme.colorScheme.onSecondaryContainer,
    onPrimaryClick: () -> Unit,
    secondaryIcon: ImageVector = Icons.Rounded.Add,
    secondaryColor: Color = MaterialTheme.colorScheme.primary,
    secondaryContentColor: Color = MaterialTheme.colorScheme.onPrimary,
    onSecondaryClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val leftShape = remember {
        RoundedCornerShape(
            topStart = 34.dp,
            bottomStart = 34.dp,
            topEnd = 6.dp,
            bottomEnd = 6.dp
        )
    }

    val rightShape = remember {
        RoundedCornerShape(
            topStart = 6.dp,
            bottomStart = 6.dp,
            topEnd = 34.dp,
            bottomEnd = 34.dp
        )
    }

    Row(
        modifier = modifier.height(68.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Left Primary Action Segment (Scanner / Hero Action)
        Surface(
            onClick = onPrimaryClick,
            shape = leftShape,
            color = primaryColor,
            contentColor = primaryContentColor,
            tonalElevation = 0.dp,
            shadowElevation = 0.dp,
            modifier = Modifier.height(68.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxHeight()
                    .padding(horizontal = 26.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(
                    imageVector = primaryIcon,
                    contentDescription = null,
                    modifier = Modifier.size(26.dp),
                    tint = primaryContentColor
                )
                Text(
                    text = primaryText,
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontFamily = OnestFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp
                    ),
                    color = primaryContentColor,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }

        // Right Secondary Action Segment (+ Manual Add Action directly without menu)
        Surface(
            onClick = onSecondaryClick,
            shape = rightShape,
            color = secondaryColor,
            contentColor = secondaryContentColor,
            tonalElevation = 0.dp,
            shadowElevation = 0.dp,
            modifier = Modifier.height(68.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .padding(horizontal = 22.dp),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = secondaryIcon,
                    contentDescription = null,
                    modifier = Modifier.size(26.dp),
                    tint = secondaryContentColor
                )
            }
        }
    }
}

/**
 * M3 Expressive Floating Dock (Backgroundless Large Floating Split Button)
 */
@Composable
fun M3FloatingToolbarDock(
    onScanClick: () -> Unit,
    onManualClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier,
        contentAlignment = Alignment.Center
    ) {
        ExpressiveSplitButton(
            primaryText = stringResource(R.string.scan_action),
            primaryIcon = Icons.Rounded.QrCodeScanner,
            primaryColor = MaterialTheme.colorScheme.secondaryContainer,
            primaryContentColor = MaterialTheme.colorScheme.onSecondaryContainer,
            onPrimaryClick = onScanClick,
            secondaryIcon = Icons.Rounded.Add,
            secondaryColor = MaterialTheme.colorScheme.primary,
            secondaryContentColor = MaterialTheme.colorScheme.onPrimary,
            onSecondaryClick = onManualClick
        )
    }
}

/**
 * Google Wallet Clean Empty State (Without duplicate action buttons)
 */
@Composable
fun AnimatedEmptyWalletState(
    onScanClick: () -> Unit,
    onManualClick: () -> Unit,
    isSearchActive: Boolean = false,
    modifier: Modifier = Modifier
) {
    val infiniteTransition = rememberInfiniteTransition(label = "googleWalletFloat")

    val floatOffset by infiniteTransition.animateFloat(
        initialValue = -5f,
        targetValue = 5f,
        animationSpec = infiniteRepeatable(
            animation = tween(2800, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "walletFloat"
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        // Floating Passes Illustration
        Box(
            modifier = Modifier.size(width = 220.dp, height = 140.dp),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                modifier = Modifier
                    .size(width = 150.dp, height = 95.dp)
                    .graphicsLayer {
                        rotationZ = -6f
                        translationX = -18.dp.toPx()
                        translationY = floatOffset.dp.toPx()
                    },
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
                border = null
            ) {}

            Surface(
                modifier = Modifier
                    .size(width = 160.dp, height = 100.dp)
                    .graphicsLayer {
                        rotationZ = 4f
                        translationX = 12.dp.toPx()
                        translationY = (-floatOffset * 0.7f).dp.toPx()
                    },
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.primary,
                border = BorderStroke(1.5.dp, Color.White.copy(alpha = 0.3f))
            ) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AccountBalanceWallet,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(42.dp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(24.dp))

        Text(
            text = if (isSearchActive)
                stringResource(R.string.not_found_title)
            else
                stringResource(R.string.empty_wallet_title),
            style = MaterialTheme.typography.headlineMedium.copy(
                fontWeight = FontWeight.SemiBold,
                fontSize = 22.sp
            ),
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
            maxLines = 1,
            softWrap = false
        )

        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = if (isSearchActive)
                stringResource(R.string.not_found_subtitle)
            else
                stringResource(R.string.empty_wallet_subtitle),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            maxLines = 2
        )
    }
}

// Material 3 Expressive Easing: smoothly accelerates and smoothly decelerates (non-linear ease-in-out)
private val ExpressiveChipMovementEasing = CubicBezierEasing(0.35f, 0.0f, 0.15f, 1.0f)

/**
 * Category Filter Row with Real-Time Synchronous Swipe Fill, Auto-Center Scrolling & Soft Spring Edge Collision
 */
@Composable
fun CategoryFilterRow(
    categories: List<CardCategory>,
    selectedCategoryIndex: Int,
    onSelectCategory: (Long?) -> Unit,
    modifier: Modifier = Modifier
) {
    val listState = rememberLazyListState()
    val density = LocalDensity.current
    val itemSizes = remember { mutableMapOf<Int, Int>() }
    val spacingPx = with(density) { 8.dp.toPx() }
    val contentPaddingStartPx = with(density) { 18.dp.toPx() }
    val defaultItemWidthPx = with(density) { 96.dp.toPx() }

    // Keep item sizes updated as items become visible
    LaunchedEffect(listState.layoutInfo.visibleItemsInfo) {
        listState.layoutInfo.visibleItemsInfo.forEach { item ->
            itemSizes[item.index] = item.size
        }
    }

    // Smooth non-linear scrolling with fluid acceleration and deceleration (not too long, ~320ms)
    LaunchedEffect(selectedCategoryIndex) {
        val layoutInfo = listState.layoutInfo
        val viewportWidth = (layoutInfo.viewportEndOffset - layoutInfo.viewportStartOffset).toFloat()
        if (viewportWidth <= 0f) return@LaunchedEffect

        val viewportCenter = layoutInfo.viewportStartOffset + viewportWidth / 2f
        val visibleItem = layoutInfo.visibleItemsInfo.find { it.index == selectedCategoryIndex }

        val avgSize = if (itemSizes.isNotEmpty()) itemSizes.values.average().toFloat() else defaultItemWidthPx
        fun getWidth(idx: Int): Float = (itemSizes[idx]?.toFloat() ?: avgSize)

        val delta: Float = if (visibleItem != null) {
            val itemCenter = visibleItem.offset + visibleItem.size / 2f
            itemCenter - viewportCenter
        } else {
            // Content coordinate of target item center
            var targetCenter = contentPaddingStartPx
            for (i in 0 until selectedCategoryIndex) {
                targetCenter += getWidth(i) + spacingPx
            }
            targetCenter += getWidth(selectedCategoryIndex) / 2f

            // Content coordinate of current viewport center
            val firstIndex = listState.firstVisibleItemIndex
            var currentContentStart = contentPaddingStartPx
            for (i in 0 until firstIndex) {
                currentContentStart += getWidth(i) + spacingPx
            }
            currentContentStart += listState.firstVisibleItemScrollOffset
            val currentCenter = currentContentStart + viewportWidth / 2f

            targetCenter - currentCenter
        }

        // Calculate available scroll bounds to prevent hard boundary collision / animation abort
        val firstIndex = listState.firstVisibleItemIndex
        val firstOffset = listState.firstVisibleItemScrollOffset
        val maxScrollLeft = if (firstIndex == 0) {
            firstOffset.toFloat()
        } else {
            var scrollDist = 0f
            for (i in 0 until firstIndex) {
                scrollDist += getWidth(i) + spacingPx
            }
            scrollDist + firstOffset
        }

        val totalItems = categories.size + 1
        val lastVisibleItem = layoutInfo.visibleItemsInfo.find { it.index == totalItems - 1 }
        val contentPaddingEndPx = contentPaddingStartPx
        val maxScrollRight = if (lastVisibleItem != null) {
            maxOf(0f, (lastVisibleItem.offset + lastVisibleItem.size + contentPaddingEndPx) - layoutInfo.viewportEndOffset)
        } else {
            var totalItemsWidth = 0f
            for (i in 0 until totalItems) {
                totalItemsWidth += getWidth(i)
            }
            val totalContentWidth = contentPaddingStartPx + totalItemsWidth + (totalItems - 1).coerceAtLeast(0) * spacingPx + contentPaddingEndPx
            var currentContentStart = 0f
            for (i in 0 until firstIndex) {
                currentContentStart += getWidth(i) + spacingPx
            }
            currentContentStart += firstOffset
            maxOf(0f, (totalContentWidth - viewportWidth) - currentContentStart)
        }

        val clampedDelta = delta.coerceIn(-maxScrollLeft, maxScrollRight)
        val wasClamped = kotlin.math.abs(clampedDelta - delta) > 0.5f

        if (kotlin.math.abs(clampedDelta) > 1f) {
            listState.animateScrollBy(
                value = clampedDelta,
                animationSpec = tween(
                    durationMillis = 320,
                    easing = ExpressiveChipMovementEasing
                )
            )

            // Fine sub-pixel adjustment only if not boundary-constrained
            if (!wasClamped) {
                val finalItem = listState.layoutInfo.visibleItemsInfo.find { it.index == selectedCategoryIndex }
                if (finalItem != null) {
                    val finalViewportWidth = (listState.layoutInfo.viewportEndOffset - listState.layoutInfo.viewportStartOffset).toFloat()
                    val finalViewportCenter = listState.layoutInfo.viewportStartOffset + finalViewportWidth / 2f
                    val finalItemCenter = finalItem.offset + finalItem.size / 2f
                    val finalDelta = finalItemCenter - finalViewportCenter
                    if (kotlin.math.abs(finalDelta) > 2f) {
                        listState.animateScrollBy(
                            value = finalDelta,
                            animationSpec = tween(
                                durationMillis = 120,
                                easing = ExpressiveChipMovementEasing
                            )
                        )
                    }
                }
            }
        }
    }

    LazyRow(
        state = listState,
        contentPadding = PaddingValues(horizontal = 18.dp),
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        item {
            val isSelected = selectedCategoryIndex == 0
            GooglePillChip(
                isSelected = isSelected,
                onClick = { onSelectCategory(null) },
                label = stringResource(R.string.all_categories),
                icon = Icons.Rounded.Apps,
                modifier = Modifier.onSizeChanged { size -> itemSizes[0] = size.width }
            )
        }

        itemsIndexed(categories, key = { _, cat -> cat.id }) { index, category ->
            val chipIndex = index + 1
            val isSelected = selectedCategoryIndex == chipIndex
            val localizedRes = getLocalizedCategoryRes(category.name)
            val displayName = if (localizedRes != null) stringResource(localizedRes) else category.name

            GooglePillChip(
                isSelected = isSelected,
                onClick = { onSelectCategory(category.id) },
                label = displayName,
                icon = getCategoryIcon(category.iconName),
                modifier = Modifier.onSizeChanged { size -> itemSizes[chipIndex] = size.width }
            )
        }
    }
}

/**
 * Category Selector Row for Add/Edit screen with fluid non-linear auto-centering animation
 */
@Composable
fun CategorySelectorRow(
    categories: List<CardCategory>,
    selectedCategoryId: Long?,
    onSelectCategory: (Long?) -> Unit,
    modifier: Modifier = Modifier
) {
    val listState = rememberLazyListState()
    val density = LocalDensity.current
    val itemSizes = remember { mutableMapOf<Int, Int>() }
    val spacingPx = with(density) { 8.dp.toPx() }
    val defaultItemWidthPx = with(density) { 96.dp.toPx() }

    val selectedIndex = remember(categories, selectedCategoryId) {
        categories.indexOfFirst { it.id == selectedCategoryId }
    }

    // Keep item sizes updated as items become visible
    LaunchedEffect(listState.layoutInfo.visibleItemsInfo) {
        listState.layoutInfo.visibleItemsInfo.forEach { item ->
            itemSizes[item.index] = item.size
        }
    }

    // Smooth non-linear scrolling with fluid acceleration and deceleration (~320ms)
    LaunchedEffect(selectedIndex) {
        if (selectedIndex < 0) return@LaunchedEffect

        val layoutInfo = listState.layoutInfo
        val viewportWidth = (layoutInfo.viewportEndOffset - layoutInfo.viewportStartOffset).toFloat()
        if (viewportWidth <= 0f) return@LaunchedEffect

        val viewportCenter = layoutInfo.viewportStartOffset + viewportWidth / 2f
        val visibleItem = layoutInfo.visibleItemsInfo.find { it.index == selectedIndex }

        val avgSize = if (itemSizes.isNotEmpty()) itemSizes.values.average().toFloat() else defaultItemWidthPx
        fun getWidth(idx: Int): Float = (itemSizes[idx]?.toFloat() ?: avgSize)

        val delta: Float = if (visibleItem != null) {
            val itemCenter = visibleItem.offset + visibleItem.size / 2f
            itemCenter - viewportCenter
        } else {
            // Content coordinate of target item center
            var targetCenter = 0f
            for (i in 0 until selectedIndex) {
                targetCenter += getWidth(i) + spacingPx
            }
            targetCenter += getWidth(selectedIndex) / 2f

            // Content coordinate of current viewport center
            val firstIndex = listState.firstVisibleItemIndex
            var currentContentStart = 0f
            for (i in 0 until firstIndex) {
                currentContentStart += getWidth(i) + spacingPx
            }
            currentContentStart += listState.firstVisibleItemScrollOffset
            val currentCenter = currentContentStart + viewportWidth / 2f

            targetCenter - currentCenter
        }

        // Calculate available scroll bounds to prevent hard boundary collision / animation abort
        val firstIndex = listState.firstVisibleItemIndex
        val firstOffset = listState.firstVisibleItemScrollOffset
        val maxScrollLeft = if (firstIndex == 0) {
            firstOffset.toFloat()
        } else {
            var scrollDist = 0f
            for (i in 0 until firstIndex) {
                scrollDist += getWidth(i) + spacingPx
            }
            scrollDist + firstOffset
        }

        val totalItems = categories.size
        val lastVisibleItem = layoutInfo.visibleItemsInfo.find { it.index == totalItems - 1 }
        val maxScrollRight = if (lastVisibleItem != null) {
            maxOf(0f, (lastVisibleItem.offset + lastVisibleItem.size).toFloat() - layoutInfo.viewportEndOffset)
        } else {
            var totalItemsWidth = 0f
            for (i in 0 until totalItems) {
                totalItemsWidth += getWidth(i)
            }
            val totalContentWidth = totalItemsWidth + (totalItems - 1).coerceAtLeast(0) * spacingPx
            var currentContentStart = 0f
            for (i in 0 until firstIndex) {
                currentContentStart += getWidth(i) + spacingPx
            }
            currentContentStart += firstOffset
            maxOf(0f, (totalContentWidth - viewportWidth) - currentContentStart)
        }

        val clampedDelta = delta.coerceIn(-maxScrollLeft, maxScrollRight)
        val wasClamped = kotlin.math.abs(clampedDelta - delta) > 0.5f

        if (kotlin.math.abs(clampedDelta) > 1f) {
            listState.animateScrollBy(
                value = clampedDelta,
                animationSpec = tween(
                    durationMillis = 320,
                    easing = ExpressiveChipMovementEasing
                )
            )

            // Fine sub-pixel adjustment only if not boundary-constrained
            if (!wasClamped) {
                val finalItem = listState.layoutInfo.visibleItemsInfo.find { it.index == selectedIndex }
                if (finalItem != null) {
                    val finalViewportWidth = (listState.layoutInfo.viewportEndOffset - listState.layoutInfo.viewportStartOffset).toFloat()
                    val finalViewportCenter = listState.layoutInfo.viewportStartOffset + finalViewportWidth / 2f
                    val finalItemCenter = finalItem.offset + finalItem.size / 2f
                    val finalDelta = finalItemCenter - finalViewportCenter
                    if (kotlin.math.abs(finalDelta) > 2f) {
                        listState.animateScrollBy(
                            value = finalDelta,
                            animationSpec = tween(
                                durationMillis = 120,
                                easing = ExpressiveChipMovementEasing
                            )
                        )
                    }
                }
            }
        }
    }

    LazyRow(
        state = listState,
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        itemsIndexed(categories, key = { _, cat -> cat.id }) { index, category ->
            val isSelected = selectedCategoryId == category.id
            val localizedRes = getLocalizedCategoryRes(category.name)
            val displayName = if (localizedRes != null) stringResource(localizedRes) else category.name

            GooglePillChip(
                isSelected = isSelected,
                onClick = { onSelectCategory(if (isSelected) null else category.id) },
                label = displayName,
                icon = getCategoryIcon(category.iconName),
                modifier = Modifier.onSizeChanged { size -> itemSizes[index] = size.width }
            )
        }
    }
}

@Composable
fun GooglePillChip(
    isSelected: Boolean,
    onClick: () -> Unit,
    label: String,
    icon: ImageVector,
    modifier: Modifier = Modifier
) {
    val isDark = isSystemInDarkTheme()

    // Constant round pill shape for all chips
    val chipShape = remember { RoundedCornerShape(20.dp) }

    val animatedBg by animateColorAsState(
        targetValue = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHighest,
        animationSpec = tween(durationMillis = 280, easing = ExpressiveChipMovementEasing),
        label = "chipBg"
    )
    val animatedContent by animateColorAsState(
        targetValue = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
        animationSpec = tween(durationMillis = 280, easing = ExpressiveChipMovementEasing),
        label = "chipContent"
    )

    // Smooth subtle elastic pulse on selection or repeat click that returns to normal size
    val pulseScale = remember { Animatable(1f) }
    var clickTrigger by remember { mutableIntStateOf(0) }

    LaunchedEffect(isSelected) {
        if (isSelected) {
            pulseScale.animateTo(
                targetValue = 1.04f,
                animationSpec = tween(durationMillis = 110, easing = ExpressiveChipMovementEasing)
            )
            pulseScale.animateTo(
                targetValue = 1.0f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = Spring.StiffnessMedium
                )
            )
        } else {
            pulseScale.snapTo(1f)
        }
    }

    LaunchedEffect(clickTrigger) {
        if (clickTrigger > 0) {
            pulseScale.animateTo(
                targetValue = 1.04f,
                animationSpec = tween(durationMillis = 110, easing = ExpressiveChipMovementEasing)
            )
            pulseScale.animateTo(
                targetValue = 1.0f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = Spring.StiffnessMedium
                )
            )
        }
    }

    Surface(
        onClick = {
            clickTrigger++
            onClick()
        },
        shape = chipShape,
        color = animatedBg,
        contentColor = animatedContent,
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
        border = null,
        modifier = modifier
            .height(40.dp)
            .zIndex(if (isSelected) 2f else 1f)
            .graphicsLayer {
                scaleX = pulseScale.value
                scaleY = pulseScale.value
                transformOrigin = TransformOrigin.Center
            }
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
                tint = animatedContent
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontWeight = FontWeight.SemiBold
                ),
                color = animatedContent,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

@Composable
fun ColorPickerRow(
    selectedHex: String,
    onSelectHex: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val hapticHelper = rememberHapticHelper()
    val isDark = CardColorPalette.isDarkTheme()
    val checkmarkTint = if (isDark) Color.White else Color(0xFF191C20)

    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        CardColorPalette.options.forEach { option ->
            val isSelected = selectedHex.equals(option.id, ignoreCase = true) ||
                    selectedHex.equals(option.legacyHex, ignoreCase = true)
            val color = CardColorPalette.getAdaptiveCardColor(option.id, isDark)

            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(color)
                    .clickable {
                        hapticHelper.performClick()
                        onSelectHex(option.id)
                    }
                    .border(
                        width = if (isSelected) 3.5.dp else if (!isDark) 1.dp else 0.dp,
                        color = if (isSelected) MaterialTheme.colorScheme.onSurface else if (!isDark) Color.Black.copy(alpha = 0.08f) else Color.Transparent,
                        shape = CircleShape
                    ),
                contentAlignment = Alignment.Center
            ) {
                if (isSelected) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = "Selected",
                        tint = checkmarkTint,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}

fun getLocalizedCategoryRes(categoryName: String): Int? {
    return when (categoryName.trim()) {
        "Supermarkets", "Супермаркеты" -> R.string.cat_supermarkets
        "Clothing & Shoes", "Clothing", "Одежда и обувь", "Одежда" -> R.string.cat_clothing
        "Pharmacy & Health", "Pharmacy", "Pharmacies", "Аптеки и здоровье", "Аптеки" -> R.string.cat_pharmacy
        "Gas & Auto", "Gas Stations", "Gas", "АЗС и авто", "АЗС" -> R.string.cat_gas
        "Restaurants & Cafes", "Restaurants", "Рестораны и кафе", "Рестораны" -> R.string.cat_restaurants
        "Electronics", "Электроника" -> R.string.cat_electronics
        "Entertainment", "Развлечения" -> R.string.cat_entertainment
        "Gifts", "Подарки" -> R.string.cat_gifts
        "Fitness", "Sport", "Sports", "Спорт" -> R.string.cat_fitness
        "Cafe", "Кафе" -> R.string.cat_cafe
        "Other", "Другое" -> R.string.cat_other
        else -> null
    }
}

fun getCategoryIcon(iconName: String): ImageVector {
    return when (iconName) {
        "shopping_cart" -> Icons.Rounded.ShoppingCart
        "checkroom" -> Icons.Rounded.Checkroom
        "local_pharmacy" -> Icons.Rounded.LocalPharmacy
        "local_gas_station" -> Icons.Rounded.LocalGasStation
        "restaurant" -> Icons.Rounded.Restaurant
        "devices" -> Icons.Rounded.Devices
        "sports_esports" -> Icons.Rounded.SportsEsports
        "card_giftcard" -> Icons.Rounded.CardGiftcard
        "fitness_center" -> Icons.Rounded.FitnessCenter
        "local_cafe" -> Icons.Rounded.LocalCafe
        else -> Icons.Rounded.Folder
    }
}

/**
 * Material 3 Expressive Speed Dial FAB Menu with Outside Tap Auto-Close Overlay
 */
@Composable
fun M3ExpressiveSpeedDialFab(
    onScanClick: () -> Unit,
    onManualClick: () -> Unit,
    onAiClick: (() -> Unit)? = null,
    isVisible: Boolean = true,
    modifier: Modifier = Modifier
) {
    var isExpanded by remember { mutableStateOf(false) }
    val hapticHelper = rememberHapticHelper()

    LaunchedEffect(isVisible) {
        if (!isVisible) isExpanded = false
    }

    val rotation by animateFloatAsState(
        targetValue = if (isExpanded) 135f else 0f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioLowBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "fabRotation"
    )

    val hideRotation by animateFloatAsState(
        targetValue = if (isVisible) 0f else -90f,
        animationSpec = tween(
            durationMillis = if (isVisible) 340 else 200,
            easing = FastOutSlowInEasing
        ),
        label = "fabHideRotation"
    )

    // Full-screen backdrop overlay for auto-closing on outside tap
    AnimatedVisibility(
        visible = isExpanded && isVisible,
        enter = fadeIn(tween(200)),
        exit = fadeOut(tween(160))
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.35f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) {
                    isExpanded = false
                }
        )
    }

    AnimatedVisibility(
        visible = isVisible,
        enter = fadeIn(tween(340, easing = FastOutSlowInEasing)) + scaleIn(tween(340, easing = FastOutSlowInEasing), initialScale = 0.75f),
        exit = fadeOut(tween(200, easing = FastOutSlowInEasing)) + scaleOut(tween(200, easing = FastOutSlowInEasing), targetScale = 0.75f),
        modifier = modifier
    ) {
        Box(
            contentAlignment = Alignment.BottomEnd
        ) {
            Column(
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Speed Dial Items (Expanded - Unified Pills matching photo)
                AnimatedVisibility(
                    visible = isExpanded,
                    enter = fadeIn(tween(180)) + slideInVertically(
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioLowBouncy,
                            stiffness = Spring.StiffnessMediumLow
                        ),
                        initialOffsetY = { it / 2 }
                    ) + scaleIn(tween(180, easing = FastOutSlowInEasing), initialScale = 0.82f),
                    exit = fadeOut(tween(140)) + slideOutVertically(
                        animationSpec = tween(140, easing = FastOutSlowInEasing),
                        targetOffsetY = { it / 2 }
                    ) + scaleOut(tween(140, easing = FastOutSlowInEasing), targetScale = 0.82f)
                ) {
                    Column(
                        horizontalAlignment = Alignment.End,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        // Item 0: AI Smart Scanner Pill (Highlighted with Monet tertiaryContainer)
                        if (onAiClick != null) {
                            Surface(
                                onClick = {
                                    hapticHelper.performClick()
                                    isExpanded = false
                                    onAiClick()
                                },
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.tertiaryContainer,
                                contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                                tonalElevation = 6.dp,
                                shadowElevation = 8.dp
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.AutoAwesome,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onTertiaryContainer,
                                        modifier = Modifier.size(22.dp)
                                    )
                                    Text(
                                        text = stringResource(R.string.ai_fab_action),
                                        style = MaterialTheme.typography.titleMedium.copy(
                                            fontFamily = OnestFamily,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 15.sp
                                        ),
                                        color = MaterialTheme.colorScheme.onTertiaryContainer
                                    )
                                }
                            }
                        }

                        // Item 1: Manual Action Pill
                        Surface(
                            onClick = {
                                hapticHelper.performClick()
                                isExpanded = false
                                onManualClick()
                            },
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            tonalElevation = 4.dp,
                            shadowElevation = 8.dp
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Edit,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.size(22.dp)
                                )
                                Text(
                                    text = stringResource(R.string.manual_action),
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontFamily = OnestFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 15.sp
                                    ),
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                        }

                        // Item 2: Scan Code Action Pill
                        Surface(
                            onClick = {
                                hapticHelper.performClick()
                                isExpanded = false
                                onScanClick()
                            },
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            tonalElevation = 4.dp,
                            shadowElevation = 8.dp
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.QrCode2,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.size(22.dp)
                                )
                                Text(
                                    text = stringResource(R.string.scan_action),
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontFamily = OnestFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 15.sp
                                    ),
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                        }
                    }
                }

                // Primary FAB (Exact Requested Size: 72.dp)
                FloatingActionButton(
                    onClick = {
                        hapticHelper.performClick()
                        isExpanded = !isExpanded
                    },
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    shape = CircleShape,
                    modifier = Modifier
                        .size(72.dp)
                        .graphicsLayer { rotationZ = hideRotation }
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = "Add Card",
                        modifier = Modifier
                            .size(34.dp)
                            .rotate(rotation)
                    )
                }
            }
        }
    }
}

/**
 * Material 3 Expressive Wavy Progress Indicator.
 * Renders an animated traveling sine wave with rounded stroke caps over a subtle track.
 */
@Composable
fun ExpressiveWavyLoadingIndicator(
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.tertiary,
    trackColor: Color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.35f),
    wavelength: Dp = 28.dp,
    amplitude: Dp = 3.5.dp,
    strokeWidth: Dp = 3.5.dp
) {
    val infiniteTransition = rememberInfiniteTransition(label = "wavyProgressTransition")
    val phase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 900, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "wavePhase"
    )

    val wavePath = remember { Path() }

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(amplitude * 2 + strokeWidth + 6.dp)
    ) {
        val width = size.width
        val centerY = size.height / 2f
        val wavelengthPx = wavelength.toPx()
        val amplitudePx = amplitude.toPx()
        val strokeWidthPx = strokeWidth.toPx()

        // Subtle base track line
        drawLine(
            color = trackColor,
            start = Offset(0f, centerY),
            end = Offset(width, centerY),
            strokeWidth = strokeWidthPx * 0.7f,
            cap = StrokeCap.Round
        )

        // Animated traveling sine wave
        wavePath.reset()
        val phaseOffsetPx = phase * wavelengthPx

        var x = 0f
        val stepPx = 3f
        var first = true

        while (x <= width) {
            val angle = ((x - phaseOffsetPx) / wavelengthPx) * (2f * Math.PI.toFloat())
            val y = centerY + kotlin.math.sin(angle.toDouble()).toFloat() * amplitudePx
            if (first) {
                wavePath.moveTo(x, y)
                first = false
            } else {
                wavePath.lineTo(x, y)
            }
            x += stepPx
        }

        drawPath(
            path = wavePath,
            color = color,
            style = Stroke(
                width = strokeWidthPx,
                cap = StrokeCap.Round,
                join = StrokeJoin.Round
            )
        )
    }
}

