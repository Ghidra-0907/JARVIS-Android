package com.jarvis.android.tools

import android.Manifest
import android.content.Context
import android.content.Intent
import android.net.Uri
import com.jarvis.android.core.model.HudMode
import com.jarvis.android.core.model.JarvisLanguage
import com.jarvis.android.core.model.JarvisModuleId
import com.jarvis.android.core.model.PersonalizationConfig
import com.jarvis.android.core.model.RiskLevel
import com.jarvis.android.core.model.ToolCallRequest
import com.jarvis.android.core.model.ToolExecutionResult
import com.jarvis.android.core.model.ToolParameterSpec
import com.jarvis.android.core.model.ToolSpec
import com.jarvis.android.data.preferences.JarvisPreferencesRepository
import com.jarvis.android.device.DeviceController
import com.jarvis.android.device.InstalledAppsManager
import com.jarvis.android.files.FileAssistantManager
import com.jarvis.android.memory.MemoryRepository
import com.jarvis.android.monitor.SystemMonitorManager
import com.jarvis.android.notifications.JarvisNotificationListenerService
import com.jarvis.android.security.PermissionHelper
import com.jarvis.android.web.WebAndWeatherService
import com.jarvis.android.web.WebSearchResultItem
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Upgraded v0.2.0 Bilingual Tool Registry:
 * - Adds voice-controlled 2D/3D HUD switching (`switch_hud_mode`)
 * - Adds search context follow-up (`open_search_result`) and voice settings navigation (`open_jarvis_screen`)
 * - Enforces mandatory approval & Android OS permission verification on ALL Camera and sensitive operations
 * - Produces natural, concise bilingual (English & Vietnamese) JARVIS feedback
 */
