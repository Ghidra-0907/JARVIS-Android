package com.jarvis.android.feature.voice

import com.jarvis.android.core.model.JarvisLanguage
import java.util.Locale

data class LanguageDetectionResult(
    val responseLanguage: JarvisLanguage,
    val isCodeSwitched: Boolean,
    val vietnameseScore: Int,
    val englishScore: Int,
    val explicitLanguageChange: JarvisLanguage? = null
)

/**
 * Deterministic, zero-latency Bilingual Language Detector & Conversational Language Policy Manager.
 *
 * Rules enforced:
 * 1. Vietnamese utterance -> respond in Vietnamese.
 * 2. English utterance -> respond in English.
 * 3. Mixed utterance -> determine primary matrix language; NEVER switch to English merely because
 *    a Vietnamese sentence contains 1-2 English technical terms (e.g. "Artificial Intelligence", "YouTube", "battery").
 * 4. Explicit language switch requests ("speak English", "nói tiếng Việt") override and persist in session state.
 * 5. Maintains conversational consistency across short/ambiguous follow-ups ("OK", "3D").
 */
class BilingualLanguageManager {

    private var activeSessionLanguage: JarvisLanguage = JarvisLanguage.VI

    fun currentLanguage(): JarvisLanguage = activeSessionLanguage

    fun seedDefaultLanguage(code: String) {
        activeSessionLanguage = if (code.lowercase(Locale.ROOT).startsWith("en")) {
            JarvisLanguage.EN
        } else {
            JarvisLanguage.VI
        }
    }

    fun detectAndResolve(
        utterance: String,
        fallbackLanguage: JarvisLanguage = activeSessionLanguage
    ): LanguageDetectionResult {
        val trimmed = utterance.trim()
        if (trimmed.isBlank()) {
            return LanguageDetectionResult(fallbackLanguage, false, 0, 0)
        }

        val lower = trimmed.lowercase(Locale.ROOT)

        // 1. Check explicit language switch / translation requests first
        detectExplicitLanguageRequest(lower)?.let { requested ->
            activeSessionLanguage = requested
            return LanguageDetectionResult(
                responseLanguage = requested,
                isCodeSwitched = false,
                vietnameseScore = if (requested == JarvisLanguage.VI) 10 else 0,
                englishScore = if (requested == JarvisLanguage.EN) 10 else 0,
                explicitLanguageChange = requested
            )
        }

        // 2. Score Vietnamese vs English grammatical & lexical markers
        val hasViDiacritics = VIETNAMESE_DIACRITIC_REGEX.containsMatchIn(lower)
        val tokens = lower
            .replace(Regex("[^\\p{L}\\p{N}'-]+"), " ")
            .trim()
            .split(Regex("\\s+"))
            .filter { it.isNotBlank() && it !in NEUTRAL_PROPER_NOUNS }

        var viScore = if (hasViDiacritics) 3 else 0
        var enScore = 0
        var viWordHits = 0
        var enWordHits = 0

        for (token in tokens) {
            when {
                token in CORE_VIETNAMESE_WORDS -> {
                    viScore += 3
                    viWordHits++
                }
                VIETNAMESE_DIACRITIC_REGEX.containsMatchIn(token) -> {
                    viScore += 3
                    viWordHits++
                }
                token in CORE_ENGLISH_GRAMMAR_WORDS -> {
                    enScore += 3
                    enWordHits++
                }
                token in COMMON_ENGLISH_COMMAND_WORDS -> {
                    // Technical / command nouns ("battery", "settings", "camera") carry lighter grammatical weight
                    // than core grammar words ("can", "you", "what", "how", "switch", "please", "the")
                    enScore += 2
                    enWordHits++
                }
            }
        }

        // Bigram boost for unmistakable Vietnamese unaccented phrases
        for (phrase in UNACCENTED_VI_BIGRAMS) {
            if (lower.contains(phrase)) {
                viScore += 4
                viWordHits++
            }
        }

        // Bigram boost for unmistakable English matrix clauses
        for (phrase in ENGLISH_MATRIX_PREFIXES) {
            if (lower.startsWith(phrase) || lower.contains(" $phrase")) {
                enScore += 4
                enWordHits++
            }
        }

        val isMixed = viWordHits > 0 && enWordHits > 0

        // Rule: Do NOT switch to English just because a Vietnamese sentence includes an English technical term
        // e.g. "Giải thích cho tôi về Artificial Intelligence" or "Kiểm tra battery temperature"
        val resolved = when {
            viScore == 0 && enScore == 0 -> fallbackLanguage
            viWordHits >= 2 && lower.firstWord() in CORE_VIETNAMESE_STARTERS && enScore <= viScore + 2 -> JarvisLanguage.VI
            enWordHits >= 2 && lower.firstWord() in CORE_ENGLISH_STARTERS && viScore <= enScore -> JarvisLanguage.EN
            viScore > enScore -> JarvisLanguage.VI
            enScore > viScore -> JarvisLanguage.EN
            hasViDiacritics -> JarvisLanguage.VI
            else -> fallbackLanguage
        }

        activeSessionLanguage = resolved
        return LanguageDetectionResult(
            responseLanguage = resolved,
            isCodeSwitched = isMixed,
            vietnameseScore = viScore,
            englishScore = enScore
        )
    }

