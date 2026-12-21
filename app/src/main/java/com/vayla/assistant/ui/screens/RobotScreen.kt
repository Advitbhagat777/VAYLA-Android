package com.vayla.assistant.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowForward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.BluetoothSearching
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.vayla.assistant.data.BleConnectionState
import com.vayla.assistant.data.BleDiagnostics
import com.vayla.assistant.data.DiscoveredBleDevice
import com.vayla.assistant.data.RobotTelemetry

@Composable
fun RobotScreen(
    connectionState: BleConnectionState,
    discoveredDevices: List<DiscoveredBleDevice>,
    connectedDevice: DiscoveredBleDevice?,
    telemetry: RobotTelemetry,
    statusLog: String,
    diagnostics: BleDiagnostics,
    onStartScan: () -> Unit,
    onStopScan: () -> Unit,
    onConnect: (DiscoveredBleDevice) -> Unit,
    onDisconnect: () -> Unit,
    onReconnect: () -> Unit,
    onSendCommand: (String) -> Unit
) {
    var speakPhrase by remember { mutableStateOf("Hello, I am VAYLA!") }
    val isConnected = connectionState == BleConnectionState.CONNECTED

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        if (results.values.all { it }) {
            onStartScan()
        }
    }

    fun requestBleAndScan() {
        val perms = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT)
        } else {
            arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
        }
        permissionLauncher.launch(perms)
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Text(
                text = "VAYLA AI Robot Connection",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground
            )
            Text(
                text = "Prepared for your future ESP32 BLE companion robot. No hardware required right now.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        // Honest Connection Status Card
        item {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = if (connectedDevice != null) "Connected: ${connectedDevice.name}" else "No robot connected",
                        style = MaterialTheme.typography.titleMedium,
                        color = if (isConnected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = statusLog,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (connectionState == BleConnectionState.SCANNING) {
                            OutlinedButton(onClick = onStopScan, modifier = Modifier.weight(1f)) {
                                Text("Stop Scan")
                            }
                        } else {
                            Button(onClick = { requestBleAndScan() }, modifier = Modifier.weight(1f)) {
                                Icon(Icons.Rounded.BluetoothSearching, contentDescription = null)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Scan BLE")
                            }
                        }
                        if (isConnected) {
                            OutlinedButton(onClick = onDisconnect, modifier = Modifier.weight(1f)) {
                                Text("Disconnect")
                            }
                        } else {
                            OutlinedButton(onClick = onReconnect, modifier = Modifier.weight(1f)) {
                                Text("Reconnect")
                            }
                        }
                    }
                }
            }
        }

        // Discovered Real BLE Devices
        if (discoveredDevices.isNotEmpty()) {
            item {
                Text("Discovered Nearby Devices", style = MaterialTheme.typography.titleMedium)
            }
            items(discoveredDevices, key = { it.address }) { device ->
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onConnect(device) },
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(device.name, fontWeight = FontWeight.SemiBold)
                            Text(device.address, style = MaterialTheme.typography.labelMedium)
                        }
                        Text("${device.rssi} dBm", color = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        }

        // Robot Movement & Expression Controls
        item {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = if (isConnected) "Robot Controls" else "Robot Controls (Connect ESP32 to enable)",
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(onClick = { onSendCommand("FORWARD") }, enabled = isConnected) {
                        Icon(Icons.Rounded.ArrowUpward, contentDescription = "Forward")
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("FORWARD")
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(onClick = { onSendCommand("LEFT") }, enabled = isConnected) {
                            Icon(Icons.Rounded.ArrowBack, contentDescription = "Left")
                        }
                        Button(
                            onClick = { onSendCommand("STOP") },
                            enabled = isConnected,
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                        ) {
                            Icon(Icons.Rounded.Stop, contentDescription = "Stop")
                        }
                        Button(onClick = { onSendCommand("RIGHT") }, enabled = isConnected) {
                            Icon(Icons.Rounded.ArrowForward, contentDescription = "Right")
                        }
                    }
                    Button(onClick = { onSendCommand("BACKWARD") }, enabled = isConnected) {
                        Icon(Icons.Rounded.ArrowDownward, contentDescription = "Backward")
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("BACKWARD")
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { onSendCommand("WAVE") },
                            enabled = isConnected,
                            modifier = Modifier.weight(1f)
                        ) { Text("WAVE") }
                        OutlinedButton(
                            onClick = { onSendCommand("DANCE") },
                            enabled = isConnected,
                            modifier = Modifier.weight(1f)
                        ) { Text("DANCE") }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = speakPhrase,
                            onValueChange = { speakPhrase = it },
                            label = { Text("SPEAK phrase") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        Button(
                            onClick = { onSendCommand("SPEAK:$speakPhrase") },
                            enabled = isConnected
                        ) { Text("SPEAK") }
                    }
                }
            }
        }

        // Future Telemetry
        item {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Robot Telemetry", style = MaterialTheme.typography.titleMedium)
                    Text("Battery: ${telemetry.batteryPercent?.let { "$it%" } ?: "Awaiting robot"}")
                    Text("Camera: ${telemetry.cameraStatus}")
                    Text("Sensors: ${telemetry.sensorInfo}")
                    Text("Activity: ${telemetry.activityStatus}")
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { onSendCommand("BATTERY_STATUS") },
                            enabled = isConnected,
                            modifier = Modifier.weight(1f)
                        ) { Text("BATTERY_STATUS") }
                        OutlinedButton(
                            onClick = { onSendCommand("CAMERA_STATUS") },
                            enabled = isConnected,
                            modifier = Modifier.weight(1f)
                        ) { Text("CAMERA_STATUS") }
                    }
                }
            }
        }

        // Diagnostics & Pairing Protocol
        item {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Bluetooth Diagnostics & ESP32 Protocol", style = MaterialTheme.typography.titleMedium)
                    Text("OS: ${diagnostics.androidVersion}")
                    Text("BLE Hardware: ${if (diagnostics.bleHardwareSupported) "Supported" else "Not Supported"}")
                    Text("Bluetooth Radio: ${if (diagnostics.bluetoothEnabled) "On" else "Off"}")
                    Text("Permissions: Scan=${diagnostics.scanPermissionGranted}, Connect=${diagnostics.connectPermissionGranted}")
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "BLE UART Service: 6E400001-B5A3-F393-E0A9-E50E24DCCA9E\nCommands: FORWARD, BACKWARD, LEFT, RIGHT, STOP, WAVE, DANCE, SPEAK:<text>, BATTERY_STATUS, CAMERA_STATUS",
                        fontFamily = FontFamily.Monospace,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // 4-Module Future Robot Architecture (No simulated connection)
        item {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("4-Module Future Robot Architecture", style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = "Your physical robot does not exist yet, so VAYLA AI never fakes a connected robot. Instead, the system is split into 4 modular layers:",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "1. Android App (VAYLA AI): Mobile BLE remote control, voice & vision UI.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Text(
                        text = "2. ESP32 Motor & Sensor Controller: ESP32-WROOM-32 / S3 driving L298N motors, SG90/MG996R servos, ultrasonic sensors, and battery ADC using esp32/vayla_robot_ble.ino.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Text(
                        text = "3. Future Onboard Robot Computer (Raspberry Pi 5 / Jetson Orin Nano): Hosts microphone, speaker, CSI/USB camera & Wi-Fi so the robot can hear, see, speak, and think independently of your phone, forwarding motion commands to ESP32 over USB serial.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Text(
                        text = "4. Shared AI Backend (/server.ts): Both the Android app and onboard robot computer share POST /api/chat, /api/analyze-image, and /api/robot/command powered by free-tier Gemini.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
        }
    }
}
