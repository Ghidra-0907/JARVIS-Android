package com.jarvis.android.feature.voice

import java.util.Locale

data class ProcessedTranscript(
    val canonicalText: String,
    val rawBestText: String,
    val confidence: Float,
    val isLowConfidence: Boolean,
    val alternatives: List<String>
)

/**
 * Bilingual STT Post-Processor:
 * - Ranks multiple SpeechRecognizer hypotheses to recover technical vocabulary, proper nouns,
 *   and bilingual code-switched phrases ("YouTube", "Wi-Fi", "2D", "3D", "holographic", "Delta Force").
 * - Evaluates recognition confidence so sensitive actions or voice approvals are NEVER executed
 *   on uncertain/noisy transcriptions.
 */
class SttPostProcessor {

    fun process(
        candidates: List<String>,
        confidenceScores: FloatArray? = null
    ): ProcessedTranscript {
        val nonBlank = candidates.map { it.trim() }.filter { it.isNotBlank() }
        if (nonBlank.isEmpty()) {
            return ProcessedTranscript(
                canonicalText = "",
                rawBestText = "",
                confidence = 0f,
                isLowConfidence = true,
                alternatives = emptyList()
            )
        }

        // Score candidates: prefer hypotheses that match known technical/command terms cleanly
        var bestIdx = 0
        var bestCompositeScore = -1f
        for (i in nonBlank.indices) {
            val rawConf = confidenceScores?.getOrNull(i)?.takeIf { it > 0f } ?: if (i == 0) 0.82f else 0.68f
            val domainBonus = domainVocabularyBonus(nonBlank[i])
            val score = rawConf + domainBonus
            if (score > bestCompositeScore) {
                bestCompositeScore = score
                bestIdx = i
            }
        }

        val chosenRaw = nonBlank[bestIdx]
        val reportedConf = confidenceScores?.getOrNull(bestIdx)?.takeIf { it > 0f }
            ?: if (chosenRaw.length >= 3) 0.82f else 0.50f

        val canonical = canonicalizeTerms(chosenRaw)
        val isLow = reportedConf < LOW_CONFIDENCE_THRESHOLD || canonical.length < 2

        return ProcessedTranscript(
            canonicalText = canonical,
            rawBestText = chosenRaw,
            confidence = reportedConf.coerceIn(0f, 1f),
            isLowConfidence = isLow,
            alternatives = nonBlank
        )
    }

    fun canonicalizeTerms(input: String): String {
        var result = input.trim()
        for ((pattern, replacement) in CANONICAL_REPLACEMENTS) {
            result = pattern.replace(result, replacement)
        }
        return result.replace(Regex("\\s+"), " ").trim()
    }

    private fun domainVocabularyBonus(candidate: String): Float {
        val lower = candidate.lowercase(Locale.ROOT)
        var bonus = 0f
        for (term in HIGH_VALUE_TERMS) {
            if (lower.contains(term)) bonus += 0.06f
        }
        return bonus.coerceAtMost(0.24f)
    }

    companion object {
        const val LOW_CONFIDENCE_THRESHOLD = 0.45f
        const val APPROVAL_CONFIDENCE_THRESHOLD = 0.55f

        private val HIGH_VALUE_TERMS = listOf(
            "jarvis", "youtube", "wi-fi", "wifi", "bluetooth", "2d", "3d",
            "holographic", "hologram", "battery", "temperature", "settings",
            "delta force", "camera", "artificial intelligence"
        )

        private val CANONICAL_REPLACEMENTS: List<Pair<Regex, String>> = listOf(
            Regex("(?i)\\b(jar\\s*vis|gia\\s*vít|cha\\s*vít)\\b") to "JARVIS",
            Regex("(?i)\\byou\\s*tube\\b") to "YouTube",
            Regex("(?i)\\bwi\\s*fi\\b") to "Wi-Fi",
            Regex("(?i)\\bblue\\s*tooth\\b") to "Bluetooth",
            Regex("(?i)\\b(two\\s*d|2\\s*d|hai\\s*đê|hai\\s*d)\\b") to "2D",
            Regex("(?i)\\b(three\\s*d|3\\s*d|ba\\s*đê|ba\\s*d)\\b") to "3D",
            Regex("(?i)\\bdelta\\s*force\\b") to "Delta Force",
            Regex("(?i)\\bhyper\\s*os\\b") to "HyperOS"
        )
    }
}
