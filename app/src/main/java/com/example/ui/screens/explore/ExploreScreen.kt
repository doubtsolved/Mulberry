package com.example.ui.screens.explore

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.components.FluentIcons
import com.example.ui.theme.InterFamily
import com.example.ui.theme.LocalMulberryColors
import com.example.ui.theme.MulberryColors
import com.example.ui.theme.PoppinsFamily
import com.example.ui.theme.SemanticColors
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

private enum class ExplorePillarAccent {
    PRIMARY,
    SYNC,
    SUCCESS,
    WARNING
}

private data class ExplorePillar(
    val id: String,
    val titleRes: Int,
    val descRes: Int,
    val icon: ImageVector,
    val accent: ExplorePillarAccent
)

private val UPCOMING_EXPLORE_PILLARS = listOf(
    ExplorePillar(
        id = "research",
        titleRes = R.string.explore_pillar_research_title,
        descRes = R.string.explore_pillar_research_desc,
        icon = FluentIcons.DocumentText24Regular,
        accent = ExplorePillarAccent.PRIMARY
    ),
    ExplorePillar(
        id = "articles",
        titleRes = R.string.explore_pillar_articles_title,
        descRes = R.string.explore_pillar_articles_desc,
        icon = FluentIcons.BookOpen24Regular,
        accent = ExplorePillarAccent.SYNC
    ),
    ExplorePillar(
        id = "simulations",
        titleRes = R.string.explore_pillar_simulations_title,
        descRes = R.string.explore_pillar_simulations_desc,
        icon = FluentIcons.Shapes24Regular,
        accent = ExplorePillarAccent.SUCCESS
    ),
    ExplorePillar(
        id = "breaks",
        titleRes = R.string.explore_pillar_refresh_title,
        descRes = R.string.explore_pillar_refresh_desc,
        icon = FluentIcons.DrinkCoffee24Regular,
        accent = ExplorePillarAccent.WARNING
    )
)

private fun ExplorePillarAccent.resolveColor(colors: MulberryColors): Color = when (this) {
    ExplorePillarAccent.PRIMARY -> colors.primary
    ExplorePillarAccent.SYNC -> SemanticColors.Sync
    ExplorePillarAccent.SUCCESS -> colors.accentSuccess
    ExplorePillarAccent.WARNING -> colors.accentWarning
}

@Composable
fun ExploreScreen(
    modifier: Modifier = Modifier
) {
    val colors = LocalMulberryColors.current
    val scrollState = rememberScrollState()

    var showHeader by remember { mutableStateOf(false) }
    var showHero by remember { mutableStateOf(false) }
    var showPillars by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        showHeader = true
        delay(60)
        showHero = true
        delay(90)
        showPillars = true
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(colors.backgroundGradient)
            .testTag("explore_screen")
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
        ) {
            val isWideLayout = maxWidth >= 700.dp
            val useTwoColumnCompactGrid = maxWidth >= 420.dp

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(scrollState)
                    .padding(horizontal = if (isWideLayout) 28.dp else 20.dp)
                    .navigationBarsPadding()
                    .padding(top = 16.dp, bottom = 108.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Header
                AnimatedVisibility(
                    visible = showHeader,
                    enter = fadeIn(tween(220)) + slideInVertically(tween(240)) { -it / 6 }
                ) {
                    ExploreHeader(
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = if (isWideLayout) 960.dp else 600.dp)
                    )
                }

                Spacer(modifier = Modifier.height(if (isWideLayout) 24.dp else 20.dp))

                if (isWideLayout) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 960.dp),
                        horizontalArrangement = Arrangement.spacedBy(28.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        AnimatedVisibility(
                            visible = showHero,
                            enter = fadeIn(tween(260)) + slideInVertically(tween(260)) { it / 10 },
                            modifier = Modifier.weight(0.95f)
                        ) {
                            ExploreHeroBlock(isWideLayout = true)
                        }

                        AnimatedVisibility(
                            visible = showPillars,
                            enter = fadeIn(tween(280)) + slideInVertically(tween(280)) { it / 8 },
                            modifier = Modifier.weight(1.05f)
                        ) {
                            ExplorePillarsSection(useTwoColumnGrid = true)
                        }
                    }
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 600.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        AnimatedVisibility(
                            visible = showHero,
                            enter = fadeIn(tween(260)) + slideInVertically(tween(260)) { it / 10 }
                        ) {
                            ExploreHeroBlock(isWideLayout = false)
                        }

                        Spacer(modifier = Modifier.height(28.dp))

                        AnimatedVisibility(
                            visible = showPillars,
                            enter = fadeIn(tween(280)) + slideInVertically(tween(280)) { it / 8 }
                        ) {
                            ExplorePillarsSection(useTwoColumnGrid = useTwoColumnCompactGrid)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ExploreHeader(
    modifier: Modifier = Modifier
) {
    val colors = LocalMulberryColors.current

    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = stringResource(R.string.explore_title),
            fontFamily = PoppinsFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 28.sp,
            letterSpacing = (-0.4).sp,
            color = colors.textPrimary
        )

        ComingSoonStatusBadge()
    }
}

