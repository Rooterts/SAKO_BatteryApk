package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Thermostat
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.model.AppPreferences
import com.example.model.BatteryTelemetry
import com.example.ui.components.CellEqualizerChart
import com.example.ui.components.StatusPill
import com.example.ui.components.TeslaCard
import com.example.ui.theme.AmberEnergy
import com.example.ui.theme.CrimsonFault
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.ElectricEmerald
import com.example.ui.theme.TelemetryMonoStyle
import com.example.ui.util.Formatters

@Composable
fun CellsScreen(
    telemetry: BatteryTelemetry,
    preferences: AppPreferences,
    onNavigateHome: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onNavigateHome)

    val deltaColor = when {
        telemetry.deltaCellMv >= preferences.highDeltaMvThreshold -> CrimsonFault
        telemetry.deltaCellMv >= (preferences.highDeltaMvThreshold * 0.6f).toInt() -> AmberEnergy
        else -> ElectricEmerald
    }
    val deltaLabel = when {
        telemetry.deltaCellMv >= preferences.highDeltaMvThreshold -> stringResource(R.string.cells_health_warning)
        telemetry.balancingCells.isNotEmpty() -> stringResource(R.string.cells_health_watch)
        else -> stringResource(R.string.cells_health_optimal)
    }

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 104.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 10.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.cells_title),
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.onBackground,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${telemetry.cellCount}S LiFePO4 · ${telemetry.firmwareVersion}",
                            style = TelemetryMonoStyle.copy(fontSize = 11.sp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    StatusPill(label = deltaLabel.uppercase(), accentColor = deltaColor)
                }
            }

            // Summary strip: Min / Max / Delta / Avg
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CellStatChip(
                        label = stringResource(R.string.cells_min),
                        value = "${telemetry.minCellMv}",
                        unit = "mV · C${telemetry.minCellIndex + 1}",
                        accent = ElectricCyan,
                        modifier = Modifier.weight(1f)
                    )
                    CellStatChip(
                        label = stringResource(R.string.cells_max),
                        value = "${telemetry.maxCellMv}",
                        unit = "mV · C${telemetry.maxCellIndex + 1}",
                        accent = ElectricEmerald,
                        modifier = Modifier.weight(1f)
                    )
                    CellStatChip(
                        label = stringResource(R.string.cells_delta),
                        value = "${telemetry.deltaCellMv}",
                        unit = "mV",
                        accent = deltaColor,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // Animated Equalizer Bar Chart
            item {
                TeslaCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = stringResource(R.string.cells_equalizer_title).uppercase(),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(end = 8.dp)
                            )
                            if (telemetry.balancingCells.isNotEmpty()) {
                                Text(
                                    text = "${telemetry.balancingCells.size} BAL",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = AmberEnergy,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(14.dp))
                        CellEqualizerChart(
                            cellsMv = telemetry.cellVoltagesMv,
                            balancingCells = telemetry.balancingCells,
                            minCellIdx = telemetry.minCellIndex,
                            maxCellIdx = telemetry.maxCellIndex,
                            avgMv = telemetry.avgCellMv
                        )
                    }
                }
            }

            // 2-column Cell Matrix with live offset & balancing indicator
            item {
                val rows = telemetry.cellVoltagesMv.chunked(2)
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    rows.forEachIndexed { rowIdx, pair ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            pair.forEachIndexed { colIdx, mv ->
                                val cellIdx = rowIdx * 2 + colIdx
                                val isBal = cellIdx in telemetry.balancingCells
                                val diff = mv - telemetry.avgCellMv
                                val accent = when {
                                    isBal -> AmberEnergy
                                    cellIdx == telemetry.maxCellIndex -> ElectricEmerald
                                    cellIdx == telemetry.minCellIndex -> ElectricCyan
                                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                                }
                                CellMatrixTile(
                                    index = cellIdx + 1,
                                    mv = mv,
                                    diffMv = diff,
                                    isBalancing = isBal,
                                    accent = accent,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            if (pair.size == 1) {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }
            }

            // Thermal Probes
            item {
                TeslaCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Thermostat,
                                contentDescription = null,
                                tint = ElectricCyan,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = stringResource(R.string.section_temperatures).uppercase(),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(modifier = Modifier.height(14.dp))
                        telemetry.temperatures.forEachIndexed { idx, probe ->
                            val frac by animateFloatAsState(
                                targetValue = ((probe.celsius - 0f) / 75f).coerceIn(0.05f, 1f),
                                animationSpec = spring(stiffness = Spring.StiffnessLow),
                                label = "temp_bar_$idx"
                            )
                            val tempColor = when {
                                probe.celsius >= preferences.highTempThresholdC -> CrimsonFault
                                probe.celsius >= 45f -> AmberEnergy
                                else -> ElectricEmerald
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = probe.label,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(end = 8.dp)
                                )
                                Text(
                                    text = Formatters.formatTemp(probe.celsius, preferences.useFahrenheit),
                                    style = TelemetryMonoStyle.copy(fontSize = 14.sp),
                                    color = tempColor,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(frac)
                                        .height(6.dp)
                                        .clip(CircleShape)
                                        .background(tempColor)
                                )
                            }
                            if (idx != telemetry.temperatures.lastIndex) {
                                Spacer(modifier = Modifier.height(12.dp))
                            }
                        }
                    }
                }
            }

            // Protection Flags Matrix
            item {
                TeslaCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = stringResource(R.string.section_protection_flags).uppercase(),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        val rows = telemetry.protectionFlags.asFlagPairs().chunked(2)
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            rows.forEach { pair ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    pair.forEach { (label, active) ->
                                        val color = if (active) CrimsonFault else ElectricEmerald
                                        Surface(
                                            modifier = Modifier.weight(1f),
                                            shape = RoundedCornerShape(12.dp),
                                            color = if (active) CrimsonFault.copy(alpha = 0.14f)
                                            else MaterialTheme.colorScheme.surfaceContainerHigh,
                                            border = if (active) BorderStroke(
                                                0.75.dp,
                                                CrimsonFault.copy(alpha = 0.55f)
                                            ) else null
                                        ) {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = 10.dp, vertical = 9.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Text(
                                                    text = label,
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    color = MaterialTheme.colorScheme.onSurface,
                                                    maxLines = 2,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .padding(end = 6.dp)
                                                )
                                                Icon(
                                                    imageVector = if (active) Icons.Rounded.Warning
                                                    else Icons.Rounded.CheckCircle,
                                                    contentDescription = if (active)
                                                        stringResource(R.string.flag_active)
                                                    else stringResource(R.string.flag_ok),
                                                    tint = color,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Pack Health Summary
            item {
                TeslaCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = stringResource(R.string.section_pack_health).uppercase(),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        HealthRow(stringResource(R.string.label_soh), "${"%.1f".format(telemetry.sohPercent)} %")
                        HealthRow(stringResource(R.string.label_cycles), "${telemetry.cycleCount}")
                        HealthRow(
                            stringResource(R.string.metric_energy_stored),
                            "${"%.2f".format(telemetry.energyRemainingKwh)} / ${"%.2f".format(telemetry.energyNominalKwh)} kWh"
                        )
                        HealthRow(
                            stringResource(R.string.label_cell_config),
                            "${telemetry.cellCount}S · ${telemetry.nominalCapacityAh.toInt()} Ah"
                        )
                        HealthRow(stringResource(R.string.label_firmware), telemetry.firmwareVersion)
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(12.dp)) }
        }
    }
}

@Composable
private fun CellStatChip(
    label: String,
    value: String,
    unit: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    TeslaCard(modifier = modifier) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(
                text = label.uppercase(),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = value,
                style = TelemetryMonoStyle.copy(fontSize = 19.sp),
                color = accent,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = unit,
                style = TelemetryMonoStyle.copy(fontSize = 10.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun CellMatrixTile(
    index: Int,
    mv: Int,
    diffMv: Int,
    isBalancing: Boolean,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = if (isBalancing) AmberEnergy.copy(alpha = 0.12f)
        else MaterialTheme.colorScheme.surface,
        border = if (isBalancing) BorderStroke(
            0.75.dp,
            AmberEnergy.copy(alpha = 0.5f)
        ) else null
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "C${index.toString().padStart(2, '0')}",
                    style = TelemetryMonoStyle.copy(fontSize = 11.sp),
                    color = accent,
                    maxLines = 1,
                    softWrap = false
                )
                if (isBalancing) {
                    Surface(
                        shape = CircleShape,
                        color = AmberEnergy.copy(alpha = 0.2f)
                    ) {
                        Text(
                            text = stringResource(R.string.cells_balancing_badge),
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                            color = AmberEnergy,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                        )
                    }
                }
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = "${"%.3f".format(mv / 1000f)} V",
                    style = TelemetryMonoStyle.copy(fontSize = 13.sp),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    softWrap = false
                )
                Text(
                    text = "${if (diffMv >= 0) "+" else ""}$diffMv mV",
                    style = TelemetryMonoStyle.copy(fontSize = 10.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
    }
}

@Composable
private fun HealthRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .weight(1f)
                .padding(end = 10.dp)
        )
        Text(
            text = value,
            style = TelemetryMonoStyle.copy(fontSize = 13.sp),
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
    }
}
