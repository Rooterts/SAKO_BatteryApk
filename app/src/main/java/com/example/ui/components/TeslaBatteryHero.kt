package com.example.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.example.R
import com.example.model.BatteryFlowState
import com.example.model.BatteryTelemetry
import com.example.ui.theme.AppleBlueLight
import com.example.ui.theme.AppleGreenLight
import com.example.ui.theme.AppleOrangeLight
import com.example.ui.theme.AppleRedLight
import com.example.ui.theme.TelemetryMonoStyle
import com.example.ui.util.Formatters
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Authentic Apple Watch / iOS Home Battery Widget Hero Card:
 * - Zero-recomposition draw-phase battery ring animation
 * - Lifecycle-aware pause when standby or backgrounded
 * - Render-thread-only parallax scaling on scroll
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TeslaBatteryHero(
    telemetry: BatteryTelemetry,
    lowSocThreshold: Int,
    scrollOffsetProvider: () -> Float = { 0f },
    modifier: Modifier = Modifier
) {
    val animatedSoc by animateFloatAsState(
        targetValue = telemetry.socPercent.coerceIn(0f, 100f),
        animationSpec = spring(dampingRatio = 0.88f, stiffness = 75f),
        label = "apple_soc"
    )
    val animatedPower by animateFloatAsState(
        targetValue = telemetry.powerWatts,
        animationSpec = spring(dampingRatio = 0.88f, stiffness = 90f),
        label = "apple_power"
    )

    val targetAccent = when {
        telemetry.protectionFlags.hasAnyAlert -> AppleRedLight
        telemetry.socPercent <= lowSocThreshold -> AppleOrangeLight
        telemetry.flowState == BatteryFlowState.CHARGING -> AppleGreenLight
        telemetry.flowState == BatteryFlowState.DISCHARGING -> AppleBlueLight
        telemetry.balancingCells.isNotEmpty() -> AppleOrangeLight
        else -> AppleGreenLight
    }
    val accent by animateColorAsState(
        targetValue = targetAccent,
        animationSpec = tween(420),
        label = "apple_hero_accent"
    )

    val pulsePhase = remember { mutableFloatStateOf(0f) }
    val currentFlowState = telemetry.flowState
    val shouldPulse = currentFlowState != BatteryFlowState.STANDBY || telemetry.protectionFlags.hasAnyAlert
    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(shouldPulse, lifecycleOwner) {
        if (!shouldPulse) return@LaunchedEffect
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            var lastNs = 0L
            while (true) {
                withFrameNanos { nowNs ->
                    if (lastNs != 0L) {
                        val dt = ((nowNs - lastNs) / 1_000_000_000f).coerceAtMost(0.05f)
                        pulsePhase.floatValue = (pulsePhase.floatValue + dt * 2.2f) % (2f * PI.toFloat())
                    }
                    lastNs = nowNs
                }
            }
        }
    }

    val statusText = when {
        telemetry.protectionFlags.hasAnyAlert -> stringResource(R.string.state_protection)
        telemetry.balancingCells.isNotEmpty() -> stringResource(R.string.state_balancing)
        telemetry.flowState == BatteryFlowState.CHARGING -> stringResource(R.string.state_charging)
        telemetry.flowState == BatteryFlowState.DISCHARGING -> stringResource(R.string.state_discharging)
        else -> stringResource(R.string.state_standby)
    }

    val etaText = when (telemetry.flowState) {
        BatteryFlowState.CHARGING -> "${Formatters.formatDuration(telemetry.estimatedMinutes)} ${stringResource(R.string.label_remaining_to_full)}"
        BatteryFlowState.DISCHARGING -> "${Formatters.formatDuration(telemetry.estimatedMinutes)} ${stringResource(R.string.label_remaining_autonomy)}"
        BatteryFlowState.STANDBY -> stringResource(R.string.label_system_idle)
    }

    TeslaCard(
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer {
                val s = (1f - (scrollOffsetProvider() / 2400f)).coerceIn(0.95f, 1f)
                scaleX = s
                scaleY = s
            }
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp)
        ) {
            val compactHero = maxWidth < 330.dp
            val ringSize = if (compactHero) 96.dp else 112.dp
            val socFontSize = if (compactHero) 46.sp else 52.sp
            val gapSize = if (compactHero) 14.dp else 18.dp
            val iconSize = if (compactHero) 34.dp else 38.dp
            val strokeWidth = if (compactHero) 10.dp else 12.dp

            Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(gapSize)
            ) {
                // Iconic Apple Watch Battery Ring (draw-phase-only animation)
                Box(
                    modifier = Modifier.size(ringSize),
                    contentAlignment = Alignment.Center
                ) {
                    val trackColor = accent.copy(alpha = 0.14f)
                    val sweepBrush = remember(accent) {
                        Brush.sweepGradient(
                            0.0f to accent.copy(alpha = 0.72f),
                            0.5f to accent,
                            1.0f to accent.copy(alpha = 0.92f)
                        )
                    }
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val stroke = strokeWidth.toPx()
                        val diameter = size.minDimension - stroke
                        val topLeft = Offset(stroke / 2f, stroke / 2f)
                        val arcSize = Size(diameter, diameter)

                        drawArc(
                            color = trackColor,
                            startAngle = -90f,
                            sweepAngle = 360f,
                            useCenter = false,
                            topLeft = topLeft,
                            size = arcSize,
                            style = Stroke(width = stroke, cap = StrokeCap.Round)
                        )

                        val sweep = (animatedSoc / 100f) * 360f
                        drawArc(
                            brush = sweepBrush,
                            startAngle = -90f,
                            sweepAngle = sweep.coerceAtLeast(4f),
                            useCenter = false,
                            topLeft = topLeft,
                            size = arcSize,
                            style = Stroke(width = stroke, cap = StrokeCap.Round)
                        )

                        if (currentFlowState != BatteryFlowState.STANDBY) {
                            val breath = 0.5f + 0.5f * sin(pulsePhase.floatValue)
                            val angleRad = Math.toRadians((-90f + sweep).toDouble())
                            val radius = diameter / 2f
                            val cx = size.width / 2f + (radius * cos(angleRad)).toFloat()
                            val cy = size.height / 2f + (radius * sin(angleRad)).toFloat()
                            drawCircle(
                                color = Color.White.copy(alpha = 0.50f + 0.38f * breath),
                                radius = 3.2.dp.toPx(),
                                center = Offset(cx, cy)
                            )
                        }
                    }

                    Icon(
                        imageVector = Icons.Rounded.Bolt,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier
                            .size(iconSize)
                            .graphicsLayer {
                                val breath = 0.5f + 0.5f * sin(pulsePhase.floatValue)
                                val s = if (currentFlowState == BatteryFlowState.CHARGING) 1f + 0.06f * breath else 1f
                                scaleX = s
                                scaleY = s
                            }
                    )
                }

                // Right typography readout
                Column(modifier = Modifier.weight(1f)) {
                    StatusPill(
                        label = statusText,
                        accentColor = accent,
                        isPulsing = shouldPulse,
                        pulseAlphaProvider = { 0.45f + 0.55f * (0.5f + 0.5f * sin(pulsePhase.floatValue)) }
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(verticalAlignment = Alignment.Bottom) {
                        val displaySoc = animatedSoc.toInt()
                        AnimatedContent(
                            targetState = displaySoc,
                            transitionSpec = {
                                if (targetState > initialState) {
                                    (slideInVertically(tween(220)) { it / 2 } + fadeIn(tween(180))) togetherWith
                                        (slideOutVertically(tween(180)) { -it / 2 } + fadeOut(tween(140)))
                                } else {
                                    (slideInVertically(tween(220)) { -it / 2 } + fadeIn(tween(180))) togetherWith
                                        (slideOutVertically(tween(180)) { it / 2 } + fadeOut(tween(140)))
                                }
                            },
                            label = "apple_soc_roll"
                        ) { value ->
                            Text(
                                text = "$value",
                                style = MaterialTheme.typography.displayLarge.copy(
                                    fontSize = socFontSize,
                                    fontWeight = FontWeight.SemiBold,
                                    letterSpacing = (-2.0).sp
                                ),
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                        Text(
                            text = "%",
                            style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Medium),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.padding(bottom = 8.dp, start = 2.dp)
                        )
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = Formatters.formatSignedPower(animatedPower),
                            style = TelemetryMonoStyle.copy(
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = accent,
                            maxLines = 1,
                            softWrap = false
                        )
                        Text(
                            text = "· ${"%.1f".format(telemetry.energyRemainingKwh)} kWh",
                            style = TelemetryMonoStyle.copy(fontSize = 13.sp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            TeslaBatteryProgressBar(
                socPercent = telemetry.socPercent,
                flowState = telemetry.flowState,
                accentColor = accent
            )

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = etaText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 8.dp)
                )
                Text(
                    text = "${"%.1f".format(telemetry.remainingCapacityAh)} / ${telemetry.nominalCapacityAh.toInt()} Ah",
                    style = TelemetryMonoStyle.copy(fontSize = 12.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    softWrap = false
                )
            }
            }
        }
    }
}
