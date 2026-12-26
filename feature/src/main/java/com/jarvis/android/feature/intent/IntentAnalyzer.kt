package com.jarvis.android.feature.intent

import com.jarvis.android.core.model.IntentCategory
import com.jarvis.android.core.model.ToolCallRequest
import java.text.Normalizer
import java.util.Locale

data class AnalyzedIntent(
    val category: IntentCategory,
    val confidence: Float,
    val suggestedTools: List<ToolCallRequest> = emptyList(),
    val extractedSlots: Map<String, String> = emptyMap(),
    val needsClarification: Boolean = false,
    val clarificationQuestionVi: String? = null
)

/**
 * Bilingual (Vietnamese & English) deterministic NLU & Intent Recognition engine.
 * Works 100% offline in <2ms and understands conversational follow-up context
 * (e.g. "Mở YouTube" -> followed by "Tìm video về AI").
 */
class IntentAnalyzer {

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
        lastIntent: IntentCategory? = null
    ): AnalyzedIntent {
        val cleanedRaw = stripWakePrefix(rawQuery.trim(), assistantName)
        val norm = normalizeForMatch(cleanedRaw)

        if (norm.isBlank()) {
            return AnalyzedIntent(
                category = IntentCategory.CHAT,
                confidence = 0.3f,
                needsClarification = true,
                clarificationQuestionVi = "Tôi chưa nghe rõ yêu cầu. Bạn cần tôi hỗ trợ việc gì?"
            )
        }

        // 1. Gaming / Automation Scenarios ("chuẩn bị cho tôi chơi Delta Force", "bật chế độ chơi game/ngủ/làm việc")
        if (norm.contains("chuan bi") && (norm.contains("choi") || norm.contains("game")) ||
            norm.contains("che do choi game") || norm.contains("gaming mode")
        ) {
            val gameTarget = extractAfterKeyword(cleanedRaw, listOf("chơi ", "game ")) ?: "Delta Force"
            return AnalyzedIntent(
                category = IntentCategory.AUTOMATION,
                confidence = 0.96f,
                extractedSlots = mapOf("scenario" to "gaming", "gameName" to gameTarget),
                suggestedTools = listOf(
                    ToolCallRequest("get_system_status", emptyMap(), "Kiểm tra pin, RAM, bộ nhớ và nhiệt độ"),
                    ToolCallRequest("open_dnd_or_toggle", mapOf("enabled" to "true"), "Bật Không làm phiền nếu đã cấp quyền"),
                    ToolCallRequest("open_app", mapOf("query" to gameTarget), "Mở game $gameTarget")
                )
            )
        }

        if (norm.contains("che do ngu") || norm.contains("di ngu") || norm.contains("sleep mode")) {
            return AnalyzedIntent(
                category = IntentCategory.AUTOMATION,
                confidence = 0.94f,
                extractedSlots = mapOf("scenario" to "sleep"),
                suggestedTools = listOf(
                    ToolCallRequest("open_dnd_or_toggle", mapOf("enabled" to "true"), "Bật chế độ Không làm phiền"),
                    ToolCallRequest("set_volume", mapOf("levelPercent" to "15", "stream" to "music"), "Giảm âm lượng phương tiện"),
                    ToolCallRequest("create_alarm", mapOf("hour" to "6", "minute" to "30", "label" to "Thức dậy cùng JARVIS"), "Đặt báo thức sáng")
                )
            )
        }

        if (norm.contains("che do lam viec") || norm.contains("work mode") || norm.contains("tap trung lam viec")) {
            return AnalyzedIntent(
                category = IntentCategory.AUTOMATION,
                confidence = 0.93f,
                extractedSlots = mapOf("scenario" to "work"),
                suggestedTools = listOf(
                    ToolCallRequest("open_dnd_or_toggle", mapOf("enabled" to "true"), "Kích hoạt tập trung / Không làm phiền"),
                    ToolCallRequest("get_system_status", emptyMap(), "Kiểm tra trạng thái hệ thống & kết nối")
                )
            )
        }

        // 2. Flashlight & Volume & Settings (Device Control)
        if (norm.contains("den pin") || norm.contains("flashlight") || norm.contains("torch")) {
            val turnOn = !(norm.contains("tat") || norm.contains("off") || norm.contains("disable"))
            return AnalyzedIntent(
                category = IntentCategory.DEVICE_CONTROL,
                confidence = 0.97f,
                extractedSlots = mapOf("enabled" to turnOn.toString()),
                suggestedTools = listOf(
                    ToolCallRequest("toggle_flashlight", mapOf("enabled" to turnOn.toString()), if (turnOn) "Bật đèn pin" else "Tắt đèn pin")
                )
            )
        }

        if (norm.contains("am luong") || norm.contains("volume") || norm.contains("to len") || norm.contains("nho xuong")) {
            val percentMatch = Regex("(\\d{1,3})").find(norm)?.groupValues?.getOrNull(1)?.toIntOrNull()
            val targetPercent = when {
                percentMatch != null -> percentMatch.coerceIn(0, 100)
                norm.contains("tat tieng") || norm.contains("mute") -> 0
                norm.contains("iam") || norm.contains("giam") || norm.contains("nho") || norm.contains("down") -> 30
                else -> 75
            }
            return AnalyzedIntent(
                category = IntentCategory.DEVICE_CONTROL,
                confidence = 0.93f,
                extractedSlots = mapOf("levelPercent" to targetPercent.toString()),
                suggestedTools = listOf(
                    ToolCallRequest("set_volume", mapOf("levelPercent" to targetPercent.toString()), "Điều chỉnh âm lượng $targetPercent%")
                )
            )
        }

        if (norm.contains("cai dat wifi") || norm.contains("mo wifi") || norm.contains("tat wifi") || norm.contains("wifi settings")) {
            return AnalyzedIntent(
                category = IntentCategory.DEVICE_CONTROL,
                confidence = 0.95f,
                suggestedTools = listOf(
                    ToolCallRequest("open_system_settings", mapOf("section" to "wifi"), "Mở cài đặt Wi-Fi hệ thống")
                )
            )
        }

        if (norm.contains("bluetooth")) {
            return AnalyzedIntent(
                category = IntentCategory.DEVICE_CONTROL,
                confidence = 0.95f,
                suggestedTools = listOf(
                    ToolCallRequest("open_system_settings", mapOf("section" to "bluetooth"), "Mở cài đặt Bluetooth hệ thống")
                )
            )
        }

        if (norm.contains("do sang") || norm.contains("cai dat man hinh") || norm.contains("brightness") || norm.contains("display settings")) {
            val percent = Regex("(\\d{1,3})").find(norm)?.groupValues?.getOrNull(1)
            return AnalyzedIntent(
                category = IntentCategory.DEVICE_CONTROL,
                confidence = 0.91f,
                suggestedTools = listOf(
                    ToolCallRequest(
                        "adjust_brightness_or_settings",
                        buildMap { if (percent != null) put("levelPercent", percent) },
                        "Điều chỉnh độ sáng hoặc mở cài đặt màn hình"
                    )
                )
            )
        }

        // 3. Call & SMS (Sensitive Device Control - always requires confirmation)
        if (norm.startsWith("goi cho ") || norm.startsWith("goi dien ") || norm.startsWith("call ")) {
            val target = extractAfterKeyword(cleanedRaw, listOf("gọi cho ", "gọi điện cho ", "gọi điện ", "gọi ", "call ")) ?: ""
            if (target.isBlank()) {
                return AnalyzedIntent(
                    category = IntentCategory.DEVICE_CONTROL,
                    confidence = 0.85f,
                    needsClarification = true,
                    clarificationQuestionVi = "Bạn muốn gọi cho liên hệ hoặc số điện thoại nào?"
                )
            }
            return AnalyzedIntent(
                category = IntentCategory.DEVICE_CONTROL,
                confidence = 0.92f,
                extractedSlots = mapOf("recipient" to target),
                suggestedTools = listOf(
                    ToolCallRequest("dial_contact", mapOf("query" to target), "Mở trình quay số tới $target")
                )
            )
        }

        if (norm.startsWith("nhan tin ") || norm.startsWith("gui tin nhan") || norm.startsWith("soan tin nhan")) {
            val target = extractAfterKeyword(cleanedRaw, listOf("nhắn tin cho ", "gửi tin nhắn cho ", "soạn tin nhắn cho ", "nhắn tin ")) ?: ""
            return AnalyzedIntent(
                category = IntentCategory.DEVICE_CONTROL,
                confidence = 0.90f,
                extractedSlots = mapOf("recipient" to target),
                suggestedTools = listOf(
                    ToolCallRequest("compose_sms", mapOf("recipient" to target, "body" to ""), "Mở giao diện soạn tin nhắn")
                )
            )
        }

        // 4. Alarms, Timers, Reminders
        if (norm.contains("bao thuc") || norm.contains("dat gio") || norm.contains("set alarm")) {
            val timeMatch = Regex("(\\d{1,2})(?:\\s*[:hgiờ]+\\s*(\\d{1,2}))?").find(cleanedRaw)
            val hour = timeMatch?.groupValues?.getOrNull(1)?.toIntOrNull()?.coerceIn(0, 23) ?: 7
            val minute = timeMatch?.groupValues?.getOrNull(2)?.takeIf { it.isNotBlank() }?.toIntOrNull()?.coerceIn(0, 59) ?: 0
            return AnalyzedIntent(
                category = IntentCategory.REMINDER,
                confidence = 0.94f,
                extractedSlots = mapOf("hour" to hour.toString(), "minute" to minute.toString()),
                suggestedTools = listOf(
                    ToolCallRequest(
                        "create_alarm",
                        mapOf("hour" to hour.toString(), "minute" to minute.toString(), "label" to "Báo thức JARVIS"),
                        "Tạo báo thức lúc %02d:%02d".format(hour, minute)
                    )
                )
            )
        }

        if (norm.contains("hen gio") || norm.contains("dem nguoc") || norm.contains("timer")) {
            val minutes = Regex("(\\d{1,4})\\s*(phut|min)").find(norm)?.groupValues?.getOrNull(1)?.toIntOrNull()
            val seconds = Regex("(\\d{1,4})\\s*(giay|sec)").find(norm)?.groupValues?.getOrNull(1)?.toIntOrNull()
            val totalSec = when {
                minutes != null -> minutes * 60
                seconds != null -> seconds
                else -> (Regex("(\\d{1,3})").find(norm)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 5) * 60
            }
            return AnalyzedIntent(
                category = IntentCategory.REMINDER,
                confidence = 0.94f,
                suggestedTools = listOf(
                    ToolCallRequest("create_timer", mapOf("seconds" to totalSec.toString(), "label" to "Hẹn giờ JARVIS"), "Đặt hẹn giờ ${totalSec}s")
                )
            )
        }

        if (norm.startsWith("nhac toi") || norm.startsWith("tao nhac nho") || norm.contains("remind me")) {
            val title = extractAfterKeyword(cleanedRaw, listOf("nhắc tôi ", "tạo nhắc nhở ", "remind me to ", "remind me ")) ?: cleanedRaw
            return AnalyzedIntent(
                category = IntentCategory.REMINDER,
                confidence = 0.91f,
                suggestedTools = listOf(
                    ToolCallRequest("create_reminder", mapOf("title" to title), "Lưu nhắc nhở: $title")
                )
            )
        }

        // 5. Camera Vision
        if (norm.contains("day la vat gi") || norm.contains("day la gi") || norm.contains("quet qr") ||
            norm.contains("quet ma") || norm.contains("nhan dien anh") || norm.contains("ocr") ||
            norm.contains("doc chu trong anh")
        ) {
            val mode = when {
                norm.contains("qr") || norm.contains("quet ma") -> "qr"
                norm.contains("ocr") || norm.contains("doc chu") -> "ocr"
                else -> "object"
            }
            return AnalyzedIntent(
                category = IntentCategory.CAMERA_VISION,
                confidence = 0.94f,
                extractedSlots = mapOf("visionMode" to mode),
                suggestedTools = listOf(
                    ToolCallRequest("open_camera_vision", mapOf("mode" to mode), "Mở mô-đun Thị giác Camera ($mode)")
                )
            )
        }

        // 6. Notifications
        if (norm.contains("thong bao") || norm.contains("notifications")) {
            return AnalyzedIntent(
                category = IntentCategory.NOTIFICATION,
                confidence = 0.92f,
                suggestedTools = listOf(
                    ToolCallRequest("read_notifications", mapOf("limit" to "5"), "Đọc và tóm tắt thông báo gần nhất")
                )
            )
        }

        // 7. System Information
        if (norm.contains("kiem tra pin") || norm.contains("pin con bao nhieu") || norm.contains("trang thai he thong") ||
            norm.contains("kiem tra ram") || norm.contains("dung luong") || norm.contains("nhiet do may") ||
            norm.contains("system status") || norm.contains("battery")
        ) {
            return AnalyzedIntent(
                category = IntentCategory.SYSTEM_INFORMATION,
                confidence = 0.95f,
                suggestedTools = listOf(
                    ToolCallRequest("get_system_status", emptyMap(), "Thu thập thông số pin, RAM, bộ nhớ và kết nối")
                )
            )
        }

        // 8. File Assistant & Notes
        if (norm.startsWith("tao ghi chu") || norm.startsWith("ghi chu:") || norm.startsWith("luu ghi chu")) {
            val content = extractAfterKeyword(cleanedRaw, listOf("tạo ghi chú ", "ghi chú: ", "lưu ghi chú ")) ?: ""
            return AnalyzedIntent(
                category = IntentCategory.FILE_OPERATION,
                confidence = 0.92f,
                suggestedTools = listOf(
                    ToolCallRequest("create_note", mapOf("title" to "Ghi chú JARVIS", "content" to content), "Tạo tệp ghi chú mới")
                )
            )
        }

        if (norm.startsWith("tim tep ") || norm.startsWith("tim file ") || norm.contains("liet ke tai lieu")) {
            val query = extractAfterKeyword(cleanedRaw, listOf("tìm tệp ", "tìm file ")) ?: ""
            return AnalyzedIntent(
                category = IntentCategory.FILE_OPERATION,
                confidence = 0.90f,
                suggestedTools = listOf(
                    ToolCallRequest("search_media_files", mapOf("query" to query), "Tìm kiếm tệp trên thiết bị")
                )
            )
        }

        // 9. Weather & Web Search (including conversational follow-up after "Mở YouTube"!)
        if (norm.contains("thoi tiet") || norm.contains("weather") || norm.contains("nhiet do ngoai troi")) {
            val city = extractAfterKeyword(cleanedRaw, listOf("thời tiết tại ", "thời tiết ở ", "thời tiết ", "weather in ", "weather "))
                ?.takeIf { it.isNotBlank() && !normalizeForMatch(it).startsWith("hom nay") }
                ?: "Ha Noi"
            return AnalyzedIntent(
                category = IntentCategory.SEARCH,
                confidence = 0.95f,
                extractedSlots = mapOf("location" to city),
                suggestedTools = listOf(
                    ToolCallRequest("get_weather", mapOf("location" to city), "Xem thời tiết thực tế tại $city")
                )
            )
        }

        if (norm.startsWith("tim video ") || (lastActiveAppQuery?.lowercase(Locale.ROOT)?.contains("youtube") == true &&
                    (norm.startsWith("tim ") || norm.startsWith("tim kiem ") || norm.startsWith("search ")))
        ) {
            val videoQuery = extractAfterKeyword(cleanedRaw, listOf("tìm video về ", "tìm video ", "tìm kiếm ", "tìm ", "search ")) ?: cleanedRaw
            return AnalyzedIntent(
                category = IntentCategory.SEARCH,
                confidence = 0.95f,
                extractedSlots = mapOf("query" to videoQuery, "target" to "youtube"),
                suggestedTools = listOf(
                    ToolCallRequest("search_youtube", mapOf("query" to videoQuery), "Tìm kiếm video '$videoQuery' trên YouTube")
                )
            )
        }

        if (norm.startsWith("tim kiem ") || norm.startsWith("tra cuu ") || norm.startsWith("search ") || norm.startsWith("google ")) {
            val searchQuery = extractAfterKeyword(cleanedRaw, listOf("tìm kiếm ", "tra cứu ", "search ", "google ")) ?: cleanedRaw
            return AnalyzedIntent(
                category = IntentCategory.SEARCH,
                confidence = 0.92f,
                extractedSlots = mapOf("query" to searchQuery),
                suggestedTools = listOf(
                    ToolCallRequest("search_web", mapOf("query" to searchQuery), "Tìm kiếm thông tin web: $searchQuery")
                )
            )
        }

        // 10. Open App ("Mở YouTube", "Mở Zalo", "Mở Chrome", "Mở Delta Force")
        if (norm.startsWith("mo ") || norm.startsWith("open ") || norm.startsWith("khoi dong ")) {
            val appQuery = extractAfterKeyword(cleanedRaw, listOf("mở ứng dụng ", "mở app ", "mở ", "open app ", "open ", "khởi động ")) ?: ""
            if (appQuery.equals("camera", ignoreCase = true) || normalizeForMatch(appQuery) == "may anh") {
                return AnalyzedIntent(
                    category = IntentCategory.DEVICE_CONTROL,
                    confidence = 0.95f,
                    suggestedTools = listOf(
                        ToolCallRequest("open_system_camera", emptyMap(), "Mở máy ảnh")
                    )
                )
            }
            if (normalizeForMatch(appQuery) == "cai dat" || appQuery.equals("settings", ignoreCase = true)) {
                return AnalyzedIntent(
                    category = IntentCategory.DEVICE_CONTROL,
                    confidence = 0.95f,
                    suggestedTools = listOf(
                        ToolCallRequest("open_system_settings", mapOf("section" to "main"), "Mở Cài đặt Android")
                    )
                )
            }
            if (appQuery.isNotBlank()) {
                return AnalyzedIntent(
                    category = IntentCategory.OPEN_APP,
                    confidence = 0.95f,
                    extractedSlots = mapOf("appName" to appQuery),
                    suggestedTools = listOf(
                        ToolCallRequest("open_app", mapOf("query" to appQuery), "Mở ứng dụng $appQuery")
                    )
                )
            }
        }

        // 11. Memory command ("Hãy nhớ rằng...")
        if (norm.startsWith("hay nho ") || norm.startsWith("ghi nho ") || norm.startsWith("remember that ")) {
            val fact = extractAfterKeyword(cleanedRaw, listOf("hãy nhớ rằng ", "hãy nhớ ", "ghi nhớ ", "remember that ")) ?: cleanedRaw
            return AnalyzedIntent(
                category = IntentCategory.CHAT,
                confidence = 0.93f,
                extractedSlots = mapOf("memoryFact" to fact),
                suggestedTools = listOf(
                    ToolCallRequest("save_memory", mapOf("category" to "USER_FACT", "content" to fact), "Lưu vào bộ nhớ dài hạn")
                )
            )
        }

        // Default: Conversational Chat / General Reasoning
        return AnalyzedIntent(
            category = IntentCategory.CHAT,
            confidence = 0.80f
        )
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
                // Fallback slice when accents were stripped
                val approx = raw.drop(normIdx + normKw.length).trim().trim('.', '!', '?')
                if (approx.isNotBlank()) return approx
            }
        }
        return null
    }
}
