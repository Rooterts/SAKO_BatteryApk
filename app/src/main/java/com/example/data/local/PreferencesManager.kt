package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.AppPreferences
import com.example.model.BmsProtocol
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.sakoDataStore: DataStore<Preferences> by preferencesDataStore(name = "sako_prefs")

class PreferencesManager(private val context: Context) {

    private object Keys {
        val USE_FAHRENHEIT = booleanPreferencesKey("use_fahrenheit")
        val SIMULATION_MODE = booleanPreferencesKey("simulation_mode")
        val PREFERRED_PROTOCOL = stringPreferencesKey("preferred_protocol")
        val POLLING_INTERVAL_MS = longPreferencesKey("polling_interval_ms")
        val NOMINAL_CAPACITY_OVERRIDE = floatPreferencesKey("nominal_capacity_override")
        val LOW_SOC_THRESHOLD = intPreferencesKey("low_soc_threshold")
        val HIGH_TEMP_THRESHOLD_C = intPreferencesKey("high_temp_threshold_c")
        val HIGH_DELTA_MV_THRESHOLD = intPreferencesKey("high_delta_mv_threshold")
        val FILTER_BMS_ONLY = booleanPreferencesKey("filter_bms_only")
        val USE_DARK_THEME = booleanPreferencesKey("use_dark_theme")
        val AUTO_CONNECT_ENABLED = booleanPreferencesKey("auto_connect_enabled")
    }

    val preferencesFlow: Flow<AppPreferences> = context.sakoDataStore.data.map { prefs ->
        val protocol = prefs[Keys.PREFERRED_PROTOCOL]?.let { name ->
            runCatching { BmsProtocol.valueOf(name) }.getOrNull()
        } ?: BmsProtocol.AUTO
        AppPreferences(
            useFahrenheit = prefs[Keys.USE_FAHRENHEIT] ?: false,
            simulationModeEnabled = prefs[Keys.SIMULATION_MODE] ?: true,
            preferredProtocol = protocol,
            pollingIntervalMs = prefs[Keys.POLLING_INTERVAL_MS] ?: 1500L,
            nominalCapacityOverrideAh = prefs[Keys.NOMINAL_CAPACITY_OVERRIDE] ?: 0f,
            lowSocThreshold = prefs[Keys.LOW_SOC_THRESHOLD] ?: 20,
            highTempThresholdC = prefs[Keys.HIGH_TEMP_THRESHOLD_C] ?: 55,
            highDeltaMvThreshold = prefs[Keys.HIGH_DELTA_MV_THRESHOLD] ?: 50,
            filterBmsOnly = prefs[Keys.FILTER_BMS_ONLY] ?: false,
            useDarkTheme = prefs[Keys.USE_DARK_THEME] ?: false,
            autoConnectEnabled = prefs[Keys.AUTO_CONNECT_ENABLED] ?: true
        )
    }

    suspend fun update(transform: (AppPreferences) -> AppPreferences) {
        context.sakoDataStore.edit { prefs ->
            val current = AppPreferences(
                useFahrenheit = prefs[Keys.USE_FAHRENHEIT] ?: false,
                simulationModeEnabled = prefs[Keys.SIMULATION_MODE] ?: true,
                preferredProtocol = prefs[Keys.PREFERRED_PROTOCOL]?.let {
                    runCatching { BmsProtocol.valueOf(it) }.getOrNull()
                } ?: BmsProtocol.AUTO,
                pollingIntervalMs = prefs[Keys.POLLING_INTERVAL_MS] ?: 1500L,
                nominalCapacityOverrideAh = prefs[Keys.NOMINAL_CAPACITY_OVERRIDE] ?: 0f,
                lowSocThreshold = prefs[Keys.LOW_SOC_THRESHOLD] ?: 20,
                highTempThresholdC = prefs[Keys.HIGH_TEMP_THRESHOLD_C] ?: 55,
                highDeltaMvThreshold = prefs[Keys.HIGH_DELTA_MV_THRESHOLD] ?: 50,
                filterBmsOnly = prefs[Keys.FILTER_BMS_ONLY] ?: false,
                useDarkTheme = prefs[Keys.USE_DARK_THEME] ?: false,
                autoConnectEnabled = prefs[Keys.AUTO_CONNECT_ENABLED] ?: true
            )
            val updated = transform(current)
            prefs[Keys.USE_FAHRENHEIT] = updated.useFahrenheit
            prefs[Keys.SIMULATION_MODE] = updated.simulationModeEnabled
            prefs[Keys.PREFERRED_PROTOCOL] = updated.preferredProtocol.name
            prefs[Keys.POLLING_INTERVAL_MS] = updated.pollingIntervalMs
            prefs[Keys.NOMINAL_CAPACITY_OVERRIDE] = updated.nominalCapacityOverrideAh
            prefs[Keys.LOW_SOC_THRESHOLD] = updated.lowSocThreshold
            prefs[Keys.HIGH_TEMP_THRESHOLD_C] = updated.highTempThresholdC
            prefs[Keys.HIGH_DELTA_MV_THRESHOLD] = updated.highDeltaMvThreshold
            prefs[Keys.FILTER_BMS_ONLY] = updated.filterBmsOnly
            prefs[Keys.USE_DARK_THEME] = updated.useDarkTheme
            prefs[Keys.AUTO_CONNECT_ENABLED] = updated.autoConnectEnabled
        }
    }
}
