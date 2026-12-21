package com.vayla.assistant.ai

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.vayla.assistant.data.AiConfig
import com.vayla.assistant.data.AiConnectionMode
import com.vayla.assistant.data.AppLanguage
import com.vayla.assistant.data.BackendHealthResult
import com.vayla.assistant.data.ChatCitation
import com.vayla.assistant.data.ChatMessage
import com.vayla.assistant.data.MessageRole
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.ConnectException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.net.UnknownHostException
import javax.net.ssl.SSLException

sealed class AiResult {
    data class TextSuccess(
        val text: String,
        val modelUsed: String = "",
        val citations: List<ChatCitation> = emptyList()
    ) : AiResult()

    data class Error(
        val message: String,
        val isConfigurationIssue: Boolean = false
    ) : AiResult()
}

class GeminiClient(private val context: Context) {

    fun isNetworkConnected(): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return true
        val active = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(active) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    suspend fun checkServerHealth(proxyBaseUrl: String): BackendHealthResult =
        withContext(Dispatchers.IO) {
            val cleanBase = proxyBaseUrl.trim().trimEnd('/')
            if (cleanBase.isBlank()) {
                return@withContext BackendHealthResult(
                    ok = false,
                    message = "No VAYLA Backend URL is configured. Enter a deployed HTTPS server URL or switch to Direct Gemini Key mode."
                )
            }
            if (!isNetworkConnected()) {
                return@withContext BackendHealthResult(
                    ok = false,
                    message = "Internet disconnected. Enable Wi-Fi or mobile data and try again."
                )
            }

            var conn: HttpURLConnection? = null
            try {
                conn = (URL("$cleanBase/api/health").openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    instanceFollowRedirects = false
                    connectTimeout = 12_000
                    readTimeout = 15_000
                    setRequestProperty("Accept", "application/json")
                }

                val code = conn.responseCode
                val location = conn.getHeaderField("Location")
                val contentType = conn.contentType
                val body = readResponseBody(conn, code)

                if (isHtmlOrAuthRedirect(code, contentType, body, location)) {
                    return@withContext BackendHealthResult(
                        ok = false,
                        isPreviewOnlyHost = cleanBase.contains("ais-dev-", ignoreCase = true) ||
                            (location?.contains("accounts.google.com", ignoreCase = true) == true) ||
                            (location?.contains("__cookie_check.html", ignoreCase = true) == true),
                        message = buildHtmlAuthMessage(cleanBase, location)
                    )
                }

                if (code !in 200..299 || !looksLikeJsonObject(body)) {
                    return@withContext BackendHealthResult(
                        ok = false,
                        message = classifyHttpError(code, contentType, body, location)
                    )
                }

                val json = JSONObject(body)
                val ok = json.optBoolean("ok", false)
                val hasKey = json.optBoolean("hasGeminiKey", false)
                val activeModel = json.optString("activeModel", "gemini-4-hydrogen")
                val service = json.optString("service", "VAYLA AI Backend")
                val previewHost = json.optBoolean("isPreviewOnlyHost", false)
                val hint = json.optString("publicMobileHint", "")

                val summary = when {
                    !ok -> "Backend responded but reported unhealthy status."
                    !hasKey -> "Connected to $service, but GEMINI_API_KEY is missing on the server."
                    else -> "Connected to $service · Model: $activeModel" +
                        if (hint.isNotBlank()) "\n$hint" else ""
                }

                BackendHealthResult(
                    ok = ok && hasKey,
                    service = service,
                    hasGeminiKey = hasKey,
                    activeModel = activeModel,
                    isPreviewOnlyHost = previewHost,
                    message = summary
                )
            } catch (ce: CancellationException) {
                throw ce
            } catch (ex: Exception) {
                BackendHealthResult(
                    ok = false,
                    message = classifyNetworkException(ex)
                )
            } finally {
                conn?.disconnect()
            }
        }

