package com.example.ui.components

import android.os.Build
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.InterFamily
import com.example.ui.theme.LocalMulberryColors
import com.example.ui.theme.MulberryColors
import com.example.ui.theme.PoppinsFamily
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.LayerBackdrop
import com.kyant.backdrop.backdrops.emptyBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.highlight.HighlightStyle
import com.kyant.backdrop.shadow.InnerShadow
import com.kyant.backdrop.shadow.Shadow
import kotlinx.coroutines.launch

/**
 * Shared live backdrop captured from the root layer behind floating Liquid Glass chrome.
 * Provided via CompositionLocalProvider at app shell, Setup Wizard, Permission Gateway,
 * and Reader screen roots so every glass surface samples the true content underneath.
 */
val LocalLiquidGlassBackdrop = compositionLocalOf<Backdrop?> { null }

/**
 * Optical presets for Mulberry's system-wide Kyant0/AndroidLiquidGlass design system.
 * Every preset calibrates blur, lens refraction, vibrancy, highlight, shadow, and tint
 * uniformly across all 6 Mulberry themes (Olded, Paper, Midnight, Forest, Espresso, Dusk).
 */
enum class LiquidGlassPreset {
    DOCK,         // Floating bottom dock and landscape navigation rail
    ACTIVE_PILL,  // Sliding liquid lens pill inside navigation docks
    HEADER,       // Persistent top headers and reader chrome bars
    PRIMARY,      // High-emphasis primary action buttons
    SECONDARY,    // Translucent secondary buttons and inline controls
    CHIP,         // Compact filter chips and status pills
    CARD,         // Elevated translucent cards and grouped surfaces
    OVERLAY       // Bottom sheet content ribbons, banners, and modal panels
}

/**
 * Centralized optical spec for a given preset and active Mulberry theme palette.
 */
private data class OpticalSpec(
    val blurRadius: Dp,
    val refractionHeight: Dp,
    val refractionAmount: Dp,
    val chromaticAberration: Boolean,
    val depthEffect: Boolean,
    val surfaceTint: Color,
    val highlight: Highlight?,
    val shadow: Shadow?,
    val innerShadow: InnerShadow?,
    val fallbackBorderColor: Color,
    val fallbackBorderWidth: Dp = 0.75.dp
)

