# CHANGELOG

All notable changes to **JARVIS Android** are documented in this file.

## [0.2.0] - 2026-12-27
### Added
- **Minimalist Centered Interface:** Redesigned `MainHudScreen` to display exclusively the centered JARVIS Hologram Core on a deep black background with tap-to-speak (in both 2D and 3D OpenGL modes) and 6 visual states (`IDLE`, `LISTENING`, `THINKING`, `SPEAKING`, `CONFIRMATION`, `ERROR`).
- **Voice-Controlled 2D / 3D Switching (`switch_hud_mode`):** Added full Vietnamese and English voice commands to switch live between 2D flat mode and 3D holographic OpenGL mode while preserving conversation context, audio, and tasks.
- **Unlocked Bilingual STT & `SttPostProcessor`:** Removed single-locale STT lock; enabled bilingual Vietnamese + English + code-switched recognition with multi-hypothesis ranking, proper-noun canonicalization, and confidence thresholds.
- **`BilingualLanguageManager`:** Per-utterance language detection supporting Vietnamese, English, and mixed code-switching without falsely switching to English on single technical terms.
- **`MultiVoiceTtsManager` & `BilingualSpeechSegmenter`:** Separate Vietnamese (`vi-VN`) and mature male British English (`en-GB`) voice selection, faster `1.15x` conversational speed, pronunciation dictionary, and mixed-language phrase voice switching.
- **Voice-Only Approval & Denial (`VoiceApprovalEvaluator`):** Mandatory verbal confirmation (*"Đồng ý"* / *"Yes"* vs *"Từ chối"* / *"No"*) for camera access and sensitive actions with 15-second timeout denial, low-confidence rejection, and Android OS permission handoff.
- **Search Context Follow-up (`open_search_result`):** Supports *"Open the first result"* / *"Mở kết quả đầu tiên"* after web searches.
- **Xiaomi 15 Optimizations & Expanded Test Suite:** Added idle 3D frame pacing, `ON_STOP` microphone teardown, and comprehensive JUnit tests (`BilingualVoiceAndApprovalTest`, expanded `IntentAndAutomationTest`, `AppSecurityAndAuditTest`).

## [0.1.0] - 2026-12-27
### Added
- Initial release of JARVIS Android 0.1 (`com.jarvis.android`) with `:core`, `:feature`, `:app` architecture, 2D Canvas & 3D OpenGL ES 3.0 HUD, Keystore AES-256-GCM vault, 24 tools, CameraX + ML Kit, SAF PDF reader, Room memory, WorkManager automation, and GitHub Actions CI/CD.
