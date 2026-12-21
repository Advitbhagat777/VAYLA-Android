package com.vayla.assistant

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.PrecisionManufacturing
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.lifecycle.viewmodel.compose.viewModel
import com.vayla.assistant.ui.VaylaViewModel
import com.vayla.assistant.ui.screens.ChatScreen
import com.vayla.assistant.ui.screens.GamesScreen
import com.vayla.assistant.ui.screens.HomeScreen
import com.vayla.assistant.ui.screens.RobotScreen
import com.vayla.assistant.ui.screens.SettingsScreen
import com.vayla.assistant.ui.theme.VaylaTheme

enum class MainTab(val label: String, val icon: ImageVector) {
    HOME("Home", Icons.Rounded.Home),
    CHAT("AI Chat", Icons.Rounded.ChatBubbleOutline),
    GAMES("Games", Icons.Rounded.SportsEsports),
    ROBOT("VAYLA Robot", Icons.Rounded.PrecisionManufacturing),
    SETTINGS("Settings", Icons.Rounded.Settings)
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            VaylaAppRoot()
        }
    }
}

@Composable
fun VaylaAppRoot(vm: VaylaViewModel = viewModel()) {
    val language by vm.language.collectAsState()
    val themeMode by vm.themeMode.collectAsState()
    val voiceSettings by vm.voiceSettings.collectAsState()
    val aiConfig by vm.aiConfig.collectAsState()
    val gameScores by vm.gameScores.collectAsState()
    val conversations by vm.conversations.collectAsState()
    val activeConvId by vm.activeConversationId.collectAsState()
    val isGenerating by vm.isGenerating.collectAsState()
    val pendingAttachment by vm.pendingAttachment.collectAsState()
    val backendHealth by vm.backendHealth.collectAsState()
    val isCheckingHealth by vm.isCheckingHealth.collectAsState()

    val isListening by vm.voiceManager.isListening.collectAsState()
    val isSpeaking by vm.voiceManager.isSpeaking.collectAsState()
    val partialTranscript by vm.voiceManager.partialTranscript.collectAsState()
    val voiceError by vm.voiceManager.voiceError.collectAsState()

    val bleState by vm.bleManager.connectionState.collectAsState()
    val discoveredDevices by vm.bleManager.discoveredDevices.collectAsState()
    val connectedDevice by vm.bleManager.connectedDevice.collectAsState()
    val robotTelemetry by vm.bleManager.telemetry.collectAsState()
    val robotLog by vm.bleManager.statusLog.collectAsState()

    var currentTab by remember { mutableStateOf(MainTab.CHAT) }
    var triggerVoiceOnChat by remember { mutableStateOf(false) }
    var triggerImageOnChat by remember { mutableStateOf(false) }

    val assistantStatus = vm.getCurrentStatus(isListening, isSpeaking)

    VaylaTheme(themeMode = themeMode) {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            bottomBar = {
                NavigationBar {
                    MainTab.entries.forEach { tab ->
                        NavigationBarItem(
                            selected = currentTab == tab,
                            onClick = { currentTab = tab },
                            icon = { Icon(tab.icon, contentDescription = tab.label) },
                            label = { Text(tab.label, maxLines = 1) }
                        )
                    }
                }
            }
        ) { innerPadding ->
            val mod = Modifier
                .fillMaxSize()
                .padding(innerPadding)

            androidx.compose.foundation.layout.Box(modifier = mod) {
                when (currentTab) {
                    MainTab.HOME -> HomeScreen(
                        status = assistantStatus,
                        aiConfig = aiConfig,
                        bleState = bleState,
                        recentConversations = conversations,
                        onOpenChat = { coding, voice, image ->
                            vm.setCodingMode(coding)
                            triggerVoiceOnChat = voice
                            triggerImageOnChat = image
                            currentTab = MainTab.CHAT
                        },
                        onOpenConversation = { id ->
                            vm.selectConversation(id)
                            currentTab = MainTab.CHAT
                        },
                        onOpenGames = { currentTab = MainTab.GAMES },
                        onOpenRobot = { currentTab = MainTab.ROBOT },
                        onOpenSettings = { currentTab = MainTab.SETTINGS }
                    )

                    MainTab.CHAT -> ChatScreen(
                        conversations = conversations,
                        activeConversationId = activeConvId,
                        language = language,
                        aiConfig = aiConfig,
                        assistantStatus = assistantStatus,
                        backendHealth = backendHealth,
                        isCheckingHealth = isCheckingHealth,
                        isGenerating = isGenerating,
                        isListening = isListening,
                        isSpeaking = isSpeaking,
                        partialTranscript = partialTranscript,
                        voiceError = voiceError,
                        pendingAttachment = pendingAttachment,
                        autoTriggerVoice = triggerVoiceOnChat,
                        autoTriggerImage = triggerImageOnChat,
                        onConsumeAutoTriggers = {
                            triggerVoiceOnChat = false
                            triggerImageOnChat = false
                        },
                        onSelectLanguage = vm::setLanguage,
                        onToggleCodingMode = vm::setCodingMode,
                        onToggleGoogleSearch = vm::setGoogleSearchEnabled,
                        onSelectConversation = vm::selectConversation,
                        onNewConversation = vm::createNewConversation,
                        onClearConversation = vm::clearCurrentConversation,
                        onSendMessage = vm::sendUserMessage,
                        onStopGenerating = vm::stopGenerating,
                        onRegenerateLast = vm::regenerateLastResponse,
                        onQuickConnect = vm::quickConnect,
                        onOpenSettings = { currentTab = MainTab.SETTINGS },
                        onAttachImageUri = vm::attachImageFromUri,
                        onClearAttachment = vm::clearAttachment,
                        onStartVoice = {
                            vm.voiceManager.startListening { spoken ->
                                vm.sendUserMessage(spoken)
                            }
                        },
                        onStopVoice = { vm.voiceManager.stopListening() },
                        onSpeakText = { vm.voiceManager.speak(it) },
                        onStopSpeaking = { vm.voiceManager.stopSpeaking() },
                        onDismissVoiceError = { vm.voiceManager.clearError() }
                    )

                    MainTab.GAMES -> GamesScreen(
                        scores = gameScores,
                        onTicTacToeWin = vm::recordTicTacToeWin,
                        onSnakeScore = vm::recordSnakeScore,
                        onBlockPuzzleScore = vm::recordBlockPuzzleScore,
                        onRacingScore = vm::recordRacingScore
                    )

                    MainTab.ROBOT -> RobotScreen(
                        connectionState = bleState,
                        discoveredDevices = discoveredDevices,
                        connectedDevice = connectedDevice,
                        telemetry = robotTelemetry,
                        statusLog = robotLog,
                        diagnostics = vm.bleManager.getDiagnostics(),
                        onStartScan = { vm.bleManager.startScan() },
                        onStopScan = { vm.bleManager.stopScan() },
                        onConnect = { vm.bleManager.connect(it) },
                        onDisconnect = { vm.bleManager.disconnect() },
                        onReconnect = { vm.bleManager.reconnectLast() },
                        onSendCommand = { vm.bleManager.sendCommand(it) }
                    )

                    MainTab.SETTINGS -> SettingsScreen(
                        language = language,
                        themeMode = themeMode,
                        voiceSettings = voiceSettings,
                        aiConfig = aiConfig,
                        backendHealth = backendHealth,
                        isCheckingHealth = isCheckingHealth,
                        onSelectLanguage = vm::setLanguage,
                        onSelectTheme = vm::setThemeMode,
                        onUpdateVoice = vm::updateVoiceSettings,
                        onTestVoice = {
                            vm.voiceManager.speak("Hello! VAYLA AI voice assistant is ready in ${language.displayName}.")
                        },
                        onSaveAiConfig = vm::updateAiConfig,
                        onTestConnection = { url -> vm.testBackendConnection(url) },
                        onClearHistory = vm::deleteAllHistory
                    )
                }
            }
        }
    }
}
