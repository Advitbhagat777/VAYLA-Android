package com.vayla.assistant.ui

import android.app.Application
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.vayla.assistant.ai.AiResult
import com.vayla.assistant.ai.GeminiClient
import com.vayla.assistant.bluetooth.Esp32BleManager
import com.vayla.assistant.data.AiConfig
import com.vayla.assistant.data.AppLanguage
import com.vayla.assistant.data.AssistantStatus
import com.vayla.assistant.data.BackendHealthResult
import com.vayla.assistant.data.ChatMessage
import com.vayla.assistant.data.Conversation
import com.vayla.assistant.data.GameScores
import com.vayla.assistant.data.LocalStorage
import com.vayla.assistant.data.MessageRole
import com.vayla.assistant.data.ThemeMode
import com.vayla.assistant.data.VoiceSettings
import com.vayla.assistant.voice.VoiceManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.util.UUID

class VaylaViewModel(application: Application) : AndroidViewModel(application) {

    private val storage = LocalStorage(application)
    private val geminiClient = GeminiClient(application)
    val voiceManager = VoiceManager(application)
    val bleManager = Esp32BleManager(application)

    private val _language = MutableStateFlow(storage.loadLanguage())
    val language: StateFlow<AppLanguage> = _language.asStateFlow()

    private val _themeMode = MutableStateFlow(storage.loadThemeMode())
    val themeMode: StateFlow<ThemeMode> = _themeMode.asStateFlow()

    private val _voiceSettings = MutableStateFlow(storage.loadVoiceSettings())
    val voiceSettings: StateFlow<VoiceSettings> = _voiceSettings.asStateFlow()

    private val _aiConfig = MutableStateFlow(storage.loadAiConfig())
    val aiConfig: StateFlow<AiConfig> = _aiConfig.asStateFlow()

    private val _gameScores = MutableStateFlow(storage.loadGameScores())
    val gameScores: StateFlow<GameScores> = _gameScores.asStateFlow()

    private val _conversations = MutableStateFlow<List<Conversation>>(emptyList())
    val conversations: StateFlow<List<Conversation>> = _conversations.asStateFlow()

    private val _activeConversationId = MutableStateFlow("")
    val activeConversationId: StateFlow<String> = _activeConversationId.asStateFlow()

    private val _isGenerating = MutableStateFlow(false)
    val isGenerating: StateFlow<Boolean> = _isGenerating.asStateFlow()

    private val _isStreaming = MutableStateFlow(false)
    val isStreaming: StateFlow<Boolean> = _isStreaming.asStateFlow()

    private val _pendingAttachment = MutableStateFlow<Pair<String, String>?>(null)
    val pendingAttachment: StateFlow<Pair<String, String>?> = _pendingAttachment.asStateFlow()

    private val _backendHealth = MutableStateFlow<BackendHealthResult?>(null)
    val backendHealth: StateFlow<BackendHealthResult?> = _backendHealth.asStateFlow()

    private val _isCheckingHealth = MutableStateFlow(false)
    val isCheckingHealth: StateFlow<Boolean> = _isCheckingHealth.asStateFlow()

    private var activeGenerationJob: Job? = null
    private var streamingPlaceholderId: String? = null

    init {
        val loaded = storage.loadConversations()
        if (loaded.isEmpty()) {
            val initial = createBlankConversation()
            _conversations.value = listOf(initial)
            _activeConversationId.value = initial.id
            storage.saveConversations(_conversations.value)
        } else {
            _conversations.value = loaded
            _activeConversationId.value = loaded.first().id
        }
        voiceManager.updateConfig(_language.value, _voiceSettings.value)
        autoConnectOnStartup()
    }

    private fun autoConnectOnStartup() {
        val cfg = _aiConfig.value
        viewModelScope.launch {
            _isCheckingHealth.value = true
            val backendUrl = cfg.backendProxyUrl.trim()
            if (backendUrl.isNotBlank() && !cfg.isPreviewOnlyUrl) {
                val serverHealth = geminiClient.checkServerHealth(backendUrl)
                if (serverHealth.ok) {
                    _backendHealth.value = serverHealth
                    _isCheckingHealth.value = false
                    return@launch
                }
                if (cfg.personalApiKey.isBlank()) {
                    _backendHealth.value = serverHealth
                    _isCheckingHealth.value = false
                    return@launch
                }
            }

            if (cfg.personalApiKey.isNotBlank()) {
                val keyHealth = geminiClient.verifyDirectGeminiKey(cfg.personalApiKey)
                _backendHealth.value = keyHealth
                if (keyHealth.ok && keyHealth.activeModel.isNotBlank() &&
                    keyHealth.activeModel != cfg.defaultModel
                ) {
                    val updated = cfg.copy(defaultModel = keyHealth.activeModel)
                    _aiConfig.value = updated
                    storage.saveAiConfig(updated)
                }
            } else {
                _backendHealth.value = null
            }
            _isCheckingHealth.value = false
        }
    }