private fun resolveOpticalSpec(
    preset: LiquidGlassPreset,
    colors: MulberryColors,
    tintOverride: Color?
): OpticalSpec {
    val isDark = colors.isDark
    val rimAlpha = if (isDark) 0.42f else 0.72f
    val subtleRimAlpha = if (isDark) 0.24f else 0.50f
    val shadowAlpha = if (isDark) 0.32f else 0.14f

    return when (preset) {
        LiquidGlassPreset.DOCK -> OpticalSpec(
            blurRadius = 14.dp,
            refractionHeight = 10.dp,
            refractionAmount = 18.dp,
            chromaticAberration = true,
            depthEffect = true,
            surfaceTint = tintOverride ?: colors.surface.copy(alpha = if (isDark) 0.56f else 0.60f),
            highlight = Highlight(
                width = 0.75.dp,
                blurRadius = 0.5.dp,
                alpha = rimAlpha,
                style = HighlightStyle.Default()
            ),
            shadow = Shadow(
                radius = 16.dp,
                offset = DpOffset(0.dp, 6.dp),
                color = colors.primary.copy(alpha = if (isDark) 0.18f else 0.12f),
                alpha = shadowAlpha
            ),
            innerShadow = InnerShadow(
                radius = 6.dp,
                offset = DpOffset(0.dp, 1.dp),
                color = Color.White.copy(alpha = if (isDark) 0.08f else 0.30f),
                alpha = 0.45f
            ),
            fallbackBorderColor = if (isDark) Color.White.copy(alpha = 0.18f) else colors.borderSubtle.copy(alpha = 0.70f)
        )

        LiquidGlassPreset.ACTIVE_PILL -> OpticalSpec(
            blurRadius = 6.dp,
            refractionHeight = 8.dp,
            refractionAmount = 14.dp,
            chromaticAberration = true,
            depthEffect = true,
            surfaceTint = tintOverride ?: colors.surfaceCard.copy(alpha = if (isDark) 0.48f else 0.56f),
            highlight = Highlight(
                width = 0.9.dp,
                blurRadius = 0.5.dp,
                alpha = if (isDark) 0.55f else 0.85f,
                style = HighlightStyle.Default()
            ),
            shadow = Shadow(
                radius = 8.dp,
                offset = DpOffset(0.dp, 2.dp),
                color = colors.primary.copy(alpha = 0.22f),
                alpha = if (isDark) 0.28f else 0.18f
            ),
            innerShadow = null,
            fallbackBorderColor = colors.primary.copy(alpha = if (isDark) 0.45f else 0.38f),
            fallbackBorderWidth = 1.dp
        )

        LiquidGlassPreset.HEADER -> OpticalSpec(
            blurRadius = 16.dp,
            refractionHeight = 0.dp,
            refractionAmount = 0.dp,
            chromaticAberration = false,
            depthEffect = false,
            surfaceTint = tintOverride ?: colors.surface.copy(alpha = if (isDark) 0.70f else 0.76f),
            highlight = null,
            shadow = null,
            innerShadow = null,
            fallbackBorderColor = colors.borderSubtle.copy(alpha = if (isDark) 0.55f else 0.65f)
        )

        LiquidGlassPreset.PRIMARY -> OpticalSpec(
            blurRadius = 8.dp,
            refractionHeight = 8.dp,
            refractionAmount = 12.dp,
            chromaticAberration = false,
            depthEffect = true,
            surfaceTint = tintOverride ?: colors.primary.copy(alpha = if (isDark) 0.88f else 0.90f),
            highlight = Highlight(
                width = 0.8.dp,
                blurRadius = 0.5.dp,
                alpha = if (isDark) 0.38f else 0.58f,
                style = HighlightStyle.Default()
            ),
            shadow = Shadow(
                radius = 10.dp,
                offset = DpOffset(0.dp, 4.dp),
                color = colors.primary.copy(alpha = 0.35f),
                alpha = if (isDark) 0.40f else 0.28f
            ),
            innerShadow = null,
            fallbackBorderColor = Color.White.copy(alpha = if (isDark) 0.20f else 0.45f)
        )

        LiquidGlassPreset.SECONDARY -> OpticalSpec(
            blurRadius = 12.dp,
            refractionHeight = 6.dp,
            refractionAmount = 10.dp,
            chromaticAberration = false,
            depthEffect = false,
            surfaceTint = tintOverride ?: colors.surfaceCard.copy(alpha = if (isDark) 0.58f else 0.72f),
            highlight = Highlight(
                width = 0.65.dp,
                blurRadius = 0.4.dp,
                alpha = subtleRimAlpha,
                style = HighlightStyle.Default()
            ),
            shadow = Shadow(
                radius = 4.dp,
                offset = DpOffset(0.dp, 2.dp),
                color = Color.Black.copy(alpha = if (isDark) 0.24f else 0.08f),
                alpha = if (isDark) 0.24f else 0.14f
            ),
            innerShadow = null,
            fallbackBorderColor = colors.borderSubtle.copy(alpha = if (isDark) 0.60f else 0.80f)
        )

        LiquidGlassPreset.CHIP -> OpticalSpec(
            blurRadius = 10.dp,
            refractionHeight = 5.dp,
            refractionAmount = 8.dp,
            chromaticAberration = false,
            depthEffect = false,
            surfaceTint = tintOverride ?: colors.surfaceCard.copy(alpha = if (isDark) 0.66f else 0.76f),
            highlight = Highlight(
                width = 0.6.dp,
                blurRadius = 0.4.dp,
                alpha = subtleRimAlpha,
                style = HighlightStyle.Default()
            ),
            shadow = null,
            innerShadow = null,
            fallbackBorderColor = colors.borderSubtle.copy(alpha = if (isDark) 0.65f else 0.85f)
        )

        LiquidGlassPreset.CARD -> OpticalSpec(
            blurRadius = 14.dp,
            refractionHeight = 6.dp,
            refractionAmount = 8.dp,
            chromaticAberration = false,
            depthEffect = false,
            surfaceTint = tintOverride ?: colors.surfaceCard.copy(alpha = if (isDark) 0.66f else 0.76f),
            highlight = Highlight(
                width = 0.7.dp,
                blurRadius = 0.5.dp,
                alpha = subtleRimAlpha,
                style = HighlightStyle.Default()
            ),
            shadow = Shadow(
                radius = 8.dp,
                offset = DpOffset(0.dp, 3.dp),
                color = Color.Black.copy(alpha = if (isDark) 0.28f else 0.08f),
                alpha = if (isDark) 0.28f else 0.12f
            ),
            innerShadow = null,
            fallbackBorderColor = colors.borderSubtle.copy(alpha = if (isDark) 0.55f else 0.78f)
        )

        LiquidGlassPreset.OVERLAY -> OpticalSpec(
            blurRadius = 18.dp,
            refractionHeight = 8.dp,
            refractionAmount = 10.dp,
            chromaticAberration = false,
            depthEffect = false,
            surfaceTint = tintOverride ?: colors.surface.copy(alpha = if (isDark) 0.82f else 0.86f),
            highlight = Highlight(
                width = 0.7.dp,
                blurRadius = 0.5.dp,
                alpha = subtleRimAlpha,
                style = HighlightStyle.Default()
            ),
            shadow = Shadow(
                radius = 14.dp,
                offset = DpOffset(0.dp, 4.dp),
                color = Color.Black.copy(alpha = if (isDark) 0.35f else 0.12f),
                alpha = if (isDark) 0.35f else 0.16f
            ),
            innerShadow = null,
            fallbackBorderColor = colors.borderSubtle.copy(alpha = if (isDark) 0.60f else 0.80f)
        )
    }
}

