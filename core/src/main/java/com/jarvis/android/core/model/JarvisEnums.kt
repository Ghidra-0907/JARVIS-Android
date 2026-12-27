package com.jarvis.android.core.model

import kotlinx.serialization.Serializable

/**
 * Operational states of JARVIS HUD and Assistant Engine.
 */
@Serializable
enum class JarvisState(val labelVi: String, val labelEn: String) {
    IDLE("CHỜ LỆNH", "IDLE"),
    LISTENING("ĐANG NGHE", "LISTENING"),
    THINKING("ĐANG PHÂN TÍCH", "THINKING"),
    EXECUTING("ĐANG THỰC HIỆN", "EXECUTING"),
    SPEAKING("ĐANG TRẢ LỜI", "SPEAKING"),
    CONFIRMATION("CHỜ XÁC NHẬN", "AWAITING APPROVAL"),
    ERROR("CÓ LỖI", "ERROR"),
    OFFLINE("NGOẠI TUYẾN", "OFFLINE")
}

@Serializable
enum class JarvisLanguage(val code: String, val localeTag: String, val displayName: String) {
    VI("vi", "vi-VN", "Tiếng Việt"),
    EN("en", "en-GB", "English (UK)")
}

/**
 * Three-tier autonomy model governing action execution.
 */
@Serializable
enum class AutonomyLevel(
    val titleVi: String,
    val titleEn: String,
    val descriptionVi: String
) {
    SAFE(
        titleVi = "SAFE MODE (An toàn)",
        titleEn = "Safe Mode",
        descriptionVi = "Chỉ trả lời, phân tích và đưa ra đề xuất. Không tự thực hiện hành động lên thiết bị."
    ),
    ASSISTED(
        titleVi = "ASSISTED MODE (Hỗ trợ)",
        titleEn = "Assisted Mode",
        descriptionVi = "Chuẩn bị kế hoạch từng bước, hiển thị rõ ràng và chờ người dùng xác nhận trước khi thực thi."
    ),
    TRUSTED(
        titleVi = "TRUSTED MODE (Tin cậy)",
        titleEn = "Trusted Mode",
        descriptionVi = "Tự động thực hiện các tác vụ ít rủi ro đã cấp quyền và kịch bản tự động hóa. Vẫn bắt buộc xác nhận với tác vụ nhạy cảm."
    )
}

@Serializable
enum class HudMode(val labelVi: String) {
    HUD_2D("HUD 2D Hologram"),
    HUD_3D("HUD 3D OpenGL Core")
}

@Serializable
enum class GraphicsQuality(val labelVi: String, val targetFps: Int, val particleCount: Int, val sphereBands: Int) {
    PERFORMANCE("Chế độ Hiệu năng (Tiết kiệm pin)", 45, 220, 16),
    HIGH_QUALITY("Chế độ Chất lượng cao (Snapdragon 8 Elite)", 60, 720, 28)
}

@Serializable
enum class HudColorTheme(val labelVi: String, val primaryHex: Long, val secondaryHex: Long) {
    CYAN_CORE("Cyan Nguyên Bản", 0xFF00E5FF, 0xFF0091EA),
    ARC_BLUE("Arc Reactor Xanh Lam", 0xFF40C4FF, 0xFF2979FF),
    EMERALD_MATRIX("Ngọc Lục Bảo Chiến Thuật", 0xFF00E676, 0xFF00BFA5),
    AMBER_TACTICAL("Hổ Phách Cảnh Giới", 0xFFFFAB00, 0xFFFF6D00)
}

@Serializable
enum class AiProviderType(
    val displayName: String,
    val defaultBaseUrl: String,
    val defaultModel: String,
    val requiresApiKey: Boolean,
    val isCloud: Boolean
) {
    OFFLINE_LOCAL_RULES(
        displayName = "JARVIS Offline Core (Trên thiết bị)",
        defaultBaseUrl = "",
        defaultModel = "jarvis-local-v0.1",
        requiresApiKey = false,
        isCloud = false
    ),
    GEMINI(
        displayName = "Google Gemini API",
        defaultBaseUrl = "https://generativelanguage.googleapis.com/v1beta",
        defaultModel = "gemini-2.0-flash",
        requiresApiKey = true,
        isCloud = true
    ),
    OPENAI(
        displayName = "OpenAI API",
        defaultBaseUrl = "https://api.openai.com/v1",
        defaultModel = "gpt-4o-mini",
        requiresApiKey = true,
        isCloud = true
    ),
    OPENAI_COMPATIBLE(
        displayName = "OpenAI-Compatible Cloud API",
        defaultBaseUrl = "https://api.openai.com/v1",
        defaultModel = "gpt-4o-mini",
        requiresApiKey = true,
        isCloud = true
    ),
    LOCAL_LLM_HTTP(
        displayName = "Local LLM (Ollama / llama.cpp / LM Studio)",
        defaultBaseUrl = "http://127.0.0.1:11434/v1",
        defaultModel = "llama3.2:3b",
        requiresApiKey = false,
        isCloud = false
    )
}

@Serializable
enum class IntentCategory(val labelVi: String) {
    CHAT("Trò chuyện"),
    SEARCH("Tìm kiếm & Thời tiết"),
    OPEN_APP("Mở ứng dụng"),
    DEVICE_CONTROL("Điều khiển thiết bị"),
    FILE_OPERATION("Quản lý tệp & Tài liệu"),
    CAMERA_VISION("Thị giác máy tính"),
    NOTIFICATION("Trung tâm thông báo"),
    REMINDER("Báo thức & Nhắc nhở"),
    AUTOMATION("Tự động hóa kịch bản"),
    SYSTEM_INFORMATION("Giám sát hệ thống")
}

@Serializable
enum class FeatureImplementationStatus(val badge: String, val descriptionVi: String) {
    IMPLEMENTED("IMPLEMENTED", "Đã lập trình đầy đủ mã nguồn thực thi"),
    TESTED("TESTED", "Đã kiểm thử tự động/build thực tế"),
    REQUIRES_PERMISSION("REQUIRES_PERMISSION", "Hoạt động khi người dùng cấp quyền Android"),
    ANDROID_RESTRICTED("ANDROID_RESTRICTED", "Bị hệ điều hành Android giới hạn, chuyển sang trang cài đặt tương ứng"),
    NOT_IMPLEMENTED("NOT_IMPLEMENTED", "Chưa triển khai trong phiên bản 0.1")
}

@Serializable
enum class JarvisModuleId(val titleVi: String, val titleEn: String) {
    AI_ASSISTANT("Trợ lý AI", "AI Assistant"),
    VOICE_CONTROL("Điều khiển Giọng nói", "Voice Control"),
    DEVICE_CONTROL("Điều khiển Thiết bị", "Device Control"),
    APP_MANAGER("Quản lý Ứng dụng", "App Manager"),
    CAMERA_VISION("Thị giác Camera", "Camera Vision"),
    FILE_ASSISTANT("Trợ lý Tệp tin", "File Assistant"),
    NOTIFICATION_CENTER("Trung tâm Thông báo", "Notification Center"),
    SYSTEM_MONITOR("Giám sát Hệ thống", "System Monitor"),
    AUTOMATION("Tự động hóa", "Automation"),
    MEMORY("Bộ nhớ JARVIS", "Memory"),
    WEB_SEARCH("Tìm kiếm & Thời tiết", "Web Search"),
    SETTINGS("Cài đặt Hệ thống", "Settings")
}
