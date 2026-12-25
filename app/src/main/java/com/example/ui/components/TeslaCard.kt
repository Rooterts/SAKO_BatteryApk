package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.example.model.BatteryFlowState
import com.example.ui.theme.LocalDarkTheme
import com.example.ui.theme.TelemetryMonoStyle

private val DarkCardHairline = Color(0x1EFFFFFF)
private val LightCardShadow = Color(0x0D000000)
private val CardShape = RoundedCornerShape(22.dp)
private val QuickTileShape = RoundedCornerShape(20.dp)

/**
 * Authentic Apple iOS Inset Grouped Squircle Card:
 * - Whisper-soft shadow on light backgrounds
 * - Zero-overdraw hairline border on OLED dark backgrounds for 120Hz fluidity
 */
@Composable
fun TeslaCard(
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.surface,
    borderColor: Color = Color.Transparent,
    content: @Composable () -> Unit
) {
    val isDark = LocalDarkTheme.current
    val resolvedBorder = when {
        borderColor != Color.Transparent -> BorderStroke(0.75.dp, borderColor)
        isDark -> BorderStroke(0.6.dp, DarkCardHairline)
        else -> null
    }
    Surface(
        modifier = if (isDark) {
            modifier
        } else {
            modifier.shadow(
                elevation = 2.dp,
                shape = CardShape,
                ambientColor = LightCardShadow,
                spotColor = LightCardShadow
            )
        },
        shape = CardShape,
        color = containerColor,
        border = resolvedBorder,
        content = content
    )
}

