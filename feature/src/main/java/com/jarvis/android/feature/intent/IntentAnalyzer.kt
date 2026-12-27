package com.jarvis.android.feature.intent

import com.jarvis.android.core.model.IntentCategory
import com.jarvis.android.core.model.JarvisLanguage
import com.jarvis.android.core.model.ToolCallRequest
import com.jarvis.android.feature.voice.BilingualLanguageManager
import com.jarvis.android.feature.voice.VoiceApprovalEvaluator
import java.text.Normalizer
import java.util.Locale

data class AnalyzedIntent(
    val category: IntentCategory,
    val confidence: Float,
    val detectedLanguage: JarvisLanguage = JarvisLanguage.VI,
    val isStopCommand: Boolean = false,
    val suggestedTools: List<ToolCallRequest> = emptyList(),
    val extractedSlots: Map<String, String> = emptyMap(),
    val needsClarification: Boolean = false,
    val clarificationQuestionVi: String? = null,
    val clarificationQuestionEn: String? = null
) {
    fun clarificationFor(lang: JarvisLanguage): String? =
        if (lang == JarvisLanguage.EN) clarificationQuestionEn ?: clarificationQuestionVi
        else clarificationQuestionVi ?: clarificationQuestionEn
}

/**
 * Upgraded v0.2.0 Bilingual (Vietnamese, English & Code-Switched) NLU & Intent Recognition Engine.
 * Supports:
 * - Voice-controlled 2D / 3D holographic HUD switching (Vietnamese + English)
 * - Emergency voice cancellation ("Stop", "Stop everything", "Dừng lại", "Cancel")
 * - Code-switched commands ("Kiểm tra battery temperature", "Can you check nhiệt độ điện thoại của tôi?", "Open Settings rồi vào phần Wi-Fi")
 * - Search result context follow-up ("Open the first result" / "Mở kết quả đầu tiên")
 * - Camera access protection & bilingual device control
 */
class IntentAnalyzer {

    private val languageDetector = BilingualLanguageManager()

    fun normalizeForMatch(input: String): String {
        val decomposed = Normalizer.normalize(input.lowercase(Locale.ROOT).trim(), Normalizer.Form.NFD)
        return decomposed
            .replace("\\p{InCombiningDiacriticalMarks}+".toRegex(), "")
            .replace('đ', 'd')
            .replace("\\s+".toRegex(), " ")
    }

