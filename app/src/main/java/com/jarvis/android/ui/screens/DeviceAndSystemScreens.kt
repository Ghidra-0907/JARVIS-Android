package com.jarvis.android.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FlashlightOff
import androidx.compose.material.icons.filled.FlashlightOn
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.jarvis.android.device.InstalledAppInfo
import com.jarvis.android.device.JarvisAccessibilityService
import com.jarvis.android.ui.JarvisMainViewModel
import com.jarvis.android.ui.components.HologramCard
import com.jarvis.android.ui.components.JarvisActionButton
import com.jarvis.android.ui.components.JarvisTopBar
import com.jarvis.android.ui.components.StatusPill
import com.jarvis.android.ui.theme.LocalJarvisPalette

// 10. DEVICE CONTROL SCREEN
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DeviceControlScreen(
    viewModel: JarvisMainViewModel,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val palette = LocalJarvisPalette.current
    val flashOn by viewModel.flashlightEnabled.collectAsState()
    val statusBanner by viewModel.statusBanner.collectAsState()
    val a11yConnected by viewModel.accessibilityConnected.collectAsState()
    val a11yEnabled by viewModel.accessibilitySwitchEnabled.collectAsState()

    var volumeSlider by remember { mutableFloatStateOf(viewModel.getCurrentVolume().toFloat()) }
    var alarmHour by remember { mutableStateOf("06") }
    var alarmMin by remember { mutableStateOf("30") }
    var timerMin by remember { mutableStateOf("10") }

    var contactInput by remember { mutableStateOf("") }
    var smsBodyInput by remember { mutableStateOf("") }
    var pendingCallConfirm by remember { mutableStateOf(false) }
    var pendingSmsConfirm by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.backgroundDeep)
            .navigationBarsPadding()
    ) {
        JarvisTopBar(
            title = "Điều khiển Thiết bị",
            subtitle = "Phần cứng • Cài đặt Android • Báo thức • Gọi/SMS xác nhận",
            onBack = onBack,
            onStopAll = { viewModel.triggerStopAll() }
        )

        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (!statusBanner.isNullOrBlank()) {
                item {
                    HologramCard(modifier = Modifier.fillMaxWidth(), borderColor = palette.primary) {
                        Text(statusBanner!!, color = palette.textPrimary)
                    }
                }
            }

            // Flashlight & Media Volume
            item {
                HologramCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Đèn pin Phần cứng (Torch)", style = MaterialTheme.typography.titleMedium, color = palette.primary)
                        JarvisActionButton(
                            text = if (flashOn) "Tắt Đèn Pin" else "Bật Đèn Pin",
                            icon = if (flashOn) Icons.Default.FlashlightOff else Icons.Default.FlashlightOn,
                            onClick = { viewModel.toggleFlashlight(!flashOn) }
                        )
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    Text("Âm lượng Phương tiện: ${volumeSlider.toInt()}%", color = palette.textPrimary)
                    Slider(
                        value = volumeSlider,
                        onValueChange = { volumeSlider = it },
                        onValueChangeFinished = { viewModel.setMediaVolume(volumeSlider.toInt()) },
                        valueRange = 0f..100f
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        JarvisActionButton("Độ sáng / Màn hình", outlined = true, onClick = { viewModel.adjustBrightness(null) }, modifier = Modifier.weight(1f))
                        JarvisActionButton("Bật DND", outlined = true, onClick = { viewModel.toggleDnd(true) }, modifier = Modifier.weight(1f))
                        JarvisActionButton("Tắt DND", outlined = true, onClick = { viewModel.toggleDnd(false) }, modifier = Modifier.weight(1f))
                    }
                }
            }

            // Android Settings Panels
            item {
                HologramCard(modifier = Modifier.fillMaxWidth()) {
                    Text("TRANG CÀI ĐẶT NHANH HỆ THỐNG", style = MaterialTheme.typography.labelSmall, color = palette.primary)
                    Spacer(modifier = Modifier.height(8.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        JarvisActionButton("Wi-Fi", outlined = true, onClick = { viewModel.openSystemSection("wifi") })
                        JarvisActionButton("Bluetooth", outlined = true, onClick = { viewModel.openSystemSection("bluetooth") })
                        JarvisActionButton("Màn hình", outlined = true, onClick = { viewModel.openSystemSection("display") })
                        JarvisActionButton("Âm thanh", outlined = true, onClick = { viewModel.openSystemSection("sound") })
                        JarvisActionButton("Pin", outlined = true, onClick = { viewModel.openSystemSection("battery") })
                        JarvisActionButton("Cài đặt gốc", outlined = true, onClick = { viewModel.openSystemSection("main") })
                    }
                }
            }

            // Alarms & Timers
            item {
                HologramCard(modifier = Modifier.fillMaxWidth()) {
                    Text("BÁO THỨC & HẸN GIỜ", style = MaterialTheme.typography.labelSmall, color = palette.primary)
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(value = alarmHour, onValueChange = { alarmHour = it }, label = { Text("Giờ") }, modifier = Modifier.weight(1f), singleLine = true)
                        OutlinedTextField(value = alarmMin, onValueChange = { alarmMin = it }, label = { Text("Phút") }, modifier = Modifier.weight(1f), singleLine = true)
                        JarvisActionButton(
                            text = "Đặt Báo thức",
                            onClick = {
                                viewModel.createQuickAlarm(
                                    alarmHour.toIntOrNull() ?: 6,
                                    alarmMin.toIntOrNull() ?: 30,
                                    "Báo thức JARVIS"
                                )
                            }
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(value = timerMin, onValueChange = { timerMin = it }, label = { Text("Số phút đếm ngược") }, modifier = Modifier.weight(1f), singleLine = true)
                        JarvisActionButton(
                            text = "Đặt Hẹn giờ",
                            onClick = { viewModel.createQuickTimer(timerMin.toIntOrNull() ?: 10) }
                        )
                    }
                }
            }

            // Call & SMS with Mandatory Confirmation
            item {
                HologramCard(modifier = Modifier.fillMaxWidth()) {
                    Text("GỌI ĐIỆN & SOẠN TIN NHẮN (LUÔN YÊU CẦU XÁC NHẬN)", style = MaterialTheme.typography.labelSmall, color = palette.warning)
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = contactInput,
                        onValueChange = { contactInput = it },
                        label = { Text("Tên liên hệ (nếu đã cấp Danh bạ) hoặc Số điện thoại") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    OutlinedTextField(
                        value = smsBodyInput,
                        onValueChange = { smsBodyInput = it },
                        label = { Text("Nội dung tin nhắn dự thảo (tùy chọn)") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        JarvisActionButton(
                            text = "Gọi điện",
                            enabled = contactInput.isNotBlank(),
                            onClick = { pendingCallConfirm = true },
                            modifier = Modifier.weight(1f)
                        )
                        JarvisActionButton(
                            text = "Soạn SMS",
                            outlined = true,
                            enabled = contactInput.isNotBlank(),
                            onClick = { pendingSmsConfirm = true },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // Optional Accessibility Module
            item {
                HologramCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Trợ năng Tùy chọn (Accessibility)", fontWeight = FontWeight.Bold, color = palette.primary)
                            Text(
                                text = if (a11yConnected) "Đã kết nối trong Cài đặt Android" else "Đang tắt trong Cài đặt Android",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (a11yConnected) palette.success else palette.textSecondary
                            )
                        }
                        Switch(checked = a11yEnabled, onCheckedChange = { viewModel.toggleAccessibilitySwitch(it) })
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        "Không đọc nội dung màn hình hay mật khẩu. Chỉ thực hiện điều hướng hệ thống khi bạn nhấn lệnh.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.textSecondary
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        JarvisActionButton("Mở Cài đặt Trợ năng", outlined = true, onClick = {
                            runCatching { context.startActivity(viewModel.getSpecialPermissionIntent("accessibility")) }
                        })
                        if (a11yConnected && a11yEnabled) {
                            JarvisActionButton("Về Home", onClick = { viewModel.runAccessibilityAction(JarvisAccessibilityService.AllowedGlobalAction.HOME) })
                            JarvisActionButton("Bảng thông báo", onClick = { viewModel.runAccessibilityAction(JarvisAccessibilityService.AllowedGlobalAction.NOTIFICATIONS) })
                            JarvisActionButton("Chụp màn hình", onClick = { viewModel.runAccessibilityAction(JarvisAccessibilityService.AllowedGlobalAction.TAKE_SCREENSHOT) })
                        }
                    }
                }
            }
        }
    }

    if (pendingCallConfirm) {
        AlertDialog(
            onDismissRequest = { pendingCallConfirm = false },
            title = { Text("Xác nhận mở giao diện Gọi điện") },
            text = { Text("Bạn có chắc muốn mở trình quay số tới '$contactInput'?") },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.requestConfirmedCall(contactInput)
                    viewModel.confirmPendingTask()
                    pendingCallConfirm = false
                }) { Text("XÁC NHẬN") }
            },
            dismissButton = { TextButton(onClick = { pendingCallConfirm = false }) { Text("Hủy") } }
        )
    }

    if (pendingSmsConfirm) {
        AlertDialog(
            onDismissRequest = { pendingSmsConfirm = false },
            title = { Text("Xác nhận mở ứng dụng Nhắn tin") },
            text = { Text("Mở ứng dụng SMS tới '$contactInput' với nội dung dự thảo?") },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.requestConfirmedSms(contactInput, smsBodyInput)
                    viewModel.confirmPendingTask()
                    pendingSmsConfirm = false
                }) { Text("XÁC NHẬN") }
            },
            dismissButton = { TextButton(onClick = { pendingSmsConfirm = false }) { Text("Hủy") } }
        )
    }
}

