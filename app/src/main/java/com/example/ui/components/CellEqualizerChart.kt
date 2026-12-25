package com.example.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.example.ui.theme.AmberEnergy
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.ElectricEmerald
import com.example.ui.theme.TelemetryMonoStyle
import kotlin.math.PI
import kotlin.math.sin

@Composable
fun CellEqualizerChart(
    cellsMv: List<Int>,
    balancingCells: Set<Int>,
    minCellIdx: Int,
    maxCellIdx: Int,
    avgMv: Int,
    modifier: Modifier = Modifier
) {
    if (cellsMv.isEmpty()) return

    val minScale = remember(cellsMv) { (cellsMv.min() - 25).coerceAtLeast(2500) }
    val maxScale = remember(cellsMv) { (cellsMv.max() + 25).coerceAtMost(3750) }
    val span = (maxScale - minScale).coerceAtLeast(50)

    val pulsePhase = remember { mutableFloatStateOf(0f) }
    val hasBalancing = balancingCells.isNotEmpty()
    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(hasBalancing, lifecycleOwner) {
        if (!hasBalancing) return@LaunchedEffect
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            var lastNs = 0L
            while (true) {
                withFrameNanos { nowNs ->
                    if (lastNs != 0L) {
                        val dt = ((nowNs - lastNs) / 1_000_000_000f).coerceAtMost(0.05f)
                        pulsePhase.floatValue = (pulsePhase.floatValue + dt * 3.1f) % (2f * PI.toFloat())
                    }
                    lastNs = nowNs
                }
            }
        }
    }

    val animatedFractions = cellsMv.mapIndexed { idx, mv ->
        val target = ((mv - minScale).toFloat() / span.toFloat()).coerceIn(0.08f, 1f)
        val anim by animateFloatAsState(
            targetValue = target,
            animationSpec = spring(dampingRatio = 0.86f, stiffness = Spring.StiffnessVeryLow),
            label = "cell_bar_$idx"
        )
        anim
    }

    val wellColor = MaterialTheme.colorScheme.surfaceContainerHigh
    val avgLineColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
    val maxHighlightColor = MaterialTheme.colorScheme.primary
    val dashEffect = remember { PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f) }

    Column(modifier = modifier.fillMaxWidth()) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(144.dp)
        ) {
            val count = animatedFractions.size
            val gap = if (count > 12) 4.dp.toPx() else 8.dp.toPx()
            val barWidth = ((size.width - gap * (count - 1)) / count).coerceAtLeast(4.dp.toPx())
            val radius = CornerRadius(5.dp.toPx(), 5.dp.toPx())
            val pulseAlpha = if (hasBalancing) 0.62f + 0.38f * (0.5f + 0.5f * sin(pulsePhase.floatValue)) else 1f

            for (i in 0 until count) {
                val x = i * (barWidth + gap)
                drawRoundRect(
                    color = wellColor,
                    topLeft = Offset(x, 0f),
                    size = Size(barWidth, size.height),
                    cornerRadius = radius
                )

                val frac = animatedFractions[i]
                val barH = frac * size.height
                val barY = size.height - barH

                val isBalancing = i in balancingCells
                val topColor = when {
                    isBalancing -> AmberEnergy.copy(alpha = pulseAlpha)
                    i == maxCellIdx -> maxHighlightColor
                    i == minCellIdx -> ElectricCyan
                    else -> ElectricEmerald
                }
                val bottomColor = when {
                    isBalancing -> AmberEnergy.copy(alpha = pulseAlpha * 0.55f)
                    i == maxCellIdx -> maxHighlightColor.copy(alpha = 0.65f)
                    i == minCellIdx -> ElectricCyan.copy(alpha = 0.55f)
                    else -> ElectricEmerald.copy(alpha = 0.60f)
                }

                drawRoundRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(topColor, bottomColor),
                        startY = barY,
                        endY = size.height
                    ),
                    topLeft = Offset(x, barY),
                    size = Size(barWidth, barH),
                    cornerRadius = radius
                )
            }

            val avgFrac = ((avgMv - minScale).toFloat() / span.toFloat()).coerceIn(0f, 1f)
            val avgY = size.height - avgFrac * size.height
            drawLine(
                color = avgLineColor,
                start = Offset(0f, avgY),
                end = Offset(size.width, avgY),
                strokeWidth = 0.9.dp.toPx(),
                pathEffect = dashEffect
            )
        }

        Spacer(modifier = Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "C1",
                style = TelemetryMonoStyle.copy(fontSize = 10.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                softWrap = false
            )
            Text(
                text = "AVG $avgMv mV",
                style = TelemetryMonoStyle.copy(fontSize = 10.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "C${cellsMv.size}",
                style = TelemetryMonoStyle.copy(fontSize = 10.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}