@Singleton
class JarvisToolRegistry @Inject constructor(
    @ApplicationContext private val context: Context,
    private val preferencesRepository: JarvisPreferencesRepository,
    private val permissionHelper: PermissionHelper,
    private val appsManager: InstalledAppsManager,
    private val deviceController: DeviceController,
    private val systemMonitor: SystemMonitorManager,
    private val fileManager: FileAssistantManager,
    private val memoryRepository: MemoryRepository,
    private val webAndWeatherService: WebAndWeatherService
) {
    private val _uiNavigationEvents = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val uiNavigationEvents: SharedFlow<String> = _uiNavigationEvents.asSharedFlow()

    private val _lastSearchResults = MutableStateFlow<List<WebSearchResultItem>>(emptyList())
    val lastSearchResults: StateFlow<List<WebSearchResultItem>> = _lastSearchResults.asStateFlow()

    /** Single-use token proving camera activation was explicitly approved via voice/user consent. */
    @Volatile var approvedCameraSessionActive: Boolean = false
        private set

    fun consumeApprovedCameraSession(): Boolean {
        val active = approvedCameraSessionActive
        approvedCameraSessionActive = false
        return active
    }

    val registeredSpecs: List<ToolSpec> = listOf(
        ToolSpec(
            name = "switch_hud_mode",
            description = "Switch JARVIS visual interface between 2D flat mode and 3D holographic OpenGL mode ('2D' or '3D').",
            parameters = listOf(ToolParameterSpec("mode", "string", "2D or 3D")),
            riskLevel = RiskLevel.READ_ONLY, // Instant voice switching preserved across all modes per PART 3
            moduleId = JarvisModuleId.SETTINGS
        ),
        ToolSpec(
            name = "open_jarvis_screen",
            description = "Navigate to a secondary JARVIS settings or module screen.",
            parameters = listOf(ToolParameterSpec("route", "string", "Target route id")),
            riskLevel = RiskLevel.READ_ONLY,
            moduleId = JarvisModuleId.SETTINGS
        ),
        ToolSpec(
            name = "open_app",
            description = "Launch an installed Android application by name or package (e.g. YouTube, Zalo, Chrome, Delta Force).",
            parameters = listOf(ToolParameterSpec("query", "string", "Application name or package")),
            riskLevel = RiskLevel.LOW_RISK_ACTION,
            moduleId = JarvisModuleId.APP_MANAGER
        ),
        ToolSpec(
            name = "toggle_flashlight",
            description = "Turn hardware torch/flashlight on or off.",
            parameters = listOf(ToolParameterSpec("enabled", "boolean", "true to turn on, false to turn off")),
            riskLevel = RiskLevel.LOW_RISK_ACTION,
            moduleId = JarvisModuleId.DEVICE_CONTROL
        ),
        ToolSpec(
            name = "set_volume",
            description = "Set system volume percentage (0-100).",
            parameters = listOf(
                ToolParameterSpec("levelPercent", "integer", "0 to 100"),
                ToolParameterSpec("stream", "string", "music, ring, alarm, or notification", required = false)
            ),
            riskLevel = RiskLevel.LOW_RISK_ACTION,
            moduleId = JarvisModuleId.DEVICE_CONTROL
        ),
        ToolSpec(
            name = "open_system_settings",
            description = "Open Android system settings page (main, wifi, bluetooth, display, sound, battery, dnd).",
            parameters = listOf(ToolParameterSpec("section", "string", "Settings section")),
            riskLevel = RiskLevel.LOW_RISK_ACTION,
            moduleId = JarvisModuleId.DEVICE_CONTROL
        ),
        ToolSpec(
            name = "adjust_brightness_or_settings",
            description = "Adjust display brightness if permitted or open display settings.",
            parameters = listOf(ToolParameterSpec("levelPercent", "integer", "1-100", required = false)),
            riskLevel = RiskLevel.LOW_RISK_ACTION,
            moduleId = JarvisModuleId.DEVICE_CONTROL
        ),
        ToolSpec(
            name = "open_dnd_or_toggle",
            description = "Enable/disable Do Not Disturb or open DND policy settings.",
            parameters = listOf(ToolParameterSpec("enabled", "boolean", "true to enable")),
            riskLevel = RiskLevel.LOW_RISK_ACTION,
            moduleId = JarvisModuleId.DEVICE_CONTROL
        ),
        ToolSpec(
            name = "open_system_camera",
            description = "Open system camera app (REQUIRES EXPLICIT CAMERA APPROVAL).",
            parameters = emptyList(),
            requiredPermissions = listOf(Manifest.permission.CAMERA),
            riskLevel = RiskLevel.SENSITIVE_ALWAYS_CONFIRM,
            moduleId = JarvisModuleId.CAMERA_VISION
        ),
        ToolSpec(
            name = "open_camera_vision",
            description = "Activate JARVIS Camera Vision for object recognition, OCR, or QR scanning (REQUIRES EXPLICIT CAMERA APPROVAL).",
            parameters = listOf(ToolParameterSpec("mode", "string", "object, ocr, or qr", required = false)),
            requiredPermissions = listOf(Manifest.permission.CAMERA),
            riskLevel = RiskLevel.SENSITIVE_ALWAYS_CONFIRM,
            moduleId = JarvisModuleId.CAMERA_VISION
        ),
        ToolSpec(
            name = "create_alarm",
            description = "Create an alarm in the system Clock app.",
            parameters = listOf(
                ToolParameterSpec("hour", "integer", "0-23"),
                ToolParameterSpec("minute", "integer", "0-59"),
                ToolParameterSpec("label", "string", "Alarm label", required = false)
            ),
            riskLevel = RiskLevel.LOW_RISK_ACTION,
            moduleId = JarvisModuleId.DEVICE_CONTROL
        ),
        ToolSpec(
            name = "create_timer",
            description = "Create a countdown timer in seconds.",
            parameters = listOf(
                ToolParameterSpec("seconds", "integer", "Countdown seconds"),
                ToolParameterSpec("label", "string", "Timer label", required = false)
            ),
            riskLevel = RiskLevel.LOW_RISK_ACTION,
            moduleId = JarvisModuleId.DEVICE_CONTROL
        ),
        ToolSpec(
            name = "create_reminder",
            description = "Save a personal reminder to JARVIS memory.",
            parameters = listOf(ToolParameterSpec("title", "string", "Reminder text")),
            riskLevel = RiskLevel.LOW_RISK_ACTION,
            moduleId = JarvisModuleId.MEMORY
        ),
        ToolSpec(
            name = "list_reminders",
            description = "Read saved reminders.",
            parameters = emptyList(),
            riskLevel = RiskLevel.READ_ONLY,
            moduleId = JarvisModuleId.MEMORY
        ),
        ToolSpec(
            name = "get_system_status",
            description = "Retrieve verified battery percentage, battery temperature, charging state, RAM, storage, and connectivity.",
            parameters = emptyList(),
            riskLevel = RiskLevel.READ_ONLY,
            moduleId = JarvisModuleId.SYSTEM_MONITOR
        ),
        ToolSpec(
            name = "read_notifications",
            description = "Read recent notifications while masking OTP/sensitive data.",
            parameters = listOf(ToolParameterSpec("limit", "integer", "Max count", required = false)),
            riskLevel = RiskLevel.READ_ONLY,
            moduleId = JarvisModuleId.NOTIFICATION_CENTER
        ),
        ToolSpec(
            name = "get_weather",
            description = "Fetch live weather forecast for a city via Open-Meteo.",
            parameters = listOf(ToolParameterSpec("location", "string", "City name")),
            riskLevel = RiskLevel.READ_ONLY,
            moduleId = JarvisModuleId.WEB_SEARCH
        ),
        ToolSpec(
            name = "search_web",
            description = "Search the Internet for real information and store results for follow-up.",
            parameters = listOf(ToolParameterSpec("query", "string", "Search query")),
            riskLevel = RiskLevel.READ_ONLY,
            moduleId = JarvisModuleId.WEB_SEARCH
        ),
        ToolSpec(
            name = "open_search_result",
            description = "Open a result from the most recent web search by 1-based index (e.g. 1 for first result).",
            parameters = listOf(ToolParameterSpec("index", "integer", "1-based index")),
            riskLevel = RiskLevel.LOW_RISK_ACTION,
            moduleId = JarvisModuleId.WEB_SEARCH
        ),
        ToolSpec(
            name = "search_youtube",
            description = "Search YouTube for videos.",
            parameters = listOf(ToolParameterSpec("query", "string", "Video query")),
            riskLevel = RiskLevel.LOW_RISK_ACTION,
            moduleId = JarvisModuleId.WEB_SEARCH
        ),
        ToolSpec(
            name = "create_note",
            description = "Create a text note in JARVIS workspace.",
            parameters = listOf(
                ToolParameterSpec("title", "string", "Note title"),
                ToolParameterSpec("content", "string", "Note content")
            ),
            riskLevel = RiskLevel.LOW_RISK_ACTION,
            moduleId = JarvisModuleId.FILE_ASSISTANT
        ),
        ToolSpec(
            name = "search_media_files",
            description = "Search local files and notes by filename.",
            parameters = listOf(ToolParameterSpec("query", "string", "Filename query")),
            riskLevel = RiskLevel.READ_ONLY,
            moduleId = JarvisModuleId.FILE_ASSISTANT
        ),
        ToolSpec(
            name = "save_memory",
            description = "Save permitted user fact or preference to long-term memory.",
            parameters = listOf(
                ToolParameterSpec("category", "string", "Category", required = false),
                ToolParameterSpec("content", "string", "Fact to remember")
            ),
            riskLevel = RiskLevel.LOW_RISK_ACTION,
            moduleId = JarvisModuleId.MEMORY
        ),
        ToolSpec(
            name = "dial_contact",
            description = "Open phone dialer for a contact or number (REQUIRES VOICE APPROVAL).",
            parameters = listOf(ToolParameterSpec("query", "string", "Contact name or phone number")),
            riskLevel = RiskLevel.SENSITIVE_ALWAYS_CONFIRM,
            moduleId = JarvisModuleId.DEVICE_CONTROL
        ),
        ToolSpec(
            name = "compose_sms",
            description = "Open SMS composer (REQUIRES VOICE APPROVAL).",
            parameters = listOf(
                ToolParameterSpec("recipient", "string", "Recipient name or number"),
                ToolParameterSpec("body", "string", "Draft message", required = false)
            ),
            riskLevel = RiskLevel.SENSITIVE_ALWAYS_CONFIRM,
            moduleId = JarvisModuleId.DEVICE_CONTROL
        ),
        ToolSpec(
            name = "delete_note",
            description = "Delete a workspace note (REQUIRES VOICE APPROVAL).",
            parameters = listOf(ToolParameterSpec("fileName", "string", "Note file name")),
            riskLevel = RiskLevel.SENSITIVE_ALWAYS_CONFIRM,
            moduleId = JarvisModuleId.FILE_ASSISTANT
        ),
        ToolSpec(
            name = "share_note",
            description = "Share a workspace note externally (REQUIRES VOICE APPROVAL).",
            parameters = listOf(ToolParameterSpec("fileName", "string", "Note file name")),
            riskLevel = RiskLevel.SENSITIVE_ALWAYS_CONFIRM,
            moduleId = JarvisModuleId.FILE_ASSISTANT
        )
    )

    fun findSpec(name: String): ToolSpec? = registeredSpecs.firstOrNull { it.name == name }

    suspend fun execute(
        request: ToolCallRequest,
        config: PersonalizationConfig,
        language: JarvisLanguage = JarvisLanguage.VI
    ): ToolExecutionResult {
        val en = language == JarvisLanguage.EN
        val spec = findSpec(request.toolName)
            ?: return ToolExecutionResult(
                toolName = request.toolName,
                success = false,
                summaryVi = if (en) "Execution denied: unregistered tool '${request.toolName}'."
                else "Từ chối thực thi: Công cụ '${request.toolName}' chưa được đăng ký."
            )

        if (spec.moduleId != JarvisModuleId.SETTINGS && spec.moduleId.name in config.disabledModules) {
            return ToolExecutionResult(
                toolName = spec.name,
                success = false,
                summaryVi = if (en) "Module '${spec.moduleId.titleEn}' is currently disabled in Security Settings."
                else "Mô-đun '${spec.moduleId.titleVi}' đang bị tắt trong Cài đặt Bảo mật."
            )
        }

        // Verify mandatory OS runtime permissions before executing protected tools
        for (perm in spec.requiredPermissions) {
            if (!permissionHelper.hasRuntimePermission(perm)) {
                return ToolExecutionResult(
                    toolName = spec.name,
                    success = false,
                    summaryVi = if (en) "Android system permission '$perm' has not been granted yet."
                    else "Quyền hệ thống Android '$perm' chưa được cấp.",
                    requiresUserAction = true,
                    missingPermission = perm
                )
            }
        }

        val args = request.arguments
        return when (spec.name) {
            "switch_hud_mode" -> {
                val rawMode = args["mode"].orEmpty().uppercase()
                val targetMode = if (rawMode.contains("2D") || rawMode.contains("FLAT")) HudMode.HUD_2D else HudMode.HUD_3D
                preferencesRepository.update { it.copy(hudMode = targetMode) }
                val msg = if (targetMode == HudMode.HUD_3D) {
                    if (en) "Certainly. Switching to holographic mode."
                    else "Rõ. Đang chuyển sang giao diện hologram 3D."
                } else {
                    if (en) "Certainly. Returning to the 2D interface."
                    else "Rõ. Đang chuyển sang giao diện phẳng 2D."
                }
                ToolExecutionResult(
                    toolName = "switch_hud_mode",
                    success = true,
                    summaryVi = msg,
                    data = mapOf("hudMode" to targetMode.name)
                )
            }

            "open_jarvis_screen" -> {
                val route = args["route"].orEmpty().ifBlank { "personalization" }
                _uiNavigationEvents.tryEmit(route)
                ToolExecutionResult(
                    toolName = "open_jarvis_screen",
                    success = true,
                    summaryVi = if (en) "Certainly. Opening settings." else "Rõ. Đang mở màn hình cài đặt."
                )
            }

            "open_app" -> {
                val query = args["query"] ?: args["packageName"] ?: ""
                if (query.isBlank()) {
                    return ToolExecutionResult("open_app", false, if (en) "Application name is missing." else "Thiếu tên ứng dụng cần mở.")
                }
                val match = appsManager.findBestMatchingApp(query)
                if (match == null) {
                    ToolExecutionResult(
                        toolName = "open_app",
                        success = false,
                        summaryVi = if (en) "I could not find '$query' installed on this device."
                        else "Không tìm thấy ứng dụng '$query' trên thiết bị.",
                        data = mapOf("missingAppQuery" to query)
                    )
                } else {
                    val launched = appsManager.launchApp(match.packageName)
                    if (launched) {
                        memoryRepository.recordToolOutcome("Opened ${match.appName}", openedAppQuery = match.appName)
                        ToolExecutionResult(
                            toolName = "open_app",
                            success = true,
                            summaryVi = if (en) "Certainly. Opening ${match.appName}." else "Rõ. Đang mở ${match.appName}.",
                            data = mapOf("packageName" to match.packageName, "appName" to match.appName)
                        )
                    } else {
                        ToolExecutionResult(
                            "open_app",
                            false,
                            if (en) "Unable to launch ${match.appName}." else "Không thể khởi chạy ${match.appName}."
                        )
                    }
                }
            }

            "toggle_flashlight" -> {
                val enabled = args["enabled"]?.toBooleanStrictOrNull() ?: true
                val res = deviceController.toggleFlashlight(enabled)
                if (en) {
                    res.copy(
                        summaryVi = if (res.success) {
                            if (enabled) "Certainly. Flashlight is now on." else "Flashlight turned off."
                        } else "Unable to control the flashlight right now."
                    )
                } else res
            }

            "set_volume" -> {
                val level = args["levelPercent"]?.toIntOrNull() ?: args["level"]?.toIntOrNull() ?: 50
                val stream = args["stream"] ?: "music"
                val res = deviceController.setVolumePercent(level, stream)
                if (en && res.success) {
                    res.copy(summaryVi = "Volume set to ${level.coerceIn(0, 100)} percent.")
                } else res
            }

            "open_system_settings" -> {
                val section = args["section"] ?: "main"
                val res = deviceController.openSystemSettings(section)
                if (en && res.success) {
                    res.copy(summaryVi = "Certainly. Opening $section settings.")
                } else res
            }

            "adjust_brightness_or_settings" -> {
                val res = deviceController.adjustBrightnessOrOpenSettings(args["levelPercent"]?.toIntOrNull())
                if (en) {
                    res.copy(
                        summaryVi = if (res.androidRestrictedFallbackUsed) {
                            "Android requires system permission to modify brightness directly. Opening Display Settings for you."
                        } else "Display brightness updated."
                    )
                } else res
            }

            "open_dnd_or_toggle" -> {
                val enable = args["enabled"]?.toBooleanStrictOrNull() ?: true
                val res = deviceController.setDoNotDisturbOrOpenSettings(enable)
                if (en) {
                    res.copy(
                        summaryVi = if (res.success) {
                            if (enable) "Do Not Disturb enabled." else "Do Not Disturb disabled."
                        } else "Do Not Disturb access is required. Opening Android policy settings."
                    )
                } else res
            }

            "open_system_camera" -> {
                val res = deviceController.openSystemCamera()
                if (en) res.copy(summaryVi = if (res.success) "Certainly. Activating system camera." else "Unable to open system camera.")
                else res
            }

            "open_camera_vision" -> {
                val mode = args["mode"] ?: "object"
                approvedCameraSessionActive = true
                _uiNavigationEvents.tryEmit("camera_vision?mode=$mode")
                ToolExecutionResult(
                    toolName = "open_camera_vision",
                    success = true,
                    summaryVi = if (en) "Certainly. Activating camera vision."
                    else "Rõ. Đang kích hoạt Thị giác Camera."
                )
            }

            "create_alarm" -> {
                val hour = args["hour"]?.toIntOrNull() ?: 7
                val min = args["minute"]?.toIntOrNull() ?: 0
                val label = args["label"] ?: "JARVIS"
                val res = deviceController.createAlarm(hour, min, label)
                if (en && res.success) {
                    res.copy(summaryVi = "Setting an alarm for %02d:%02d.".format(hour, min))
                } else res
            }

            "create_timer" -> {
                val sec = args["seconds"]?.toIntOrNull() ?: 300
                val label = args["label"] ?: "JARVIS"
                val res = deviceController.createTimer(sec, label)
                if (en && res.success) {
                    res.copy(summaryVi = "Timer set for $sec seconds.")
                } else res
            }

            "create_reminder" -> {
                val title = args["title"].orEmpty().trim()
                if (title.isBlank()) {
                    return ToolExecutionResult("create_reminder", false, if (en) "Reminder content is empty." else "Nội dung nhắc nhở trống.")
                }
                val res = memoryRepository.saveLongTermMemory("REMINDER", "Reminder", title, bypassEnabledCheck = true)
                if (res.isSuccess) {
                    ToolExecutionResult("create_reminder", true, if (en) "Reminder saved: $title." else "Đã lưu nhắc nhở: '$title'.")
                } else {
                    ToolExecutionResult("create_reminder", false, res.exceptionOrNull()?.message ?: "Failed to save reminder.")
                }
            }

            "list_reminders" -> {
                val reminders = memoryRepository.getReminders()
                if (reminders.isEmpty()) {
                    ToolExecutionResult("list_reminders", true, if (en) "You have no pending reminders." else "Hiện không có nhắc nhở nào.")
                } else {
                    val listText = reminders.take(5).joinToString("; ") { it.memoryValue }
                    ToolExecutionResult(
                        "list_reminders",
                        true,
                        if (en) "Your reminders: $listText" else "Danh sách nhắc nhở: $listText"
                    )
                }
            }

            "get_system_status" -> {
                val s = systemMonitor.refresh()
                if (en) {
                    val chargeNote = if (s.isCharging) "currently charging" else "on battery"
                    ToolExecutionResult(
                        toolName = "get_system_status",
                        success = true,
                        summaryVi = "Battery is at ${s.batteryPercent} percent, $chargeNote, temperature ${s.batteryTempCelsius}°C. Available RAM is ${s.availableRamMb} of ${s.totalRamMb} megabytes, with ${"%.1f".format(s.freeStorageGb)} gigabytes of free storage."
                    )
                } else {
                    ToolExecutionResult(
                        toolName = "get_system_status",
                        success = true,
                        summaryVi = "Pin hiện còn ${s.batteryPercent}% (${s.chargePlugType}), nhiệt độ ${s.batteryTempCelsius}°C. RAM trống ${s.availableRamMb} trên ${s.totalRamMb} MB, lưu trữ trống ${"%.1f".format(s.freeStorageGb)} GB."
                    )
                }
            }

            "read_notifications" -> {
                if (!JarvisNotificationListenerService.isConnected.value) {
                    ToolExecutionResult(
                        toolName = "read_notifications",
                        success = false,
                        summaryVi = if (en) "Notification Access permission is not enabled for JARVIS yet."
                        else "Chưa bật quyền Truy cập Thông báo cho JARVIS.",
                        missingPermission = "BIND_NOTIFICATION_LISTENER_SERVICE"
                    )
                } else {
                    val limit = (args["limit"]?.toIntOrNull() ?: 5).coerceIn(1, 10)
                    val list = JarvisNotificationListenerService.notifications.value.take(limit)
                    if (list.isEmpty()) {
                        ToolExecutionResult("read_notifications", true, if (en) "You have no new notifications." else "Hiện không có thông báo mới.")
                    } else {
                        val summary = list.joinToString(". ") { n ->
                            val safeBody = if (n.isSensitive) {
                                if (en) "sensitive content hidden" else "nội dung nhạy cảm đã ẩn"
                            } else n.text.take(80)
                            "${n.appLabel}: ${n.title}, $safeBody"
                        }
                        ToolExecutionResult(
                            "read_notifications",
                            true,
                            if (en) "You have ${list.size} recent notifications. $summary"
                            else "Có ${list.size} thông báo gần nhất. $summary"
                        )
                    }
                }
            }

            "get_weather" -> {
                val loc = args["location"] ?: "Hanoi"
                val wx = webAndWeatherService.getWeather(loc)
                wx.fold(
                    onSuccess = { report ->
                        val text = if (en) {
                            "Weather in ${report.locationName}: ${report.temperatureC}°C, feels like ${report.apparentTemperatureC}°C, humidity ${report.humidityPercent} percent, wind ${report.windSpeedKmh} kilometers per hour."
                        } else {
                            report.toSummaryVi()
                        }
                        ToolExecutionResult("get_weather", true, text)
                    },
                    onFailure = {
                        ToolExecutionResult(
                            "get_weather",
                            false,
                            if (en) "Unable to retrieve weather right now: ${it.message}"
                            else "Không lấy được thời tiết: ${it.message}",
                            errorDetail = it.message
                        )
                    }
                )
            }

            "search_web" -> {
                val q = args["query"].orEmpty()
                val res = webAndWeatherService.searchWeb(q)
                res.fold(
                    onSuccess = { items ->
                        _lastSearchResults.value = items
                        val top = items.take(2).joinToString(" ") { "${it.title}: ${it.snippet.take(120)}." }
                        val msg = if (en) {
                            "Here is what I found for $q. $top You can say 'open the first result' to view it."
                        } else {
                            "Kết quả tìm kiếm cho $q: $top Bạn có thể nói 'mở kết quả đầu tiên' để xem chi tiết."
                        }
                        ToolExecutionResult("search_web", true, msg)
                    },
                    onFailure = {
                        ToolExecutionResult(
                            "search_web",
                            false,
                            if (en) "Web search failed: ${it.message}" else "Lỗi tìm kiếm web: ${it.message}",
                            errorDetail = it.message
                        )
                    }
                )
            }

            "open_search_result" -> {
                val idx = (args["index"]?.toIntOrNull() ?: 1).coerceAtLeast(1)
                val cached = _lastSearchResults.value
                val target = cached.getOrNull(idx - 1)
                if (target == null) {
                    ToolExecutionResult(
                        "open_search_result",
                        false,
                        if (en) "There is no previous search result number $idx in memory."
                        else "Chưa có kết quả tìm kiếm số $idx trong ngữ cảnh trước đó."
                    )
                } else {
                    val viewIntent = Intent(Intent.ACTION_VIEW, Uri.parse(target.url))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    context.startActivity(viewIntent)
                    ToolExecutionResult(
                        "open_search_result",
                        true,
                        if (en) "Opening search result $idx: ${target.title}."
                        else "Đang mở kết quả số $idx: ${target.title}."
                    )
                }
            }

            "search_youtube" -> {
                val q = args["query"].orEmpty()
                val res = deviceController.searchYouTube(q)
                if (en && res.success) res.copy(summaryVi = "Searching YouTube for $q.") else res
            }

            "create_note" -> {
                val title = args["title"] ?: "JARVIS Note"
                val content = args["content"].orEmpty()
                val created = fileManager.createOrSaveNote(title, content)
                ToolExecutionResult(
                    "create_note",
                    true,
                    if (en) "Note saved as ${created.name}." else "Đã lưu ghi chú '${created.name}'."
                )
            }

            "search_media_files" -> {
                val q = args["query"].orEmpty()
                val found = fileManager.searchDeviceFiles(q)
                if (found.isEmpty()) {
                    ToolExecutionResult("search_media_files", true, if (en) "No local files matched '$q'." else "Không tìm thấy tệp khớp với '$q'.")
                } else {
                    val names = found.take(4).joinToString(", ") { it.displayName }
                    ToolExecutionResult(
                        "search_media_files",
                        true,
                        if (en) "Found ${found.size} files: $names." else "Tìm thấy ${found.size} tệp: $names."
                    )
                }
            }

            "save_memory" -> {
                val cat = args["category"] ?: "USER_FACT"
                val content = args["content"].orEmpty()
                val saved = memoryRepository.saveLongTermMemory(cat, "User Memory", content)
                saved.fold(
                    onSuccess = { ToolExecutionResult("save_memory", true, if (en) "Noted. I will remember that $content." else "Đã ghi nhớ: '$content'.") },
                    onFailure = { ToolExecutionResult("save_memory", false, it.message ?: "Memory rejected.") }
                )
            }

            "dial_contact" -> {
                val res = deviceController.openDialer(args["query"].orEmpty())
                if (en && res.success) res.copy(summaryVi = "Phone dialer opened. Tap Call on screen when ready.") else res
            }

            "compose_sms" -> {
                val res = deviceController.openSmsComposer(args["recipient"].orEmpty(), args["body"].orEmpty())
                if (en && res.success) res.copy(summaryVi = "Messaging composer opened for review.") else res
            }

            "delete_note" -> {
                val name = args["fileName"].orEmpty()
                val ok = fileManager.deleteWorkspaceNote(name)
                ToolExecutionResult(
                    "delete_note",
                    ok,
                    if (en) (if (ok) "Deleted note $name." else "Note $name not found.")
                    else (if (ok) "Đã xóa tệp '$name'." else "Không tìm thấy tệp '$name'.")
                )
            }

            "share_note" -> {
                val name = args["fileName"].orEmpty()
                val ok = fileManager.shareWorkspaceNote(name)
                ToolExecutionResult(
                    "share_note",
                    ok,
                    if (en) (if (ok) "Share sheet opened for $name." else "Note $name not found.")
                    else (if (ok) "Đã mở bảng chia sẻ cho '$name'." else "Không tìm thấy tệp '$name'.")
                )
            }

            else -> ToolExecutionResult(spec.name, false, "Unhandled tool.")
        }
    }
}
