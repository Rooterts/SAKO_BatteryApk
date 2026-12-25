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
import com.example.model.WidgetCustomization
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
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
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

    private val savedTargetAtLaunch = WidgetSnapshotStore.readLastBleDevice(application)
    private val snapshotAtLaunch = WidgetSnapshotStore.readSnapshot(application)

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

    private val _widgetCustomization = MutableStateFlow(WidgetSnapshotStore.readCustomization(application))
    val widgetCustomization: StateFlow<WidgetCustomization> = _widgetCustomization.asStateFlow()

    private val _hasRegisteredBattery = MutableStateFlow(savedTargetAtLaunch != null)
    val hasRegisteredBattery: StateFlow<Boolean> = _hasRegisteredBattery.asStateFlow()

    private val _telemetry = MutableStateFlow(buildInitialTelemetry())
    val telemetry: StateFlow<BatteryTelemetry> = _telemetry.asStateFlow()

    private val _liveBuffer = MutableStateFlow<List<TelemetrySampleEntity>>(emptyList())

    // Use Eagerly so background telemetry/widget sync never falls back to default simulationModeEnabled=true
    val preferences: StateFlow<AppPreferences> = prefsManager.preferencesFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = AppPreferences(
            simulationModeEnabled = savedTargetAtLaunch == null
        )
    )

    val scannedDevices: StateFlow<List<ScannedBleDevice>> = bleManager.scannedDevices
    val bondedDevices: StateFlow<List<ScannedBleDevice>> = bleManager.bondedDevices
    val consoleLogs: StateFlow<List<ConsoleLogEntry>> = bleManager.consoleLogs
    val statusMessage: StateFlow<String?> = bleManager.statusMessage
    val isReconnecting: StateFlow<Boolean> = bleManager.isReconnecting

    val connectionState: StateFlow<ConnectionState> = combine(
        bleManager.connectionState,
        preferences,
        _hasRegisteredBattery
    ) { bleState, prefs, hasReal ->
        when {
            bleState == ConnectionState.CONNECTED -> ConnectionState.CONNECTED
            bleState == ConnectionState.CONNECTING -> ConnectionState.CONNECTING
            bleState == ConnectionState.SCANNING -> ConnectionState.SCANNING
            prefs.simulationModeEnabled && !hasReal -> ConnectionState.SIMULATION
            prefs.simulationModeEnabled -> ConnectionState.SIMULATION
            else -> ConnectionState.DISCONNECTED
        }
    }.distinctUntilChanged().stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = if (savedTargetAtLaunch != null) ConnectionState.DISCONNECTED else ConnectionState.SIMULATION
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

    val historySamples: StateFlow<List<TelemetrySampleEntity>> = combine(
        _historyRange,
        preferences,
        _hasRegisteredBattery
    ) { range, prefs, hasReal ->
        Triple(range, prefs.simulationModeEnabled, hasReal)
    }.flatMapLatest { (range, simEnabled, hasReal) ->
        val since = System.currentTimeMillis() - range.windowMs
        val realOnly = hasReal && !simEnabled
        combine(repository.observeSamplesSince(since), _liveBuffer) { dbSamples, buffer ->
            (dbSamples + buffer)
                .filter { it.timestampMs >= since && (!realOnly || !it.isSimulated) }
                .distinctBy { "${it.isSimulated}_${it.timestampMs / 1000L}" }
                .sortedBy { it.timestampMs }
        }
    }.stateIn(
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
        observePreferencesForBle()
        bootstrapStateAndAutoConnect()
    }

    private fun buildInitialTelemetry(): BatteryTelemetry {
        val target = savedTargetAtLaunch
        if (target != null) {
            return if (!snapshotAtLaunch.isSimulated && snapshotAtLaunch.deviceAddress == target.address) {
                BatteryTelemetry(
                    deviceName = snapshotAtLaunch.deviceName,
                    deviceAddress = target.address,
                    socPercent = snapshotAtLaunch.socPercent.toFloat(),
                    packVoltage = snapshotAtLaunch.voltageV,
                    currentAmps = snapshotAtLaunch.currentA,
                    remainingCapacityAh = snapshotAtLaunch.remainingAh,
                    nominalCapacityAh = snapshotAtLaunch.nominalAh,
                    protocolUsed = target.protocol,
                    lastUpdatedMs = snapshotAtLaunch.updatedAtMs,
                    isSimulated = false
                )
            } else {
                BatteryTelemetry(
                    deviceName = target.name,
                    deviceAddress = target.address,
                    socPercent = 0f,
                    packVoltage = 0f,
                    currentAmps = 0f,
                    remainingCapacityAh = 0f,
                    nominalCapacityAh = 100f,
                    protocolUsed = target.protocol,
                    lastUpdatedMs = System.currentTimeMillis(),
                    isSimulated = false
                )
            }
        }
        return simulator.nextFrame()
    }

    private fun bootstrapStateAndAutoConnect() {
        viewModelScope.launch {
            val prefs = prefsManager.preferencesFlow.first()
            bleManager.setPollingInterval(prefs.pollingIntervalMs)
            bleManager.setAutoReconnectEnabled(prefs.autoConnectEnabled)
            bleManager.refreshBondedDevices()

            val hasRealInDb = repository.hasSavedBatteries()
            val savedTarget = WidgetSnapshotStore.readLastBleDevice(getApplication())
            val hasReal = savedTarget != null || hasRealInDb
            _hasRegisteredBattery.value = hasReal

            if (hasReal) {
                // Ensure simulation never stays cached once a real battery is registered
                if (prefs.simulationModeEnabled) {
                    prefsManager.update { it.copy(simulationModeEnabled = false) }
                }
                repository.clearSimulatedSamples()
                _liveBuffer.value = _liveBuffer.value.filter { !it.isSimulated }

                // Hydrate last real sample from Room if current snapshot is empty/simulated
                if (_telemetry.value.isSimulated || _telemetry.value.packVoltage <= 0f) {
                    val latestReal = repository.getLatestRealSample()
                    if (latestReal != null) {
                        _telemetry.value = _telemetry.value.copy(
                            socPercent = latestReal.socPercent,
                            packVoltage = latestReal.voltageV,
                            currentAmps = latestReal.currentA,
                            lastUpdatedMs = latestReal.timestampMs,
                            isSimulated = false
                        )
                    }
                }
                pushWidgetSnapshot(_telemetry.value, force = true)
                startSimulationLoop()
                maybeAutoConnectSavedBattery(prefs.autoConnectEnabled)
            } else {
                if (prefs.simulationModeEnabled) {
                    seedSimulationBufferIfEmpty()
                }
                pushWidgetSnapshot(_telemetry.value, force = true)
                startSimulationLoop()
            }
        }
    }

    private fun observePreferencesForBle() {
        viewModelScope.launch {
            preferences.collect { prefs ->
                bleManager.setAutoReconnectEnabled(prefs.autoConnectEnabled)
                bleManager.setPollingInterval(prefs.pollingIntervalMs)
            }
        }
    }

    private fun maybeAutoConnectSavedBattery(enabledOverride: Boolean? = null) {
        viewModelScope.launch {
            val enabled = enabledOverride ?: preferences.value.autoConnectEnabled
            if (!enabled) return@launch
            if (bleManager.connectionState.value == ConnectionState.CONNECTED ||
                bleManager.connectionState.value == ConnectionState.CONNECTING
            ) return@launch
            if (!bleManager.hasBleHardware || !bleManager.hasBlePermissions() || !bleManager.isBluetoothEnabled) {
                return@launch
            }
            val saved = WidgetSnapshotStore.readLastBleDevice(getApplication())
                ?: savedBatteries.value.firstOrNull()?.let {
                    com.example.widget.SavedAutoConnectTarget(
                        address = it.address,
                        name = it.name,
                        protocol = runCatching { BmsProtocol.valueOf(it.protocolName) }
                            .getOrDefault(BmsProtocol.AUTO)
                    )
                }
                ?: return@launch
            bleManager.connectSmart(saved.address, saved.name, saved.protocol)
        }
    }

    fun refreshOnResume() {
        bleManager.refreshBondedDevices()
        bleManager.refreshNow()
        if (bleManager.connectionState.value == ConnectionState.DISCONNECTED &&
            preferences.value.autoConnectEnabled &&
            _hasRegisteredBattery.value
        ) {
            maybeAutoConnectSavedBattery()
        }
    }

    private fun pushWidgetSnapshot(sample: BatteryTelemetry, force: Boolean = false) {
        val now = System.currentTimeMillis()
        if (!force && now - lastWidgetPushMs < 2000L) return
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
        if (_liveBuffer.value.any { it.isSimulated }) return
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
                    _hasRegisteredBattery.value = true
                    lastPersistedMs = 0L // Ensure the very first real frame persists immediately

                    // Turn off cached simulation permanently once a real battery connects
                    prefsManager.update { it.copy(simulationModeEnabled = false) }
                    _liveBuffer.value = _liveBuffer.value.filter { !it.isSimulated }
                    repository.clearSimulatedSamples()

                    repository.saveBattery(t.deviceAddress, t.deviceName, t.protocolUsed)
                    WidgetSnapshotStore.saveLastBleDevice(
                        getApplication(),
                        t.deviceAddress,
                        t.deviceName,
                        t.protocolUsed
                    )
                    repository.logEvent("INFO", "Conectado por BLE", "${t.deviceName} (${t.deviceAddress})")
                    pushWidgetSnapshot(t, force = true)
                } else if (next == ConnectionState.DISCONNECTED && prev == ConnectionState.CONNECTED) {
                    // Save the latest real reading on disconnect
                    val t = _telemetry.value
                    if (!t.isSimulated && t.packVoltage > 0f) {
                        repository.recordSample(t)
                    }
                    repository.logEvent("WARNING", "Batería desconectada", "Se cerró el enlace Bluetooth LE")
                    pushWidgetSnapshot(t, force = true)
                } else if (next == ConnectionState.CONNECTING || next == ConnectionState.SCANNING) {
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
        if (!sample.isSimulated && sample.packVoltage <= 0f) return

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
        _liveBuffer.value = (_liveBuffer.value + entity).takeLast(180)

        // Persist real frames every ~3 seconds (and immediately on first real frame); sim frames every ~8s
        val persistInterval = if (sample.isSimulated) 8000L else 3000L
        if (lastPersistedMs == 0L || sample.lastUpdatedMs - lastPersistedMs >= persistInterval) {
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
        } else if (connectionState.value == ConnectionState.SIMULATION) {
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
        bleManager.connectSmart(address, name, preferences.value.preferredProtocol)
    }

    fun disconnectBle() {
        bleManager.disconnect()
    }

    fun clearStatusMessage() {
        bleManager.clearStatusMessage()
    }

    fun deleteSavedBattery(address: String) {
        viewModelScope.launch {
            repository.deleteBattery(address)
            WidgetSnapshotStore.clearLastBleDevice(getApplication(), ifMatchesAddress = address)
            val stillHas = repository.hasSavedBatteries()
            _hasRegisteredBattery.value = stillHas
            if (!stillHas && preferences.value.simulationModeEnabled) {
                seedSimulationBufferIfEmpty()
            }
        }
    }

    fun clearHistory() {
        _liveBuffer.value = emptyList()
        lastPersistedMs = 0L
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
            if (enabled) {
                seedSimulationBufferIfEmpty()
                if (bleManager.connectionState.value != ConnectionState.CONNECTED) {
                    _telemetry.value = simulator.nextFrame(preferences.value.nominalCapacityOverrideAh)
                }
            } else {
                _liveBuffer.value = _liveBuffer.value.filter { !it.isSimulated }
                if (bleManager.connectionState.value != ConnectionState.CONNECTED) {
                    val latestReal = repository.getLatestRealSample()
                    val saved = WidgetSnapshotStore.readLastBleDevice(getApplication())
                    if (latestReal != null && saved != null) {
                        _telemetry.value = _telemetry.value.copy(
                            deviceName = saved.name,
                            deviceAddress = saved.address,
                            socPercent = latestReal.socPercent,
                            packVoltage = latestReal.voltageV,
                            currentAmps = latestReal.currentA,
                            lastUpdatedMs = latestReal.timestampMs,
                            isSimulated = false
                        )
                    }
                }
            }
            delay(80L)
            pushWidgetSnapshot(_telemetry.value, force = true)
        }
    }

    fun setUseFahrenheit(enabled: Boolean) {
        viewModelScope.launch {
            prefsManager.update { it.copy(useFahrenheit = enabled) }
            delay(80L)
            pushWidgetSnapshot(_telemetry.value, force = true)
        }
    }

    fun setDarkTheme(enabled: Boolean) {
        viewModelScope.launch {
            prefsManager.update { it.copy(useDarkTheme = enabled) }
            delay(80L)
            pushWidgetSnapshot(_telemetry.value, force = true)
        }
    }

    fun setAutoConnectEnabled(enabled: Boolean) {
        viewModelScope.launch {
            prefsManager.update { it.copy(autoConnectEnabled = enabled) }
            bleManager.setAutoReconnectEnabled(enabled)
            if (enabled) maybeAutoConnectSavedBattery(enabledOverride = true)
        }
    }

    fun updateWidgetCustomization(transform: (WidgetCustomization) -> WidgetCustomization) {
        val updated = transform(_widgetCustomization.value)
        _widgetCustomization.value = updated
        val app = getApplication<Application>()
        WidgetSnapshotStore.saveCustomization(app, updated)
        SakoWidgetUpdater.updateAll(app)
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
        val t = _telemetry.value
        if (!t.isSimulated && t.packVoltage > 0f) {
            WidgetSnapshotStore.saveSnapshot(
                context = getApplication(),
                telemetry = t,
                connectionState = connectionState.value,
                useFahrenheit = preferences.value.useFahrenheit,
                useDarkTheme = preferences.value.useDarkTheme
            )
        }
        bleManager.release()
    }
}
