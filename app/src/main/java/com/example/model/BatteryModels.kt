package com.example.model

import kotlin.math.abs

enum class BmsProtocol(val displayName: String, val subtitle: String) {
    AUTO("Auto", "Detección automática BLE"),
    JBD_XIAOXIANG("JBD / Xiaoxiang", "FFE0/FFE1 · SAKO LFP-BT"),
    JK_BMS("JK-BMS", "FF00 · Activo"),
    PACE_SAKO("PACE / SAKO 48V", "UART / Puente ESP32")
}

enum class ConnectionState {
    DISCONNECTED,
    SCANNING,
    CONNECTING,
    CONNECTED,
    SIMULATION
}

enum class BatteryFlowState {
    CHARGING,
    DISCHARGING,
    STANDBY
}

enum class SimScenario(val labelResName: String) {
    SOLAR_CHARGE("Carga solar"),
    HOME_DISCHARGE("Consumo hogar"),
    HEAVY_LOAD("Alta demanda"),
    BALANCING("Balanceo"),
    STANDBY("Reposo"),
    TEMP_ALERT("Alerta térmica")
}

enum class HistoryMetric(val label: String, val unit: String) {
    POWER("Potencia", "W"),
    SOC("SOC", "%"),
    VOLTAGE("Voltaje", "V"),
    CURRENT("Corriente", "A"),
    TEMP("Temp", "°C")
}

enum class HistoryRange(val label: String, val windowMs: Long) {
    MIN_1("1m", 60_000L),
    MIN_15("15m", 15 * 60_000L),
    HOUR_1("1h", 60 * 60_000L),
    HOUR_24("24h", 24 * 60 * 60_000L),
    DAYS_7("7d", 7L * 24 * 60 * 60_000L)
}

data class ProtectionFlags(
    val cellOverVoltage: Boolean = false,
    val cellUnderVoltage: Boolean = false,
    val packOverVoltage: Boolean = false,
    val packUnderVoltage: Boolean = false,
    val chargeOverTemp: Boolean = false,
    val chargeUnderTemp: Boolean = false,
    val dischargeOverTemp: Boolean = false,
    val dischargeUnderTemp: Boolean = false,
    val chargeOverCurrent: Boolean = false,
    val dischargeOverCurrent: Boolean = false,
    val shortCircuit: Boolean = false,
    val icFrontEndError: Boolean = false,
    val softwareLock: Boolean = false
) {
    val hasAnyAlert: Boolean
        get() = cellOverVoltage || cellUnderVoltage || packOverVoltage || packUnderVoltage ||
            chargeOverTemp || chargeUnderTemp || dischargeOverTemp || dischargeUnderTemp ||
            chargeOverCurrent || dischargeOverCurrent || shortCircuit || icFrontEndError || softwareLock

    fun activeLabels(): List<String> = buildList {
        if (cellOverVoltage) add("Sobretensión celda")
        if (cellUnderVoltage) add("Subtensión celda")
        if (packOverVoltage) add("Sobretensión pack")
        if (packUnderVoltage) add("Subtensión pack")
        if (chargeOverTemp) add("Temp. alta carga")
        if (chargeUnderTemp) add("Temp. baja carga")
        if (dischargeOverTemp) add("Temp. alta descarga")
        if (dischargeUnderTemp) add("Temp. baja descarga")
        if (chargeOverCurrent) add("Sobrecorriente carga")
        if (dischargeOverCurrent) add("Sobrecorriente descarga")
        if (shortCircuit) add("Cortocircuito")
        if (icFrontEndError) add("Error IC BMS")
        if (softwareLock) add("Bloqueo software")
    }

    fun asFlagPairs(): List<Pair<String, Boolean>> = listOf(
        "OV Pack" to packOverVoltage,
        "UV Pack" to packUnderVoltage,
        "OV Celda" to cellOverVoltage,
        "UV Celda" to cellUnderVoltage,
        "OT Carga" to chargeOverTemp,
        "UT Carga" to chargeUnderTemp,
        "OT Desc." to dischargeOverTemp,
        "UT Desc." to dischargeUnderTemp,
        "OC Carga" to chargeOverCurrent,
        "OC Desc." to dischargeOverCurrent,
        "Cortocirc." to shortCircuit,
        "Error IC" to icFrontEndError
    )
}

data class TemperatureProbe(
    val label: String,
    val celsius: Float
)