    private fun detectExplicitLanguageRequest(lower: String): JarvisLanguage? {
        return when {
            lower.contains("speak english") ||
                lower.contains("in english please") ||
                lower.contains("respond in english") ||
                lower.contains("switch to english") ||
                lower.contains("nói tiếng anh") ||
                lower.contains("noi tieng anh") ||
                lower.contains("trả lời bằng tiếng anh") ||
                lower.contains("tra loi bang tieng anh") ||
                lower.contains("chuyển sang tiếng anh") ||
                lower.contains("dịch sang tiếng anh") ||
                lower.contains("translate to english") ||
                lower.contains("translate into english") -> JarvisLanguage.EN

            lower.contains("speak vietnamese") ||
                lower.contains("respond in vietnamese") ||
                lower.contains("switch to vietnamese") ||
                lower.contains("nói tiếng việt") ||
                lower.contains("noi tieng viet") ||
                lower.contains("trả lời bằng tiếng việt") ||
                lower.contains("tra loi bang tieng viet") ||
                lower.contains("chuyển sang tiếng việt") ||
                lower.contains("dịch sang tiếng việt") ||
                lower.contains("translate to vietnamese") -> JarvisLanguage.VI

            else -> null
        }
    }

    private fun String.firstWord(): String {
        val stripped = this.removePrefix("hey jarvis").removePrefix("jarvis").trimStart(',', ' ', '.')
        return stripped.substringBefore(' ')
    }

    companion object {
        private val VIETNAMESE_DIACRITIC_REGEX = Regex("[àáạảãâầấậẩẫăằắặẳẵèéẹẻẽêềếệểễìíịỉĩòóọỏõôồốộổỗơờớợởỡùúụủũưừứựửữỳýỵỷỹđ]")

        private val NEUTRAL_PROPER_NOUNS = setOf(
            "jarvis", "hey", "ok", "okay", "youtube", "zalo", "chrome", "facebook",
            "tiktok", "spotify", "telegram", "gmail", "google", "android", "xiaomi",
            "hyperos", "snapdragon", "wifi", "wi-fi", "bluetooth", "2d", "3d", "hud",
            "ai", "ram", "cpu", "gpu", "pdf", "qr", "ocr", "sms", "otp"
        )

        private val CORE_VIETNAMESE_STARTERS = setOf(
            "mở", "mo", "bật", "bat", "tắt", "tat", "chuyển", "chuyen", "kiểm", "kiem",
            "giải", "giai", "hãy", "hay", "cho", "tìm", "tim", "đặt", "dat", "hẹn", "hen",
            "gọi", "goi", "nhắn", "nhan", "đọc", "doc", "xóa", "xoa", "dừng", "dung",
            "quay", "thời", "thoi", "pin", "nhiệt", "nhiet", "đây", "day", "tôi", "toi"
        )

        private val CORE_ENGLISH_STARTERS = setOf(
            "open", "switch", "enable", "turn", "return", "can", "could", "would",
            "what", "what's", "how", "why", "where", "when", "who", "search", "find",
            "check", "set", "create", "call", "send", "read", "stop", "cancel", "yes",
            "no", "allow", "deny", "please", "tell", "explain", "activate"
        )

        private val CORE_VIETNAMESE_WORDS = setOf(
            "mở", "bật", "tắt", "chuyển", "sang", "chế", "độ", "giao", "diện", "phẳng",
            "quay", "lại", "kiểm", "tra", "nhiệt", "điện", "thoại", "của", "tôi", "bạn",
            "rồi", "vào", "phần", "cài", "đặt", "giải", "thích", "cho", "về", "hoạt",
            "động", "như", "thế", "nào", "là", "gì", "đang", "còn", "bao", "nhiêu",
            "đèn", "âm", "lượng", "báo", "thức", "hẹn", "giờ", "thời", "tiết", "hôm",
            "nay", "đồng", "ý", "phép", "được", "không", "từ", "chối", "hủy", "dừng",
            "kết", "quả", "đầu", "tiên", "tìm", "kiếm", "thông", "báo", "máy", "ảnh"
        )

        private val CORE_ENGLISH_GRAMMAR_WORDS = setOf(
            "the", "is", "are", "was", "were", "what", "what's", "how", "much", "many",
            "can", "could", "would", "should", "you", "your", "my", "me", "have", "has",
            "left", "do", "does", "please", "switch", "enable", "disable", "return",
            "turn", "into", "from", "with", "for", "about", "latest", "everything",
            "first", "result", "yes", "allow", "sure", "approved", "deny", "cancel",
            "certainly", "explain", "artificial", "intelligence", "technology"
        )

        private val COMMON_ENGLISH_COMMAND_WORDS = setOf(
            "open", "mode", "interface", "holographic", "battery", "temperature",
            "settings", "search", "internet", "news", "camera", "flashlight", "volume",
            "alarm", "timer", "weather", "stop", "check", "phone"
        )

        private val UNACCENTED_VI_BIGRAMS = listOf(
            "chuyen sang", "che do", "giao dien", "kiem tra", "nhiet do",
            "dien thoai", "cua toi", "cai dat", "giai thich", "nhu the nao",
            "bao nhieu", "dong y", "cho phep", "khong dong y", "tu choi",
            "dung lai", "den pin", "am luong", "thoi tiet", "ket qua dau tien"
        )

        private val ENGLISH_MATRIX_PREFIXES = listOf(
            "can you", "could you", "what is", "how much", "how do", "switch to",
            "enable holographic", "return to", "open the", "search for", "search the",
            "stop everything", "turn on", "turn off", "how many"
        )
    }
}