/**
 * Primary Liquid Glass modifier powered by Kyant0/AndroidLiquidGlass (`com.kyant.backdrop`).
 *
 * Pipeline by Android API level (preserving minSdk = 24):
 * - API 33+ (Android 13+): Full vibrancy + RenderEffect blur + AGSL SDF lens refraction
 *   + directional Highlight + Shadow / InnerShadow + themed translucent tint.
 * - API 31–32 (Android 12): Vibrancy + hardware RenderEffect blur + Highlight + Shadow + tint.
 * - API 24–30 (Android 7–11): Crisp translucent frosted tint + subtle theme border fallback.
 */
fun Modifier.liquidGlass(
    preset: LiquidGlassPreset = LiquidGlassPreset.SECONDARY,
    shape: Shape = RoundedCornerShape(14.dp),
    backdrop: Backdrop? = null,
    tintOverride: Color? = null,
    exportedBackdrop: LayerBackdrop? = null,
    drawBottomHairline: Boolean = (preset == LiquidGlassPreset.HEADER),
    layerBlock: (GraphicsLayerScope.() -> Unit)? = null
): Modifier = composed {
    val colors = LocalMulberryColors.current
    val ambientBackdrop = LocalLiquidGlassBackdrop.current
    val hasLiveBackdrop = backdrop != null || ambientBackdrop != null
    val resolvedBackdrop = backdrop ?: ambientBackdrop ?: remember { emptyBackdrop() }
    val spec = remember(preset, colors, tintOverride) {
        resolveOpticalSpec(preset, colors, tintOverride)
    }
    val supportsLensShape = shape is CornerBasedShape
    val useBackdropPipeline = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && hasLiveBackdrop

    val baseModifier = if (useBackdropPipeline) {
        this.drawBackdrop(
            backdrop = resolvedBackdrop,
            shape = { shape },
            effects = {
                vibrancy()
                blur(spec.blurRadius.toPx())
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                    supportsLensShape &&
                    spec.refractionHeight > 0.dp &&
                    spec.refractionAmount > 0.dp
                ) {
                    lens(
                        refractionHeight = spec.refractionHeight.toPx(),
                        refractionAmount = spec.refractionAmount.toPx(),
                        depthEffect = spec.depthEffect,
                        chromaticAberration = spec.chromaticAberration
                    )
                }
            },
            highlight = { spec.highlight },
            shadow = { spec.shadow },
            innerShadow = { spec.innerShadow },
            layerBlock = layerBlock,
            exportedBackdrop = exportedBackdrop,
            onDrawSurface = {
                if (preset == LiquidGlassPreset.PRIMARY) {
                    drawRect(spec.surfaceTint, blendMode = BlendMode.SrcOver)
                } else {
                    drawRect(spec.surfaceTint)
                }
                if (drawBottomHairline) {
                    val strokePx = 0.75.dp.toPx()
                    drawLine(
                        color = colors.borderSubtle.copy(alpha = if (colors.isDark) 0.55f else 0.70f),
                        start = Offset(0f, size.height - strokePx / 2f),
                        end = Offset(size.width, size.height - strokePx / 2f),
                        strokeWidth = strokePx
                    )
                }
            }
        )
    } else {
        this
            .clip(shape)
            .background(spec.surfaceTint, shape)
            .then(
                if (drawBottomHairline) {
                    Modifier.border(
                        width = 0.dp,
                        color = Color.Transparent,
                        shape = RectangleShape
                    )
                } else {
                    Modifier.border(
                        width = spec.fallbackBorderWidth,
                        color = spec.fallbackBorderColor,
                        shape = shape
                    )
                }
            )
    }

    baseModifier
}

