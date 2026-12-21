package com.vayla.assistant.bluetooth

import android.Manifest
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
import com.vayla.assistant.data.BleConnectionState
import com.vayla.assistant.data.BleDiagnostics
import com.vayla.assistant.data.DiscoveredBleDevice
import com.vayla.assistant.data.RobotTelemetry
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.UUID

/**
 * Independent BLE module prepared for future ESP32 companion robot hardware.
 * Uses standard Nordic UART Service (NUS) UUIDs so an ESP32 BLE sketch connects cleanly.
 * Never fabricates fake devices or simulated robot connections.
 */
class Esp32BleManager(private val context: Context) {

    companion object {
        val NUS_SERVICE_UUID: UUID = UUID.fromString("6E400001-B5A3-F393-E0A9-E50E24DCCA9E")
        val NUS_RX_CHAR_UUID: UUID = UUID.fromString("6E400002-B5A3-F393-E0A9-E50E24DCCA9E")
        val NUS_TX_CHAR_UUID: UUID = UUID.fromString("6E400003-B5A3-F393-E0A9-E50E24DCCA9E")
        val CCCD_UUID: UUID = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")
    }

    private val bluetoothManager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
    private val bluetoothAdapter: BluetoothAdapter? = bluetoothManager?.adapter

    private val _connectionState = MutableStateFlow(BleConnectionState.DISCONNECTED)
    val connectionState: StateFlow<BleConnectionState> = _connectionState.asStateFlow()

    private val _discoveredDevices = MutableStateFlow<List<DiscoveredBleDevice>>(emptyList())
    val discoveredDevices: StateFlow<List<DiscoveredBleDevice>> = _discoveredDevices.asStateFlow()

    private val _connectedDevice = MutableStateFlow<DiscoveredBleDevice?>(null)
    val connectedDevice: StateFlow<DiscoveredBleDevice?> = _connectedDevice.asStateFlow()

    private val _telemetry = MutableStateFlow(RobotTelemetry())
    val telemetry: StateFlow<RobotTelemetry> = _telemetry.asStateFlow()

    private val _statusLog = MutableStateFlow<String>("No robot connected. Ready to scan when ESP32 hardware is powered on.")
    val statusLog: StateFlow<String> = _statusLog.asStateFlow()

    private var activeGatt: BluetoothGatt? = null
    private var rxCharacteristic: BluetoothGattCharacteristic? = null
    private var lastAttemptedAddress: String? = null
    private var isScanning = false