@Composable
private fun ComingSoonStatusBadge() {
    val colors = LocalMulberryColors.current
    val infiniteTransition = rememberInfiniteTransition(label = "badge_pulse")
    val dotAlpha by infiniteTransition.animateFloat(
        initialValue = 0.45f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1500, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "badge_dot_alpha"
    )

    Surface(
        shape = CircleShape,
        color = colors.surfaceCard.copy(alpha = if (colors.isDark) 0.78f else 0.90f),
        border = BorderStroke(1.dp, colors.primary.copy(alpha = 0.28f)),
        modifier = Modifier.testTag("explore_coming_soon_badge")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .graphicsLayer { alpha = dotAlpha }
                    .clip(CircleShape)
                    .background(colors.primary)
            )
            Text(
                text = stringResource(R.string.explore_coming_soon_badge),
                fontFamily = InterFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = 12.sp,
                color = colors.primary
            )
        }
    }
}

@Composable
private fun ExploreHeroBlock(
    isWideLayout: Boolean
) {
    val colors = LocalMulberryColors.current

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        OrbitalKnowledgeAnimation(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = if (isWideLayout) 340.dp else 288.dp)
                .aspectRatio(1f)
        )

        Spacer(modifier = Modifier.height(16.dp))

        Text(
            text = stringResource(R.string.explore_coming_soon_headline),
            fontFamily = PoppinsFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = if (isWideLayout) 22.sp else 20.sp,
            lineHeight = 28.sp,
            color = colors.textPrimary,
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(10.dp))

        Text(
            text = stringResource(R.string.explore_coming_soon_note),
            fontFamily = InterFamily,
            fontWeight = FontWeight.Normal,
            fontSize = 14.sp,
            lineHeight = 22.sp,
            color = colors.textSecondary,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .widthIn(max = 460.dp)
                .padding(horizontal = 6.dp)
        )
    }
}

