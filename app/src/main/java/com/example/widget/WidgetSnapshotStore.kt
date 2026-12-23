package com.example.widget

import android.content.Context
import com.example.model.BatteryFlowState
import com.example.model.BatteryTelemetry
import com.example.model.BmsProtocol
import com.example.model.ConnectionState

data class WidgetSnapshot(
    val deviceName: String = "SAKO Li-Sun",
    val socPercent: Int = 76,
    val powerWatts: Float = 0f,
    val voltageV: Float = 53.2f,
    val currentA: Float = 0f,
    val tempCelsius: Float = 28.0f,
    val deltaMv: Int = 12,
    val etaMinutes: Int? = null,
    val flowState: BatteryFlowState = BatteryFlowState.STANDBY,
    val hasAlert: Boolean = false,
    val isBalancing: Boolean = false,
    val connectionState: ConnectionState = ConnectionState.SIMULATION,
    val useFahrenheit: Boolean = false,
    val useDarkTheme: Boolean = false,
    val updatedAtMs: Long = System.currentTimeMillis()
)

data class SavedAutoConnectTarget(
    val address: String,
    val name: String,
    val protocol: BmsProtocol
)

object WidgetSnapshotStore {
    private const val PREFS_NAME = "sako_widget_snapshot"

    private const val KEY_DEVICE_NAME = "device_name"
    private const val KEY_SOC = "soc"
    private const val KEY_POWER = "power"
    private const val KEY_VOLTAGE = "voltage"
    private const val KEY_CURRENT = "current"
    private const val KEY_TEMP = "temp"
    private const val KEY_DELTA = "delta"
    private const val KEY_ETA = "eta"
    private const val KEY_FLOW = "flow"
    private const val KEY_ALERT = "alert"
    private const val KEY_BALANCING = "balancing"
    private const val KEY_CONN_STATE = "conn_state"
    private const val KEY_FAHRENHEIT = "use_fahrenheit"
    private const val KEY_DARK = "use_dark_theme"
    private const val KEY_UPDATED_AT = "updated_at"

    private const val KEY_LAST_BLE_ADDR = "last_ble_addr"
    private const val KEY_LAST_BLE_NAME = "last_ble_name"
    private const val KEY_LAST_BLE_PROTO = "last_ble_proto"

    fun saveSnapshot(
        context: Context,
        telemetry: BatteryTelemetry,
        connectionState: ConnectionState,
        useFahrenheit: Boolean,
        useDarkTheme: Boolean
    ) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit()
            .putString(KEY_DEVICE_NAME, telemetry.deviceName)
            .putInt(KEY_SOC, telemetry.socPercent.toInt().coerceIn(0, 100))
            .putFloat(KEY_POWER, telemetry.powerWatts)
            .putFloat(KEY_VOLTAGE, telemetry.packVoltage)
            .putFloat(KEY_CURRENT, telemetry.currentAmps)
            .putFloat(KEY_TEMP, telemetry.maxTempCelsius)
            .putInt(KEY_DELTA, telemetry.deltaCellMv)
            .putInt(KEY_ETA, telemetry.estimatedMinutes ?: -1)
            .putString(KEY_FLOW, telemetry.flowState.name)
            .putBoolean(KEY_ALERT, telemetry.protectionFlags.hasAnyAlert)
            .putBoolean(KEY_BALANCING, telemetry.balancingCells.isNotEmpty())
            .putString(KEY_CONN_STATE, connectionState.name)
            .putBoolean(KEY_FAHRENHEIT, useFahrenheit)
            .putBoolean(KEY_DARK, useDarkTheme)
            .putLong(KEY_UPDATED_AT, telemetry.lastUpdatedMs)
            .apply()
    }

    fun readSnapshot(context: Context): WidgetSnapshot {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val etaRaw = prefs.getInt(KEY_ETA, -1)
        return WidgetSnapshot(
            deviceName = prefs.getString(KEY_DEVICE_NAME, "SAKO Li-Sun") ?: "SAKO Li-Sun",
            socPercent = prefs.getInt(KEY_SOC, 76),
            powerWatts = prefs.getFloat(KEY_POWER, 0f),
            voltageV = prefs.getFloat(KEY_VOLTAGE, 53.2f),
            currentA = prefs.getFloat(KEY_CURRENT, 0f),
            tempCelsius = prefs.getFloat(KEY_TEMP, 28.0f),
            deltaMv = prefs.getInt(KEY_DELTA, 12),
            etaMinutes = if (etaRaw >= 0) etaRaw else null,
            flowState = prefs.getString(KEY_FLOW, null)?.let {
                runCatching { BatteryFlowState.valueOf(it) }.getOrNull()
            } ?: BatteryFlowState.STANDBY,
            hasAlert = prefs.getBoolean(KEY_ALERT, false),
            isBalancing = prefs.getBoolean(KEY_BALANCING, false),
            connectionState = prefs.getString(KEY_CONN_STATE, null)?.let {
                runCatching { ConnectionState.valueOf(it) }.getOrNull()
            } ?: ConnectionState.SIMULATION,
            useFahrenheit = prefs.getBoolean(KEY_FAHRENHEIT, false),
            useDarkTheme = prefs.getBoolean(KEY_DARK, false),
            updatedAtMs = prefs.getLong(KEY_UPDATED_AT, System.currentTimeMillis())
        )
    }

    fun saveLastBleDevice(context: Context, address: String, name: String, protocol: BmsProtocol) {
        if (address.startsWith("SIM-")) return
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_LAST_BLE_ADDR, address)
            .putString(KEY_LAST_BLE_NAME, name)
            .putString(KEY_LAST_BLE_PROTO, protocol.name)
            .apply()
    }

    fun readLastBleDevice(context: Context): SavedAutoConnectTarget? {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val addr = prefs.getString(KEY_LAST_BLE_ADDR, null) ?: return null
        val name = prefs.getString(KEY_LAST_BLE_NAME, "SAKO BMS") ?: "SAKO BMS"
        val proto = prefs.getString(KEY_LAST_BLE_PROTO, null)?.let {
            runCatching { BmsProtocol.valueOf(it) }.getOrNull()
        } ?: BmsProtocol.AUTO
        return SavedAutoConnectTarget(addr, name, proto)
    }
}
