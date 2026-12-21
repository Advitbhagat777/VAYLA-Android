package com.vayla.assistant.data

import android.content.Context
import com.vayla.assistant.BuildConfig
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

class LocalStorage(private val context: Context) {

    private val prefs = context.getSharedPreferences("vayla_prefs_v1", Context.MODE_PRIVATE)
    private val conversationsFile = File(context.filesDir, "vayla_conversations.json")

    fun loadLanguage(): AppLanguage {
        val name = prefs.getString("language", AppLanguage.ENGLISH.name) ?: AppLanguage.ENGLISH.name
        return runCatching { AppLanguage.valueOf(name) }.getOrDefault(AppLanguage.ENGLISH)
    }

    fun saveLanguage(language: AppLanguage) {
        prefs.edit().putString("language", language.name).apply()
    }

    fun loadThemeMode(): ThemeMode {
        val name = prefs.getString("theme_mode", ThemeMode.DARK.name) ?: ThemeMode.DARK.name
        return runCatching { ThemeMode.valueOf(name) }.getOrDefault(ThemeMode.DARK)
    }

    fun saveThemeMode(mode: ThemeMode) {
        prefs.edit().putString("theme_mode", mode.name).apply()
    }

    fun loadVoiceSettings(): VoiceSettings {
        return VoiceSettings(
            autoSpeakResponses = prefs.getBoolean("voice_auto_speak", false),
            speechRate = prefs.getFloat("voice_rate", 1.0f),
            pitch = prefs.getFloat("voice_pitch", 1.0f)
        )
    }

    fun saveVoiceSettings(settings: VoiceSettings) {
        prefs.edit()
            .putBoolean("voice_auto_speak", settings.autoSpeakResponses)
            .putFloat("voice_rate", settings.speechRate)
            .putFloat("voice_pitch", settings.pitch)
            .apply()
    }

    fun loadAiConfig(): AiConfig {
        val savedUrl = prefs.getString("ai_proxy_url", null)?.trim()
        val defaultUrl = BuildConfig.DEFAULT_SERVER_URL.trim()
        val effectiveUrl = when {
            defaultUrl.isNotBlank() && !defaultUrl.contains("ais-dev-", ignoreCase = true) &&
                (savedUrl.isNullOrBlank() || savedUrl.contains("ais-dev-", ignoreCase = true)) -> defaultUrl
            savedUrl?.contains("ais-dev-", ignoreCase = true) == true -> ""
            !savedUrl.isNullOrBlank() -> savedUrl
            else -> defaultUrl
        }
        val modeName = prefs.getString("ai_connection_mode", AiConnectionMode.AUTO.name)
            ?: AiConnectionMode.AUTO.name
        return AiConfig(
            backendProxyUrl = effectiveUrl.trim(),
            personalApiKey = prefs.getString("ai_personal_key", "") ?: "",
            codingAssistantMode = prefs.getBoolean("ai_coding_mode", false),
            googleSearchEnabled = prefs.getBoolean("ai_google_search", false),
            defaultModel = prefs.getString("ai_model", "gemini-2.5-flash") ?: "gemini-2.5-flash",
            connectionMode = runCatching { AiConnectionMode.valueOf(modeName) }
                .getOrDefault(AiConnectionMode.AUTO)
        )
    }

    fun saveAiConfig(config: AiConfig) {
        prefs.edit()
            .putString("ai_proxy_url", config.backendProxyUrl.trim())
            .putString("ai_personal_key", config.personalApiKey.trim())
            .putBoolean("ai_coding_mode", config.codingAssistantMode)
            .putBoolean("ai_google_search", config.googleSearchEnabled)
            .putString("ai_model", config.defaultModel)
            .putString("ai_connection_mode", config.connectionMode.name)
            .apply()
    }

