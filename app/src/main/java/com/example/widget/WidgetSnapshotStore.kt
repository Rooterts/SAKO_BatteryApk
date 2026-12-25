package com.example.widget

import android.content.Context
import com.example.model.BatteryFlowState
import com.example.model.BatteryTelemetry
import com.example.model.BmsProtocol
import com.example.model.ConnectionState
import com.example.model.WidgetCornerStyle
import com.example.model.WidgetCustomization
import com.example.model.WidgetThemeMode

data class WidgetSnapshot(
    val deviceName: String = "SAKO Li-Sun",
    val deviceAddress: String = "SIM-16S-100AH",
    val socPercent: Int = 76,
    val powerWatts: Float = 0f,
    val voltageV: Float = 53.2f,
    val currentA: Float = 0f,
    val tempCelsius: Float = 28.0f,
    val deltaMv: Int = 12,
    val etaMinutes: Int? = null,
    val remainingAh: Float = 76f,
    val nominalAh: Float = 100f,
    val flowState: BatteryFlowState = BatteryFlowState.STANDBY,
    val hasAlert: Boolean = false,
    val isBalancing: Boolean = false,
    val isSimulated: Boolean = true,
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
    private const val KEY_DEVICE_ADDR = "device_addr"
    private const val KEY_SOC = "soc"
    private const val KEY_POWER = "power"
    private const val KEY_VOLTAGE = "voltage"
    private const val KEY_CURRENT = "current"
    private const val KEY_TEMP = "temp"
    private const val KEY_DELTA = "delta"
    private const val KEY_ETA = "eta"
    private const val KEY_REM_AH = "rem_ah"
    private const val KEY_NOM_AH = "nom_ah"
    private const val KEY_FLOW = "flow"
    private const val KEY_ALERT = "alert"
    private const val KEY_BALANCING = "balancing"
    private const val KEY_IS_SIM = "is_simulated"
    private const val KEY_CONN_STATE = "conn_state"
    private const val KEY_FAHRENHEIT = "use_fahrenheit"
    private const val KEY_DARK = "use_dark_theme"
    private const val KEY_UPDATED_AT = "updated_at"

    private const val KEY_LAST_BLE_ADDR = "last_ble_addr"
    private const val KEY_LAST_BLE_NAME = "last_ble_name"
    private const val KEY_LAST_BLE_PROTO = "last_ble_proto"

    private const val KEY_W_THEME = "widget_theme_mode"
    private const val KEY_W_CORNER = "widget_corner_style"
    private const val KEY_W_SHOW_POWER = "widget_show_power"
    private const val KEY_W_SHOW_VA = "widget_show_va"
    private const val KEY_W_SHOW_TEMP = "widget_show_temp"
    private const val KEY_W_SHOW_DELTA = "widget_show_delta"
    private const val KEY_W_SHOW_ETA = "widget_show_eta"
    private const val KEY_W_SHOW_UPDATED = "widget_show_updated"
    private const val KEY_W_SHOW_SOURCE = "widget_show_source"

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
            .putString(KEY_DEVICE_ADDR, telemetry.deviceAddress)
            .putInt(KEY_SOC, telemetry.socPercent.toInt().coerceIn(0, 100))
            .putFloat(KEY_POWER, telemetry.powerWatts)
            .putFloat(KEY_VOLTAGE, telemetry.packVoltage)
            .putFloat(KEY_CURRENT, telemetry.currentAmps)
            .putFloat(KEY_TEMP, telemetry.maxTempCelsius)
            .putInt(KEY_DELTA, telemetry.deltaCellMv)
            .putInt(KEY_ETA, telemetry.estimatedMinutes ?: -1)
            .putFloat(KEY_REM_AH, telemetry.remainingCapacityAh)
            .putFloat(KEY_NOM_AH, telemetry.nominalCapacityAh)
            .putString(KEY_FLOW, telemetry.flowState.name)
            .putBoolean(KEY_ALERT, telemetry.protectionFlags.hasAnyAlert)
            .putBoolean(KEY_BALANCING, telemetry.balancingCells.isNotEmpty())
            .putBoolean(KEY_IS_SIM, telemetry.isSimulated)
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
            deviceAddress = prefs.getString(KEY_DEVICE_ADDR, "SIM-16S-100AH") ?: "SIM-16S-100AH",
            socPercent = prefs.getInt(KEY_SOC, 76),
            powerWatts = prefs.getFloat(KEY_POWER, 0f),
            voltageV = prefs.getFloat(KEY_VOLTAGE, 53.2f),
            currentA = prefs.getFloat(KEY_CURRENT, 0f),
            tempCelsius = prefs.getFloat(KEY_TEMP, 28.0f),
            deltaMv = prefs.getInt(KEY_DELTA, 12),
            etaMinutes = if (etaRaw >= 0) etaRaw else null,
            remainingAh = prefs.getFloat(KEY_REM_AH, 76f),
            nominalAh = prefs.getFloat(KEY_NOM_AH, 100f),
            flowState = prefs.getString(KEY_FLOW, null)?.let {
                runCatching { BatteryFlowState.valueOf(it) }.getOrNull()
            } ?: BatteryFlowState.STANDBY,
            hasAlert = prefs.getBoolean(KEY_ALERT, false),
            isBalancing = prefs.getBoolean(KEY_BALANCING, false),
            isSimulated = prefs.getBoolean(KEY_IS_SIM, true),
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

    fun clearLastBleDevice(context: Context, ifMatchesAddress: String? = null) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        if (ifMatchesAddress != null && prefs.getString(KEY_LAST_BLE_ADDR, null) != ifMatchesAddress) {
            return
        }
        prefs.edit()
            .remove(KEY_LAST_BLE_ADDR)
            .remove(KEY_LAST_BLE_NAME)
            .remove(KEY_LAST_BLE_PROTO)
            .apply()
    }

    fun saveCustomization(context: Context, cfg: WidgetCustomization) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_W_THEME, cfg.themeMode.name)
            .putString(KEY_W_CORNER, cfg.cornerStyle.name)
            .putBoolean(KEY_W_SHOW_POWER, cfg.showPower)
            .putBoolean(KEY_W_SHOW_VA, cfg.showVoltageCurrent)
            .putBoolean(KEY_W_SHOW_TEMP, cfg.showTemp)
            .putBoolean(KEY_W_SHOW_DELTA, cfg.showDelta)
            .putBoolean(KEY_W_SHOW_ETA, cfg.showEta)
            .putBoolean(KEY_W_SHOW_UPDATED, cfg.showUpdated)
            .putBoolean(KEY_W_SHOW_SOURCE, cfg.showSourceBadge)
            .apply()
    }

    fun readCustomization(context: Context): WidgetCustomization {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return WidgetCustomization(
            themeMode = prefs.getString(KEY_W_THEME, null)?.let {
                runCatching { WidgetThemeMode.valueOf(it) }.getOrNull()
            } ?: WidgetThemeMode.FOLLOW_APP,
            cornerStyle = prefs.getString(KEY_W_CORNER, null)?.let {
                runCatching { WidgetCornerStyle.valueOf(it) }.getOrNull()
            } ?: WidgetCornerStyle.ROUNDED,
            showPower = prefs.getBoolean(KEY_W_SHOW_POWER, true),
            showVoltageCurrent = prefs.getBoolean(KEY_W_SHOW_VA, true),
            showTemp = prefs.getBoolean(KEY_W_SHOW_TEMP, true),
            showDelta = prefs.getBoolean(KEY_W_SHOW_DELTA, true),
            showEta = prefs.getBoolean(KEY_W_SHOW_ETA, true),
            showUpdated = prefs.getBoolean(KEY_W_SHOW_UPDATED, true),
            showSourceBadge = prefs.getBoolean(KEY_W_SHOW_SOURCE, true)
        )
    }
}
