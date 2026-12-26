package com.jarvis.android.monitor

import android.app.ActivityManager
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.wifi.WifiManager
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.os.SystemClock
import com.jarvis.android.security.PermissionHelper
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

data class SystemTelemetrySnapshot(
    val batteryPercent: Int = 100,
    val isCharging: Boolean = false,
    val chargePlugType: String = "Pin",
    val batteryTempCelsius: Float = 30.0f,
    val batteryVoltageMv: Int = 4000,
    val availableRamMb: Long = 0L,
    val totalRamMb: Long = 1L,
    val isLowMemory: Boolean = false,
    val freeStorageGb: Float = 0f,
    val totalStorageGb: Float = 1f,
    val isOnline: Boolean = false,
    val networkTypeLabel: String = "Ngoại tuyến",
    val isWifiEnabled: Boolean = false,
    val isBluetoothEnabled: Boolean = false,
    val uptimeMinutes: Long = 0L,
    val deviceModel: String = "${Build.MANUFACTURER} ${Build.MODEL}",
    val androidVersion: String = "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})",
    val ramUsageHistoryPercent: List<Float> = emptyList(),
    val batteryTempHistory: List<Float> = emptyList()
) {
    val usedRamPercent: Float
        get() = (((totalRamMb - availableRamMb).toFloat() / totalRamMb.coerceAtLeast(1L)) * 100f).coerceIn(0f, 100f)

    val usedStoragePercent: Float
        get() = (((totalStorageGb - freeStorageGb) / totalStorageGb.coerceAtLeast(0.1f)) * 100f).coerceIn(0f, 100f)
}

/**
 * Real-time Android Hardware & OS System Monitor (Zero fake CPU/GPU data, Zero root required).
 */
@Singleton
class SystemMonitorManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val permissionHelper: PermissionHelper
) {
    private val ramHistory = ArrayDeque<Float>(24)
    private val tempHistory = ArrayDeque<Float>(24)

    private val _telemetry = MutableStateFlow(readSnapshotInternal())
    val telemetry: StateFlow<SystemTelemetrySnapshot> = _telemetry.asStateFlow()

    fun refresh(): SystemTelemetrySnapshot {
        val snap = readSnapshotInternal()
        _telemetry.value = snap
        return snap
    }

    private fun readSnapshotInternal(): SystemTelemetrySnapshot {
        // 1. Battery
        val batteryIntent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = batteryIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = batteryIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
        val batteryPct = if (level >= 0 && scale > 0) ((level * 100f) / scale).toInt() else 100
        val status = batteryIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL
        val plugged = batteryIntent?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0
        val plugLabel = when (plugged) {
            BatteryManager.BATTERY_PLUGGED_AC -> "Sạc nhanh AC"
            BatteryManager.BATTERY_PLUGGED_USB -> "Sạc USB"
            BatteryManager.BATTERY_PLUGGED_WIRELESS -> "Sạc không dây"
            else -> if (isCharging) "Đang sạc" else "Đang dùng pin"
        }
        val tempTenths = batteryIntent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 300) ?: 300
        val tempC = tempTenths / 10.0f
        val voltageMv = batteryIntent?.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0) ?: 0

        // 2. RAM
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        am.getMemoryInfo(memInfo)
        val availMb = memInfo.availMem / (1024L * 1024L)
        val totalMb = (memInfo.totalMem / (1024L * 1024L)).coerceAtLeast(1L)

        // 3. Storage
        val statFs = StatFs(Environment.getDataDirectory().path)
        val freeGb = (statFs.availableBytes.toDouble() / (1024.0 * 1024.0 * 1024.0)).toFloat()
        val totalGb = (statFs.totalBytes.toDouble() / (1024.0 * 1024.0 * 1024.0)).toFloat().coerceAtLeast(0.1f)

        // 4. Connectivity
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val activeNet = cm.activeNetwork
        val caps = activeNet?.let { cm.getNetworkCapabilities(it) }
        val isOnline = caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
        val netLabel = when {
            caps == null -> "Ngoại tuyến"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Dữ liệu Di động (4G/5G)"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
            else -> "Đã kết nối"
        }

        val wifiMgr = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
        val wifiEnabled = runCatching { wifiMgr?.isWifiEnabled == true }.getOrDefault(false)

        val btMgr = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        val btEnabled = if (permissionHelper.hasBluetoothConnectPermission()) {
            runCatching { btMgr?.adapter?.isEnabled == true }.getOrDefault(false)
        } else {
            false
        }

        val uptimeMin = SystemClock.elapsedRealtime() / 60_000L

        val usedRamPct = (((totalMb - availMb).toFloat() / totalMb.toFloat()) * 100f).coerceIn(0f, 100f)
        if (ramHistory.size >= 24) ramHistory.removeFirst()
        ramHistory.addLast(usedRamPct)

        if (tempHistory.size >= 24) tempHistory.removeFirst()
        tempHistory.addLast(tempC)

        return SystemTelemetrySnapshot(
            batteryPercent = batteryPct,
            isCharging = isCharging,
            chargePlugType = plugLabel,
            batteryTempCelsius = tempC,
            batteryVoltageMv = voltageMv,
            availableRamMb = availMb,
            totalRamMb = totalMb,
            isLowMemory = memInfo.lowMemory,
            freeStorageGb = freeGb,
            totalStorageGb = totalGb,
            isOnline = isOnline,
            networkTypeLabel = netLabel,
            isWifiEnabled = wifiEnabled,
            isBluetoothEnabled = btEnabled,
            uptimeMinutes = uptimeMin,
            ramUsageHistoryPercent = ramHistory.toList(),
            batteryTempHistory = tempHistory.toList()
        )
    }
}
