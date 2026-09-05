package com.cardify.app.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.layout
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import com.cardify.app.R
import com.cardify.app.ui.theme.GoogleSansFlexDisplay

/**
 * Material 3 Expressive Large Collapsing Header with 120fps fluid GPU morphing.
 *
 * Expanded state:
 * - Back button & Actions at top row (56.dp).
 * - Title (34.sp, FontWeight.SemiBold) centered vertically between back button and content.
 *
 * Collapsed state:
 * - Top bar has height (56.dp + statusBarHeight) with surface background.
 * - Back button in distinct circle with subtle background so it never blends with the background.
 * - Title (scaled to 20.sp on GPU) aligned strictly on the same vertical center line as the back button.
 */
@Composable
fun M3ExpressiveCollapsingHeader(
    title: String,
    onNavigateBack: () -> Unit,
    collapseFractionProvider: () -> Float,
    modifier: Modifier = Modifier,
    actions: @Composable RowScope.() -> Unit = {}
) {
    val statusBarHeight = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()

    val topBarContentHeight = 56.dp
    val expandedExtraHeight = 88.dp

    val containerColor = MaterialTheme.colorScheme.surfaceContainer

    // Circle background for back button: smoothly lerped directly with collapseFraction (darker in dark/OLED mode)
    val isDark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val collapsedCircleColor = if (isDark) {
        MaterialTheme.colorScheme.surfaceContainerLow
    } else {
        MaterialTheme.colorScheme.surfaceContainerHigh
    }
    val expandedCircleColor = MaterialTheme.colorScheme.surfaceContainerHighest

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clipToBounds()
            .layout { measurable, constraints ->
                val fraction = collapseFractionProvider().coerceIn(0f, 1f)
                val currentHeight = topBarContentHeight + (expandedExtraHeight * (1f - fraction)) + statusBarHeight
                val heightPx = currentHeight.roundToPx()
                val placeable = measurable.measure(
                    constraints.copy(
                        minHeight = heightPx.coerceIn(constraints.minHeight, constraints.maxHeight),
                        maxHeight = heightPx.coerceIn(constraints.minHeight, constraints.maxHeight)
                    )
                )
                layout(placeable.width, heightPx) {
                    placeable.place(0, 0)
                }
            }
            .drawBehind {
                val bgAlpha = collapseFractionProvider().coerceIn(0f, 1f)
                drawRect(containerColor.copy(alpha = bgAlpha))
            }
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = statusBarHeight)
        ) {
            // Distinct Circular Back Button (no shadow, no border)
            IconButton(
                onClick = onNavigateBack,
                modifier = Modifier
                    .padding(start = 12.dp, top = 6.dp)
                    .size(44.dp)
                    .align(Alignment.TopStart)
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .drawBehind {
                            val fraction = collapseFractionProvider().coerceIn(0f, 1f)
                            val backButtonBg = androidx.compose.ui.graphics.lerp(
                                expandedCircleColor,
                                collapsedCircleColor,
                                fraction
                            )
                            drawRect(backButtonBg)
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = stringResource(R.string.back_action),
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }

            // Top-Right Actions (e.g. Favorite Heart Button)
            Row(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(end = 12.dp, top = 6.dp)
                    .height(44.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                content = actions
            )

            // Interpolated Title via GPU scale and layout offset (zero CPU font remeasurement)
            Text(
                text = title,
                style = MaterialTheme.typography.displaySmall.copy(
                    fontFamily = GoogleSansFlexDisplay,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 34.sp
                ),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .offset {
                        val fraction = collapseFractionProvider().coerceIn(0f, 1f)
                        val xPx = (20.dp + (44.dp * fraction)).roundToPx()
                        val yDp = (78.dp * (1f - fraction)) + (6.dp * fraction)
                        val yPx = yDp.roundToPx()
                        IntOffset(xPx, yPx)
                    }
                    .graphicsLayer {
                        val fraction = collapseFractionProvider().coerceIn(0f, 1f)
                        val scale = 1f - (1f - 20f / 34f) * fraction
                        scaleX = scale
                        scaleY = scale
                        transformOrigin = TransformOrigin(0f, 0.5f)
                    }
            )
        }
    }
}

/**
 * Backward-compatible overload for callers passing a Float directly.
 */
@Composable
fun M3ExpressiveCollapsingHeader(
    title: String,
    onNavigateBack: () -> Unit,
    collapseFraction: Float,
    modifier: Modifier = Modifier,
    actions: @Composable RowScope.() -> Unit = {}
) {
    M3ExpressiveCollapsingHeader(
        title = title,
        onNavigateBack = onNavigateBack,
        collapseFractionProvider = { collapseFraction },
        modifier = modifier,
        actions = actions
    )
}