/**
 * Convenience modifier specifically for persistent top headers / app bars that sample
 * scrolling content underneath with real blur and subtle refraction.
 */
fun Modifier.liquidGlassHeader(
    backdrop: Backdrop? = null,
    tintOverride: Color? = null
): Modifier = liquidGlass(
    preset = LiquidGlassPreset.HEADER,
    shape = RectangleShape,
    backdrop = backdrop,
    tintOverride = tintOverride,
    drawBottomHairline = true
)

/**
 * Universal tactile press modifier providing:
 * - Spring-loaded bouncy scale compression on touch down (0.94f default)
 * - Dual-stage haptic feedback (light tick on down, confirmation click on release)
 * - Uses rememberUpdatedState so stateful click lambdas never go stale
 */
fun Modifier.liquidGlassPress(
    enabled: Boolean = true,
    pressedScale: Float = 0.94f,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null
): Modifier = composed {
    if (!enabled) return@composed this

    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val scaleAnim = remember { Animatable(1.0f) }
    val currentOnClick by rememberUpdatedState(onClick)
    val currentOnLongClick by rememberUpdatedState(onLongClick)

    this
        .scale(scaleAnim.value)
        .pointerInput(enabled) {
            detectTapGestures(
                onPress = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    val pressJob = scope.launch {
                        scaleAnim.animateTo(
                            targetValue = pressedScale,
                            animationSpec = spring(
                                dampingRatio = Spring.DampingRatioMediumBouncy,
                                stiffness = Spring.StiffnessMediumLow
                            )
                        )
                    }

                    val released = tryAwaitRelease()
                    pressJob.cancel()

                    scope.launch {
                        scaleAnim.animateTo(
                            targetValue = 1.0f,
                            animationSpec = spring(
                                dampingRatio = Spring.DampingRatioMediumBouncy,
                                stiffness = Spring.StiffnessLow
                            )
                        )
                    }

                    if (released) {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        currentOnClick()
                    }
                },
                onLongPress = if (currentOnLongClick != null) {
                    {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        currentOnLongClick?.invoke()
                    }
                } else {
                    null
                }
            )
        }
}

/**
 * Reusable Liquid Glass card container backed by Kyant0/AndroidLiquidGlass.
 */
@Composable
fun LiquidGlassCard(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(16.dp),
    preset: LiquidGlassPreset = LiquidGlassPreset.CARD,
    backdrop: Backdrop? = null,
    tintOverride: Color? = null,
    contentAlignment: Alignment = Alignment.TopStart,
    content: @Composable BoxScope.() -> Unit
) {
    Box(
        modifier = modifier.liquidGlass(
            preset = preset,
            shape = shape,
            backdrop = backdrop,
            tintOverride = tintOverride
        ),
        contentAlignment = contentAlignment,
        content = content
    )
}

/**
 * Standardized primary Liquid Glass button.
 */
