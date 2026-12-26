package com.jarvis.android.device

import android.accessibilityservice.AccessibilityService
import android.os.Build
import android.view.accessibility.AccessibilityEvent
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Optional, privacy-preserving AccessibilityService.
 * - canRetrieveWindowContent="false" in XML: NEVER scrapes screen text, passwords, or private apps.
 * - Only executes explicit user-requested global system navigation actions when enabled.
 */
class JarvisAccessibilityService : AccessibilityService() {

    enum class AllowedGlobalAction {
        HOME,
        BACK,
        RECENTS,
        NOTIFICATIONS,
        QUICK_SETTINGS,
        TAKE_SCREENSHOT
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        _isServiceConnected.value = true
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // Deliberately empty: JARVIS does not passively monitor or collect UI events from other apps.
    }

    override fun onInterrupt() {}

    override fun onDestroy() {
        _isServiceConnected.value = false
        if (instance === this) {
            instance = null
        }
        super.onDestroy()
    }

    companion object {
        @Volatile
        private var instance: JarvisAccessibilityService? = null

        private val _isServiceConnected = MutableStateFlow(false)
        val isServiceConnected: StateFlow<Boolean> = _isServiceConnected.asStateFlow()

        private val _userSwitchEnabled = MutableStateFlow(true)
        val userSwitchEnabled: StateFlow<Boolean> = _userSwitchEnabled.asStateFlow()

        fun setUserSwitchEnabled(enabled: Boolean) {
            _userSwitchEnabled.value = enabled
        }

        fun executeAction(action: AllowedGlobalAction): Boolean {
            if (!_userSwitchEnabled.value) return false
            val svc = instance ?: return false
            val actionCode = when (action) {
                AllowedGlobalAction.HOME -> GLOBAL_ACTION_HOME
                AllowedGlobalAction.BACK -> GLOBAL_ACTION_BACK
                AllowedGlobalAction.RECENTS -> GLOBAL_ACTION_RECENTS
                AllowedGlobalAction.NOTIFICATIONS -> GLOBAL_ACTION_NOTIFICATIONS
                AllowedGlobalAction.QUICK_SETTINGS -> GLOBAL_ACTION_QUICK_SETTINGS
                AllowedGlobalAction.TAKE_SCREENSHOT -> {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                        GLOBAL_ACTION_TAKE_SCREENSHOT
                    } else {
                        return false
                    }
                }
            }
            return svc.performGlobalAction(actionCode)
        }
    }
}
