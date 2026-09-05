package com.cardify.app.ui.screens.carddetail

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Notes
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.toArgb
import kotlinx.coroutines.delay
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.core.graphics.ColorUtils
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

    val hasExtraDetails = !card.expiryDate.isNullOrBlank() ||
            !card.supportPhone.isNullOrBlank() ||
            !card.linkedPhone.isNullOrBlank() ||
            !card.website.isNullOrBlank()

    var isExpanded by remember { mutableStateOf(false) }
    val scrollState = rememberScrollState()

    LaunchedEffect(isExpanded) {
        if (isExpanded) {
            delay(100)
            scrollState.animateScrollTo(scrollState.maxValue)
        }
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
                .padding(horizontal = windowSizeInfo.horizontalPadding)
                .padding(top = 10.dp, bottom = 32.dp)
                .verticalScroll(scrollState)
                .pointerInput(hasExtraDetails, isExpanded) {
                    if (!hasExtraDetails) return@pointerInput
                    detectVerticalDragGestures { _, dragAmount ->
                        if (dragAmount < -15f && !isExpanded) {
                            hapticHelper.performClick()
                            isExpanded = true
                        } else if (dragAmount > 20f && isExpanded && scrollState.value == 0) {
                            hapticHelper.performClick()
                            isExpanded = false
                        }
                    }
                },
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

            Spacer(modifier = Modifier.height(20.dp))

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

            // Optional Notes Section
            if (card.notes.isNotBlank()) {
                Spacer(modifier = Modifier.height(14.dp))
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHighest,
                    border = null
                ) {
                    Column(modifier = Modifier.padding(18.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Notes,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = stringResource(R.string.note_label),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = card.notes,
                            style = MaterialTheme.typography.bodyLarge.copy(
                                fontFamily = GoogleSansFlexSlantedNote,
                                fontSize = 15.sp
                            ),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            // Brightness Control Slider (Photo 6 Capsule Design)
            ExpressiveBrightnessSlider(modifier = Modifier.fillMaxWidth())

            Spacer(modifier = Modifier.height(16.dp))

            val copiedToastText = stringResource(R.string.copied_toast)
            val shareTitleText = stringResource(R.string.share_title)

            // Centered Floating Bottom Action Bar (Photo 5: Enlarged, Centered)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Left Pill Container: Action icons (Copy, Share, Edit) with fixed compact spacing
                Surface(
                    modifier = Modifier.height(68.dp),
                    shape = PillShape,
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.75f),
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    tonalElevation = 1.dp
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
                            modifier = Modifier.size(56.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ContentCopy,
                                contentDescription = stringResource(R.string.copy_action),
                                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.size(26.dp)
                            )
                        }

                        // Share Action (Secure Opaque Deep Link)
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
                            modifier = Modifier.size(56.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Share,
                                contentDescription = stringResource(R.string.share_action),
                                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.size(26.dp)
                            )
                        }

                        // Edit Action (Keeps Detail Sheet open so it persists when returning from editing)
                        IconButton(
                            onClick = {
                                hapticHelper.performClick()
                                onEditCard(card.id)
                            },
                            modifier = Modifier.size(56.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Edit,
                                contentDescription = stringResource(R.string.edit_action),
                                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.size(26.dp)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.width(12.dp))

                // Right Dedicated Delete Button (Photo 5: Monet Error Red Container)
                Surface(
                    onClick = {
                        hapticHelper.performClick()
                        showDeleteConfirm = true
                    },
                    modifier = Modifier.size(68.dp),
                    shape = RoundedCornerShape(24.dp),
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
                            modifier = Modifier.size(26.dp)
                        )
                    }
                }
            }

            // Expandable Additional Details Section (Hidden by default, revealed on swipe up)
            if (hasExtraDetails) {
                AnimatedVisibility(
                    visible = isExpanded,
                    enter = expandVertically(
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioLowBouncy,
                            stiffness = Spring.StiffnessMediumLow
                        )
                    ) + fadeIn(tween(250)),
                    exit = shrinkVertically(animationSpec = tween(250)) + fadeOut(tween(200))
                ) {
                    ExtraDetailsSection(
                        card = card,
                        onCollapse = {
                            hapticHelper.performClick()
                            isExpanded = false
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 18.dp)
                    )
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
private fun ExtraDetailsSection(
    card: LoyaltyCard,
    onCollapse: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val hapticHelper = rememberHapticHelper()
    val copiedToastText = stringResource(R.string.copied_toast)

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.85f),
        tonalElevation = 2.dp,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Section Header with collapse button
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Info,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = stringResource(R.string.card_additional_details),
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontFamily = ManropeFamily,
                            fontWeight = FontWeight.Bold
                        ),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                IconButton(
                    onClick = onCollapse,
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.KeyboardArrowUp,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            HorizontalDivider(
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f),
                thickness = 1.dp
            )

            // Expiry Date (if present)
            if (!card.expiryDate.isNullOrBlank()) {
                ExtraDetailItemRow(
                    icon = Icons.Rounded.CalendarToday,
                    label = stringResource(R.string.card_expiry_label),
                    value = card.expiryDate
                )
            }

            // Support Phone (if present)
            if (!card.supportPhone.isNullOrBlank()) {
                val phone = card.supportPhone
                ExtraDetailItemRow(
                    icon = Icons.Rounded.SupportAgent,
                    label = stringResource(R.string.card_support_phone_label),
                    value = phone,
                    trailingContent = {
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            // Call Action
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
                            // Copy Action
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

            // Linked Phone (if present)
            if (!card.linkedPhone.isNullOrBlank()) {
                val phone = card.linkedPhone
                ExtraDetailItemRow(
                    icon = Icons.Rounded.Smartphone,
                    label = stringResource(R.string.card_linked_phone_label),
                    value = phone,
                    trailingContent = {
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            // Call Action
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
                            // Copy Action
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

            // Store Website (if present)
            if (!card.website.isNullOrBlank()) {
                val site = card.website
                ExtraDetailItemRow(
                    icon = Icons.Rounded.Language,
                    label = stringResource(R.string.card_website_label),
                    value = site,
                    trailingContent = {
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
                    }
                )
            }
        }
    }
}

@Composable
private fun ExtraDetailItemRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    value: String,
    trailingContent: (@Composable () -> Unit)? = null
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            modifier = Modifier.weight(1f, fill = false),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
                modifier = Modifier.size(38.dp)
            ) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            Column {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = value,
                    style = MaterialTheme.typography.bodyLarge.copy(
                        fontFamily = OnestFamily,
                        fontWeight = FontWeight.SemiBold
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        if (trailingContent != null) {
            trailingContent()
        }
    }
}
