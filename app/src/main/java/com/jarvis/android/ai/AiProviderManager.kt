package com.jarvis.android.ai

import com.jarvis.android.core.model.AiProviderType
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
 * Multi-provider AI Brain supporting:
 * - JARVIS Offline Local Core (zero network, instant Vietnamese & English reasoning)
 * - Google Gemini API (Text + Multimodal Vision)
 * - OpenAI API (Text + Multimodal Vision)
 * - OpenAI-Compatible APIs (Groq, DeepSeek, OpenRouter, etc.)
 * - Local HTTP LLMs (Ollama / llama.cpp / LM Studio on localhost or LAN)
 *
 * Strictly enforces Android Keystore credential retrieval and explicit Cloud Data Consent.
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
                    "JARVIS Offline Core hoạt động 100% trên thiết bị, độ trễ < 2ms."

                AiProviderType.GEMINI -> {
                    val apiKey = keystoreVault.getApiKey(provider)
                        ?: error("Chưa nhập API Key cho Google Gemini.")
                    val base = customBaseUrl.ifBlank { provider.defaultBaseUrl }.trimEnd('/')
                    val targetModel = model.ifBlank { provider.defaultModel }
                    val url = "$base/models/$targetModel:generateContent?key=$apiKey"
                    val payload = buildJsonObject {
                        put("contents", buildJsonArray {
                            add(buildJsonObject {
                                put("parts", buildJsonArray {
                                    add(buildJsonObject { put("text", "Trả lời ngắn gọn: JARVIS kết nối thành công.") })
                                })
                            })
                        })
                    }
                    val req = Request.Builder()
                        .url(url)
                        .post(payload.toString().toRequestBody(jsonMediaType))
                        .build()
                    httpClient.newCall(req).execute().use { resp ->
                        if (!resp.isSuccessful) error("Gemini trả về HTTP ${resp.code}.")
                        val text = parseGeminiText(resp.body?.string().orEmpty())
                        "Kết nối Gemini ($targetModel) thành công: ${text.take(80)}"
                    }
                }

                AiProviderType.OPENAI,
                AiProviderType.OPENAI_COMPATIBLE,
                AiProviderType.LOCAL_LLM_HTTP -> {
                    val apiKey = keystoreVault.getApiKey(provider).orEmpty()
                    if (provider.requiresApiKey && apiKey.isBlank()) {
                        error("Chưa nhập API Key cho ${provider.displayName}.")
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
                        if (!resp.isSuccessful) error("Endpoint trả về HTTP ${resp.code}.")
                        val text = parseOpenAiText(resp.body?.string().orEmpty())
                        "Kết nối ${provider.displayName} ($targetModel) thành công: ${text.take(80)}"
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
        permittedMemories: List<String>
    ): Result<AiStructuredResponse> = withContext(Dispatchers.IO) {
        val provider = config.activeProvider
        if (provider == AiProviderType.OFFLINE_LOCAL_RULES) {
            return@withContext Result.success(
                AiStructuredResponse(
                    reply = buildOfflineConversationalReply(userMessage, config.assistantName, permittedMemories),
                    toolCalls = emptyList(),
                    providerUsed = provider.displayName
                )
            )
        }

        if (provider.isCloud && !config.cloudDataConsent) {
            return@withContext Result.failure(
                SecurityException("Chưa bật đồng ý gửi truy vấn lên AI Cloud trong Cài đặt Bảo mật / AI Provider.")
            )
        }

        runCatching {
            val systemPrompt = buildSystemPrompt(config, registeredTools, permittedMemories)
            val rawOutput = when (provider) {
                AiProviderType.GEMINI -> callGeminiChat(systemPrompt, recentConversation, userMessage, config)
                AiProviderType.OPENAI,
                AiProviderType.OPENAI_COMPATIBLE,
                AiProviderType.LOCAL_LLM_HTTP -> callOpenAiCompatibleChat(systemPrompt, recentConversation, userMessage, config)
                AiProviderType.OFFLINE_LOCAL_RULES -> ""
            }
            parseStructuredPlan(rawOutput, registeredTools.map { it.name }.toSet(), provider.displayName)
        }
    }

    suspend fun analyzeImageWithAi(
        base64Jpeg: String,
        userQuestion: String,
        config: PersonalizationConfig
    ): Result<String> = withContext(Dispatchers.IO) {
        val provider = config.activeProvider
        if (provider == AiProviderType.OFFLINE_LOCAL_RULES) {
            return@withContext Result.failure(
                IllegalStateException("Chế độ Offline đang bật. Tính năng OCR, Quét QR và Nhận diện vật thể ML Kit vẫn hoạt động cục bộ; để hỏi đáp sâu hoặc dịch thuật ảnh bằng LLM, hãy chọn Gemini/OpenAI/Local Vision LLM.")
            )
        }
        if (provider.isCloud && !config.cloudDataConsent) {
            return@withContext Result.failure(
                SecurityException("Cần bật xác nhận cho phép gửi ảnh lên AI Cloud trước khi phân tích ảnh trực tuyến.")
            )
        }

        runCatching {
            val prompt = userQuestion.ifBlank { "Mô tả chi tiết hình ảnh này bằng tiếng Việt rõ ràng, chính xác." }
            when (provider) {
                AiProviderType.GEMINI -> {
                    val apiKey = keystoreVault.getApiKey(provider) ?: error("Thiếu Gemini API Key.")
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
                                    add(buildJsonObject {
                                        put("type", "text")
                                        put("text", prompt)
                                    })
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
        config: PersonalizationConfig
    ): String {
        val trimmed = body.trim()
        if (trimmed.isBlank()) return "Không có nội dung văn bản để tóm tắt."

        if (config.activeProvider != AiProviderType.OFFLINE_LOCAL_RULES &&
            (!config.activeProvider.isCloud || config.cloudDataConsent)
        ) {
            val aiRes = generateAssistantPlan(
                userMessage = "Hãy tóm tắt ngắn gọn, súc tích bằng tiếng Việt (3-5 ý chính) nội dung '$title' sau đây:\n${trimmed.take(5500)}",
                config = config,
                registeredTools = emptyList(),
                recentConversation = emptyList(),
                permittedMemories = emptyList()
            )
            if (aiRes.isSuccess) {
                return aiRes.getOrThrow().reply
            }
        }

        // Offline extractive summary fallback
        val sentences = trimmed
            .split(Regex("(?<=[.!?\\n])\\s+"))
            .map { it.trim() }
            .filter { it.length > 25 }
            .take(5)
        return if (sentences.isNotEmpty()) {
            "Tóm tắt cục bộ ($title):\n" + sentences.joinToString("\n") { "• $it" }
        } else {
            "Tóm tắt cục bộ ($title): ${trimmed.take(400)}"
        }
    }

    private fun callGeminiChat(
        systemPrompt: String,
        history: List<Pair<String, String>>,
        userMessage: String,
        config: PersonalizationConfig
    ): String {
        val apiKey = keystoreVault.getApiKey(AiProviderType.GEMINI)
            ?: error("Chưa thiết lập API Key cho Google Gemini.")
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
            error("Chưa thiết lập API Key cho ${provider.displayName}.")
        }
        val base = config.customBaseUrl.ifBlank { provider.defaultBaseUrl }.trimEnd('/')
        val model = config.selectedModel.ifBlank { provider.defaultModel }

        val messages = buildJsonArray {
            add(buildJsonObject {
                put("role", "system")
                put("content", systemPrompt)
            })
            history.takeLast(6).forEach { (role, text) ->
                val mappedRole = if (role == "USER") "user" else "assistant"
                add(buildJsonObject {
                    put("role", mappedRole)
                    put("content", text)
                })
            }
            add(buildJsonObject {
                put("role", "user")
                put("content", userMessage)
            })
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
        memories: List<String>
    ): String {
        val langNote = if (config.languageCode == "en") "Respond in English." else "Luôn ưu tiên trả lời bằng tiếng Việt bình tĩnh, thông minh, trung thực như JARVIS."
        val toolDocs = if (tools.isEmpty()) {
            "Không sử dụng công cụ trong lượt này."
        } else {
            tools.joinToString("\n") { t ->
                val params = t.parameters.joinToString(", ") { "${it.name}:${it.type}" }
                "- ${t.name}($params): ${t.description}"
            }
        }
        val memSection = if (memories.isEmpty()) "" else "\nKý ức được người dùng cho phép:\n" + memories.take(10).joinToString("\n") { "- $it" }

        return """
            Bạn là ${config.assistantName}, trợ lý điều hành Android cá nhân thông minh.
            $langNote
            Nguyên tắc tuyệt đối:
            1. Chỉ được chọn công cụ nằm trong danh sách dưới đây. Không bịa công cụ, không giả vờ đã thực thi thao tác hệ thống nếu chưa gọi công cụ.
            2. Nếu cần thực hiện hành động, trả về JSON hợp lệ theo mẫu:
            {"reply":"Câu phản hồi ngắn gọn","tool_calls":[{"tool":"tên_công_cụ","args":{"tham_số":"giá_trị"},"reason":"lý do"}]}
            3. Nếu chỉ trò chuyện thông thường không cần công cụ, trả về:
            {"reply":"Câu trả lời của bạn","tool_calls":[]}
            Danh sách công cụ đã đăng ký:
            $toolDocs$memSection
        """.trimIndent()
    }

    private fun parseStructuredPlan(
        rawText: String,
        allowedToolNames: Set<String>,
        providerLabel: String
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
                    return AiStructuredResponse(
                        reply = reply.ifBlank { "Đang tiến hành thực thi yêu cầu." },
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
            ?: error("Phản hồi Gemini trống.")
    }

    private fun parseOpenAiText(body: String): String {
        val root = json.parseToJsonElement(body).jsonObject
        return root["choices"]?.jsonArray?.firstOrNull()
            ?.jsonObject?.get("message")?.jsonObject?.get("content")?.jsonPrimitive?.content
            ?: error("Phản hồi OpenAI/Compatible trống.")
    }

    private fun buildOfflineConversationalReply(
        query: String,
        assistantName: String,
        memories: List<String>
    ): String {
        val lower = query.lowercase()
        return when {
            lower.contains("xin chào") || lower.contains("hello") || lower.contains("chào") ->
                "Xin chào. Tôi là $assistantName đang chạy ở chế độ Offline trên thiết bị. Tôi có thể mở ứng dụng, bật đèn pin, chỉnh âm lượng, đặt báo thức, kiểm tra pin/RAM/nhiệt độ, đọc tài liệu PDF, quét OCR/QR hoặc kích hoạt chế độ chơi game ngay lập tức."

            lower.contains("bạn là ai") || lower.contains("who are you") ->
                "Tôi là $assistantName (phiên bản Android 0.1) — hệ thống trợ lý AI cá nhân và điều hành thiết bị Android với giao diện HUD Hologram 2D/3D."

            lower.contains("nhớ gì") || lower.contains("ghi nhớ") -> {
                if (memories.isEmpty()) "Hiện bộ nhớ dài hạn chưa lưu mục nào. Bạn có thể nói: 'Hãy nhớ rằng tôi thích chơi Delta Force'."
                else "Các thông tin tôi đang ghi nhớ theo sự cho phép của bạn:\n" + memories.take(5).joinToString("\n") { "• $it" }
            }

            else ->
                "Tôi đang ở chế độ $assistantName Offline Core nên xử lý cục bộ các lệnh điều khiển điện thoại, giọng nói, camera OCR/QR, quản lý tệp và tự động hóa. Để trò chuyện suy luận mở rộng, bạn có thể cấu hình Google Gemini, OpenAI hoặc Local LLM trong mục Cài đặt AI Provider."
        }
    }
}