    fun loadGameScores(): GameScores {
        return GameScores(
            ticTacToeWins = prefs.getInt("score_ttt", 0),
            snakeBest = prefs.getInt("score_snake", 0),
            blockPuzzleBest = prefs.getInt("score_tetris", 0),
            racingBest = prefs.getInt("score_racing", 0)
        )
    }

    fun saveGameScores(scores: GameScores) {
        prefs.edit()
            .putInt("score_ttt", scores.ticTacToeWins)
            .putInt("score_snake", scores.snakeBest)
            .putInt("score_tetris", scores.blockPuzzleBest)
            .putInt("score_racing", scores.racingBest)
            .apply()
    }

    fun loadConversations(): List<Conversation> {
        if (!conversationsFile.exists()) return emptyList()
        return runCatching {
            val raw = conversationsFile.readText(Charsets.UTF_8)
            val arr = JSONArray(raw)
            val result = mutableListOf<Conversation>()
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                val msgArr = obj.optJSONArray("messages") ?: JSONArray()
                val msgs = mutableListOf<ChatMessage>()
                for (j in 0 until msgArr.length()) {
                    val m = msgArr.getJSONObject(j)
                    val citArr = m.optJSONArray("citations")
                    val citations = mutableListOf<ChatCitation>()
                    if (citArr != null) {
                        for (k in 0 until citArr.length()) {
                            val c = citArr.optJSONObject(k)
                            val url = c?.optString("url") ?: ""
                            if (url.isNotBlank()) {
                                citations.add(
                                    ChatCitation(
                                        url = url,
                                        title = c?.optString("title")?.ifBlank { null }
                                    )
                                )
                            }
                        }
                    }
                    msgs.add(
                        ChatMessage(
                            id = m.getString("id"),
                            role = runCatching { MessageRole.valueOf(m.getString("role")) }
                                .getOrDefault(MessageRole.ASSISTANT),
                            text = m.getString("text"),
                            timestampMs = m.getLong("timestampMs"),
                            attachmentBase64 = m.optString("attachmentBase64").ifBlank { null },
                            attachmentMimeType = m.optString("attachmentMimeType").ifBlank { null },
                            citations = citations,
                            modelUsed = m.optString("modelUsed").ifBlank { null },
                            isStreaming = false
                        )
                    )
                }
                result.add(
                    Conversation(
                        id = obj.getString("id"),
                        title = obj.getString("title"),
                        createdAtMs = obj.getLong("createdAtMs"),
                        updatedAtMs = obj.getLong("updatedAtMs"),
                        messages = msgs
                    )
                )
            }
            result
        }.getOrDefault(emptyList())
    }

    fun saveConversations(conversations: List<Conversation>) {
        val arr = JSONArray()
        conversations.forEach { conv ->
            val obj = JSONObject().apply {
                put("id", conv.id)
                put("title", conv.title)
                put("createdAtMs", conv.createdAtMs)
                put("updatedAtMs", conv.updatedAtMs)
                val msgArr = JSONArray()
                conv.messages.forEach { msg ->
                    msgArr.put(JSONObject().apply {
                        put("id", msg.id)
                        put("role", msg.role.name)
                        put("text", msg.text)
                        put("timestampMs", msg.timestampMs)
                        msg.attachmentBase64?.let { put("attachmentBase64", it) }
                        msg.attachmentMimeType?.let { put("attachmentMimeType", it) }
                        msg.modelUsed?.let { put("modelUsed", it) }
                        if (msg.citations.isNotEmpty()) {
                            val cArr = JSONArray()
                            msg.citations.forEach { c ->
                                cArr.put(JSONObject().apply {
                                    put("url", c.url)
                                    c.title?.let { put("title", it) }
                                })
                            }
                            put("citations", cArr)
                        }
                    })
                }
                put("messages", msgArr)
            }
            arr.put(obj)
        }
        conversationsFile.writeText(arr.toString(), Charsets.UTF_8)
    }

    fun clearAllConversations() {
        if (conversationsFile.exists()) {
            conversationsFile.delete()
        }
    }
}
