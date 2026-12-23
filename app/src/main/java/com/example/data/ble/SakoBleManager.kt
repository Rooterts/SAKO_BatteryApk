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
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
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
import java.util.concurrent.atomic.AtomicLong

/**
 * Real Android Bluetooth Low Energy client supporting standard SAKO / JBD / JK / ESP32 UART services.
 */
class SakoBleManager(private val context: Context) {

    private val bluetoothManager: BluetoothManager? =
        context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
    private val bluetoothAdapter: BluetoothAdapter?
        get() = bluetoothManager?.adapter

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var scanJob: Job? = null
    private var pollJob: Job? = null
    private var gatt: BluetoothGatt? = null
    private var writeCharacteristic: BluetoothGattCharacteristic? = null
    private var notifyCharacteristic: BluetoothGattCharacteristic? = null
    private val assembler = JbdFrameAssembler()
    private val logSeq = AtomicLong(1L)

    private var currentTelemetry = BatteryTelemetry(isSimulated = false)

    private val _connectionState = MutableStateFlow(ConnectionState.DISCONNECTED)
    val connectionState: StateFlow<ConnectionState> = _connectionState.asStateFlow()

    private val _scannedDevices = MutableStateFlow<List<ScannedBleDevice>>(emptyList())
    val scannedDevices: StateFlow<List<ScannedBleDevice>> = _scannedDevices.asStateFlow()

    private val _telemetry = MutableSharedFlow<BatteryTelemetry>(extraBufferCapacity = 16)
    val telemetry: SharedFlow<BatteryTelemetry> = _telemetry.asSharedFlow()

    private val _consoleLogs = MutableStateFlow<List<ConsoleLogEntry>>(emptyList())
    val consoleLogs: StateFlow<List<ConsoleLogEntry>> = _consoleLogs.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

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
        _consoleLogs.update { list -> (listOf(entry) + list).take(80) }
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
        val scanner = bluetoothAdapter?.bluetoothLeScanner ?: run {
            _statusMessage.value = "Activa Bluetooth para buscar baterías"
            return
        }

        stopScan()
        _scannedDevices.value = emptyList()
        _connectionState.value = ConnectionState.SCANNING
        appendLog("INFO", "Escaneo BLE iniciado")

        val settings = ScanSettings.Builder()
            .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
            .build()
        try {
            scanner.startScan(null, settings, scanCallback)
        } catch (e: SecurityException) {
            _statusMessage.value = "Permiso Bluetooth denegado"
            _connectionState.value = ConnectionState.DISCONNECTED
            return
        }

