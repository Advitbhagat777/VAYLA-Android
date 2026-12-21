package com.vayla.assistant.data

enum class AppLanguage(
    val displayName: String,
    val nativeName: String,
    val localeTag: String
) {
    ENGLISH("English", "English", "en-US"),
    HINDI("Hindi", "हिन्दी", "hi-IN"),
    BENGALI("Bengali", "বাংলা", "bn-IN"),
    NEPALI("Nepali", "नेपाली", "ne-NP"),
    FRENCH("French", "Français", "fr-FR"),
    SPANISH("Spanish", "Español", "es-ES"),
    GERMAN("German", "Deutsch", "de-DE")
}

enum class ThemeMode(val label: String) {
    DARK("Dark Navy"),
    LIGHT("Daylight"),
    SYSTEM("System Default")
}

enum class AssistantStatus(val label: String) {
    READY("Ready"),
    LISTENING("Listening"),
    THINKING("Thinking"),
    STREAMING("Streaming"),
    SPEAKING("Speaking"),
    OFFLINE_ONLY("Offline Tools Ready")
}

enum class MessageRole {
    USER,
    ASSISTANT,
    ERROR
}

enum class AiConnectionMode(val label: String) {
    AUTO("Auto (Smart)"),
    BACKEND_SERVER("VAYLA Backend Server"),
    DIRECT_GEMINI("Direct Gemini Key")
}

data class ChatCitation(
    val url: String,
    val title: String? = null
)

data class ChatMessage(
    val id: String,
    val role: MessageRole,
    val text: String,
    val timestampMs: Long,
    val attachmentBase64: String? = null,
    val attachmentMimeType: String? = null,
    val citations: List<ChatCitation> = emptyList(),
    val modelUsed: String? = null,
    val isStreaming: Boolean = false
)

data class Conversation(
    val id: String,
    val title: String,
    val createdAtMs: Long,
    val updatedAtMs: Long,
    val messages: List<ChatMessage>
)

data class VoiceSettings(
    val autoSpeakResponses: Boolean = false,
    val speechRate: Float = 1.0f,
    val pitch: Float = 1.0f
)

data class AiConfig(
    val backendProxyUrl: String = "",
    val personalApiKey: String = "",
    val codingAssistantMode: Boolean = false,
    val googleSearchEnabled: Boolean = false,
    val defaultModel: String = "gemini-2.5-flash",
    val connectionMode: AiConnectionMode = AiConnectionMode.AUTO
) {
    val isConfigured: Boolean
        get() = backendProxyUrl.isNotBlank() || personalApiKey.isNotBlank()

    val isPreviewOnlyUrl: Boolean
        get() = backendProxyUrl.contains("ais-dev-", ignoreCase = true)
}

data class BackendHealthResult(
    val ok: Boolean,
    val service: String = "VAYLA AI Backend",
    val hasGeminiKey: Boolean = false,
    val activeModel: String = "",
    val isPreviewOnlyHost: Boolean = false,
    val message: String = ""
)

data class GameScores(
    val ticTacToeWins: Int = 0,
    val snakeBest: Int = 0,
    val blockPuzzleBest: Int = 0,
    val racingBest: Int = 0
)

data class DiscoveredBleDevice(
    val name: String,
    val address: String,
    val rssi: Int
)

enum class BleConnectionState(val label: String) {
    DISCONNECTED("No robot connected"),
    SCANNING("Scanning nearby BLE devices..."),
    CONNECTING("Connecting to robot..."),
    CONNECTED("Connected"),
    BLUETOOTH_OFF("Bluetooth is turned off"),
    UNSUPPORTED("BLE not supported on device"),
    PERMISSION_REQUIRED("Bluetooth permission required")
}

data class BleDiagnostics(
    val androidVersion: String,
    val bleHardwareSupported: Boolean,
    val bluetoothEnabled: Boolean,
    val scanPermissionGranted: Boolean,
    val connectPermissionGranted: Boolean
)

data class RobotTelemetry(
    val batteryPercent: Int? = null,
    val cameraStatus: String = "Not connected",
    val sensorInfo: String = "Awaiting robot hardware",
    val activityStatus: String = "Idle",
    val lastCommand: String? = null,
    val lastResponse: String? = null
)
