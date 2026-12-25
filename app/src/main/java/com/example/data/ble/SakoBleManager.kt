package com.example.data.ble

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.location.LocationManager
import android.os.Build
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import com.example.model.BatteryTelemetry
import com.example.model.BmsProtocol
import com.example.model.ConnectionState
import com.example.model.ConsoleLogEntry
import com.example.model.ScannedBleDevice
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

/**
 * Enhanced Android BLE client for SAKO / JBD / JK / Pace / ESP32 BMS packs.
 * - Includes bondedDevices lookup & Classic BT discovery fallback for Huawei EMUI / Honor MagicOS.
 * - Serializes CCCD notification enable before the first poll so real telemetry arrives immediately.
 * - Uses smart direct-then-backoff auto-reconnection to recover quickly from link drops and GATT 133.
 */
class SakoBleManager(private val context: Context) {

    private val bluetoothManager: BluetoothManager? =
        context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
    private val bluetoothAdapter: BluetoothAdapter?
        get() = bluetoothManager?.adapter

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var scanJob: Job? = null
    private var pollJob: Job? = null
    private var reconnectJob: Job? = null
    private var connectTimeoutJob: Job? = null
    private var descriptorFallbackJob: Job? = null

    private var gatt: BluetoothGatt? = null
    private var writeCharacteristic: BluetoothGattCharacteristic? = null
    private var notifyCharacteristic: BluetoothGattCharacteristic? = null
    private val assembler = JbdFrameAssembler()
    private val logSeq = AtomicLong(1L)
    private val pollingStartedForConnection = AtomicBoolean(false)
    private var hwVersionRequested = false

    private var classicReceiverRegistered = false
    private var activeTarget: ReconnectTarget? = null
    private var userExplicitDisconnect = false
    private var reconnectAttempts = 0
    private var useAutoTransportFallback = false
    private var autoReconnectEnabled = true

    private var currentTelemetry = BatteryTelemetry(isSimulated = false)

    private val _connectionState = MutableStateFlow(ConnectionState.DISCONNECTED)
    val connectionState: StateFlow<ConnectionState> = _connectionState.asStateFlow()

    private val _scannedDevices = MutableStateFlow<List<ScannedBleDevice>>(emptyList())
    val scannedDevices: StateFlow<List<ScannedBleDevice>> = _scannedDevices.asStateFlow()

    private val _bondedDevices = MutableStateFlow<List<ScannedBleDevice>>(emptyList())
    val bondedDevices: StateFlow<List<ScannedBleDevice>> = _bondedDevices.asStateFlow()

    private val _telemetry = MutableSharedFlow<BatteryTelemetry>(extraBufferCapacity = 24)
    val telemetry: SharedFlow<BatteryTelemetry> = _telemetry.asSharedFlow()

    private val _consoleLogs = MutableStateFlow<List<ConsoleLogEntry>>(emptyList())
    val consoleLogs: StateFlow<List<ConsoleLogEntry>> = _consoleLogs.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    private val _isReconnecting = MutableStateFlow(false)
    val isReconnecting: StateFlow<Boolean> = _isReconnecting.asStateFlow()

    private var pollIntervalMs: Long = 1500L

    val hasBleHardware: Boolean
        get() = context.packageManager.hasSystemFeature(PackageManager.FEATURE_BLUETOOTH_LE) &&
            bluetoothAdapter != null

    val isBluetoothEnabled: Boolean
        get() = try {
            bluetoothAdapter?.isEnabled == true
        } catch (_: SecurityException) {
            false
        }

    val isLocationEnabled: Boolean
        get() = try {
            val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
            lm != null && LocationManagerCompat.isLocationEnabled(lm)
        } catch (_: Exception) {
            true
        }

