package com.jarvis.android.feature.voice

import java.text.Normalizer
import java.util.Locale

enum class ApprovalDecision {
    APPROVED,
    DENIED,
    DENIED_TIMEOUT,
    LOW_CONFIDENCE_REPEAT,
    UNCLEAR_CLARIFY
}

/**
 * Pure Kotlin evaluator enforcing PART 9 Voice-Only Approval and Denial safety rules:
 * - Supports Vietnamese ("Đồng ý", "Cho phép", "Được" vs "Không đồng ý", "Từ chối", "Không")
 *   and English ("Yes", "Allow", "Sure", "Approved" vs "No", "Deny", "Cancel").
 * - Negations strictly override affirmative substrings ("Không đồng ý" -> DENIED).
 * - Low confidence (< 0.55) NEVER triggers approval.
 * - Silence / empty input / timeout ALWAYS resolves to denial.
 */
object VoiceApprovalEvaluator {

    fun evaluate(
        transcript: String?,
        confidence: Float,
        timedOut: Boolean = false
    ): ApprovalDecision {
        if (timedOut) return ApprovalDecision.DENIED_TIMEOUT
        val raw = transcript?.trim().orEmpty()
        if (raw.isBlank()) return ApprovalDecision.DENIED_TIMEOUT

        val norm = normalize(raw)

        // 1. Check explicit denial / negation FIRST (negation always wins, even at lower confidence)
        if (matchesAnyPhrase(norm, DENIAL_PHRASES) || norm.startsWith("khong ") || norm.startsWith("no ") || norm.startsWith("don't") || norm.startsWith("do not")) {
            return ApprovalDecision.DENIED
        }

        // 2. Check explicit affirmative phrases
        if (matchesAnyPhrase(norm, APPROVAL_PHRASES)) {
            return if (confidence >= SttPostProcessor.APPROVAL_CONFIDENCE_THRESHOLD) {
                ApprovalDecision.APPROVED
            } else {
                ApprovalDecision.LOW_CONFIDENCE_REPEAT
            }
        }

        return ApprovalDecision.UNCLEAR_CLARIFY
    }

    fun isStopOrCancelCommand(transcript: String): Boolean {
        val norm = normalize(transcript)
        return norm in STOP_COMMANDS ||
            norm.startsWith("jarvis stop") ||
            norm.startsWith("jarvis cancel") ||
            norm.startsWith("jarvis dung") ||
            norm.startsWith("jarvis huy")
    }

    private fun normalize(text: String): String {
        val decomposed = Normalizer.normalize(text.lowercase(Locale.ROOT).trim(), Normalizer.Form.NFD)
        return decomposed
            .replace("\\p{InCombiningDiacriticalMarks}+".toRegex(), "")
            .replace('đ', 'd')
            .replace(Regex("[^a-z0-9'\\s]+"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    private fun matchesAnyPhrase(norm: String, phrases: Set<String>): Boolean {
        if (norm in phrases) return true
        val cleaned = norm.removePrefix("jarvis ").trim()
        if (cleaned in phrases) return true
        return phrases.any { phrase ->
            cleaned == phrase || cleaned.startsWith("$phrase ") || cleaned.endsWith(" $phrase")
        }
    }

    private val DENIAL_PHRASES = setOf(
        "khong dong y", "khong cho phep", "khong duoc", "tu choi", "khong",
        "huy", "huy bo", "dung", "dung lai", "thoi",
        "no", "deny", "denied", "cancel", "stop", "abort", "never",
        "do not", "don't", "do not allow", "not sure", "refuse", "reject"
    )

    private val APPROVAL_PHRASES = setOf(
        "dong y", "cho phep", "duoc", "chap nhan", "xac nhan", "co", "ok", "okay", "vang", "duoc thoi",
        "yes", "allow", "sure", "approved", "approve", "confirm", "confirmed", "go ahead", "proceed", "please do"
    )

    private val STOP_COMMANDS = setOf(
        "stop", "stop all", "stop everything", "cancel", "cancel everything", "abort", "quiet", "silence",
        "dung", "dung lai", "dung tat ca", "tat het", "huy", "huy bo", "im lang"
    )
}
