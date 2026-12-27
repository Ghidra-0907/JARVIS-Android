# PROJECT STATUS — JARVIS Android 0.2.0

- **Last Updated:** 2026-12-27
- **Current Version:** `0.2.0` (`versionCode = 2`, package `com.jarvis.android`)
- **Primary Target Device:** Xiaomi 15 Global (Snapdragon 8 Elite, Android 15 / HyperOS), compatible with Android 10+ (`minSdk = 29`, `targetSdk = 35`)
- **Repository:** https://github.com/Ghidra-0907/JARVIS-Android

---

## 1. Repository Audit Summary (`v0.1.0` → `v0.2.0` Upgrade)

| Subsystem | Audited `v0.1.0` State | `v0.2.0` Upgraded Status | Verification Tier |
| :--- | :--- | :--- | :--- |
| Main Screen Interface | `PARTIALLY WORKING` (cluttered 12-tile dashboard & buttons) | Minimalist centered JARVIS Core on `#01040A` void, 6 visual states (`IDLE`, `LISTENING`, `THINKING`, `SPEAKING`, `CONFIRMATION`, `ERROR`) | Code Implemented + Build + Automated Tests Passed |
| 2D / 3D Core & Voice Switching | `PARTIALLY WORKING` (2D/3D worked, button-only switch) | Full VI & EN voice-controlled 2D/3D switching (`switch_hud_mode`), zero restart, preserves context & tasks | Code Implemented + Build + Automated Tests Passed |
| Bilingual STT (VI + EN + Mixed) | `PARTIALLY WORKING` (locked to single `vi-VN` locale) | Unlocked bilingual `SpeechRecognizer` (`vi-VN`, `en-GB`, `en-US` auto-detection) + multi-hypothesis `SttPostProcessor` & confidence threshold | Code Implemented + Build + Automated Tests Passed (Physical mic test pending) |
| Bilingual Language Manager | `NOT IMPLEMENTED` | `BilingualLanguageManager` handles VI, EN, code-switching (keeps VI when 1-2 EN tech terms appear), and conversational consistency | Code Implemented + Build + Automated Tests Passed |
| Multi-Voice JARVIS TTS | `PARTIALLY WORKING` (slow `1.0x`, single voice) | `MultiVoiceTtsManager` (`TtsProvider` abstraction): separate `vi-VN` & mature male `en-GB` British voice selection, `1.15x` brisk pace, mixed-phrase segmentation & pronunciation dictionary | Code Implemented + Build + Automated Tests Passed (Device voice pack verification dynamic at runtime) |
| Voice-Only Approval & Denial | `NOT IMPLEMENTED` (used UI confirm button) | Verbal approval/denial (`Đồng ý`/`Yes` vs `Từ chối`/`No`), 15s timeout = denial, low-confidence = repeat, negation override, OS permission handoff | Code Implemented + Build + Automated Tests Passed |
| Camera & External Upload Privacy | `PARTIALLY WORKING` | Mandatory verbal/user approval before camera activation + separate explicit approval before transmitting images to external Cloud AI | Code Implemented + Build + Automated Tests Passed |
| AI Brain, Tools & Task Engine | `WORKING` (Vietnamese-only replies) | Upgraded to full bilingual VI/EN reasoning, 27 registered tools including `switch_hud_mode` and `open_search_result` | Code Implemented + Build + Automated Tests Passed |
| Xiaomi 15 Optimization | `WORKING` | Added idle OpenGL frame pacing, automatic `ON_STOP` microphone binder teardown, and `41°C` thermal particle downscaling | Code Implemented + Build Successful (Physical Xiaomi 15 thermal/battery telemetry test pending) |

---

## 2. Verification & Evidence Classification

