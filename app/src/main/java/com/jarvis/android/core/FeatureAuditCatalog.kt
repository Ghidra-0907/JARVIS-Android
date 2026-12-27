package com.jarvis.android.core

import com.jarvis.android.core.model.FeatureAuditEntry
import com.jarvis.android.core.model.FeatureImplementationStatus

object FeatureAuditCatalog {
    fun entries(): List<FeatureAuditEntry> = listOf(
        FeatureAuditEntry("Minimalist Core UI", "Centered JARVIS Hologram Core with 6 visual states (IDLE/LISTENING/THINKING/SPEAKING/CONFIRMATION/ERROR)", FeatureImplementationStatus.TESTED),
        FeatureAuditEntry("Voice 2D/3D Switch", "Instant Vietnamese & English voice switching between 2D Canvas and real 3D OpenGL ES 3.0", FeatureImplementationStatus.TESTED),
        FeatureAuditEntry("Bilingual STT", "Unlocked VI + EN + Code-Switched SpeechRecognizer with multi-hypothesis confidence scoring", FeatureImplementationStatus.REQUIRES_PERMISSION, "RECORD_AUDIO (Requires Google Speech Services / Offline Speech Packs)"),
        FeatureAuditEntry("Language Manager", "Per-utterance Vietnamese, English & mixed code-switch detection + conversational consistency", FeatureImplementationStatus.TESTED),
        FeatureAuditEntry("Multi-Voice TTS", "Separate vi-VN & mature male en-GB British voice selection, 1.15x natural pace, mixed-phrase segmentation", FeatureImplementationStatus.TESTED, "Actual en-GB male voice verified dynamically on target device"),
        FeatureAuditEntry("Voice Approval", "Voice-only approval & denial ('Đồng ý'/'Yes' vs 'Từ chối'/'No') with 15s timeout = denial & confidence check", FeatureImplementationStatus.TESTED),
        FeatureAuditEntry("Camera Privacy Gate", "Explicit voice/user approval before camera activation + separate approval before external AI upload", FeatureImplementationStatus.REQUIRES_PERMISSION, "CAMERA"),
        FeatureAuditEntry("Wake Word", "Optional 'Hey JARVIS' in-app & Android 14/15 foreground service", FeatureImplementationStatus.REQUIRES_PERMISSION, "RECORD_AUDIO + FOREGROUND_SERVICE_MICROPHONE"),
        FeatureAuditEntry("AI Brain", "Bilingual Gemini, OpenAI, Compatible, Local HTTP LLM & Offline Core", FeatureImplementationStatus.TESTED),
        FeatureAuditEntry("Keystore Vault", "Hardware-backed Android Keystore AES-256-GCM credential protection", FeatureImplementationStatus.IMPLEMENTED),
        FeatureAuditEntry("Voice Command Router", "Unified 10-stage pipeline with continuous conversation, barge-in interruption, and voice cancellation", FeatureImplementationStatus.TESTED),
        FeatureAuditEntry("App & Device Control", "Bilingual app launch, flashlight, volume, alarms, timers, settings, search follow-up ('open first result')", FeatureImplementationStatus.TESTED),
        FeatureAuditEntry("Wi-Fi / Brightness", "Direct silent Wi-Fi toggle & raw brightness write on Android 10+", FeatureImplementationStatus.ANDROID_RESTRICTED, "Opens official Android Settings Panel"),
        FeatureAuditEntry("Call & SMS", "Voice-approved contact lookup & Android Dialer/SMS composer handoff", FeatureImplementationStatus.REQUIRES_PERMISSION, "READ_CONTACTS (optional)"),
        FeatureAuditEntry("Notifications", "OTP-masked notification reading & bilingual summarization", FeatureImplementationStatus.REQUIRES_PERMISSION, "BIND_NOTIFICATION_LISTENER_SERVICE"),
        FeatureAuditEntry("Memory & Files", "Room short/long-term memory, SAF PDF reader (PdfRenderer+OCR), confirmed delete/share", FeatureImplementationStatus.TESTED),
        FeatureAuditEntry("Automation & Monitor", "Gaming (Delta Force), Sleep, Work scenarios + Xiaomi 15 thermal/RAM telemetry", FeatureImplementationStatus.TESTED),
        FeatureAuditEntry("Web & Weather", "Live Open-Meteo weather, DuckDuckGo/Wikipedia search, URL reader", FeatureImplementationStatus.TESTED)
    )
}
