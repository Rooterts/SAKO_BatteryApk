package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.WbSunny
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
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
import com.example.ui.theme.TelemetryMonoStyle
import com.example.ui.util.Formatters

@Composable
fun EnergyFlowCard(
    telemetry: BatteryTelemetry,
    modifier: Modifier = Modifier
) {
    val isCharging = telemetry.flowState == BatteryFlowState.CHARGING
    val isDischarging = telemetry.flowState == BatteryFlowState.DISCHARGING

    val inputWatts = if (isCharging) telemetry.absPowerWatts else 0f
    val loadWatts = if (isDischarging) telemetry.absPowerWatts else 0f

    val flowPhase = remember { mutableFloatStateOf(0f) }
    val normalizedRate = (0.32f + telemetry.absPowerWatts / 2500f).coerceIn(0.32f, 1.35f)
    val flowing = isCharging || isDischarging
    val lifecycleOwner = LocalLifecycleOwner.current

    LaunchedEffect(flowing, normalizedRate, lifecycleOwner) {
        if (!flowing) return@LaunchedEffect
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            var lastNs = 0L
            while (true) {
                withFrameNanos { nowNs ->
                    if (lastNs != 0L) {
                        val dt = ((nowNs - lastNs) / 1_000_000_000f).coerceAtMost(0.05f)
                        flowPhase.floatValue = (flowPhase.floatValue + dt * normalizedRate * 0.62f) % 1f
                    }
                    lastNs = nowNs
                }
            }
        }
    }

    val solarAccent by animateColorAsState(
        if (isCharging) AppleOrangeLight else MaterialTheme.colorScheme.outline,
        tween(380),
        label = "apple_solar"
    )
    val batteryAccent by animateColorAsState(
        if (flowing) AppleGreenLight else MaterialTheme.colorScheme.outline,
        tween(380),
        label = "apple_bat"
    )
    val loadAccent by animateColorAsState(
        if (isDischarging) AppleBlueLight else MaterialTheme.colorScheme.outline,
        tween(380),
        label = "apple_load"
    )
    val separatorColor = MaterialTheme.colorScheme.outlineVariant

    TeslaCard(modifier = modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 18.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.label_energy_flow),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 8.dp)
                )
                Text(
                    text = "${"%.2f".format(telemetry.packVoltage)} V · ${"%.1f".format(telemetry.currentAmps)} A",
                    style = TelemetryMonoStyle.copy(fontSize = 12.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    softWrap = false
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(194.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .drawWithCache {
                            val w = size.width
                            val h = size.height

                            val solarPos = Offset(w * 0.50f, 34.dp.toPx())
                            val batPos = Offset(w * 0.19f, h - 62.dp.toPx())
                            val loadPos = Offset(w * 0.81f, h - 62.dp.toPx())

                            val solarToBat = Path().apply {
                                moveTo(solarPos.x - 24.dp.toPx(), solarPos.y + 20.dp.toPx())
                                cubicTo(
                                    w * 0.25f, h * 0.28f,
                                    batPos.x, h * 0.42f,
                                    batPos.x + 6.dp.toPx(), batPos.y - 26.dp.toPx()
                                )
                            }
                            val batToLoad = Path().apply {
                                moveTo(batPos.x + 30.dp.toPx(), batPos.y)
                                cubicTo(
                                    w * 0.42f, batPos.y + 18.dp.toPx(),
                                    w * 0.58f, loadPos.y + 18.dp.toPx(),
                                    loadPos.x - 30.dp.toPx(), loadPos.y
                                )
                            }

                            val solarMeasure = PathMeasure().apply { setPath(solarToBat, false) }
                            val loadMeasure = PathMeasure().apply { setPath(batToLoad, false) }
                            val baseStroke = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
                            val activeStroke = Stroke(width = 2.8.dp.toPx(), cap = StrokeCap.Round)
                            val solarBrush = Brush.verticalGradient(
                                colors = listOf(AppleOrangeLight.copy(alpha = 0.65f), AppleGreenLight.copy(alpha = 0.72f))
                            )
                            val loadBrush = Brush.horizontalGradient(
                                colors = listOf(AppleGreenLight.copy(alpha = 0.65f), AppleBlueLight.copy(alpha = 0.78f))
                            )

                            onDrawBehind {
                                drawPath(path = solarToBat, color = separatorColor, style = baseStroke)
                                drawPath(path = batToLoad, color = separatorColor, style = baseStroke)

                                if (isCharging) {
                                    drawPath(path = solarToBat, brush = solarBrush, style = activeStroke)
                                    drawAppleComet(solarMeasure, flowPhase.floatValue, AppleOrangeLight, AppleGreenLight)
                                }
                                if (isDischarging) {
                                    drawPath(path = batToLoad, brush = loadBrush, style = activeStroke)
                                    drawAppleComet(loadMeasure, flowPhase.floatValue, AppleGreenLight, AppleBlueLight)
                                }
                            }
                        }
                )

                AppleFlowNode(
                    icon = Icons.Rounded.WbSunny,
                    label = stringResource(R.string.flow_solar_input),
                    value = Formatters.formatPower(inputWatts),
                    accent = solarAccent,
                    active = isCharging,
                    modifier = Modifier.align(Alignment.TopCenter)
                )
                AppleFlowNode(
                    icon = Icons.Rounded.BatteryChargingFull,
                    label = stringResource(R.string.flow_battery),
                    value = "${telemetry.socPercent.toInt()}%",
                    accent = batteryAccent,
                    active = flowing,
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(start = 10.dp)
                )
                AppleFlowNode(
                    icon = Icons.Rounded.Home,
                    label = stringResource(R.string.flow_load_output),
                    value = Formatters.formatPower(loadWatts),
                    accent = loadAccent,
                    active = isDischarging,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = 10.dp)
                )
            }
        }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawAppleComet(
    measure: PathMeasure,
    phase: Float,
    startColor: Color,
    endColor: Color
) {
    val len = measure.length
    if (len <= 0f) return

    val beads = 2
    val tailSteps = 6
    val tailSpan = 0.18f
    for (b in 0 until beads) {
        val head = (phase + b.toFloat() / beads) % 1f
        for (s in tailSteps downTo 0) {
            val f = s.toFloat() / tailSteps
            val p = (head - f * tailSpan + 1f) % 1f
            val pt = measure.getPosition(p * len)
            val c = Color(
                red = startColor.red + (endColor.red - startColor.red) * p,
                green = startColor.green + (endColor.green - startColor.green) * p,
                blue = startColor.blue + (endColor.blue - startColor.blue) * p,
                alpha = (1f - f) * (1f - f) * if (s == 0) 1f else 0.72f
            )
            drawCircle(
                color = c,
                radius = (2.0f + (1f - f) * 2.8f).dp.toPx(),
                center = pt
            )
        }
    }
}

@Composable
private fun AppleFlowNode(
    icon: ImageVector,
    label: String,
    value: String,
    accent: Color,
    active: Boolean,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.widthIn(min = 84.dp, max = 112.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
                .background(if (active) accent else MaterialTheme.colorScheme.surfaceContainerHigh),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (active) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(22.dp)
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = value,
            style = TelemetryMonoStyle.copy(fontSize = 14.sp, fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(fontSize = 10.sp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
    }
}