    suspend fun verifyDirectGeminiKey(apiKey: String): BackendHealthResult =
        withContext(Dispatchers.IO) {
            val trimmed = apiKey.trim()
            if (trimmed.isBlank()) {
                return@withContext BackendHealthResult(
                    ok = false,
                    message = "Please paste a valid free Gemini API key from Google AI Studio."
                )
            }
            if (!isNetworkConnected()) {
                return@withContext BackendHealthResult(
                    ok = false,
                    message = "Internet disconnected. Connect to Wi-Fi or mobile data and retry."
                )
            }
            var conn: HttpURLConnection? = null
            try {
                conn = (URL("https://generativelanguage.googleapis.com/v1beta/models?pageSize=25")
                    .openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    instanceFollowRedirects = false
                    connectTimeout = 12_000
                    readTimeout = 15_000
                    setRequestProperty("Accept", "application/json")
                    setRequestProperty("x-goog-api-key", trimmed)
                }
                val code = conn.responseCode
                val body = readResponseBody(conn, code)
                if (code !in 200..299 || !looksLikeJsonObject(body)) {
                    return@withContext BackendHealthResult(
                        ok = false,
                        message = if (code == 400 || code == 401 || code == 403)
                            "That Gemini API key was rejected (HTTP $code). Verify it in Google AI Studio."
                        else
                            classifyHttpError(code, conn.contentType, body, conn.getHeaderField("Location"))
                    )
                }
                val modelsArr = JSONObject(body).optJSONArray("models")
                val availableNames = mutableListOf<String>()
                if (modelsArr != null) {
                    for (i in 0 until modelsArr.length()) {
                        val n = modelsArr.optJSONObject(i)?.optString("name")?.removePrefix("models/") ?: ""
                        if (n.isNotBlank()) availableNames.add(n)
                    }
                }
                val preferredFree = listOf("gemini-2.5-flash", "gemini-2.5-flash-lite", "gemini-2.0-flash")
                    .firstOrNull { availableNames.contains(it) } ?: "gemini-2.5-flash"

                BackendHealthResult(
                    ok = true,
                    service = "Direct Gemini API",
                    hasGeminiKey = true,
                    activeModel = preferredFree,
                    message = "Connected directly to Google Gemini · Auto-selected free model: $preferredFree"
                )
            } catch (ce: CancellationException) {
                throw ce
            } catch (ex: Exception) {
                BackendHealthResult(
                    ok = false,
                    message = classifyNetworkException(ex)
                )
            } finally {
                conn?.disconnect()
            }
        }

