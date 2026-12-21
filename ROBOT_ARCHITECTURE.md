# VAYLA AI — Future Physical Robot Architecture & Protocol

> **Current Status**: Your physical robot has **not been built yet**. Both the Android app and Web companion intentionally leave all physical robot actuators disabled until real ESP32 hardware connects over Bluetooth Low Energy (BLE) or serial/HTTP. Nothing is faked or simulated.

---

## Why 4 Separate Modules Are Required

An **ESP32 microcontroller alone (~520 KB SRAM)** excels at PWM motor control, servo timing, ultrasonic distance reading, and battery ADC sensing, **not** streaming high-resolution camera frames + continuous microphone STT + neural speaker TTS + TLS AI orchestration.

Splitting VAYLA AI into **4 clean modules** lets your phone app control the robot today over BLE, and lets the future physical robot think, see, and speak **independently of your phone**:

```text
+-----------------------------------+       HTTPS / SSE        +-----------------------------------+
|  MODULE 1: Android App (VAYLA AI) | <----------------------> |   MODULE 4: Shared VAYLA Backend  |
|  Kotlin + Compose (Realme P4)     |                          |   Node / Express (server.ts)      |
+-----------------------------------+                          |   - GEMINI_API_KEY (Server Secret)|
                  |                                            |   - /api/health, /api/chat/stream |
             BLE UART (NUS)                                    |   - /api/analyze-image            |
                  v                                            |   - /api/robot/command            |
+-----------------------------------+                          +-----------------------------------+
|  MODULE 2: ESP32 Controller       |                                            ^
|  ESP32-WROOM-32 / ESP32-S3        |                                      HTTPS JSON
|  - Motors (L298N / TB6612FNG)     |                                            |
|  - Servos (Wave / Head Pan-Tilt)  |       USB Serial (115200 baud)             v
|  - Ultrasonic + Battery Voltage   | <----------------------> +-----------------------------------+
+-----------------------------------+   (or BLE bridge)        | MODULE 3: Onboard Robot Computer  |
                                                               | Raspberry Pi 5 / Jetson Orin Nano |
                                                               | - ReSpeaker / I2S Microphone      |
                                                               | - Amplifier + 4Ω Speaker          |
                                                               | - CSI / USB HD Camera             |
                                                               | - Wi-Fi / 4G Hotspot Connection   |
                                                               +-----------------------------------+
```

---

## Module Breakdown & Hardware/Firmware Bill of Materials

### 1. Android Companion App (`/android`)
- **Language / UI**: Kotlin + Jetpack Compose (`com.vayla.assistant`).
- **Network Stack**: `GeminiClient.kt` (SSE streaming `/api/chat/stream`, `/api/chat`, `/api/analyze-image`, `/api/health`, HTML/redirect detection, zero embedded keys).
- **Bluetooth Stack**: `Esp32BleManager.kt` implementing Nordic UART Service (NUS).

### 2. ESP32 Motor & Sensor Controller (`android/esp32/vayla_robot_ble.ino`)
- **Microcontroller**: `ESP32-WROOM-32` or `ESP32-S3`.
- **Hardware Needed Later**:
  - Dual DC Motor Driver (`TB6612FNG` or `L298N`) + 2–4 gearmotors + chassis
  - `SG90` / `MG996R` servos for waving arm & head pan/tilt
  - `HC-SR04` or `VL53L0X` ToF obstacle sensor
  - Voltage divider resistors (`100kΩ` / `33kΩ`) to an ESP32 ADC pin for real Li-Ion battery percentage
  - 2S (`7.4V`) or 3S (`11.1V`) Li-Ion battery pack + `5V` buck converter (`LM2596` / `MP1584EN`)
- **Firmware**: `android/esp32/vayla_robot_ble.ino` (Arduino IDE with ESP32 Board Package installed).