@Composable
private fun OrbitalKnowledgeAnimation(
    modifier: Modifier = Modifier
) {
    val colors = LocalMulberryColors.current
    val animationCd = stringResource(R.string.explore_animation_cd)
    val compassCd = stringResource(R.string.explore_compass_cd)

    val primaryColor = colors.primary
    val syncColor = SemanticColors.Sync
    val successColor = colors.accentSuccess
    val warningColor = colors.accentWarning
    val trackBaseColor = colors.borderSubtle
    val surfaceCardColor = colors.surfaceCard
    val isDark = colors.isDark

    val infiniteTransition = rememberInfiniteTransition(label = "orbital_knowledge")

    val innerAngleDeg by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 16000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "inner_orbit_angle"
    )
    val middleAngleDeg by infiniteTransition.animateFloat(
        initialValue = 360f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 24000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "middle_orbit_angle"
    )
    val outerAngleDeg by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 34000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "outer_orbit_angle"
    )
    val breathScale by infiniteTransition.animateFloat(
        initialValue = 0.94f,
        targetValue = 1.05f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "core_breath_scale"
    )

    val dashedEffect = remember { PathEffect.dashPathEffect(floatArrayOf(10f, 12f), 0f) }

    Box(
        modifier = modifier
            .semantics { contentDescription = animationCd }
            .testTag("explore_orbital_animation"),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val canvasSize = min(size.width, size.height)
            val center = Offset(size.width / 2f, size.height / 2f)
            val maxRadius = canvasSize * 0.46f

            val innerR = maxRadius * 0.48f
            val midR = maxRadius * 0.72f
            val outerR = maxRadius * 0.96f

            // Ambient radial glow behind the orbital core
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        primaryColor.copy(alpha = if (isDark) 0.24f else 0.16f),
                        primaryColor.copy(alpha = if (isDark) 0.08f else 0.05f),
                        Color.Transparent
                    ),
                    center = center,
                    radius = maxRadius * 0.92f * breathScale
                ),
                radius = maxRadius * 0.92f * breathScale,
                center = center
            )

            // Outer dashed track
            drawCircle(
                color = trackBaseColor.copy(alpha = if (isDark) 0.55f else 0.80f),
                radius = outerR,
                center = center,
                style = Stroke(width = 1.3.dp.toPx(), pathEffect = dashedEffect)
            )

            // Middle solid track
            drawCircle(
                color = trackBaseColor.copy(alpha = if (isDark) 0.70f else 0.90f),
                radius = midR,
                center = center,
                style = Stroke(width = 1.2.dp.toPx())
            )

            // Inner solid track
            drawCircle(
                color = primaryColor.copy(alpha = if (isDark) 0.28f else 0.22f),
                radius = innerR,
                center = center,
                style = Stroke(width = 1.2.dp.toPx())
            )

            // Subtle moving arc highlight along middle track
            drawArc(
                color = primaryColor.copy(alpha = 0.42f),
                startAngle = middleAngleDeg,
                sweepAngle = 72f,
                useCenter = false,
                topLeft = Offset(center.x - midR, center.y - midR),
                size = Size(midR * 2f, midR * 2f),
                style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
            )

            // Subtle moving arc highlight along outer track
            drawArc(
                color = syncColor.copy(alpha = 0.34f),
                startAngle = outerAngleDeg + 140f,
                sweepAngle = 56f,
                useCenter = false,
                topLeft = Offset(center.x - outerR, center.y - outerR),
                size = Size(outerR * 2f, outerR * 2f),
                style = Stroke(width = 1.8.dp.toPx(), cap = StrokeCap.Round)
            )

            // Helper to compute orbital point
            fun orbitPoint(radius: Float, degrees: Float): Offset {
                val rad = degrees * (PI.toFloat() / 180f)
                return Offset(
                    x = center.x + radius * cos(rad),
                    y = center.y + radius * sin(rad)
                )
            }

            // Four orbiting knowledge nodes corresponding to upcoming pillars
            val researchNode = orbitPoint(midR, middleAngleDeg + 20f)
            val articlesNode = orbitPoint(innerR, innerAngleDeg + 110f)
            val simulationsNode = orbitPoint(outerR, outerAngleDeg + 245f)
            val breaksNode = orbitPoint(outerR, outerAngleDeg + 65f)

            // Tiny ambient constellation dots for depth
            val accentDotA = orbitPoint(innerR, innerAngleDeg + 295f)
            val accentDotB = orbitPoint(midR, middleAngleDeg + 205f)

            // Delicate filament lines linking nodes to the central core
            drawLine(
                color = primaryColor.copy(alpha = 0.16f),
                start = center,
                end = researchNode,
                strokeWidth = 1.dp.toPx()
            )
            drawLine(
                color = syncColor.copy(alpha = 0.15f),
                start = center,
                end = articlesNode,
                strokeWidth = 1.dp.toPx()
            )
            drawLine(
                color = successColor.copy(alpha = 0.13f),
                start = center,
                end = simulationsNode,
                strokeWidth = 1.dp.toPx()
            )

            // Ambient micro nodes
            drawCircle(
                color = primaryColor.copy(alpha = 0.35f),
                radius = 3.dp.toPx(),
                center = accentDotA
            )
            drawCircle(
                color = warningColor.copy(alpha = 0.38f),
                radius = 2.6.dp.toPx(),
                center = accentDotB
            )

            // Draw primary knowledge node satellites
            fun drawKnowledgeNode(
                pos: Offset,
                accent: Color,
                nodeRadiusDp: Float
            ) {
                val nodeR = nodeRadiusDp.dp.toPx()
                // Soft outer halo
                drawCircle(
                    color = accent.copy(alpha = if (isDark) 0.24f else 0.18f),
                    radius = nodeR * 1.95f,
                    center = pos
                )
                // Surface backing ring for crisp contrast across themes
                drawCircle(
                    color = surfaceCardColor,
                    radius = nodeR * 1.18f,
                    center = pos
                )
                // Crisp outer stroke
                drawCircle(
                    color = accent.copy(alpha = 0.55f),
                    radius = nodeR * 1.18f,
                    center = pos,
                    style = Stroke(width = 1.2.dp.toPx())
                )
                // Luminous core dot
                drawCircle(
                    color = accent,
                    radius = nodeR * 0.62f,
                    center = pos
                )
            }

            drawKnowledgeNode(researchNode, primaryColor, 7.5f)
            drawKnowledgeNode(articlesNode, syncColor, 6.2f)
            drawKnowledgeNode(simulationsNode, successColor, 7.2f)
            drawKnowledgeNode(breaksNode, warningColor, 6.0f)
        }

        // Central Breathing Compass Emblem
        Box(
            modifier = Modifier
                .size(76.dp)
                .graphicsLayer {
                    scaleX = breathScale
                    scaleY = breathScale
                }
                .clip(CircleShape)
                .background(colors.primary.copy(alpha = if (isDark) 0.14f else 0.09f)),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                shape = CircleShape,
                color = colors.surfaceCard,
                shadowElevation = if (isDark) 4.dp else 8.dp,
                border = BorderStroke(1.2.dp, colors.primary.copy(alpha = 0.36f)),
                modifier = Modifier.size(62.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = FluentIcons.CompassNorthwest24Filled,
                        contentDescription = compassCd,
                        tint = colors.primary,
                        modifier = Modifier.size(28.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun ExplorePillarsSection(
    useTwoColumnGrid: Boolean
) {
    val colors = LocalMulberryColors.current

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = stringResource(R.string.explore_pillars_section_title).uppercase(),
            fontFamily = InterFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 11.sp,
            letterSpacing = 1.sp,
            color = colors.textMuted,
            modifier = Modifier.padding(horizontal = 4.dp)
        )

        if (useTwoColumnGrid) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                UPCOMING_EXPLORE_PILLARS.chunked(2).forEach { pair ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        pair.forEach { pillar ->
                            ExplorePillarCard(
                                pillar = pillar,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        if (pair.size == 1) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                UPCOMING_EXPLORE_PILLARS.forEach { pillar ->
                    ExplorePillarCard(
                        pillar = pillar,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }
}

@Composable
private fun ExplorePillarCard(
    pillar: ExplorePillar,
    modifier: Modifier = Modifier
) {
    val colors = LocalMulberryColors.current
    val accentColor = pillar.accent.resolveColor(colors)
    val titleText = stringResource(pillar.titleRes)

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = colors.surfaceCard.copy(alpha = if (colors.isDark) 0.82f else 0.96f),
        border = BorderStroke(1.dp, colors.borderSubtle.copy(alpha = if (colors.isDark) 0.65f else 0.85f)),
        tonalElevation = 1.dp,
        modifier = modifier.testTag("explore_pillar_card_${pillar.id}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(accentColor.copy(alpha = if (colors.isDark) 0.18f else 0.12f))
                        .border(
                            width = 1.dp,
                            color = accentColor.copy(alpha = 0.22f),
                            shape = RoundedCornerShape(12.dp)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = pillar.icon,
                        contentDescription = titleText,
                        tint = accentColor,
                        modifier = Modifier.size(20.dp)
                    )
                }

                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(colors.surface.copy(alpha = if (colors.isDark) 0.9f else 1f))
                        .border(
                            width = 1.dp,
                            color = colors.borderSubtle.copy(alpha = 0.6f),
                            shape = CircleShape
                        )
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = stringResource(R.string.explore_pillar_upcoming),
                        fontFamily = InterFamily,
                        fontWeight = FontWeight.Medium,
                        fontSize = 10.sp,
                        color = colors.textMuted
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = titleText,
                    fontFamily = PoppinsFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 15.sp,
                    color = colors.textPrimary
                )
                Text(
                    text = stringResource(pillar.descRes),
                    fontFamily = InterFamily,
                    fontWeight = FontWeight.Normal,
                    fontSize = 12.5.sp,
                    lineHeight = 18.sp,
                    color = colors.textSecondary
                )
            }
        }
    }
}