    fun getDiagnostics(): BleDiagnostics {
        val bleSupported = context.packageManager.hasSystemFeature(PackageManager.FEATURE_BLUETOOTH_LE)
        val scanGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_SCAN) == PackageManager.PERMISSION_GRANTED
        } else {
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        }
        val connectGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
        return BleDiagnostics(
            androidVersion = "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})",
            bleHardwareSupported = bleSupported,
            bluetoothEnabled = bluetoothAdapter?.isEnabled == true,
            scanPermissionGranted = scanGranted,
            connectPermissionGranted = connectGranted
        )
    }

    private val scanCallback = object : ScanCallback() {
        @SuppressLint("MissingPermission")
        override fun onScanResult(callbackType: Int, result: ScanResult) {
            val device = result.device ?: return
            val rawName = result.scanRecord?.deviceName ?: device.name ?: "Unnamed BLE Device"
            val entry = DiscoveredBleDevice(
                name = rawName,
                address = device.address,
                rssi = result.rssi
            )
            val current = _discoveredDevices.value.toMutableList()
            val idx = current.indexOfFirst { it.address == entry.address }
            if (idx >= 0) current[idx] = entry else current.add(entry)
            _discoveredDevices.value = current.sortedByDescending { it.rssi }
        }

        override fun onScanFailed(errorCode: Int) {
            isScanning = false
            _connectionState.value = BleConnectionState.DISCONNECTED
            _statusLog.value = "BLE scan failed with error code $errorCode."
        }
    }

    @SuppressLint("MissingPermission")
    fun startScan() {
        val diag = getDiagnostics()
        if (!diag.bleHardwareSupported) {
            _connectionState.value = BleConnectionState.UNSUPPORTED
            _statusLog.value = "Bluetooth Low Energy hardware is not present on this device."
            return
        }
        if (!diag.scanPermissionGranted || !diag.connectPermissionGranted) {
            _connectionState.value = BleConnectionState.PERMISSION_REQUIRED
            _statusLog.value = "Grant Nearby Devices / Bluetooth permissions to scan for an ESP32 robot."
            return
        }
        if (!diag.bluetoothEnabled) {
            _connectionState.value = BleConnectionState.BLUETOOTH_OFF
            _statusLog.value = "Turn on Bluetooth on your phone to scan for BLE robots."
            return
        }

        val scanner = bluetoothAdapter?.bluetoothLeScanner
        if (scanner == null) {
            _statusLog.value = "BLE scanner is currently unavailable."
            return
        }

        _discoveredDevices.value = emptyList()
        _connectionState.value = BleConnectionState.SCANNING
        _statusLog.value = "Scanning for real nearby BLE devices..."
        isScanning = true
        val settings = ScanSettings.Builder()
            .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
            .build()
        scanner.startScan(null, settings, scanCallback)
    }

    @SuppressLint("MissingPermission")
    fun stopScan() {
        if (!isScanning) return
        runCatching {
            bluetoothAdapter?.bluetoothLeScanner?.stopScan(scanCallback)
        }
        isScanning = false
        if (_connectionState.value == BleConnectionState.SCANNING) {
            _connectionState.value = if (_connectedDevice.value != null) {
                BleConnectionState.CONNECTED
            } else {
                BleConnectionState.DISCONNECTED
            }
            _statusLog.value = if (_discoveredDevices.value.isEmpty()) {
                "Scan stopped. No compatible BLE devices found nearby."
            } else {
                "Scan complete. Found ${_discoveredDevices.value.size} BLE device(s)."
            }
        }
    }

    @SuppressLint("MissingPermission")
    fun connect(device: DiscoveredBleDevice) {
        stopScan()
        val diag = getDiagnostics()
        if (!diag.connectPermissionGranted || !diag.bluetoothEnabled) {
            _statusLog.value = "Bluetooth must be enabled and permitted before connecting."
            return
        }
        val btDevice: BluetoothDevice? = bluetoothAdapter?.getRemoteDevice(device.address)
        if (btDevice == null) {
            _statusLog.value = "Unable to resolve BLE device ${device.address}."
            return
        }

        lastAttemptedAddress = device.address
        _connectionState.value = BleConnectionState.CONNECTING
        _statusLog.value = "Connecting to ${device.name} (${device.address})..."
        activeGatt?.close()
        activeGatt = btDevice.connectGatt(context, false, gattCallback, BluetoothDevice.TRANSPORT_LE)
    }

    fun reconnectLast() {
        val addr = lastAttemptedAddress ?: return
        val existing = _discoveredDevices.value.firstOrNull { it.address == addr }
            ?: DiscoveredBleDevice("ESP32 Robot", addr, -60)
        connect(existing)
    }

    @SuppressLint("MissingPermission")
    fun disconnect() {
        stopScan()
        activeGatt?.disconnect()
        activeGatt?.close()
        activeGatt = null
        rxCharacteristic = null
        _connectedDevice.value = null
        _connectionState.value = BleConnectionState.DISCONNECTED
        _telemetry.value = RobotTelemetry()
        _statusLog.value = "Disconnected. No robot connected."
    }

    @SuppressLint("MissingPermission")
    fun sendCommand(command: String): Boolean {
        val gatt = activeGatt
        val rx = rxCharacteristic
        if (_connectionState.value != BleConnectionState.CONNECTED || gatt == null || rx == null) {
            _statusLog.value = "Cannot send '$command': No robot connected."
            return false
        }
        val bytes = "$command\n".toByteArray(Charsets.UTF_8)
        val ok = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            gatt.writeCharacteristic(rx, bytes, BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT) ==
                android.bluetooth.BluetoothStatusCodes.SUCCESS
        } else {
            @Suppress("DEPRECATION")
            rx.value = bytes
            @Suppress("DEPRECATION")
            gatt.writeCharacteristic(rx)
        }
        if (ok) {
            _telemetry.value = _telemetry.value.copy(lastCommand = command)
            _statusLog.value = "Sent command: $command"
        } else {
            _statusLog.value = "Failed to send command: $command"
        }
        return ok
    }

    private val gattCallback = object : BluetoothGattCallback() {
        @SuppressLint("MissingPermission")
        override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
            if (newState == BluetoothProfile.STATE_CONNECTED) {
                val dev = DiscoveredBleDevice(
                    name = gatt.device.name ?: "ESP32 Robot",
                    address = gatt.device.address,
                    rssi = 0
                )
                _connectedDevice.value = dev
                _connectionState.value = BleConnectionState.CONNECTED
                _statusLog.value = "Connected to ${dev.name}. Discovering UART services..."
                gatt.discoverServices()
            } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                _connectedDevice.value = null
                rxCharacteristic = null
                _connectionState.value = BleConnectionState.DISCONNECTED
                _telemetry.value = RobotTelemetry()
                _statusLog.value = "Robot disconnected (status=$status)."
                gatt.close()
            }
        }

        @SuppressLint("MissingPermission")
        override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) {
            if (status != BluetoothGatt.GATT_SUCCESS) {
                _statusLog.value = "Service discovery failed ($status)."
                return
            }
            val nus = gatt.getService(NUS_SERVICE_UUID)
            if (nus == null) {
                _statusLog.value = "Connected, but Nordic UART Service (6E400001) was not found on this device."
                return
            }
            rxCharacteristic = nus.getCharacteristic(NUS_RX_CHAR_UUID)
            val tx = nus.getCharacteristic(NUS_TX_CHAR_UUID)
            if (tx != null) {
                gatt.setCharacteristicNotification(tx, true)
                val desc = tx.getDescriptor(CCCD_UUID)
                if (desc != null) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        gatt.writeDescriptor(desc, BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE)
                    } else {
                        @Suppress("DEPRECATION")
                        desc.value = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
                        @Suppress("DEPRECATION")
                        gatt.writeDescriptor(desc)
                    }
                }
            }
            _telemetry.value = _telemetry.value.copy(
                cameraStatus = "Ready (query CAMERA_STATUS)",
                sensorInfo = "UART link active",
                activityStatus = "Connected & Ready"
            )
            _statusLog.value = "ESP32 UART service ready. You can now send commands."
        }

        @Deprecated("Deprecated in Java")
        override fun onCharacteristicChanged(gatt: BluetoothGatt, characteristic: BluetoothGattCharacteristic) {
            @Suppress("DEPRECATION")
            val msg = characteristic.value?.toString(Charsets.UTF_8)?.trim().orEmpty()
            parseTelemetryMessage(msg)
        }

        override fun onCharacteristicChanged(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            value: ByteArray
        ) {
            parseTelemetryMessage(value.toString(Charsets.UTF_8).trim())
        }
    }

    private fun parseTelemetryMessage(raw: String) {
        if (raw.isBlank()) return
        var current = _telemetry.value.copy(lastResponse = raw)
        when {
            raw.startsWith("BAT:", ignoreCase = true) -> {
                val pct = raw.substringAfter(":").filter { it.isDigit() }.toIntOrNull()
                if (pct != null) current = current.copy(batteryPercent = pct.coerceIn(0, 100))
            }
            raw.startsWith("CAM:", ignoreCase = true) -> {
                current = current.copy(cameraStatus = raw.substringAfter(":").trim())
            }
            raw.startsWith("SENS:", ignoreCase = true) -> {
                current = current.copy(sensorInfo = raw.substringAfter(":").trim())
            }
            raw.startsWith("ACT:", ignoreCase = true) -> {
                current = current.copy(activityStatus = raw.substringAfter(":").trim())
            }
        }
        _telemetry.value = current
    }

    fun release() {
        disconnect()
    }
}
