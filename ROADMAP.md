# ROADMAP — JARVIS Android

## Version 0.1.0 (Completed)
- [x] Multi-module Clean Architecture (`:core`, `:feature`, `:app`), 2D Canvas & 3D OpenGL ES 3.0 HUD, Android Keystore vault, Room memory, SAF PDF/File assistant, CameraX + ML Kit, WorkManager automation, GitHub Actions CI/CD.

## Version 0.2.0 (Current — Complete Voice-First Bilingual AI Assistant)
- [x] **Minimalist Centered Main Screen:** Pure black void displaying only the centered JARVIS visual core with 6 distinct states (`IDLE`, `LISTENING`, `THINKING`, `SPEAKING`, `CONFIRMATION`, `ERROR`).
- [x] **Voice-Controlled 2D / 3D Switching:** Instant Vietnamese & English voice switching between 2D and real 3D OpenGL ES 3.0 without interrupting audio, memory, or tasks.
- [x] **Unlocked Bilingual STT & Language Manager:** Vietnamese, English, and mixed code-switched speech recognition with multi-hypothesis confidence scoring and automatic language detection.
- [x] **Multi-Voice JARVIS TTS (`1.15x` Brisk Pace):** Dedicated `vi-VN` and mature male British English `en-GB` voice selection, pronunciation dictionary, and mixed-language phrase segmentation.
- [x] **Unified Voice Command Router & Voice-Only Approval:** Verbal approval/denial (`Đồng ý`/`Yes` vs `Từ chối`/`No`), strict 15s timeout = denial, camera & external AI upload consent protection, search context follow-up (*"Open the first result"*), and continuous conversation.
- [x] **Xiaomi 15 Global Lifecycle Optimization:** Idle OpenGL frame pacing, `ON_STOP` microphone binder cleanup, and thermal throttling.

## Version 0.3.0 (Planned)
- [ ] Dedicated low-power DSP/ONNX wake-word engine (`"Hey JARVIS"`) independent of Android `SpeechRecognizer`.
- [ ] Embedded on-device Whisper /Sherpa-ONNX bilingual offline STT model bundled as downloadable expansion pack.
- [ ] On-device neural TTS (Piper / Kokoro ONNX) for guaranteed offline British JARVIS timbre across devices lacking Google `en-GB` voice packs.