    fun hasBlePermissions(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(context, android.Manifest.permission.BLUETOOTH_SCAN) ==
                PackageManager.PERMISSION_GRANTED &&
                ContextCompat.checkSelfPermission(context, android.Manifest.permission.BLUETOOTH_CONNECT) ==
                PackageManager.PERMISSION_GRANTED
        } else {
            ContextCompat.checkSelfPermission(context, android.Manifest.permission.ACCESS_FINE_LOCATION) ==
                PackageManager.PERMISSION_GRANTED
        }
    }

    fun setPollingInterval(intervalMs: Long) {
        pollIntervalMs = intervalMs.coerceIn(500L, 10_000L)
    }

    fun setAutoReconnectEnabled(enabled: Boolean) {
        autoReconnectEnabled = enabled
        if (!enabled) {
            reconnectJob?.cancel()
            reconnectJob = null
            _isReconnecting.value = false
        }
    }

    fun clearConsole() {
        _consoleLogs.value = emptyList()
    }

    fun clearStatusMessage() {
        _statusMessage.value = null
    }

    private fun appendLog(direction: String, payload: String) {
        val entry = ConsoleLogEntry(
            id = logSeq.getAndIncrement(),
            timestampMs = System.currentTimeMillis(),
            direction = direction,
            payload = payload
        )
        _consoleLogs.update { list -> (listOf(entry) + list).take(100) }
    }

    @SuppressLint("MissingPermission")
    fun refreshBondedDevices(): List<ScannedBleDevice> {
        if (!hasBleHardware || !hasBlePermissions()) {
            _bondedDevices.value = emptyList()
            return emptyList()
        }
        val list = try {
            bluetoothAdapter?.bondedDevices.orEmpty().mapNotNull { device ->
                val addr = device.address ?: return@mapNotNull null
                val rawName = try {
                    device.name?.takeIf { it.isNotBlank() } ?: "Dispositivo emparejado"
                } catch (_: SecurityException) {
                    "Dispositivo emparejado"
                }
                val likely = isLikelyBmsName(rawName) ||
                    device.uuids?.any { it.uuid in KNOWN_SERVICE_UUIDS } == true
                ScannedBleDevice(
                    address = addr,
                    name = rawName,
                    rssi = 0,
                    isLikelyBms = likely,
                    isBonded = true,
                    source = "Emparejado"
                )
            }.sortedWith(
                compareByDescending<ScannedBleDevice> { it.isLikelyBms }
                    .thenBy { it.name.lowercase() }
            )
        } catch (_: SecurityException) {
            emptyList()
        }
        _bondedDevices.value = list
        return list
    }

    @SuppressLint("MissingPermission")
    fun startScan() {
        if (!hasBleHardware) {
            _statusMessage.value = "Bluetooth LE no disponible en este dispositivo"
            return
        }
        if (!hasBlePermissions()) {
            _statusMessage.value = "Concede permisos de Bluetooth para escanear"
            return
        }
        val adapter = bluetoothAdapter
        if (adapter == null || !isBluetoothEnabled) {
            _statusMessage.value = "Activa Bluetooth para buscar baterías"
            return
        }
        val scanner = adapter.bluetoothLeScanner

        stopScan()
        val bonded = refreshBondedDevices()
        // Pre-seed scanned list with paired devices so EMUI/Huawei users always see them immediately
        _scannedDevices.value = bonded
        _connectionState.value = ConnectionState.SCANNING
        appendLog(
            "INFO",
            "Escaneo iniciado (emparejados: ${bonded.size}, ubicación: ${if (isLocationEnabled) "ON" else "OFF"})"
        )

        val settingsBuilder = ScanSettings.Builder()
            .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
            .setCallbackType(ScanSettings.CALLBACK_TYPE_ALL_MATCHES)
            .setMatchMode(ScanSettings.MATCH_MODE_AGGRESSIVE)
            .setNumOfMatches(ScanSettings.MATCH_NUM_MAX_ADVERTISEMENT)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            settingsBuilder.setLegacy(true)
        }

        var bleScanStarted = false
        if (scanner != null) {
            try {
                scanner.startScan(null, settingsBuilder.build(), scanCallback)
                bleScanStarted = true
            } catch (e: SecurityException) {
                appendLog("INFO", "Permiso BLE denegado: ${e.message}")
            } catch (e: Exception) {
                appendLog("INFO", "Error iniciando escaneo BLE: ${e.message}")
            }
        }

        if (!bleScanStarted) {
            appendLog("INFO", "BLE scanner no disponible, probando descubrimiento BT clásico…")
            startClassicDiscoveryFallback()
        }

        scanJob = scope.launch {
            delay(6_500L)
            val foundAnyUnbondedBms = _scannedDevices.value.any { !it.isBonded && it.isLikelyBms }
            val foundAnyUnbonded = _scannedDevices.value.any { !it.isBonded }
            if (!foundAnyUnbondedBms && isActive && _connectionState.value == ConnectionState.SCANNING) {
                // Stop BLE briefly to run Classic/Dual-mode discovery (helps Huawei Nova 13i / EMUI)
                try {
                    if (hasBlePermissions()) {
                        bluetoothAdapter?.bluetoothLeScanner?.stopScan(scanCallback)
                    }
                } catch (_: Exception) {
                }
                if (!foundAnyUnbonded && !isLocationEnabled) {
                    appendLog("INFO", "Sin resultados BLE; activa Ubicación (GPS) si usas Huawei/EMUI")
                    _statusMessage.value = "Si no aparece la batería, activa Ubicación (GPS) o emparéjala en Ajustes BT"
                } else {
                    appendLog("INFO", "Buscando dispositivos BT clásicos / dual-mode…")
                }
                startClassicDiscoveryFallback()
                delay(6_500L)
            }
            stopScan()
        }
    }

    @SuppressLint("MissingPermission")
    private fun startClassicDiscoveryFallback() {
        val adapter = bluetoothAdapter ?: return
        if (!hasBlePermissions()) return
        registerClassicReceiver()
        try {
            if (adapter.isDiscovering) adapter.cancelDiscovery()
            val ok = adapter.startDiscovery()
            appendLog("INFO", if (ok) "Descubrimiento BT clásico activo" else "No se pudo iniciar descubrimiento BT")
        } catch (_: SecurityException) {
        } catch (_: Exception) {
        }
    }

    private fun registerClassicReceiver() {
        if (classicReceiverRegistered) return
        val filter = IntentFilter().apply {
            addAction(BluetoothDevice.ACTION_FOUND)
            addAction(BluetoothAdapter.ACTION_DISCOVERY_FINISHED)
        }
        try {
            ContextCompat.registerReceiver(
                context,
                classicReceiver,
                filter,
                ContextCompat.RECEIVER_EXPORTED
            )
            classicReceiverRegistered = true
        } catch (_: Exception) {
        }
    }

    private fun unregisterClassicReceiver() {
        if (!classicReceiverRegistered) return
        try {
            context.unregisterReceiver(classicReceiver)
        } catch (_: Exception) {
        }
        classicReceiverRegistered = false
    }

    @SuppressLint("MissingPermission")
    fun stopScan() {
        scanJob?.cancel()
        scanJob = null
        try {
            if (hasBlePermissions()) {
                bluetoothAdapter?.bluetoothLeScanner?.stopScan(scanCallback)
                if (bluetoothAdapter?.isDiscovering == true) {
                    bluetoothAdapter?.cancelDiscovery()
                }
            }
        } catch (_: Exception) {
        }
        unregisterClassicReceiver()
        if (_connectionState.value == ConnectionState.SCANNING) {
            _connectionState.value = ConnectionState.DISCONNECTED
            appendLog("INFO", "Escaneo finalizado (${_scannedDevices.value.size} disp.)")
        }
    }

    @SuppressLint("MissingPermission")
    fun connect(
        address: String,
        displayName: String,
        protocol: BmsProtocol,
        autoConnect: Boolean = false
    ) {
        if (!hasBleHardware || !hasBlePermissions()) {
            if (!autoConnect) {
                _statusMessage.value = "Verifica permisos y estado de Bluetooth"
            }
            return
        }
        if (!isBluetoothEnabled) {
            if (!autoConnect) {
                _statusMessage.value = "Activa Bluetooth para conectar"
            }
            return
        }

        userExplicitDisconnect = false
        activeTarget = ReconnectTarget(address, displayName.ifBlank { "SAKO BMS" }, protocol)
        if (!autoConnect) {
            reconnectAttempts = 0
            useAutoTransportFallback = false
        }

        reconnectJob?.cancel()
        reconnectJob = null
        connectTimeoutJob?.cancel()
        stopScan()
        disconnectInternal(keepTarget = true)

        val device: BluetoothDevice = try {
            bluetoothAdapter?.getRemoteDevice(address)
        } catch (_: IllegalArgumentException) {
            null
        } ?: run {
            if (!autoConnect) {
                _statusMessage.value = "Dirección Bluetooth inválida"
            }
            return
        }

        // Preserve previous real readings when reconnecting to the same battery
        if (currentTelemetry.deviceAddress != address || currentTelemetry.isSimulated) {
            currentTelemetry = BatteryTelemetry(
                deviceName = displayName.ifBlank { "SAKO BMS" },
                deviceAddress = address,
                protocolUsed = protocol,
                isSimulated = false
            )
        }

        _connectionState.value = ConnectionState.CONNECTING
        _isReconnecting.value = reconnectAttempts > 0 || autoConnect

        val transport = when {
            useAutoTransportFallback -> BluetoothDevice.TRANSPORT_AUTO
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.M &&
                device.type == BluetoothDevice.DEVICE_TYPE_CLASSIC -> BluetoothDevice.TRANSPORT_AUTO
            else -> BluetoothDevice.TRANSPORT_LE
        }

        appendLog(
            "INFO",
            when {
                autoConnect -> "Escucha auto-conexión BLE en espera para ${displayName.ifBlank { address }}…"
                reconnectAttempts > 0 -> "Reintento #$reconnectAttempts con $displayName ($address)…"
                else -> "Conectando rápido a $displayName ($address)…"
            }
        )

        try {
            gatt = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                device.connectGatt(context, autoConnect, gattCallback, transport)
            } else {
                device.connectGatt(context, autoConnect, gattCallback)
            }
            if (!autoConnect) {
                // If direct connect hangs past 9s (e.g., out of range), switch smoothly to passive autoConnect
                connectTimeoutJob = scope.launch {
                    delay(9_000L)
                    if (_connectionState.value == ConnectionState.CONNECTING && !userExplicitDisconnect) {
                        appendLog("INFO", "Tiempo de espera agotado; pasando a espera automática cercana…")
                        scheduleNextReconnect(usePassiveFallback = true)
                    }
                }
            }
        } catch (e: SecurityException) {
            if (!autoConnect) {
                _statusMessage.value = "Permiso Bluetooth requerido para conectar"
            }
            _connectionState.value = ConnectionState.DISCONNECTED
            _isReconnecting.value = false
        }
    }

    /**
     * Fast direct connect attempt first; gracefully falls back to passive autoConnect if out of range.
     */
    fun connectSmart(address: String, displayName: String, protocol: BmsProtocol) {
        if (_connectionState.value == ConnectionState.CONNECTED) return
        if (_connectionState.value == ConnectionState.CONNECTING && activeTarget?.address == address) return
        connect(address, displayName, protocol, autoConnect = false)
    }

    fun disconnect() {
        userExplicitDisconnect = true
        activeTarget = null
        reconnectAttempts = 0
        reconnectJob?.cancel()
        reconnectJob = null
        connectTimeoutJob?.cancel()
        _isReconnecting.value = false
        disconnectInternal(keepTarget = false)
        _connectionState.value = ConnectionState.DISCONNECTED
        appendLog("INFO", "Desconectado de la batería")
    }

    fun refreshNow() {
        if (_connectionState.value == ConnectionState.CONNECTED) {
            scope.launch {
                writeFrame(BmsProtocolParser.CMD_BASIC_INFO)
                delay(180L)
                writeFrame(BmsProtocolParser.CMD_CELL_VOLTAGES)
            }
        } else {
            val target = activeTarget
            if (target != null && !userExplicitDisconnect && autoReconnectEnabled && isBluetoothEnabled) {
                connectSmart(target.address, target.name, target.protocol)
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun disconnectInternal(keepTarget: Boolean) {
        pollJob?.cancel()
        pollJob = null
        descriptorFallbackJob?.cancel()
        descriptorFallbackJob = null
        connectTimeoutJob?.cancel()
        connectTimeoutJob = null
        pollingStartedForConnection.set(false)
        hwVersionRequested = false
        assembler.clear()
        writeCharacteristic = null
        notifyCharacteristic = null
        try {
            gatt?.disconnect()
            gatt?.close()
        } catch (_: Exception) {
        }
        gatt = null
        if (!keepTarget) {
            _isReconnecting.value = false
        }
    }

    private fun scheduleNextReconnect(usePassiveFallback: Boolean = false) {
        if (userExplicitDisconnect || !autoReconnectEnabled) {
            _connectionState.value = ConnectionState.DISCONNECTED
            _isReconnecting.value = false
            return
        }
        val target = activeTarget ?: run {
            _connectionState.value = ConnectionState.DISCONNECTED
            _isReconnecting.value = false
            return
        }
        if (!hasBleHardware || !hasBlePermissions() || !isBluetoothEnabled) {
            _connectionState.value = ConnectionState.DISCONNECTED
            _isReconnecting.value = false
            return
        }

        reconnectJob?.cancel()
        disconnectInternal(keepTarget = true)

        if (usePassiveFallback || reconnectAttempts >= 3) {
            _isReconnecting.value = true
            connect(target.address, target.name, target.protocol, autoConnect = true)
            return
        }

        reconnectAttempts++
        useAutoTransportFallback = reconnectAttempts >= 2
        val backoffMs = when (reconnectAttempts) {
            1 -> 1_200L
            2 -> 2_600L
            else -> 4_800L
        }
        _connectionState.value = ConnectionState.CONNECTING
        _isReconnecting.value = true
        appendLog("INFO", "Reconectando en ${backoffMs / 1000f}s (intento $reconnectAttempts/3)…")
        reconnectJob = scope.launch {
            delay(backoffMs)
            if (!userExplicitDisconnect && autoReconnectEnabled) {
                connect(target.address, target.name, target.protocol, autoConnect = false)
            }
        }
    }

    private fun refreshGattCache(gatt: BluetoothGatt) {
        try {
            val method = gatt.javaClass.getMethod("refresh")
            val ok = method.invoke(gatt) as? Boolean ?: false
            if (ok) appendLog("INFO", "Caché GATT refrescada")
        } catch (_: Exception) {
        }
    }

    fun setMosfetState(chargeEnabled: Boolean, dischargeEnabled: Boolean) {
        val frame = BmsProtocolParser.buildMosfetControlCommand(chargeEnabled, dischargeEnabled)
        writeFrame(frame)
    }

    @SuppressLint("MissingPermission")
    private fun writeFrame(bytes: ByteArray) {
        val activeGatt = gatt ?: return
        val characteristic = writeCharacteristic ?: return
        if (!hasBlePermissions()) return

        val props = characteristic.properties
        val writeType = if ((props and BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE) != 0) {
            BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE
        } else {
            BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
        }

        appendLog("TX", BmsProtocolParser.toHex(bytes))
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                activeGatt.writeCharacteristic(characteristic, bytes, writeType)
            } else {
                @Suppress("DEPRECATION")
                characteristic.value = bytes
                @Suppress("DEPRECATION")
                characteristic.writeType = writeType
                @Suppress("DEPRECATION")
                activeGatt.writeCharacteristic(characteristic)
            }
        } catch (_: Exception) {
            appendLog("INFO", "Error enviando trama TX")
        }
    }

    private fun mergeScannedDevice(entry: ScannedBleDevice) {
        _scannedDevices.update { current ->
            val map = current.associateBy { it.address }.toMutableMap()
            val prev = map[entry.address]
            val mergedName = when {
                !entry.name.startsWith("Dispositivo ") -> entry.name
                prev != null -> prev.name
                else -> entry.name
            }
            val mergedSource = when {
                prev?.isBonded == true || entry.isBonded -> "Emparejado"
                entry.source == "BLE" || prev?.source == "BLE" -> "BLE"
                else -> entry.source
            }
            val mergedEntry = entry.copy(
                name = mergedName,
                isBonded = (prev?.isBonded == true) || entry.isBonded,
                isLikelyBms = (prev?.isLikelyBms == true) || entry.isLikelyBms || isLikelyBmsName(mergedName),
                rssi = if (entry.rssi != 0) entry.rssi else (prev?.rssi ?: 0),
                source = mergedSource
            )
            map[entry.address] = mergedEntry
            map.values.sortedWith(
                compareByDescending<ScannedBleDevice> { it.isLikelyBms }
                    .thenByDescending { it.isBonded }
                    .thenByDescending { if (it.rssi == 0) -120 else it.rssi }
            )
        }
    }

    private val classicReceiver = object : BroadcastReceiver() {
        @SuppressLint("MissingPermission")
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                BluetoothDevice.ACTION_FOUND -> {
                    val device: BluetoothDevice? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
                    } else {
                        @Suppress("DEPRECATION")
                        intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
                    }
                    device ?: return
                    val address = device.address ?: return
                    val rssi = intent.getShortExtra(BluetoothDevice.EXTRA_RSSI, Short.MIN_VALUE).toInt()
                        .takeIf { it != Short.MIN_VALUE.toInt() } ?: 0
                    val name = try {
                        device.name?.takeIf { it.isNotBlank() } ?: "Dispositivo BT"
                    } catch (_: SecurityException) {
                        "Dispositivo BT"
                    }
                    val bonded = try {
                        device.bondState == BluetoothDevice.BOND_BONDED
                    } catch (_: SecurityException) {
                        false
                    }
                    mergeScannedDevice(
                        ScannedBleDevice(
                            address = address,
                            name = name,
                            rssi = rssi,
                            isLikelyBms = isLikelyBmsName(name),
                            isBonded = bonded,
                            source = if (bonded) "Emparejado" else "BT"
                        )
                    )
                }
                BluetoothAdapter.ACTION_DISCOVERY_FINISHED -> {
                    appendLog("INFO", "Descubrimiento BT clásico finalizado")
                }
            }
        }
    }

    private val scanCallback = object : ScanCallback() {
        @SuppressLint("MissingPermission")
        override fun onScanResult(callbackType: Int, result: ScanResult) {
            processScanResult(result)
        }

        @SuppressLint("MissingPermission")
        override fun onBatchScanResults(results: MutableList<ScanResult>) {
            results.forEach(::processScanResult)
        }

        override fun onScanFailed(errorCode: Int) {
            val reason = when (errorCode) {
                SCAN_FAILED_ALREADY_STARTED -> "Escaneo ya iniciado"
                SCAN_FAILED_APPLICATION_REGISTRATION_FAILED -> "Fallo registro Bluetooth (reintenta)"
                SCAN_FAILED_INTERNAL_ERROR -> "Error interno BLE"
                SCAN_FAILED_FEATURE_UNSUPPORTED -> "Función BLE no soportada"
                else -> "Error BLE #$errorCode"
            }
            appendLog("INFO", "BLE onScanFailed: $reason")
            _statusMessage.value = "Escaneo BLE: $reason. Probando búsqueda BT clásica…"
            startClassicDiscoveryFallback()
        }

        @SuppressLint("MissingPermission")
        private fun processScanResult(result: ScanResult) {
            val device = result.device ?: return
            val address = device.address ?: return
            val advName = result.scanRecord?.deviceName?.takeIf { it.isNotBlank() }
            val rawName = try {
                advName ?: device.name?.takeIf { it.isNotBlank() } ?: "Dispositivo BLE"
            } catch (_: SecurityException) {
                advName ?: "Dispositivo BLE"
            }
            val bonded = try {
                device.bondState == BluetoothDevice.BOND_BONDED
            } catch (_: SecurityException) {
                false
            }
            val hasBmsUuid = result.scanRecord?.serviceUuids?.any {
                it.uuid in KNOWN_SERVICE_UUIDS
            } == true
            val isLikelyBms = hasBmsUuid || isLikelyBmsName(rawName)

            mergeScannedDevice(
                ScannedBleDevice(
                    address = address,
                    name = rawName,
                    rssi = result.rssi,
                    isLikelyBms = isLikelyBms,
                    isBonded = bonded,
                    source = "BLE"
                )
            )
        }
    }

    private val gattCallback = object : BluetoothGattCallback() {
        @SuppressLint("MissingPermission")
        override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
            connectTimeoutJob?.cancel()
            if (status != BluetoothGatt.GATT_SUCCESS && newState != BluetoothProfile.STATE_CONNECTED) {
                appendLog("INFO", "Error GATT ($status)")
                if (status == 133) {
                    refreshGattCache(gatt)
                }
                if (!userExplicitDisconnect && autoReconnectEnabled && activeTarget != null) {
                    scheduleNextReconnect()
                } else {
                    disconnectInternal(keepTarget = false)
                    _connectionState.value = ConnectionState.DISCONNECTED
                    _statusMessage.value = "No se pudo conectar (código $status)"
                }
                return
            }
            when (newState) {
                BluetoothProfile.STATE_CONNECTED -> {
                    reconnectAttempts = 0
                    _isReconnecting.value = false
                    appendLog("INFO", "Enlace establecido. Negociando MTU y servicios…")
                    try {
                        val requested = gatt.requestMtu(247)
                        if (!requested) {
                            gatt.discoverServices()
                        }
                    } catch (_: Exception) {
                        gatt.discoverServices()
                    }
                }
                BluetoothProfile.STATE_DISCONNECTED -> {
                    appendLog("INFO", "Enlace BLE cerrado (status $status)")
                    if (!userExplicitDisconnect && autoReconnectEnabled && activeTarget != null) {
                        scheduleNextReconnect()
                    } else {
                        disconnectInternal(keepTarget = false)
                        _connectionState.value = ConnectionState.DISCONNECTED
                    }
                }
            }
        }

        @SuppressLint("MissingPermission")
        override fun onMtuChanged(gatt: BluetoothGatt, mtu: Int, status: Int) {
            appendLog("INFO", "MTU negociado: $mtu")
            try {
                gatt.discoverServices()
            } catch (_: Exception) {
                scheduleNextReconnect()
            }
        }

        @SuppressLint("MissingPermission")
        override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) {
            if (status != BluetoothGatt.GATT_SUCCESS) {
                appendLog("INFO", "Fallo al descubrir servicios ($status)")
                refreshGattCache(gatt)
                scheduleNextReconnect()
                return
            }
            val matched = findBmsCharacteristics(gatt)
            if (matched == null) {
                appendLog("INFO", "Servicio UART/BMS no encontrado")
                _statusMessage.value = "Dispositivo sin servicio BMS compatible"
                disconnect()
                return
            }
            notifyCharacteristic = matched.first
            writeCharacteristic = matched.second
            pollingStartedForConnection.set(false)
            _connectionState.value = ConnectionState.CONNECTED
            _isReconnecting.value = false

            val wroteDescriptor = enableNotifications(gatt, matched.first)
            if (!wroteDescriptor) {
                startPollingLoop(immediate = true)
            } else {
                // Safety fallback if the BMS doesn't invoke onDescriptorWrite promptly
                descriptorFallbackJob?.cancel()
                descriptorFallbackJob = scope.launch {
                    delay(550L)
                    startPollingLoop(immediate = true)
                }
            }
        }

        override fun onDescriptorWrite(
            gatt: BluetoothGatt,
            descriptor: BluetoothGattDescriptor,
            status: Int
        ) {
            if (descriptor.uuid == CCCD_UUID) {
                descriptorFallbackJob?.cancel()
                appendLog("INFO", "Notificaciones BMS activas (status $status)")
                startPollingLoop(immediate = true)
            }
        }

        @Deprecated("Deprecated in Java")
        override fun onCharacteristicChanged(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic
        ) {
            @Suppress("DEPRECATION")
            val data = characteristic.value ?: return
            handleIncomingBytes(data)
        }

        override fun onCharacteristicChanged(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            value: ByteArray
        ) {
            handleIncomingBytes(value)
        }
    }

    private fun handleIncomingBytes(data: ByteArray) {
        appendLog("RX", BmsProtocolParser.toHex(data))
        val frames = assembler.append(data)
        frames.forEach { frame ->
            val updated = BmsProtocolParser.parseJbdFrame(frame, currentTelemetry)
            if (updated != null) {
                currentTelemetry = updated
                _telemetry.tryEmit(updated)
            }
        }
    }

    private fun findBmsCharacteristics(
        gatt: BluetoothGatt
    ): Pair<BluetoothGattCharacteristic, BluetoothGattCharacteristic>? {
        for (pair in SERVICE_PROFILES) {
            val service = gatt.getService(pair.service) ?: continue
            val notify = service.getCharacteristic(pair.notify) ?: continue
            val write = service.getCharacteristic(pair.write) ?: notify
            return notify to write
        }
        // Fallback: first service with notify/indicate + write characteristic
        for (service in gatt.services) {
            val notify = service.characteristics.firstOrNull {
                (it.properties and BluetoothGattCharacteristic.PROPERTY_NOTIFY) != 0 ||
                    (it.properties and BluetoothGattCharacteristic.PROPERTY_INDICATE) != 0
            }
            val write = service.characteristics.firstOrNull {
                (it.properties and BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE) != 0 ||
                    (it.properties and BluetoothGattCharacteristic.PROPERTY_WRITE) != 0
            }
            if (notify != null && write != null) {
                return notify to write
            }
        }
        return null
    }

    @SuppressLint("MissingPermission")
    private fun enableNotifications(gatt: BluetoothGatt, characteristic: BluetoothGattCharacteristic): Boolean {
        return try {
            gatt.setCharacteristicNotification(characteristic, true)
            val descriptor = characteristic.getDescriptor(CCCD_UUID) ?: return false
            val value = if ((characteristic.properties and BluetoothGattCharacteristic.PROPERTY_NOTIFY) != 0) {
                BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
            } else {
                BluetoothGattDescriptor.ENABLE_INDICATION_VALUE
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                gatt.writeDescriptor(descriptor, value) == 0
            } else {
                @Suppress("DEPRECATION")
                descriptor.value = value
                @Suppress("DEPRECATION")
                gatt.writeDescriptor(descriptor)
            }
        } catch (_: Exception) {
            false
        }
    }

    private fun startPollingLoop(immediate: Boolean = false) {
        if (!pollingStartedForConnection.compareAndSet(false, true)) return
        pollJob?.cancel()
        pollJob = scope.launch {
            if (!immediate) delay(120L)
            while (isActive && _connectionState.value == ConnectionState.CONNECTED) {
                // Always request BASIC_INFO first so SOC/V/A/W update instantaneously
                writeFrame(BmsProtocolParser.CMD_BASIC_INFO)
                delay(200L)
                writeFrame(BmsProtocolParser.CMD_CELL_VOLTAGES)
                if (!hwVersionRequested) {
                    hwVersionRequested = true
                    delay(200L)
                    writeFrame(BmsProtocolParser.CMD_HW_VERSION)
                }
                delay(pollIntervalMs)
            }
        }
    }

    fun release() {
        userExplicitDisconnect = true
        reconnectJob?.cancel()
        reconnectJob = null
        stopScan()
        disconnectInternal(keepTarget = false)
    }

    private data class ReconnectTarget(
        val address: String,
        val name: String,
        val protocol: BmsProtocol
    )

    private data class ServiceProfile(
        val service: UUID,
        val notify: UUID,
        val write: UUID
    )

    companion object {
        private val CCCD_UUID: UUID = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")

        private val SERVICE_PROFILES = listOf(
            // JBD / Xiaoxiang / SAKO LFP-BT classic
            ServiceProfile(
                service = UUID.fromString("0000ff00-0000-1000-8000-00805f9b34fb"),
                notify = UUID.fromString("0000ff01-0000-1000-8000-00805f9b34fb"),
                write = UUID.fromString("0000ff02-0000-1000-8000-00805f9b34fb")
            ),
            // HM-10 / transparent UART
            ServiceProfile(
                service = UUID.fromString("0000ffe0-0000-1000-8000-00805f9b34fb"),
                notify = UUID.fromString("0000ffe1-0000-1000-8000-00805f9b34fb"),
                write = UUID.fromString("0000ffe1-0000-1000-8000-00805f9b34fb")
            ),
            // Nordic UART (ESP32 RS485/CAN bridges)
            ServiceProfile(
                service = UUID.fromString("6e400001-b5a3-f393-e0a9-e50e24dcca9e"),
                notify = UUID.fromString("6e400003-b5a3-f393-e0a9-e50e24dcca9e"),
                write = UUID.fromString("6e400002-b5a3-f393-e0a9-e50e24dcca9e")
            )
        )

        private val KNOWN_SERVICE_UUIDS = SERVICE_PROFILES.map { it.service }.toSet()

        private val BMS_NAME_KEYWORDS = listOf(
            "sako", "bms", "lfp", "lifepo", "jbd", "xiaoxiang", "jk-", "jkbms",
            "pace", "pylon", "bat", "sun", "energy", "smart", "li-", "liion",
            "lithium", "solar", "48v", "51.2", "24v", "12v", "seplos", "daly",
            "ant", "hc-0", "hm-10", "jd-", "mlt", "bt-", "ess"
        )

        internal fun isLikelyBmsName(name: String): Boolean {
            val lower = name.lowercase()
            return BMS_NAME_KEYWORDS.any { lower.contains(it) }
        }
    }
}
