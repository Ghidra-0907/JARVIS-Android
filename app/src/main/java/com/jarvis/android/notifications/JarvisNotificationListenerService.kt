package com.jarvis.android.notifications

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class CapturedNotification(
    val key: String,
    val packageName: String,
    val appLabel: String,
    val title: String,
    val text: String,
    val postedAt: Long,
    val isClearable: Boolean,
    val isSensitive: Boolean
)

/**
 * Notification Center service enabled strictly by explicit user consent in Android Notification Access.
 * Masks OTPs/passwords/sensitive notifications automatically when requested.
 */
class JarvisNotificationListenerService : NotificationListenerService() {

    override fun onListenerConnected() {
        super.onListenerConnected()
        instance = this
        _isConnected.value = true
        refreshNotifications()
    }

    override fun onListenerDisconnected() {
        _isConnected.value = false
        if (instance === this) {
            instance = null
        }
        super.onListenerDisconnected()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        refreshNotifications()
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        refreshNotifications()
    }

    fun refreshNotifications() {
        if (!_moduleEnabled.value) {
            _notifications.value = emptyList()
            return
        }
        val activeList = try {
            activeNotifications?.mapNotNull { sbn -> mapNotification(sbn) }
                ?.sortedByDescending { it.postedAt }
                .orEmpty()
        } catch (_: Exception) {
            emptyList()
        }
        _notifications.value = activeList
    }

    private fun mapNotification(sbn: StatusBarNotification): CapturedNotification? {
        if (sbn.packageName == packageName) return null
        val extras = sbn.notification.extras
        val rawTitle = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty().trim()
        val rawText = (extras.getCharSequence(Notification.EXTRA_BIG_TEXT)
            ?: extras.getCharSequence(Notification.EXTRA_TEXT))?.toString().orEmpty().trim()

        if (rawTitle.isBlank() && rawText.isBlank()) return null

        val appLabel = try {
            val info = packageManager.getApplicationInfo(sbn.packageName, 0)
            packageManager.getApplicationLabel(info).toString()
        } catch (_: Exception) {
            sbn.packageName.substringAfterLast('.')
        }

        val combinedLower = "$rawTitle $rawText".lowercase()
        val sensitive = sbn.notification.visibility == Notification.VISIBILITY_SECRET ||
            sbn.notification.visibility == Notification.VISIBILITY_PRIVATE ||
            Regex("\\b(otp|mã xác thực|ma xac thuc|password|mật khẩu|verification code|pin code)\\b")
                .containsMatchIn(combinedLower)

        return CapturedNotification(
            key = sbn.key,
            packageName = sbn.packageName,
            appLabel = appLabel,
            title = rawTitle.ifBlank { appLabel },
            text = rawText,
            postedAt = sbn.postTime,
            isClearable = sbn.isClearable,
            isSensitive = sensitive
        )
    }

    companion object {
        @Volatile
        private var instance: JarvisNotificationListenerService? = null

        private val _isConnected = MutableStateFlow(false)
        val isConnected: StateFlow<Boolean> = _isConnected.asStateFlow()

        private val _moduleEnabled = MutableStateFlow(true)
        val moduleEnabled: StateFlow<Boolean> = _moduleEnabled.asStateFlow()

        private val _notifications = MutableStateFlow<List<CapturedNotification>>(emptyList())
        val notifications: StateFlow<List<CapturedNotification>> = _notifications.asStateFlow()

        fun setModuleEnabled(enabled: Boolean) {
            _moduleEnabled.value = enabled
            instance?.refreshNotifications()
        }

        fun dismissNotification(key: String): Boolean {
            val svc = instance ?: return false
            return try {
                svc.cancelNotification(key)
                svc.refreshNotifications()
                true
            } catch (_: Exception) {
                false
            }
        }

        fun forceRefresh() {
            instance?.refreshNotifications()
        }
    }
}