data class BatteryTelemetry(
    val deviceName: String = "SAKO Li-Sun 51.2V",
    val deviceAddress: String = "SIM-16S-100AH",
    val socPercent: Float = 78f,
    val sohPercent: Float = 98f,
    val packVoltage: Float = 53.24f,
    val currentAmps: Float = 24.6f, // positive = charging, negative = discharging
    val remainingCapacityAh: Float = 78.0f,
    val nominalCapacityAh: Float = 100.0f,
    val cycleCount: Int = 142,
    val cellVoltagesMv: List<Int> = List(16) { 3327 },
    val balancingCells: Set<Int> = emptySet(),
    val temperatures: List<TemperatureProbe> = listOf(
        TemperatureProbe("MOSFET", 31.4f),
        TemperatureProbe("Celdas A", 27.8f),
        TemperatureProbe("Celdas B", 28.2f)
    ),
    val chargeMosEnabled: Boolean = true,
    val dischargeMosEnabled: Boolean = true,
    val protectionFlags: ProtectionFlags = ProtectionFlags(),
    val firmwareVersion: String = "JBD v2.4 · 16S",
    val protocolUsed: BmsProtocol = BmsProtocol.JBD_XIAOXIANG,
    val lastUpdatedMs: Long = System.currentTimeMillis(),
    val isSimulated: Boolean = true
) {
    val powerWatts: Float get() = packVoltage * currentAmps
    val absPowerWatts: Float get() = abs(powerWatts)
    val energyRemainingKwh: Float get() = (remainingCapacityAh * packVoltage) / 1000f
    val energyNominalKwh: Float get() = (nominalCapacityAh * (cellVoltagesMv.size.coerceAtLeast(1) * 3.2f)) / 1000f

    val flowState: BatteryFlowState
        get() = when {
            currentAmps > 0.4f -> BatteryFlowState.CHARGING
            currentAmps < -0.4f -> BatteryFlowState.DISCHARGING
            else -> BatteryFlowState.STANDBY
        }

    val cellCount: Int get() = cellVoltagesMv.size
    val minCellMv: Int get() = cellVoltagesMv.minOrNull() ?: 0
    val maxCellMv: Int get() = cellVoltagesMv.maxOrNull() ?: 0
    val avgCellMv: Int get() = if (cellVoltagesMv.isEmpty()) 0 else cellVoltagesMv.average().toInt()
    val deltaCellMv: Int get() = (maxCellMv - minCellMv).coerceAtLeast(0)
    val minCellIndex: Int get() = cellVoltagesMv.indexOfFirst { it == minCellMv }.coerceAtLeast(0)
    val maxCellIndex: Int get() = cellVoltagesMv.indexOfFirst { it == maxCellMv }.coerceAtLeast(0)
    val maxTempCelsius: Float get() = temperatures.maxOfOrNull { it.celsius } ?: 25f
    val avgTempCelsius: Float
        get() = if (temperatures.isEmpty()) 25f else temperatures.map { it.celsius }.average().toFloat()

    val estimatedMinutes: Int?
        get() = when (flowState) {
            BatteryFlowState.CHARGING -> {
                val neededAh = (nominalCapacityAh - remainingCapacityAh).coerceAtLeast(0f)
                val rate = currentAmps.coerceAtLeast(0.5f)
                ((neededAh / rate) * 60f).toInt().coerceIn(0, 99 * 60)
            }
            BatteryFlowState.DISCHARGING -> {
                val rate = abs(currentAmps).coerceAtLeast(0.5f)
                ((remainingCapacityAh / rate) * 60f).toInt().coerceIn(0, 99 * 60)
            }
            BatteryFlowState.STANDBY -> null
        }
}

data class ScannedBleDevice(
    val address: String,
    val name: String,
    val rssi: Int,
    val isLikelyBms: Boolean,
    val isBonded: Boolean = false,
    val source: String = "BLE",
    val lastSeenMs: Long = System.currentTimeMillis()
)

enum class WidgetThemeMode(val label: String) {
    FOLLOW_APP("Auto"),
    LIGHT("Claro"),
    DARK("Oscuro"),
    GLASS("Cristal")
}

enum class WidgetCornerStyle(val label: String) {
    ROUNDED("Tarjeta"),
    COMPACT("Compacto"),
    FLAT("Integrado")
}

data class WidgetCustomization(
    val themeMode: WidgetThemeMode = WidgetThemeMode.FOLLOW_APP,
    val cornerStyle: WidgetCornerStyle = WidgetCornerStyle.ROUNDED,
    val showPower: Boolean = true,
    val showVoltageCurrent: Boolean = true,
    val showTemp: Boolean = true,
    val showDelta: Boolean = true,
    val showEta: Boolean = true,
    val showUpdated: Boolean = true,
    val showSourceBadge: Boolean = true
)

data class ConsoleLogEntry(
    val id: Long,
    val timestampMs: Long,
    val direction: String, // "TX", "RX", "INFO"
    val payload: String
)

data class AppPreferences(
    val useFahrenheit: Boolean = false,
    val simulationModeEnabled: Boolean = true,
    val preferredProtocol: BmsProtocol = BmsProtocol.AUTO,
    val pollingIntervalMs: Long = 1500L,
    val nominalCapacityOverrideAh: Float = 0f,
    val lowSocThreshold: Int = 20,
    val highTempThresholdC: Int = 55,
    val highDeltaMvThreshold: Int = 50,
    val filterBmsOnly: Boolean = false,
    val useDarkTheme: Boolean = false,
    val autoConnectEnabled: Boolean = true
)

sealed class MosfetToggleRequest(val isCharge: Boolean, val targetEnabled: Boolean) {
    data class Charge(val enable: Boolean) : MosfetToggleRequest(isCharge = true, targetEnabled = enable)
    data class Discharge(val enable: Boolean) : MosfetToggleRequest(isCharge = false, targetEnabled = enable)
}

enum class AppTab(val route: String) {
    ENERGY("energy"),
    CELLS("cells"),
    HISTORY("history"),
    SETTINGS("settings")
}