### Completed & Automated-Tested Features (`testDebugUnitTest` + CI Build Passed)
- **3D & 2D Geometry / Visual States:** `Mesh3DGeneratorTest`, `AppSecurityAndAuditTest` (verifies all 6 mandatory visual states, 21 routes, finite 3D sphere/torus/particle bounds).
- **Bilingual Language Detection & Mixed TTS Segmentation:** `BilingualVoiceAndApprovalTest` (verifies Vietnamese, English, mixed code-switched sentences, `1.15f` brisk default TTS speed, and multi-segment VI + EN splitting for technical terms like *Artificial Intelligence*).
- **Voice-Controlled 2D/3D Switching & Code-Switched NLU:** `IntentAndAutomationTest` (verifies all 9 required VI/EN 2D/3D switching commands, mixed battery/settings commands, YouTube & web search follow-up *"Open the first result"*, and *"Stop everything"* voice cancellation).
- **Voice-Only Approval Safety Rules:** `BilingualVoiceAndApprovalTest` (verifies bilingual approvals, negations like *"Không đồng ý"* strictly denying, low-confidence rejection, unclear clarification, and silence/timeout denial).

### Untested on Physical Hardware (Requires Physical Xiaomi 15 Global Device)
- Physical dual-microphone noise floor & live Google Speech Services bilingual auto-detection latency on Xiaomi 15 Global (`HyperOS`).
- Confirming which `en-GB` male TTS voice pack (`en-gb-x-gbd-local` / `en-gb-x-rjs-local`) is preinstalled on the user's specific Xiaomi 15 ROM (`MultiVoiceTtsManager` inspects and reports the exact installed voice dynamically in Secondary Settings).
- Real-world CameraX viewfinder & flashlight hardware concurrency on Xiaomi 15.

---

## 3. Required User Intervention, API Keys & Android Permissions

### Optional API Keys (Not Required for Core Voice / Device / Offline Operation)
- **Google Gemini API Key** or **OpenAI / Compatible API Key** (or local `Ollama` endpoint): Only required if you want open-ended Cloud LLM reasoning or Cloud Multimodal image Q&A. Enter inside *Secondary Settings → AI Provider* (stored in hardware Android Keystore AES-256-GCM; **Cloud Data Consent** switch must also be enabled).

### Required Android System Permissions (Granted on Device)
- `RECORD_AUDIO` *(Mandatory for Voice-First STT & Voice Approval)* — Android requires one-time system dialog confirmation.
- `CAMERA` *(Optional — requested only after verbal approval when using Camera Vision)*.
- `POST_NOTIFICATIONS` *(Android 13+ — required only if using foreground wake-word notification)*.
- `READ_CONTACTS` *(Optional — only if looking up contact names by voice for Dialer/SMS)*.
- Special Settings Access *(Optional)*: `Notification Access` (for reading notifications), `Do Not Disturb Policy Access` (for Gaming/Sleep DND toggle), and `Accessibility` (optional global navigation).

---

## 4. Remaining Known Limitations & Honest Constraints
1. **SpeechRecognizer Network vs Offline Packs:** Android's `SpeechRecognizer` uses on-device recognition only when the user has downloaded offline **Vietnamese** and **English (UK/US)** speech packs in Google Speech Services; otherwise it requires Internet connectivity.
2. **Android OS Security Dialogs:** Per Android 10–15 security architecture, first-time OS runtime permissions, Wi-Fi panel toggles, phone calls, and SMS sending still require one-tap confirmation in Android's native system UI after JARVIS receives verbal approval.
3. **Release Signing:** `JARVIS-debug.apk` is signed and directly installable. Producing `JARVIS-release.apk` in CI requires configuring your personal keystore secrets (`KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`) on GitHub.

---

## 5. APK Download Links
- **Release `v0.2.0` (Latest):** https://github.com/Ghidra-0907/JARVIS-Android/releases/tag/v0.2.0
- **Direct `JARVIS-debug.apk` (`v0.2.0`) Download:** https://github.com/Ghidra-0907/JARVIS-Android/releases/download/v0.2.0/JARVIS-debug.apk
- **Previous Release `v0.1.0` (Preserved):** https://github.com/Ghidra-0907/JARVIS-Android/releases/tag/v0.1.0
