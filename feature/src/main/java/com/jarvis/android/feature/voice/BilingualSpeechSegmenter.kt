package com.jarvis.android.feature.voice

import com.jarvis.android.core.model.JarvisLanguage
import java.util.Locale

data class SpeechSegment(
    val language: JarvisLanguage,
    val text: String
)

/**
 * Splits mixed Vietnamese-English sentences into natural language-specific voice segments
 * and normalizes technical acronyms/proper nouns via a built-in Pronunciation Dictionary
 * so English phrases inside Vietnamese speech are never mangled as Vietnamese phonetics.
 */
object BilingualSpeechSegmenter {

    private val viDiacriticRegex = Regex("[àáạảãâầấậẩẫăằắặẳẵèéẹẻẽêềếệểễìíịỉĩòóọỏõôồốộổỗơờớợởỡùúụủũưừứựửữỳýỵỷỹđÀÁẠẢÃÂẦẤẬẨẪĂẰẮẶẲẴÈÉẸẺẼÊỀẾỆỂỄÌÍỊỈĨÒÓỌỎÕÔỒỐỘỔỖƠỜỚỢỞỠÙÚỤỦŨƯỪỨỰỬỮỲÝỴỶỸĐ]")

    private val knownEnglishTechnicalWords = setOf(
        "artificial", "intelligence", "machine", "learning", "deep", "neural", "network",
        "holographic", "hologram", "interface", "mode", "performance", "high", "quality",
        "snapdragon", "elite", "global", "android", "youtube", "chrome", "settings",
        "bluetooth", "battery", "temperature", "flashlight", "assistant", "system",
        "monitor", "automation", "delta", "force", "cloud", "offline", "local",
        "camera", "vision", "notification", "security", "trusted", "assisted", "safe",
        "stop", "all", "opengl", "shader", "processor", "memory", "storage", "wifi", "wi-fi"
    )

    private val commonUnaccentedViWords = setOf(
        "xin", "chao", "toi", "la", "cua", "ban", "dang", "mo", "tat", "bat", "va",
        "hoac", "cho", "voi", "tren", "trong", "khong", "duoc", "da", "se", "co",
        "nay", "do", "khi", "neu", "hay", "roi", "vao", "phan", "sang", "lai", "ve"
    )

    fun applyPronunciationDictionary(raw: String, lang: JarvisLanguage): String {
        var text = raw
            .replace("```", " ")
            .replace(Regex("[*#_`▸•]+"), " ")
            .replace("°C", if (lang == JarvisLanguage.VI) " độ C" else " degrees Celsius")
            .replace(Regex("\\bmV\\b"), if (lang == JarvisLanguage.VI) " mi-li-vôn" else " millivolts")
            .replace(Regex("(?i)\\bWi-Fi\\b"), "Wi-Fi")
            .replace(Regex("(?i)\\bHyperOS\\b"), "Hyper OS")
            .replace(Regex("(?i)\\bOpenGL ES\\b"), "Open GL E S")
            .replace(Regex("(?i)\\b2D\\b"), if (lang == JarvisLanguage.VI) "hai D" else "2D")
            .replace(Regex("(?i)\\b3D\\b"), if (lang == JarvisLanguage.VI) "ba D" else "3D")
            .replace(Regex("\\s+"), " ")
            .trim()

        // Strip bracketed audit metadata from spoken output to keep speech brisk and natural
        text = text.replace(Regex("\\[(Nguồn|Source|SAFE MODE|ASSISTED MODE):?[^\\]]*\\]"), "").trim()
        return text
    }

    /**
     * Segments [text] into one or more [SpeechSegment]s.
     * - Pure English sentences stay as a single EN segment (spoken by the British English male voice).
     * - Pure Vietnamese sentences stay as a single VI segment.
     * - Vietnamese sentences containing multi-word English technical phrases (e.g.
     *   "Giải thích về Artificial Intelligence trên Snapdragon 8 Elite") split cleanly at the
     *   phrase boundary so the British English voice pronounces the English phrase naturally!
     */
    fun segment(text: String, primaryLanguage: JarvisLanguage): List<SpeechSegment> {
        val cleaned = text.replace(Regex("[*#_`]+"), "").trim()
        if (cleaned.isBlank()) return emptyList()

        if (primaryLanguage == JarvisLanguage.EN && !viDiacriticRegex.containsMatchIn(cleaned)) {
            return listOf(SpeechSegment(JarvisLanguage.EN, applyPronunciationDictionary(cleaned, JarvisLanguage.EN)))
        }

        val words = cleaned.split(Regex("\\s+"))
        val tagged = words.map { word ->
            val bare = word.trim(',', '.', '!', '?', ':', ';', '"', '\'', '(', ')').lowercase(Locale.ROOT)
            val isEnTech = when {
                bare.isEmpty() -> false
                viDiacriticRegex.containsMatchIn(word) -> false
                bare in commonUnaccentedViWords -> false
                bare in knownEnglishTechnicalWords -> true
                // Capitalized multi-letter ASCII proper/technical words mid-sentence
                word.first().isUpperCase() && bare.length >= 4 && bare.all { it in 'a'..'z' } && bare != "jarvis" -> true
                else -> false
            }
            word to isEnTech
        }

        // Only switch voices for contiguous English runs of >= 2 words (or >= 7-char distinct English tech word
        // like "holographic", "Bluetooth", "Artificial Intelligence") to avoid choppy 1-syllable switches.
        val rawRuns = mutableListOf<Pair<JarvisLanguage, MutableList<String>>>()
        var idx = 0
        while (idx < tagged.size) {
            val (word, isEn) = tagged[idx]
            if (isEn) {
                var end = idx
                while (end + 1 < tagged.size && tagged[end + 1].second) {
                    end++
                }
                val runWords = tagged.subList(idx, end + 1).map { it.first }
                val bareSingle = runWords.first().trim(',', '.', '!', '?', ':').lowercase(Locale.ROOT)
                val shouldSwitchToEn = runWords.size >= 2 || bareSingle.length >= 7
                val targetLang = if (shouldSwitchToEn) JarvisLanguage.EN else primaryLanguage
                appendToRuns(rawRuns, targetLang, runWords)
                idx = end + 1
            } else {
                appendToRuns(rawRuns, primaryLanguage, listOf(word))
                idx++
            }
        }

        return rawRuns.mapNotNull { (lang, tokens) ->
            val joined = applyPronunciationDictionary(tokens.joinToString(" "), lang)
            if (joined.isBlank()) null else SpeechSegment(lang, joined)
        }
    }

    private fun appendToRuns(
        runs: MutableList<Pair<JarvisLanguage, MutableList<String>>>,
        lang: JarvisLanguage,
        words: List<String>
    ) {
        val last = runs.lastOrNull()
        if (last != null && last.first == lang) {
            last.second.addAll(words)
        } else {
            runs.add(lang to words.toMutableList())
        }
    }
}
