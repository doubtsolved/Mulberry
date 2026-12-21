package com.example.ui.components

import android.os.Build
import android.view.WindowManager
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalBottomSheetDefaults
import androidx.compose.material3.ModalBottomSheetProperties
import androidx.compose.material3.SheetState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogWindowProvider
import com.example.ui.theme.LocalMulberryColors
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop

/**
 * Refined translucent pill drag handle aligned with Mulberry's Liquid Glass sheets.
 */
@Composable
fun LiquidGlassDragHandle(
    modifier: Modifier = Modifier
) {
    val colors = LocalMulberryColors.current
    val handleColor = if (colors.isDark) {
        Color.White.copy(alpha = 0.28f)
    } else {
        colors.textPrimary.copy(alpha = 0.18f)
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 12.dp, bottom = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .width(38.dp)
                .height(4.dp)
                .clip(CircleShape)
                .background(handleColor)
        )
    }
}

/**
 * System-wide translucent frosted Liquid Glass ModalBottomSheet wrapper.
 *
 * Architecture:
 * - Applies true hardware cross-window blur behind the dialog sheet on Android 12+ (API 31+)
 *   via DialogWindowProvider + FLAG_BLUR_BEHIND for genuine translucent glass over dimmed content.
 * - Renders a calibrated translucent frosted glass surface with directional specular rim highlight
 *   tuned across all 6 Mulberry themes for crisp legibility.
 * - Hosts a scoped non-recursive inner LayerBackdrop so nested LiquidGlassCard, buttons, chips,
 *   and controls inside the sheet run real Kyant0/AndroidLiquidGlass drawBackdrop refraction.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LiquidGlassModalBottomSheet(
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    sheetState: SheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    shape: Shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    scrimColor: Color? = null,
    dragHandle: @Composable (() -> Unit)? = { LiquidGlassDragHandle() },
    contentWindowInsets: @Composable () -> WindowInsets = { BottomSheetDefaults.windowInsets },
    properties: ModalBottomSheetProperties = ModalBottomSheetDefaults.properties,
    surfaceAlphaOverride: Float? = null,
    containerTintOverride: Color? = null,
    borderOverlayModifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    val colors = LocalMulberryColors.current
    val resolvedScrim = scrimColor ?: Color.Black.copy(alpha = if (colors.isDark) 0.44f else 0.24f)

    // Translucent frosted glass tint tuned across all 6 themes for unmistakable glass + crisp legibility
    val baseSurface = containerTintOverride ?: colors.surface
    val topAlpha = surfaceAlphaOverride ?: if (colors.isDark) 0.72f else 0.78f
    val bottomAlpha = surfaceAlphaOverride?.let { (it + 0.10f).coerceAtMost(0.92f) }
        ?: if (colors.isDark) 0.84f else 0.90f

    val frostedBrush = Brush.verticalGradient(
        colors = listOf(
            baseSurface.copy(alpha = topAlpha),
            baseSurface.copy(alpha = bottomAlpha)
        )
    )
    val ambientCornerGlow = Brush.radialGradient(
        colors = listOf(
            colors.primary.copy(alpha = if (colors.isDark) 0.16f else 0.10f),
            Color.Transparent
        )
    )
    val specularTopSheen = Brush.verticalGradient(
        colors = listOf(
            Color.White.copy(alpha = if (colors.isDark) 0.13f else 0.44f),
            Color.White.copy(alpha = if (colors.isDark) 0.03f else 0.10f),
            Color.Transparent
        )
    )
    val rimStroke = Brush.verticalGradient(
        colors = listOf(
            if (colors.isDark) Color.White.copy(alpha = 0.34f) else Color.White.copy(alpha = 0.92f),
            colors.primary.copy(alpha = if (colors.isDark) 0.22f else 0.16f),
            colors.borderSubtle.copy(alpha = if (colors.isDark) 0.28f else 0.40f),
            Color.Transparent
        )
    )

    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        modifier = modifier,
        sheetState = sheetState,
        shape = shape,
        containerColor = Color.Transparent,
        contentColor = colors.textPrimary,
        tonalElevation = 0.dp,
        scrimColor = resolvedScrim,
        dragHandle = null,
        contentWindowInsets = contentWindowInsets,
        properties = properties
    ) {
        // Apply true OS hardware blur behind the dialog window on Android 12+ (API 31+)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val view = LocalView.current
            val blurPx = with(LocalDensity.current) { 30.dp.roundToPx() }
            SideEffect {
                val window = (view.parent as? DialogWindowProvider)?.window
                if (window != null) {
                    runCatching {
                        window.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
                        window.attributes = window.attributes.apply {
                            blurBehindRadius = blurPx
                        }
                    }
                }
            }
        }

        val sheetBackdrop = rememberLayerBackdrop()

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(shape)
                .then(
                    if (borderOverlayModifier == Modifier) {
                        Modifier.border(width = 1.dp, brush = rimStroke, shape = shape)
                    } else {
                        borderOverlayModifier
                    }
                )
        ) {
            // Dedicated non-recursive frosted layer with luminous depth captured for nested Liquid Glass buttons & cards
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .layerBackdrop(sheetBackdrop)
                    .background(frostedBrush)
                    .background(ambientCornerGlow)
                    .background(specularTopSheen)
            )

            CompositionLocalProvider(LocalLiquidGlassBackdrop provides sheetBackdrop) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    if (dragHandle != null) {
                        dragHandle()
                    }
                    content()
                }
            }
        }
    }
}
