package com.cardify.app.ui.screens.search

import androidx.compose.animation.*
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ManageSearch
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cardify.app.R
import com.cardify.app.data.local.AiSettingsHelper
import com.cardify.app.domain.model.LoyaltyCard
import com.cardify.app.domain.util.CardSearchHelper
import com.cardify.app.domain.util.SearchMatchResult
import com.cardify.app.ui.components.ExpressiveLoyaltyCardRow
import com.cardify.app.ui.components.ExpressiveWavyLoadingIndicator
import com.cardify.app.ui.components.rememberHapticHelper
import com.cardify.app.ui.theme.GoogleSansFlexSlantedCount
import com.cardify.app.ui.theme.InterFamily
import com.cardify.app.ui.theme.MaterialThemeAdaptive
import com.cardify.app.ui.theme.OnestFamily

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SearchScreen(
    cards: List<LoyaltyCard>,
    onCardClick: (LoyaltyCard) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    nestedScrollConnection: NestedScrollConnection? = null
) {
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var isAiSearchActive by rememberSaveable { mutableStateOf(false) }
    var isFocused by remember { mutableStateOf(false) }
    val focusRequester = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    val hapticHelper = rememberHapticHelper()
    val windowSizeInfo = MaterialThemeAdaptive

    val isAiEnabled by AiSettingsHelper.isAiEnabled.collectAsState()
    val isAiFeatureAvailable = AiSettingsHelper.isAiSupported && isAiEnabled

    // If AI feature is disabled in settings, ensure AI search mode is off
    val effectiveAiActive = isAiSearchActive && isAiFeatureAvailable

    var geminiMatchedMap by remember { mutableStateOf<Map<Long, String>>(emptyMap()) }
    var isGeminiSearching by remember { mutableStateOf(false) }

    // Concurrently trigger Gemini query if user has AI enabled and is in AI search mode
    LaunchedEffect(searchQuery, effectiveAiActive) {
        val q = searchQuery.trim()
        geminiMatchedMap = emptyMap()
        if (effectiveAiActive && q.length >= 2) {
            isGeminiSearching = true
            val aiResults = CardSearchHelper.queryGeminiSearch(q, cards)
            geminiMatchedMap = aiResults
            isGeminiSearching = false
        } else {
            isGeminiSearching = false
        }
    }

    // Filter cards using either standard comprehensive search or local/LLM smart AI search
    val searchResults = remember(cards, searchQuery, effectiveAiActive, geminiMatchedMap) {
        val query = searchQuery.trim()
        if (query.isBlank()) {
            emptyList()
        } else if (!effectiveAiActive) {
            // Standard search matching all primary and new additional fields
            cards.filter { card ->
                CardSearchHelper.matchesStandard(card, query)
            }.map { card ->
                SearchMatchResult(
                    card = card,
                    matchReason = CardSearchHelper.getStandardMatchReason(card, query),
                    isAiMatch = false
                )
            }.sortedWith(
                compareByDescending<SearchMatchResult> { it.card.isFavorite }
                    .thenBy { it.card.title.lowercase() }
            )
        } else {
            // Dedicated AI search (brand synonyms, semantic categories, fuzzy matching, LLM)
            val matches = CardSearchHelper.searchAi(cards, query).toMutableList()
            if (geminiMatchedMap.isNotEmpty()) {
                val existingIds = matches.map { it.card.id }.toSet()
                cards.forEach { card ->
                    val geminiReason = geminiMatchedMap[card.id]
                    if (geminiReason != null && !existingIds.contains(card.id)) {
                        matches.add(
                            SearchMatchResult(
                                card = card,
                                matchReason = geminiReason,
                                isAiMatch = true,
                                score = 850
                            )
                        )
                    }
                }
                matches.sortWith(
                    compareByDescending<SearchMatchResult> { it.score }
                        .thenByDescending { it.card.isFavorite }
                        .thenBy { it.card.title.lowercase() }
                )
            }
            matches
        }
    }

    LaunchedEffect(Unit) {
        kotlinx.coroutines.delay(280)
        focusRequester.requestFocus()
        keyboardController?.show()
    }

    val deactivateSearch: () -> Unit = {
        keyboardController?.hide()
        focusManager.clearFocus()
    }

    val baseModifier = modifier
        .fillMaxSize()
        .background(MaterialTheme.colorScheme.surfaceContainer)
        .clickable(
            interactionSource = remember { MutableInteractionSource() },
            indication = null
        ) {
            deactivateSearch()
        }

    val finalModifier = if (nestedScrollConnection != null) {
        baseModifier.nestedScroll(nestedScrollConnection)
    } else {
        baseModifier
    }

    val quickSuggestionChips = remember {
        listOf(
            "Продукты" to "продукты",
            "Аптеки" to "аптека",
            "Кафе и еда" to "кафе",
            "Одежда" to "одежда",
            "Косметика" to "косметика",
            "Заправки" to "заправка",
            "Ремонт" to "ремонт",
            "Техника" to "техника"
        )
    }

    Column(
        modifier = finalModifier
    ) {
        // Top Search Bar Header
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = windowSizeInfo.horizontalPadding, vertical = 6.dp),
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceContainerHighest,
            tonalElevation = 0.dp,
            shadowElevation = 0.dp
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
                    .padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Leading Icon: Search or AI Sparkles with Monet tertiary accent
                Crossfade(
                    targetState = effectiveAiActive,
                    animationSpec = tween(200, easing = FastOutSlowInEasing),
                    label = "searchIconCrossfade"
                ) { isAi ->
                    Icon(
                        imageVector = if (isAi) Icons.Rounded.AutoAwesome else Icons.Rounded.Search,
                        contentDescription = null,
                        tint = if (isAi) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(24.dp)
                    )
                }

                Spacer(modifier = Modifier.width(10.dp))

                TextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = {
                        Crossfade(
                            targetState = effectiveAiActive,
                            animationSpec = tween(200, easing = FastOutSlowInEasing),
                            label = "placeholderCrossfade"
                        ) { isAi ->
                            Text(
                                text = if (isAi) {
                                    stringResource(R.string.ai_search_placeholder)
                                } else {
                                    stringResource(R.string.search_placeholder)
                                },
                                style = MaterialTheme.typography.bodyLarge.copy(
                                    fontFamily = GoogleSansFlexSlantedCount,
                                    fontWeight = FontWeight.Medium,
                                    fontSize = 16.sp
                                ),
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                                maxLines = 1
                            )
                        }
                    },
                    textStyle = MaterialTheme.typography.bodyLarge.copy(
                        fontFamily = InterFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 17.sp,
                        color = MaterialTheme.colorScheme.onSurface
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .focusRequester(focusRequester)
                        .onFocusChanged { isFocused = it.isFocused },
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = Color.Transparent,
                        unfocusedContainerColor = Color.Transparent,
                        focusedIndicatorColor = Color.Transparent,
                        unfocusedIndicatorColor = Color.Transparent
                    ),
                    singleLine = true
                )

                // Dedicated AI Search Toggle Button inside Search Bar (shown only if AI enabled in Settings)
                if (isAiFeatureAvailable) {
                    val aiToggleBg by animateColorAsState(
                        targetValue = if (effectiveAiActive) MaterialTheme.colorScheme.tertiaryContainer else Color.Transparent,
                        animationSpec = tween(200, easing = FastOutSlowInEasing),
                        label = "aiToggleBg"
                    )
                    val aiToggleIconColor by animateColorAsState(
                        targetValue = if (effectiveAiActive) {
                            MaterialTheme.colorScheme.onTertiaryContainer
                        } else {
                            MaterialTheme.colorScheme.tertiary
                        },
                        animationSpec = tween(200, easing = FastOutSlowInEasing),
                        label = "aiToggleIconColor"
                    )
                    Surface(
                        shape = CircleShape,
                        color = aiToggleBg,
                        modifier = Modifier.size(38.dp)
                    ) {
                        IconButton(
                            onClick = {
                                hapticHelper.performClick()
                                isAiSearchActive = !isAiSearchActive
                            },
                            modifier = Modifier.fillMaxSize()
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AutoAwesome,
                                contentDescription = stringResource(R.string.ai_search_button),
                                tint = aiToggleIconColor,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }

                // Close / Deactivate 'X' icon button on the right
                IconButton(
                    onClick = {
                        hapticHelper.performClick()
                        if (searchQuery.isNotEmpty()) {
                            searchQuery = ""
                        } else {
                            deactivateSearch()
                            onClose()
                        }
                    }
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Close / Clear",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // Filter / Suggestion Chips Row (shown only if AI feature is enabled in Settings)
        if (isAiFeatureAvailable) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = windowSizeInfo.horizontalPadding, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Expressive AI Search Toggle Chip with Monet tertiary styling
                FilterChip(
                    selected = effectiveAiActive,
                    onClick = {
                        hapticHelper.performClick()
                        isAiSearchActive = !isAiSearchActive
                    },
                    label = {
                        Text(
                            text = stringResource(R.string.ai_search_mode),
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontFamily = OnestFamily,
                                fontWeight = if (effectiveAiActive) FontWeight.Bold else FontWeight.SemiBold,
                                fontSize = 14.sp
                            )
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    shape = CircleShape,
                    colors = FilterChipDefaults.filterChipColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        iconColor = MaterialTheme.colorScheme.tertiary,
                        selectedContainerColor = MaterialTheme.colorScheme.tertiaryContainer,
                        selectedLabelColor = MaterialTheme.colorScheme.onTertiaryContainer,
                        selectedLeadingIconColor = MaterialTheme.colorScheme.onTertiaryContainer
                    ),
                    modifier = Modifier.height(42.dp)
                )

                // When AI Search is active: Smoothly animate the suggestion chips expanding/fading in
                AnimatedVisibility(
                    visible = effectiveAiActive,
                    enter = fadeIn(animationSpec = tween(200, easing = FastOutSlowInEasing)) +
                            expandHorizontally(animationSpec = tween(220, easing = FastOutSlowInEasing), expandFrom = Alignment.Start),
                    exit = fadeOut(animationSpec = tween(150, easing = FastOutSlowInEasing)) +
                            shrinkHorizontally(animationSpec = tween(180, easing = FastOutSlowInEasing), shrinkTowards = Alignment.Start)
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        quickSuggestionChips.forEach { (label, term) ->
                            Surface(
                                onClick = {
                                    hapticHelper.performClick()
                                    searchQuery = term
                                },
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                contentColor = MaterialTheme.colorScheme.onSurface,
                                tonalElevation = 1.dp,
                                modifier = Modifier.height(42.dp)
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.padding(horizontal = 18.dp)
                                ) {
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.bodyMedium.copy(
                                            fontFamily = OnestFamily,
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 15.sp
                                        )
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Search Content Area
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 0.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = 8.dp)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) {
                        deactivateSearch()
                    }
            ) {
                AnimatedVisibility(
                    visible = isGeminiSearching,
                    enter = fadeIn(animationSpec = tween(200, easing = FastOutSlowInEasing)) +
                            expandVertically(animationSpec = tween(200, easing = FastOutSlowInEasing)),
                    exit = fadeOut(animationSpec = tween(160, easing = FastOutSlowInEasing)) +
                            shrinkVertically(animationSpec = tween(160, easing = FastOutSlowInEasing))
                ) {
                    ExpressiveWavyLoadingIndicator(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 2.dp),
                        color = MaterialTheme.colorScheme.tertiary,
                        trackColor = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.35f)
                    )
                }

                val query = searchQuery.trim()

                when {
                    query.isEmpty() -> {
                        // Empty query prompt state
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(32.dp)
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null
                                ) {
                                    deactivateSearch()
                                },
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            AnimatedContent(
                                targetState = effectiveAiActive,
                                transitionSpec = {
                                    (fadeIn(animationSpec = tween(200, easing = FastOutSlowInEasing)) +
                                            scaleIn(initialScale = 0.92f, animationSpec = tween(200, easing = FastOutSlowInEasing)))
                                        .togetherWith(
                                            fadeOut(animationSpec = tween(150, easing = FastOutSlowInEasing)) +
                                                    scaleOut(targetScale = 0.92f, animationSpec = tween(150, easing = FastOutSlowInEasing))
                                        )
                                },
                                label = "emptyPromptTransition"
                            ) { isAi ->
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center
                                ) {
                                    Surface(
                                        shape = CircleShape,
                                        color = if (isAi) {
                                            MaterialTheme.colorScheme.tertiaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
                                        },
                                        contentColor = if (isAi) {
                                            MaterialTheme.colorScheme.onTertiaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.primary
                                        },
                                        modifier = Modifier.size(80.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = if (isAi) {
                                                    Icons.Rounded.AutoAwesome
                                                } else {
                                                    Icons.AutoMirrored.Rounded.ManageSearch
                                                },
                                                contentDescription = null,
                                                tint = if (isAi) {
                                                    MaterialTheme.colorScheme.onTertiaryContainer
                                                } else {
                                                    MaterialTheme.colorScheme.primary
                                                },
                                                modifier = Modifier.size(44.dp)
                                            )
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(18.dp))
                                    Text(
                                        text = if (isAi) {
                                            stringResource(R.string.ai_search_button)
                                        } else {
                                            stringResource(R.string.search_prompt_title)
                                        },
                                        style = MaterialTheme.typography.titleLarge.copy(
                                            fontFamily = OnestFamily,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 20.sp
                                        ),
                                        color = MaterialTheme.colorScheme.onSurface,
                                        textAlign = TextAlign.Center
                                    )
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(
                                        text = if (isAi) {
                                            stringResource(R.string.ai_search_empty_hint)
                                        } else {
                                            stringResource(R.string.search_prompt_subtitle)
                                        },
                                        style = MaterialTheme.typography.bodyMedium.copy(
                                            fontFamily = OnestFamily,
                                            fontSize = 15.sp
                                        ),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        textAlign = TextAlign.Center
                                    )
                                }
                            }

                            AnimatedVisibility(
                                visible = isAiFeatureAvailable && !effectiveAiActive,
                                enter = fadeIn(animationSpec = tween(200, easing = FastOutSlowInEasing)) +
                                        expandVertically(animationSpec = tween(200, easing = FastOutSlowInEasing)),
                                exit = fadeOut(animationSpec = tween(150, easing = FastOutSlowInEasing)) +
                                        shrinkVertically(animationSpec = tween(150, easing = FastOutSlowInEasing))
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Spacer(modifier = Modifier.height(16.dp))
                                    Button(
                                        onClick = {
                                            hapticHelper.performClick()
                                            isAiSearchActive = true
                                        },
                                        shape = CircleShape,
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                                            contentColor = MaterialTheme.colorScheme.onTertiaryContainer
                                        )
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.AutoAwesome,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onTertiaryContainer,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = stringResource(R.string.ai_search_button),
                                            fontFamily = OnestFamily,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                            }
                        }
                    }

                    searchResults.isEmpty() -> {
                        // No results state
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(32.dp)
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null
                                ) {
                                    deactivateSearch()
                                },
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.surfaceContainerHighest,
                                contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(80.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Rounded.Search,
                                        contentDescription = null,
                                        modifier = Modifier.size(40.dp)
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(18.dp))
                            Text(
                                text = stringResource(R.string.not_found_title),
                                style = MaterialTheme.typography.titleLarge.copy(
                                    fontFamily = OnestFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 20.sp
                                ),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = stringResource(R.string.not_found_subtitle),
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    fontFamily = OnestFamily,
                                    fontSize = 15.sp
                                ),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )

                            // Quick Action to try AI search if standard search returned 0 results (only if AI is enabled)
                            AnimatedVisibility(
                                visible = isAiFeatureAvailable && !effectiveAiActive,
                                enter = fadeIn(animationSpec = tween(200, easing = FastOutSlowInEasing)) +
                                        expandVertically(animationSpec = tween(200, easing = FastOutSlowInEasing)),
                                exit = fadeOut(animationSpec = tween(150, easing = FastOutSlowInEasing)) +
                                        shrinkVertically(animationSpec = tween(150, easing = FastOutSlowInEasing))
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Spacer(modifier = Modifier.height(18.dp))
                                    Button(
                                        onClick = {
                                            hapticHelper.performClick()
                                            isAiSearchActive = true
                                        },
                                        shape = CircleShape,
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                                            contentColor = MaterialTheme.colorScheme.onTertiaryContainer
                                        )
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.AutoAwesome,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onTertiaryContainer,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = stringResource(R.string.ai_search_find_with_ai),
                                            fontFamily = OnestFamily,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                            }
                        }
                    }

                    else -> {
                        // Results List in compact row format with match highlighting and reasons
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = windowSizeInfo.horizontalPadding),
                            contentPadding = PaddingValues(vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            itemsIndexed(searchResults, key = { _, item -> item.card.id }) { index, item ->
                                ExpressiveLoyaltyCardRow(
                                    card = item.card,
                                    searchQuery = query,
                                    index = index,
                                    totalCount = searchResults.size,
                                    matchReason = item.matchReason,
                                    onClick = {
                                        hapticHelper.performClick()
                                        deactivateSearch()
                                        onCardClick(item.card)
                                    }
                                )
                            }
                            item {
                                Spacer(modifier = Modifier.height(100.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

