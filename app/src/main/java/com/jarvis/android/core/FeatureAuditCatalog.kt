package com.jarvis.android.core

import com.jarvis.android.core.model.FeatureAuditEntry
import com.jarvis.android.core.model.FeatureImplementationStatus

object FeatureAuditCatalog {
    fun entries(): List<FeatureAuditEntry> = listOf(
        FeatureAuditEntry("HUD 2D", "Lõi Hologram 2D, Radar, Sóng âm theo giọng nói", FeatureImplementationStatus.TESTED),
        FeatureAuditEntry("HUD 3D", "OpenGL ES 3.0 3D Core, 3 vòng Torus, Hạt 3D, Xoay cảm ứng", FeatureImplementationStatus.TESTED),
        FeatureAuditEntry("Voice STT", "SpeechRecognizer Tiếng Việt / Tiếng Anh & Sửa câu lệnh", FeatureImplementationStatus.REQUIRES_PERMISSION, "RECORD_AUDIO"),
        FeatureAuditEntry("Voice TTS", "TextToSpeech giọng nam trầm, đồng bộ biên độ HUD, ngắt lời", FeatureImplementationStatus.IMPLEMENTED),
        FeatureAuditEntry("Wake Word", "Câu đánh thức 'Hey JARVIS' (Trong ứng dụng & Foreground Service)", FeatureImplementationStatus.REQUIRES_PERMISSION, "RECORD_AUDIO + FOREGROUND_SERVICE_MICROPHONE"),
        FeatureAuditEntry("AI Brain", "Gemini, OpenAI, Compatible, Local HTTP LLM & Offline Core", FeatureImplementationStatus.TESTED),
        FeatureAuditEntry("Keystore Vault", "Mã hóa API Key bằng Android Keystore AES-256-GCM", FeatureImplementationStatus.IMPLEMENTED),
        FeatureAuditEntry("Intent & Tools", "Nhận diện 10 nhóm ý định & 24 công cụ có kiểm tra đầu vào", FeatureImplementationStatus.TESTED),
        FeatureAuditEntry("Task Engine", "Lập kế hoạch đa bước, SAFE/ASSISTED/TRUSTED, STOP ALL, Retry", FeatureImplementationStatus.TESTED),
        FeatureAuditEntry("App Manager", "Liệt kê, tìm kiếm mờ, mở app, yêu thích, lệnh tắt giọng nói", FeatureImplementationStatus.IMPLEMENTED),
        FeatureAuditEntry("Device Control", "Đèn pin, Âm lượng, Báo thức, Hẹn giờ, Cài đặt hệ thống", FeatureImplementationStatus.IMPLEMENTED),
        FeatureAuditEntry("Wi-Fi / Độ sáng", "Bật tắt Wi-Fi trực tiếp & Đổi độ sáng hệ thống (Android 10+)", FeatureImplementationStatus.ANDROID_RESTRICTED, "Mở Settings Panel chính xác"),
        FeatureAuditEntry("Gọi điện & SMS", "Tra danh bạ & mở Dialer/SMS sau bước xác nhận bắt buộc", FeatureImplementationStatus.REQUIRES_PERMISSION, "READ_CONTACTS (tùy chọn)"),
        FeatureAuditEntry("Accessibility", "Dịch vụ Trợ năng tùy chọn (Home/Back/Notifications/Screenshot)", FeatureImplementationStatus.REQUIRES_PERMISSION, "BIND_ACCESSIBILITY_SERVICE"),
        FeatureAuditEntry("Notifications", "Đọc, lọc, ẩn mã OTP nhạy cảm và tóm tắt thông báo", FeatureImplementationStatus.REQUIRES_PERMISSION, "BIND_NOTIFICATION_LISTENER_SERVICE"),
        FeatureAuditEntry("Memory System", "Bộ nhớ ngắn hạn, dài hạn Room, lịch sử chat, xuất/nhập JSON", FeatureImplementationStatus.TESTED),
        FeatureAuditEntry("Camera Vision", "CameraX + ML Kit OCR, Quét QR, Nhận diện vật thể & Hỏi đáp ảnh", FeatureImplementationStatus.REQUIRES_PERMISSION, "CAMERA"),
        FeatureAuditEntry("File Assistant", "SAF Document Picker, Đọc PDF (PdfRenderer+OCR), Ghi chú, Chia sẻ", FeatureImplementationStatus.IMPLEMENTED),
        FeatureAuditEntry("Automation", "Kịch bản Chơi Game (Delta Force), Ngủ, Làm Việc & WorkManager", FeatureImplementationStatus.TESTED),
        FeatureAuditEntry("System Monitor", "Pin, Nhiệt độ °C, RAM, Bộ nhớ, Mạng, Biểu đồ thời gian thực", FeatureImplementationStatus.IMPLEMENTED),
        FeatureAuditEntry("Web & Weather", "Thời tiết thực Open-Meteo, Tìm kiếm DuckDuckGo/Wiki, Đọc trang web", FeatureImplementationStatus.TESTED)
    )
}
