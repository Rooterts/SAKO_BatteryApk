package com.example.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.BatteryRepository
import com.example.data.ble.SakoBleManager
import com.example.data.local.BatteryEventEntity
import com.example.data.local.PreferencesManager
import com.example.data.local.SakoDatabase
import com.example.data.local.SavedBatteryEntity
import com.example.data.local.TelemetrySampleEntity
import com.example.data.sim.BatterySimulator
import com.example.model.AppPreferences
import com.example.model.AppTab
import com.example.model.BatteryTelemetry
import com.example.model.BmsProtocol
import com.example.model.ConnectionState
import com.example.model.ConsoleLogEntry
import com.example.model.HistoryMetric
import com.example.model.HistoryRange
import com.example.model.MosfetToggleRequest
import com.example.model.ScannedBleDevice
import com.example.model.SimScenario
import com.example.widget.SakoWidgetUpdater
import com.example.widget.WidgetSnapshotStore
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
class BatteryViewModel(application: Application) : AndroidViewModel(application) {

    private val database = SakoDatabase.getInstance(application)
    private val repository = BatteryRepository(database.sakoDao())
    private val prefsManager = PreferencesManager(application)
    val bleManager = SakoBleManager(application)
    private val simulator = BatterySimulator()

    private val _selectedTab = MutableStateFlow(AppTab.ENERGY)
    val selectedTab: StateFlow<AppTab> = _selectedTab.asStateFlow()

    private val _activeScenario = MutableStateFlow(SimScenario.SOLAR_CHARGE)
    val activeScenario: StateFlow<SimScenario> = _activeScenario.asStateFlow()

    private val _historyRange = MutableStateFlow(HistoryRange.MIN_15)
    val historyRange: StateFlow<HistoryRange> = _historyRange.asStateFlow()

    private val _historyMetric = MutableStateFlow(HistoryMetric.POWER)
    val historyMetric: StateFlow<HistoryMetric> = _historyMetric.asStateFlow()

    private val _pendingMosfetRequest = MutableStateFlow<MosfetToggleRequest?>(null)
    val pendingMosfetRequest: StateFlow<MosfetToggleRequest?> = _pendingMosfetRequest.asStateFlow()

    private val _telemetry = MutableStateFlow(simulator.nextFrame())
    val telemetry: StateFlow<BatteryTelemetry> = _telemetry.asStateFlow()

    private val _liveBuffer = MutableStateFlow<List<TelemetrySampleEntity>>(emptyList())