    fun quickConnect(rawInput: String) {
        val cleaned = rawInput.trim()
        if (cleaned.isBlank() || _isCheckingHealth.value) return
        _isCheckingHealth.value = true
        viewModelScope.launch {
            if (cleaned.startsWith("http://", ignoreCase = true) ||
                cleaned.startsWith("https://", ignoreCase = true)
            ) {
                val normalized = cleaned.trimEnd('/')
                val updated = _aiConfig.value.copy(
                    backendProxyUrl = normalized,
                    connectionMode = com.vayla.assistant.data.AiConnectionMode.AUTO
                )
                _aiConfig.value = updated
                storage.saveAiConfig(updated)
                _backendHealth.value = geminiClient.checkServerHealth(normalized)
            } else {
                val keyHealth = geminiClient.verifyDirectGeminiKey(cleaned)
                if (keyHealth.ok) {
                    val updated = _aiConfig.value.copy(
                        personalApiKey = cleaned,
                        defaultModel = keyHealth.activeModel.ifBlank { "gemini-2.5-flash" },
                        connectionMode = com.vayla.assistant.data.AiConnectionMode.DIRECT_GEMINI
                    )
                    _aiConfig.value = updated
                    storage.saveAiConfig(updated)
                }
                _backendHealth.value = keyHealth
            }
            _isCheckingHealth.value = false
        }
    }

    private fun createBlankConversation(): Conversation {
        val now = System.currentTimeMillis()
        return Conversation(
            id = UUID.randomUUID().toString(),
            title = "New Conversation",
            createdAtMs = now,
            updatedAtMs = now,
            messages = emptyList()
        )
    }

    fun getCurrentStatus(isListening: Boolean, isSpeaking: Boolean): AssistantStatus {
        return when {
            isListening -> AssistantStatus.LISTENING
            _isStreaming.value -> AssistantStatus.STREAMING
            _isGenerating.value -> AssistantStatus.THINKING
            isSpeaking -> AssistantStatus.SPEAKING
            !_aiConfig.value.isConfigured -> AssistantStatus.OFFLINE_ONLY
            else -> AssistantStatus.READY
        }
    }

    fun setLanguage(lang: AppLanguage) {
        _language.value = lang
        storage.saveLanguage(lang)
        voiceManager.updateConfig(lang, _voiceSettings.value)
    }

    fun setThemeMode(mode: ThemeMode) {
        _themeMode.value = mode
        storage.saveThemeMode(mode)
    }

    fun updateVoiceSettings(settings: VoiceSettings) {
        _voiceSettings.value = settings
        storage.saveVoiceSettings(settings)
        voiceManager.updateConfig(_language.value, settings)
    }

    fun updateAiConfig(config: AiConfig) {
        _aiConfig.value = config
        storage.saveAiConfig(config)
        autoConnectOnStartup()
    }

    fun setCodingMode(enabled: Boolean) {
        updateAiConfig(_aiConfig.value.copy(codingAssistantMode = enabled))
    }

    fun setGoogleSearchEnabled(enabled: Boolean) {
        updateAiConfig(_aiConfig.value.copy(googleSearchEnabled = enabled))
    }

    fun testBackendConnection(customUrl: String? = null) {
        if (_isCheckingHealth.value) return
        val targetUrl = (customUrl ?: _aiConfig.value.backendProxyUrl).trim()
        _isCheckingHealth.value = true
        viewModelScope.launch {
            val result = geminiClient.checkServerHealth(targetUrl)
            _backendHealth.value = result
            _isCheckingHealth.value = false
        }
    }

    fun createNewConversation() {
        stopGenerating()
        val conv = createBlankConversation()
        val updated = listOf(conv) + _conversations.value
        _conversations.value = updated
        _activeConversationId.value = conv.id
        storage.saveConversations(updated)
    }

    fun selectConversation(id: String) {
        _activeConversationId.value = id
    }

    fun clearCurrentConversation() {
        stopGenerating()
        val activeId = _activeConversationId.value
        val updated = _conversations.value.map { conv ->
            if (conv.id == activeId) conv.copy(messages = emptyList(), title = "New Conversation")
            else conv
        }
        _conversations.value = updated
        storage.saveConversations(updated)
    }

