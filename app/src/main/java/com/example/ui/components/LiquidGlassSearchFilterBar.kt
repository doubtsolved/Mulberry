package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.InterFamily
import com.example.ui.theme.LocalMulberryColors
import com.example.ui.theme.PoppinsFamily
import kotlinx.coroutines.delay

/**
 * Unified continuously-animated Liquid Glass Search & Filter Row shared across Mulberry Shelf
 * and Desk.
 *
 * Motion choreography:
 * - Collapsed (default): A single compact row with a circular 48.dp Liquid Glass search icon
 *   sitting inline beside the horizontally scrollable Liquid Glass filter pills.
 * - Expanded (on tap): Smooth spring transition stretches the search pill across the entire
 *   top row while the exact same filter LazyRow continuously glides down onto a second row
 *   underneath (preserving chip scroll position with zero pop/crossfade flicker).
 * - Auto-condense: When expanded and query is blank, starting any vertical scroll or tapping
 *   outside clears focus, hides the keyboard, and smoothly collapses back into one row.
 */
@Composable
fun LiquidGlassSearchFilterBar(
    query: String,
    onQueryChange: (String) -> Unit,
    isExpanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    placeholder: String,
    filterItems: List<String>,
    selectedFilter: String,
    onFilterSelected: (String) -> Unit,
    modifier: Modifier = Modifier,
    horizontalPadding: Dp = 20.dp,
    searchButtonTestTag: String = "search_expand_button",
    searchInputTestTag: String = "search_textbooks_input",
    chipTestTagPrefix: String = "subject_chip",
    listScrollInProgress: Boolean = false,
    collapseSignal: Int = 0
) {
    val colors = LocalMulberryColors.current
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val focusRequester = remember { FocusRequester() }
    var isInputFocused by remember { mutableStateOf(false) }

    val effectiveExpanded = isExpanded || query.isNotEmpty()
    val progress by animateFloatAsState(
        targetValue = if (effectiveExpanded) 1f else 0f,
        animationSpec = spring(
            dampingRatio = 0.84f,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "SearchFilterExpandProgress"
    )

    // Focus input when explicitly expanded
    LaunchedEffect(isExpanded) {
        if (isExpanded) {
            delay(140)
            runCatching { focusRequester.requestFocus() }
            keyboardController?.show()
        }
    }

    // Auto-condense when list scrolls with an empty expanded search bar
    LaunchedEffect(listScrollInProgress) {
        if (listScrollInProgress && isExpanded && query.isBlank()) {
            focusManager.clearFocus()
            keyboardController?.hide()
            onExpandedChange(false)
        }
    }

    // Auto-condense when user taps outside with an empty expanded search bar
    LaunchedEffect(collapseSignal) {
        if (collapseSignal > 0 && isExpanded && query.isBlank()) {
            focusManager.clearFocus()
            keyboardController?.hide()
            onExpandedChange(false)
        }
    }

    val rowHeight = 48.dp
    val rowGap = 8.dp
    val collapsedSearchWidth = 48.dp
    val inlineGap = 8.dp

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .clipToBounds()
    ) {
        val availableInnerWidth = (maxWidth - horizontalPadding * 2).coerceAtLeast(120.dp)
        val totalHeight = lerp(rowHeight, rowHeight + rowGap + rowHeight, progress)

        val searchWidth = lerp(collapsedSearchWidth, availableInnerWidth, progress)
        val filtersOffsetX = lerp(horizontalPadding + collapsedSearchWidth + inlineGap, 0.dp, progress)
        val filtersOffsetY = lerp(0.dp, rowHeight + rowGap, progress)
        val filtersWidth = lerp(
            (maxWidth - horizontalPadding - collapsedSearchWidth - inlineGap).coerceAtLeast(48.dp),
            maxWidth,
            progress
        )
        val filtersStartPad = lerp(4.dp, horizontalPadding, progress)

        val inputAlpha = ((progress - 0.16f) / 0.54f).coerceIn(0f, 1f)

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(totalHeight)
        ) {
            // 1. CONTINUOUSLY SHIFTING FILTER PILLS ROW (same LazyRow preserves scroll position)
            if (filterItems.isNotEmpty()) {
                LazyRow(
                    contentPadding = PaddingValues(start = filtersStartPad, end = horizontalPadding),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .offset(x = filtersOffsetX, y = filtersOffsetY)
                        .width(filtersWidth)
                        .height(rowHeight)
                ) {
                    items(
                        items = filterItems,
                        key = { label -> "${chipTestTagPrefix}_$label" }
                    ) { label ->
                        val isSelected = selectedFilter.equals(label, ignoreCase = true)
                        LiquidGlassFilterPill(
                            label = label,
                            isSelected = isSelected,
                            testTag = "${chipTestTagPrefix}_$label",
                            onClick = { onFilterSelected(label) }
                        )
                    }
                }
            }

            // 2. EXPANDABLE LIQUID GLASS SEARCH PILL / ICON
            val isSearchHighlighted = effectiveExpanded || isInputFocused
            Box(
                modifier = Modifier
                    .offset(x = horizontalPadding, y = 0.dp)
                    .width(searchWidth)
                    .height(rowHeight)
                    .then(
                        if (!effectiveExpanded) {
                            Modifier
                                .liquidGlassPress(onClick = { onExpandedChange(true) })
                                .testTag(searchButtonTestTag)
                        } else {
                            Modifier
                        }
                    )
                    .liquidGlass(
                        preset = if (isSearchHighlighted) LiquidGlassPreset.ACTIVE_PILL else LiquidGlassPreset.SECONDARY,
                        shape = CircleShape
                    ),
                contentAlignment = Alignment.CenterStart
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(
                            start = lerp(14.dp, 16.dp, progress),
                            end = lerp(0.dp, 4.dp, progress)
                        ),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = FluentIcons.Search24Regular,
                        contentDescription = if (effectiveExpanded) null else "Open search",
                        tint = if (isSearchHighlighted) colors.primary else colors.textPrimary,
                        modifier = Modifier.size(20.dp)
                    )

                    if (progress > 0.08f) {
                        Spacer(modifier = Modifier.width(lerp(0.dp, 10.dp, progress)))

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .graphicsLayer { alpha = inputAlpha },
                            contentAlignment = Alignment.CenterStart
                        ) {
                            BasicTextField(
                                value = query,
                                onValueChange = onQueryChange,
                                singleLine = true,
                                enabled = effectiveExpanded,
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                keyboardActions = KeyboardActions(
                                    onSearch = {
                                        focusManager.clearFocus()
                                        keyboardController?.hide()
                                        if (query.isBlank()) {
                                            onExpandedChange(false)
                                        }
                                    }
                                ),
                                textStyle = MaterialTheme.typography.bodyMedium.copy(
                                    color = colors.textPrimary,
                                    fontFamily = InterFamily,
                                    fontSize = 14.sp
                                ),
                                cursorBrush = SolidColor(colors.primary),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .focusRequester(focusRequester)
                                    .onFocusChanged { isInputFocused = it.isFocused }
                                    .testTag(searchInputTestTag),
                                decorationBox = { innerTextField ->
                                    if (query.isEmpty()) {
                                        Text(
                                            text = placeholder,
                                            maxLines = 1,
                                            style = MaterialTheme.typography.bodyMedium.copy(
                                                color = colors.textSecondary.copy(alpha = 0.72f),
                                                fontFamily = InterFamily,
                                                fontSize = 13.5.sp
                                            )
                                        )
                                    }
                                    innerTextField()
                                }
                            )
                        }

                        if (progress > 0.55f) {
                            IconButton(
                                onClick = {
                                    if (query.isNotEmpty()) {
                                        onQueryChange("")
                                    } else {
                                        focusManager.clearFocus()
                                        keyboardController?.hide()
                                        onExpandedChange(false)
                                    }
                                },
                                modifier = Modifier
                                    .size(48.dp)
                                    .graphicsLayer { alpha = inputAlpha }
                                    .testTag("${searchButtonTestTag}_clear")
                            ) {
                                Icon(
                                    imageVector = FluentIcons.Dismiss24Regular,
                                    contentDescription = if (query.isNotEmpty()) "Clear search" else "Collapse search",
                                    tint = colors.textSecondary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Shared Liquid Glass filter pill used inside LiquidGlassSearchFilterBar across Library and Desk.
 * Preserves 48.dp minimum touch target while rendering a sleek compact glass capsule visually.
 */
@Composable
fun LiquidGlassFilterPill(
    label: String,
    isSelected: Boolean,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalMulberryColors.current
    val textColor by animateColorAsState(
        targetValue = if (isSelected) colors.onPrimary else colors.textPrimary,
        animationSpec = tween(220),
        label = "LiquidGlassFilterPillText"
    )

    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .liquidGlassPress(onClick = onClick)
            .liquidGlass(
                preset = if (isSelected) LiquidGlassPreset.PRIMARY else LiquidGlassPreset.CHIP,
                shape = RoundedCornerShape(100.dp)
            )
            .padding(horizontal = 15.dp, vertical = 8.dp)
            .testTag(testTag),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            fontFamily = if (isSelected) PoppinsFamily else InterFamily,
            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
            fontSize = 12.5.sp,
            color = textColor,
            maxLines = 1
        )
    }
}