// 11. APP MANAGER SCREEN
@Composable
fun AppManagerScreen(
    viewModel: JarvisMainViewModel,
    onBack: () -> Unit
) {
    val palette = LocalJarvisPalette.current
    val apps by viewModel.installedApps.collectAsState()
    val loading by viewModel.appsLoading.collectAsState()

    var query by remember { mutableStateOf("") }
    var onlyFavorites by remember { mutableStateOf(false) }
    var aliasTarget by remember { mutableStateOf<InstalledAppInfo?>(null) }

    LaunchedEffect(Unit) {
        viewModel.loadInstalledApps()
    }

    val filtered = remember(apps, query, onlyFavorites) {
        apps.filter { app ->
            (!onlyFavorites || app.isFavorite) &&
                (query.isBlank() ||
                    app.appName.contains(query, ignoreCase = true) ||
                    app.packageName.contains(query, ignoreCase = true) ||
                    app.customVoiceAlias.contains(query, ignoreCase = true))
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.backgroundDeep)
            .navigationBarsPadding()
    ) {
        JarvisTopBar(
            title = "Quản lý Ứng dụng",
            subtitle = "Tìm • Mở nhanh • Yêu thích • Lệnh tắt giọng nói riêng",
            onBack = onBack
        )

        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                label = { Text("Tìm ứng dụng hoặc package (VD: YouTube, Delta Force)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                JarvisActionButton(
                    text = if (onlyFavorites) "Đang lọc Yêu thích" else "Tất cả (${filtered.size})",
                    outlined = !onlyFavorites,
                    onClick = { onlyFavorites = !onlyFavorites }
                )
                JarvisActionButton(
                    text = "Làm mới",
                    outlined = true,
                    icon = Icons.Default.Refresh,
                    onClick = { viewModel.loadInstalledApps() }
                )
            }
        }

        if (loading) {
            Column(modifier = Modifier.fillMaxWidth().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                CircularProgressIndicator(color = palette.primary)
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(filtered, key = { it.packageName }) { app ->
                    HologramCard(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(app.appName, fontWeight = FontWeight.Bold, color = palette.textPrimary)
                                Text("${app.packageName} • v${app.versionName}", style = MaterialTheme.typography.labelSmall, color = palette.textSecondary)
                                if (app.customVoiceAlias.isNotBlank()) {
                                    Text("Lệnh tắt: \"Mở ${app.customVoiceAlias}\"", style = MaterialTheme.typography.labelSmall, color = palette.primary)
                                }
                            }
                            IconButton(onClick = { viewModel.toggleFavoriteApp(app) }) {
                                Icon(
                                    imageVector = if (app.isFavorite) Icons.Default.Star else Icons.Default.StarBorder,
                                    contentDescription = "Yêu thích",
                                    tint = if (app.isFavorite) palette.warning else palette.textSecondary
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            JarvisActionButton(
                                text = "Mở",
                                icon = Icons.Default.PlayArrow,
                                onClick = { viewModel.launchInstalledApp(app) }
                            )
                            JarvisActionButton(
                                text = "Lệnh tắt",
                                outlined = true,
                                icon = Icons.Default.Edit,
                                onClick = { aliasTarget = app }
                            )
                            IconButton(onClick = { viewModel.openAppSettings(app.packageName) }) {
                                Icon(Icons.Default.Info, contentDescription = "Thông tin ứng dụng", tint = palette.primary)
                            }
                            if (!app.isSystemApp) {
                                IconButton(onClick = { viewModel.uninstallAppWithSystemDialog(app.packageName) }) {
                                    Icon(Icons.Default.Delete, contentDescription = "Hướng dẫn gỡ cài đặt", tint = palette.danger)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    aliasTarget?.let { target ->
        var aliasText by remember(target) { mutableStateOf(target.customVoiceAlias) }
        AlertDialog(
            onDismissRequest = { aliasTarget = null },
            title = { Text("Đặt lệnh gọi riêng cho ${target.appName}") },
            text = {
                OutlinedTextField(
                    value = aliasText,
                    onValueChange = { aliasText = it },
                    label = { Text("VD: game chiến thuật") },
                    singleLine = true
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.saveAppVoiceAlias(target, aliasText)
                    aliasTarget = null
                }) { Text("LƯU") }
            },
            dismissButton = { TextButton(onClick = { aliasTarget = null }) { Text("Hủy") } }
        )
    }
}

// 12. NOTIFICATION CENTER SCREEN
@Composable
fun NotificationCenterScreen(
    viewModel: JarvisMainViewModel,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val palette = LocalJarvisPalette.current
    val connected by viewModel.notificationServiceConnected.collectAsState()
    val moduleEnabled by viewModel.notificationModuleEnabled.collectAsState()
    val notifications by viewModel.notifications.collectAsState()
    val statusBanner by viewModel.statusBanner.collectAsState()

    var appFilter by remember { mutableStateOf("") }
    var hideSensitive by remember { mutableStateOf(true) }

    val filtered = remember(notifications, appFilter) {
        notifications.filter {
            appFilter.isBlank() ||
                it.appLabel.contains(appFilter, ignoreCase = true) ||
                it.packageName.contains(appFilter, ignoreCase = true)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.backgroundDeep)
            .navigationBarsPadding()
    ) {
        JarvisTopBar(
            title = "Trung tâm Thông báo",
            subtitle = "Lọc theo ứng dụng • Đọc TTS • Tóm tắt AI • Ẩn OTP nhạy cảm",
            onBack = onBack
        )

        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                HologramCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Công tắc Trung tâm Thông báo", fontWeight = FontWeight.Bold, color = palette.textPrimary)
                            Text(
                                text = if (connected) "Quyền Notification Listener: ĐÃ CẤP" else "Quyền Notification Listener: CHƯA CẤP",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (connected) palette.success else palette.warning
                            )
                        }
                        Switch(checked = moduleEnabled, onCheckedChange = { viewModel.setNotificationModuleEnabled(it) })
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Tự động ẩn thông báo nhạy cảm / OTP", color = palette.textPrimary)
                        Switch(checked = hideSensitive, onCheckedChange = { hideSensitive = it })
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (!connected) {
                            JarvisActionButton(
                                text = "Cấp quyền Thông báo",
                                onClick = {
                                    runCatching { context.startActivity(viewModel.getSpecialPermissionIntent("notif_listener")) }
                                },
                                modifier = Modifier.weight(1f)
                            )
                        } else {
                            JarvisActionButton(
                                text = "Tóm tắt tất cả bằng AI",
                                onClick = { viewModel.summarizeAllNotifications() },
                                modifier = Modifier.weight(1f)
                            )
                            JarvisActionButton(
                                text = "Làm mới",
                                outlined = true,
                                onClick = { viewModel.refreshNotifications() }
                            )
                        }
                    }
                }
            }

            if (!statusBanner.isNullOrBlank()) {
                item {
                    HologramCard(modifier = Modifier.fillMaxWidth(), borderColor = palette.primary) {
                        Text(statusBanner!!, color = palette.textPrimary)
                    }
                }
            }

            item {
                OutlinedTextField(
                    value = appFilter,
                    onValueChange = { appFilter = it },
                    label = { Text("Lọc theo tên ứng dụng...") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            if (filtered.isEmpty()) {
                item {
                    HologramCard(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            if (connected) "Không có thông báo nào trên thanh trạng thái."
                            else "Hãy bật quyền Truy cập Thông báo cho JARVIS để xem và tóm tắt thông báo.",
                            color = palette.textSecondary
                        )
                    }
                }
            } else {
                items(filtered, key = { it.key }) { item ->
                    val maskedBody = if (hideSensitive && item.isSensitive) {
                        "•••••••• [Đã ẩn nội dung bảo mật/OTP]"
                    } else {
                        item.text
                    }
                    HologramCard(modifier = Modifier.fillMaxWidth()) {
                        Text("[${item.appLabel}] ${item.title}", fontWeight = FontWeight.Bold, color = palette.primary)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(maskedBody, color = palette.textPrimary)
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            JarvisActionButton(
                                text = "Đọc",
                                icon = Icons.AutoMirrored.Filled.VolumeUp,
                                outlined = true,
                                onClick = { viewModel.speakNotification(item) }
                            )
                            JarvisActionButton(
                                text = "Mở App",
                                outlined = true,
                                onClick = {
                                    context.packageManager.getLaunchIntentForPackage(item.packageName)?.let {
                                        context.startActivity(it.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
                                    }
                                }
                            )
                            if (item.isClearable) {
                                JarvisActionButton(
                                    text = "Xóa",
                                    outlined = true,
                                    accentColor = palette.danger,
                                    onClick = { viewModel.dismissNotification(item.key) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

// 16. SYSTEM MONITOR SCREEN
@Composable
fun SystemMonitorScreen(
    viewModel: JarvisMainViewModel,
    onBack: () -> Unit
) {
    val palette = LocalJarvisPalette.current
    val snap by viewModel.telemetry.collectAsState()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.backgroundDeep)
            .navigationBarsPadding()
    ) {
        JarvisTopBar(
            title = "Giám sát Hệ thống",
            subtitle = "${snap.deviceModel} • ${snap.androidVersion}",
            onBack = onBack
        )

        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Battery & Thermal Card
            item {
                HologramCard(modifier = Modifier.fillMaxWidth()) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("NĂNG LƯỢNG & NHIỆT ĐỘ PIN", style = MaterialTheme.typography.labelSmall, color = palette.primary)
                        StatusPill(
                            label = "${snap.batteryTempCelsius}°C",
                            color = if (snap.batteryTempCelsius >= 41f) palette.danger else palette.success
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "${snap.batteryPercent}% • ${snap.chargePlugType} • ${snap.batteryVoltageMv} mV",
                        style = MaterialTheme.typography.headlineMedium,
                        color = palette.textPrimary
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    LinearProgressIndicator(
                        progress = { snap.batteryPercent / 100f },
                        modifier = Modifier.fillMaxWidth().height(8.dp),
                        color = palette.primary
                    )
                }
            }

            // RAM & Storage Card
            item {
                HologramCard(modifier = Modifier.fillMaxWidth()) {
                    Text("BỘ NHỚ RAM & LƯU TRỮ NỘI BỘ", style = MaterialTheme.typography.labelSmall, color = palette.primary)
                    Spacer(modifier = Modifier.height(8.dp))
                    Text("RAM khả dụng: ${snap.availableRamMb} MB / ${snap.totalRamMb} MB (Đã dùng ${"%.1f".format(snap.usedRamPercent)}%)", color = palette.textPrimary)
                    Spacer(modifier = Modifier.height(4.dp))
                    LinearProgressIndicator(
                        progress = { snap.usedRamPercent / 100f },
                        modifier = Modifier.fillMaxWidth().height(8.dp),
                        color = palette.secondary
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Text("Bộ nhớ trống: ${"%.1f".format(snap.freeStorageGb)} GB / ${"%.1f".format(snap.totalStorageGb)} GB", color = palette.textPrimary)
                    Spacer(modifier = Modifier.height(4.dp))
                    LinearProgressIndicator(
                        progress = { snap.usedStoragePercent / 100f },
                        modifier = Modifier.fillMaxWidth().height(8.dp),
                        color = palette.primary
                    )
                }
            }

            // Real-time RAM Usage Telemetry Line Chart
            item {
                HologramCard(modifier = Modifier.fillMaxWidth()) {
                    Text("BIỂU ĐỒ TẢI RAM THỜI GIAN THỰC (%)", style = MaterialTheme.typography.labelSmall, color = palette.primary)
                    Spacer(modifier = Modifier.height(10.dp))
                    val samples = snap.ramUsageHistoryPercent
                    Canvas(modifier = Modifier.fillMaxWidth().height(110.dp)) {
                        val stepX = size.width / (samples.size.coerceAtLeast(2) - 1).toFloat()
                        // Grid lines
                        for (g in 1..3) {
                            val y = size.height * (g / 4f)
                            drawLine(
                                color = palette.primary.copy(alpha = 0.15f),
                                start = Offset(0f, y),
                                end = Offset(size.width, y),
                                strokeWidth = 1f
                            )
                        }
                        if (samples.size >= 2) {
                            val path = Path()
                            samples.forEachIndexed { idx, pct ->
                                val x = idx * stepX
                                val y = size.height - (pct.coerceIn(0f, 100f) / 100f) * size.height
                                if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
                            }
                            drawPath(path = path, color = palette.primary, style = Stroke(width = 3.5f))
                        }
                    }
                }
            }

            // Connectivity & Uptime Card
            item {
                HologramCard(modifier = Modifier.fillMaxWidth()) {
                    Text("KẾT NỐI & THỜI GIAN HOẠT ĐỘNG", style = MaterialTheme.typography.labelSmall, color = palette.primary)
                    Spacer(modifier = Modifier.height(8.dp))
                    Text("• Mạng hiện tại: ${snap.networkTypeLabel} (${if (snap.isOnline) "Trực tuyến" else "Ngoại tuyến"})", color = palette.textPrimary)
                    Text("• Wi-Fi: ${if (snap.isWifiEnabled) "Đang bật" else "Đang tắt"}", color = palette.textPrimary)
                    Text("• Bluetooth: ${if (snap.isBluetoothEnabled) "Đang bật" else "Đang tắt / Chưa cấp quyền xem"}", color = palette.textPrimary)
                    Text("• Thời gian hoạt động hệ thống (Uptime): ${snap.uptimeMinutes / 60} giờ ${snap.uptimeMinutes % 60} phút", color = palette.textPrimary)
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        "Ghi chú trung thực: Android 10+ bảo mật thông số xung nhịp CPU/GPU thô đối với ứng dụng không root; JARVIS chỉ hiển thị dữ liệu phần cứng xác thực từ hệ điều hành.",
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.textSecondary
                    )
                }
            }
        }
    }
}