    val preferences: StateFlow<AppPreferences> = prefsManager.preferencesFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = AppPreferences()
    )

    val scannedDevices: StateFlow<List<ScannedBleDevice>> = bleManager.scannedDevices
    val consoleLogs: StateFlow<List<ConsoleLogEntry>> = bleManager.consoleLogs
    val statusMessage: StateFlow<String?> = bleManager.statusMessage

    val connectionState: StateFlow<ConnectionState> = combine(
        bleManager.connectionState,
        preferences
    ) { bleState, prefs ->
        when {
            bleState == ConnectionState.CONNECTED -> ConnectionState.CONNECTED
            bleState == ConnectionState.CONNECTING -> ConnectionState.CONNECTING
            bleState == ConnectionState.SCANNING -> ConnectionState.SCANNING
            prefs.simulationModeEnabled -> ConnectionState.SIMULATION
            else -> ConnectionState.DISCONNECTED
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = ConnectionState.SIMULATION
    )

    val savedBatteries: StateFlow<List<SavedBatteryEntity>> = repository.savedBatteries.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    val events: StateFlow<List<BatteryEventEntity>> = repository.events.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    val historySamples: StateFlow<List<TelemetrySampleEntity>> = _historyRange
        .flatMapLatest { range ->
            val since = System.currentTimeMillis() - range.windowMs
            combine(repository.observeSamplesSince(since), _liveBuffer) { dbSamples, buffer ->
                val merged = (dbSamples + buffer)
                    .filter { it.timestampMs >= since }
                    .distinctBy { it.timestampMs / 1000L }
                    .sortedBy { it.timestampMs }
                merged
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    private var simJob: Job? = null
    private var lastPersistedMs: Long = 0L
    private var lastWidgetPushMs: Long = 0L
    private var lastAlertActive: Boolean = false

    init {
        observeBleTelemetry()
        observeBleConnectionTransitions()
        seedSimulationBufferIfEmpty()
        startSimulationLoop()
        pushWidgetSnapshot(_telemetry.value, force = true)
        maybeAutoConnectSavedBattery()
    }

    private fun maybeAutoConnectSavedBattery() {
        viewModelScope.launch {
            delay(600L)
            if (!preferences.value.autoConnectEnabled) return@launch
            if (bleManager.connectionState.value != ConnectionState.DISCONNECTED) return@launch
            if (!bleManager.hasBleHardware || !bleManager.hasBlePermissions() || !bleManager.isBluetoothEnabled) return@launch
            val saved = WidgetSnapshotStore.readLastBleDevice(getApplication()) ?: return@launch
            bleManager.connect(saved.address, saved.name, saved.protocol, autoConnect = true)
        }
    }

    private fun pushWidgetSnapshot(sample: BatteryTelemetry, force: Boolean = false) {
        val now = System.currentTimeMillis()
        if (!force && now - lastWidgetPushMs < 2500L) return
        lastWidgetPushMs = now
        val prefs = preferences.value
        val app = getApplication<Application>()
        WidgetSnapshotStore.saveSnapshot(
            context = app,
            telemetry = sample,
            connectionState = connectionState.value,
            useFahrenheit = prefs.useFahrenheit,
            useDarkTheme = prefs.useDarkTheme
        )
        SakoWidgetUpdater.updateAll(app)
    }

    private fun seedSimulationBufferIfEmpty() {
        val now = System.currentTimeMillis()
        val seed = List(36) { idx ->
            val offsetSec = (36 - idx) * 15L
            val t = idx * 0.25
            val power = 1150f + kotlin.math.sin(t).toFloat() * 480f
            val soc = (68f + idx * 0.24f).coerceAtMost(99f)
            val v = 52.8f + (soc - 68f) * 0.045f + kotlin.math.sin(t).toFloat() * 0.08f
            val amps = power / v
            TelemetrySampleEntity(
                id = 0,
                timestampMs = now - offsetSec * 1000L,
                socPercent = soc,
                voltageV = v,
                currentA = amps,
                powerW = power,
                tempC = 28.5f + kotlin.math.cos(t * 0.7).toFloat() * 2.2f,
                deltaMv = 16 + ((idx * 3) % 14),
                isSimulated = true
            )
        }
        _liveBuffer.value = seed
    }

    private fun observeBleTelemetry() {
        viewModelScope.launch {
            bleManager.telemetry.collect { live ->
                val capOverride = preferences.value.nominalCapacityOverrideAh
                val adjusted = if (capOverride > 0f) {
                    live.copy(nominalCapacityAh = capOverride)
                } else {
                    live
                }
                _telemetry.value = adjusted
                recordTelemetrySample(adjusted)
                checkProtectionTransition(adjusted)
            }
        }
    }

    private fun observeBleConnectionTransitions() {
        viewModelScope.launch {
            var prev = bleManager.connectionState.value
            bleManager.connectionState.collect { next ->
                if (next == ConnectionState.CONNECTED && prev != ConnectionState.CONNECTED) {
                    val t = _telemetry.value
                    repository.saveBattery(t.deviceAddress, t.deviceName, t.protocolUsed)
                    WidgetSnapshotStore.saveLastBleDevice(getApplication(), t.deviceAddress, t.deviceName, t.protocolUsed)
                    repository.logEvent("INFO", "Conectado por BLE", "${t.deviceName} (${t.deviceAddress})")
                    pushWidgetSnapshot(t, force = true)
                } else if (next == ConnectionState.DISCONNECTED && prev == ConnectionState.CONNECTED) {
                    repository.logEvent("WARNING", "Batería desconectada", "Se cerró el enlace Bluetooth LE")
                    pushWidgetSnapshot(_telemetry.value, force = true)
                }
                prev = next
            }
        }
    }

    private fun startSimulationLoop() {
        simJob?.cancel()
        simJob = viewModelScope.launch {
            while (isActive) {
                val prefs = preferences.value
                val bleState = bleManager.connectionState.value
                val shouldSimulate = prefs.simulationModeEnabled && bleState != ConnectionState.CONNECTED
                if (shouldSimulate) {
                    val frame = simulator.nextFrame(prefs.nominalCapacityOverrideAh)
                    _telemetry.value = frame
                    recordTelemetrySample(frame)
                    checkProtectionTransition(frame)
                }
                delay(prefs.pollingIntervalMs.coerceIn(500L, 5000L))
            }
        }
    }

    private fun recordTelemetrySample(sample: BatteryTelemetry) {
        val entity = TelemetrySampleEntity(
            timestampMs = sample.lastUpdatedMs,
            socPercent = sample.socPercent,
            voltageV = sample.packVoltage,
            currentA = sample.currentAmps,
            powerW = sample.powerWatts,
            tempC = sample.maxTempCelsius,
            deltaMv = sample.deltaCellMv,
            isSimulated = sample.isSimulated
        )
        _liveBuffer.value = (_liveBuffer.value + entity).takeLast(160)

        // Persist to Room every ~5 seconds to keep storage lean
        if (sample.lastUpdatedMs - lastPersistedMs >= 5000L) {
            lastPersistedMs = sample.lastUpdatedMs
            viewModelScope.launch {
                repository.recordSample(sample)
            }
        }
        pushWidgetSnapshot(sample, force = false)
    }

    private fun checkProtectionTransition(sample: BatteryTelemetry) {
        val hasAlert = sample.protectionFlags.hasAnyAlert
        if (hasAlert && !lastAlertActive) {
            val detail = sample.protectionFlags.activeLabels().joinToString(" · ")
            viewModelScope.launch {
                repository.logEvent("CRITICAL", "Protección BMS activada", detail)
            }
        } else if (!hasAlert && lastAlertActive) {
            viewModelScope.launch {
                repository.logEvent("INFO", "Protección normalizada", "Todas las banderas BMS en estado OK")
            }
        }
        lastAlertActive = hasAlert
    }

    fun selectTab(tab: AppTab) {
        _selectedTab.value = tab
    }

    fun selectScenario(scenario: SimScenario) {
        _activeScenario.value = scenario
        simulator.setScenario(scenario)
        if (connectionState.value == ConnectionState.SIMULATION) {
            _telemetry.value = simulator.nextFrame(preferences.value.nominalCapacityOverrideAh)
        }
    }

    fun selectHistoryRange(range: HistoryRange) {
        _historyRange.value = range
    }

    fun selectHistoryMetric(metric: HistoryMetric) {
        _historyMetric.value = metric
    }

    fun requestMosfetToggle(request: MosfetToggleRequest) {
        _pendingMosfetRequest.value = request
    }

    fun dismissMosfetDialog() {
        _pendingMosfetRequest.value = null
    }

    fun confirmMosfetToggle() {
        val req = _pendingMosfetRequest.value ?: return
        _pendingMosfetRequest.value = null
        val current = _telemetry.value
        val newCharge = if (req.isCharge) req.targetEnabled else current.chargeMosEnabled
        val newDischarge = if (!req.isCharge) req.targetEnabled else current.dischargeMosEnabled

        if (bleManager.connectionState.value == ConnectionState.CONNECTED) {
            bleManager.setMosfetState(newCharge, newDischarge)
        } else {
            simulator.setMosfet(newCharge, newDischarge)
            _telemetry.value = current.copy(
                chargeMosEnabled = newCharge,
                dischargeMosEnabled = newDischarge
            )
        }

        val label = if (req.isCharge) "MOSFET Carga" else "MOSFET Descarga"
        val state = if (req.targetEnabled) "Activado" else "Cortado"
        viewModelScope.launch {
            repository.logEvent("INFO", label, "$state manualmente por el usuario")
        }
    }

    fun startBleScan() {
        bleManager.startScan()
    }

    fun stopBleScan() {
        bleManager.stopScan()
    }

    fun connectToDevice(address: String, name: String) {
        bleManager.connect(address, name, preferences.value.preferredProtocol)
    }

    fun disconnectBle() {
        bleManager.disconnect()
    }

    fun clearStatusMessage() {
        bleManager.clearStatusMessage()
    }

    fun deleteSavedBattery(address: String) {
        viewModelScope.launch { repository.deleteBattery(address) }
    }

    fun clearHistory() {
        _liveBuffer.value = emptyList()
        viewModelScope.launch { repository.clearHistory() }
    }

    fun clearEvents() {
        viewModelScope.launch { repository.clearEvents() }
    }

    fun clearConsole() {
        bleManager.clearConsole()
    }

    suspend fun exportCsv(): String = repository.exportCsv()

    fun setSimulationMode(enabled: Boolean) {
        viewModelScope.launch {
            prefsManager.update { it.copy(simulationModeEnabled = enabled) }
            if (enabled && _liveBuffer.value.isEmpty()) {
                seedSimulationBufferIfEmpty()
            }
        }
    }

    fun setUseFahrenheit(enabled: Boolean) {
        viewModelScope.launch { prefsManager.update { it.copy(useFahrenheit = enabled) } }
    }

    fun setDarkTheme(enabled: Boolean) {
        viewModelScope.launch {
            prefsManager.update { it.copy(useDarkTheme = enabled) }
            delay(100L)
            pushWidgetSnapshot(_telemetry.value, force = true)
        }
    }

    fun setAutoConnectEnabled(enabled: Boolean) {
        viewModelScope.launch {
            prefsManager.update { it.copy(autoConnectEnabled = enabled) }
            if (enabled) maybeAutoConnectSavedBattery()
        }
    }

    fun setProtocol(protocol: BmsProtocol) {
        viewModelScope.launch { prefsManager.update { it.copy(preferredProtocol = protocol) } }
    }

    fun setPollingInterval(intervalMs: Long) {
        bleManager.setPollingInterval(intervalMs)
        viewModelScope.launch { prefsManager.update { it.copy(pollingIntervalMs = intervalMs) } }
    }

    fun setFilterBmsOnly(enabled: Boolean) {
        viewModelScope.launch { prefsManager.update { it.copy(filterBmsOnly = enabled) } }
    }

    fun setNominalCapacityOverride(ah: Float) {
        viewModelScope.launch {
            prefsManager.update { it.copy(nominalCapacityOverrideAh = ah.coerceAtLeast(0f)) }
        }
    }

    fun setLowSocThreshold(value: Int) {
        viewModelScope.launch {
            prefsManager.update { it.copy(lowSocThreshold = value.coerceIn(5, 50)) }
        }
    }

    fun setHighTempThreshold(value: Int) {
        viewModelScope.launch {
            prefsManager.update { it.copy(highTempThresholdC = value.coerceIn(35, 75)) }
        }
    }

    fun setHighDeltaThreshold(value: Int) {
        viewModelScope.launch {
            prefsManager.update { it.copy(highDeltaMvThreshold = value.coerceIn(15, 200)) }
        }
    }

    override fun onCleared() {
        super.onCleared()
        simJob?.cancel()
        bleManager.release()
    }
}