    fun analyze(
        rawQuery: String,
        assistantName: String = "JARVIS",
        lastActiveAppQuery: String? = null,
        lastIntent: IntentCategory? = null,
        hasPreviousSearchResults: Boolean = false,
        fallbackLanguage: JarvisLanguage = JarvisLanguage.VI
    ): AnalyzedIntent {
        val langResult = languageDetector.detectAndResolve(rawQuery, fallbackLanguage)
        val lang = langResult.responseLanguage
        val cleanedRaw = stripWakePrefix(rawQuery.trim(), assistantName)
        val norm = normalizeForMatch(cleanedRaw)

        if (norm.isBlank()) {
            return AnalyzedIntent(
                category = IntentCategory.CHAT,
                confidence = 0.3f,
                detectedLanguage = lang,
                needsClarification = true,
                clarificationQuestionVi = "Tôi chưa nghe rõ yêu cầu. Bạn có thể nói lại không?",
                clarificationQuestionEn = "I didn't catch that clearly. Could you repeat your request?"
            )
        }

        // 0. Instant Voice Cancellation / Stop Everything
        if (VoiceApprovalEvaluator.isStopOrCancelCommand(cleanedRaw) ||
            norm == "stop everything" || norm == "dung moi thu" || norm == "dung tat ca"
        ) {
            return AnalyzedIntent(
                category = IntentCategory.DEVICE_CONTROL,
                confidence = 0.99f,
                detectedLanguage = lang,
                isStopCommand = true
            )
        }

        // 1. Voice-Controlled 2D / 3D Interface Switching (PART 3 - MANDATORY)
        detectHudModeSwitch(norm)?.let { targetMode ->
            val reason = if (lang == JarvisLanguage.EN) {
                if (targetMode == "3D") "Switch to 3D holographic mode" else "Switch to 2D flat HUD mode"
            } else {
                if (targetMode == "3D") "Chuyển sang giao diện hologram 3D" else "Chuyển sang giao diện phẳng 2D"
            }
            return AnalyzedIntent(
                category = IntentCategory.DEVICE_CONTROL,
                confidence = 0.99f,
                detectedLanguage = lang,
                extractedSlots = mapOf("hudMode" to targetMode),
                suggestedTools = listOf(
                    ToolCallRequest("switch_hud_mode", mapOf("mode" to targetMode), reason)
                )
            )
        }

        // 2. Open Previous Search Result ("Open the first result" / "Mở kết quả đầu tiên")
        detectSearchResultIndex(norm, hasPreviousSearchResults, lastIntent)?.let { resultIdx ->
            return AnalyzedIntent(
                category = IntentCategory.SEARCH,
                confidence = 0.95f,
                detectedLanguage = lang,
                extractedSlots = mapOf("resultIndex" to resultIdx.toString()),
                suggestedTools = listOf(
                    ToolCallRequest(
                        "open_search_result",
                        mapOf("index" to resultIdx.toString()),
                        if (lang == JarvisLanguage.EN) "Open search result #$resultIdx" else "Mở kết quả tìm kiếm số $resultIdx"
                    )
                )
            )
        }

        // 3. Voice navigation to secondary JARVIS settings/console screens (since Main HUD is minimalist!)
        if (norm.contains("jarvis settings") || norm.contains("assistant settings") ||
            norm.contains("ai settings") || norm.contains("cai dat jarvis") || norm.contains("cai dat ai") ||
            norm == "open settings jarvis" || norm == "mo cai dat tro ly"
        ) {
            val route = if (norm.contains("ai")) "ai_provider_settings" else "personalization"
            return AnalyzedIntent(
                category = IntentCategory.DEVICE_CONTROL,
                confidence = 0.95f,
                detectedLanguage = lang,
                suggestedTools = listOf(
                    ToolCallRequest("open_jarvis_screen", mapOf("route" to route), "Open JARVIS settings")
                )
            )
        }

        // 4. Gaming / Sleep / Work Automation Scenarios (VI + EN)
        if ((norm.contains("chuan bi") && (norm.contains("choi") || norm.contains("game"))) ||
            norm.contains("che do choi game") || norm.contains("gaming mode") ||
            norm.contains("prepare for gaming") || norm.contains("prepare to play")
        ) {
            val gameTarget = extractAfterKeyword(cleanedRaw, listOf("chơi ", "play ", "game ")) ?: "Delta Force"
            return AnalyzedIntent(
                category = IntentCategory.AUTOMATION,
                confidence = 0.96f,
                detectedLanguage = lang,
                extractedSlots = mapOf("scenario" to "gaming", "gameName" to gameTarget),
                suggestedTools = listOf(
                    ToolCallRequest("get_system_status", emptyMap(), "Check battery, RAM, storage & thermal status"),
                    ToolCallRequest("open_dnd_or_toggle", mapOf("enabled" to "true"), "Enable Do Not Disturb if permitted"),
                    ToolCallRequest("open_app", mapOf("query" to gameTarget), "Launch $gameTarget")
                )
            )
        }

        if (norm.contains("che do ngu") || norm.contains("di ngu") || norm.contains("sleep mode") || norm.contains("bedtime mode")) {
            return AnalyzedIntent(
                category = IntentCategory.AUTOMATION,
                confidence = 0.94f,
                detectedLanguage = lang,
                extractedSlots = mapOf("scenario" to "sleep"),
                suggestedTools = listOf(
                    ToolCallRequest("open_dnd_or_toggle", mapOf("enabled" to "true"), "Enable Do Not Disturb"),
                    ToolCallRequest("set_volume", mapOf("levelPercent" to "15", "stream" to "music"), "Lower media volume to 15%"),
                    ToolCallRequest("create_alarm", mapOf("hour" to "6", "minute" to "30", "label" to "JARVIS Wake Up"), "Set morning alarm")
                )
            )
        }

        if (norm.contains("che do lam viec") || norm.contains("work mode") || norm.contains("focus mode") || norm.contains("tap trung lam viec")) {
            return AnalyzedIntent(
                category = IntentCategory.AUTOMATION,
                confidence = 0.93f,
                detectedLanguage = lang,
                extractedSlots = mapOf("scenario" to "work"),
                suggestedTools = listOf(
                    ToolCallRequest("open_dnd_or_toggle", mapOf("enabled" to "true"), "Enable Focus / Do Not Disturb"),
                    ToolCallRequest("get_system_status", emptyMap(), "Check system & network readiness")
                )
            )
        }

        // 5. System Settings including Code-Switched ("Open Settings rồi vào phần Wi-Fi", "open Wi-Fi settings")
        if (norm.contains("wi-fi") || norm.contains("wifi")) {
            if (norm.contains("setting") || norm.contains("cai dat") || norm.contains("open") ||
                norm.contains("mo ") || norm.contains("vao phan") || norm.contains("turn on") || norm.contains("turn off") ||
                norm.contains("bat ") || norm.contains("tat ")
            ) {
                return AnalyzedIntent(
                    category = IntentCategory.DEVICE_CONTROL,
                    confidence = 0.96f,
                    detectedLanguage = lang,
                    suggestedTools = listOf(
                        ToolCallRequest("open_system_settings", mapOf("section" to "wifi"), "Open Wi-Fi settings")
                    )
                )
            }
        }

        if (norm.contains("bluetooth") && (norm.contains("setting") || norm.contains("cai dat") || norm.contains("open") || norm.contains("mo ") || norm.contains("turn") || norm.contains("bat") || norm.contains("tat"))) {
            return AnalyzedIntent(
                category = IntentCategory.DEVICE_CONTROL,
                confidence = 0.95f,
                detectedLanguage = lang,
                suggestedTools = listOf(
                    ToolCallRequest("open_system_settings", mapOf("section" to "bluetooth"), "Open Bluetooth settings")
                )
            )
        }

        // 6. Flashlight & Volume & Brightness (VI + EN + Mixed)
        if (norm.contains("den pin") || norm.contains("flashlight") || norm.contains("torch")) {
            val turnOn = !(norm.contains("tat") || norm.contains("off") || norm.contains("disable"))
            return AnalyzedIntent(
                category = IntentCategory.DEVICE_CONTROL,
                confidence = 0.97f,
                detectedLanguage = lang,
                extractedSlots = mapOf("enabled" to turnOn.toString()),
                suggestedTools = listOf(
                    ToolCallRequest("toggle_flashlight", mapOf("enabled" to turnOn.toString()), if (turnOn) "Turn on flashlight" else "Turn off flashlight")
                )
            )
        }

        if (norm.contains("am luong") || norm.contains("volume") || norm.contains("to len") || norm.contains("nho xuong") || norm.contains("mute") || norm.contains("tat tieng")) {
            val percentMatch = Regex("(\\d{1,3})").find(norm)?.groupValues?.getOrNull(1)?.toIntOrNull()
            val targetPercent = when {
                percentMatch != null -> percentMatch.coerceIn(0, 100)
                norm.contains("tat tieng") || norm.contains("mute") -> 0
                norm.contains("giam") || norm.contains("nho") || norm.contains("down") || norm.contains("lower") -> 30
                else -> 75
            }
            return AnalyzedIntent(
                category = IntentCategory.DEVICE_CONTROL,
                confidence = 0.94f,
                detectedLanguage = lang,
                extractedSlots = mapOf("levelPercent" to targetPercent.toString()),
                suggestedTools = listOf(
                    ToolCallRequest("set_volume", mapOf("levelPercent" to targetPercent.toString()), "Set volume to $targetPercent%")
                )
            )
        }

        if (norm.contains("do sang") || norm.contains("cai dat man hinh") || norm.contains("brightness") || norm.contains("display settings")) {
            val percent = Regex("(\\d{1,3})").find(norm)?.groupValues?.getOrNull(1)
            return AnalyzedIntent(
                category = IntentCategory.DEVICE_CONTROL,
                confidence = 0.92f,
                detectedLanguage = lang,
                suggestedTools = listOf(
                    ToolCallRequest(
                        "adjust_brightness_or_settings",
                        buildMap { if (percent != null) put("levelPercent", percent) },
                        "Adjust brightness or open display settings"
                    )
                )
            )
        }

        // 7. System Information / Battery / Temperature (VI + EN + Mixed Code-Switching!)
        // Handles: "Kiểm tra battery temperature", "Can you check nhiệt độ điện thoại của tôi?", "how much battery do I have left?"
        if (norm.contains("battery") || norm.contains("nhiet do") || norm.contains("temperature") ||
            norm.contains("kiem tra pin") || norm.contains("pin con") || norm.contains("muc pin") ||
            norm.contains("trang thai he thong") || norm.contains("system status") ||
            norm.contains("kiem tra ram") || norm.contains("available ram") || norm.contains("storage left") ||
            (norm.contains("dung luong") && !norm.contains("xoa"))
        ) {
            // Make sure "weather temperature" goes to weather instead of phone battery/temperature
            if (!norm.contains("thoi tiet") && !norm.contains("weather") && !norm.contains("ngoai troi") && !norm.contains("outside")) {
                return AnalyzedIntent(
                    category = IntentCategory.SYSTEM_INFORMATION,
                    confidence = 0.96f,
                    detectedLanguage = lang,
                    suggestedTools = listOf(
                        ToolCallRequest("get_system_status", emptyMap(), "Retrieve real battery, thermal, RAM & storage telemetry")
                    )
                )
            }
        }

        // 8. Call & SMS (Sensitive - requires voice approval)
        if (norm.startsWith("goi cho ") || norm.startsWith("goi dien ") || norm.startsWith("call ") || norm.startsWith("dial ")) {
            val target = extractAfterKeyword(cleanedRaw, listOf("gọi cho ", "gọi điện cho ", "gọi điện ", "gọi ", "call ", "dial ")) ?: ""
            if (target.isBlank()) {
                return AnalyzedIntent(
                    category = IntentCategory.DEVICE_CONTROL,
                    confidence = 0.85f,
                    detectedLanguage = lang,
                    needsClarification = true,
                    clarificationQuestionVi = "Bạn muốn gọi cho liên hệ hoặc số điện thoại nào?",
                    clarificationQuestionEn = "Which contact or phone number would you like to call?"
                )
            }
            return AnalyzedIntent(
                category = IntentCategory.DEVICE_CONTROL,
                confidence = 0.93f,
                detectedLanguage = lang,
                extractedSlots = mapOf("recipient" to target),
                suggestedTools = listOf(
                    ToolCallRequest("dial_contact", mapOf("query" to target), "Open dialer for $target")
                )
            )
        }

        if (norm.startsWith("nhan tin ") || norm.startsWith("gui tin nhan") || norm.startsWith("soan tin nhan") ||
            norm.startsWith("send a message") || norm.startsWith("send message") || norm.startsWith("text ")
        ) {
            val target = extractAfterKeyword(
                cleanedRaw,
                listOf("nhắn tin cho ", "gửi tin nhắn cho ", "soạn tin nhắn cho ", "nhắn tin ", "send a message to ", "send message to ", "text ")
            ) ?: ""
            return AnalyzedIntent(
                category = IntentCategory.DEVICE_CONTROL,
                confidence = 0.91f,
                detectedLanguage = lang,
                extractedSlots = mapOf("recipient" to target),
                suggestedTools = listOf(
                    ToolCallRequest("compose_sms", mapOf("recipient" to target, "body" to ""), "Compose SMS message")
                )
            )
        }

        // 9. Alarms, Timers, Reminders (VI + EN)
        if (norm.contains("bao thuc") || norm.contains("dat gio") || norm.contains("set alarm") || norm.contains("set an alarm") || norm.contains("wake me up at")) {
            val timeMatch = Regex("(\\d{1,2})(?:\\s*[:hgiờ]+\\s*(\\d{1,2}))?").find(cleanedRaw)
            val hour = timeMatch?.groupValues?.getOrNull(1)?.toIntOrNull()?.coerceIn(0, 23) ?: 7
            val minute = timeMatch?.groupValues?.getOrNull(2)?.takeIf { it.isNotBlank() }?.toIntOrNull()?.coerceIn(0, 59) ?: 0
            return AnalyzedIntent(
                category = IntentCategory.REMINDER,
                confidence = 0.94f,
                detectedLanguage = lang,
                extractedSlots = mapOf("hour" to hour.toString(), "minute" to minute.toString()),
                suggestedTools = listOf(
                    ToolCallRequest(
                        "create_alarm",
                        mapOf("hour" to hour.toString(), "minute" to minute.toString(), "label" to "JARVIS Alarm"),
                        "Set alarm for %02d:%02d".format(hour, minute)
                    )
                )
            )
        }

        if (norm.contains("hen gio") || norm.contains("dem nguoc") || norm.contains("timer")) {
            val minutes = Regex("(\\d{1,4})\\s*(phut|min|minute|minutes)").find(norm)?.groupValues?.getOrNull(1)?.toIntOrNull()
            val seconds = Regex("(\\d{1,4})\\s*(giay|sec|second|seconds)").find(norm)?.groupValues?.getOrNull(1)?.toIntOrNull()
            val totalSec = when {
                minutes != null -> minutes * 60
                seconds != null -> seconds
                else -> (Regex("(\\d{1,3})").find(norm)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 5) * 60
            }
            return AnalyzedIntent(
                category = IntentCategory.REMINDER,
                confidence = 0.94f,
                detectedLanguage = lang,
                suggestedTools = listOf(
                    ToolCallRequest("create_timer", mapOf("seconds" to totalSec.toString(), "label" to "JARVIS Timer"), "Set timer for ${totalSec}s")
                )
            )
        }

        if (norm.startsWith("nhac toi") || norm.startsWith("tao nhac nho") || norm.contains("remind me")) {
            val title = extractAfterKeyword(cleanedRaw, listOf("nhắc tôi ", "tạo nhắc nhở ", "remind me to ", "remind me ")) ?: cleanedRaw
            return AnalyzedIntent(
                category = IntentCategory.REMINDER,
                confidence = 0.92f,
                detectedLanguage = lang,
                suggestedTools = listOf(
                    ToolCallRequest("create_reminder", mapOf("title" to title), "Create reminder: $title")
                )
            )
        }

        // 10. Camera Vision (Strictly gated by Voice Approval!)
        if (norm.contains("day la vat gi") || norm.contains("day la gi") || norm.contains("quet qr") ||
            norm.contains("quet ma") || norm.contains("nhan dien anh") || norm.contains("ocr") ||
            norm.contains("doc chu trong anh") || norm.contains("what is this object") ||
            norm.contains("what am i looking at") || norm.contains("scan qr") || norm.contains("open camera") ||
            norm.contains("activate camera") || norm.contains("use camera") || norm.contains("mo camera") || norm.contains("mo may anh")
        ) {
            val mode = when {
                norm.contains("qr") || norm.contains("quet ma") -> "qr"
                norm.contains("ocr") || norm.contains("doc chu") -> "ocr"
                else -> "object"
            }
            return AnalyzedIntent(
                category = IntentCategory.CAMERA_VISION,
                confidence = 0.95f,
                detectedLanguage = lang,
                extractedSlots = mapOf("visionMode" to mode),
                suggestedTools = listOf(
                    ToolCallRequest("open_camera_vision", mapOf("mode" to mode), "Access camera for $mode analysis")
                )
            )
        }

        // 11. Notifications (VI + EN)
        if (norm.contains("thong bao") || norm.contains("notifications") || norm.contains("read my messages")) {
            return AnalyzedIntent(
                category = IntentCategory.NOTIFICATION,
                confidence = 0.92f,
                detectedLanguage = lang,
                suggestedTools = listOf(
                    ToolCallRequest("read_notifications", mapOf("limit" to "5"), "Read recent notifications")
                )
            )
        }

        // 12. File Assistant & Notes
        if (norm.startsWith("tao ghi chu") || norm.startsWith("ghi chu:") || norm.startsWith("luu ghi chu") ||
            norm.startsWith("create a note") || norm.startsWith("create note") || norm.startsWith("take a note")
        ) {
            val content = extractAfterKeyword(
                cleanedRaw,
                listOf("tạo ghi chú ", "ghi chú: ", "lưu ghi chú ", "create a note ", "create note ", "take a note ")
            ) ?: ""
            return AnalyzedIntent(
                category = IntentCategory.FILE_OPERATION,
                confidence = 0.92f,
                detectedLanguage = lang,
                suggestedTools = listOf(
                    ToolCallRequest("create_note", mapOf("title" to "JARVIS Note", "content" to content), "Create note")
                )
            )
        }

        if (norm.startsWith("tim tep ") || norm.startsWith("tim file ") || norm.contains("liet ke tai lieu") ||
            norm.startsWith("find file ") || norm.startsWith("search files ")
        ) {
            val query = extractAfterKeyword(cleanedRaw, listOf("tìm tệp ", "tìm file ", "find file ", "search files ")) ?: ""
            return AnalyzedIntent(
                category = IntentCategory.FILE_OPERATION,
                confidence = 0.90f,
                detectedLanguage = lang,
                suggestedTools = listOf(
                    ToolCallRequest("search_media_files", mapOf("query" to query), "Search local files")
                )
            )
        }

        // 13. Weather & Web Search (VI + EN + YouTube conversational follow-up!)
        if (norm.contains("thoi tiet") || norm.contains("weather") || norm.contains("nhiet do ngoai troi")) {
            val city = extractAfterKeyword(
                cleanedRaw,
                listOf("thời tiết tại ", "thời tiết ở ", "thời tiết ", "weather in ", "weather for ", "weather ")
            )?.takeIf {
                val n = normalizeForMatch(it)
                n.isNotBlank() && !n.startsWith("hom nay") && !n.startsWith("today")
            } ?: "Hanoi"
            return AnalyzedIntent(
                category = IntentCategory.SEARCH,
                confidence = 0.95f,
                detectedLanguage = lang,
                extractedSlots = mapOf("location" to city),
                suggestedTools = listOf(
                    ToolCallRequest("get_weather", mapOf("location" to city), "Fetch live weather for $city")
                )
            )
        }

        val isYoutubeContext = lastActiveAppQuery?.lowercase(Locale.ROOT)?.contains("youtube") == true
        if (norm.startsWith("tim video ") || norm.startsWith("search youtube for ") ||
            (isYoutubeContext && (norm.startsWith("tim ") || norm.startsWith("tim kiem ") || norm.startsWith("search for ") || norm.startsWith("search ")))
        ) {
            val videoQuery = extractAfterKeyword(
                cleanedRaw,
                listOf("tìm video về ", "tìm video ", "tìm kiếm ", "tìm ", "search youtube for ", "search for ", "search ")
            ) ?: cleanedRaw
            return AnalyzedIntent(
                category = IntentCategory.SEARCH,
                confidence = 0.95f,
                detectedLanguage = lang,
                extractedSlots = mapOf("query" to videoQuery, "target" to "youtube"),
                suggestedTools = listOf(
                    ToolCallRequest("search_youtube", mapOf("query" to videoQuery), "Search YouTube for '$videoQuery'")
                )
            )
        }

        if (norm.startsWith("tim kiem ") || norm.startsWith("tra cuu ") ||
            norm.startsWith("search the internet for ") || norm.startsWith("search internet for ") ||
            norm.startsWith("search the web for ") || norm.startsWith("search for ") ||
            norm.startsWith("search ") || norm.startsWith("look up ") || norm.startsWith("google ")
        ) {
            val searchQuery = extractAfterKeyword(
                cleanedRaw,
                listOf(
                    "search the internet for ", "search internet for ", "search the web for ",
                    "search for ", "look up ", "tìm kiếm ", "tra cứu ", "search ", "google "
                )
            ) ?: cleanedRaw
            return AnalyzedIntent(
                category = IntentCategory.SEARCH,
                confidence = 0.94f,
                detectedLanguage = lang,
                extractedSlots = mapOf("query" to searchQuery),
                suggestedTools = listOf(
                    ToolCallRequest("search_web", mapOf("query" to searchQuery), "Search the web for: $searchQuery")
                )
            )
        }

        // 14. Open App / Settings ("Mở YouTube", "Open YouTube", "Open Settings")
        if (norm.startsWith("mo ") || norm.startsWith("open ") || norm.startsWith("khoi dong ") || norm.startsWith("launch ")) {
            val appQuery = extractAfterKeyword(
                cleanedRaw,
                listOf("mở ứng dụng ", "mở app ", "mở ", "open app ", "open ", "khởi động ", "launch ")
            ) ?: ""
            val normApp = normalizeForMatch(appQuery)
            if (normApp == "cai dat" || normApp == "settings" || normApp == "system settings") {
                return AnalyzedIntent(
                    category = IntentCategory.DEVICE_CONTROL,
                    confidence = 0.95f,
                    detectedLanguage = lang,
                    suggestedTools = listOf(
                        ToolCallRequest("open_system_settings", mapOf("section" to "main"), "Open Android Settings")
                    )
                )
            }
            if (appQuery.isNotBlank()) {
                return AnalyzedIntent(
                    category = IntentCategory.OPEN_APP,
                    confidence = 0.95f,
                    detectedLanguage = lang,
                    extractedSlots = mapOf("appName" to appQuery),
                    suggestedTools = listOf(
                        ToolCallRequest("open_app", mapOf("query" to appQuery), "Open $appQuery")
                    )
                )
            }
        }

        // 15. Memory command ("Hãy nhớ rằng..." / "Remember that...")
        if (norm.startsWith("hay nho ") || norm.startsWith("ghi nho ") || norm.startsWith("remember that ") || norm.startsWith("remember ")) {
            val fact = extractAfterKeyword(cleanedRaw, listOf("hãy nhớ rằng ", "hãy nhớ ", "ghi nhớ ", "remember that ", "remember ")) ?: cleanedRaw
            return AnalyzedIntent(
                category = IntentCategory.CHAT,
                confidence = 0.93f,
                detectedLanguage = lang,
                extractedSlots = mapOf("memoryFact" to fact),
                suggestedTools = listOf(
                    ToolCallRequest("save_memory", mapOf("category" to "USER_FACT", "content" to fact), "Save to long-term memory")
                )
            )
        }

        // Default: Bilingual Conversational Reasoning / Q&A
        return AnalyzedIntent(
            category = IntentCategory.CHAT,
            confidence = 0.84f,
            detectedLanguage = lang
        )
    }