    fun deleteAllHistory() {
        stopGenerating()
        storage.clearAllConversations()
        val fresh = createBlankConversation()
        _conversations.value = listOf(fresh)
        _activeConversationId.value = fresh.id
        storage.saveConversations(_conversations.value)
    }

    fun attachImageFromUri(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                val resolver = getApplication<Application>().contentResolver
                val stream = resolver.openInputStream(uri) ?: return@runCatching
                val bmp = BitmapFactory.decodeStream(stream)
                stream.close()
                if (bmp != null) {
                    val scaled = scaleBitmapIfNeeded(bmp, 1024)
                    val baos = ByteArrayOutputStream()
                    scaled.compress(Bitmap.CompressFormat.JPEG, 85, baos)
                    val b64 = Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
                    withContext(Dispatchers.Main) {
                        _pendingAttachment.value = b64 to "image/jpeg"
                    }
                }
            }
        }
    }

    fun clearAttachment() {
        _pendingAttachment.value = null
    }

    fun stopGenerating() {
        activeGenerationJob?.cancel()
        activeGenerationJob = null
        _isGenerating.value = false
        _isStreaming.value = false
        val placeholderId = streamingPlaceholderId
        streamingPlaceholderId = null
        if (placeholderId != null) {
            val updated = _conversations.value.map { conv ->
                val target = conv.messages.firstOrNull { it.id == placeholderId }
                if (target != null) {
                    val nextMsgs = if (target.text.isBlank()) {
                        conv.messages.filterNot { it.id == placeholderId }
                    } else {
                        conv.messages.map {
                            if (it.id == placeholderId) it.copy(isStreaming = false) else it
                        }
                    }
                    conv.copy(messages = nextMsgs)
                } else conv
            }
            _conversations.value = updated
            storage.saveConversations(updated)
        }
    }

    fun regenerateLastResponse() {
        if (_isGenerating.value) return
        val convId = _activeConversationId.value
        val conv = _conversations.value.firstOrNull { it.id == convId } ?: return
        val lastUserIdx = conv.messages.indexOfLast { it.role == MessageRole.USER }
        if (lastUserIdx < 0) return

        val lastUserMsg = conv.messages[lastUserIdx]
        val keptMessages = conv.messages.take(lastUserIdx + 1)
        val precedingHistory = conv.messages.take(lastUserIdx)

        val updated = _conversations.value.map {
            if (it.id == convId) it.copy(messages = keptMessages, updatedAtMs = System.currentTimeMillis())
            else it
        }
        _conversations.value = updated
        storage.saveConversations(updated)

        executeAiTurn(
            convId = convId,
            userPrompt = lastUserMsg.text,
            history = precedingHistory,
            imageBase64 = lastUserMsg.attachmentBase64,
            imageMimeType = lastUserMsg.attachmentMimeType
        )
    }

    fun sendUserMessage(rawPrompt: String) {
        val prompt = rawPrompt.trim()
        val attachment = _pendingAttachment.value
        if (prompt.isEmpty() && attachment == null) return
        if (_isGenerating.value) return

        val effectivePrompt = prompt.ifEmpty { "Please analyze this image and explain what you see." }
        val convId = _activeConversationId.value
        val precedingHistory = _conversations.value.firstOrNull { it.id == convId }?.messages.orEmpty()

        val userMsg = ChatMessage(
            id = UUID.randomUUID().toString(),
            role = MessageRole.USER,
            text = effectivePrompt,
            timestampMs = System.currentTimeMillis(),
            attachmentBase64 = attachment?.first,
            attachmentMimeType = attachment?.second
        )
        _pendingAttachment.value = null
        appendMessage(convId, userMsg, updateTitleFrom = effectivePrompt)

        executeAiTurn(
            convId = convId,
            userPrompt = effectivePrompt,
            history = precedingHistory,
            imageBase64 = attachment?.first,
            imageMimeType = attachment?.second
        )
    }

    private fun executeAiTurn(
        convId: String,
        userPrompt: String,
        history: List<ChatMessage>,
        imageBase64: String?,
        imageMimeType: String?
    ) {
        val placeholderId = UUID.randomUUID().toString()
        streamingPlaceholderId = placeholderId
        _isGenerating.value = true
        _isStreaming.value = false

        val placeholderMsg = ChatMessage(
            id = placeholderId,
            role = MessageRole.ASSISTANT,
            text = "",
            timestampMs = System.currentTimeMillis(),
            isStreaming = true
        )
        appendMessage(convId, placeholderMsg, persist = false)

        activeGenerationJob = viewModelScope.launch {
            try {
                val result = geminiClient.sendMessageStreaming(
                    config = _aiConfig.value,
                    language = _language.value,
                    history = history,
                    userPrompt = userPrompt,
                    imageBase64 = imageBase64,
                    imageMimeType = imageMimeType,
                    onDelta = { partialText ->
                        viewModelScope.launch(Dispatchers.Main) {
                            _isStreaming.value = true
                            replaceMessage(convId, placeholderId) { msg ->
                                msg.copy(text = partialText, isStreaming = true)
                            }
                        }
                    }
                )

                _isGenerating.value = false
                _isStreaming.value = false
                streamingPlaceholderId = null

                when (result) {
                    is AiResult.TextSuccess -> {
                        replaceMessage(
                            convId = convId,
                            messageId = placeholderId,
                            persist = true
                        ) { msg ->
                            msg.copy(
                                role = MessageRole.ASSISTANT,
                                text = result.text,
                                timestampMs = System.currentTimeMillis(),
                                citations = result.citations,
                                modelUsed = result.modelUsed.ifBlank { null },
                                isStreaming = false
                            )
                        }
                        if (_voiceSettings.value.autoSpeakResponses) {
                            voiceManager.speak(result.text)
                        }
                    }

                    is AiResult.Error -> {
                        replaceMessage(
                            convId = convId,
                            messageId = placeholderId,
                            persist = true
                        ) { msg ->
                            msg.copy(
                                role = MessageRole.ERROR,
                                text = result.message,
                                timestampMs = System.currentTimeMillis(),
                                isStreaming = false
                            )
                        }
                    }
                }
            } catch (_: CancellationException) {
                _isGenerating.value = false
                _isStreaming.value = false
                streamingPlaceholderId = null
            }
        }
    }

    private fun appendMessage(
        convId: String,
        message: ChatMessage,
        updateTitleFrom: String? = null,
        persist: Boolean = true
    ) {
        val updated = _conversations.value.map { conv ->
            if (conv.id == convId) {
                val newTitle = if (conv.messages.isEmpty() && !updateTitleFrom.isNullOrBlank()) {
                    updateTitleFrom.take(36)
                } else {
                    conv.title
                }
                conv.copy(
                    title = newTitle,
                    updatedAtMs = System.currentTimeMillis(),
                    messages = conv.messages + message
                )
            } else conv
        }
        _conversations.value = updated
        if (persist) storage.saveConversations(updated)
    }

    private fun replaceMessage(
        convId: String,
        messageId: String,
        persist: Boolean = false,
        transform: (ChatMessage) -> ChatMessage
    ) {
        val updated = _conversations.value.map { conv ->
            if (conv.id == convId) {
                conv.copy(
                    updatedAtMs = System.currentTimeMillis(),
                    messages = conv.messages.map { m ->
                        if (m.id == messageId) transform(m) else m
                    }
                )
            } else conv
        }
        _conversations.value = updated
        if (persist) storage.saveConversations(updated)
    }

    fun recordTicTacToeWin() {
        val next = _gameScores.value.copy(ticTacToeWins = _gameScores.value.ticTacToeWins + 1)
        _gameScores.value = next
        storage.saveGameScores(next)
    }

    fun recordSnakeScore(score: Int) {
        if (score > _gameScores.value.snakeBest) {
            val next = _gameScores.value.copy(snakeBest = score)
            _gameScores.value = next
            storage.saveGameScores(next)
        }
    }

    fun recordBlockPuzzleScore(score: Int) {
        if (score > _gameScores.value.blockPuzzleBest) {
            val next = _gameScores.value.copy(blockPuzzleBest = score)
            _gameScores.value = next
            storage.saveGameScores(next)
        }
    }

    fun recordRacingScore(score: Int) {
        if (score > _gameScores.value.racingBest) {
            val next = _gameScores.value.copy(racingBest = score)
            _gameScores.value = next
            storage.saveGameScores(next)
        }
    }

    private fun scaleBitmapIfNeeded(bmp: Bitmap, maxDim: Int): Bitmap {
        val w = bmp.width
        val h = bmp.height
        if (w <= maxDim && h <= maxDim) return bmp
        val ratio = minOf(maxDim.toFloat() / w, maxDim.toFloat() / h)
        return Bitmap.createScaledBitmap(bmp, (w * ratio).toInt(), (h * ratio).toInt(), true)
    }

    override fun onCleared() {
        super.onCleared()
        activeGenerationJob?.cancel()
        voiceManager.release()
        bleManager.release()
    }
}