    suspend fun sendMessageStreaming(
        config: AiConfig,
        language: AppLanguage,
        history: List<ChatMessage>,
        userPrompt: String,
        imageBase64: String? = null,
        imageMimeType: String? = null,
        onDelta: (String) -> Unit
    ): AiResult = withContext(Dispatchers.IO) {
        if (!isNetworkConnected()) {
            return@withContext AiResult.Error(
                message = "Internet disconnected. Turn on Wi-Fi or mobile data to chat with VAYLA AI."
            )
        }

        if (!config.isConfigured) {
            return@withContext AiResult.Error(
                message = "AI service is not configured yet. Open Settings -> AI Configuration to enter your deployed VAYLA Server URL or a free Gemini API key.",
                isConfigurationIssue = true
            )
        }

        val systemInstruction = buildSystemPrompt(
            language = language,
            codingMode = config.codingAssistantMode,
            googleSearch = config.googleSearchEnabled
        )

        val routeToDirectGemini = when (config.connectionMode) {
            AiConnectionMode.DIRECT_GEMINI -> true
            AiConnectionMode.BACKEND_SERVER -> false
            AiConnectionMode.AUTO -> {
                config.backendProxyUrl.isBlank() ||
                    (config.isPreviewOnlyUrl && config.personalApiKey.isNotBlank())
            }
        }

        if (routeToDirectGemini) {
            if (config.personalApiKey.isBlank()) {
                return@withContext AiResult.Error(
                    message = "Direct Gemini mode is selected, but no Gemini API key is saved. Open Settings -> AI Configuration to add your free key from Google AI Studio.",
                    isConfigurationIssue = true
                )
            }
            val freeCandidates = listOf(
                config.defaultModel.ifBlank { "gemini-2.5-flash" },
                "gemini-2.5-flash",
                "gemini-2.5-flash-lite",
                "gemini-2.0-flash"
            ).distinct()

            var lastError: AiResult = AiResult.Error("Unable to reach Gemini API.")
            for (candidateModel in freeCandidates) {
                val attempt = callDirectGeminiApi(
                    apiKey = config.personalApiKey,
                    model = candidateModel,
                    systemInstruction = systemInstruction,
                    history = history,
                    userPrompt = userPrompt,
                    imageBase64 = imageBase64,
                    imageMimeType = imageMimeType
                )
                if (attempt is AiResult.TextSuccess) {
                    return@withContext attempt
                }
                lastError = attempt
                val errText = (attempt as? AiResult.Error)?.message.orEmpty()
                val shouldTryNextFreeModel = errText.contains("404") ||
                    errText.contains("not found", ignoreCase = true) ||
                    errText.contains("quota exceeded", ignoreCase = true)
                if (!shouldTryNextFreeModel) {
                    return@withContext attempt
                }
            }
            return@withContext lastError
        }

        if (config.backendProxyUrl.isBlank()) {
            return@withContext AiResult.Error(
                message = "VAYLA Backend Server mode is selected, but no server URL is set. Open Settings -> AI Configuration.",
                isConfigurationIssue = true
            )
        }

        val cleanBase = config.backendProxyUrl.trim().trimEnd('/')
        if (!cleanBase.startsWith("https://") && !cleanBase.startsWith("http://")) {
            return@withContext AiResult.Error(
                message = "Invalid VAYLA Server URL \"$cleanBase\". It must start with https://.",
                isConfigurationIssue = true
            )
        }

        // First try SSE streaming endpoint (/api/chat/stream) for fast live token output
        val streamAttempt = callCompanionStreamEndpoint(
            cleanBase = cleanBase,
            systemInstruction = systemInstruction,
            language = language,
            history = history,
            userPrompt = userPrompt,
            imageBase64 = imageBase64,
            imageMimeType = imageMimeType,
            codingMode = config.codingAssistantMode,
            googleSearch = config.googleSearchEnabled,
            onDelta = onDelta
        )

        if (streamAttempt != null) {
            return@withContext streamAttempt
        }

        // Fallback to standard JSON endpoint (/api/chat or /api/analyze-image)
        return@withContext callCompanionJsonEndpoint(
            cleanBase = cleanBase,
            systemInstruction = systemInstruction,
            language = language,
            history = history,
            userPrompt = userPrompt,
            imageBase64 = imageBase64,
            imageMimeType = imageMimeType,
            codingMode = config.codingAssistantMode,
            googleSearch = config.googleSearchEnabled
        )
    }

    private fun buildSystemPrompt(
        language: AppLanguage,
        codingMode: Boolean,
        googleSearch: Boolean
    ): String {
        val base = StringBuilder()
        base.append("You are VAYLA AI, a friendly, accurate, futuristic assistant on Android. ")
        base.append("Respond in ${language.displayName} (${language.nativeName}) unless the user asks to translate or use another language. ")
        base.append("Format code cleanly using fenced markdown blocks with language identifiers (such as ```kotlin, ```python, ```cpp, ```arduino, ```html, ```css, ```javascript). ")
        if (codingMode) {
            base.append("Coding Assistant mode is active: prioritize clean runnable code, clear debugging explanations, edge-case checks, and ESP32/Arduino hardware accuracy. ")
        }
        if (googleSearch) {
            base.append("Use Google Search grounding for up-to-date facts and cite reliable sources when relevant. ")
        }
        return base.toString()
    }

    private fun buildBackendPayload(
        systemInstruction: String,
        language: AppLanguage,
        history: List<ChatMessage>,
        userPrompt: String,
        imageBase64: String?,
        imageMimeType: String?,
        codingMode: Boolean,
        googleSearch: Boolean
    ): JSONObject {
        val historyJson = JSONArray()
        history.takeLast(12).forEach { msg ->
            if (msg.role != MessageRole.ERROR && msg.text.isNotBlank()) {
                historyJson.put(JSONObject().apply {
                    put("role", if (msg.role == MessageRole.USER) "user" else "assistant")
                    put("text", msg.text)
                })
            }
        }
        return JSONObject().apply {
            put("prompt", userPrompt)
            put("language", language.displayName)
            put("codingMode", codingMode)
            put("googleSearch", googleSearch)
            put("systemInstruction", systemInstruction)
            put("history", historyJson)
            if (imageBase64 != null && imageMimeType != null) {
                put("imageBase64", imageBase64)
                put("imageMimeType", imageMimeType)
            }
        }
    }

