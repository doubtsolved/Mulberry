package com.example.ui.screens.library

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.SubcomposeAsyncImage
import coil.request.ImageRequest
import com.example.ui.components.FluentIcons
import com.example.ui.components.liquidGlassPress
import com.example.ui.theme.InterFamily
import com.example.ui.theme.LocalMulberryColors
import com.example.ui.theme.PoppinsFamily
import kotlinx.coroutines.launch

/**
 * Responsive horizontal strip of book sample/preview pages placed below the tag row
 * inside [MulberryDownloadBottomSheet]. Renders nothing when [previewUrls] is empty.
 */
@Composable
internal fun BookPreviewStrip(
    previewUrls: List<String>,
    bookTitle: String,
    isWide: Boolean,
    onPreviewClick: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    if (previewUrls.isEmpty()) return

    val colors = LocalMulberryColors.current
    val cardWidth: Dp = if (isWide) 112.dp else 98.dp
    val cardHeight: Dp = if (isWide) 150.dp else 132.dp
    val pageLabel = if (previewUrls.size == 1) "1 page" else "${previewUrls.size} pages"

    Column(
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = FluentIcons.Eye24Regular,
                    contentDescription = null,
                    tint = colors.primary,
                    modifier = Modifier.size(15.dp)
                )
                Text(
                    text = "Preview Pages",
                    fontFamily = PoppinsFamily,
                    fontWeight = FontWeight.Medium,
                    fontSize = 12.5.sp,
                    color = colors.textSecondary
                )
            }

            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(
                        if (colors.isDark) Color.White.copy(alpha = 0.08f)
                        else Color.Black.copy(alpha = 0.055f)
                    )
                    .border(
                        width = 0.75.dp,
                        color = if (colors.isDark) Color.White.copy(alpha = 0.14f)
                        else Color.Black.copy(alpha = 0.08f),
                        shape = RoundedCornerShape(50)
                    )
                    .padding(horizontal = 8.dp, vertical = 2.dp)
            ) {
                Text(
                    text = pageLabel,
                    fontFamily = InterFamily,
                    fontWeight = FontWeight.Medium,
                    fontSize = 11.sp,
                    color = colors.textSecondary
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        LazyRow(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("book_preview_strip"),
            contentPadding = PaddingValues(horizontal = 2.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(
                space = 10.dp,
                alignment = if (isWide) Alignment.Start else Alignment.CenterHorizontally
            )
        ) {
            itemsIndexed(
                items = previewUrls,
                key = { index, url -> "$index:$url" }
            ) { index, url ->
                PreviewPageThumbnail(
                    imageUrl = url,
                    pageNumber = index + 1,
                    totalPages = previewUrls.size,
                    bookTitle = bookTitle,
                    width = cardWidth,
                    height = cardHeight,
                    onClick = { onPreviewClick(index) }
                )
            }
        }
    }
}

@Composable
private fun PreviewPageThumbnail(
    imageUrl: String,
    pageNumber: Int,
    totalPages: Int,
    bookTitle: String,
    width: Dp,
    height: Dp,
    onClick: () -> Unit
) {
    val colors = LocalMulberryColors.current
    val context = LocalContext.current
    val shape = RoundedCornerShape(14.dp)
    val rimColor = if (colors.isDark) {
        Color.White.copy(alpha = 0.16f)
    } else {
        Color.White.copy(alpha = 0.85f)
    }
    val outerHairline = if (colors.isDark) {
        Color.White.copy(alpha = 0.10f)
    } else {
        Color.Black.copy(alpha = 0.08f)
    }

    Box(
        modifier = Modifier
            .width(width)
            .height(height)
            .shadow(
                elevation = if (colors.isDark) 8.dp else 5.dp,
                shape = shape,
                ambientColor = colors.primary.copy(alpha = if (colors.isDark) 0.18f else 0.10f),
                spotColor = Color.Black.copy(alpha = if (colors.isDark) 0.45f else 0.16f)
            )
            .liquidGlassPress(onClick = onClick)
            .clip(shape)
            .background(
                if (colors.isDark) Color.White.copy(alpha = 0.07f)
                else Color(0xFFF3F4F7)
            )
            .border(width = 0.75.dp, color = outerHairline, shape = shape)
            .semantics {
                contentDescription = "Preview page $pageNumber of $totalPages for $bookTitle"
            }
            .testTag("preview_page_card_${pageNumber - 1}")
    ) {
        SubcomposeAsyncImage(
            model = ImageRequest.Builder(context)
                .data(imageUrl)
                .crossfade(220)
                .build(),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            alignment = Alignment.TopCenter,
            modifier = Modifier.fillMaxSize(),
            loading = {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.linearGradient(
                                colors = if (colors.isDark) {
                                    listOf(
                                        Color.White.copy(alpha = 0.05f),
                                        Color.White.copy(alpha = 0.10f),
                                        Color.White.copy(alpha = 0.05f)
                                    )
                                } else {
                                    listOf(
                                        Color(0xFFECEEF3),
                                        Color(0xFFF7F8FA),
                                        Color(0xFFECEEF3)
                                    )
                                }
                            )
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = FluentIcons.PageSingle24Regular,
                        contentDescription = null,
                        tint = colors.textMuted.copy(alpha = 0.55f),
                        modifier = Modifier.size(22.dp)
                    )
                }
            },
            error = {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(8.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        imageVector = FluentIcons.DocumentPageNumber24Regular,
                        contentDescription = null,
                        tint = colors.textMuted,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Unavailable",
                        fontFamily = InterFamily,
                        fontSize = 10.sp,
                        color = colors.textMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        )

        // Subtle inner specular highlight along top edge for Liquid Glass cohesion
        Box(
            modifier = Modifier
                .fillMaxSize()
                .border(
                    width = 0.75.dp,
                    brush = Brush.verticalGradient(
                        colors = listOf(rimColor, Color.Transparent)
                    ),
                    shape = shape
                )
        )

        // Compact frosted page number badge
        Box(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(6.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(Color.Black.copy(alpha = 0.56f))
                .border(
                    width = 0.5.dp,
                    color = Color.White.copy(alpha = 0.22f),
                    shape = RoundedCornerShape(8.dp)
                )
                .padding(horizontal = 6.dp, vertical = 2.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = pageNumber.toString(),
                fontFamily = InterFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = 10.sp,
                color = Color.White
            )
        }
    }
}

/**
 * Full-screen, edge-to-edge swipeable pinch-to-zoom preview gallery dialog.
 * Switches smoothly between pager swiping at 1x zoom and clamped panning when zoomed in.
 */
@Composable
internal fun BookPreviewGalleryDialog(
    previewUrls: List<String>,
    initialIndex: Int,
    bookTitle: String,
    onDismiss: () -> Unit
) {
    if (previewUrls.isEmpty()) return

    val safeInitial = initialIndex.coerceIn(0, previewUrls.lastIndex)
    val pagerState = rememberPagerState(
        initialPage = safeInitial,
        pageCount = { previewUrls.size }
    )
    var showChrome by remember { mutableStateOf(true) }
    var isCurrentPageZoomed by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val colors = LocalMulberryColors.current

    LaunchedEffect(pagerState.settledPage) {
        isCurrentPageZoomed = false
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xF50B0D12))
                .testTag("book_preview_gallery_dialog")
        ) {
            HorizontalPager(
                state = pagerState,
                userScrollEnabled = !isCurrentPageZoomed,
                beyondViewportPageCount = 1,
                key = { index -> "${previewUrls[index]}#$index" },
                modifier = Modifier.fillMaxSize()
            ) { pageIndex ->
                ZoomablePreviewPage(
                    imageUrl = previewUrls[pageIndex],
                    pageNumber = pageIndex + 1,
                    totalPages = previewUrls.size,
                    bookTitle = bookTitle,
                    isSettledCurrent = pagerState.settledPage == pageIndex,
                    accentColor = colors.primary,
                    onSingleTap = { showChrome = !showChrome },
                    onZoomStateChanged = { zoomed ->
                        if (pagerState.currentPage == pageIndex) {
                            isCurrentPageZoomed = zoomed
                        }
                    }
                )
            }

            // Floating top chrome (counter pill + title + frosted 48.dp close button)
            AnimatedVisibility(
                visible = showChrome,
                enter = fadeIn(tween(180)),
                exit = fadeOut(tween(180)),
                modifier = Modifier.align(Alignment.TopCenter)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    Color.Black.copy(alpha = 0.72f),
                                    Color.Transparent
                                )
                            )
                        )
                        .statusBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(Color.White.copy(alpha = 0.14f))
                            .border(
                                width = 0.75.dp,
                                color = Color.White.copy(alpha = 0.24f),
                                shape = RoundedCornerShape(50)
                            )
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                            .testTag("preview_gallery_counter")
                    ) {
                        Text(
                            text = "${pagerState.currentPage + 1} / ${previewUrls.size}",
                            fontFamily = PoppinsFamily,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 13.sp,
                            color = Color.White
                        )
                    }

                    Text(
                        text = bookTitle,
                        fontFamily = InterFamily,
                        fontWeight = FontWeight.Medium,
                        fontSize = 13.5.sp,
                        color = Color.White.copy(alpha = 0.88f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )

                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.14f))
                            .border(
                                width = 0.75.dp,
                                color = Color.White.copy(alpha = 0.26f),
                                shape = CircleShape
                            )
                            .liquidGlassPress(onClick = onDismiss)
                            .testTag("btn_close_preview_gallery"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = FluentIcons.Dismiss24Regular,
                            contentDescription = "Close preview gallery",
                            tint = Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            // Floating bottom chrome (page indicators + gesture hint)
            AnimatedVisibility(
                visible = showChrome,
                enter = fadeIn(tween(180)),
                exit = fadeOut(tween(180)),
                modifier = Modifier.align(Alignment.BottomCenter)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    Color.Transparent,
                                    Color.Black.copy(alpha = 0.72f)
                                )
                            )
                        )
                        .navigationBarsPadding()
                        .padding(horizontal = 20.dp, vertical = 16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (previewUrls.size > 1) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            repeat(previewUrls.size) { index ->
                                val isSelected = pagerState.currentPage == index
                                val indicatorWidth by animateDpAsState(
                                    targetValue = if (isSelected) 20.dp else 7.dp,
                                    animationSpec = spring(
                                        dampingRatio = Spring.DampingRatioNoBouncy,
                                        stiffness = Spring.StiffnessMediumLow
                                    ),
                                    label = "PreviewDotWidth"
                                )
                                Box(
                                    modifier = Modifier
                                        .height(7.dp)
                                        .width(indicatorWidth)
                                        .clip(CircleShape)
                                        .background(
                                            if (isSelected) Color.White
                                            else Color.White.copy(alpha = 0.36f)
                                        )
                                        .clickable {
                                            scope.launch {
                                                pagerState.animateScrollToPage(index)
                                            }
                                        }
                                )
                            }
                        }
                    }

                    Text(
                        text = if (isCurrentPageZoomed) "Drag to pan • Double-tap to reset"
                        else "Pinch or double-tap to zoom",
                        fontFamily = InterFamily,
                        fontSize = 11.5.sp,
                        color = Color.White.copy(alpha = 0.64f)
                    )
                }
            }
        }
    }
}

