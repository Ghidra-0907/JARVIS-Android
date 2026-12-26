# CHANGELOG

Tất cả thay đổi đáng chú ý của dự án **JARVIS Android** được ghi lại tại đây.

## [0.1.0] - 2026-12-27
### Thêm mới
- Khởi tạo dự án **JARVIS Android 0.1** (`com.jarvis.android`), hỗ trợ Android 10+ (`minSdk 29`) và tối ưu cho Xiaomi 15 Global (`targetSdk 35`, Snapdragon 8 Elite, HyperOS).
- Xây dựng hệ thống HUD kép: **HUD 2D** (Compose Canvas) và **HUD 3D thực tế** (OpenGL ES 3.0 GLSL Shaders, tương tác xoay 3D, chế độ Performance/High Quality).
- Triển khai **Voice Assistant** (STT tiếng Việt & tiếng Anh, TTS đồng bộ trạng thái HUD, Wake Word `"Hey JARVIS"` qua Foreground Service minh bạch).
- Xây dựng **AI Brain**: AI Provider Manager (Gemini, OpenAI, OpenAI-Compatible, Local HTTP LLM, Offline Engine) lưu khóa qua Android Keystore AES-256-GCM.
- Xây dựng **Intent Recognition**, **Structured Tool Calling** và **Multi-Step Task Engine** kèm Error Recovery và **Autonomy System** (`SAFE`, `ASSISTED`, `TRUSTED` + `STOP ALL`).
- Triển khai **Device Control**, **App Manager**, **Notification Center**, **Camera Vision** (CameraX + ML Kit OCR/QR/Labeling), **File Assistant** (SAF + PDF Reader), **Memory System** (Room), **Automation Engine** (WorkManager), **System Monitor** và **Web Search & Weather**.
- Thiết lập GitHub Actions workflow `.github/workflows/android-build.yml` tự động chạy Unit Tests và đóng gói `JARVIS-debug.apk` / `JARVIS-release.apk`.
