package com.example.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.BluetoothSearching
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.SignalCellularAlt
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import android.widget.Toast
import com.example.widget.SakoWidgetUpdater
import com.example.R
import com.example.data.local.SavedBatteryEntity
import com.example.model.AppPreferences
import com.example.model.BmsProtocol
import com.example.model.ConnectionState
import com.example.model.ConsoleLogEntry
import com.example.model.ScannedBleDevice
import com.example.ui.components.TeslaCard
import com.example.ui.theme.AmberEnergy
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.ElectricEmerald
import com.example.ui.theme.TelemetryMonoStyle
import com.example.ui.util.Formatters

@Composable
fun SettingsScreen(
    connectionState: ConnectionState,
    hasBleHardware: Boolean,
    hasBlePermissions: Boolean,
    isBluetoothEnabled: Boolean,
    scannedDevices: List<ScannedBleDevice>,
    savedBatteries: List<SavedBatteryEntity>,
    preferences: AppPreferences,
    consoleLogs: List<ConsoleLogEntry>,
    onStartScan: () -> Unit,
    onStopScan: () -> Unit,
    onConnectDevice: (address: String, name: String) -> Unit,
    onDisconnectBle: () -> Unit,
    onDeleteSavedBattery: (address: String) -> Unit,
    onSetSimulationMode: (Boolean) -> Unit,
    onSetUseFahrenheit: (Boolean) -> Unit,
    onSetDarkTheme: (Boolean) -> Unit,
    onSetAutoConnect: (Boolean) -> Unit,
    onSetProtocol: (BmsProtocol) -> Unit,
    onSetPollingInterval: (Long) -> Unit,
    onSetFilterBmsOnly: (Boolean) -> Unit,
    onSetLowSocThreshold: (Int) -> Unit,
    onSetHighTempThreshold: (Int) -> Unit,
    onSetHighDeltaThreshold: (Int) -> Unit,
    onClearConsole: () -> Unit,
    onNavigateHome: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onNavigateHome)

    var permissionGrantedLocal by remember(hasBlePermissions) { mutableStateOf(hasBlePermissions) }
    var consoleExpanded by remember { mutableStateOf(false) }

    val requiredPermissions = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            arrayOf(
                Manifest.permission.BLUETOOTH_SCAN,
                Manifest.permission.BLUETOOTH_CONNECT
            )
        } else {
            arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val allGranted = results.values.all { it }
        permissionGrantedLocal = allGranted
        if (allGranted) onStartScan()
    }

    val context = LocalContext.current
    val pinUnsupportedMsg = stringResource(R.string.widget_pin_unsupported)
    val visibleDevices = remember(scannedDevices, preferences.filterBmsOnly) {
        if (preferences.filterBmsOnly) scannedDevices.filter { it.isLikelyBms } else scannedDevices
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
                Text(
                    text = stringResource(R.string.settings_title),
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
            }

            // Apple-style Widgets de Inicio & Auto-Reconnect Card
            item {
                TeslaCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Widgets,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = stringResource(R.string.section_widgets).uppercase(),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        PreferenceSwitchRow(
                            title = stringResource(R.string.pref_auto_connect),
                            subtitle = stringResource(R.string.pref_auto_connect_desc),
                            checked = preferences.autoConnectEnabled,
                            accent = ElectricEmerald,
                            onCheckedChange = onSetAutoConnect,
                            modifier = Modifier.testTag("auto_connect_switch")
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Surface(
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Text(
                                        text = stringResource(R.string.widget_compact_title),
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = stringResource(R.string.widget_compact_desc),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2
                                    )
                                    Spacer(modifier = Modifier.height(10.dp))
                                    Button(
                                        onClick = {
                                            val ok = SakoWidgetUpdater.requestPinWidget(context, wide = false)
                                            if (!ok) {
                                                Toast.makeText(context, pinUnsupportedMsg, Toast.LENGTH_LONG).show()
                                            }
                                        },
                                        shape = CircleShape,
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = MaterialTheme.colorScheme.primary,
                                            contentColor = MaterialTheme.colorScheme.onPrimary
                                        ),
                                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("add_compact_widget_button")
                                    ) {
                                        Text(stringResource(R.string.action_add_widget))
                                    }
                                }
                            }

                            Surface(
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Text(
                                        text = stringResource(R.string.widget_wide_title),
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = stringResource(R.string.widget_wide_desc),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2
                                    )
                                    Spacer(modifier = Modifier.height(10.dp))
                                    Button(
                                        onClick = {
                                            val ok = SakoWidgetUpdater.requestPinWidget(context, wide = true)
                                            if (!ok) {
                                                Toast.makeText(context, pinUnsupportedMsg, Toast.LENGTH_LONG).show()
                                            }
                                        },
                                        shape = CircleShape,
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = MaterialTheme.colorScheme.primary,
                                            contentColor = MaterialTheme.colorScheme.onPrimary
                                        ),
                                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("add_wide_widget_button")
                                    ) {
                                        Text(stringResource(R.string.action_add_widget))
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Real BLE Scanner Card
            item {
                TeslaCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = if (connectionState == ConnectionState.SCANNING)
                                        Icons.Rounded.BluetoothSearching else Icons.Rounded.Bluetooth,
                                    contentDescription = null,
                                    tint = ElectricCyan,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = stringResource(R.string.section_ble_scanner).uppercase(),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (connectionState == ConnectionState.SCANNING) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = ElectricCyan
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        if (!hasBleHardware) {
                            Text(
                                text = stringResource(R.string.ble_no_hardware),
                                style = MaterialTheme.typography.bodyMedium,
                                color = AmberEnergy
                            )
                        } else if (!permissionGrantedLocal) {
                            Text(
                                text = stringResource(R.string.ble_permission_needed),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Button(
                                onClick = { permissionLauncher.launch(requiredPermissions) },
                                shape = CircleShape,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = ElectricEmerald,
                                    contentColor = MaterialTheme.colorScheme.onPrimary
                                ),
                                modifier = Modifier.testTag("grant_ble_permission_button")
                            ) {
                                Text(stringResource(R.string.action_grant_permission))
                            }
                        } else {
                            if (!isBluetoothEnabled) {
                                Text(
                                    text = stringResource(R.string.ble_disabled),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = AmberEnergy
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Button(
                                    onClick = {
                                        if (connectionState == ConnectionState.SCANNING) onStopScan()
                                        else onStartScan()
                                    },
                                    shape = CircleShape,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = if (connectionState == ConnectionState.SCANNING)
                                            MaterialTheme.colorScheme.surfaceContainerHigh else MaterialTheme.colorScheme.onBackground,
                                        contentColor = if (connectionState == ConnectionState.SCANNING)
                                            MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.background
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("ble_scan_button")
                                ) {
                                    Text(
                                        text = if (connectionState == ConnectionState.SCANNING)
                                            stringResource(R.string.action_stop_scan)
                                        else stringResource(R.string.action_start_scan)
                                    )
                                }

                                if (connectionState == ConnectionState.CONNECTED) {
                                    OutlinedButton(
                                        onClick = onDisconnectBle,
                                        shape = CircleShape,
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                                    ) {
                                        Text(stringResource(R.string.action_disconnect))
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(10.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = stringResource(R.string.label_filter_bms),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Switch(
                                    checked = preferences.filterBmsOnly,
                                    onCheckedChange = onSetFilterBmsOnly,
                                    colors = SwitchDefaults.colors(
                                        checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                                        checkedTrackColor = ElectricCyan
                                    )
                                )
                            }

                            if (visibleDevices.isEmpty()) {
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = stringResource(R.string.empty_scan_results),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            } else {
                                Spacer(modifier = Modifier.height(8.dp))
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    visibleDevices.forEach { device ->
                                        BleDeviceRow(
                                            device = device,
                                            onClick = { onConnectDevice(device.address, device.name) }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Saved Batteries
            if (savedBatteries.isNotEmpty()) {
                item {
                    TeslaCard(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = stringResource(R.string.section_saved_devices).uppercase(),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            savedBatteries.forEach { bat ->
                                Surface(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(14.dp))
                                        .clickable { onConnectDevice(bat.address, bat.name) },
                                    shape = RoundedCornerShape(14.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerHigh
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(start = 14.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = bat.name,
                                                style = MaterialTheme.typography.titleMedium,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                            Text(
                                                text = "${bat.address} · ${bat.protocolName}",
                                                style = TelemetryMonoStyle.copy(fontSize = 10.sp),
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        IconButton(onClick = { onDeleteSavedBattery(bat.address) }) {
                                            Icon(
                                                imageVector = Icons.Rounded.DeleteOutline,
                                                contentDescription = stringResource(R.string.cd_delete_device),
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // BMS Protocol Selector
            item {
                TeslaCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = stringResource(R.string.section_protocol).uppercase(),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            BmsProtocol.entries.forEach { protocol ->
                                val selected = protocol == preferences.preferredProtocol
                                Surface(
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .clip(RoundedCornerShape(14.dp))
                                        .clickable { onSetProtocol(protocol) }
                                        .testTag("protocol_${protocol.name.lowercase()}"),
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (selected) MaterialTheme.colorScheme.onBackground
                                    else MaterialTheme.colorScheme.surfaceContainerHigh
                                ) {
                                    Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                                        Text(
                                            text = protocol.displayName,
                                            style = MaterialTheme.typography.labelLarge,
                                            color = if (selected) MaterialTheme.colorScheme.background
                                            else MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = protocol.subtitle,
                                            style = MaterialTheme.typography.labelMedium.copy(fontSize = 10.sp),
                                            color = if (selected) MaterialTheme.colorScheme.background.copy(alpha = 0.7f)
                                            else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Preferences & Thresholds
            item {
                TeslaCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        Text(
                            text = stringResource(R.string.section_preferences).uppercase(),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        PreferenceSwitchRow(
                            title = stringResource(R.string.pref_simulation_mode),
                            subtitle = stringResource(R.string.pref_simulation_desc),
                            checked = preferences.simulationModeEnabled,
                            accent = AmberEnergy,
                            onCheckedChange = onSetSimulationMode,
                            modifier = Modifier.testTag("simulation_mode_switch")
                        )

                        PreferenceSwitchRow(
                            title = stringResource(R.string.pref_dark_mode),
                            subtitle = if (preferences.useDarkTheme) "Oscuro (OLED)" else "Claro (Apple iOS)",
                            checked = preferences.useDarkTheme,
                            accent = MaterialTheme.colorScheme.primary,
                            onCheckedChange = onSetDarkTheme,
                            modifier = Modifier.testTag("dark_mode_switch")
                        )

                        PreferenceSwitchRow(
                            title = stringResource(R.string.pref_temp_unit),
                            subtitle = if (preferences.useFahrenheit) "Fahrenheit (°F)" else "Celsius (°C)",
                            checked = preferences.useFahrenheit,
                            accent = ElectricCyan,
                            onCheckedChange = onSetUseFahrenheit
                        )

                        // Polling interval chips
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = stringResource(R.string.pref_poll_interval),
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                listOf(500L to "0.5s", 1000L to "1s", 1500L to "1.5s", 3000L to "3s").forEach { (ms, label) ->
                                    val selected = preferences.pollingIntervalMs == ms
                                    Surface(
                                        modifier = Modifier
                                            .weight(1f)
                                            .minimumInteractiveComponentSize()
                                            .clip(CircleShape)
                                            .clickable { onSetPollingInterval(ms) },
                                        shape = CircleShape,
                                        color = if (selected) MaterialTheme.colorScheme.onBackground
                                        else MaterialTheme.colorScheme.surfaceContainerHigh
                                    ) {
                                        Box(
                                            modifier = Modifier.padding(vertical = 10.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = label,
                                                style = TelemetryMonoStyle.copy(fontSize = 12.sp),
                                                color = if (selected) MaterialTheme.colorScheme.background
                                                else MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        ThresholdSlider(
                            label = stringResource(R.string.pref_low_soc_alert),
                            valueLabel = "${preferences.lowSocThreshold}%",
                            value = preferences.lowSocThreshold.toFloat(),
                            range = 5f..45f,
                            onValueChange = { onSetLowSocThreshold(it.toInt()) }
                        )
                        ThresholdSlider(
                            label = stringResource(R.string.pref_high_temp_alert),
                            valueLabel = "${preferences.highTempThresholdC}°C",
                            value = preferences.highTempThresholdC.toFloat(),
                            range = 40f..70f,
                            onValueChange = { onSetHighTempThreshold(it.toInt()) }
                        )
                        ThresholdSlider(
                            label = stringResource(R.string.pref_delta_alert),
                            valueLabel = "${preferences.highDeltaMvThreshold} mV",
                            value = preferences.highDeltaMvThreshold.toFloat(),
                            range = 20f..150f,
                            onValueChange = { onSetHighDeltaThreshold(it.toInt()) }
                        )
                    }
                }
            }

            // Collapsible BLE HEX Diagnostic Console
            item {
                TeslaCard(modifier = Modifier.fillMaxWidth()) {
                    Column {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                                .clickable { consoleExpanded = !consoleExpanded }
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Terminal,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = stringResource(R.string.section_console).uppercase(),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Icon(
                                imageVector = if (consoleExpanded) Icons.Rounded.ExpandLess
                                else Icons.Rounded.ExpandMore,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        AnimatedVisibility(visible = consoleExpanded) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 16.dp, end = 16.dp, bottom = 14.dp)
                            ) {
                                if (consoleLogs.isEmpty()) {
                                    Text(
                                        text = stringResource(R.string.console_empty),
                                        style = TelemetryMonoStyle.copy(fontSize = 11.sp),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                } else {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.End
                                    ) {
                                        TextButton(onClick = onClearConsole) {
                                            Text(stringResource(R.string.action_clear_console))
                                        }
                                    }
                                    consoleLogs.take(16).forEach { entry ->
                                        val dirColor = when (entry.direction) {
                                            "TX" -> ElectricCyan
                                            "RX" -> ElectricEmerald
                                            else -> AmberEnergy
                                        }
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(vertical = 2.dp),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Text(
                                                text = "${Formatters.formatTime(entry.timestampMs)} ${entry.direction}",
                                                style = TelemetryMonoStyle.copy(fontSize = 10.sp),
                                                color = dirColor
                                            )
                                            Text(
                                                text = entry.payload,
                                                style = TelemetryMonoStyle.copy(fontSize = 10.sp),
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(12.dp)) }
        }
    }
}

@Composable
private fun BleDeviceRow(
    device: ScannedBleDevice,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(
            1.dp,
            if (device.isLikelyBms) ElectricEmerald.copy(alpha = 0.4f)
            else MaterialTheme.colorScheme.outlineVariant
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = device.name,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (device.isLikelyBms) {
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(ElectricEmerald.copy(alpha = 0.16f))
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = "BMS",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                                color = ElectricEmerald
                            )
                        }
                    }
                }
                Text(
                    text = device.address,
                    style = TelemetryMonoStyle.copy(fontSize = 11.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.SignalCellularAlt,
                    contentDescription = stringResource(R.string.cd_rssi_signal),
                    tint = if (device.rssi >= -68) ElectricEmerald else AmberEnergy,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = "${device.rssi} dBm",
                    style = TelemetryMonoStyle.copy(fontSize = 11.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun PreferenceSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    accent: androidx.compose.ui.graphics.Color,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                checkedTrackColor = accent
            )
        )
    }
}

@Composable
private fun ThresholdSlider(
    label: String,
    valueLabel: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit
) {
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = valueLabel,
                style = TelemetryMonoStyle.copy(fontSize = 13.sp),
                color = MaterialTheme.colorScheme.onSurface
            )
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = range,
            colors = SliderDefaults.colors(
                thumbColor = MaterialTheme.colorScheme.onBackground,
                activeTrackColor = MaterialTheme.colorScheme.onBackground,
                inactiveTrackColor = MaterialTheme.colorScheme.surfaceContainerHigh
            )
        )
    }
}