@Composable
private fun ZoomablePreviewPage(
    imageUrl: String,
    pageNumber: Int,
    totalPages: Int,
    bookTitle: String,
    isSettledCurrent: Boolean,
    accentColor: Color,
    onSingleTap: () -> Unit,
    onZoomStateChanged: (Boolean) -> Unit
) {
    val context = LocalContext.current
    var scale by remember { mutableFloatStateOf(1f) }
    var offsetX by remember { mutableFloatStateOf(0f) }
    var offsetY by remember { mutableFloatStateOf(0f) }
    var containerSize by remember { mutableStateOf(IntSize.Zero) }

    val animatedScale by animateFloatAsState(
        targetValue = scale,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "PreviewZoomScale"
    )
    val animatedOffsetX by animateFloatAsState(
        targetValue = offsetX,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "PreviewZoomOffsetX"
    )
    val animatedOffsetY by animateFloatAsState(
        targetValue = offsetY,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "PreviewZoomOffsetY"
    )

    fun clampOffsets(targetScale: Float, x: Float, y: Float): Offset {
        if (targetScale <= 1.01f || containerSize == IntSize.Zero) return Offset.Zero
        val maxX = (containerSize.width * (targetScale - 1f)) / 2f
        val maxY = (containerSize.height * (targetScale - 1f)) / 2f
        return Offset(
            x = x.coerceIn(-maxX, maxX),
            y = y.coerceIn(-maxY, maxY)
        )
    }

    LaunchedEffect(isSettledCurrent) {
        if (!isSettledCurrent) {
            scale = 1f
            offsetX = 0f
            offsetY = 0f
        }
    }

    LaunchedEffect(scale) {
        onZoomStateChanged(scale > 1.05f)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .onSizeChanged { containerSize = it }
            .pointerInput(Unit) {
                detectTapGestures(
                    onTap = { onSingleTap() },
                    onDoubleTap = { tapOffset ->
                        if (scale > 1.1f) {
                            scale = 1f
                            offsetX = 0f
                            offsetY = 0f
                        } else {
                            val target = 2.5f
                            val centerX = containerSize.width / 2f
                            val centerY = containerSize.height / 2f
                            val rawX = (centerX - tapOffset.x) * (target - 1f)
                            val rawY = (centerY - tapOffset.y) * (target - 1f)
                            val clamped = clampOffsets(target, rawX, rawY)
                            scale = target
                            offsetX = clamped.x
                            offsetY = clamped.y
                        }
                    }
                )
            }
            .pointerInput(Unit) {
                // Consume drags only while pinching (>= 2 fingers) or zoomed in, so 1x swipes pass to HorizontalPager
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    do {
                        val event = awaitPointerEvent()
                        val pressedCount = event.changes.count { it.pressed }
                        val shouldTransform = pressedCount >= 2 || scale > 1.05f
                        if (shouldTransform) {
                            val zoomChange = event.calculateZoom()
                            val panChange = event.calculatePan()
                            val newScale = (scale * zoomChange).coerceIn(1f, 4f)
                            val clamped = clampOffsets(
                                targetScale = newScale,
                                x = offsetX + panChange.x,
                                y = offsetY + panChange.y
                            )
                            scale = newScale
                            offsetX = clamped.x
                            offsetY = clamped.y

                            event.changes.forEach { change ->
                                if (change.positionChanged()) {
                                    change.consume()
                                }
                            }
                        }
                    } while (event.changes.any { it.pressed })

                    if (scale < 1.03f) {
                        scale = 1f
                        offsetX = 0f
                        offsetY = 0f
                    }
                }
            }
            .semantics {
                contentDescription = "Full-screen preview page $pageNumber of $totalPages for $bookTitle"
            },
        contentAlignment = Alignment.Center
    ) {
        SubcomposeAsyncImage(
            model = ImageRequest.Builder(context)
                .data(imageUrl)
                .crossfade(200)
                .build(),
            contentDescription = "Preview page $pageNumber of $totalPages",
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 8.dp, vertical = 24.dp)
                .graphicsLayer {
                    scaleX = animatedScale
                    scaleY = animatedScale
                    translationX = animatedOffsetX
                    translationY = animatedOffsetY
                },
            loading = {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(
                        color = accentColor,
                        strokeWidth = 2.5.dp,
                        modifier = Modifier.size(32.dp)
                    )
                }
            },
            error = {
                Column(
                    modifier = Modifier.padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = FluentIcons.DocumentPageNumber24Regular,
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.6f),
                        modifier = Modifier.size(36.dp)
                    )
                    Text(
                        text = "Could not load preview page $pageNumber",
                        fontFamily = InterFamily,
                        fontSize = 13.5.sp,
                        color = Color.White.copy(alpha = 0.72f)
                    )
                }
            }
        )
    }
}
