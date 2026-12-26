package com.jarvis.android.device

import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.provider.AlarmClock
import android.provider.ContactsContract
import android.provider.MediaStore
import android.provider.Settings
import com.jarvis.android.core.model.ToolExecutionResult
import com.jarvis.android.security.PermissionHelper
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

data class ContactMatch(
    val displayName: String,
    val phoneNumber: String
)

/**
 * Honest Android Device Controller implementing all permitted OS actions.
 * When Android restricts direct modification (Wi-Fi toggle on Android 10+, Write Settings, DND without policy),
 * transparently opens the exact system panel/settings page and reports truth without faking success.
 */
@Singleton
class DeviceController @Inject constructor(
    @ApplicationContext private val context: Context,
    private val permissionHelper: PermissionHelper
) {
    private val _flashlightEnabled = MutableStateFlow(false)
    val flashlightEnabled: StateFlow<Boolean> = _flashlightEnabled.asStateFlow()

    fun toggleFlashlight(enable: Boolean): ToolExecutionResult {
        val cm = context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager
            ?: return ToolExecutionResult("toggle_flashlight", false, "Thiết bị không hỗ trợ CameraManager.")

        return try {
            val torchCameraId = cm.cameraIdList.firstOrNull { id ->
                cm.getCameraCharacteristics(id).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            } ?: return ToolExecutionResult("toggle_flashlight", false, "Thiết bị không có đèn flash phần cứng.")

            cm.setTorchMode(torchCameraId, enable)
            _flashlightEnabled.value = enable
            ToolExecutionResult(
                toolName = "toggle_flashlight",
                success = true,
                summaryVi = if (enable) "Đã bật đèn pin." else "Đã tắt đèn pin.",
                data = mapOf("enabled" to enable.toString())
            )
        } catch (e: Exception) {
            ToolExecutionResult(
                toolName = "toggle_flashlight",
                success = false,
                summaryVi = "Không thể điều khiển đèn pin (có thể camera đang bận).",
                errorDetail = e.localizedMessage
            )
        }
    }

    fun setVolumePercent(levelPercent: Int, streamName: String = "music"): ToolExecutionResult {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val streamType = when (streamName.lowercase()) {
            "ring" -> AudioManager.STREAM_RING
            "alarm" -> AudioManager.STREAM_ALARM
            "notification" -> AudioManager.STREAM_NOTIFICATION
            else -> AudioManager.STREAM_MUSIC
        }
        val clamped = levelPercent.coerceIn(0, 100)
        val maxVol = am.getStreamMaxVolume(streamType).coerceAtLeast(1)
        val targetVol = ((clamped / 100f) * maxVol).toInt().coerceIn(0, maxVol)
        return try {
            am.setStreamVolume(streamType, targetVol, AudioManager.FLAG_SHOW_UI)
            ToolExecutionResult(
                toolName = "set_volume",
                success = true,
                summaryVi = "Đã điều chỉnh âm lượng ($streamName) tới $clamped% ($targetVol/$maxVol).",
                data = mapOf("percent" to clamped.toString())
            )
        } catch (e: SecurityException) {
            ToolExecutionResult(
                toolName = "set_volume",
                success = false,
                summaryVi = "Thiết bị đang bật chế độ Không làm phiền nghiêm ngặt ngăn đổi âm lượng.",
                androidRestrictedFallbackUsed = true,
                errorDetail = e.localizedMessage
            )
        }
    }

    fun getCurrentMediaVolumePercent(): Int {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val maxVol = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        val cur = am.getStreamVolume(AudioManager.STREAM_MUSIC)
        return ((cur * 100f) / maxVol).toInt().coerceIn(0, 100)
    }

    fun openSystemSettings(section: String): ToolExecutionResult {
        val action = when (section.lowercase()) {
            "wifi" -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) Settings.Panel.ACTION_WIFI else Settings.ACTION_WIFI_SETTINGS
            "bluetooth" -> Settings.ACTION_BLUETOOTH_SETTINGS
            "display" -> Settings.ACTION_DISPLAY_SETTINGS
            "sound" -> Settings.ACTION_SOUND_SETTINGS
            "battery" -> Intent.ACTION_POWER_USAGE_SUMMARY
            "dnd" -> Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS
            "accessibility" -> Settings.ACTION_ACCESSIBILITY_SETTINGS
            "notification_listener" -> Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS
            else -> Settings.ACTION_SETTINGS
        }
        return try {
            context.startActivity(Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            ToolExecutionResult(
                toolName = "open_system_settings",
                success = true,
                summaryVi = "Đã mở trang cài đặt hệ thống ($section).",
                requiresUserAction = section.lowercase() in listOf("wifi", "bluetooth")
            )
        } catch (_: Exception) {
            context.startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            ToolExecutionResult(
                toolName = "open_system_settings",
                success = true,
                summaryVi = "Đã mở trang Cài đặt chính của Android."
            )
        }
    }

    fun adjustBrightnessOrOpenSettings(levelPercent: Int?): ToolExecutionResult {
        if (levelPercent != null && Settings.System.canWrite(context)) {
            val value = ((levelPercent.coerceIn(1, 100) / 100f) * 255).toInt().coerceIn(1, 255)
            Settings.System.putInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS, value)
            return ToolExecutionResult(
                toolName = "adjust_brightness_or_settings",
                success = true,
                summaryVi = "Đã đặt độ sáng màn hình ở mức $levelPercent%."
            )
        }
        context.startActivity(Intent(Settings.ACTION_DISPLAY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        return ToolExecutionResult(
            toolName = "adjust_brightness_or_settings",
            success = true,
            summaryVi = "Android giới hạn ứng dụng tự đổi độ sáng khi chưa cấp quyền WRITE_SETTINGS; đã mở trang Cài đặt Màn hình để bạn điều chỉnh trực tiếp.",
            requiresUserAction = true,
            androidRestrictedFallbackUsed = true
        )
    }

    fun setDoNotDisturbOrOpenSettings(enable: Boolean): ToolExecutionResult {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (!nm.isNotificationPolicyAccessGranted) {
            context.startActivity(
                Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
            return ToolExecutionResult(
                toolName = "open_dnd_or_toggle",
                success = false,
                summaryVi = "Chưa có quyền Không làm phiền (DND). Đã mở trang cấp quyền Không làm phiền của Android.",
                requiresUserAction = true,
                missingPermission = "ACCESS_NOTIFICATION_POLICY"
            )
        }
        nm.setInterruptionFilter(
            if (enable) NotificationManager.INTERRUPTION_FILTER_PRIORITY
            else NotificationManager.INTERRUPTION_FILTER_ALL
        )
        return ToolExecutionResult(
            toolName = "open_dnd_or_toggle",
            success = true,
            summaryVi = if (enable) "Đã bật chế độ Không làm phiền." else "Đã tắt chế độ Không làm phiền."
        )
    }

    fun openSystemCamera(): ToolExecutionResult {
        return try {
            val intent = Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            ToolExecutionResult("open_system_camera", true, "Đã mở ứng dụng Máy ảnh hệ thống.")
        } catch (e: Exception) {
            ToolExecutionResult("open_system_camera", false, "Không tìm thấy ứng dụng máy ảnh mặc định.", errorDetail = e.localizedMessage)
        }
    }

    fun createAlarm(hour: Int, minute: Int, label: String): ToolExecutionResult {
        val intent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
            putExtra(AlarmClock.EXTRA_HOUR, hour.coerceIn(0, 23))
            putExtra(AlarmClock.EXTRA_MINUTES, minute.coerceIn(0, 59))
            putExtra(AlarmClock.EXTRA_MESSAGE, label)
            putExtra(AlarmClock.EXTRA_SKIP_UI, false)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return try {
            context.startActivity(intent)
            ToolExecutionResult(
                toolName = "create_alarm",
                success = true,
                summaryVi = "Đã chuyển yêu cầu đặt báo thức %02d:%02d (%s) tới Đồng hồ hệ thống.".format(hour, minute, label)
            )
        } catch (e: Exception) {
            ToolExecutionResult("create_alarm", false, "Không tìm thấy ứng dụng Đồng hồ hỗ trợ đặt báo thức.", errorDetail = e.localizedMessage)
        }
    }

    fun createTimer(seconds: Int, label: String): ToolExecutionResult {
        val safeSec = seconds.coerceAtLeast(5)
        val intent = Intent(AlarmClock.ACTION_SET_TIMER).apply {
            putExtra(AlarmClock.EXTRA_LENGTH, safeSec)
            putExtra(AlarmClock.EXTRA_MESSAGE, label)
            putExtra(AlarmClock.EXTRA_SKIP_UI, false)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return try {
            context.startActivity(intent)
            ToolExecutionResult(
                toolName = "create_timer",
                success = true,
                summaryVi = "Đã thiết lập bộ hẹn giờ ${safeSec} giây ($label)."
            )
        } catch (e: Exception) {
            ToolExecutionResult("create_timer", false, "Không thể mở bộ hẹn giờ hệ thống.", errorDetail = e.localizedMessage)
        }
    }

    fun lookupContacts(query: String): List<ContactMatch> {
        if (!permissionHelper.hasContactsPermission() || query.isBlank()) return emptyList()
        val matches = mutableListOf<ContactMatch>()
        val projection = arrayOf(
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
            ContactsContract.CommonDataKinds.Phone.NUMBER
        )
        val selection = "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} LIKE ?"
        val args = arrayOf("%${query.trim()}%")
        runCatching {
            context.contentResolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                projection,
                selection,
                args,
                null
            )?.use { cursor ->
                val nameIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
                val numIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
                while (cursor.moveToNext() && matches.size < 5) {
                    val name = if (nameIdx >= 0) cursor.getString(nameIdx).orEmpty() else ""
                    val num = if (numIdx >= 0) cursor.getString(numIdx).orEmpty() else ""
                    if (num.isNotBlank()) {
                        matches.add(ContactMatch(name, num))
                    }
                }
            }
        }
        return matches
    }

    fun openDialer(queryOrNumber: String): ToolExecutionResult {
        val resolvedNumber = if (queryOrNumber.any { it.isDigit() }) {
            queryOrNumber.filter { it.isDigit() || it == '+' }
        } else {
            lookupContacts(queryOrNumber).firstOrNull()?.phoneNumber
        }
        if (resolvedNumber.isNullOrBlank()) {
            val missingPerm = if (!permissionHelper.hasContactsPermission()) "READ_CONTACTS" else null
            return ToolExecutionResult(
                toolName = "dial_contact",
                success = false,
                summaryVi = if (missingPerm != null) {
                    "Chưa có quyền Danh bạ (READ_CONTACTS) để tìm số của '$queryOrNumber'. Hãy nhập số điện thoại hoặc cấp quyền Danh bạ."
                } else {
                    "Không tìm thấy số điện thoại phù hợp cho '$queryOrNumber'."
                },
                missingPermission = missingPerm
            )
        }
        val dialIntent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:$resolvedNumber"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(dialIntent)
        return ToolExecutionResult(
            toolName = "dial_contact",
            success = true,
            summaryVi = "Đã mở giao diện gọi điện tới $resolvedNumber (vui lòng nhấn nút Gọi để thực hiện).",
            requiresUserAction = true
        )
    }

    fun openSmsComposer(recipientQuery: String, messageBody: String): ToolExecutionResult {
        val resolvedNumber = if (recipientQuery.any { it.isDigit() }) {
            recipientQuery.filter { it.isDigit() || it == '+' }
        } else {
            lookupContacts(recipientQuery).firstOrNull()?.phoneNumber.orEmpty()
        }
        val uri = Uri.parse("smsto:$resolvedNumber")
        val smsIntent = Intent(Intent.ACTION_SENDTO, uri).apply {
            if (messageBody.isNotBlank()) {
                putExtra("sms_body", messageBody)
            }
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return try {
            context.startActivity(smsIntent)
            ToolExecutionResult(
                toolName = "compose_sms",
                success = true,
                summaryVi = "Đã mở ứng dụng Nhắn tin${if (resolvedNumber.isNotBlank()) " tới $resolvedNumber" else ""} để bạn kiểm tra và gửi.",
                requiresUserAction = true
            )
        } catch (e: Exception) {
            ToolExecutionResult("compose_sms", false, "Không tìm thấy ứng dụng Nhắn tin trên thiết bị.", errorDetail = e.localizedMessage)
        }
    }

    fun searchYouTube(query: String): ToolExecutionResult {
        val encoded = Uri.encode(query)
        val ytIntent = Intent(Intent.ACTION_SEARCH).apply {
            setPackage("com.google.android.youtube")
            putExtra("query", query)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return try {
            context.startActivity(ytIntent)
            ToolExecutionResult("search_youtube", true, "Đang tìm kiếm video '$query' trên ứng dụng YouTube.")
        } catch (_: Exception) {
            val webIntent = Intent(Intent.ACTION_VIEW, Uri.parse("https://m.youtube.com/results?search_query=$encoded"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(webIntent)
            ToolExecutionResult("search_youtube", true, "Đã mở kết quả tìm kiếm video '$query' trên trình duyệt YouTube.")
        }
    }
}