    private suspend fun callCompanionStreamEndpoint(
        cleanBase: String,
        systemInstruction: String,
        language: AppLanguage,
        history: List<ChatMessage>,
        userPrompt: String,
        imageBase64: String?,
        imageMimeType: String?,
        codingMode: Boolean,
        googleSearch: Boolean,
        onDelta: (String) -> Unit
    ): AiResult? {
        var conn: HttpURLConnection? = null
        try {
            val url = URL("$cleanBase/api/chat/stream")
            conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                instanceFollowRedirects = false
                connectTimeout = 20_000
                readTimeout = 90_000
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
                setRequestProperty("Accept", "text/event-stream, application/json")
            }

            val payload = buildBackendPayload(
                systemInstruction = systemInstruction,
                language = language,
                history = history,
                userPrompt = userPrompt,
                imageBase64 = imageBase64,
                imageMimeType = imageMimeType,
                codingMode = codingMode,
                googleSearch = googleSearch
            )

            OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { writer ->
                writer.write(payload.toString())
            }

            val code = conn.responseCode
            val location = conn.getHeaderField("Location")
            val contentType = conn.contentType ?: ""

            // Fallback to /api/chat if older server returns 404 on /api/chat/stream
            if (code == 404) {
                return null
            }

            if (code in 300..399 || contentType.contains("text/html", ignoreCase = true)) {
                val snippet = readResponseBody(conn, code)
                if (isHtmlOrAuthRedirect(code, contentType, snippet, location)) {
                    return AiResult.Error(
                        message = buildHtmlAuthMessage(cleanBase, location),
                        isConfigurationIssue = true
                    )
                }
            }

            if (code !in 200..299) {
                val errBody = readResponseBody(conn, code)
                if (isHtmlOrAuthRedirect(code, contentType, errBody, location)) {
                    return AiResult.Error(
                        message = buildHtmlAuthMessage(cleanBase, location),
                        isConfigurationIssue = true
                    )
                }
                return AiResult.Error(
                    message = classifyHttpError(code, contentType, errBody, location),
                    isConfigurationIssue = code == 401 || code == 403 || errBody.contains("MISSING_API_KEY")
                )
            }

            // If a reverse proxy or older backend responded with application/json directly
            if (!contentType.contains("text/event-stream", ignoreCase = true)) {
                val raw = readResponseBody(conn, code)
                if (isHtmlOrAuthRedirect(code, contentType, raw, location)) {
                    return AiResult.Error(
                        message = buildHtmlAuthMessage(cleanBase, location),
                        isConfigurationIssue = true
                    )
                }
                if (!looksLikeJsonObject(raw)) {
                    return AiResult.Error("Invalid response from VAYLA server: expected JSON or SSE stream.")
                }
                val json = JSONObject(raw)
                val text = json.optString("text")
                return if (text.isBlank()) {
                    AiResult.Error("Empty response received from VAYLA server.")
                } else {
                    AiResult.TextSuccess(
                        text = text,
                        modelUsed = json.optString("model", ""),
                        citations = parseCitations(json.optJSONArray("sources"))
                    )
                }
            }

            val accumulated = StringBuilder()
            var modelUsed = ""
            var finalCitations: List<ChatCitation> = emptyList()

            BufferedReader(InputStreamReader(conn.inputStream, Charsets.UTF_8)).use { reader ->
                while (currentCoroutineContext().isActive) {
                    val line = reader.readLine() ?: break
                    if (line.isBlank() || !line.startsWith("data:")) continue
                    val jsonStr = line.removePrefix("data:").trim()
                    if (jsonStr == "[DONE]" || !looksLikeJsonObject(jsonStr)) continue

                    val event = JSONObject(jsonStr)
                    when (event.optString("type")) {
                        "meta" -> {
                            val m = event.optString("model")
                            if (m.isNotBlank()) modelUsed = m
                        }

                        "delta" -> {
                            val chunk = event.optString("text")
                            if (chunk.isNotEmpty()) {
                                accumulated.append(chunk)
                                onDelta(accumulated.toString())
                            }
                        }

                        "done" -> {
                            val full = event.optString("text")
                            if (full.isNotBlank()) {
                                accumulated.clear()
                                accumulated.append(full)
                            }
                            val m = event.optString("model")
                            if (m.isNotBlank()) modelUsed = m
                            finalCitations = parseCitations(event.optJSONArray("sources"))
                        }

                        "error" -> {
                            val errMsg = event.optString("error").ifBlank { "AI streaming failed." }
                            val errCode = event.optString("errorCode")
                            return AiResult.Error(
                                message = errMsg,
                                isConfigurationIssue = errCode == "MISSING_API_KEY" || errCode == "INVALID_API_KEY"
                            )
                        }
                    }
                }
            }

            val finalText = accumulated.toString().trim()
            return if (finalText.isEmpty()) {
                AiResult.Error("No text response was received from the VAYLA server.")
            } else {
                AiResult.TextSuccess(
                    text = finalText,
                    modelUsed = modelUsed,
                    citations = finalCitations
                )
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (ex: Exception) {
            return AiResult.Error(classifyNetworkException(ex))
        } finally {
            conn?.disconnect()
        }
    }

    private fun callCompanionJsonEndpoint(
        cleanBase: String,
        systemInstruction: String,
        language: AppLanguage,
        history: List<ChatMessage>,
        userPrompt: String,
        imageBase64: String?,
        imageMimeType: String?,
        codingMode: Boolean,
        googleSearch: Boolean
    ): AiResult {
        var conn: HttpURLConnection? = null
        return try {
            val useDedicatedImageEndpoint = imageBase64 != null && history.isEmpty() && !googleSearch
            val endpoint = if (useDedicatedImageEndpoint) "$cleanBase/api/analyze-image" else "$cleanBase/api/chat"
            conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                instanceFollowRedirects = false
                connectTimeout = 20_000
                readTimeout = 70_000
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
                setRequestProperty("Accept", "application/json")
            }

            val payload = buildBackendPayload(
                systemInstruction = systemInstruction,
                language = language,
                history = history,
                userPrompt = userPrompt,
                imageBase64 = imageBase64,
                imageMimeType = imageMimeType,
                codingMode = codingMode,
                googleSearch = googleSearch
            )

            OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { writer ->
                writer.write(payload.toString())
            }

            val code = conn.responseCode
            val location = conn.getHeaderField("Location")
            val contentType = conn.contentType
            val body = readResponseBody(conn, code)

            if (isHtmlOrAuthRedirect(code, contentType, body, location)) {
                return AiResult.Error(
                    message = buildHtmlAuthMessage(cleanBase, location),
                    isConfigurationIssue = true
                )
            }

            if (code !in 200..299) {
                return AiResult.Error(
                    message = classifyHttpError(code, contentType, body, location),
                    isConfigurationIssue = code == 401 || code == 403 || body.contains("MISSING_API_KEY")
                )
            }

            if (!looksLikeJsonObject(body)) {
                return AiResult.Error(
                    "Invalid response from VAYLA server (received non-JSON content). Verify the backend URL in Settings."
                )
            }

            val json = JSONObject(body)
            val reply = json.optString("text")
            if (reply.isBlank()) {
                AiResult.Error("Empty response received from VAYLA server.")
            } else {
                AiResult.TextSuccess(
                    text = reply,
                    modelUsed = json.optString("model", ""),
                    citations = parseCitations(json.optJSONArray("sources"))
                )
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (ex: Exception) {
            AiResult.Error(classifyNetworkException(ex))
        } finally {
            conn?.disconnect()
        }
    }

    private fun callDirectGeminiApi(
        apiKey: String,
        model: String,
        systemInstruction: String,
        history: List<ChatMessage>,
        userPrompt: String,
        imageBase64: String?,
        imageMimeType: String?
    ): AiResult {
        var conn: HttpURLConnection? = null
        return try {
            val endpoint = "https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent"
            conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                instanceFollowRedirects = false
                connectTimeout = 20_000
                readTimeout = 70_000
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
                setRequestProperty("Accept", "application/json")
                setRequestProperty("x-goog-api-key", apiKey)
            }

            val contents = JSONArray()
            history.takeLast(10).forEach { msg ->
                if (msg.role != MessageRole.ERROR && msg.text.isNotBlank()) {
                    contents.put(JSONObject().apply {
                        put("role", if (msg.role == MessageRole.USER) "user" else "model")
                        put("parts", JSONArray().put(JSONObject().put("text", msg.text)))
                    })
                }
            }

            val userParts = JSONArray()
            if (imageBase64 != null && imageMimeType != null) {
                userParts.put(JSONObject().apply {
                    put("inline_data", JSONObject().apply {
                        put("mime_type", imageMimeType)
                        put("data", imageBase64)
                    })
                })
            }
            userParts.put(JSONObject().put("text", userPrompt))
            contents.put(JSONObject().apply {
                put("role", "user")
                put("parts", userParts)
            })

            val bodyJson = JSONObject().apply {
                put("system_instruction", JSONObject().apply {
                    put("parts", JSONArray().put(JSONObject().put("text", systemInstruction)))
                })
                put("contents", contents)
            }

            OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { writer ->
                writer.write(bodyJson.toString())
            }

            val code = conn.responseCode
            val contentType = conn.contentType
            val location = conn.getHeaderField("Location")
            val body = readResponseBody(conn, code)

            if (code !in 200..299) {
                val parsedMsg = if (looksLikeJsonObject(body)) {
                    runCatching {
                        JSONObject(body).optJSONObject("error")?.optString("message")
                    }.getOrNull()
                } else null

                val friendly = when (code) {
                    400 -> parsedMsg ?: "Invalid Gemini request parameters."
                    401, 403 -> "Invalid or restricted Gemini API key. Check your key in Settings -> AI Configuration."
                    404 -> "Model \"$model\" was not found on this API key. Try \"gemini-2.5-flash\" in Settings."
                    429 -> "Free Gemini API quota exceeded. Wait a minute and try again."
                    in 500..599 -> "Gemini service error ($code). Please retry shortly."
                    else -> classifyHttpError(code, contentType, parsedMsg ?: body, location)
                }
                return AiResult.Error(
                    message = friendly,
                    isConfigurationIssue = code == 401 || code == 403 || code == 404
                )
            }

            if (!looksLikeJsonObject(body)) {
                return AiResult.Error("Invalid response returned by Gemini API.")
            }

            val responseJson = JSONObject(body)
            val candidates = responseJson.optJSONArray("candidates")
            val first = candidates?.optJSONObject(0)
            val parts = first?.optJSONObject("content")?.optJSONArray("parts")
            val textBuilder = StringBuilder()
            if (parts != null) {
                for (i in 0 until parts.length()) {
                    val t = parts.optJSONObject(i)?.optString("text")
                    if (!t.isNullOrBlank()) {
                        if (textBuilder.isNotEmpty()) textBuilder.append("\n")
                        textBuilder.append(t)
                    }
                }
            }
            val resultText = textBuilder.toString().trim()
            if (resultText.isEmpty()) {
                AiResult.Error("No text response was returned by Gemini.")
            } else {
                AiResult.TextSuccess(
                    text = resultText,
                    modelUsed = "$model (Direct)"
                )
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (ex: Exception) {
            AiResult.Error(classifyNetworkException(ex))
        } finally {
            conn?.disconnect()
        }
    }

    private fun readResponseBody(conn: HttpURLConnection, code: Int): String {
        val stream = try {
            if (code in 200..299) conn.inputStream else conn.errorStream
        } catch (_: Exception) {
            conn.errorStream
        } ?: return ""
        return runCatching {
            BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).use { it.readText() }
        }.getOrDefault("")
    }

    private fun looksLikeJsonObject(raw: String): Boolean {
        val trimmed = raw.trimStart()
        return trimmed.startsWith("{")
    }

    private fun isHtmlOrAuthRedirect(
        code: Int,
        contentType: String?,
        body: String,
        location: String?
    ): Boolean {
        if (code in 300..399) return true
        val ct = contentType?.lowercase() ?: ""
        if (ct.contains("text/html") || ct.contains("application/xhtml")) return true
        val trimmed = body.trimStart().lowercase()
        if (trimmed.startsWith("<!doctype") || trimmed.startsWith("<html")) return true
        if (location?.contains("accounts.google.com", ignoreCase = true) == true ||
            location?.contains("__cookie_check.html", ignoreCase = true) == true
        ) return true
        return false
    }

    private fun buildHtmlAuthMessage(baseUrl: String, location: String?): String {
        return buildString {
            append("The configured VAYLA Server URL ($baseUrl) returned a login/HTML page instead of JSON.")
            if (baseUrl.contains("ais-dev-", ignoreCase = true) ||
                location?.contains("accounts.google.com", ignoreCase = true) == true ||
                location?.contains("__cookie_check.html", ignoreCase = true) == true
            ) {
                append("\n\nWhy: 'ais-dev-*' URLs are private AI Studio browser previews that redirect unauthenticated requests to Google cookie checks (/__cookie_check.html).")
                append("\n\nFix (choose one in Settings -> AI Configuration):")
                append("\n1. Deploy/publish the VAYLA backend to get a public HTTPS URL and paste it there, OR")
                append("\n2. Switch to 'Direct Gemini Key' and paste your own free Google AI Studio API key.")
            } else {
                append(" Verify that your VAYLA Node backend (server.ts) is running and reachable at /api/health.")
            }
        }
    }

    private fun classifyHttpError(
        code: Int,
        contentType: String?,
        body: String,
        location: String?
    ): String {
        val jsonErr = if (looksLikeJsonObject(body)) {
            runCatching {
                val obj = JSONObject(body)
                obj.optString("error").ifBlank {
                    obj.optJSONObject("error")?.optString("message") ?: ""
                }
            }.getOrNull()
        } else null

        if (!jsonErr.isNullOrBlank()) {
            return when (code) {
                401, 403 -> "Authentication error ($code): $jsonErr"
                429 -> "AI quota exceeded (429): $jsonErr"
                408, 504 -> "Request timeout ($code): $jsonErr"
                503 -> "Server unavailable (503): $jsonErr"
                else -> "Server error ($code): $jsonErr"
            }
        }

        if (isHtmlOrAuthRedirect(code, contentType, body, location)) {
            return "Server returned an HTML error page (HTTP $code) instead of JSON. Check your VAYLA Server URL in Settings."
        }

        return when (code) {
            401, 403 -> "Invalid or unauthorized API key (HTTP $code)."
            404 -> "API endpoint not found (HTTP 404). Update the VAYLA backend or check the server URL."
            408, 504 -> "Request timeout (HTTP $code). Please retry."
            429 -> "AI quota exceeded (HTTP 429). Please wait and try again."
            502, 503 -> "Server unavailable (HTTP $code). Make sure your VAYLA backend is running."
            in 500..599 -> "Server error (HTTP $code). Please check backend logs."
            else -> "Unexpected response (HTTP $code): ${body.take(180)}"
        }
    }

    private fun classifyNetworkException(ex: Exception): String {
        return when (ex) {
            is SocketTimeoutException ->
                "Request timeout: The VAYLA server took too long to respond. Check your internet speed or retry."
            is UnknownHostException ->
                "Server unavailable: Could not resolve the server hostname. Check internet connection and the URL in Settings."
            is ConnectException ->
                "Server unavailable: Connection refused by the server. Verify the backend is running."
            is SSLException ->
                "Secure HTTPS connection error: ${ex.localizedMessage ?: "TLS handshake failed."}"
            else ->
                "Unable to reach VAYLA server: ${ex.localizedMessage ?: "Check your internet connection."}"
        }
    }

    private fun parseCitations(arr: JSONArray?): List<ChatCitation> {
        if (arr == null) return emptyList()
        val list = mutableListOf<ChatCitation>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val url = obj.optString("url")
            if (url.isNotBlank()) {
                list.add(
                    ChatCitation(
                        url = url,
                        title = obj.optString("title").ifBlank { null }
                    )
                )
            }
        }
        return list
    }
}
