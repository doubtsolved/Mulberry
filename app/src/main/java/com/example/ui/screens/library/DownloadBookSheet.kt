package com.example.ui.screens.library

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.SheetState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.data.model.BookEntity
import com.example.data.model.previewUrls
import com.example.ui.components.FluentIcons
import com.example.ui.components.LiquidGlassButton
import com.example.ui.components.LiquidGlassCard
import com.example.ui.components.LiquidGlassDragHandle
import com.example.ui.components.LiquidGlassModalBottomSheet
import com.example.ui.components.LiquidGlassOutlinedButton
import com.example.ui.components.LiquidGlassPreset
import com.example.ui.components.liquidGlass
import com.example.ui.components.liquidGlassPress
import com.example.ui.theme.InterFamily
import com.example.ui.theme.LocalMulberryColors
import com.example.ui.theme.PoppinsFamily
import com.example.util.DownloadProgressState
import java.util.Locale

private enum class SheetDownloadPhase {
    READY,
    DOWNLOADING,
    COMPLETE
}

/**
 * Gallery-style Liquid Glass Download Bottom Sheet for Mulberry Shelf.
 *
 * - Deep frosted scrim separates sheet copy from background shelf cards.
 * - Centered hero cover (162×218 dp on phones; left column on tablets/landscape)
 *   with realistic spine crease shadow and theme-matched ambient glow.
 * - Top-right normal-contrast frosted Share button launching native Android share sheet.
 * - Fixed-height bottom action area guarantees zero layout shift across
 *   Initial, Downloading, and Complete states.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MulberryDownloadBottomSheet(
    book: BookEntity,
    sheetState: SheetState,
    downloadState: DownloadProgressState,
    onDownloadClick: () -> Unit,
    onCancelDownloadClick: () -> Unit,
    onOpenBookClick: () -> Unit,
    onViewOnDeskClick: () -> Unit,
    onRemoveDownloadConfirmed: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val colors = LocalMulberryColors.current
    val deepFrostedScrim = Color.Black.copy(alpha = if (colors.isDark) 0.62f else 0.42f)

    val shareBook: () -> Unit = {
        val shareBookId = book.slug.ifBlank { book.id.toString() }
        val encodedId = Uri.encode(shareBookId)
        val shareUrl = "http://doubtsolved.eu.org/book/?id=$encodedId"
        val profYear = listOf(book.prof.trim(), book.year.trim())
            .filter { it.isNotEmpty() }
            .distinct()
            .joinToString(" • ")
        val metadataLine = listOf(profYear, book.subject.trim())
            .filter { it.isNotEmpty() }
            .joinToString(" | ")
        val shareText = buildString {
            append(book.title.trim())
            if (metadataLine.isNotEmpty()) {
                append('\n')
                append(metadataLine)
            }
            append("\n\n")
            append(shareUrl)
        }
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, book.title)
            putExtra(Intent.EXTRA_TEXT, shareText)
        }
        val chooserIntent = Intent.createChooser(sendIntent, book.title)
        runCatching {
            context.startActivity(chooserIntent)
        }.onFailure {
            Toast.makeText(
                context,
                context.getString(com.example.R.string.share_book_error),
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    LiquidGlassModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        scrimColor = deepFrostedScrim,
        dragHandle = {
            // Compact drag handle centered with top-right frosted Share button slot
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
            ) {
                LiquidGlassDragHandle(
                    modifier = Modifier.align(Alignment.TopCenter)
                )

                // Top-right frosted Share button launching native system share chooser
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = 6.dp)
                        .size(48.dp)
                        .liquidGlassPress(onClick = shareBook)
                        .liquidGlass(
                            preset = LiquidGlassPreset.SECONDARY,
                            shape = CircleShape
                        )
                        .testTag("btn_share_book_sheet"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = FluentIcons.Share24Regular,
                        contentDescription = "Share book",
                        tint = colors.textPrimary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    ) {
        DownloadBookSheetBody(
            book = book,
            downloadState = downloadState,
            onDownloadClick = onDownloadClick,
            onCancelDownloadClick = onCancelDownloadClick,
            onOpenBookClick = onOpenBookClick,
            onViewOnDeskClick = onViewOnDeskClick,
            onRemoveDownloadConfirmed = onRemoveDownloadConfirmed
        )
    }
}

@Composable
private fun DownloadBookSheetBody(
    book: BookEntity,
    downloadState: DownloadProgressState,
    onDownloadClick: () -> Unit,
    onCancelDownloadClick: () -> Unit,
    onOpenBookClick: () -> Unit,
    onViewOnDeskClick: () -> Unit,
    onRemoveDownloadConfirmed: () -> Unit
) {
    val colors = LocalMulberryColors.current
    var showOverflowMenu by remember { mutableStateOf(false) }
    var showRemoveConfirmDialog by remember { mutableStateOf(false) }
    var showBookInfoDialog by remember { mutableStateOf(false) }
    var activePreviewIndex by remember(book.slug, book.id) { mutableStateOf<Int?>(null) }

    val downloadingInfo = downloadState as? DownloadProgressState.Downloading
    val isThisDownloading = downloadingInfo != null &&
        (downloadingInfo.bookSlug == book.slug || downloadingInfo.bookSlug == "book_${book.id}")

    val phase = when {
        isThisDownloading -> SheetDownloadPhase.DOWNLOADING
        book.isDownloaded -> SheetDownloadPhase.COMPLETE
        else -> SheetDownloadPhase.READY
    }

    val allTags = remember(book.tagsCsv) {
        book.tagsCsv
            .split(",")
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
    }
    val previewUrls = remember(book.previewUrlsCsv) { book.previewUrls }

    val pageSpec = if (book.pageCount > 1) "${book.pageCount}p" else "PDF"
    val sizeSpec = remember(book.sizeMb, book.fileSizeBytes) {
        when {
            book.sizeMb > 0.0 -> "${formatOneDecimal(book.sizeMb)} MB"
            book.fileSizeBytes > 0L -> "${formatOneDecimal(book.fileSizeBytes / (1024.0 * 1024.0))} MB"
            else -> "Catalog"
        }
    }
    val yearSpec = remember(book.prof, book.year) {
        formatShortAcademicYear(book.prof.ifBlank { book.year })
    }
    val editionSpec = remember(book.edition) {
        formatShortEdition(book.edition)
    }

    val authorLine = book.author.ifBlank { "Medical Faculty" }
    val uploaderLine = "Uploaded by ${book.uploader.ifBlank { "Mulberry" }}"

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(bottom = 18.dp)
    ) {
        val isWide = maxWidth >= 600.dp

        if (isWide) {
            // Tablet & landscape: Balanced two-column layout with cover left, metadata & actions right
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 760.dp)
                    .align(Alignment.Center)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 24.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(26.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                HeroBookCover(
                    coverUrl = book.coverUrl,
                    title = book.title,
                    isDownloaded = book.isDownloaded,
                    width = 168.dp,
                    height = 226.dp
                )

                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.Start
                ) {
                    Text(
                        text = book.title,
                        fontFamily = PoppinsFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 20.sp,
                        lineHeight = 26.sp,
                        color = colors.textPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Start
                    )

                    Spacer(modifier = Modifier.height(4.dp))

                    Text(
                        text = authorLine,
                        fontFamily = InterFamily,
                        fontWeight = FontWeight.Medium,
                        fontSize = 14.sp,
                        color = colors.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Start
                    )

                    Spacer(modifier = Modifier.height(14.dp))

                    CompactMetadataStrip(
                        pageSpec = pageSpec,
                        sizeSpec = sizeSpec,
                        yearSpec = yearSpec,
                        editionSpec = editionSpec,
                        uploaderLine = uploaderLine
                    )

                    if (allTags.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(12.dp))
                        ScrollableTagRow(
                            tags = allTags,
                            centerItems = false
                        )
                    }

                    if (previewUrls.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(16.dp))
                        BookPreviewStrip(
                            previewUrls = previewUrls,
                            bookTitle = book.title,
                            isWide = true,
                            onPreviewClick = { index -> activePreviewIndex = index }
                        )
                    }

                    Spacer(modifier = Modifier.height(18.dp))

                    SheetBottomActionArea(
                        phase = phase,
                        book = book,
                        downloadingInfo = downloadingInfo,
                        statsAlign = TextAlign.Start,
                        showOverflowMenu = showOverflowMenu,
                        onToggleOverflow = { showOverflowMenu = it },
                        onDownloadClick = onDownloadClick,
                        onCancelDownloadClick = onCancelDownloadClick,
                        onOpenBookClick = onOpenBookClick,
                        onViewOnDeskClick = {
                            showOverflowMenu = false
                            onViewOnDeskClick()
                        },
                        onShowBookInfoClick = {
                            showOverflowMenu = false
                            showBookInfoDialog = true
                        },
                        onRequestRemoveClick = {
                            showOverflowMenu = false
                            showRemoveConfirmDialog = true
                        }
                    )
                }
            }
        } else {
            // Phone portrait: Centered gallery-style hero layout matching wireframe
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 22.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                HeroBookCover(
                    coverUrl = book.coverUrl,
                    title = book.title,
                    isDownloaded = book.isDownloaded,
                    width = 162.dp,
                    height = 218.dp
                )

                Spacer(modifier = Modifier.height(18.dp))

                Text(
                    text = book.title,
                    fontFamily = PoppinsFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 19.sp,
                    lineHeight = 25.sp,
                    color = colors.textPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 6.dp)
                )

                Spacer(modifier = Modifier.height(4.dp))

                Text(
                    text = authorLine,
                    fontFamily = InterFamily,
                    fontWeight = FontWeight.Medium,
                    fontSize = 13.5.sp,
                    color = colors.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(14.dp))

                CompactMetadataStrip(
                    pageSpec = pageSpec,
                    sizeSpec = sizeSpec,
                    yearSpec = yearSpec,
                    editionSpec = editionSpec,
                    uploaderLine = uploaderLine
                )

                if (allTags.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(12.dp))
                    ScrollableTagRow(
                        tags = allTags,
                        centerItems = true
                    )
                }

                if (previewUrls.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(16.dp))
                    BookPreviewStrip(
                        previewUrls = previewUrls,
                        bookTitle = book.title,
                        isWide = false,
                        onPreviewClick = { index -> activePreviewIndex = index }
                    )
                }

                Spacer(modifier = Modifier.height(18.dp))

                SheetBottomActionArea(
                    phase = phase,
                    book = book,
                    downloadingInfo = downloadingInfo,
                    statsAlign = TextAlign.Center,
                    showOverflowMenu = showOverflowMenu,
                    onToggleOverflow = { showOverflowMenu = it },
                    onDownloadClick = onDownloadClick,
                    onCancelDownloadClick = onCancelDownloadClick,
                    onOpenBookClick = onOpenBookClick,
                    onViewOnDeskClick = {
                        showOverflowMenu = false
                        onViewOnDeskClick()
                    },
                    onShowBookInfoClick = {
                        showOverflowMenu = false
                        showBookInfoDialog = true
                    },
                    onRequestRemoveClick = {
                        showOverflowMenu = false
                        showRemoveConfirmDialog = true
                    }
                )
            }
        }
    }

    // Full-screen pinch-to-zoom gallery when user taps a preview page
    val selectedPreviewIdx = activePreviewIndex
    if (selectedPreviewIdx != null && previewUrls.isNotEmpty()) {
        BookPreviewGalleryDialog(
            previewUrls = previewUrls,
            initialIndex = selectedPreviewIdx,
            bookTitle = book.title,
            onDismiss = { activePreviewIndex = null }
        )
    }

    // Confirmation dialog before removing downloaded offline copy
    if (showRemoveConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showRemoveConfirmDialog = false },
            containerColor = colors.surface,
            shape = RoundedCornerShape(22.dp),
            title = {
                Text(
                    text = "Remove Download?",
                    fontFamily = PoppinsFamily,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.textPrimary
                )
            },
            text = {
                Text(
                    text = "Remove \"${book.title}\" from offline storage on this device? You can download it again anytime from Mulberry Shelf.",
                    fontFamily = InterFamily,
                    fontSize = 13.5.sp,
                    color = colors.textSecondary
                )
            },
            confirmButton = {
                LiquidGlassButton(
                    onClick = {
                        showRemoveConfirmDialog = false
                        onRemoveDownloadConfirmed()
                    },
                    shape = RoundedCornerShape(14.dp),
                    tintOverride = colors.accentDanger.copy(alpha = 0.88f),
                    contentColor = Color.White,
                    modifier = Modifier.testTag("btn_confirm_remove_download")
                ) {
                    Text(
                        text = "Remove",
                        fontFamily = PoppinsFamily,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White
                    )
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showRemoveConfirmDialog = false },
                    modifier = Modifier.testTag("btn_cancel_remove_download")
                ) {
                    Text(
                        text = "Cancel",
                        fontFamily = InterFamily,
                        color = colors.textSecondary
                    )
                }
            }
        )
    }

    // Local Book Info dialog
    if (showBookInfoDialog) {
        AlertDialog(
            onDismissRequest = { showBookInfoDialog = false },
            containerColor = colors.surface,
            shape = RoundedCornerShape(22.dp),
            title = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = FluentIcons.Info24Regular,
                        contentDescription = null,
                        tint = colors.primary,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = "Book Info",
                        fontFamily = PoppinsFamily,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.textPrimary
                    )
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    InfoRow("Title", book.title)
                    InfoRow("Author", authorLine)
                    if (book.edition.isNotBlank()) InfoRow("Edition", book.edition)
                    if (book.subject.isNotBlank()) InfoRow("Subject", book.subject)
                    if (book.prof.isNotBlank()) InfoRow("Year", book.prof)
                    if (book.type.isNotBlank()) InfoRow("Category", book.type)
                    InfoRow("Pages", if (book.pageCount > 1) "${book.pageCount} pages" else "PDF")
                    InfoRow("Size", sizeSpec)
                    InfoRow("Uploader", book.uploader.ifBlank { "Mulberry" })
                    InfoRow("Offline", if (book.isDownloaded) "Saved on device" else "Not downloaded")
                }
            },
            confirmButton = {
                LiquidGlassButton(
                    onClick = { showBookInfoDialog = false },
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text(
                        text = "Close",
                        fontFamily = PoppinsFamily,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.onPrimary
                    )
                }
            }
        )
    }
}

@Composable
private fun HeroBookCover(
    coverUrl: String,
    title: String,
    isDownloaded: Boolean,
    width: Dp,
    height: Dp
) {
    val colors = LocalMulberryColors.current
    val context = LocalContext.current
    val coverShape = RoundedCornerShape(16.dp)
    val glowColor = colors.primary.copy(alpha = if (colors.isDark) 0.30f else 0.18f)

    Box(
        modifier = Modifier
            .drawBehind {
                // Soft theme-matched ambient glow centered behind the hero cover
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(glowColor, Color.Transparent),
                        center = Offset(size.width / 2f, size.height / 2f),
                        radius = size.maxDimension * 0.78f
                    ),
                    radius = size.maxDimension * 0.78f,
                    center = Offset(size.width / 2f, size.height / 2f)
                )
            }
            .padding(vertical = 4.dp),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .width(width)
                .height(height)
                .shadow(
                    elevation = if (colors.isDark) 20.dp else 14.dp,
                    shape = coverShape,
                    ambientColor = colors.primary.copy(alpha = 0.4f),
                    spotColor = Color.Black.copy(alpha = 0.45f)
                )
                .clip(coverShape)
                .background(colors.surfaceCard)
                .border(
                    width = 1.dp,
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            Color.White.copy(alpha = if (colors.isDark) 0.32f else 0.85f),
                            colors.borderSubtle.copy(alpha = 0.35f)
                        )
                    ),
                    shape = coverShape
                )
        ) {
            if (coverUrl.isNotBlank()) {
                AsyncImage(
                    model = ImageRequest.Builder(context)
                        .data(coverUrl)
                        .crossfade(true)
                        .build(),
                    contentDescription = "Cover of $title",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = FluentIcons.Book24Regular,
                        contentDescription = "Cover of $title",
                        tint = colors.textMuted,
                        modifier = Modifier.size(44.dp)
                    )
                }
            }

            // Subtle physical spine crease shadow along left edge
            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .width(16.dp)
                    .fillMaxHeight()
                    .background(
                        Brush.horizontalGradient(
                            colorStops = arrayOf(
                                0.0f to Color.Black.copy(alpha = 0.28f),
                                0.28f to Color.Black.copy(alpha = 0.09f),
                                0.48f to Color.White.copy(alpha = 0.14f),
                                1.0f to Color.Transparent
                            )
                        )
                    )
            )

            // Subtle bottom-right downloaded checkmark badge
            androidx.compose.animation.AnimatedVisibility(
                visible = isDownloaded,
                enter = fadeIn(tween(220)) + scaleIn(initialScale = 0.7f),
                exit = fadeOut(tween(180)) + scaleOut(targetScale = 0.7f),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(colors.accentSuccess)
                        .border(1.5.dp, Color.White.copy(alpha = 0.9f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = FluentIcons.Checkmark24Regular,
                        contentDescription = "Downloaded",
                        tint = Color.White,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun CompactMetadataStrip(
    pageSpec: String,
    sizeSpec: String,
    yearSpec: String,
    editionSpec: String? = null,
    uploaderLine: String,
    modifier: Modifier = Modifier
) {
    val colors = LocalMulberryColors.current
    val dividerColor = colors.borderSubtle.copy(alpha = if (colors.isDark) 0.55f else 0.72f)
    val hasEdition = !editionSpec.isNullOrBlank()
    val specFontSize = if (hasEdition) 12.sp else 12.5.sp
    LiquidGlassCard(
        shape = RoundedCornerShape(16.dp),
        preset = LiquidGlassPreset.SECONDARY,
        modifier = modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Row 1: pages | size | year | edition (edition omitted cleanly when blank)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(38.dp)
                    .padding(horizontal = if (hasEdition) 8.dp else 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = pageSpec,
                    fontFamily = InterFamily,
                    fontWeight = FontWeight.Medium,
                    fontSize = specFontSize,
                    color = colors.textPrimary,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(0.95f)
                )
                Box(
                    modifier = Modifier
                        .width(0.75.dp)
                        .height(16.dp)
                        .background(dividerColor)
                )
                Text(
                    text = sizeSpec,
                    fontFamily = InterFamily,
                    fontWeight = FontWeight.Medium,
                    fontSize = specFontSize,
                    color = colors.textPrimary,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1.2f)
                )
                Box(
                    modifier = Modifier
                        .width(0.75.dp)
                        .height(16.dp)
                        .background(dividerColor)
                )
                Text(
                    text = yearSpec,
                    fontFamily = InterFamily,
                    fontWeight = FontWeight.Medium,
                    fontSize = specFontSize,
                    color = colors.textPrimary,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (hasEdition) {
                    Box(
                        modifier = Modifier
                            .width(0.75.dp)
                            .height(16.dp)
                            .background(dividerColor)
                    )
                    Text(
                        text = editionSpec.orEmpty(),
                        fontFamily = InterFamily,
                        fontWeight = FontWeight.Medium,
                        fontSize = specFontSize,
                        color = colors.textPrimary,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // Subtle horizontal hairline separating specs from uploader credit
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp)
                    .height(0.75.dp)
                    .background(dividerColor)
            )

            // Row 2: uploader credit (always shown even when downloaded)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(32.dp)
                    .padding(horizontal = 14.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = uploaderLine,
                    fontFamily = InterFamily,
                    fontWeight = FontWeight.Normal,
                    fontSize = 12.sp,
                    color = colors.textSecondary.copy(alpha = 0.86f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

@Composable
private fun ScrollableTagRow(
    tags: List<String>,
    centerItems: Boolean
) {
    val colors = LocalMulberryColors.current
    LazyRow(
        horizontalArrangement = if (centerItems) {
            Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)
        } else {
            Arrangement.spacedBy(8.dp, Alignment.Start)
        },
        contentPadding = PaddingValues(horizontal = 2.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        items(items = tags, key = { it }) { tag ->
            Box(
                modifier = Modifier
                    .liquidGlass(
                        preset = LiquidGlassPreset.CHIP,
                        shape = RoundedCornerShape(100.dp)
                    )
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = tag,
                    fontFamily = InterFamily,
                    fontWeight = FontWeight.Medium,
                    fontSize = 11.5.sp,
                    color = colors.textSecondary,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun SheetBottomActionArea(
    phase: SheetDownloadPhase,
    book: BookEntity,
    downloadingInfo: DownloadProgressState.Downloading?,
    statsAlign: TextAlign,
    showOverflowMenu: Boolean,
    onToggleOverflow: (Boolean) -> Unit,
    onDownloadClick: () -> Unit,
    onCancelDownloadClick: () -> Unit,
    onOpenBookClick: () -> Unit,
    onViewOnDeskClick: () -> Unit,
    onShowBookInfoClick: () -> Unit,
    onRequestRemoveClick: () -> Unit
) {
    val colors = LocalMulberryColors.current
    val downloadPercent = (downloadingInfo?.progressPercent ?: 0).coerceIn(0, 100)
    val animatedProgress by animateFloatAsState(
        targetValue = (downloadPercent / 100f).coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 180),
        label = "sheet_download_progress_fill"
    )

    val dividerColor = colors.borderSubtle.copy(alpha = if (colors.isDark) 0.55f else 0.72f)

    // Reserved fixed height keeps hero cover and metadata rock-steady across all 3 states,
    // while keeping READY and COMPLETE buttons anchored at the bottom for consistent thumb reach.
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(80.dp),
        contentAlignment = Alignment.BottomCenter
    ) {
        Crossfade(
            targetState = phase,
            animationSpec = tween(220),
            label = "SheetPrimaryActionCrossfade"
        ) { currentPhase ->
            when (currentPhase) {
                SheetDownloadPhase.READY -> {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.BottomCenter
                    ) {
                        LiquidGlassButton(
                            onClick = onDownloadClick,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                                .testTag("btn_download_book_sheet")
                        ) {
                            Icon(
                                imageVector = FluentIcons.ArrowDownload24Regular,
                                contentDescription = null,
                                tint = colors.onPrimary,
                                modifier = Modifier.size(19.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Download to Shelf",
                                fontFamily = PoppinsFamily,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 15.sp,
                                color = colors.onPrimary
                            )
                        }
                    }
                }

                SheetDownloadPhase.DOWNLOADING -> {
                    LiquidGlassCard(
                        shape = RoundedCornerShape(16.dp),
                        preset = LiquidGlassPreset.ACTIVE_PILL,
                        modifier = Modifier.fillMaxSize()
                    ) {
                        Column(modifier = Modifier.fillMaxSize()) {
                            // Top row: status, percentage, animated progress bar, and cancel button
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f)
                                    .padding(start = 16.dp, end = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "Downloading...",
                                            fontFamily = InterFamily,
                                            fontWeight = FontWeight.Medium,
                                            fontSize = 12.5.sp,
                                            color = colors.textPrimary,
                                            maxLines = 1
                                        )
                                        Text(
                                            text = "$downloadPercent%",
                                            fontFamily = PoppinsFamily,
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 12.5.sp,
                                            color = colors.primary,
                                            maxLines = 1
                                        )
                                    }

                                    LinearProgressIndicator(
                                        progress = { animatedProgress },
                                        color = colors.primary,
                                        trackColor = colors.borderSubtle.copy(alpha = 0.65f),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(6.dp)
                                            .clip(CircleShape)
                                    )
                                }

                                IconButton(
                                    onClick = onCancelDownloadClick,
                                    modifier = Modifier
                                        .size(48.dp)
                                        .testTag("btn_cancel_download_sheet")
                                ) {
                                    Icon(
                                        imageVector = FluentIcons.Dismiss24Regular,
                                        contentDescription = "Cancel download",
                                        tint = colors.textSecondary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }

                            // Subtle horizontal hairline matching the two-row metadata card above
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp)
                                    .height(0.75.dp)
                                    .background(dividerColor)
                            )

                            // Bottom row inside card: live bytes transferred & ETA
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(28.dp)
                                    .padding(horizontal = 16.dp),
                                contentAlignment = if (statsAlign == TextAlign.Center) Alignment.Center else Alignment.CenterStart
                            ) {
                                val statsText = downloadingInfo?.let {
                                    buildTransferStatsLine(it, book.sizeMb)
                                }.orEmpty()
                                Text(
                                    text = statsText.ifEmpty { "Connecting..." },
                                    fontFamily = InterFamily,
                                    fontSize = 11.5.sp,
                                    color = colors.textSecondary.copy(alpha = 0.86f),
                                    maxLines = 1,
                                    textAlign = statsAlign
                                )
                            }
                        }
                    }
                }

                SheetDownloadPhase.COMPLETE -> {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.BottomCenter
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            LiquidGlassButton(
                                onClick = onOpenBookClick,
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .testTag("btn_read_book_sheet")
                            ) {
                                Icon(
                                    imageVector = FluentIcons.BookOpen24Regular,
                                    contentDescription = null,
                                    tint = colors.onPrimary,
                                    modifier = Modifier.size(19.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Open Book",
                                    fontFamily = PoppinsFamily,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 15.sp,
                                    color = colors.onPrimary
                                )
                            }

                            Box {
                                LiquidGlassOutlinedButton(
                                    onClick = { onToggleOverflow(true) },
                                    shape = RoundedCornerShape(16.dp),
                                    contentPadding = PaddingValues(0.dp),
                                    modifier = Modifier
                                        .size(52.dp)
                                        .testTag("btn_book_overflow_sheet")
                                ) {
                                    Icon(
                                        imageVector = FluentIcons.MoreVertical24Regular,
                                        contentDescription = "More options",
                                        tint = colors.textPrimary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }

                                LiquidGlassOverflowPopover(
                                    expanded = showOverflowMenu,
                                    onDismissRequest = { onToggleOverflow(false) },
                                    onViewOnDeskClick = onViewOnDeskClick,
                                    onShowBookInfoClick = onShowBookInfoClick,
                                    onRequestRemoveClick = onRequestRemoveClick
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LiquidGlassOverflowPopover(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    onViewOnDeskClick: () -> Unit,
    onShowBookInfoClick: () -> Unit,
    onRequestRemoveClick: () -> Unit
) {
    if (!expanded) return

    val colors = LocalMulberryColors.current
    val gapPx = with(LocalDensity.current) { 10.dp.roundToPx() }
    val menuShape = RoundedCornerShape(20.dp)

    val positionProvider = remember(gapPx) {
        object : PopupPositionProvider {
            override fun calculatePosition(
                anchorBounds: IntRect,
                windowSize: IntSize,
                layoutDirection: LayoutDirection,
                popupContentSize: IntSize
            ): IntOffset {
                val x = (anchorBounds.right - popupContentSize.width)
                    .coerceIn(0, (windowSize.width - popupContentSize.width).coerceAtLeast(0))
                val aboveY = anchorBounds.top - popupContentSize.height - gapPx
                val y = if (aboveY >= 0) aboveY else (anchorBounds.bottom + gapPx)
                return IntOffset(x, y)
            }
        }
    }

    val frostedFill = Brush.verticalGradient(
        colors = listOf(
            colors.surface.copy(alpha = if (colors.isDark) 0.84f else 0.90f),
            colors.surfaceCard.copy(alpha = if (colors.isDark) 0.90f else 0.95f)
        )
    )
    val ambientGlow = Brush.radialGradient(
        colors = listOf(
            colors.primary.copy(alpha = if (colors.isDark) 0.16f else 0.09f),
            Color.Transparent
        )
    )
    val specularTopSheen = Brush.verticalGradient(
        colors = listOf(
            Color.White.copy(alpha = if (colors.isDark) 0.14f else 0.52f),
            Color.White.copy(alpha = if (colors.isDark) 0.02f else 0.08f),
            Color.Transparent
        )
    )
    val rimStroke = Brush.verticalGradient(
        colors = listOf(
            if (colors.isDark) Color.White.copy(alpha = 0.34f) else Color.White.copy(alpha = 0.92f),
            colors.primary.copy(alpha = if (colors.isDark) 0.22f else 0.14f),
            colors.borderSubtle.copy(alpha = if (colors.isDark) 0.30f else 0.42f)
        )
    )

    val visibleState = remember {
        androidx.compose.animation.core.MutableTransitionState(false).apply {
            targetState = true
        }
    }

    Popup(
        popupPositionProvider = positionProvider,
        onDismissRequest = onDismissRequest,
        properties = PopupProperties(focusable = true)
    ) {
        AnimatedVisibility(
            visibleState = visibleState,
            enter = fadeIn(tween(170)) + scaleIn(
                initialScale = 0.88f,
                transformOrigin = TransformOrigin(0.92f, 1f),
                animationSpec = tween(190)
            ),
            exit = fadeOut(tween(120)) + scaleOut(
                targetScale = 0.92f,
                transformOrigin = TransformOrigin(0.92f, 1f),
                animationSpec = tween(120)
            )
        ) {
            Box(
                modifier = Modifier
                    .width(216.dp)
                    .shadow(
                        elevation = if (colors.isDark) 20.dp else 14.dp,
                        shape = menuShape,
                        ambientColor = colors.primary.copy(alpha = 0.24f),
                        spotColor = Color.Black.copy(alpha = if (colors.isDark) 0.55f else 0.25f)
                    )
                    .clip(menuShape)
                    .background(frostedFill)
                    .background(ambientGlow)
                    .background(specularTopSheen)
                    .border(width = 1.dp, brush = rimStroke, shape = menuShape)
                    .padding(6.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    GlassPopoverMenuItem(
                        icon = FluentIcons.Book24Regular,
                        label = "View on Desk",
                        iconTint = colors.primary,
                        textColor = colors.textPrimary,
                        onClick = onViewOnDeskClick,
                        testTag = "menu_view_on_desk"
                    )
                    GlassPopoverMenuItem(
                        icon = FluentIcons.Info24Regular,
                        label = "Book info",
                        iconTint = colors.textPrimary,
                        textColor = colors.textPrimary,
                        onClick = onShowBookInfoClick,
                        testTag = "menu_book_info"
                    )
                    HorizontalDivider(
                        color = colors.borderSubtle.copy(alpha = if (colors.isDark) 0.45f else 0.65f),
                        thickness = 0.75.dp,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                    GlassPopoverMenuItem(
                        icon = FluentIcons.Delete24Regular,
                        label = "Remove download",
                        iconTint = colors.accentDanger,
                        textColor = colors.accentDanger,
                        onClick = onRequestRemoveClick,
                        testTag = "menu_remove_download"
                    )
                }
            }
        }
    }
}

@Composable
private fun GlassPopoverMenuItem(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    iconTint: Color,
    textColor: Color,
    onClick: () -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .clip(RoundedCornerShape(14.dp))
            .liquidGlassPress(pressedScale = 0.96f, onClick = onClick)
            .padding(horizontal = 12.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = iconTint,
            modifier = Modifier.size(18.dp)
        )
        Text(
            text = label,
            fontFamily = InterFamily,
            fontWeight = FontWeight.Medium,
            fontSize = 13.5.sp,
            color = textColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    val colors = LocalMulberryColors.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top
    ) {
        Text(
            text = label,
            fontFamily = InterFamily,
            fontWeight = FontWeight.Medium,
            fontSize = 12.5.sp,
            color = colors.textMuted,
            modifier = Modifier.width(82.dp)
        )
        Text(
            text = value,
            fontFamily = InterFamily,
            fontSize = 12.5.sp,
            color = colors.textPrimary,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(1f)
        )
    }
}

private fun formatOneDecimal(value: Double): String {
    return String.format(Locale.US, "%.1f", value)
}

private fun formatShortAcademicYear(raw: String): String {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return "MBBS"
    val lower = trimmed.lowercase(Locale.US)
    return when {
        lower.contains("1st") || lower.contains("first") -> "1st Yr"
        lower.contains("2nd") || lower.contains("second") -> "2nd Yr"
        lower.contains("3rd") || lower.contains("third") -> "3rd Yr"
        lower.contains("4th") || lower.contains("final") || lower.contains("fourth") -> "Final Yr"
        lower.length <= 8 -> trimmed
        else -> trimmed.take(8)
    }
}

private fun formatShortEdition(raw: String): String? {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return null
    val ordinalMap = listOf(
        "twentieth" to "20th", "nineteenth" to "19th", "eighteenth" to "18th",
        "seventeenth" to "17th", "sixteenth" to "16th", "fifteenth" to "15th",
        "fourteenth" to "14th", "thirteenth" to "13th", "twelfth" to "12th",
        "eleventh" to "11th", "tenth" to "10th", "ninth" to "9th",
        "eighth" to "8th", "seventh" to "7th", "sixth" to "6th",
        "fifth" to "5th", "fourth" to "4th", "third" to "3rd",
        "second" to "2nd", "first" to "1st"
    )
    var normalized = trimmed
    ordinalMap.forEach { (word, short) ->
        normalized = normalized.replace(Regex("\\b$word\\b", RegexOption.IGNORE_CASE), short)
    }
    normalized = normalized
        .replace(Regex("\\bedition\\b", RegexOption.IGNORE_CASE), "Ed")
        .replace(Regex("\\bed\\.?\\b", RegexOption.IGNORE_CASE), "Ed")
        .replace(Regex("\\s+"), " ")
        .trim()
    return if (normalized.isEmpty()) null else normalized
}

private fun buildTransferStatsLine(
    state: DownloadProgressState.Downloading,
    fallbackSizeMb: Double
): String {
    val readMb = state.bytesRead / (1024.0 * 1024.0)
    val totalMb = when {
        state.totalBytes > 0L -> state.totalBytes / (1024.0 * 1024.0)
        fallbackSizeMb > 0.0 -> fallbackSizeMb
        else -> 0.0
    }
    val sizePart = if (totalMb > 0.0) {
        "${formatOneDecimal(readMb)} MB / ${formatOneDecimal(totalMb)} MB"
    } else if (state.bytesRead > 0L) {
        "${formatOneDecimal(readMb)} MB"
    } else {
        "Connecting..."
    }
    val etaPart = when {
        state.etaSeconds in 1..59 -> "~${state.etaSeconds}s left"
        state.etaSeconds >= 60 -> {
            val mins = (state.etaSeconds + 30) / 60
            "~${mins}m left"
        }
        else -> ""
    }
    return if (etaPart.isNotEmpty()) "$sizePart  •  $etaPart" else sizePart
}