@Composable
fun LiquidGlassPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    trailingIcon: ImageVector? = null,
    leadingIcon: ImageVector? = null,
    enabled: Boolean = true,
    shape: Shape = RoundedCornerShape(14.dp),
    tintOverride: Color? = null,
    testTag: String? = null
) {
    val colors = LocalMulberryColors.current
    val contentColor = if (enabled) colors.onPrimary else colors.textMuted

    Box(
        modifier = modifier
            .defaultMinSize(minHeight = 48.dp)
            .height(50.dp)
            .minimumInteractiveComponentSize()
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
            .liquidGlassPress(enabled = enabled, onClick = onClick)
            .liquidGlass(
                preset = if (enabled) LiquidGlassPreset.PRIMARY else LiquidGlassPreset.SECONDARY,
                shape = shape,
                tintOverride = if (enabled) tintOverride else null
            ),
        contentAlignment = Alignment.Center
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 20.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            if (leadingIcon != null) {
                Icon(
                    imageVector = leadingIcon,
                    contentDescription = null,
                    tint = contentColor,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
            }

            Text(
                text = text,
                fontFamily = PoppinsFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = 15.sp,
                color = contentColor
            )

            if (trailingIcon != null) {
                Spacer(modifier = Modifier.width(8.dp))
                Icon(
                    imageVector = trailingIcon,
                    contentDescription = null,
                    tint = contentColor,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

/**
 * Standardized secondary Liquid Glass button.
 */
@Composable
fun LiquidGlassSecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    leadingIcon: ImageVector? = null,
    trailingIcon: ImageVector? = null,
    enabled: Boolean = true,
    shape: Shape = RoundedCornerShape(14.dp),
    testTag: String? = null
) {
    val colors = LocalMulberryColors.current
    val contentColor = if (enabled) colors.textSecondary else colors.textMuted

    Box(
        modifier = modifier
            .defaultMinSize(minHeight = 48.dp)
            .height(50.dp)
            .minimumInteractiveComponentSize()
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
            .liquidGlassPress(enabled = enabled, onClick = onClick)
            .liquidGlass(
                preset = LiquidGlassPreset.SECONDARY,
                shape = shape
            ),
        contentAlignment = Alignment.Center
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            if (leadingIcon != null) {
                Icon(
                    imageVector = leadingIcon,
                    contentDescription = null,
                    tint = contentColor,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
            }

            Text(
                text = text,
                fontFamily = InterFamily,
                fontWeight = FontWeight.Medium,
                fontSize = 14.5.sp,
                color = contentColor
            )

            if (trailingIcon != null) {
                Spacer(modifier = Modifier.width(8.dp))
                Icon(
                    imageVector = trailingIcon,
                    contentDescription = null,
                    tint = contentColor,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

/**
 * Drop-in slot-based primary Liquid Glass button (supports icons, spinners, custom text,
 * danger tint overrides, and disabled glass states with LocalContentColor propagation).
 */
@Composable
fun LiquidGlassButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shape: Shape = RoundedCornerShape(14.dp),
    tintOverride: Color? = null,
    contentColor: Color? = null,
    contentPadding: androidx.compose.foundation.layout.PaddingValues =
        androidx.compose.foundation.layout.PaddingValues(horizontal = 18.dp, vertical = 10.dp),
    content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit
) {
    val colors = LocalMulberryColors.current
    val resolvedTint = if (enabled) {
        tintOverride ?: colors.primary.copy(alpha = if (colors.isDark) 0.86f else 0.90f)
    } else {
        colors.surfaceCard.copy(alpha = if (colors.isDark) 0.36f else 0.52f)
    }
    val resolvedContentColor = contentColor ?: if (enabled) colors.onPrimary else colors.textMuted

    Box(
        modifier = modifier
            .defaultMinSize(minHeight = 48.dp)
            .minimumInteractiveComponentSize()
            .liquidGlassPress(enabled = enabled, onClick = onClick)
            .liquidGlass(
                preset = if (enabled) LiquidGlassPreset.PRIMARY else LiquidGlassPreset.SECONDARY,
                shape = shape,
                tintOverride = resolvedTint
            ),
        contentAlignment = Alignment.Center
    ) {
        androidx.compose.runtime.CompositionLocalProvider(
            androidx.compose.material3.LocalContentColor provides resolvedContentColor
        ) {
            Row(
                modifier = Modifier.padding(contentPadding),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
                content = content
            )
        }
    }
}

/**
 * Drop-in slot-based secondary / outlined Liquid Glass button for Cancel, Close, Later,
 * and auxiliary sheet actions.
 */
@Composable
fun LiquidGlassOutlinedButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shape: Shape = RoundedCornerShape(14.dp),
    tintOverride: Color? = null,
    contentColor: Color? = null,
    contentPadding: androidx.compose.foundation.layout.PaddingValues =
        androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp, vertical = 10.dp),
    content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit
) {
    val colors = LocalMulberryColors.current
    val resolvedTint = tintOverride ?: colors.surfaceCard.copy(
        alpha = if (enabled) (if (colors.isDark) 0.54f else 0.68f) else (if (colors.isDark) 0.28f else 0.42f)
    )
    val resolvedContentColor = contentColor ?: if (enabled) colors.textPrimary else colors.textMuted

    Box(
        modifier = modifier
            .defaultMinSize(minHeight = 48.dp)
            .minimumInteractiveComponentSize()
            .liquidGlassPress(enabled = enabled, onClick = onClick)
            .liquidGlass(
                preset = LiquidGlassPreset.SECONDARY,
                shape = shape,
                tintOverride = resolvedTint
            ),
        contentAlignment = Alignment.Center
    ) {
        androidx.compose.runtime.CompositionLocalProvider(
            androidx.compose.material3.LocalContentColor provides resolvedContentColor
        ) {
            Row(
                modifier = Modifier.padding(contentPadding),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
                content = content
            )
        }
    }
}