### 3. Future Onboard Robot Computer (Standalone AI Brain)
- **Compute Hardware Needed Later**:
  - **Raspberry Pi 5 (4GB/8GB)** or **NVIDIA Jetson Orin Nano** (runs Linux + Python 3)
  - **Audio Input**: USB Conference Mic or ReSpeaker 2-Mic Pi HAT (wake word + voice capture)
  - **Audio Output**: `MAX98357A` I2S amp or USB speaker (plays spoken answers)
  - **Vision**: Raspberry Pi Camera Module 3 (CSI) or 1080p USB webcam
  - **Network**: Dual-band Wi-Fi (connects to home router or your Realme P4 mobile hotspot)
- **Onboard Software Flow**:
  1. Capture voice audio via wake word -> transcribe speech (`Speech-to-Text`).
  2. Optionally capture camera frame (Base64 JPEG) and read ESP32 telemetry over USB Serial (`/dev/ttyUSB0`).
  3. Send HTTP `POST /api/robot/command` to the **Shared VAYLA Backend**.
  4. Backend returns JSON `{ replyText, action, speakCommand }`:
     - Onboard computer speaks `replyText` out of the robot speaker.
     - Onboard computer sends `action` (e.g., `WAVE`, `FORWARD`, `STOP`) over USB Serial to the ESP32!

### 4. Shared AI Backend (`/server.ts`)
- Holds `GEMINI_API_KEY` securely in `process.env` — **never stored on Android APK or ESP32 flash**.
- Uses free-tier Gemini (`gemini-4-hydrogen`) for both phone and robot requests.

---

## Documented Communication Protocols

### A. BLE UART Protocol (Android App ↔ ESP32)
- **Service UUID**: `6E400001-B5A3-F393-E0A9-E50E24DCCA9E`
- **RX Characteristic (App -> ESP32, Write)**: `6E400002-B5A3-F393-E0A9-E50E24DCCA9E`
- **TX Characteristic (ESP32 -> App, Notify)**: `6E400003-B5A3-F393-E0A9-E50E24DCCA9E`
- **Encoding**: UTF-8 newline-terminated ASCII (`\n`).

| Command (App/Pi → ESP32) | Behavior on ESP32 | Telemetry Reply (ESP32 → App/Pi) |
|---|---|---|
| `FORWARD` | Drive both motors forward | `ACT:Moving forward` |
| `BACKWARD` | Reverse both motors | `ACT:Moving backward` |
| `LEFT` | Differential left turn | `ACT:Turning left` |
| `RIGHT` | Differential right turn | `ACT:Turning right` |
| `STOP` | Coast/brake all motors immediately | `ACT:Stopped` |
| `WAVE` | Sweep arm servo 3 times | `ACT:Waving` |
| `DANCE` | Pre-programmed turn + servo sequence | `ACT:Dancing` |
| `SPEAK:<text>` | Acknowledge / forward phrase to OLED/audio | `ACT:Speaking` |
| `BATTERY_STATUS` | Read ADC voltage & compute % | `BAT:<0..100>` |
| `CAMERA_STATUS` | Report attached camera link status | `CAM:<Ready\|Offline>` |
| Sensor periodic notify | Distance / IMU / bump state | `SENS:<status_text>` |

### B. HTTP AI Protocol (Onboard Robot Computer ↔ Shared Backend)
`POST /api/robot/command` (`Content-Type: application/json`)

**Request Body:**
```json
{
  "transcript": "Look at what is in front of you and wave if you see a person",
  "language": "English",
  "imageBase64": "<optional_base64_jpeg>",
  "imageMimeType": "image/jpeg",
  "batteryPercent": 84,
  "sensorSummary": "Front ultrasonic: 65cm clear"
}
```

**Response Body:**
```json
{
  "replyText": "Hello! I see someone standing in front of me, waving now.",
  "action": "WAVE",
  "speakCommand": "SPEAK:Hello! I see someone standing in front of me, waving now.",
  "model": "gemini-4-hydrogen"
}
```
Allowed `action` enum values: `FORWARD`, `BACKWARD`, `LEFT`, `RIGHT`, `STOP`, `WAVE`, `DANCE`, `BATTERY_STATUS`, `CAMERA_STATUS`, `NONE`.
