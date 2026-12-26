package com.jarvis.android.security

import android.Manifest
import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.core.content.ContextCompat
import com.jarvis.android.device.JarvisAccessibilityService
import com.jarvis.android.notifications.JarvisNotificationListenerService
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

data class PermissionItemStatus(
    val id: String,
    val titleVi: String,
    val reasonVi: String,
    val granted: Boolean,
    val isSpecialAccess: Boolean = false,
    val runtimePermission: String? = null
)

@Singleton
class PermissionHelper @Inject constructor(
    @ApplicationContext private val context: Context
) {
    fun hasRuntimePermission(permission: String): Boolean {
        return ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
    }

    fun hasMicPermission(): Boolean = hasRuntimePermission(Manifest.permission.RECORD_AUDIO)
    fun hasCameraPermission(): Boolean = hasRuntimePermission(Manifest.permission.CAMERA)
    fun hasContactsPermission(): Boolean = hasRuntimePermission(Manifest.permission.READ_CONTACTS)

    fun hasPostNotificationPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            hasRuntimePermission(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            true
        }
    }

    fun hasBluetoothConnectPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            hasRuntimePermission(Manifest.permission.BLUETOOTH_CONNECT)
        } else {
            true
        }
    }

    fun isNotificationListenerEnabled(): Boolean {
        val cn = ComponentName(context, JarvisNotificationListenerService::class.java)
        val flat = Settings.Secure.getString(context.contentResolver, "enabled_notification_listeners")
        return flat?.contains(cn.flattenToString()) == true
    }

    fun isAccessibilityServiceEnabled(): Boolean {
        val cn = ComponentName(context, JarvisAccessibilityService::class.java)
        val enabledServices = Settings.Secure.getString(
            context.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ) ?: return false
        return enabledServices.contains(cn.flattenToString(), ignoreCase = true) ||
            enabledServices.contains("${context.packageName}/${JarvisAccessibilityService::class.java.name}", ignoreCase = true)
    }

    fun isDndPolicyGranted(): Boolean {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        return nm.isNotificationPolicyAccessGranted
    }

    fun isIgnoringBatteryOptimizations(): Boolean {
        val pm = context.getSystemService(Context.POWER_SERVICE) as PowerManager
        return pm.isIgnoringBatteryOptimizations(context.packageName)
    }

    fun getAllPermissionStatuses(): List<PermissionItemStatus> = listOf(
        PermissionItemStatus(
            id = "mic",
            titleVi = "Microphone (Ghi âm giọng nói)",
            reasonVi = "Cần thiết cho Speech-to-Text và câu đánh thức 'Hey JARVIS'. JARVIS không bao giờ ghi âm ẩn.",
            granted = hasMicPermission(),
            runtimePermission = Manifest.permission.RECORD_AUDIO
        ),
        PermissionItemStatus(
            id = "camera",
            titleVi = "Camera (Thị giác máy tính)",
            reasonVi = "Dùng cho nhận diện vật thể, đọc chữ OCR và quét QR khi bạn mở mô-đun Camera Vision.",
            granted = hasCameraPermission(),
            runtimePermission = Manifest.permission.CAMERA
        ),
        PermissionItemStatus(
            id = "post_notif",
            titleVi = "Hiển thị Thông báo",
            reasonVi = "Hiển thị trạng thái dịch vụ lắng nghe Wake Word và thông báo nhắc nhở/tự động hóa.",
            granted = hasPostNotificationPermission(),
            runtimePermission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) Manifest.permission.POST_NOTIFICATIONS else null
        ),
        PermissionItemStatus(
            id = "contacts",
            titleVi = "Danh bạ (Tùy chọn)",
            reasonVi = "Tra cứu tên liên hệ khi bạn yêu cầu mở giao diện gọi điện hoặc soạn tin nhắn (luôn hỏi xác nhận).",
            granted = hasContactsPermission(),
            runtimePermission = Manifest.permission.READ_CONTACTS
        ),
        PermissionItemStatus(
            id = "bt_connect",
            titleVi = "Kết nối Bluetooth",
            reasonVi = "Hiển thị trạng thái kết nối Bluetooth thực tế trong System Monitor và Main HUD.",
            granted = hasBluetoothConnectPermission(),
            runtimePermission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) Manifest.permission.BLUETOOTH_CONNECT else null
        ),
        PermissionItemStatus(
            id = "notif_listener",
            titleVi = "Truy cập Thông báo (Notification Access)",
            reasonVi = "Cho phép Notification Center đọc, lọc, ẩn OTP nhạy cảm và tóm tắt thông báo mới.",
            granted = isNotificationListenerEnabled(),
            isSpecialAccess = true
        ),
        PermissionItemStatus(
            id = "dnd_policy",
            titleVi = "Quyền Không làm phiền (DND)",
            reasonVi = "Cho phép kịch bản Chơi Game (Delta Force), Ngủ và Làm Việc bật/tắt Không làm phiền.",
            granted = isDndPolicyGranted(),
            isSpecialAccess = true
        ),
        PermissionItemStatus(
            id = "battery_opt",
            titleVi = "Tối ưu Pin HyperOS / Chạy nền",
            reasonVi = "Giúp Xiaomi 15 (HyperOS) không tắt ngang dịch vụ Wake Word hoặc hẹn giờ WorkManager.",
            granted = isIgnoringBatteryOptimizations(),
            isSpecialAccess = true
        ),
        PermissionItemStatus(
            id = "accessibility",
            titleVi = "Dịch vụ Trợ năng Tùy chọn (Accessibility)",
            reasonVi = "Tùy chọn nâng cao để thực hiện thao tác Quay lại, Màn hình chính, Mở thông báo bằng giọng nói. Không đọc nội dung màn hình.",
            granted = isAccessibilityServiceEnabled(),
            isSpecialAccess = true
        )
    )

    fun buildSpecialSettingsIntent(id: String): Intent {
        val intent = when (id) {
            "notif_listener" -> Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
            "dnd_policy" -> Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)
            "battery_opt" -> Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
            "accessibility" -> Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
            else -> Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.fromParts("package", context.packageName, null)
            )
        }
        return intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    fun openAppDetailsSettings(targetPackage: String = context.packageName) {
        val intent = Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.fromParts("package", targetPackage, null)
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    }
}
