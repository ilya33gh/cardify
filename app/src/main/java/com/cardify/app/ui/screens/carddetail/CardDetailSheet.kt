package com.cardify.app.ui.screens.carddetail

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Velocity
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Notes
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.cardify.app.R
import com.cardify.app.domain.model.CardColorPalette
import com.cardify.app.domain.model.LoyaltyCard
import com.cardify.app.ui.components.AnimatedFavoriteIconButton
import com.cardify.app.ui.components.BarcodeDisplay
import com.cardify.app.ui.components.ExpressiveBrightnessSlider
import com.cardify.app.ui.components.FullScreenBarcodeDialog
import com.cardify.app.ui.components.getLocalizedCategoryRes
import com.cardify.app.ui.components.rememberHapticHelper
import com.cardify.app.ui.theme.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CardDetailSheet(
    card: LoyaltyCard,
    onDismiss: () -> Unit,
    onEditCard: (Long) -> Unit,
    onDeleteCard: (Long) -> Unit,
    onToggleFavorite: () -> Unit = {}
) {
    val context = LocalContext.current
    val isDark = isSystemInDarkTheme()
    val hapticHelper = rememberHapticHelper()
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var showFullScreenBarcode by remember { mutableStateOf(false) }

    LaunchedEffect(showDeleteConfirm) {
        if (showDeleteConfirm) {
            hapticHelper.performDestructiveWarning()
        }
    }

    val baseCardColor = CardColorPalette.getAdaptiveColor(card.colorHex)
    val cardContentColor = CardColorPalette.getCardContentColor(card.colorHex)

    val isOled = MaterialTheme.colorScheme.surface == Color.Black

    val bottomSheetContainerColor = when {
        isOled -> Color.Black
        isDark -> MaterialTheme.colorScheme.surfaceContainerLow
        else -> MaterialTheme.colorScheme.surfaceContainerHigh
    }

    val windowSizeInfo = MaterialThemeAdaptive

    val hasExtraContent = card.notes.isNotBlank() ||
            !card.expiryDate.isNullOrBlank() ||
            !card.supportPhone.isNullOrBlank() ||
            !card.linkedPhone.isNullOrBlank() ||
            !card.website.isNullOrBlank()

    val screenHeight = LocalConfiguration.current.screenHeightDp.dp
    val scrollState = rememberScrollState()

    var isExpanded by remember { mutableStateOf(false) }

    val navBarsBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    val initialSheetHeight = remember(card.barcodeFormat, card.categoryName, screenHeight, navBarsBottom) {
        val is2D = card.barcodeFormat.is2D
        val hasCat = !card.categoryName.isNullOrBlank()
        val baseDp = when {
            is2D && hasCat -> 530.dp
            is2D -> 485.dp
            hasCat -> 460.dp
            else -> 415.dp
        }
        minOf(baseDp + navBarsBottom, screenHeight * 0.62f)
    }

    val targetSheetHeight = if (isExpanded) {
        screenHeight * 0.88f
    } else {
        initialSheetHeight
    }

    var dragAccumulator by remember { mutableFloatStateOf(0f) }

    val nestedScrollConnection = remember(hasExtraContent, isExpanded) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (!hasExtraContent) return Offset.Zero
                val delta = available.y

                // Only handle intentional direct user touch input
                if (source != NestedScrollSource.UserInput) return Offset.Zero

                if (!isExpanded) {
                    // When collapsed: swiping UP expands the sheet.
                    if (delta < 0) {
                        dragAccumulator += delta
                        if (dragAccumulator < -40f) {
                            hapticHelper.performClick()
                            isExpanded = true
                            dragAccumulator = 0f
                            // Consume to prevent scroll jump during expansion
                            return Offset(0f, delta)
                        }
                    } else {
                        // Dragging down while collapsed: reset accumulator and allow ModalBottomSheet dismiss
                        dragAccumulator = 0f
                    }
                } else {
                    // When expanded: only collapse when at the very top of content (scrollState.value == 0) and swiping DOWN.
                    if (scrollState.value == 0 && delta > 0) {
                        dragAccumulator += delta
                        if (dragAccumulator > 50f) {
                            hapticHelper.performClick()
                            isExpanded = false
                            dragAccumulator = 0f
                            return Offset(0f, delta)
                        }
                        // Consume downward drag at top of scroll so ModalBottomSheet does not start dismissing prematurely
                        return Offset(0f, delta)
                    } else {
                        dragAccumulator = 0f
                    }
                }
                return Offset.Zero
            }

            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource
            ): Offset {
                if (consumed.y != 0f) {
                    dragAccumulator = 0f
                }
                return Offset.Zero
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                dragAccumulator = 0f
                return Velocity.Zero
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = BottomSheetTopShape,
        containerColor = bottomSheetContainerColor,
        contentColor = MaterialTheme.colorScheme.onSurface,
        dragHandle = {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) {
                        if (hasExtraContent) {
                            hapticHelper.performClick()
                            isExpanded = !isExpanded
                        }
                    }
                    .pointerInput(hasExtraContent, isExpanded) {
                        if (!hasExtraContent) return@pointerInput
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            var totalY = 0f
                            while (true) {
                                val event = awaitPointerEvent()
                                val drag = event.changes.firstOrNull { it.id == down.id } ?: break
                                if (!drag.pressed) break
                                val deltaY = drag.position.y - drag.previousPosition.y
                                totalY += deltaY
                                if (!isExpanded && totalY < -35f) {
                                    drag.consume()
                                    hapticHelper.performClick()
                                    isExpanded = true
                                    break
                                } else if (isExpanded && totalY > 40f) {
                                    drag.consume()
                                    hapticHelper.performClick()
                                    isExpanded = false
                                    break
                                }
                                // If collapsed and dragging down, do NOT consume:
                                // let ModalBottomSheet dismiss naturally!
                            }
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                BottomSheetDefaults.DragHandle(
                    color = MaterialTheme.colorScheme.outlineVariant
                )
            }
        }
    ) {

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .wrapContentWidth(Alignment.CenterHorizontally)
                .widthIn(max = 620.dp)
                .statusBarsPadding()
                .navigationBarsPadding()
                .animateContentSize(
                    animationSpec = tween(
                        durationMillis = 300,
                        easing = FastOutSlowInEasing
                    )
                )
                .then(
                    if (hasExtraContent) {
                        Modifier
                            .height(targetSheetHeight)
                            .nestedScroll(nestedScrollConnection)
                    } else {
                        Modifier.wrapContentHeight()
                    }
                ),
            contentAlignment = Alignment.TopCenter
        ) {
            // Scrollable Content Column
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(scrollState)
                    .padding(horizontal = windowSizeInfo.horizontalPadding)
                    .padding(top = 4.dp, bottom = 96.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Category Capsule Header (if present)
                if (!card.categoryName.isNullOrBlank()) {
                    val localizedRes = getLocalizedCategoryRes(card.categoryName)
                    val displayCatName = if (localizedRes != null) stringResource(localizedRes) else card.categoryName
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .zIndex(0f),
                        horizontalArrangement = Arrangement.Start,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = PillShape,
                            color = baseCardColor,
                            contentColor = cardContentColor
                        ) {
                            Text(
                                text = displayCatName,
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontFamily = OnestFamily,
                                    fontWeight = FontWeight.Bold,
                                    color = cardContentColor
                                ),
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(16.dp))
                }

                // Merchant / Card Title (Left) + Favorite Squircle Button (Right) in One Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = card.title,
                        style = MaterialTheme.typography.displaySmall.copy(
                            fontFamily = GoogleSansFlexCardTitle,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 26.sp,
                            lineHeight = 30.sp
                        ),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )

                    Spacer(modifier = Modifier.width(14.dp))

                    AnimatedFavoriteIconButton(
                        isFavorite = card.isFavorite,
                        onToggle = onToggleFavorite
                    )
                }

                Spacer(modifier = Modifier.height(18.dp))

                // Barcode Display Surface (Holds barcode image & formatted number inside) - Tapping opens Fullscreen POS Mode
                BarcodeDisplay(
                    value = card.barcodeValue,
                    format = card.barcodeFormat,
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier.fillMaxWidth(),
                    onClick = {
                        hapticHelper.performClick()
                        showFullScreenBarcode = true
                    }
                )

                Spacer(modifier = Modifier.height(18.dp))

                // Brightness Control Slider
                ExpressiveBrightnessSlider(modifier = Modifier.fillMaxWidth())

                // Notes & Additional Details (Settings-style individual plashkas)
                if (hasExtraContent) {
                    Spacer(modifier = Modifier.height(18.dp))

                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        val copiedToastText = stringResource(R.string.copied_toast)

                        // 1. Notes Plashka (hidden by default in peek, revealed upon expansion)
                        if (card.notes.isNotBlank()) {
                            DetailPlashka(
                                icon = Icons.AutoMirrored.Rounded.Notes,
                                title = stringResource(R.string.note_label),
                                value = card.notes,
                                valueFontFamily = GoogleSansFlexSlantedNote,
                                valueMaxLines = 10,
                                trailingContent = {
                                    IconButton(
                                        onClick = {
                                            hapticHelper.performClick()
                                            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                            clipboard.setPrimaryClip(ClipData.newPlainText("Note", card.notes))
                                            Toast.makeText(context, copiedToastText, Toast.LENGTH_SHORT).show()
                                        },
                                        modifier = Modifier.size(40.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.ContentCopy,
                                            contentDescription = stringResource(R.string.copy_action),
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                            )
                        }

                        // 2. Expiry Date Plashka
                        if (!card.expiryDate.isNullOrBlank()) {
                            DetailPlashka(
                                icon = Icons.Rounded.CalendarToday,
                                title = stringResource(R.string.card_expiry_label),
                                value = card.expiryDate
                            )
                        }

                        // 3. Support Phone Plashka
                        if (!card.supportPhone.isNullOrBlank()) {
                            val phone = card.supportPhone
                            DetailPlashka(
                                icon = Icons.Rounded.SupportAgent,
                                title = stringResource(R.string.card_support_phone_label),
                                value = phone,
                                trailingContent = {
                                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        IconButton(
                                            onClick = {
                                                hapticHelper.performClick()
                                                val clean = phone.filter { it.isDigit() || it == '+' }
                                                val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:$clean"))
                                                try {
                                                    context.startActivity(intent)
                                                } catch (_: Throwable) {}
                                            },
                                            modifier = Modifier.size(40.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Call,
                                                contentDescription = stringResource(R.string.card_call_action),
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                        IconButton(
                                            onClick = {
                                                hapticHelper.performClick()
                                                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                                clipboard.setPrimaryClip(ClipData.newPlainText("Phone", phone))
                                                Toast.makeText(context, copiedToastText, Toast.LENGTH_SHORT).show()
                                            },
                                            modifier = Modifier.size(40.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.ContentCopy,
                                                contentDescription = stringResource(R.string.copy_action),
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                    }
                                }
                            )
                        }

                        // 4. Linked Phone Plashka
                        if (!card.linkedPhone.isNullOrBlank()) {
                            val phone = card.linkedPhone
                            DetailPlashka(
                                icon = Icons.Rounded.Smartphone,
                                title = stringResource(R.string.card_linked_phone_label),
                                value = phone,
                                trailingContent = {
                                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        IconButton(
                                            onClick = {
                                                hapticHelper.performClick()
                                                val clean = phone.filter { it.isDigit() || it == '+' }
                                                val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:$clean"))
                                                try {
                                                    context.startActivity(intent)
                                                } catch (_: Throwable) {}
                                            },
                                            modifier = Modifier.size(40.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Call,
                                                contentDescription = stringResource(R.string.card_call_action),
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                        IconButton(
                                            onClick = {
                                                hapticHelper.performClick()
                                                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                                clipboard.setPrimaryClip(ClipData.newPlainText("Phone", phone))
                                                Toast.makeText(context, copiedToastText, Toast.LENGTH_SHORT).show()
                                            },
                                            modifier = Modifier.size(40.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.ContentCopy,
                                                contentDescription = stringResource(R.string.copy_action),
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                    }
                                }
                            )
                        }

                        // 5. Store Website Plashka
                        if (!card.website.isNullOrBlank()) {
                            val site = card.website
                            DetailPlashka(
                                icon = Icons.Rounded.Language,
                                title = stringResource(R.string.card_website_label),
                                value = site,
                                trailingContent = {
                                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        IconButton(
                                            onClick = {
                                                hapticHelper.performClick()
                                                val url = if (!site.startsWith("http://", ignoreCase = true) &&
                                                    !site.startsWith("https://", ignoreCase = true)
                                                ) {
                                                    "https://$site"
                                                } else site
                                                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
                                                try {
                                                    context.startActivity(intent)
                                                } catch (_: Throwable) {
                                                    Toast.makeText(context, "Не удалось открыть ссылку", Toast.LENGTH_SHORT).show()
                                                }
                                            },
                                            modifier = Modifier.size(40.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                                                contentDescription = stringResource(R.string.card_open_website_action),
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                        IconButton(
                                            onClick = {
                                                hapticHelper.performClick()
                                                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                                clipboard.setPrimaryClip(ClipData.newPlainText("Website", site))
                                                Toast.makeText(context, copiedToastText, Toast.LENGTH_SHORT).show()
                                            },
                                            modifier = Modifier.size(40.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.ContentCopy,
                                                contentDescription = stringResource(R.string.copy_action),
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                    }
                                }
                            )
                        }
                    }
                }
            }

            // Pinned Bottom Action Toolbar with subtle gradient backdrop
            val copiedToastText = stringResource(R.string.copied_toast)
            val shareTitleText = stringResource(R.string.share_title)

            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.Transparent,
                                bottomSheetContainerColor.copy(alpha = 0.88f),
                                bottomSheetContainerColor
                            )
                        )
                    )
                    .padding(horizontal = windowSizeInfo.horizontalPadding, vertical = 12.dp),
                contentAlignment = Alignment.Center
            ) {
                Row(
                    modifier = Modifier.wrapContentWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Left Pill Container: Action icons (Copy, Share, Edit) with fixed compact spacing
                    Surface(
                        modifier = Modifier.height(64.dp),
                        shape = PillShape,
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.85f),
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                        tonalElevation = 2.dp
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxHeight()
                                .padding(horizontal = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            // Copy Action
                            IconButton(
                                onClick = {
                                    hapticHelper.performClick()
                                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                    val clip = ClipData.newPlainText("Cardify Code", card.barcodeValue)
                                    clipboard.setPrimaryClip(clip)
                                    Toast.makeText(context, copiedToastText, Toast.LENGTH_SHORT).show()
                                },
                                modifier = Modifier.size(52.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ContentCopy,
                                    contentDescription = stringResource(R.string.copy_action),
                                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.size(24.dp)
                                )
                            }

                            // Share Action
                            IconButton(
                                onClick = {
                                    hapticHelper.performClick()
                                    val deepLink = com.cardify.app.domain.util.CardDeepLinkHelper.createDeepLink(card)
                                    val sendIntent = Intent().apply {
                                        action = Intent.ACTION_SEND
                                        putExtra(Intent.EXTRA_TEXT, deepLink)
                                        type = "text/plain"
                                    }
                                    context.startActivity(Intent.createChooser(sendIntent, shareTitleText))
                                },
                                modifier = Modifier.size(52.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Share,
                                    contentDescription = stringResource(R.string.share_action),
                                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.size(24.dp)
                                )
                            }

                            // Edit Action
                            IconButton(
                                onClick = {
                                    hapticHelper.performClick()
                                    onEditCard(card.id)
                                },
                                modifier = Modifier.size(52.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Edit,
                                    contentDescription = stringResource(R.string.edit_action),
                                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.width(12.dp))

                    // Right Dedicated Delete Button
                    Surface(
                        onClick = {
                            hapticHelper.performClick()
                            showDeleteConfirm = true
                        },
                        modifier = Modifier.size(64.dp),
                        shape = RoundedCornerShape(22.dp),
                        color = MaterialTheme.colorScheme.errorContainer,
                        contentColor = MaterialTheme.colorScheme.onErrorContainer,
                        tonalElevation = 2.dp
                    ) {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Delete,
                                contentDescription = stringResource(R.string.delete_action),
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }
                }
            }
        }
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
            shape = RoundedCornerShape(24.dp),
            title = {
                Text(
                    text = stringResource(R.string.delete_card_dialog_title),
                    fontWeight = FontWeight.Black,
                    fontFamily = OnestFamily,
                    maxLines = 1,
                    softWrap = false
                )
            },
            text = {
                Text(stringResource(R.string.delete_card_dialog_text, card.title))
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteConfirm = false
                        onDeleteCard(card.id)
                    },
                    shape = PillShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFFD32F2F),
                        contentColor = Color.White
                    )
                ) {
                    Text(
                        text = stringResource(R.string.delete_action),
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontFamily = OnestFamily,
                            fontWeight = FontWeight.Black
                        ),
                        color = Color.White,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text(
                        text = stringResource(R.string.cancel_action),
                        style = MaterialTheme.typography.titleMedium.copy(fontFamily = OnestFamily),
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        )
    }

    // Fullscreen Barcode POS Overlay Dialog
    if (showFullScreenBarcode) {
        FullScreenBarcodeDialog(
            card = card,
            onDismiss = { showFullScreenBarcode = false }
        )
    }
}

@Composable
private fun DetailPlashka(
    icon: ImageVector,
    title: String,
    value: String,
    valueFontFamily: FontFamily? = null,
    valueMaxLines: Int = 1,
    trailingContent: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
        modifier = modifier.fillMaxWidth()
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
                        imageVector = icon,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.width(14.dp))

            Column(
                modifier = Modifier.weight(1f)
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontFamily = OnestFamily,
                        fontWeight = FontWeight.Medium
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = value,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontFamily = valueFontFamily ?: OnestFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 15.sp
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = valueMaxLines,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (trailingContent != null) {
                Spacer(modifier = Modifier.width(8.dp))
                trailingContent()
            }
        }
    }
}
