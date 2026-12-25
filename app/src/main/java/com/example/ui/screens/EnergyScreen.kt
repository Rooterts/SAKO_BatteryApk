package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.BluetoothConnected
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.ElectricBolt
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Thermostat
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.model.AppPreferences
import com.example.model.BatteryTelemetry
import com.example.model.ConnectionState
import com.example.model.MosfetToggleRequest
import com.example.model.SimScenario
import com.example.ui.components.EnergyFlowCard
import com.example.ui.components.StatusPill
import com.example.ui.components.TeslaBatteryHero
import com.example.ui.components.TeslaCard
import com.example.ui.components.TeslaListRow
import com.example.ui.components.TeslaQuickAction
import com.example.ui.theme.AppleBlueLight
import com.example.ui.theme.AppleGreenLight
import com.example.ui.theme.AppleIndigo
import com.example.ui.theme.AppleOrangeLight
import com.example.ui.theme.AppleRedLight
import com.example.ui.util.Formatters

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EnergyScreen(
    telemetry: BatteryTelemetry,
    connectionState: ConnectionState,
    preferences: AppPreferences,
    activeScenario: SimScenario,
    onSelectScenario: (SimScenario) -> Unit,
    onRequestMosfet: (MosfetToggleRequest) -> Unit,
    onToggleDarkTheme: (Boolean) -> Unit,
    onOpenCells: () -> Unit,
    onOpenBleSettings: () -> Unit,
    onDisconnectBle: () -> Unit,
    onReconnect: () -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val listState = rememberLazyListState()
    val heroScrollOffset by remember {
        derivedStateOf {
            if (listState.firstVisibleItemIndex == 0) listState.firstVisibleItemScrollOffset.toFloat()
            else 600f
        }
    }

    val (badgeLabel, badgeColor) = when (connectionState) {
        ConnectionState.CONNECTED -> stringResource(R.string.status_connected) to AppleGreenLight
        ConnectionState.CONNECTING -> stringResource(R.string.status_connecting) to AppleBlueLight
        ConnectionState.SCANNING -> stringResource(R.string.status_scanning) to AppleBlueLight
        ConnectionState.SIMULATION -> stringResource(R.string.status_simulation) to AppleOrangeLight
        ConnectionState.DISCONNECTED -> stringResource(R.string.status_disconnected) to MaterialTheme.colorScheme.onSurfaceVariant
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 104.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Authentic Apple iOS Large Title Header
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 10.dp)
                    ) {
                        Text(
                            text = telemetry.deviceName,
                            style = MaterialTheme.typography.headlineMedium.copy(
                                fontSize = 26.sp,
                                lineHeight = 30.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = (-0.7).sp
                            ),
                            color = MaterialTheme.colorScheme.onBackground,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                            itemVerticalAlignment = Alignment.CenterVertically
                        ) {
                            StatusPill(
                                label = badgeLabel,
                                accentColor = badgeColor
                            )
                            Text(
                                text = if (connectionState == ConnectionState.DISCONNECTED && !telemetry.isSimulated && telemetry.packVoltage > 0f) {
                                    "${stringResource(R.string.label_last_reading)} · ${Formatters.formatShortTime(telemetry.lastUpdatedMs)}"
                                } else {
                                    "${telemetry.cellCount}S · ${telemetry.nominalCapacityAh.toInt()} Ah"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        IconButton(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onToggleDarkTheme(!preferences.useDarkTheme)
                            },
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.surface)
                                .testTag("header_theme_toggle")
                        ) {
                            Icon(
                                imageVector = if (preferences.useDarkTheme) Icons.Rounded.LightMode
                                else Icons.Rounded.DarkMode,
                                contentDescription = stringResource(R.string.cd_toggle_theme),
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(20.dp)
                            )
                        }

                        IconButton(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                if (connectionState == ConnectionState.CONNECTED) onDisconnectBle()
                                else onOpenBleSettings()
                            },
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(
                                    if (connectionState == ConnectionState.CONNECTED)
                                        AppleGreenLight.copy(alpha = 0.16f)
                                    else MaterialTheme.colorScheme.surface
                                )
                                .testTag("header_ble_button")
                        ) {
                            Icon(
                                imageVector = if (connectionState == ConnectionState.CONNECTED)
                                    Icons.Rounded.BluetoothConnected else Icons.Rounded.Bluetooth,
                                contentDescription = stringResource(R.string.cd_bluetooth_status),
                                tint = if (connectionState == ConnectionState.CONNECTED) AppleGreenLight
                                else AppleBlueLight,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }

            // Protection Alert Banner
            item {
                AnimatedVisibility(
                    visible = telemetry.protectionFlags.hasAnyAlert || telemetry.maxTempCelsius >= preferences.highTempThresholdC,
                    enter = fadeIn(tween(240)) + expandVertically(spring(stiffness = Spring.StiffnessMediumLow)),
                    exit = fadeOut(tween(180)) + shrinkVertically()
                ) {
                    val alertText = telemetry.protectionFlags.activeLabels()
                        .ifEmpty { listOf("Temperatura alta: ${Formatters.formatTemp(telemetry.maxTempCelsius, preferences.useFahrenheit)}") }
                        .joinToString(" · ")
                    TeslaCard(
                        containerColor = AppleRedLight.copy(alpha = 0.13f),
                        borderColor = AppleRedLight.copy(alpha = 0.38f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.WarningAmber,
                                contentDescription = stringResource(R.string.cd_alert_icon),
                                tint = AppleRedLight,
                                modifier = Modifier.size(22.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.state_protection),
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = AppleRedLight,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = alertText,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 3,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }

            // Quick Reconnect Banner (shows cleanly when disconnected from a real battery)
            item {
                AnimatedVisibility(
                    visible = connectionState == ConnectionState.DISCONNECTED && !telemetry.isSimulated,
                    enter = fadeIn(tween(220)) + expandVertically(spring(stiffness = Spring.StiffnessMediumLow)),
                    exit = fadeOut(tween(160)) + shrinkVertically()
                ) {
                    TeslaCard(
                        containerColor = AppleBlueLight.copy(alpha = 0.10f),
                        borderColor = AppleBlueLight.copy(alpha = 0.28f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        val fontScale = LocalDensity.current.fontScale
                        BoxWithConstraints(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp)
                        ) {
                            val stackVertically = maxWidth < 310.dp || fontScale > 1.25f
                            val infoContent: @Composable (Modifier) -> Unit = { m ->
                                Row(
                                    modifier = m,
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Bluetooth,
                                        contentDescription = null,
                                        tint = AppleBlueLight,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = stringResource(R.string.reconnect_banner_title),
                                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = stringResource(R.string.reconnect_banner_subtitle),
                                            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 12.sp),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                            val reconnectButton: @Composable (Modifier) -> Unit = { m ->
                                Button(
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onReconnect()
                                    },
                                    shape = CircleShape,
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = AppleBlueLight,
                                        contentColor = androidx.compose.ui.graphics.Color.White
                                    ),
                                    modifier = m.testTag("quick_reconnect_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Refresh,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.size(6.dp))
                                    Text(
                                        text = stringResource(R.string.action_reconnect),
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            if (stackVertically) {
                                Column(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    infoContent(Modifier.fillMaxWidth())
                                    reconnectButton(Modifier.fillMaxWidth())
                                }
                            } else {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    infoContent(Modifier.weight(1f))
                                    reconnectButton(Modifier)
                                }
                            }
                        }
                    }
                }
            }

            // Apple Watch / iOS Home Battery Widget Hero
            item(key = "hero") {
                TeslaBatteryHero(
                    telemetry = telemetry,
                    lowSocThreshold = preferences.lowSocThreshold,
                    scrollOffsetProvider = { heroScrollOffset }
                )
            }

            // Apple Home 2×2 Control Tiles
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        TeslaQuickAction(
                            icon = Icons.Rounded.PowerSettingsNew,
                            label = stringResource(R.string.mosfet_charge),
                            subtitle = if (telemetry.chargeMosEnabled) "Activo" else "Cortado",
                            active = telemetry.chargeMosEnabled,
                            accentColor = AppleGreenLight,
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                onRequestMosfet(MosfetToggleRequest.Charge(!telemetry.chargeMosEnabled))
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("mosfet_charge_toggle")
                        )
                        TeslaQuickAction(
                            icon = Icons.Rounded.Bolt,
                            label = stringResource(R.string.mosfet_discharge),
                            subtitle = if (telemetry.dischargeMosEnabled) "Activo" else "Cortado",
                            active = telemetry.dischargeMosEnabled,
                            accentColor = AppleBlueLight,
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                onRequestMosfet(MosfetToggleRequest.Discharge(!telemetry.dischargeMosEnabled))
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("mosfet_discharge_toggle")
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        TeslaQuickAction(
                            icon = Icons.Rounded.GridView,
                            label = stringResource(R.string.nav_cells),
                            subtitle = "Δ ${telemetry.deltaCellMv} mV",
                            active = telemetry.balancingCells.isNotEmpty(),
                            accentColor = AppleOrangeLight,
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onOpenCells()
                            },
                            modifier = Modifier.weight(1f)
                        )
                        TeslaQuickAction(
                            icon = if (connectionState == ConnectionState.CONNECTED)
                                Icons.Rounded.BluetoothConnected else Icons.Rounded.Bluetooth,
                            label = "Bluetooth",
                            subtitle = if (connectionState == ConnectionState.CONNECTED) "Enlazado" else "Buscar",
                            active = connectionState == ConnectionState.CONNECTED,
                            accentColor = AppleBlueLight,
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                if (connectionState == ConnectionState.CONNECTED) onDisconnectBle()
                                else onOpenBleSettings()
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // Spatial Curved Energy Flow Card
            item {
                EnergyFlowCard(telemetry = telemetry)
            }

            // Apple Settings Inset Grouped Telemetry List
            item {
                TeslaCard(modifier = Modifier.fillMaxWidth()) {
                    Column {
                        TeslaListRow(
                            icon = Icons.Rounded.ElectricBolt,
                            label = stringResource(R.string.metric_voltage),
                            subtitle = "Promedio ${telemetry.avgCellMv} mV · Δ ${telemetry.deltaCellMv} mV",
                            value = "${"%.2f".format(telemetry.packVoltage)} V",
                            iconTint = AppleGreenLight,
                            valueColor = MaterialTheme.colorScheme.onSurface
                        )
                        TeslaListRow(
                            icon = Icons.Rounded.Bolt,
                            label = stringResource(R.string.metric_current),
                            subtitle = Formatters.formatSignedPower(telemetry.powerWatts),
                            value = "${if (telemetry.currentAmps > 0.05f) "+" else ""}${"%.1f".format(telemetry.currentAmps)} A",
                            iconTint = AppleBlueLight,
                            valueColor = when {
                                telemetry.currentAmps > 0.4f -> AppleGreenLight
                                telemetry.currentAmps < -0.4f -> AppleBlueLight
                                else -> MaterialTheme.colorScheme.onSurface
                            }
                        )
                        TeslaListRow(
                            icon = Icons.Rounded.Thermostat,
                            label = stringResource(R.string.metric_temperature),
                            subtitle = "Media ${Formatters.formatTemp(telemetry.avgTempCelsius, preferences.useFahrenheit)}",
                            value = Formatters.formatTemp(telemetry.maxTempCelsius, preferences.useFahrenheit),
                            iconTint = AppleOrangeLight,
                            valueColor = when {
                                telemetry.maxTempCelsius >= preferences.highTempThresholdC -> AppleRedLight
                                telemetry.maxTempCelsius >= 45f -> AppleOrangeLight
                                else -> MaterialTheme.colorScheme.onSurface
                            }
                        )
                        TeslaListRow(
                            icon = Icons.Rounded.Speed,
                            label = stringResource(R.string.metric_capacity),
                            subtitle = "SOH ${"%.0f".format(telemetry.sohPercent)}% · ${telemetry.cycleCount} ciclos",
                            value = "${"%.1f".format(telemetry.remainingCapacityAh)} Ah",
                            iconTint = AppleIndigo,
                            valueColor = MaterialTheme.colorScheme.onSurface,
                            showDivider = false
                        )
                    }
                }
            }

            // Simulation Scenario Pills (visible only in Simulation Mode)
            if (connectionState == ConnectionState.SIMULATION) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = stringResource(R.string.label_demo_scenarios).uppercase(),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 8.dp)
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            SimScenario.entries.forEach { scenario ->
                                val selected = scenario == activeScenario
                                val bg by animateColorAsState(
                                    if (selected) AppleBlueLight else MaterialTheme.colorScheme.surface,
                                    tween(220),
                                    label = "ios_sc_bg"
                                )
                                val fg by animateColorAsState(
                                    if (selected) androidx.compose.ui.graphics.Color.White
                                    else MaterialTheme.colorScheme.onSurface,
                                    tween(220),
                                    label = "ios_sc_fg"
                                )
                                Surface(
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .clip(CircleShape)
                                        .clickable {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            onSelectScenario(scenario)
                                        }
                                        .testTag("scenario_${scenario.name.lowercase()}"),
                                    shape = CircleShape,
                                    color = bg
                                ) {
                                    Text(
                                        text = scenarioLabel(scenario),
                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                        color = fg,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                                    )
                                }
                            }
                        }
                        Text(
                            text = stringResource(R.string.simulation_notice),
                            style = MaterialTheme.typography.labelMedium.copy(fontSize = 11.sp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 8.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun scenarioLabel(scenario: SimScenario): String = when (scenario) {
    SimScenario.SOLAR_CHARGE -> stringResource(R.string.scenario_solar_charge)
    SimScenario.HOME_DISCHARGE -> stringResource(R.string.scenario_home_discharge)
    SimScenario.HEAVY_LOAD -> stringResource(R.string.scenario_heavy_load)
    SimScenario.BALANCING -> stringResource(R.string.scenario_balancing)
    SimScenario.STANDBY -> stringResource(R.string.scenario_standby)
    SimScenario.TEMP_ALERT -> stringResource(R.string.scenario_temp_alert)
}
