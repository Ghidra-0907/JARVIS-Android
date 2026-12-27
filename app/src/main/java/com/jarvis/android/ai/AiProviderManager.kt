package com.jarvis.android.ai

import com.jarvis.android.core.model.AiProviderType
import com.jarvis.android.core.model.JarvisLanguage
import com.jarvis.android.core.model.PersonalizationConfig
import com.jarvis.android.core.model.ToolCallRequest
import com.jarvis.android.core.model.ToolSpec
import com.jarvis.android.security.KeystoreVault
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import javax.inject.Inject
import javax.inject.Singleton

@Serializable
data class AiStructuredResponse(
    val reply: String,
    val toolCalls: List<ToolCallRequest> = emptyList(),
    val providerUsed: String
)

/**
 * Upgraded v0.2.0 Bilingual AI Brain supporting Vietnamese & English reasoning across:
 * - JARVIS Offline Local Core
 * - Google Gemini API (Text + Multimodal Vision)
 * - OpenAI API & OpenAI-Compatible APIs
 * - Local HTTP LLMs (Ollama / llama.cpp / LM Studio)
 */
@Singleton
class AiProviderManager @Inject constructor(
    private val httpClient: OkHttpClient,
    private val keystoreVault: KeystoreVault,
    private val json: Json
) {
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    suspend fun testConnection(
        provider: AiProviderType,
        customBaseUrl: String,
        model: String
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            when (provider) {
                AiProviderType.OFFLINE_LOCAL_RULES ->
                    "JARVIS Offline Core active on-device (<2ms latency)."

                AiProviderType.GEMINI -> {
                    val apiKey = keystoreVault.getApiKey(provider)
                        ?: error("Missing Google Gemini API Key.")
                    val base = customBaseUrl.ifBlank { provider.defaultBaseUrl }.trimEnd('/')
                    val targetModel = model.ifBlank { provider.defaultModel }
                    val url = "$base/models/$targetModel:generateContent?key=$apiKey"
                    val payload = buildJsonObject {
                        put("contents", buildJsonArray {
                            add(buildJsonObject {
                                put("parts", buildJsonArray {
                                    add(buildJsonObject { put("text", "Reply briefly: JARVIS online.") })
                                })
                            })
                        })
                    }
                    val req = Request.Builder()
                        .url(url)
                        .post(payload.toString().toRequestBody(jsonMediaType))
                        .build()
                    httpClient.newCall(req).execute().use { resp ->
                        if (!resp.isSuccessful) error("Gemini HTTP ${resp.code}.")
                        val text = parseGeminiText(resp.body?.string().orEmpty())
                        "Gemini ($targetModel) connected: ${text.take(80)}"
                    }
                }

                AiProviderType.OPENAI,
                AiProviderType.OPENAI_COMPATIBLE,
                AiProviderType.LOCAL_LLM_HTTP -> {
                    val apiKey = keystoreVault.getApiKey(provider).orEmpty()
                    if (provider.requiresApiKey && apiKey.isBlank()) {
                        error("Missing API Key for ${provider.displayName}.")
                    }
                    val base = customBaseUrl.ifBlank { provider.defaultBaseUrl }.trimEnd('/')
                    val targetModel = model.ifBlank { provider.defaultModel }
                    val payload = buildJsonObject {
                        put("model", targetModel)
                        put("max_tokens", 48)
                        put("messages", buildJsonArray {
                            add(buildJsonObject {
                                put("role", "user")
                                put("content", "Reply strictly: JARVIS connection verified.")
                            })
                        })
                    }
                    val reqBuilder = Request.Builder()
                        .url("$base/chat/completions")
                        .post(payload.toString().toRequestBody(jsonMediaType))
                    if (apiKey.isNotBlank()) {
                        reqBuilder.header("Authorization", "Bearer $apiKey")
                    }
                    httpClient.newCall(reqBuilder.build()).execute().use { resp ->
                        if (!resp.isSuccessful) error("Endpoint HTTP ${resp.code}.")
                        val text = parseOpenAiText(resp.body?.string().orEmpty())
                        "${provider.displayName} ($targetModel) connected: ${text.take(80)}"
                    }
                }
            }
        }
    }

    suspend fun generateAssistantPlan(
        userMessage: String,
        config: PersonalizationConfig,
        registeredTools: List<ToolSpec>,
        recentConversation: List<Pair<String, String>>,
        permittedMemories: List<String>,
        responseLanguage: JarvisLanguage = JarvisLanguage.VI
    ): Result<AiStructuredResponse> = withContext(Dispatchers.IO) {
        val provider = config.activeProvider
        if (provider == AiProviderType.OFFLINE_LOCAL_RULES) {
            return@withContext Result.success(
                AiStructuredResponse(
                    reply = buildOfflineConversationalReply(userMessage, config.assistantName, permittedMemories, responseLanguage),
                    toolCalls = emptyList(),
                    providerUsed = provider.displayName
                )
            )
        }

        if (provider.isCloud && !config.cloudDataConsent) {
            val msg = if (responseLanguage == JarvisLanguage.EN) {
                "External Cloud AI transmission is disabled until you grant Cloud Data Consent in AI Provider Settings."
            } else {
                "Chưa bật đồng ý gửi truy vấn lên AI Cloud trong Cài đặt AI Provider."
            }
            return@withContext Result.failure(SecurityException(msg))
        }

        runCatching {
            val systemPrompt = buildSystemPrompt(config, registeredTools, permittedMemories, responseLanguage)
            val rawOutput = when (provider) {
                AiProviderType.GEMINI -> callGeminiChat(systemPrompt, recentConversation, userMessage, config)
                AiProviderType.OPENAI,
                AiProviderType.OPENAI_COMPATIBLE,
                AiProviderType.LOCAL_LLM_HTTP -> callOpenAiCompatibleChat(systemPrompt, recentConversation, userMessage, config)
                AiProviderType.OFFLINE_LOCAL_RULES -> ""
            }
            parseStructuredPlan(rawOutput, registeredTools.map { it.name }.toSet(), provider.displayName, responseLanguage)
        }
    }

    suspend fun analyzeImageWithAi(
        base64Jpeg: String,
        userQuestion: String,
        config: PersonalizationConfig,
        responseLanguage: JarvisLanguage = JarvisLanguage.VI
    ): Result<String> = withContext(Dispatchers.IO) {
        val provider = config.activeProvider
        if (provider == AiProviderType.OFFLINE_LOCAL_RULES) {
            val msg = if (responseLanguage == JarvisLanguage.EN) {
                "Offline Core is active. On-device OCR, QR scanning, and object recognition work locally; configure Gemini, OpenAI, or a Local Vision LLM for generative visual Q&A."
            } else {
                "Chế độ Offline đang bật. Tính năng OCR, Quét QR và Nhận diện vật thể ML Kit vẫn hoạt động cục bộ; hãy cấu hình Gemini/OpenAI/Local Vision LLM để hỏi đáp sâu về ảnh."
            }
            return@withContext Result.failure(IllegalStateException(msg))
        }
        if (provider.isCloud && !config.cloudDataConsent) {
            val msg = if (responseLanguage == JarvisLanguage.EN) {
                "External image transmission requires explicit Cloud Data Consent."
            } else {
                "Cần bật xác nhận cho phép gửi ảnh ra dịch vụ AI bên ngoài trước khi phân tích trực tuyến."
            }
            return@withContext Result.failure(SecurityException(msg))
        }

        runCatching {
            val defaultPrompt = if (responseLanguage == JarvisLanguage.EN) {
                "Describe this image concisely and accurately in English."
            } else {
                "Mô tả chi tiết và ngắn gọn hình ảnh này bằng tiếng Việt."
            }
            val prompt = userQuestion.ifBlank { defaultPrompt }
            when (provider) {
                AiProviderType.GEMINI -> {
                    val apiKey = keystoreVault.getApiKey(provider) ?: error("Missing Gemini API Key.")
                    val base = config.customBaseUrl.ifBlank { provider.defaultBaseUrl }.trimEnd('/')
                    val model = config.selectedModel.ifBlank { provider.defaultModel }
                    val payload = buildJsonObject {
                        put("contents", buildJsonArray {
                            add(buildJsonObject {
                                put("parts", buildJsonArray {
                                    add(buildJsonObject { put("text", prompt) })
                                    add(buildJsonObject {
                                        put("inline_data", buildJsonObject {
                                            put("mime_type", "image/jpeg")
                                            put("data", base64Jpeg)
                                        })
                                    })
                                })
                            })
                        })
                    }
                    val req = Request.Builder()
                        .url("$base/models/$model:generateContent?key=$apiKey")
                        .post(payload.toString().toRequestBody(jsonMediaType))
                        .build()
                    httpClient.newCall(req).execute().use { resp ->
                        if (!resp.isSuccessful) error("Gemini Vision HTTP ${resp.code}")
                        parseGeminiText(resp.body?.string().orEmpty())
                    }
                }

                else -> {
                    val apiKey = keystoreVault.getApiKey(provider).orEmpty()
                    val base = config.customBaseUrl.ifBlank { provider.defaultBaseUrl }.trimEnd('/')
                    val model = config.selectedModel.ifBlank { provider.defaultModel }
                    val payload = buildJsonObject {
                        put("model", model)
                        put("max_tokens", 700)
                        put("messages", buildJsonArray {
                            add(buildJsonObject {
                                put("role", "user")
                                put("content", buildJsonArray {
                                    add(buildJsonObject { put("type", "text"); put("text", prompt) })
                                    add(buildJsonObject {
                                        put("type", "image_url")
                                        put("image_url", buildJsonObject {
                                            put("url", "data:image/jpeg;base64,$base64Jpeg")
                                        })
                                    })
                                })
                            })
                        })
                    }
                    val reqBuilder = Request.Builder()
                        .url("$base/chat/completions")
                        .post(payload.toString().toRequestBody(jsonMediaType))
                    if (apiKey.isNotBlank()) reqBuilder.header("Authorization", "Bearer $apiKey")
                    httpClient.newCall(reqBuilder.build()).execute().use { resp ->
                        if (!resp.isSuccessful) error("Vision API HTTP ${resp.code}")
                        parseOpenAiText(resp.body?.string().orEmpty())
                    }
                }
            }
        }
    }

    suspend fun summarizeContent(
        title: String,
        body: String,
        config: PersonalizationConfig,
        responseLanguage: JarvisLanguage = JarvisLanguage.VI
    ): String {
        val trimmed = body.trim()
        if (trimmed.isBlank()) {
            return if (responseLanguage == JarvisLanguage.EN) "No readable text available to summarize."
            else "Không có nội dung văn bản để tóm tắt."
        }

        if (config.activeProvider != AiProviderType.OFFLINE_LOCAL_RULES &&
            (!config.activeProvider.isCloud || config.cloudDataConsent)
        ) {
            val prompt = if (responseLanguage == JarvisLanguage.EN) {
                "Summarize '$title' concisely in 3-4 bullet points in English:\n${trimmed.take(5500)}"
            } else {
                "Tóm tắt ngắn gọn '$title' trong 3-4 ý chính bằng tiếng Việt:\n${trimmed.take(5500)}"
            }
            val aiRes = generateAssistantPlan(
                userMessage = prompt,
                config = config,
                registeredTools = emptyList(),
                recentConversation = emptyList(),
                permittedMemories = emptyList(),
                responseLanguage = responseLanguage
            )
            if (aiRes.isSuccess) return aiRes.getOrThrow().reply
        }

        val sentences = trimmed
            .split(Regex("(?<=[.!?\\n])\\s+"))
            .map { it.trim() }
            .filter { it.length > 25 }
            .take(4)
        val header = if (responseLanguage == JarvisLanguage.EN) "Summary ($title):" else "Tóm tắt ($title):"
        return if (sentences.isNotEmpty()) {
            "$header\n" + sentences.joinToString("\n") { "• $it" }
        } else {
            "$header ${trimmed.take(360)}"
        }
    }

    private fun callGeminiChat(
        systemPrompt: String,
        history: List<Pair<String, String>>,
        userMessage: String,
        config: PersonalizationConfig
    ): String {
        val apiKey = keystoreVault.getApiKey(AiProviderType.GEMINI)
            ?: error("Missing Google Gemini API Key.")
        val base = config.customBaseUrl.ifBlank { AiProviderType.GEMINI.defaultBaseUrl }.trimEnd('/')
        val model = config.selectedModel.ifBlank { AiProviderType.GEMINI.defaultModel }
        val url = "$base/models/$model:generateContent?key=$apiKey"

        val contents = buildJsonArray {
            history.takeLast(6).forEach { (role, text) ->
                val geminiRole = if (role == "USER") "user" else "model"
                add(buildJsonObject {
                    put("role", geminiRole)
                    put("parts", buildJsonArray { add(buildJsonObject { put("text", text) }) })
                })
            }
            add(buildJsonObject {
                put("role", "user")
                put("parts", buildJsonArray { add(buildJsonObject { put("text", userMessage) }) })
            })
        }

        val payload = buildJsonObject {
            put("systemInstruction", buildJsonObject {
                put("parts", buildJsonArray { add(buildJsonObject { put("text", systemPrompt) }) })
            })
            put("contents", contents)
        }

        val req = Request.Builder()
            .url(url)
            .post(payload.toString().toRequestBody(jsonMediaType))
            .build()
        return httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) error("Gemini HTTP ${resp.code}")
            parseGeminiText(resp.body?.string().orEmpty())
        }
    }

    private fun callOpenAiCompatibleChat(
        systemPrompt: String,
        history: List<Pair<String, String>>,
        userMessage: String,
        config: PersonalizationConfig
    ): String {
        val provider = config.activeProvider
        val apiKey = keystoreVault.getApiKey(provider).orEmpty()
        if (provider.requiresApiKey && apiKey.isBlank()) {
            error("Missing API Key for ${provider.displayName}.")
        }
        val base = config.customBaseUrl.ifBlank { provider.defaultBaseUrl }.trimEnd('/')
        val model = config.selectedModel.ifBlank { provider.defaultModel }

        val messages = buildJsonArray {
            add(buildJsonObject { put("role", "system"); put("content", systemPrompt) })
            history.takeLast(6).forEach { (role, text) ->
                val mappedRole = if (role == "USER") "user" else "assistant"
                add(buildJsonObject { put("role", mappedRole); put("content", text) })
            }
            add(buildJsonObject { put("role", "user"); put("content", userMessage) })
        }

        val payload = buildJsonObject {
            put("model", model)
            put("temperature", 0.3)
            put("messages", messages)
        }

        val reqBuilder = Request.Builder()
            .url("$base/chat/completions")
            .post(payload.toString().toRequestBody(jsonMediaType))
        if (apiKey.isNotBlank()) {
            reqBuilder.header("Authorization", "Bearer $apiKey")
        }
        return httpClient.newCall(reqBuilder.build()).execute().use { resp ->
            if (!resp.isSuccessful) error("${provider.displayName} HTTP ${resp.code}")
            parseOpenAiText(resp.body?.string().orEmpty())
        }
    }

    private fun buildSystemPrompt(
        config: PersonalizationConfig,
        tools: List<ToolSpec>,
        memories: List<String>,
        responseLanguage: JarvisLanguage
    ): String {
        val langRule = if (responseLanguage == JarvisLanguage.EN) {
            "Respond concisely in calm, polite, sophisticated British English suitable for spoken output (2-3 crisp sentences unless detail is requested)."
        } else {
            "Trả lời ngắn gọn, điềm tĩnh, thông minh, lịch thiệp bằng tiếng Việt tối ưu cho giọng nói (2-3 câu súc tích; giữ nguyên thuật ngữ tiếng Anh chuyên ngành như Artificial Intelligence khi phù hợp)."
        }
        val toolDocs = if (tools.isEmpty()) {
            "No tools required."
        } else {
            tools.joinToString("\n") { t ->
                val params = t.parameters.joinToString(", ") { "${it.name}:${it.type}" }
                "- ${t.name}($params): ${t.description}"
            }
        }
        val memSection = if (memories.isEmpty()) "" else "\nPermitted user memories:\n" + memories.take(10).joinToString("\n") { "- $it" }

        return """
            You are ${config.assistantName}, a sophisticated bilingual AI assistant & Android device controller.
            $langRule
            Strict rules:
            1. Only invoke tools from the registered list below. Never invent tools or claim an OS action succeeded without calling its tool.
            2. Return valid JSON:
            {"reply":"Concise spoken response","tool_calls":[{"tool":"tool_name","args":{"param":"value"},"reason":"purpose"}]}
            3. For pure conversation, return {"reply":"Your spoken answer","tool_calls":[]}.
            Registered tools:
            $toolDocs$memSection
        """.trimIndent()
    }

    private fun parseStructuredPlan(
        rawText: String,
        allowedToolNames: Set<String>,
        providerLabel: String,
        lang: JarvisLanguage
    ): AiStructuredResponse {
        val trimmed = rawText.trim()
        val jsonStart = trimmed.indexOf('{')
        val jsonEnd = trimmed.lastIndexOf('}')
        if (jsonStart >= 0 && jsonEnd > jsonStart) {
            val candidate = trimmed.substring(jsonStart, jsonEnd + 1)
            runCatching {
                val obj = json.parseToJsonElement(candidate).jsonObject
                val reply = obj["reply"]?.jsonPrimitive?.content.orEmpty()
                val callsArr = obj["tool_calls"] as? JsonArray ?: JsonArray(emptyList())
                val validatedCalls = callsArr.mapNotNull { el ->
                    val callObj = el as? JsonObject ?: return@mapNotNull null
                    val toolName = callObj["tool"]?.jsonPrimitive?.content.orEmpty()
                    if (toolName !in allowedToolNames) return@mapNotNull null
                    val argsObj = callObj["args"] as? JsonObject ?: JsonObject(emptyMap())
                    val argsMap = argsObj.entries.associate { (k, v) ->
                        k to ((v as? JsonPrimitive)?.content ?: v.toString())
                    }
                    val reason = callObj["reason"]?.jsonPrimitive?.content.orEmpty()
                    ToolCallRequest(toolName = toolName, arguments = argsMap, reason = reason)
                }
                if (reply.isNotBlank() || validatedCalls.isNotEmpty()) {
                    val defaultReply = if (lang == JarvisLanguage.EN) "Certainly. Executing your request." else "Rõ. Đang thực thi yêu cầu."
                    return AiStructuredResponse(
                        reply = reply.ifBlank { defaultReply },
                        toolCalls = validatedCalls,
                        providerUsed = providerLabel
                    )
                }
            }
        }
        return AiStructuredResponse(
            reply = trimmed.removePrefix("```json").removeSuffix("```").trim(),
            toolCalls = emptyList(),
            providerUsed = providerLabel
        )
    }

    private fun parseGeminiText(body: String): String {
        val root = json.parseToJsonElement(body).jsonObject
        return root["candidates"]?.jsonArray?.firstOrNull()
            ?.jsonObject?.get("content")?.jsonObject?.get("parts")?.jsonArray?.firstOrNull()
            ?.jsonObject?.get("text")?.jsonPrimitive?.content
            ?: error("Empty Gemini response.")
    }

    private fun parseOpenAiText(body: String): String {
        val root = json.parseToJsonElement(body).jsonObject
        return root["choices"]?.jsonArray?.firstOrNull()
            ?.jsonObject?.get("message")?.jsonObject?.get("content")?.jsonPrimitive?.content
            ?: error("Empty OpenAI/Compatible response.")
    }

    private fun buildOfflineConversationalReply(
        query: String,
        assistantName: String,
        memories: List<String>,
        lang: JarvisLanguage
    ): String {
        val lower = query.lowercase()
        val isAiTopic = lower.contains("artificial intelligence") ||
            Regex("\\bai\\b").containsMatchIn(lower) ||
            lower.contains("trí tuệ nhân tạo")

        if (lang == JarvisLanguage.EN) {
            return when {
                lower.contains("hello") || lower.contains("good morning") || lower.contains("good evening") || lower.startsWith("hi") ->
                    "At your service. $assistantName systems are online and ready for voice commands."

                lower.contains("who are you") || lower.contains("what are you") ->
                    "I am $assistantName, your bilingual personal AI assistant and holographic Android control interface."

                isAiTopic ->
                    "Artificial Intelligence enables computing systems to perceive language, reason over data, plan tasks, and assist with complex decisions—much like how I coordinate your device systems."

                lower.contains("what do you remember") || lower.contains("my memories") ->
                    if (memories.isEmpty()) "I currently have no long-term memories stored. Simply ask me to remember something whenever you wish."
                    else "Here is what you have authorized me to remember: " + memories.take(4).joinToString("; ")

                else ->
                    "I am currently running on the on-device Offline Core, ready to execute voice commands, switch between 2D and 3D holographic modes, monitor battery and thermals, or control your phone. Connect Gemini, OpenAI, or a Local LLM in Settings for open-ended reasoning."
            }
        } else {
            return when {
                lower.contains("xin chào") || lower.contains("chào") ->
                    "Xin chào. Hệ thống $assistantName đang trực tuyến và sẵn sàng nhận lệnh giọng nói."

                lower.contains("bạn là ai") ->
                    "Tôi là $assistantName — trợ lý AI song ngữ Việt-Anh với lõi giao diện hologram 2D và 3D điều khiển hoàn toàn bằng giọng nói."

                isAiTopic ->
                    "Artificial Intelligence là công nghệ giúp hệ thống máy tính nhận biết ngôn ngữ, suy luận từ dữ liệu, lập kế hoạch và hỗ trợ ra quyết định tự động theo ngữ cảnh."

                lower.contains("nhớ gì") || lower.contains("ghi nhớ") ->
                    if (memories.isEmpty()) "Hiện bộ nhớ dài hạn chưa lưu mục nào. Bạn có thể nói: 'Hãy nhớ rằng tôi thích giao diện 3D'."
                    else "Các thông tin bạn đã cho phép tôi ghi nhớ: " + memories.take(4).joinToString("; ")

                else ->
                    "Tôi đang vận hành bằng lõi Offline trên thiết bị, sẵn sàng thực thi khẩu lệnh song ngữ, chuyển đổi giao diện 2D và 3D, kiểm tra pin/nhiệt độ hoặc mở ứng dụng. Bạn có thể kết nối Gemini, OpenAI hoặc Local LLM để mở rộng suy luận chuyên sâu."
            }
        }
    }
}
