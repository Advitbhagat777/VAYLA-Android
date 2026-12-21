package com.vayla.assistant.ui.screens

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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.vayla.assistant.BuildConfig
import com.vayla.assistant.data.AiConfig
import com.vayla.assistant.data.AiConnectionMode
import com.vayla.assistant.data.AppLanguage
import com.vayla.assistant.data.BackendHealthResult
import com.vayla.assistant.data.ThemeMode
import com.vayla.assistant.data.VoiceSettings

@Composable
fun SettingsScreen(
    language: AppLanguage,
    themeMode: ThemeMode,
    voiceSettings: VoiceSettings,
    aiConfig: AiConfig,
    backendHealth: BackendHealthResult?,
    isCheckingHealth: Boolean,
    onSelectLanguage: (AppLanguage) -> Unit,
    onSelectTheme: (ThemeMode) -> Unit,
    onUpdateVoice: (VoiceSettings) -> Unit,
    onTestVoice: () -> Unit,
    onSaveAiConfig: (AiConfig) -> Unit,
    onTestConnection: (String) -> Unit,
    onClearHistory: () -> Unit
) {
    var proxyUrl by remember(aiConfig.backendProxyUrl) { mutableStateOf(aiConfig.backendProxyUrl) }
    var apiKey by remember(aiConfig.personalApiKey) { mutableStateOf(aiConfig.personalApiKey) }
    var modelName by remember(aiConfig.defaultModel) { mutableStateOf(aiConfig.defaultModel) }
    var selectedMode by remember(aiConfig.connectionMode) { mutableStateOf(aiConfig.connectionMode) }
    var savedBanner by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Text(
                text = "Settings",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground
            )
        }

        // AI Configuration & Connection Tester
        item {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("AI Configuration", style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = "No API secrets are hardcoded in this APK. Connect via your deployed VAYLA Backend URL (recommended) or store your personal free Google AI Studio key locally on your phone.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    if (proxyUrl.contains("ais-dev-", ignoreCase = true)) {
                        Card(
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)
                        ) {
                            Text(
                                text = "Preview URL detected (ais-dev-*): AI Studio dev URLs require browser Google login cookies, which causes HTML login pages on Android. Replace this with your published HTTPS backend URL or use Direct Gemini Key below.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }

                    Text("Connection Mode", style = MaterialTheme.typography.labelLarge)
                    AiConnectionMode.entries.forEach { mode ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { selectedMode = mode; savedBanner = false }
                                .padding(vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = selectedMode == mode,
                                onClick = { selectedMode = mode; savedBanner = false }
                            )
                            Text(mode.label, style = MaterialTheme.typography.bodyMedium)
                        }
                    }

                    OutlinedTextField(
                        value = proxyUrl,
                        onValueChange = { proxyUrl = it; savedBanner = false },
                        label = { Text("VAYLA Backend URL") },
                        placeholder = { Text("https://your-vayla-server.run.app") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = apiKey,
                        onValueChange = { apiKey = it; savedBanner = false },
                        label = { Text("Personal Gemini API Key (optional, stored locally)") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = modelName,
                        onValueChange = { modelName = it; savedBanner = false },
                        label = { Text("Direct Mode Model ID (Free Tier)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                onSaveAiConfig(
                                    aiConfig.copy(
                                        backendProxyUrl = proxyUrl.trim(),
                                        personalApiKey = apiKey.trim(),
                                        defaultModel = modelName.trim().ifBlank { "gemini-2.5-flash" },
                                        connectionMode = selectedMode
                                    )
                                )
                                savedBanner = true
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(if (savedBanner) "Saved" else "Save Config")
                        }
                        OutlinedButton(
                            onClick = { onTestConnection(proxyUrl.trim()) },
                            enabled = !isCheckingHealth,
                            modifier = Modifier.weight(1f)
                        ) {
                            if (isCheckingHealth) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Testing...")
                            } else {
                                Text("Test Server")
                            }
                        }
                    }

                    if (backendHealth != null) {
                        Card(
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = if (backendHealth.ok)
                                    MaterialTheme.colorScheme.primaryContainer
                                else
                                    MaterialTheme.colorScheme.errorContainer
                            )
                        ) {
                            Text(
                                text = backendHealth.message,
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (backendHealth.ok)
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                else
                                    MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }
                }
            }
        }

        // Language Selection
        item {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text("Language", style = MaterialTheme.typography.titleMedium)
                    Spacer(modifier = Modifier.height(6.dp))
                    AppLanguage.entries.forEach { lang ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelectLanguage(lang) }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = lang == language,
                                onClick = { onSelectLanguage(lang) }
                            )
                            Text("${lang.displayName} · ${lang.nativeName}")
                        }
                    }
                }
            }
        }

        // Theme Selection
        item {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text("Appearance", style = MaterialTheme.typography.titleMedium)
                    Spacer(modifier = Modifier.height(6.dp))
                    ThemeMode.entries.forEach { mode ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelectTheme(mode) }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = mode == themeMode,
                                onClick = { onSelectTheme(mode) }
                            )
                            Text(mode.label)
                        }
                    }
                }
            }
        }

        // Voice Settings
        item {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Voice Assistant", style = MaterialTheme.typography.titleMedium)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Auto-speak AI replies")
                        Switch(
                            checked = voiceSettings.autoSpeakResponses,
                            onCheckedChange = {
                                onUpdateVoice(voiceSettings.copy(autoSpeakResponses = it))
                            }
                        )
                    }
                    Text("Speech speed: ${String.format("%.2f", voiceSettings.speechRate)}x")
                    Slider(
                        value = voiceSettings.speechRate,
                        onValueChange = { onUpdateVoice(voiceSettings.copy(speechRate = it)) },
                        valueRange = 0.6f..1.6f
                    )
                    Text("Voice pitch: ${String.format("%.2f", voiceSettings.pitch)}")
                    Slider(
                        value = voiceSettings.pitch,
                        onValueChange = { onUpdateVoice(voiceSettings.copy(pitch = it)) },
                        valueRange = 0.7f..1.4f
                    )
                    OutlinedButton(onClick = onTestVoice, modifier = Modifier.fillMaxWidth()) {
                        Text("Test Voice Output")
                    }
                }
            }
        }

        // Offline vs Online Breakdown & Privacy
        item {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Feature Readiness & Privacy", style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = "Ready Immediately Offline: Home, Settings, Local Chat History, All 4 Games (Tic-Tac-Toe, Snake, Block Puzzle, Car Racer), Android Speech/TTS (with downloaded device voice packs), and BLE Robot Interface.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "Requires Internet: Streaming AI answers, Google Search grounding, coding assistant, and photo analysis (free-tier Gemini only).",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "Requires Future Hardware: Physical movement, battery, camera, and sensor telemetry from your ESP32 + onboard robot computer.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Button(
                        onClick = onClearHistory,
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Clear All Local Chat History")
                    }
                }
            }
        }

        item {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text("About VAYLA AI", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text("Version ${BuildConfig.VERSION_NAME} · Native Kotlin & Jetpack Compose")
                    Text(
                        text = "Created with love by Advit Bhagat",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Medium
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "All chat history and settings remain stored locally on your device.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}