@Composable
fun StatusPill(
    label: String,
    accentColor: Color,
    isPulsing: Boolean = false,
    pulseAlphaProvider: (() -> Float)? = null,
    modifier: Modifier = Modifier
) {
    val animatedAccent by animateColorAsState(
        targetValue = accentColor,
        animationSpec = tween(360, easing = FastOutSlowInEasing),
        label = "pill_accent"
    )
    Surface(
        modifier = modifier,
        shape = CircleShape,
        color = animatedAccent.copy(alpha = 0.14f)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .graphicsLayer {
                        alpha = if (isPulsing && pulseAlphaProvider != null) pulseAlphaProvider() else 1f
                    }
                    .clip(CircleShape)
                    .background(animatedAccent)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = animatedAccent,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Authentic Apple Home style rounded control tile with tactile spring scale press.
 */
@Composable
fun TeslaQuickAction(
    icon: ImageVector,
    label: String,
    subtitle: String = "",
    active: Boolean = false,
    accentColor: Color = MaterialTheme.colorScheme.secondary,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isDark = LocalDarkTheme.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.94f else 1f,
        animationSpec = spring(dampingRatio = 0.6f, stiffness = Spring.StiffnessMediumLow),
        label = "qa_scale"
    )
    val tileBg by animateColorAsState(
        targetValue = if (active) accentColor.copy(alpha = if (isDark) 0.16f else 0.11f)
        else MaterialTheme.colorScheme.surface,
        animationSpec = tween(240),
        label = "qa_tile_bg"
    )
    val badgeBg by animateColorAsState(
        targetValue = if (active) accentColor else MaterialTheme.colorScheme.surfaceContainerHigh,
        animationSpec = tween(240),
        label = "qa_badge_bg"
    )
    val iconColor by animateColorAsState(
        targetValue = if (active) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
        animationSpec = tween(240),
        label = "qa_icon_col"
    )
    val tileBorder = when {
        active -> BorderStroke(0.75.dp, accentColor.copy(alpha = if (isDark) 0.36f else 0.28f))
        isDark -> BorderStroke(0.6.dp, DarkCardHairline)
        else -> null
    }

    Surface(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .then(
                if (isDark || active) Modifier
                else Modifier.shadow(
                    elevation = 1.5.dp,
                    shape = QuickTileShape,
                    ambientColor = LightCardShadow,
                    spotColor = LightCardShadow
                )
            )
            .clip(QuickTileShape)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            ),
        shape = QuickTileShape,
        color = tileBg,
        border = tileBorder
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(badgeBg),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = iconColor,
                    modifier = Modifier.size(20.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (subtitle.isNotEmpty()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (active) accentColor else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

/**
 * Plush Apple Battery Widget horizontal rounded pill bar with draw-phase-only specular sheen.
 */
@Composable
fun TeslaBatteryProgressBar(
    socPercent: Float,
    flowState: BatteryFlowState,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    val animatedFill by animateFloatAsState(
        targetValue = (socPercent / 100f).coerceIn(0f, 1f),
        animationSpec = spring(dampingRatio = 0.88f, stiffness = 75f),
        label = "apple_bar_fill"
    )
    val animatedColor by animateColorAsState(
        targetValue = accentColor,
        animationSpec = tween(420, easing = FastOutSlowInEasing),
        label = "apple_bar_color"
    )

    val shimmerPhase = remember { mutableFloatStateOf(0f) }
    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(flowState, lifecycleOwner) {
        if (flowState == BatteryFlowState.STANDBY) return@LaunchedEffect
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            var lastNs = 0L
            while (true) {
                withFrameNanos { nowNs ->
                    if (lastNs != 0L) {
                        val dt = ((nowNs - lastNs) / 1_000_000_000f).coerceAtMost(0.05f)
                        val dir = if (flowState == BatteryFlowState.CHARGING) 1f else -1f
                        shimmerPhase.floatValue = (shimmerPhase.floatValue + dt * 0.48f * dir + 1f) % 1f
                    }
                    lastNs = nowNs
                }
            }
        }
    }

    val trackColor = MaterialTheme.colorScheme.surfaceContainerHigh
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(20.dp)
    ) {
        val h = size.height
        val r = CornerRadius(h / 2f, h / 2f)

        drawRoundRect(
            color = trackColor,
            topLeft = Offset.Zero,
            size = Size(size.width, h),
            cornerRadius = r
        )

        val fillWidth = (size.width * animatedFill).coerceAtLeast(if (animatedFill > 0.01f) h else 0f)
        if (fillWidth > 0f) {
            drawRoundRect(
                brush = Brush.horizontalGradient(
                    colors = listOf(
                        animatedColor.copy(alpha = 0.85f),
                        animatedColor
                    ),
                    endX = fillWidth
                ),
                topLeft = Offset.Zero,
                size = Size(fillWidth, h),
                cornerRadius = r
            )

            if (flowState != BatteryFlowState.STANDBY) {
                val bandW = (fillWidth * 0.35f).coerceAtLeast(32.dp.toPx())
                val startX = -bandW + (fillWidth + bandW * 2f) * shimmerPhase.floatValue
                val clippedStart = startX.coerceAtLeast(0f)
                val clippedEnd = (startX + bandW).coerceAtMost(fillWidth)
                if (clippedEnd > clippedStart) {
                    drawRoundRect(
                        brush = Brush.horizontalGradient(
                            colors = listOf(
                                Color.Transparent,
                                Color.White.copy(alpha = 0.34f),
                                Color.Transparent
                            ),
                            startX = startX,
                            endX = startX + bandW
                        ),
                        topLeft = Offset(clippedStart, 0f),
                        size = Size(clippedEnd - clippedStart, h),
                        cornerRadius = r
                    )
                }
            }
        }
    }
}

/**
 * Classic Apple iOS Settings / Health inset grouped row with colorful rounded-square icon badge.
 */
@Composable
fun TeslaListRow(
    icon: ImageVector,
    label: String,
    value: String,
    subtitle: String? = null,
    valueColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    iconTint: Color = MaterialTheme.colorScheme.primary,
    showDivider: Boolean = true,
    onClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .then(
                    if (onClick != null) Modifier
                        .minimumInteractiveComponentSize()
                        .clickable(onClick = onClick)
                    else Modifier
                )
                .padding(horizontal = 16.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier.weight(1f)
            ) {
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(RoundedCornerShape(9.dp))
                        .background(iconTint),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (subtitle != null) {
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = value,
                style = TelemetryMonoStyle.copy(
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold
                ),
                color = valueColor,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (showDivider) {
            HorizontalDivider(
                modifier = Modifier.padding(start = 62.dp),
                thickness = 0.5.dp,
                color = MaterialTheme.colorScheme.outlineVariant
            )
        }
    }
}

@Composable
fun TelemetryTile(
    label: String,
    value: String,
    subtitle: String? = null,
    icon: ImageVector,
    accentColor: Color = MaterialTheme.colorScheme.primary,
    modifier: Modifier = Modifier
) {
    TeslaCard(modifier = modifier) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = value,
                style = TelemetryMonoStyle.copy(fontSize = 22.sp, fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
            if (subtitle != null) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
