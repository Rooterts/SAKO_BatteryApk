package com.example.ui.screens

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.local.BatteryEventEntity
import com.example.data.local.TelemetrySampleEntity
import com.example.model.AppPreferences
import com.example.model.HistoryMetric
import com.example.model.HistoryRange
import com.example.ui.components.ChartPoint
import com.example.ui.components.InteractiveTelemetryChart
import com.example.ui.components.TeslaCard
import com.example.ui.theme.AmberEnergy
import com.example.ui.theme.CrimsonFault
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.ElectricEmerald
import com.example.ui.theme.TelemetryMonoStyle
import com.example.ui.util.Formatters
import kotlinx.coroutines.launch
import kotlin.math.abs

@Composable
fun HistoryScreen(
    samples: List<TelemetrySampleEntity>,
    events: List<BatteryEventEntity>,
    selectedRange: HistoryRange,
    selectedMetric: HistoryMetric,
    preferences: AppPreferences,
    onSelectRange: (HistoryRange) -> Unit,
    onSelectMetric: (HistoryMetric) -> Unit,
    onClearHistory: () -> Unit,
    onClearEvents: () -> Unit,
    onExportCsv: suspend () -> String,
    onNavigateHome: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onNavigateHome)

    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val chartPoints = remember(samples, selectedMetric, preferences.useFahrenheit) {
        samples.map { s ->
            val value = when (selectedMetric) {
                HistoryMetric.POWER -> s.powerW
                HistoryMetric.SOC -> s.socPercent
                HistoryMetric.VOLTAGE -> s.voltageV
                HistoryMetric.CURRENT -> s.currentA
                HistoryMetric.TEMP -> if (preferences.useFahrenheit) s.tempC * 9f / 5f + 32f else s.tempC
            }
            ChartPoint(s.timestampMs, value)
        }
    }

    val metricColor = when (selectedMetric) {
        HistoryMetric.POWER -> ElectricEmerald
        HistoryMetric.SOC -> ElectricEmerald
        HistoryMetric.VOLTAGE -> ElectricCyan
        HistoryMetric.CURRENT -> ElectricCyan
        HistoryMetric.TEMP -> AmberEnergy
    }
    val metricUnit = if (selectedMetric == HistoryMetric.TEMP && preferences.useFahrenheit) "°F" else selectedMetric.unit

    val peakCharge = remember(samples) { samples.maxOfOrNull { it.powerW }?.coerceAtLeast(0f) ?: 0f }
    val peakDischarge = remember(samples) { samples.minOfOrNull { it.powerW }?.let { abs(it.coerceAtMost(0f)) } ?: 0f }
    val maxDelta = remember(samples) { samples.maxOfOrNull { it.deltaMv } ?: 0 }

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
                    Text(
                        text = stringResource(R.string.history_title),
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 8.dp)
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = {
                                scope.launch {
                                    val csv = onExportCsv()
                                    val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/csv"
                                        putExtra(Intent.EXTRA_SUBJECT, "SAKO Energy Telemetry CSV")
                                        putExtra(Intent.EXTRA_TEXT, csv)
                                    }
                                    context.startActivity(Intent.createChooser(sendIntent, "Exportar CSV"))
                                }
                            },
                            modifier = Modifier.testTag("export_csv_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Share,
                                contentDescription = stringResource(R.string.cd_export_data),
                                tint = MaterialTheme.colorScheme.onBackground
                            )
                        }
                        IconButton(
                            onClick = onClearHistory,
                            modifier = Modifier.testTag("clear_history_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteOutline,
                                contentDescription = stringResource(R.string.action_clear_history),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            // Segmented Time Range Picker (authentic Tesla matte pill selector)
            item {
                TeslaCard(
                    containerColor = MaterialTheme.colorScheme.surface,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        HistoryRange.entries.forEach { range ->
                            val selected = range == selectedRange
                            Surface(
                                modifier = Modifier
                                    .weight(1f)
                                    .minimumInteractiveComponentSize()
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { onSelectRange(range) }
                                    .testTag("range_${range.label}"),
                                shape = RoundedCornerShape(12.dp),
                                color = if (selected) MaterialTheme.colorScheme.surfaceContainerHigh
                                else MaterialTheme.colorScheme.surface
                            ) {
                                Box(
                                    modifier = Modifier.padding(horizontal = 2.dp, vertical = 10.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = range.label,
                                        style = TelemetryMonoStyle.copy(fontSize = 13.sp),
                                        color = if (selected) MaterialTheme.colorScheme.onBackground
                                        else MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Metric Selector Pills (minimal Tesla white selection)
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    HistoryMetric.entries.forEach { metric ->
                        val selected = metric == selectedMetric
                        Surface(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(CircleShape)
                                .clickable { onSelectMetric(metric) }
                                .testTag("metric_${metric.name.lowercase()}"),
                            shape = CircleShape,
                            color = if (selected) MaterialTheme.colorScheme.onBackground
                            else MaterialTheme.colorScheme.surface
                        ) {
                            Text(
                                text = metric.label,
                                style = MaterialTheme.typography.labelLarge,
                                color = if (selected) MaterialTheme.colorScheme.background
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                            )
                        }
                    }
                }
            }

            // Main Interactive Curve Card
            item {
                TeslaCard(modifier = Modifier.fillMaxWidth()) {
                    Box(modifier = Modifier.padding(16.dp)) {
                        InteractiveTelemetryChart(
                            points = chartPoints,
                            unit = metricUnit,
                            accentColor = metricColor
                        )
                    }
                }
            }

            // Session Statistics Strip
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    HistoryStatTile(
                        label = stringResource(R.string.stats_peak_charge),
                        value = Formatters.formatPower(peakCharge),
                        color = ElectricEmerald,
                        modifier = Modifier.weight(1f)
                    )
                    HistoryStatTile(
                        label = stringResource(R.string.stats_peak_discharge),
                        value = Formatters.formatPower(peakDischarge),
                        color = ElectricCyan,
                        modifier = Modifier.weight(1f)
                    )
                    HistoryStatTile(
                        label = stringResource(R.string.stats_max_delta),
                        value = "$maxDelta mV",
                        color = if (maxDelta >= preferences.highDeltaMvThreshold) CrimsonFault else AmberEnergy,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // Events Header
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.section_events).uppercase(),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 8.dp)
                    )
                    if (events.isNotEmpty()) {
                        TextButton(onClick = onClearEvents) {
                            Text(
                                text = stringResource(R.string.action_clear_console),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            if (events.isEmpty()) {
                item {
                    TeslaCard(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = stringResource(R.string.empty_events),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }
            } else {
                items(events, key = { it.id }) { event ->
                    val color = when (event.severity) {
                        "CRITICAL" -> CrimsonFault
                        "WARNING" -> AmberEnergy
                        else -> ElectricEmerald
                    }
                    TeslaCard(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(color.copy(alpha = 0.14f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (event.severity == "INFO") Icons.Rounded.Info
                                    else Icons.Rounded.WarningAmber,
                                    contentDescription = null,
                                    tint = color,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = event.title,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = event.detail,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(
                                text = Formatters.formatTime(event.timestampMs),
                                style = TelemetryMonoStyle.copy(fontSize = 10.sp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(12.dp)) }
        }
    }
}

@Composable
private fun HistoryStatTile(
    label: String,
    value: String,
    color: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier
) {
    TeslaCard(modifier = modifier) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(
                text = label.uppercase(),
                style = MaterialTheme.typography.labelMedium.copy(fontSize = 10.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = value,
                style = TelemetryMonoStyle.copy(fontSize = 14.sp),
                color = color,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
