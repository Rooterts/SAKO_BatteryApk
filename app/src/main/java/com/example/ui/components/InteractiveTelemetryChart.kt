package com.example.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.theme.TelemetryMonoStyle
import com.example.ui.util.Formatters

data class ChartPoint(
    val timestampMs: Long,
    val value: Float
)

@Composable
fun InteractiveTelemetryChart(
    points: List<ChartPoint>,
    unit: String,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    var scrubIndex by remember(points.size) { mutableStateOf<Int?>(null) }

    if (points.size < 2) {
        Box(
            modifier = modifier
                .fillMaxWidth()
                .height(220.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = stringResource(R.string.empty_history),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        return
    }

    val minVal = remember(points) { points.minOf { it.value } }
    val maxVal = remember(points) { points.maxOf { it.value } }
    val range = (maxVal - minVal).takeIf { it > 0.01f } ?: 1f
    val padMin = minVal - range * 0.12f
    val padMax = maxVal + range * 0.12f
    val padRange = (padMax - padMin).coerceAtLeast(0.1f)

    val gridColor = MaterialTheme.colorScheme.outlineVariant
    val dashEffect = remember { PathEffect.dashPathEffect(floatArrayOf(6f, 8f), 0f) }
    val activePoint = scrubIndex?.let { points.getOrNull(it) } ?: points.last()

    val animatedLatest by animateFloatAsState(
        targetValue = activePoint.value,
        animationSpec = tween(180),
        label = "chart_val"
    )

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Bottom
        ) {
            Row(
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = if (unit == "V") "%.2f".format(animatedLatest) else "%.1f".format(animatedLatest),
                    style = TelemetryMonoStyle.copy(fontSize = 26.sp),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = unit,
                    style = MaterialTheme.typography.labelLarge,
                    color = accentColor,
                    modifier = Modifier.padding(bottom = 3.dp)
                )
            }
            Text(
                text = if (scrubIndex != null) {
                    Formatters.formatTime(activePoint.timestampMs)
                } else {
                    stringResource(R.string.hint_scrub_chart)
                },
                style = if (scrubIndex != null) TelemetryMonoStyle.copy(fontSize = 12.sp)
                else MaterialTheme.typography.labelMedium,
                color = if (scrubIndex != null) accentColor else MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.End,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 12.dp)
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(190.dp)
                .pointerInput(points) {
                    detectTapGestures { offset ->
                        val idx = ((offset.x / size.width) * (points.size - 1))
                            .toInt()
                            .coerceIn(0, points.lastIndex)
                        scrubIndex = idx
                    }
                }
                .pointerInput(points) {
                    detectHorizontalDragGestures(
                        onDragEnd = { scrubIndex = null },
                        onDragCancel = { scrubIndex = null },
                        onHorizontalDrag = { change, _ ->
                            val idx = ((change.position.x / size.width) * (points.size - 1))
                                .toInt()
                                .coerceIn(0, points.lastIndex)
                            scrubIndex = idx
                        }
                    )
                }
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val h = size.height
                val w = size.width
                val stepX = w / (points.size - 1).coerceAtLeast(1)

                // Horizontal dashed gridlines
                for (row in 0..3) {
                    val y = h * (row / 3f)
                    drawLine(
                        color = gridColor.copy(alpha = 0.45f),
                        start = Offset(0f, y),
                        end = Offset(w, y),
                        strokeWidth = 1.dp.toPx(),
                        pathEffect = dashEffect
                    )
                }

                // Zero reference line when dataset crosses zero (e.g., Power / Current)
                if (padMin < 0f && padMax > 0f) {
                    val zeroY = h - ((0f - padMin) / padRange) * h
                    drawLine(
                        color = gridColor.copy(alpha = 0.9f),
                        start = Offset(0f, zeroY),
                        end = Offset(w, zeroY),
                        strokeWidth = 1.2.dp.toPx()
                    )
                }

                val coords = points.mapIndexed { idx, pt ->
                    val x = idx * stepX
                    val y = h - ((pt.value - padMin) / padRange) * h
                    Offset(x, y)
                }

                // Smooth cubic Bézier line & fill path
                val linePath = Path().apply {
                    moveTo(coords.first().x, coords.first().y)
                    for (i in 0 until coords.lastIndex) {
                        val c0 = coords[i]
                        val c1 = coords[i + 1]
                        val midX = (c0.x + c1.x) / 2f
                        cubicTo(midX, c0.y, midX, c1.y, c1.x, c1.y)
                    }
                }
                val fillPath = Path().apply {
                    addPath(linePath)
                    lineTo(coords.last().x, h)
                    lineTo(coords.first().x, h)
                    close()
                }

                drawPath(
                    path = fillPath,
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            accentColor.copy(alpha = 0.30f),
                            accentColor.copy(alpha = 0.0f)
                        ),
                        startY = 0f,
                        endY = h
                    )
                )

                drawPath(
                    path = linePath,
                    color = accentColor,
                    style = Stroke(width = 2.4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                )

                // Active / scrubbed marker
                val markerIdx = scrubIndex ?: coords.lastIndex
                val marker = coords[markerIdx]
                drawLine(
                    color = accentColor.copy(alpha = 0.45f),
                    start = Offset(marker.x, 0f),
                    end = Offset(marker.x, h),
                    strokeWidth = 1.dp.toPx()
                )
                drawCircle(
                    color = accentColor.copy(alpha = 0.24f),
                    radius = 10.dp.toPx(),
                    center = marker
                )
                drawCircle(
                    color = accentColor,
                    radius = 5.5.dp.toPx(),
                    center = marker
                )
                drawCircle(
                    color = Color.White,
                    radius = 2.6.dp.toPx(),
                    center = marker
                )
            }
        }

        Spacer(modifier = Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = Formatters.formatShortTime(points.first().timestampMs),
                style = TelemetryMonoStyle.copy(fontSize = 10.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                softWrap = false
            )
            Text(
                text = "${"%.1f".format(minVal)} – ${"%.1f".format(maxVal)} $unit",
                style = TelemetryMonoStyle.copy(fontSize = 10.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 6.dp)
            )
            Text(
                text = Formatters.formatShortTime(points.last().timestampMs),
                style = TelemetryMonoStyle.copy(fontSize = 10.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}
