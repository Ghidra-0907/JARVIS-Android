package com.jarvis.android.feature

import com.jarvis.android.core.model.JarvisLanguage
import com.jarvis.android.core.model.PersonalizationConfig
import com.jarvis.android.feature.voice.ApprovalDecision
import com.jarvis.android.feature.voice.BilingualLanguageManager
import com.jarvis.android.feature.voice.BilingualSpeechSegmenter
import com.jarvis.android.feature.voice.SttPostProcessor
import com.jarvis.android.feature.voice.VoiceApprovalEvaluator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BilingualVoiceAndApprovalTest {

    private val langManager = BilingualLanguageManager()
    private val sttProcessor = SttPostProcessor()

    // --- 13.1 STT & Language Detection Tests ---

    @Test
    fun `detects Vietnamese English and mixed code-switched utterances accurately`() {
        assertEquals(JarvisLanguage.VI, langManager.detectAndResolve("JARVIS, mở YouTube.").responseLanguage)
        assertEquals(JarvisLanguage.EN, langManager.detectAndResolve("JARVIS, open YouTube.").responseLanguage)
        assertEquals(JarvisLanguage.EN, langManager.detectAndResolve("What is artificial intelligence?").responseLanguage)
        assertEquals(JarvisLanguage.VI, langManager.detectAndResolve("AI hoạt động như thế nào?").responseLanguage)

        // Crucial rule: Vietnamese sentence with an English technical phrase MUST stay Vietnamese
        val mixedTech = langManager.detectAndResolve("Giải thích cho tôi về Artificial Intelligence.")
        assertEquals(JarvisLanguage.VI, mixedTech.responseLanguage)
        assertTrue(mixedTech.isCodeSwitched)

        val mixedBatteryVi = langManager.detectAndResolve("Kiểm tra battery temperature.")
        assertEquals(JarvisLanguage.VI, mixedBatteryVi.responseLanguage)

        val mixedEnMatrix = langManager.detectAndResolve("Can you check nhiệt độ điện thoại của tôi?")
        assertTrue(mixedEnMatrix.isCodeSwitched)
    }

    @Test
    fun `stt post processor canonicalizes technical terms proper nouns and flags low confidence`() {
        val good = sttProcessor.process(
            candidates = listOf("jar vis switch to three d mode on you tube wi fi"),
            confidenceScores = floatArrayOf(0.88f)
        )
        assertFalse(good.isLowConfidence)
        assertTrue(good.canonicalText.contains("JARVIS"))
        assertTrue(good.canonicalText.contains("3D"))
        assertTrue(good.canonicalText.contains("YouTube"))
        assertTrue(good.canonicalText.contains("Wi-Fi"))

        val noisy = sttProcessor.process(
            candidates = listOf("open camera"),
            confidenceScores = floatArrayOf(0.28f)
        )
        assertTrue("Low confidence noisy audio must be flagged", noisy.isLowConfidence)
    }

    // --- 13.2 Multi-Voice TTS Segmentation & Speed Tests ---

    @Test
    fun `default speech speed is faster than v0_1_0 baseline and mixed sentences segment cleanly`() {
        val defaultCfg = PersonalizationConfig()
        assertTrue("Default TTS rate must be brisk (> 1.05f)", defaultCfg.ttsSpeechRate >= 1.12f)

        val mixedSentence = "Giải thích ngắn gọn về Artificial Intelligence trên chip Snapdragon Elite."
        val segments = BilingualSpeechSegmenter.segment(mixedSentence, JarvisLanguage.VI)
        assertTrue("Mixed sentence should split into VI and EN voice segments", segments.size >= 3)
        assertTrue(segments.any { it.language == JarvisLanguage.VI })
        assertTrue(segments.any { it.language == JarvisLanguage.EN && it.text.contains("Artificial Intelligence") })

        val pureEnglish = BilingualSpeechSegmenter.segment("Certainly. Switching to holographic mode.", JarvisLanguage.EN)
        assertEquals(1, pureEnglish.size)
        assertEquals(JarvisLanguage.EN, pureEnglish.first().language)
    }

    // --- 13.4 Voice-Only Approval & Denial Safety Tests ---

    @Test
    fun `voice approval accepts valid bilingual affirmatives at sufficient confidence`() {
        val affirmatives = listOf("Đồng ý", "Cho phép", "Được", "Yes", "Allow", "Sure", "Approved")
        for (phrase in affirmatives) {
            assertEquals(
                "Phrase '$phrase' should approve",
                ApprovalDecision.APPROVED,
                VoiceApprovalEvaluator.evaluate(phrase, confidence = 0.85f)
            )
        }
    }

    @Test
    fun `voice approval rejects negations low confidence unclear responses and timeouts`() {
        val denials = listOf("Không đồng ý", "Từ chối", "Không", "No", "Deny", "Cancel", "Do not allow")
        for (phrase in denials) {
            assertEquals(
                "Phrase '$phrase' MUST deny",
                ApprovalDecision.DENIED,
                VoiceApprovalEvaluator.evaluate(phrase, confidence = 0.90f)
            )
        }

        // Low confidence 'Yes' must NEVER approve
        assertEquals(
            ApprovalDecision.LOW_CONFIDENCE_REPEAT,
            VoiceApprovalEvaluator.evaluate("Yes", confidence = 0.35f)
        )

        // Unclear response requires clarification
        assertEquals(
            ApprovalDecision.UNCLEAR_CLARIFY,
            VoiceApprovalEvaluator.evaluate("Maybe wait a second", confidence = 0.88f)
        )

        // Silence and timeout ALWAYS deny
        assertEquals(
            ApprovalDecision.DENIED_TIMEOUT,
            VoiceApprovalEvaluator.evaluate("", confidence = 0.9f)
        )
        assertEquals(
            ApprovalDecision.DENIED_TIMEOUT,
            VoiceApprovalEvaluator.evaluate("Yes", confidence = 0.9f, timedOut = true)
        )
    }
}
