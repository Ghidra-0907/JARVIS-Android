# ROADMAP — JARVIS Android

## Phiên bản 0.1.0 (Hiện tại — Foundation & Core Personal AI Control System)
- [x] Kiến trúc đa module Clean Architecture + MVVM (`:core`, `:feature`, `:app`).
- [ ] Giao diện Hologram Dark Cyan Material 3 với 21 màn hình chuyên biệt.
- [ ] **HUD 2D** (vòng đồng tâm, radar quét, sóng âm theo biên độ giọng nói, hạt năng lượng).
- [ ] **HUD 3D thực sự bằng OpenGL ES 3.0** (lõi năng lượng Icosphere 3D, 3 vòng quỹ đạo Torus xoay 3 trục, đám mây hạt 3D, sóng xung kích, tương tác chạm xoay/thu phóng, chế độ Performance & High Quality, tự giảm tải khi pin nóng).
- [ ] **Voice Assistant**: STT tiếng Việt/Anh (Android `SpeechRecognizer` + nhập văn bản dự phòng), TTS đồng bộ sóng âm HUD, Wake Word `"Hey JARVIS"` (khi mở app hoặc Foreground Service tuân thủ Android 14/15).
- [ ] **AI Brain**: Hỗ trợ Google Gemini, OpenAI, OpenAI-compatible, Local HTTP LLM (Ollama/LM Studio/llama.cpp) và Offline Deterministic Brain; bảo vệ API Key bằng Android Keystore AES-256-GCM.
- [ ] **Tool Calling & Task Engine**: 18+ công cụ đã đăng ký có kiểm tra quyền, kiểm tra mức tự chủ (`SAFE`, `ASSISTED`, `TRUSTED`), nút khẩn cấp `STOP ALL`, hồi phục lỗi có giới hạn thử lại.
- [ ] **Device Control & App Manager**: Mở ứng dụng theo tên/bí danh, đèn pin, âm lượng, báo thức/hẹn giờ, cài đặt Wi-Fi/Bluetooth/Màn hình, gọi điện & nhắn tin có xác nhận, AccessibilityService tùy chọn minh bạch.
- [ ] **Notification Center**: Đọc, lọc, ẩn thông báo nhạy cảm và tóm tắt thông báo qua `NotificationListenerService`.
- [ ] **Camera Vision**: CameraX + ML Kit OCR nhận diện chữ, quét QR/Barcode, nhận diện vật thể offline, hỏi đáp ảnh Multimodal AI khi người dùng cho phép.
- [ ] **File Assistant**: Storage Access Framework (SAF), đọc PDF bằng `PdfRenderer`, tạo/sửa ghi chú, chia sẻ/sao chép/đổi tên có xác nhận.
- [ ] **Memory System & Automation**: Bộ nhớ ngắn hạn, dài hạn (Room), xuất/nhập JSON, kịch bản Chơi Game (Delta Force) / Ngủ / Làm Việc / Tùy chỉnh với `WorkManager`.
- [ ] **Web Search & Weather**: Thời tiết thực từ Open-Meteo, tra cứu Wikipedia/DuckDuckGo và đọc/tóm tắt trang web.

## Phiên bản 0.2.0 (Kế hoạch tiếp theo)
- Tích hợp mô hình Wake Word ONNX/TFLite siêu nhẹ tiêu thụ điện năng thấp (<2% pin/giờ).
- Hỗ trợ chạy mô hình LLM GGUF/MediaPipe GenAI trực tiếp trên NPU/GPU Snapdragon 8 Elite không cần server cục bộ.
- Widget màn hình chính & Quick Settings Tile kích hoạt nhanh JARVIS HUD trên HyperOS.

## Phiên bản 0.3.0 (Tương lai)
- Đồng bộ bộ nhớ mã hóa đầu-cuối (E2EE) giữa điện thoại và máy tính.
- Plugin SDK có chữ ký số cho phép cộng đồng mở rộng bộ công cụ an toàn.
