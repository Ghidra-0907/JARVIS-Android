package com.jarvis.android.feature.automation

import com.jarvis.android.core.model.ToolCallRequest
import kotlinx.serialization.Serializable

@Serializable
data class AutomationStepSpec(
    val order: Int,
    val title: String,
    val toolName: String,
    val arguments: Map<String, String> = emptyMap()
)

@Serializable
data class AutomationCondition(
    val minBatteryPercent: Int? = null,
    val requireCharging: Boolean = false,
    val requireWifi: Boolean = false
)

@Serializable
data class AutomationScenarioSpec(
    val id: String,
    val name: String,
    val description: String,
    val triggerPhrase: String,
    val steps: List<AutomationStepSpec>,
    val condition: AutomationCondition = AutomationCondition(),
    val scheduleHour: Int? = null,
    val scheduleMinute: Int? = null,
    val isBuiltIn: Boolean = false,
    val enabled: Boolean = true
)

object BuiltInScenarios {
    fun defaults(): List<AutomationScenarioSpec> = listOf(
        AutomationScenarioSpec(
            id = "builtin_gaming",
            name = "Chế độ Chơi Game (Delta Force)",
            description = "Kiểm tra pin, RAM, nhiệt độ pin, bật Không làm phiền (nếu đã cấp quyền) và khởi chạy game.",
            triggerPhrase = "bật chế độ chơi game",
            isBuiltIn = true,
            condition = AutomationCondition(minBatteryPercent = 15),
            steps = listOf(
                AutomationStepSpec(1, "Kiểm tra pin, RAM & nhiệt độ hệ thống", "get_system_status"),
                AutomationStepSpec(2, "Kích hoạt Không làm phiền", "open_dnd_or_toggle", mapOf("enabled" to "true")),
                AutomationStepSpec(3, "Khởi chạy Delta Force", "open_app", mapOf("query" to "Delta Force"))
            )
        ),
        AutomationScenarioSpec(
            id = "builtin_sleep",
            name = "Chế độ Ngủ",
            description = "Bật Không làm phiền, hạ âm lượng phương tiện xuống 15%, đặt báo thức sáng và đọc nhắc nhở.",
            triggerPhrase = "bật chế độ ngủ",
            isBuiltIn = true,
            steps = listOf(
                AutomationStepSpec(1, "Bật Không làm phiền", "open_dnd_or_toggle", mapOf("enabled" to "true")),
                AutomationStepSpec(2, "Hạ âm lượng phương tiện xuống 15%", "set_volume", mapOf("levelPercent" to "15")),
                AutomationStepSpec(3, "Đặt báo thức 06:30", "create_alarm", mapOf("hour" to "6", "minute" to "30", "label" to "Thức dậy")),
                AutomationStepSpec(4, "Kiểm tra nhắc nhở ngày mai", "list_reminders")
            )
        ),
        AutomationScenarioSpec(
            id = "builtin_work",
            name = "Chế độ Làm Việc",
            description = "Bật chế độ tập trung (DND), đọc các nhắc nhở quan trọng và mở trình duyệt/ứng dụng công việc.",
            triggerPhrase = "bật chế độ làm việc",
            isBuiltIn = true,
            steps = listOf(
                AutomationStepSpec(1, "Bật chế độ Tập trung (DND)", "open_dnd_or_toggle", mapOf("enabled" to "true")),
                AutomationStepSpec(2, "Đọc danh sách nhắc nhở", "list_reminders"),
                AutomationStepSpec(3, "Mở Chrome", "open_app", mapOf("query" to "Chrome"))
            )
        )
    )

    fun checkCondition(
        condition: AutomationCondition,
        batteryPercent: Int,
        isCharging: Boolean,
        isWifiConnected: Boolean
    ): Pair<Boolean, String?> {
        condition.minBatteryPercent?.let { minBat ->
            if (batteryPercent < minBat && !isCharging) {
                return false to "Pin hiện tại ($batteryPercent%) thấp hơn ngưỡng an toàn ($minBat%) và chưa cắm sạc."
            }
        }
        if (condition.requireCharging && !isCharging) {
            return false to "Kịch bản yêu cầu thiết bị đang cắm sạc."
        }
        if (condition.requireWifi && !isWifiConnected) {
            return false to "Kịch bản yêu cầu kết nối Wi-Fi."
        }
        return true to null
    }

    fun toToolRequests(scenario: AutomationScenarioSpec): List<ToolCallRequest> {
        return scenario.steps.sortedBy { it.order }.map {
            ToolCallRequest(
                toolName = it.toolName,
                arguments = it.arguments,
                reason = it.title
            )
        }
    }
}