    private fun detectHudModeSwitch(norm: String): String? {
        val mentions2D = norm.contains("2d") || norm.contains("hai d") || norm.contains("giao dien phang") || norm.contains("flat interface") || norm.contains("flat mode")
        val mentions3D = norm.contains("3d") || norm.contains("ba d") || norm.contains("holographic") || norm.contains("hologram")
        val hasSwitchVerb = norm.contains("chuyen") || norm.contains("bat") || norm.contains("quay lai") ||
            norm.contains("switch") || norm.contains("enable") || norm.contains("return") ||
            norm.contains("turn on") || norm.contains("activate") || norm.contains("che do") || norm.contains("mode")

        if (!hasSwitchVerb) return null
        return when {
            mentions3D && !norm.contains("tat 3d") && !norm.contains("disable 3d") -> "3D"
            mentions2D -> "2D"
            else -> null
        }
    }

    private fun detectSearchResultIndex(
        norm: String,
        hasPreviousSearchResults: Boolean,
        lastIntent: IntentCategory?
    ): Int? {
        val asksFirst = norm.contains("open the first result") || norm.contains("open first result") ||
            norm.contains("mo ket qua dau tien") || norm.contains("mo trang dau tien") ||
            norm == "first result" || norm == "ket qua dau tien"
        val asksSecond = norm.contains("open the second result") || norm.contains("mo ket qua thu hai")
        val asksThird = norm.contains("open the third result") || norm.contains("mo ket qua thu ba")

        if (!asksFirst && !asksSecond && !asksThird) return null
        if (!hasPreviousSearchResults && lastIntent != IntentCategory.SEARCH) return 1
        return when {
            asksSecond -> 2
            asksThird -> 3
            else -> 1
        }
    }

