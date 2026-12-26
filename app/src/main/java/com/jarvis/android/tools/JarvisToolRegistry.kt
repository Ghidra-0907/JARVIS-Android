package com.jarvis.android.tools

import android.Manifest
import com.jarvis.android.core.model.JarvisModuleId
import com.jarvis.android.core.model.PersonalizationConfig
import com.jarvis.android.core.model.RiskLevel
import com.jarvis.android.core.model.ToolCallRequest
import com.jarvis.android.core.model.ToolExecutionResult
import com.jarvis.android.core.model.ToolParameterSpec
import com.jarvis.android.core.model.ToolSpec
import com.jarvis.android.device.DeviceController
import com.jarvis.android.device.InstalledAppsManager
import com.jarvis.android.files.FileAssistantManager
import com.jarvis.android.memory.MemoryRepository
import com.jarvis.android.monitor.SystemMonitorManager
import com.jarvis.android.notifications.JarvisNotificationListenerService
import com.jarvis.android.web.WebAndWeatherService
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Strictly registered and validated Tool Calling system for JARVIS.
 * The AI Brain can ONLY invoke registered tools below; arbitrary code execution is impossible.
 */
@Singleton
class JarvisToolRegistry @Inject constructor(
    private val appsManager: InstalledAppsManager,
    private val deviceController: DeviceController,
    private val systemMonitor: SystemMonitorManager,
    private val fileManager: FileAssistantManager,
    private val memoryRepository: MemoryRepository,
    private val webAndWeatherService: WebAndWeatherService
) {
    private val _uiNavigationEvents = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val uiNavigationEvents: SharedFlow<String> = _uiNavigationEvents.asSharedFlow()

    val registeredSpecs: List<ToolSpec> = listOf(
        ToolSpec(
            name = "open_app",
            description = "Mở ứng dụng đã cài trên điện thoại theo tên hoặc packageName (VD: YouTube, Zalo, Chrome, Delta Force).",
            parameters = listOf(ToolParameterSpec("query", "string", "Tên ứng dụng hoặc package")),
            riskLevel = RiskLevel.LOW_RISK_ACTION,
            moduleId = JarvisModuleId.APP_MANAGER
        ),
        ToolSpec(
            name = "toggle_flashlight",
            description = "Bật hoặc tắt đèn pin phần cứng.",
            parameters = listOf(ToolParameterSpec("enabled", "boolean", "true để bật, false để tắt")),
            riskLevel = RiskLevel.LOW_RISK_ACTION,
            moduleId = JarvisModuleId.DEVICE_CONTROL
        ),
        ToolSpec(
            name = "set_volume",
            description = "Điều chỉnh âm lượng hệ thống (0-100%).",
            parameters = listOf(
                ToolParameterSpec("levelPercent", "integer", "Mức âm lượng từ 0 đến 100"),
                ToolParameterSpec("stream", "string", "music, ring, alarm hoặc notification", required = false)
            ),
            riskLevel = RiskLevel.LOW_RISK_ACTION,
            moduleId = JarvisModuleId.DEVICE_CONTROL
        ),
        ToolSpec(
            name = "open_system_settings",
            description = "Mở trang cài đặt Android (main, wifi, bluetooth, display, sound, battery, dnd).",
            parameters = listOf(ToolParameterSpec("section", "string", "Mục cài đặt cần mở")),
            riskLevel = RiskLevel.LOW_RISK_ACTION,
            moduleId = JarvisModuleId.DEVICE_CONTROL
        ),
        ToolSpec(
            name = "adjust_brightness_or_settings",
            description = "Đổi độ sáng màn hình nếu đã cấp quyền hoặc mở cài đặt màn hình.",
            parameters = listOf(ToolParameterSpec("levelPercent", "integer", "Mức độ sáng 1-100", required = false)),
            riskLevel = RiskLevel.LOW_RISK_ACTION,
            moduleId = JarvisModuleId.DEVICE_CONTROL
        ),
        ToolSpec(
            name = "open_dnd_or_toggle",
            description = "Bật/tắt chế độ Không làm phiền (DND) hoặc mở trang cấp quyền DND.",
            parameters = listOf(ToolParameterSpec("enabled", "boolean", "true để bật DND")),
            riskLevel = RiskLevel.LOW_RISK_ACTION,
            moduleId = JarvisModuleId.DEVICE_CONTROL
        ),
        ToolSpec(
            name = "open_system_camera",
            description = "Mở ứng dụng Máy ảnh hệ thống.",
            parameters = emptyList(),
            riskLevel = RiskLevel.LOW_RISK_ACTION,
            moduleId = JarvisModuleId.CAMERA_VISION
        ),
        ToolSpec(
            name = "open_camera_vision",
            description = "Mở mô-đun Camera Vision của JARVIS để nhận diện vật thể, đọc chữ OCR hoặc quét QR.",
            parameters = listOf(ToolParameterSpec("mode", "string", "object, ocr hoặc qr", required = false)),
            requiredPermissions = listOf(Manifest.permission.CAMERA),
            riskLevel = RiskLevel.LOW_RISK_ACTION,
            moduleId = JarvisModuleId.CAMERA_VISION
        ),
        ToolSpec(
            name = "create_alarm",
            description = "Đặt báo thức mới trên Đồng hồ hệ thống.",
            parameters = listOf(
                ToolParameterSpec("hour", "integer", "Giờ 0-23"),
                ToolParameterSpec("minute", "integer", "Phút 0-59"),
                ToolParameterSpec("label", "string", "Nhãn báo thức", required = false)
            ),
            riskLevel = RiskLevel.LOW_RISK_ACTION,
            moduleId = JarvisModuleId.DEVICE_CONTROL
        ),
        ToolSpec(
            name = "create_timer",
            description = "Đặt bộ hẹn giờ đếm ngược theo giây.",
            parameters = listOf(
                ToolParameterSpec("seconds", "integer", "Số giây đếm ngược"),
                ToolParameterSpec("label", "string", "Nhãn hẹn giờ", required = false)
            ),
            riskLevel = RiskLevel.LOW_RISK_ACTION,
            moduleId = JarvisModuleId.DEVICE_CONTROL
        ),
        ToolSpec(
            name = "create_reminder",
            description = "Lưu nhắc nhở cá nhân vào bộ nhớ JARVIS.",
            parameters = listOf(ToolParameterSpec("title", "string", "Nội dung nhắc nhở")),
            riskLevel = RiskLevel.LOW_RISK_ACTION,
            moduleId = JarvisModuleId.MEMORY
        ),
        ToolSpec(
            name = "list_reminders",
            description = "Đọc danh sách nhắc nhở đã lưu.",
            parameters = emptyList(),
            riskLevel = RiskLevel.READ_ONLY,
            moduleId = JarvisModuleId.MEMORY
        ),
        ToolSpec(
            name = "get_system_status",
            description = "Kiểm tra thông số pin, trạng thái sạc, nhiệt độ pin, RAM khả dụng, dung lượng bộ nhớ, mạng, Wi-Fi và Bluetooth.",
            parameters = emptyList(),
            riskLevel = RiskLevel.READ_ONLY,
            moduleId = JarvisModuleId.SYSTEM_MONITOR
        ),
        ToolSpec(
            name = "read_notifications",
            description = "Đọc các thông báo hiện có từ Notification Center (tự động ẩn nội dung OTP/nhạy cảm).",
            parameters = listOf(ToolParameterSpec("limit", "integer", "Số thông báo tối đa", required = false)),
            riskLevel = RiskLevel.READ_ONLY,
            moduleId = JarvisModuleId.NOTIFICATION_CENTER
        ),
        ToolSpec(
            name = "get_weather",
            description = "Xem thời tiết thực tế tại thành phố/địa điểm qua Open-Meteo.",
            parameters = listOf(ToolParameterSpec("location", "string", "Tên thành phố")),
            riskLevel = RiskLevel.READ_ONLY,
            moduleId = JarvisModuleId.WEB_SEARCH
        ),
        ToolSpec(
            name = "search_web",
            description = "Tìm kiếm thông tin trên Internet (DuckDuckGo & Wikipedia).",
            parameters = listOf(ToolParameterSpec("query", "string", "Từ khóa tìm kiếm")),
            riskLevel = RiskLevel.READ_ONLY,
            moduleId = JarvisModuleId.WEB_SEARCH
        ),
        ToolSpec(
            name = "search_youtube",
            description = "Tìm kiếm video trên YouTube.",
            parameters = listOf(ToolParameterSpec("query", "string", "Nội dung video cần tìm")),
            riskLevel = RiskLevel.LOW_RISK_ACTION,
            moduleId = JarvisModuleId.WEB_SEARCH
        ),
        ToolSpec(
            name = "create_note",
            description = "Tạo tệp ghi chú văn bản mới trong không gian làm việc JARVIS.",
            parameters = listOf(
                ToolParameterSpec("title", "string", "Tiêu đề tệp"),
                ToolParameterSpec("content", "string", "Nội dung ghi chú")
            ),
            riskLevel = RiskLevel.LOW_RISK_ACTION,
            moduleId = JarvisModuleId.FILE_ASSISTANT
        ),
        ToolSpec(
            name = "search_media_files",
            description = "Tìm kiếm tệp tin, ảnh, video hoặc ghi chú theo tên.",
            parameters = listOf(ToolParameterSpec("query", "string", "Tên tệp cần tìm")),
            riskLevel = RiskLevel.READ_ONLY,
            moduleId = JarvisModuleId.FILE_ASSISTANT
        ),
        ToolSpec(
            name = "save_memory",
            description = "Ghi nhớ sở thích hoặc thông tin dài hạn khi người dùng cho phép.",
            parameters = listOf(
                ToolParameterSpec("category", "string", "Danh mục ghi nhớ", required = false),
                ToolParameterSpec("content", "string", "Thông tin cần nhớ")
            ),
            riskLevel = RiskLevel.LOW_RISK_ACTION,
            moduleId = JarvisModuleId.MEMORY
        ),
        ToolSpec(
            name = "dial_contact",
            description = "Mở giao diện gọi điện tới liên hệ hoặc số điện thoại (BẮT BUỘC XÁC NHẬN).",
            parameters = listOf(ToolParameterSpec("query", "string", "Tên liên hệ hoặc số điện thoại")),
            riskLevel = RiskLevel.SENSITIVE_ALWAYS_CONFIRM,
            moduleId = JarvisModuleId.DEVICE_CONTROL
        ),
        ToolSpec(
            name = "compose_sms",
            description = "Mở giao diện soạn tin nhắn SMS (BẮT BUỘC XÁC NHẬN).",
            parameters = listOf(
                ToolParameterSpec("recipient", "string", "Người nhận hoặc số điện thoại"),
                ToolParameterSpec("body", "string", "Nội dung đề xuất", required = false)
            ),
            riskLevel = RiskLevel.SENSITIVE_ALWAYS_CONFIRM,
            moduleId = JarvisModuleId.DEVICE_CONTROL
        ),
        ToolSpec(
            name = "delete_note",
            description = "Xóa tệp ghi chú trong kho JARVIS (BẮT BUỘC XÁC NHẬN).",
            parameters = listOf(ToolParameterSpec("fileName", "string", "Tên tệp ghi chú")),
            riskLevel = RiskLevel.SENSITIVE_ALWAYS_CONFIRM,
            moduleId = JarvisModuleId.FILE_ASSISTANT
        ),
        ToolSpec(
            name = "share_note",
            description = "Chia sẻ tệp ghi chú ra ứng dụng ngoài (BẮT BUỘC XÁC NHẬN).",
            parameters = listOf(ToolParameterSpec("fileName", "string", "Tên tệp ghi chú")),
            riskLevel = RiskLevel.SENSITIVE_ALWAYS_CONFIRM,
            moduleId = JarvisModuleId.FILE_ASSISTANT
        )
    )

    fun findSpec(name: String): ToolSpec? = registeredSpecs.firstOrNull { it.name == name }

    suspend fun execute(request: ToolCallRequest, config: PersonalizationConfig): ToolExecutionResult {
        val spec = findSpec(request.toolName)
            ?: return ToolExecutionResult(
                toolName = request.toolName,
                success = false,
                summaryVi = "Từ chối thực thi: Công cụ '${request.toolName}' chưa được đăng ký trong hệ thống an toàn."
            )

        if (spec.moduleId.name in config.disabledModules) {
            return ToolExecutionResult(
                toolName = spec.name,
                success = false,
                summaryVi = "Mô-đun '${spec.moduleId.titleVi}' đang bị tắt trong Cài đặt Bảo mật."
            )
        }

        val args = request.arguments
        return when (spec.name) {
            "open_app" -> {
                val query = args["query"] ?: args["packageName"] ?: ""
                if (query.isBlank()) {
                    return ToolExecutionResult("open_app", false, "Thiếu tên ứng dụng cần mở.")
                }
                val match = appsManager.findBestMatchingApp(query)
                if (match == null) {
                    ToolExecutionResult(
                        toolName = "open_app",
                        success = false,
                        summaryVi = "Không tìm thấy ứng dụng '$query' trên thiết bị.",
                        data = mapOf("missingAppQuery" to query)
                    )
                } else {
                    val launched = appsManager.launchApp(match.packageName)
                    if (launched) {
                        memoryRepository.recordToolOutcome("Đã mở ${match.appName}", openedAppQuery = match.appName)
                        ToolExecutionResult(
                            toolName = "open_app",
                            success = true,
                            summaryVi = "Đang mở ${match.appName}.",
                            data = mapOf("packageName" to match.packageName, "appName" to match.appName)
                        )
                    } else {
                        ToolExecutionResult("open_app", false, "Không thể khởi chạy ${match.appName}.")
                    }
                }
            }

            "toggle_flashlight" -> {
                val enabled = args["enabled"]?.toBooleanStrictOrNull() ?: true
                deviceController.toggleFlashlight(enabled)
            }

            "set_volume" -> {
                val level = args["levelPercent"]?.toIntOrNull() ?: args["level"]?.toIntOrNull() ?: 50
                val stream = args["stream"] ?: "music"
                deviceController.setVolumePercent(level, stream)
            }

            "open_system_settings" -> {
                deviceController.openSystemSettings(args["section"] ?: "main")
            }

            "adjust_brightness_or_settings" -> {
                deviceController.adjustBrightnessOrOpenSettings(args["levelPercent"]?.toIntOrNull())
            }

            "open_dnd_or_toggle" -> {
                val enable = args["enabled"]?.toBooleanStrictOrNull() ?: true
                deviceController.setDoNotDisturbOrOpenSettings(enable)
            }

            "open_system_camera" -> deviceController.openSystemCamera()

            "open_camera_vision" -> {
                val mode = args["mode"] ?: "object"
                _uiNavigationEvents.tryEmit("camera_vision?mode=$mode")
                ToolExecutionResult(
                    toolName = "open_camera_vision",
                    success = true,
                    summaryVi = "Đã kích hoạt màn hình Thị giác Camera ($mode)."
                )
            }

            "create_alarm" -> {
                val hour = args["hour"]?.toIntOrNull() ?: 7
                val min = args["minute"]?.toIntOrNull() ?: 0
                val label = args["label"] ?: "Báo thức JARVIS"
                deviceController.createAlarm(hour, min, label)
            }

            "create_timer" -> {
                val sec = args["seconds"]?.toIntOrNull() ?: 300
                val label = args["label"] ?: "Hẹn giờ JARVIS"
                deviceController.createTimer(sec, label)
            }

            "create_reminder" -> {
                val title = args["title"].orEmpty().trim()
                if (title.isBlank()) return ToolExecutionResult("create_reminder", false, "Nội dung nhắc nhở trống.")
                val res = memoryRepository.saveLongTermMemory("REMINDER", "Nhắc nhở", title, bypassEnabledCheck = true)
                if (res.isSuccess) {
                    ToolExecutionResult("create_reminder", true, "Đã lưu nhắc nhở: '$title'.")
                } else {
                    ToolExecutionResult("create_reminder", false, res.exceptionOrNull()?.message ?: "Không thể lưu nhắc nhở.")
                }
            }

            "list_reminders" -> {
                val reminders = memoryRepository.getReminders()
                if (reminders.isEmpty()) {
                    ToolExecutionResult("list_reminders", true, "Hiện không có nhắc nhở nào đang chờ.")
                } else {
                    val listText = reminders.take(6).joinToString("\n") { "• ${it.memoryValue}" }
                    ToolExecutionResult("list_reminders", true, "Danh sách nhắc nhở của bạn:\n$listText")
                }
            }

            "get_system_status" -> {
                val s = systemMonitor.refresh()
                val thermalHint = when {
                    s.batteryTempCelsius >= 41f -> " Cảnh báo: Nhiệt độ pin (${s.batteryTempCelsius}°C) đang khá ấm, đề xuất bật chế độ đồ họa Performance hoặc tạm đóng ứng dụng nền nặng."
                    s.availableRamMb < 2048 -> " Đề xuất: RAM khả dụng còn ${s.availableRamMb} MB, bạn nên đóng bớt các ứng dụng nền trước khi chơi game nặng."
                    else -> " Thiết bị đạt trạng thái nhiệt độ và bộ nhớ tối ưu."
                }
                ToolExecutionResult(
                    toolName = "get_system_status",
                    success = true,
                    summaryVi = "Pin ${s.batteryPercent}% (${s.chargePlugType}, ${s.batteryTempCelsius}°C) | RAM trống ${s.availableRamMb}/${s.totalRamMb} MB | Lưu trữ trống ${"%.1f".format(s.freeStorageGb)}/${"%.1f".format(s.totalStorageGb)} GB | Mạng: ${s.networkTypeLabel}.$thermalHint"
                )
            }

            "read_notifications" -> {
                if (!JarvisNotificationListenerService.isConnected.value) {
                    ToolExecutionResult(
                        toolName = "read_notifications",
                        success = false,
                        summaryVi = "Chưa bật quyền Truy cập Thông báo cho JARVIS trong Cài đặt hệ thống.",
                        missingPermission = "BIND_NOTIFICATION_LISTENER_SERVICE"
                    )
                } else {
                    val limit = (args["limit"]?.toIntOrNull() ?: 5).coerceIn(1, 15)
                    val list = JarvisNotificationListenerService.notifications.value.take(limit)
                    if (list.isEmpty()) {
                        ToolExecutionResult("read_notifications", true, "Hiện không có thông báo mới nào.")
                    } else {
                        val summary = list.joinToString("\n") { n ->
                            val safeBody = if (n.isSensitive) "[Nội dung nhạy cảm đã ẩn]" else n.text.take(90)
                            "• [${n.appLabel}] ${n.title}: $safeBody"
                        }
                        ToolExecutionResult("read_notifications", true, "Có ${list.size} thông báo gần nhất:\n$summary")
                    }
                }
            }

            "get_weather" -> {
                val loc = args["location"] ?: "Ha Noi"
                val wx = webAndWeatherService.getWeather(loc)
                wx.fold(
                    onSuccess = { ToolExecutionResult("get_weather", true, it.toSummaryVi()) },
                    onFailure = { ToolExecutionResult("get_weather", false, "Không lấy được thời tiết: ${it.message}", errorDetail = it.message) }
                )
            }

            "search_web" -> {
                val q = args["query"].orEmpty()
                val res = webAndWeatherService.searchWeb(q)
                res.fold(
                    onSuccess = { items ->
                        val top = items.take(3).joinToString("\n") { "• ${it.title}: ${it.snippet.take(140)} (${it.source})" }
                        ToolExecutionResult("search_web", true, "Kết quả tra cứu cho '$q':\n$top")
                    },
                    onFailure = { ToolExecutionResult("search_web", false, "Lỗi tìm kiếm web: ${it.message}", errorDetail = it.message) }
                )
            }

            "search_youtube" -> {
                deviceController.searchYouTube(args["query"].orEmpty())
            }

            "create_note" -> {
                val title = args["title"] ?: "Ghi chú JARVIS"
                val content = args["content"].orEmpty()
                val created = fileManager.createOrSaveNote(title, content)
                ToolExecutionResult("create_note", true, "Đã tạo tệp ghi chú '${created.name}'.")
            }

            "search_media_files" -> {
                val q = args["query"].orEmpty()
                val found = fileManager.searchDeviceFiles(q)
                if (found.isEmpty()) {
                    ToolExecutionResult("search_media_files", true, "Không tìm thấy tệp nào khớp với '$q'.")
                } else {
                    val preview = found.take(6).joinToString("\n") { "• ${it.displayName} (${it.mimeType})" }
                    ToolExecutionResult("search_media_files", true, "Tìm thấy ${found.size} tệp:\n$preview")
                }
            }

            "save_memory" -> {
                val cat = args["category"] ?: "USER_FACT"
                val content = args["content"].orEmpty()
                val saved = memoryRepository.saveLongTermMemory(cat, "Ghi nhớ người dùng", content)
                saved.fold(
                    onSuccess = { ToolExecutionResult("save_memory", true, "Đã ghi nhớ: '$content'.") },
                    onFailure = { ToolExecutionResult("save_memory", false, it.message ?: "Không thể lưu bộ nhớ.") }
                )
            }

            "dial_contact" -> deviceController.openDialer(args["query"].orEmpty())
            "compose_sms" -> deviceController.openSmsComposer(args["recipient"].orEmpty(), args["body"].orEmpty())

            "delete_note" -> {
                val name = args["fileName"].orEmpty()
                val ok = fileManager.deleteWorkspaceNote(name)
                ToolExecutionResult("delete_note", ok, if (ok) "Đã xóa tệp '$name'." else "Không tìm thấy tệp '$name'.")
            }

            "share_note" -> {
                val name = args["fileName"].orEmpty()
                val ok = fileManager.shareWorkspaceNote(name)
                ToolExecutionResult("share_note", ok, if (ok) "Đã mở bảng chia sẻ cho '$name'." else "Không tìm thấy tệp '$name'.")
            }

            else -> ToolExecutionResult(spec.name, false, "Công cụ chưa có trình xử lý.")
        }
    }
}