        scanJob = scope.launch {
            delay(12_000L)
            stopScan()
        }
    }

    @SuppressLint("MissingPermission")
    fun stopScan() {
        scanJob?.cancel()
        scanJob = null
        try {
            if (hasBlePermissions()) {
                bluetoothAdapter?.bluetoothLeScanner?.stopScan(scanCallback)
            }
        } catch (_: Exception) {
        }
        if (_connectionState.value == ConnectionState.SCANNING) {
            _connectionState.value = ConnectionState.DISCONNECTED
            appendLog("INFO", "Escaneo BLE finalizado")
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
        stopScan()
        disconnectInternal()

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

        currentTelemetry = BatteryTelemetry(
            deviceName = displayName.ifBlank { "SAKO BMS" },
            deviceAddress = address,
            protocolUsed = protocol,
            isSimulated = false
        )
        _connectionState.value = ConnectionState.CONNECTING
        appendLog(
            "INFO",
            if (autoConnect) "Auto-conexión BLE en espera para $displayName ($address)…"
            else "Conectando a $displayName ($address)…"
        )

        try {
            gatt = device.connectGatt(context, autoConnect, gattCallback, BluetoothDevice.TRANSPORT_LE)
        } catch (e: SecurityException) {
            if (!autoConnect) {
                _statusMessage.value = "Permiso Bluetooth requerido para conectar"
            }
            _connectionState.value = ConnectionState.DISCONNECTED
        }
    }

    fun disconnect() {
        disconnectInternal()
        _connectionState.value = ConnectionState.DISCONNECTED
        appendLog("INFO", "Desconectado de la batería")
    }

    @SuppressLint("MissingPermission")
    private fun disconnectInternal() {
        pollJob?.cancel()
        pollJob = null
        assembler.clear()
        writeCharacteristic = null
        notifyCharacteristic = null
        try {
            gatt?.disconnect()
            gatt?.close()
        } catch (_: Exception) {
        }
        gatt = null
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

        appendLog("TX", BmsProtocolParser.toHex(bytes))
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                activeGatt.writeCharacteristic(
                    characteristic,
                    bytes,
                    BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE
                )
            } else {
                @Suppress("DEPRECATION")
                characteristic.value = bytes
                @Suppress("DEPRECATION")
                characteristic.writeType = BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE
                @Suppress("DEPRECATION")
                activeGatt.writeCharacteristic(characteristic)
            }
        } catch (_: Exception) {
            appendLog("INFO", "Error enviando trama TX")
        }
    }

    private val scanCallback = object : ScanCallback() {
        @SuppressLint("MissingPermission")
        override fun onScanResult(callbackType: Int, result: ScanResult) {
            val device = result.device ?: return
            val address = device.address ?: return
            val advName = result.scanRecord?.deviceName
            val rawName = try {
                advName ?: device.name ?: "Dispositivo BLE"
            } catch (_: SecurityException) {
                advName ?: "Dispositivo BLE"
            }
            val lower = rawName.lowercase()
            val hasBmsUuid = result.scanRecord?.serviceUuids?.any {
                it.uuid in KNOWN_SERVICE_UUIDS
            } == true
            val isLikelyBms = hasBmsUuid || BMS_NAME_KEYWORDS.any { lower.contains(it) }

            val entry = ScannedBleDevice(
                address = address,
                name = rawName,
                rssi = result.rssi,
                isLikelyBms = isLikelyBms
            )
            _scannedDevices.update { current ->
                val map = current.associateBy { it.address }.toMutableMap()
                map[address] = entry
                map.values.sortedWith(
                    compareByDescending<ScannedBleDevice> { it.isLikelyBms }
                        .thenByDescending { it.rssi }
                )
            }
        }
    }

    private val gattCallback = object : BluetoothGattCallback() {
        @SuppressLint("MissingPermission")
        override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
            if (status != BluetoothGatt.GATT_SUCCESS && newState != BluetoothProfile.STATE_CONNECTED) {
                appendLog("INFO", "Error GATT ($status), desconectado")
                disconnectInternal()
                _connectionState.value = ConnectionState.DISCONNECTED
                _statusMessage.value = "No se pudo conectar (código $status)"
                return
            }
            when (newState) {
                BluetoothProfile.STATE_CONNECTED -> {
                    appendLog("INFO", "Enlace establecido. Descubriendo servicios…")
                    try {
                        gatt.requestMtu(247)
                    } catch (_: Exception) {
                        gatt.discoverServices()
                    }
                }
                BluetoothProfile.STATE_DISCONNECTED -> {
                    appendLog("INFO", "Enlace BLE cerrado")
                    disconnectInternal()
                    _connectionState.value = ConnectionState.DISCONNECTED
                }
            }
        }

        @SuppressLint("MissingPermission")
        override fun onMtuChanged(gatt: BluetoothGatt, mtu: Int, status: Int) {
            appendLog("INFO", "MTU negociado: $mtu")
            gatt.discoverServices()
        }

        @SuppressLint("MissingPermission")
        override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) {
            if (status != BluetoothGatt.GATT_SUCCESS) {
                _statusMessage.value = "No se descubrieron servicios GATT"
                disconnect()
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
            enableNotifications(gatt, matched.first)
            _connectionState.value = ConnectionState.CONNECTED
            appendLog("INFO", "Servicio BMS listo. Iniciando telemetría…")
            startPollingLoop()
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
        // Fallback: first service with notify + write characteristic
        for (service in gatt.services) {
            val notify = service.characteristics.firstOrNull {
                (it.properties and BluetoothGattCharacteristic.PROPERTY_NOTIFY) != 0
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
    private fun enableNotifications(gatt: BluetoothGatt, characteristic: BluetoothGattCharacteristic) {
        gatt.setCharacteristicNotification(characteristic, true)
        val descriptor = characteristic.getDescriptor(CCCD_UUID) ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            gatt.writeDescriptor(descriptor, BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE)
        } else {
            @Suppress("DEPRECATION")
            descriptor.value = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
            @Suppress("DEPRECATION")
            gatt.writeDescriptor(descriptor)
        }
    }

    private fun startPollingLoop() {
        pollJob?.cancel()
        pollJob = scope.launch {
            delay(350L)
            writeFrame(BmsProtocolParser.CMD_HW_VERSION)
            while (isActive && _connectionState.value == ConnectionState.CONNECTED) {
                writeFrame(BmsProtocolParser.CMD_BASIC_INFO)
                delay(280L)
                writeFrame(BmsProtocolParser.CMD_CELL_VOLTAGES)
                delay(pollIntervalMs)
            }
        }
    }

    fun release() {
        stopScan()
        disconnectInternal()
    }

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
            "sako", "bms", "lfp", "lifepo", "jbd", "xiaoxiang", "jk-", "pace", "bat", "sun", "energy", "smart"
        )
    }
}