    private fun stripWakePrefix(text: String, assistantName: String): String {
        val prefixes = listOf(
            "hey $assistantName",
            "hi $assistantName",
            "ok $assistantName",
            assistantName,
            "hey jarvis",
            "jarvis"
        )
        var result = text
        for (prefix in prefixes) {
            if (result.lowercase(Locale.ROOT).startsWith(prefix.lowercase(Locale.ROOT))) {
                result = result.substring(prefix.length).trimStart(',', '.', '!', ':', ' ')
                break
            }
        }
        return result
    }

    private fun extractAfterKeyword(raw: String, keywords: List<String>): String? {
        val lowerRaw = raw.lowercase(Locale.ROOT)
        val normRaw = normalizeForMatch(raw)
        for (kw in keywords) {
            val idx = lowerRaw.indexOf(kw.lowercase(Locale.ROOT))
            if (idx >= 0) {
                return raw.substring(idx + kw.length).trim().trim('.', '!', '?')
            }
            val normKw = normalizeForMatch(kw)
            val normIdx = normRaw.indexOf(normKw)
            if (normIdx >= 0 && normIdx + normKw.length <= raw.length) {
                val approx = raw.drop(normIdx + normKw.length).trim().trim('.', '!', '?')
                if (approx.isNotBlank()) return approx
            }
        }
        return null
    }
}
